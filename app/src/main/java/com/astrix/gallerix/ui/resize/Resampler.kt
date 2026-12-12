package com.astrix.gallerix.ui.resize

import com.astrix.gallerix.ui.resize.Resampler.radiusFor
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Thrown inside [Resampler.resize] when the caller asked to stop. */
class ResizeCancelled : RuntimeException("Resize cancelled")

/** Where the source picture's rows come from. read fills dest (width ints, ARGB) with row y. */
fun interface RowSource {
    fun read(y: Int, dest: IntArray)
}

/** Where finished rows go. argb holds count rows of the output width, starting at row y. */
fun interface RowSink {
    fun write(y: Int, count: Int, argb: IntArray)
}

/**
 * High quality picture resizing, in plain Kotlin (no Android) so it can be tested.
 *
 * - Lanczos-3 filter: the standard choice for sharp, clean enlarging. When shrinking, the filter widens, so
 *   fine detail is averaged properly instead of making jagged, shimmering edges.
 * - Optional sharpening (an "unsharp mask") on the finished picture, to bring back crispness after enlarging.
 * - Works a band of rows at a time on several threads, so it needs very little memory (never a whole
 *   enlarged picture as numbers) and uses all CPU cores.
 * - Transparent pictures are handled correctly (no dark or light fringes at see-through edges).
 */
object Resampler {

    /** For each output position: the first source position and the weight of each source position from there. */
    class Axis(val first: IntArray, val weights: Array<FloatArray>)

    private const val BAND_ROWS = 16

    private fun lanczos3(x: Double): Double {
        val ax = abs(x)
        if (ax < 1e-9) return 1.0
        if (ax >= 3.0) return 0.0
        val px = PI * x
        return 3.0 * sin(px) * sin(px / 3.0) / (px * px)
    }

    /** The weights that turn a line of [srcLen] pixels into a line of [outLen] pixels. */
    fun axis(srcLen: Int, outLen: Int): Axis {
        val scale = outLen.toDouble() / srcLen
        val filterScale = max(1.0, 1.0 / scale)      // wider filter when shrinking
        val support = 3.0 * filterScale
        val first = IntArray(outLen)
        val weights = Array(outLen) { FloatArray(0) }
        for (o in 0 until outLen) {
            val center = (o + 0.5) / scale - 0.5      // where this output pixel sits on the source
            val lo = ceil(center - support).toInt()
            val hi = floor(center + support).toInt()
            val start = max(lo, 0)
            val end = min(hi, srcLen - 1)
            val w = DoubleArray(end - start + 1)
            var sum = 0.0
            for (k in lo..hi) {
                val wk = lanczos3((k - center) / filterScale)
                w[k.coerceIn(0, srcLen - 1) - start] += wk    // taps past the edge count as the edge pixel
                sum += wk
            }
            first[o] = start
            weights[o] = if (abs(sum) < 1e-12) {
                FloatArray(w.size).also { it[min(max(center.roundToInt(), start), end) - start] = 1f }
            } else {
                FloatArray(w.size) { (w[it] / sum).toFloat() }
            }
        }
        return Axis(first, weights)
    }

    /**
     * Resizes a [srcW] x [srcH] picture to [outW] x [outH].
     * [hasAlpha] false makes it faster (no see-through channel). [sharpen] 0 = off, about 0.4 soft, 0.8 medium, 1.3 strong.
     * [sharpenRadius] 1 to 3: how wide the sharpening looks. Use a wider one after a big enlargement (see [radiusFor]).
     * [isCancelled] is checked between bands; [onProgress] gets 0 to 1.
     */
    fun resize(
        srcW: Int, srcH: Int, outW: Int, outH: Int,
        hasAlpha: Boolean, sharpen: Float,
        source: RowSource, sink: RowSink,
        sharpenRadius: Int = 1,
        threads: Int = Runtime.getRuntime().availableProcessors().coerceIn(1, 8),
        isCancelled: () -> Boolean = { false },
        onProgress: (Float) -> Unit = {}
    ) {
        require(srcW > 0 && srcH > 0 && outW > 0 && outH > 0)
        val channels = if (hasAlpha) 4 else 3
        val ax = axis(srcW, outW)
        val ay = axis(srcH, outH)
        val radius = sharpenRadius.coerceIn(1, 3)
        val halo = if (sharpen > 0f) radius else 0
        val bands = (outH + BAND_ROWS - 1) / BAND_ROWS
        val nextBand = AtomicInteger(0)
        val doneBands = AtomicInteger(0)
        val cacheRows = ay.weights.maxOf { it.size } + 4

        val worker = Callable {
            val srcRow = IntArray(srcW)
            val pre = FloatArray(srcW * channels)
            // The most recent source rows, already stretched to the output width
            val cache = object : LinkedHashMap<Int, FloatArray>(64, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, FloatArray>?) = size > cacheRows
            }

            fun stretchedRow(sy: Int): FloatArray = cache.getOrPut(sy) {
                source.read(sy, srcRow)
                for (x in 0 until srcW) {
                    val p = srcRow[x]
                    val r = ((p shr 16) and 0xFF).toFloat()
                    val g = ((p shr 8) and 0xFF).toFloat()
                    val b = (p and 0xFF).toFloat()
                    if (hasAlpha) {
                        val a = (p ushr 24).toFloat()
                        val f = a / 255f
                        pre[x * 4] = r * f; pre[x * 4 + 1] = g * f; pre[x * 4 + 2] = b * f; pre[x * 4 + 3] = a
                    } else {
                        pre[x * 3] = r; pre[x * 3 + 1] = g; pre[x * 3 + 2] = b
                    }
                }
                val out = FloatArray(outW * channels)
                for (ox in 0 until outW) {
                    val f = ax.first[ox]
                    val w = ax.weights[ox]
                    for (ch in 0 until channels) {
                        var sum = 0f
                        var idx = f * channels + ch
                        for (k in w.indices) {
                            sum += pre[idx] * w[k]
                            idx += channels
                        }
                        out[ox * channels + ch] = sum
                    }
                }
                out
            }

            fun resizedRow(oy: Int): FloatArray {
                val acc = FloatArray(outW * channels)
                val w = ay.weights[oy]
                val f = ay.first[oy]
                for (k in w.indices) {
                    val h = stretchedRow(f + k)
                    val wk = w[k]
                    for (i in acc.indices) acc[i] += wk * h[i]
                }
                return acc
            }

            while (true) {
                val band = nextBand.getAndIncrement()
                if (band >= bands) break
                if (isCancelled()) throw ResizeCancelled()
                val y0 = band * BAND_ROWS
                val y1 = min(outH, y0 + BAND_ROWS)
                val r0 = max(0, y0 - halo)
                val r1 = min(outH, y1 + halo)
                val rows = Array(r1 - r0) { resizedRow(r0 + it) }
                // For sharpening: every row blurred sideways once, so it is only done once per row
                val blurredRows = if (halo > 0) Array(rows.size) { blurSideways(rows[it], outW, channels, radius) } else rows
                val pixels = IntArray((y1 - y0) * outW)
                val vertical = FloatArray(outW * channels)
                for (y in y0 until y1) {
                    val cur = rows[y - r0]
                    if (halo > 0) {
                        // finish the blur downwards, then sharpen: picture + amount * (picture - blur)
                        java.util.Arrays.fill(vertical, 0f)
                        val taps = KERNELS[radius]
                        for (d in -radius..radius) {
                            val rowIndex = (y + d).coerceIn(0, outH - 1) - r0
                            val rb = blurredRows[rowIndex]
                            val kw = taps[d + radius]
                            for (i in vertical.indices) vertical[i] += kw * rb[i]
                        }
                        for (i in vertical.indices) vertical[i] = cur[i] + sharpen * (cur[i] - vertical[i])
                        pack(vertical, outW, channels, pixels, (y - y0) * outW)
                    } else {
                        pack(cur, outW, channels, pixels, (y - y0) * outW)
                    }
                }
                sink.write(y0, y1 - y0, pixels)
                onProgress(doneBands.incrementAndGet() / bands.toFloat())
            }
        }

        val pool = Executors.newFixedThreadPool(max(1, min(threads, bands)))
        try {
            val results = pool.invokeAll(List(max(1, min(threads, bands))) { worker })
            for (r in results) {
                try {
                    r.get()
                } catch (e: java.util.concurrent.ExecutionException) {
                    throw e.cause ?: e
                }
            }
        } finally {
            pool.shutdownNow()
        }
    }

    /** Bell-shaped blur kernels from Pascal's triangle: index = radius (1 = 3 taps, 2 = 5 taps, 3 = 7 taps). */
    private val KERNELS: Array<FloatArray> = Array(4) { radius ->
        val n = 2 * radius
        val row = DoubleArray(n + 1)
        row[0] = 1.0
        for (i in 1..n) for (j in i downTo 1) row[j] += row[j - 1]
        val total = row.sum()
        FloatArray(n + 1) { (row[it] / total).toFloat() }
    }

    /** Which sharpening width suits an enlargement of [scale] times: wider for bigger enlargements. */
    fun radiusFor(scale: Double): Int = when {
        scale >= 3.5 -> 3
        scale >= 2.0 -> 2
        else -> 1
    }

    /** Blurs a row left to right with a small bell-shaped kernel. */
    private fun blurSideways(row: FloatArray, width: Int, channels: Int, radius: Int): FloatArray {
        val taps = KERNELS[radius]
        val out = FloatArray(row.size)
        for (x in 0 until width) {
            for (ch in 0 until channels) {
                var sum = 0f
                for (k in -radius..radius) {
                    val xx = (x + k).coerceIn(0, width - 1)
                    sum += taps[k + radius] * row[xx * channels + ch]
                }
                out[x * channels + ch] = sum
            }
        }
        return out
    }

    /** Turns one finished row of numbers into ARGB ints. */
    private fun pack(row: FloatArray, width: Int, channels: Int, dest: IntArray, offset: Int) {
        if (channels == 4) {
            for (x in 0 until width) {
                val a = row[x * 4 + 3].coerceIn(0f, 255f)
                if (a < 0.5f) {
                    dest[offset + x] = 0
                    continue
                }
                // Colours are stored multiplied by the opacity, so they cannot be brighter than it.
                // Every channel, the see-through one too, was sharpened the same way, so no fringe appears.
                val unpremultiply = 255f / a
                dest[offset + x] = ((a + 0.5f).toInt() shl 24) or
                    (to255(row[x * 4].coerceIn(0f, a) * unpremultiply) shl 16) or
                    (to255(row[x * 4 + 1].coerceIn(0f, a) * unpremultiply) shl 8) or
                    to255(row[x * 4 + 2].coerceIn(0f, a) * unpremultiply)
            }
        } else {
            for (x in 0 until width) {
                dest[offset + x] = (0xFF shl 24) or
                    (to255(row[x * 3]) shl 16) or (to255(row[x * 3 + 1]) shl 8) or to255(row[x * 3 + 2])
            }
        }
    }

    private fun to255(f: Float): Int {
        val i = (f + 0.5f).toInt()
        return if (i < 0) 0 else if (i > 255) 255 else i
    }
}
