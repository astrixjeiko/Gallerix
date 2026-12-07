package com.astrix.gallerix.ui.gif

import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * How the GIF is made. [maxColors] 2 to 256 (fewer colours = smaller file), [dither] spreads the colour
 * rounding errors so gradients do not show bands, [optimize] stores only what changes from one frame to the next.
 */
class GifEncodeOptions(val maxColors: Int = 256, val dither: Boolean = true, val optimize: Boolean = true)

class GifCancelled : RuntimeException("GIF export cancelled")

/**
 * Writes GIF files. Plain Kotlin, no Android, so it can be tested.
 *
 * A GIF can show only 256 colours, so the encoder first looks at the pictures and picks the best 256
 * (median cut, then refined), then turns every picture into those colours (with optional dithering) and
 * compresses it (LZW). With [GifEncodeOptions.optimize] frames that only change a little are stored as a small
 * patch, which makes the file much smaller.
 */
object GifEncoder {

    /**
     * [frame] must fill dest (width * height ARGB ints) with picture number `index`. It is called twice for each
     * picture: once to choose the colours, once to write it.
     * [loopCount]: 0 = repeat forever, -1 = play once, n = repeat n times.
     */
    fun encode(
        width: Int,
        height: Int,
        frameCount: Int,
        delaysMs: IntArray,
        loopCount: Int,
        options: GifEncodeOptions,
        frame: (index: Int, dest: IntArray) -> Unit,
        out: OutputStream,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float) -> Unit = {}
    ) {
        require(width in 1..65535 && height in 1..65535 && frameCount >= 1)
        val n = width * height
        val cur = IntArray(n)

        // ---------- pass 1: which colours are used, and is anything see-through?
        val hist = Histogram()
        var hasTransparency = false
        val sampleStep = max(1, n / 150_000)
        for (f in 0 until frameCount) {
            if (isCancelled()) throw GifCancelled()
            frame(f, cur)
            for (i in 0 until n) {
                val p = cur[i]
                if ((p ushr 24) < 128) hasTransparency = true
                else if (i % sampleStep == 0) hist.add(p)
            }
            onProgress(0.2f * (f + 1) / frameCount)
        }

        val reserve = hasTransparency || options.optimize          // index 0 is "see-through / unchanged"
        val offset = if (reserve) 1 else 0
        val wanted = (options.maxColors.coerceIn(2, 256) - offset).coerceAtLeast(1)
        val colors = hist.palette(wanted)                           // rgb ints, 1..wanted of them
        val total = colors.size + offset
        var bits = 1
        while ((1 shl bits) < total) bits++
        val tableSize = 1 shl bits
        val table = IntArray(tableSize)
        for (i in colors.indices) table[i + offset] = colors[i]
        val lut = buildLookup(colors, hist)                         // 15-bit colour -> palette position

        // ---------- header
        val w = Writer(out)
        w.bytes("GIF89a".toByteArray(Charsets.ISO_8859_1))
        w.u16(width); w.u16(height)
        w.u8(0x80 or ((bits - 1) shl 4) or (bits - 1))
        w.u8(0); w.u8(0)
        for (c in table) { w.u8((c shr 16) and 0xFF); w.u8((c shr 8) and 0xFF); w.u8(c and 0xFF) }
        if (loopCount >= 0) {
            w.u8(0x21); w.u8(0xFF); w.u8(11); w.bytes("NETSCAPE2.0".toByteArray(Charsets.ISO_8859_1))
            w.u8(3); w.u8(1); w.u16(loopCount.coerceAtMost(65535)); w.u8(0)
        }

        // ---------- pass 2: the pictures
        var prevSrc: IntArray? = null
        var prevIdx = ByteArray(n)
        var idx = ByteArray(n)
        val errNow = IntArray((width + 2) * 3)
        val errNext = IntArray((width + 2) * 3)
        val disposal = if (hasTransparency) 2 else 1
        val minCode = max(2, bits)
        val lzw = LzwEncoder()

        for (f in 0 until frameCount) {
            if (isCancelled()) throw GifCancelled()
            frame(f, cur)
            quantize(cur, prevSrc, prevIdx, idx, width, height, lut, table, offset, options.dither, errNow, errNext)

            var left = 0; var top = 0; var rw = width; var rh = height
            var region = idx
            val delta = options.optimize && !hasTransparency && f > 0
            if (delta) {
                var minX = width; var minY = height; var maxX = -1; var maxY = -1
                for (y in 0 until height) for (x in 0 until width) {
                    if (idx[y * width + x] != prevIdx[y * width + x]) {
                        if (x < minX) minX = x; if (x > maxX) maxX = x
                        if (y < minY) minY = y; if (y > maxY) maxY = y
                    }
                }
                if (maxX < 0) {                       // nothing changed: a single see-through pixel keeps the timing
                    left = 0; top = 0; rw = 1; rh = 1
                    region = ByteArray(1)
                } else {
                    left = minX; top = minY; rw = maxX - minX + 1; rh = maxY - minY + 1
                    region = ByteArray(rw * rh)
                    for (y in 0 until rh) for (x in 0 until rw) {
                        val i = (top + y) * width + left + x
                        region[y * rw + x] = if (idx[i] == prevIdx[i]) 0 else idx[i]
                    }
                }
            }

            val cs = ((delaysMs[min(f, delaysMs.size - 1)] + 5) / 10).coerceIn(2, 65535)
            w.u8(0x21); w.u8(0xF9); w.u8(4)
            w.u8((disposal shl 2) or (if (reserve) 1 else 0))
            w.u16(cs); w.u8(0); w.u8(0)
            w.u8(0x2C); w.u16(left); w.u16(top); w.u16(rw); w.u16(rh); w.u8(0)
            w.u8(minCode)
            lzw.encode(region, rw * rh, minCode, w)
            w.u8(0)

            prevSrc = (prevSrc ?: IntArray(n)).also { System.arraycopy(cur, 0, it, 0, n) }
            val t = prevIdx; prevIdx = idx; idx = t
            onProgress(0.2f + 0.8f * (f + 1) / frameCount)
        }
        w.u8(0x3B)
        w.flush()
    }

    // ------------------------------------------------------------------ colours

    private fun key(p: Int): Int = (((p shr 16) and 0xFF) shr 3 shl 10) or (((p shr 8) and 0xFF) shr 3 shl 5) or ((p and 0xFF) shr 3)

    /** How often each colour (rounded to 5 bits a channel) is used, and the real average of those colours. */
    private class Histogram {
        val count = IntArray(32768)
        val sumR = LongArray(32768)
        val sumG = LongArray(32768)
        val sumB = LongArray(32768)

        fun add(p: Int) {
            val k = key(p)
            count[k]++
            sumR[k] += ((p shr 16) and 0xFF).toLong()
            sumG[k] += ((p shr 8) and 0xFF).toLong()
            sumB[k] += (p and 0xFF).toLong()
        }

        fun meanR(k: Int) = (sumR[k] / count[k]).toInt()
        fun meanG(k: Int) = (sumG[k] / count[k]).toInt()
        fun meanB(k: Int) = (sumB[k] / count[k]).toInt()

        /** Up to [n] colours that stand for the picture best. */
        fun palette(n: Int): IntArray {
            val keys = (0 until 32768).filter { count[it] > 0 }.toIntArray()
            if (keys.isEmpty()) return intArrayOf(0x000000)
            if (keys.size <= n) return IntArray(keys.size) { rgb(meanR(keys[it]), meanG(keys[it]), meanB(keys[it])) }

            // Median cut: keep splitting the box of colours with the most "spread" until there are n boxes
            val boxes = ArrayList<IntArray>()
            boxes.add(keys)
            while (boxes.size < n) {
                var bestBox = -1
                var bestScore = 0.0
                for ((i, b) in boxes.withIndex()) {
                    if (b.size < 2) continue
                    val s = spread(b)
                    if (s > bestScore) { bestScore = s; bestBox = i }
                }
                if (bestBox < 0) break
                val box = boxes.removeAt(bestBox)
                val (a, b) = split(box)
                boxes.add(a); boxes.add(b)
            }
            val centers = Array(boxes.size) { meanOf(boxes[it]) }

            // Refine: assign every colour to its nearest centre, move the centres, a few times
            repeat(3) {
                val sr = DoubleArray(centers.size); val sg = DoubleArray(centers.size)
                val sb = DoubleArray(centers.size); val sw = DoubleArray(centers.size)
                for (k in keys) {
                    val r = meanR(k); val g = meanG(k); val b = meanB(k)
                    var best = 0; var bestD = Int.MAX_VALUE
                    for (c in centers.indices) {
                        val d = dist(r, g, b, centers[c])
                        if (d < bestD) { bestD = d; best = c }
                    }
                    val wgt = count[k].toDouble()
                    sr[best] += r * wgt; sg[best] += g * wgt; sb[best] += b * wgt; sw[best] += wgt
                }
                for (c in centers.indices) if (sw[c] > 0) {
                    centers[c] = intArrayOf((sr[c] / sw[c]).toInt(), (sg[c] / sw[c]).toInt(), (sb[c] / sw[c]).toInt())
                }
            }
            return IntArray(centers.size) { rgb(centers[it][0], centers[it][1], centers[it][2]) }
        }

        private fun dist(r: Int, g: Int, b: Int, c: IntArray): Int {
            val dr = r - c[0]; val dg = g - c[1]; val db = b - c[2]
            return 3 * dr * dr + 4 * dg * dg + 2 * db * db     // the eye notices green most, blue least
        }

        private fun meanOf(box: IntArray): IntArray {
            var r = 0.0; var g = 0.0; var b = 0.0; var w = 0.0
            for (k in box) { val c = count[k].toDouble(); r += meanR(k) * c; g += meanG(k) * c; b += meanB(k) * c; w += c }
            return intArrayOf((r / w).toInt(), (g / w).toInt(), (b / w).toInt())
        }

        /** How far apart the colours of this box are, weighted by how many pixels use them. */
        private fun spread(box: IntArray): Double {
            val m = meanOf(box)
            var s = 0.0
            for (k in box) s += count[k].toDouble() * dist(meanR(k), meanG(k), meanB(k), m)
            return s
        }

        private fun split(box: IntArray): Pair<IntArray, IntArray> {
            var minR = 255; var maxR = 0; var minG = 255; var maxG = 0; var minB = 255; var maxB = 0
            for (k in box) {
                val r = meanR(k); val g = meanG(k); val b = meanB(k)
                if (r < minR) minR = r; if (r > maxR) maxR = r
                if (g < minG) minG = g; if (g > maxG) maxG = g
                if (b < minB) minB = b; if (b > maxB) maxB = b
            }
            val rangeR = (maxR - minR) * 3; val rangeG = (maxG - minG) * 4; val rangeB = (maxB - minB) * 2
            val channel = if (rangeG >= rangeR && rangeG >= rangeB) 1 else if (rangeR >= rangeB) 0 else 2
            val sorted = box.sortedBy { k -> when (channel) { 0 -> meanR(k); 1 -> meanG(k); else -> meanB(k) } }
            var total = 0L
            for (k in sorted) total += count[k]
            var acc = 0L
            var cut = 1
            for ((i, k) in sorted.withIndex()) {
                acc += count[k]
                if (acc * 2 >= total) { cut = (i + 1).coerceIn(1, sorted.size - 1); break }
            }
            return sorted.subList(0, cut).toIntArray() to sorted.subList(cut, sorted.size).toIntArray()
        }
    }

    private fun rgb(r: Int, g: Int, b: Int) = (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    /** For each 15-bit colour: which palette position is nearest. */
    private fun buildLookup(colors: IntArray, hist: Histogram): ByteArray {
        val lut = ByteArray(32768)
        val pr = IntArray(colors.size) { (colors[it] shr 16) and 0xFF }
        val pg = IntArray(colors.size) { (colors[it] shr 8) and 0xFF }
        val pb = IntArray(colors.size) { colors[it] and 0xFF }
        for (k in 0 until 32768) {
            val r = if (hist.count[k] > 0) hist.meanR(k) else (((k shr 10) and 31) shl 3) or 4
            val g = if (hist.count[k] > 0) hist.meanG(k) else (((k shr 5) and 31) shl 3) or 4
            val b = if (hist.count[k] > 0) hist.meanB(k) else ((k and 31) shl 3) or 4
            var best = 0; var bestD = Int.MAX_VALUE
            for (c in colors.indices) {
                val dr = r - pr[c]; val dg = g - pg[c]; val db = b - pb[c]
                val d = 3 * dr * dr + 4 * dg * dg + 2 * db * db
                if (d < bestD) { bestD = d; best = c }
            }
            lut[k] = best.toByte()
        }
        return lut
    }

    /**
     * Turns one picture into palette numbers. A pixel that is the same as in the previous picture keeps its number
     * (so unchanged areas stay identical and compress to nothing). Floyd-Steinberg dithering for the rest.
     */
    private fun quantize(
        src: IntArray, prevSrc: IntArray?, prevIdx: ByteArray, idx: ByteArray,
        w: Int, h: Int, lut: ByteArray, table: IntArray, offset: Int, dither: Boolean,
        errNowIn: IntArray, errNextIn: IntArray
    ) {
        var errNow = errNowIn
        var errNext = errNextIn
        java.util.Arrays.fill(errNow, 0)
        java.util.Arrays.fill(errNext, 0)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val p = src[i]
                if ((p ushr 24) < 128) { idx[i] = 0; continue }
                if (prevSrc != null && prevSrc[i] == p) { idx[i] = prevIdx[i]; continue }
                var r = (p shr 16) and 0xFF
                var g = (p shr 8) and 0xFF
                var b = p and 0xFF
                val e = (x + 1) * 3
                if (dither) {
                    r = (r + errNow[e] / 16).coerceIn(0, 255)
                    g = (g + errNow[e + 1] / 16).coerceIn(0, 255)
                    b = (b + errNow[e + 2] / 16).coerceIn(0, 255)
                }
                val c = lut[((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)].toInt() and 0xFF
                idx[i] = (c + offset).toByte()
                if (dither) {
                    val pc = table[c + offset]
                    val er = r - ((pc shr 16) and 0xFF)
                    val eg = g - ((pc shr 8) and 0xFF)
                    val eb = b - (pc and 0xFF)
                    // 7/16 right, 3/16 down-left, 5/16 down, 1/16 down-right
                    for (ch in 0..2) {
                        val v = when (ch) { 0 -> er; 1 -> eg; else -> eb }
                        errNow[e + 3 + ch] += v * 7
                        errNext[e - 3 + ch] += v * 3
                        errNext[e + ch] += v * 5
                        errNext[e + 3 + ch] += v
                    }
                }
            }
            val t = errNow; errNow = errNext; errNext = t
            java.util.Arrays.fill(errNext, 0)
        }
    }

    // ------------------------------------------------------------------ writing

    private class Writer(val out: OutputStream) {
        private val buf = ByteArray(65536)
        private var n = 0
        fun u8(v: Int) { if (n == buf.size) flush(); buf[n++] = v.toByte() }
        fun u16(v: Int) { u8(v and 0xFF); u8((v shr 8) and 0xFF) }
        fun bytes(b: ByteArray) { for (x in b) u8(x.toInt()) }
        fun flush() { out.write(buf, 0, n); n = 0 }
    }

    /** GIF's LZW compression. */
    private class LzwEncoder {
        private val hashKeys = IntArray(HASH_SIZE)
        private val hashValues = IntArray(HASH_SIZE)
        private val block = ByteArray(255)
        private var blockLen = 0
        private var acc = 0
        private var accBits = 0
        private lateinit var w: Writer

        fun encode(pixels: ByteArray, count: Int, minCode: Int, writer: Writer) {
            w = writer
            blockLen = 0; acc = 0; accBits = 0
            val clear = 1 shl minCode
            val end = clear + 1
            var codeSize = minCode + 1
            var next = end + 1
            java.util.Arrays.fill(hashKeys, -1)

            emit(clear, codeSize)
            var prefix = pixels[0].toInt() and 0xFF
            for (i in 1 until count) {
                val c = pixels[i].toInt() and 0xFF
                val key = (prefix shl 8) or c
                var h = (key * 2654435761L ushr 7).toInt() and (HASH_SIZE - 1)
                var found = -1
                while (hashKeys[h] != -1) {
                    if (hashKeys[h] == key) { found = hashValues[h]; break }
                    h = (h + 1) and (HASH_SIZE - 1)
                }
                if (found >= 0) {
                    prefix = found
                } else {
                    emit(prefix, codeSize)
                    if (next == (1 shl codeSize) && codeSize < 12) codeSize++
                    if (next < 4096) {
                        hashKeys[h] = key
                        hashValues[h] = next
                        next++
                    } else {
                        emit(clear, codeSize)
                        java.util.Arrays.fill(hashKeys, -1)
                        codeSize = minCode + 1
                        next = end + 1
                    }
                    prefix = c
                }
            }
            emit(prefix, codeSize)
            emit(end, if (next == (1 shl codeSize) && codeSize < 12) codeSize + 1 else codeSize)
            if (accBits > 0) pushByte(acc and 0xFF)
            if (blockLen > 0) flushBlock()
        }

        private fun emit(code: Int, size: Int) {
            acc = acc or (code shl accBits)
            accBits += size
            while (accBits >= 8) {
                pushByte(acc and 0xFF)
                acc = acc ushr 8
                accBits -= 8
            }
        }

        private fun pushByte(b: Int) {
            block[blockLen++] = b.toByte()
            if (blockLen == 255) flushBlock()
        }

        private fun flushBlock() {
            w.u8(blockLen)
            for (i in 0 until blockLen) w.u8(block[i].toInt())
            blockLen = 0
        }

        companion object { private const val HASH_SIZE = 16384 }
    }
}
