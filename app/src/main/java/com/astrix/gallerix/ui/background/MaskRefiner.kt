package com.astrix.gallerix.ui.background

import kotlin.math.max
import kotlin.math.min

/**
 * Cleans up a rough "is this the subject?" mask so its edge follows the real edge of the photo.
 * No Android classes in here, only arrays, so it is easy to test.
 */
object MaskRefiner {

    /** Brightness of every pixel, 0..1. [pixels] are ARGB Ints as returned by Bitmap.getPixels. */
    fun luminance(pixels: IntArray): FloatArray {
        val out = FloatArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            out[i] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        }
        return out
    }

    /**
     * Average of the (2r+1) x (2r+1) square around every pixel (clipped at the borders).
     * Result goes into [dst]. [tmp] is scratch space of the same size.
     */
    fun boxMean(src: FloatArray, dst: FloatArray, tmp: FloatArray, w: Int, h: Int, r: Int) {
        // Left-right pass: src -> tmp
        for (y in 0 until h) {
            val row = y * w
            var sum = 0.0
            for (x in 0..min(r, w - 1)) sum += src[row + x]
            for (x in 0 until w) {
                val lo = max(x - r, 0)
                val hi = min(x + r, w - 1)
                tmp[row + x] = (sum / (hi - lo + 1)).toFloat()
                val add = x + r + 1
                if (add < w) sum += src[row + add]
                val sub = x - r
                if (sub >= 0) sum -= src[row + sub]
            }
        }
        // Up-down pass: tmp -> dst (works on whole rows, which is fast for the CPU cache)
        val col = DoubleArray(w)
        for (y in 0..min(r, h - 1)) {
            val row = y * w
            for (x in 0 until w) col[x] += tmp[row + x]
        }
        for (y in 0 until h) {
            val lo = max(y - r, 0)
            val hi = min(y + r, h - 1)
            val inv = 1.0 / (hi - lo + 1)
            val row = y * w
            for (x in 0 until w) dst[row + x] = (col[x] * inv).toFloat()
            val add = y + r + 1
            if (add < h) {
                val ar = add * w
                for (x in 0 until w) col[x] += tmp[ar + x]
            }
            val sub = y - r
            if (sub >= 0) {
                val sr = sub * w
                for (x in 0 until w) col[x] -= tmp[sr + x]
            }
        }
    }

    /**
     * Guided filter (He et al.): smooths [mask] but keeps (and snaps to) the edges of [guide].
     * Both are w*h arrays with values 0..1. [r] is the window radius in pixels,
     * [eps] how strict an edge has to be (smaller = follows the photo more closely).
     */
    fun guidedFilter(guide: FloatArray, mask: FloatArray, w: Int, h: Int, r: Int, eps: Float): FloatArray {
        val n = w * h
        val tmp = FloatArray(n)
        val meanI = FloatArray(n)
        val meanP = FloatArray(n)
        val corrI = FloatArray(n)
        val corrIp = FloatArray(n)
        val a = FloatArray(n)

        boxMean(guide, meanI, tmp, w, h, r)
        boxMean(mask, meanP, tmp, w, h, r)
        for (i in 0 until n) a[i] = guide[i] * guide[i]
        boxMean(a, corrI, tmp, w, h, r)
        for (i in 0 until n) a[i] = guide[i] * mask[i]
        boxMean(a, corrIp, tmp, w, h, r)

        // a = cov(I,p) / (var(I) + eps),  b = mean(p) - a * mean(I)
        for (i in 0 until n) {
            val varI = corrI[i] - meanI[i] * meanI[i]
            val covIp = corrIp[i] - meanI[i] * meanP[i]
            val ai = covIp / (varI + eps)
            a[i] = ai
            corrI[i] = meanP[i] - ai * meanI[i]   // b, reusing this array
        }
        boxMean(a, corrIp, tmp, w, h, r)      // mean of a
        boxMean(corrI, meanP, tmp, w, h, r)   // mean of b

        val out = FloatArray(n)
        for (i in 0 until n) out[i] = (corrIp[i] * guide[i] + meanP[i]).coerceIn(0f, 1f)
        return out
    }

    /**
     * Pushes values below [lo] to 0 and above [hi] to 1 with a smooth step between them.
     * This removes the faint halo left over from the filter. Changes [mask] in place.
     */
    fun sharpen(mask: FloatArray, lo: Float, hi: Float) {
        val span = hi - lo
        for (i in mask.indices) {
            val t = ((mask[i] - lo) / span).coerceIn(0f, 1f)
            mask[i] = t * t * (3f - 2f * t)
        }
    }

    /** True when at least [minFraction] of the pixels are clearly part of the subject. */
    fun hasSubject(mask: FloatArray, minFraction: Float = 0.001f): Boolean {
        var count = 0
        for (v in mask) if (v > 0.5f) count++
        return count >= mask.size * minFraction
    }

    /** The whole clean-up: guided filter, then sharpen. Returns a new array. */
    fun refine(guide: FloatArray, mask: FloatArray, w: Int, h: Int): FloatArray {
        val radius = max(4, max(w, h) / 120)
        val out = guidedFilter(guide, mask, w, h, radius, 1e-4f)
        sharpen(out, 0.25f, 0.75f)
        return out
    }
}