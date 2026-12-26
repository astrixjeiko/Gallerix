package com.astrix.gallerix.ui.scan

import java.io.OutputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The maths of the document scanner: finding the page, working out its shape, evening out the light, and writing a PDF.
 * Nothing here is Android code; pictures are plain lists of ARGB pixels.
 */

/** A point; in the app always as a fraction (0 to 1) of the photo's width and height. */
data class Pt(val x: Float, val y: Float)

/** The four corners in the order top left, top right, bottom right, bottom left. */
val FullPage = listOf(Pt(0f, 0f), Pt(1f, 0f), Pt(1f, 1f), Pt(0f, 1f))

enum class ScanLook(val label: String) { AUTO("Colour"), GREY("Grey"), BW("B&W"), SOFT("Soft"), ORIGINAL("Original") }

/** True when the corners still make a proper four-sided shape (no crossing or folding in). */
fun isGoodQuad(q: List<Pt>): Boolean {
    for (i in 0 until 4) {
        val a = q[(i + 3) % 4]; val b = q[i]; val c = q[(i + 1) % 4]
        if ((b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x) <= 0.0005f) return false
    }
    return true
}

/** Makes a smaller copy by averaging, so its longer side is [long]. Returns the pixels, width and height. */
fun shrink(pixels: IntArray, width: Int, height: Int, long: Int): Triple<IntArray, Int, Int> {
    val k = min(1.0, long.toDouble() / max(width, height))
    val w = max(8, (width * k).roundToInt())
    val h = max(8, (height * k).roundToInt())
    val r = IntArray(w * h); val g = IntArray(w * h); val b = IntArray(w * h); val n = IntArray(w * h)
    for (y in 0 until height) {
        val row = min(h - 1, (y.toLong() * h / height).toInt()) * w
        for (x in 0 until width) {
            val i = row + min(w - 1, (x.toLong() * w / width).toInt())
            val p = pixels[y * width + x]
            r[i] += p shr 16 and 255; g[i] += p shr 8 and 255; b[i] += p and 255; n[i]++
        }
    }
    val out = IntArray(w * h) { i ->
        val c = max(1, n[i])
        (255 shl 24) or (r[i] / c shl 16) or (g[i] / c shl 8) or (b[i] / c)
    }
    return Triple(out, w, h)
}

// ------------------------------------------------------------------ finding the page

private class Line(val t: Int, val r: Float)

private fun blur(g: FloatArray, w: Int, h: Int): FloatArray {
    val t = FloatArray(w * h); val out = FloatArray(w * h)
    for (y in 0 until h) for (x in 0 until w) {
        val i = y * w
        t[i + x] = g[i + max(0, x - 1)] + 2 * g[i + x] + g[i + min(w - 1, x + 1)]
    }
    for (y in 0 until h) for (x in 0 until w) {
        out[y * w + x] = (t[max(0, y - 1) * w + x] + 2 * t[y * w + x] + t[min(h - 1, y + 1) * w + x]) / 16f
    }
    return out
}

/**
 * Looks for the four edges of a page. [pixels] should be about 400 on the longer side (see [shrink]).
 * Returns null when nothing convincing is found.
 */
fun detectPage(pixels: IntArray, w: Int, h: Int): List<Pt>? {
    // brightness, and how colourful: a coloured card on a grey table differs mostly in the second
    val bright = FloatArray(w * h); val colour = FloatArray(w * h)
    for (i in 0 until w * h) {
        val p = pixels[i]
        val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255
        bright[i] = r * .299f + g * .587f + b * .114f
        colour[i] = (maxOf(r, g, b) - minOf(r, g, b)).toFloat()
    }
    val mag = FloatArray(w * h); val gx = FloatArray(w * h); val gy = FloatArray(w * h)
    for (plane in listOf(bright, colour)) {
        val g = blur(blur(plane, w, h), w, h)
        for (y in 2 until h - 2) for (x in 2 until w - 2) {
            val i = y * w + x
            val dx = g[i - w + 1] + 2 * g[i + 1] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - 1] - g[i + w - 1]
            val dy = g[i + w - 1] + 2 * g[i + w] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - w] - g[i - w + 1]
            val m = hypot(dx, dy)
            if (m > mag[i]) { mag[i] = m; gx[i] = dx; gy[i] = dy }
        }
    }
    val sorted = mag.copyOf().also { it.sort() }
    val threshold = sorted[(sorted.size * .90).toInt()].coerceIn(24f, 45f)

    // every strong edge pixel votes for the straight lines it could be part of
    val cs = DoubleArray(180) { cos(it * PI / 180) }
    val sn = DoubleArray(180) { sin(it * PI / 180) }
    val diag = ceil(hypot(w.toDouble(), h.toDouble())).toInt()
    val bins = diag + 1
    val votes = IntArray(180 * bins)
    for (y in 0 until h) for (x in 0 until w) {
        val i = y * w + x
        if (mag[i] < threshold) continue
        var angle = atan2(gy[i].toDouble(), gx[i].toDouble())
        if (angle < 0) angle += PI
        val t0 = (angle * 180 / PI).roundToInt()
        for (d in -4..4) {
            val t = (t0 + d + 180) % 180
            val rho = x * cs[t] + y * sn[t]
            votes[t * bins + ((rho + diag) / 2).roundToInt()]++
        }
    }
    val hor = ArrayList<Line>(); val ver = ArrayList<Line>()
    val fewest = min(w, h) * .12f
    for (round in 0 until 80) {
        var best = 0
        for (i in votes.indices) if (votes[i] > votes[best]) best = i
        if (votes[best] < fewest || (hor.size >= 12 && ver.size >= 12)) break
        val t = best / bins
        val r = (best % bins) * 2 - diag
        // wipe out this line's neighbours so the next one is a different line
        for (dt in -8..8) {
            var tt = t + dt; var rr = r
            if (tt < 0) { tt += 180; rr = -r } else if (tt >= 180) { tt -= 180; rr = -r }
            val c = ((rr + diag) / 2.0).roundToInt()
            for (j in max(0, c - 5)..min(bins - 1, c + 5)) votes[tt * bins + j] = 0
        }
        val group = if (t in 45 until 135) hor else ver
        if (group.size < 12) group.add(Line(t, r.toFloat()))
    }
    hor.sortBy { (it.r - w / 2.0 * cs[it.t]) / sn[it.t] }
    ver.sortBy { (it.r - h / 2.0 * sn[it.t]) / cs[it.t] }

    fun cross(a: Line, b: Line): Pt? {
        val det = cs[a.t] * sn[b.t] - cs[b.t] * sn[a.t]
        if (abs(det) < .3) return null
        return Pt(((a.r * sn[b.t] - b.r * sn[a.t]) / det).toFloat(), ((cs[a.t] * b.r - cs[b.t] * a.r) / det).toFloat())
    }

    /** How much of the side from p to q really lies on an edge running the same way. */
    fun support(p: Pt, q: Pt): Float {
        val dx = q.x - p.x; val dy = q.y - p.y
        val length = hypot(dx, dy)
        if (length < 8) return 0f
        val nx = -dy / length; val ny = dx / length
        var hit = 0
        for (s in 0 until 40) {
            val f = .04f + .92f * s / 39
            val px = p.x + dx * f; val py = p.y + dy * f
            for (o in intArrayOf(0, -1, 1, -2, 2)) {
                val x = (px + nx * o).roundToInt(); val y = (py + ny * o).roundToInt()
                if (x !in 0 until w || y !in 0 until h) continue
                val i = y * w + x
                if (mag[i] >= threshold * .6f && abs(gx[i] * nx + gy[i] * ny) >= .9f * mag[i]) { hit++; break }
            }
        }
        return hit / 40f
    }

    var best: List<Pt>? = null
    var bestScore = 0.0
    val known = HashMap<Pair<Pt, Pt>, Float>()
    for (i in hor.indices) for (j in i + 1 until hor.size) for (m in ver.indices) for (n in m + 1 until ver.size) {
        val q = listOfNotNull(
            cross(hor[i], ver[m]), cross(hor[i], ver[n]), cross(hor[j], ver[n]), cross(hor[j], ver[m])
        )
        if (q.size < 4) continue
        if (q.any { it.x < -.03f * w || it.x > 1.03f * w || it.y < -.03f * h || it.y > 1.03f * h }) continue
        var area = 0f
        var ok = true
        for (c in 0 until 4) {
            val p0 = q[(c + 3) % 4]; val p1 = q[c]; val p2 = q[(c + 1) % 4]
            area += p1.x * p2.y - p2.x * p1.y
            val ux = p0.x - p1.x; val uy = p0.y - p1.y; val vx = p2.x - p1.x; val vy = p2.y - p1.y
            val lu = hypot(ux, uy); val lv = hypot(vx, vy)
            if (lu < min(w, h) * .15f || lv < min(w, h) * .15f) { ok = false; break }
            if (abs((ux * vx + uy * vy) / (lu * lv)) > .7f) { ok = false; break }
            if ((p1.x - p0.x) * (p2.y - p1.y) - (p1.y - p0.y) * (p2.x - p1.x) <= 0) { ok = false; break }
        }
        if (!ok) continue
        val part = area / 2 / (w * h)
        if (part < .12f) continue
        val sides = FloatArray(4) { c -> known.getOrPut(q[c] to q[(c + 1) % 4]) { support(q[c], q[(c + 1) % 4]) } }
        val weakest = sides.min()
        val mean = sides.sum() / 4
        if (weakest < .3f || mean < .55f) continue
        val score = (mean * mean * (.5f + .5f * weakest)).toDouble() * part.toDouble().pow(.6)
        if (score > bestScore) { bestScore = score; best = q }
    }
    return best?.map { Pt((it.x / w).coerceIn(0f, 1f), (it.y / h).coerceIn(0f, 1f)) }
}

/**
 * The page's real width divided by its height, worked out from how the camera saw its corners
 * (a page held at an angle looks shorter than it is). Falls back to the plain side lengths.
 */
fun pageShape(q: List<Pt>, width: Int, height: Int): Float {
    val p = q.map { doubleArrayOf((it.x * width - width / 2f).toDouble(), (it.y * height - height / 2f).toDouble(), 1.0) }
    fun length(a: DoubleArray, b: DoubleArray) = hypot(a[0] - b[0], a[1] - b[1])
    val plain = (length(p[0], p[1]) + length(p[3], p[2])) / max(1.0, length(p[0], p[3]) + length(p[1], p[2]))
    fun cross(a: DoubleArray, b: DoubleArray) =
        doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
    fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    val m1 = p[0]; val m2 = p[1]; val m3 = p[3]; val m4 = p[2]
    val c14 = cross(m1, m4)
    val k2 = dot(c14, m3) / dot(cross(m2, m4), m3)
    val k3 = dot(c14, m2) / dot(cross(m3, m4), m2)
    val n2 = DoubleArray(3) { k2 * m2[it] - m1[it] }
    val n3 = DoubleArray(3) { k3 * m3[it] - m1[it] }
    if (!(abs(n2[2]) >= .02 && abs(n3[2]) >= .02)) return plain.toFloat()
    val focal2 = -(n2[0] * n3[0] + n2[1] * n3[1]) / (n2[2] * n3[2])
    val long = max(width, height).toDouble()
    if (!(focal2 > (.4 * long) * (.4 * long) && focal2 < (4 * long) * (4 * long))) return plain.toFloat()
    val shape = sqrt(
        ((n2[0] * n2[0] + n2[1] * n2[1]) / focal2 + n2[2] * n2[2]) /
                ((n3[0] * n3[0] + n3[1] * n3[1]) / focal2 + n3[2] * n3[2])
    )
    return (if (shape > plain * .7 && shape < plain * 1.4) shape else plain).toFloat()
}

// ------------------------------------------------------------------ light and colour

/** kind 0: largest, 1: smallest, 2: sum, in a square of radius [r] around every point. */
private fun window(src: FloatArray, w: Int, h: Int, r: Int, kind: Int): FloatArray {
    fun pass(from: FloatArray, sideways: Boolean): FloatArray {
        val out = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var v = if (kind == 0) -1e30f else if (kind == 1) 1e30f else 0f
            for (d in -r..r) {
                val s = if (sideways) from[y * w + (x + d).coerceIn(0, w - 1)] else from[(y + d).coerceIn(0, h - 1) * w + x]
                v = if (kind == 0) max(v, s) else if (kind == 1) min(v, s) else v + s
            }
            out[y * w + x] = v
        }
        return out
    }
    return pass(pass(src, false), true)
}

/** What the bare paper would look like everywhere on the page: a small picture of the light falling on it. */
private class Paper(val r: FloatArray, val g: FloatArray, val b: FloatArray, val w: Int, val h: Int)

private fun findPaper(pixels: IntArray, width: Int, height: Int): Paper {
    val (small, w, h) = shrink(pixels, width, height, 240)
    val n = w * h
    val radius = max(3, max(w, h) / 40)
    // largest then smallest removes dark writing and leaves the paper
    val channel = Array(3) { c ->
        val v = FloatArray(n) { (small[it] shr (16 - 8 * c) and 255).toFloat() }
        window(window(v, w, h, radius, 0), w, h, radius, 1)
    }
    // leave out pictures and coloured blocks: much darker than what is around them, or another colour than the paper
    val lum = FloatArray(n) { channel[0][it] * .299f + channel[1][it] * .587f + channel[2][it] * .114f }
    val around = window(lum, w, h, max(6, max(w, h) / 6), 0)
    val level = lum.copyOf().also { it.sort() }[(n * .6).toInt()]
    fun share(c: Int, i: Int) = channel[c][i] / max(1f, channel[0][i] + channel[1][i] + channel[2][i])
    val paperColour = FloatArray(3) { c ->
        val values = (0 until n).filter { lum[it] >= level }.map { share(c, it) }.sorted()
        values[values.size / 2]
    }
    val known = FloatArray(n) { i ->
        var off = 0f
        for (c in 0 until 3) off += abs(share(c, i) - paperColour[c])
        if (lum[i] >= .6f * around[i] && off < .09f) 1f else 0f
    }
    if (known.sum() < n * .08f) known.fill(1f)
    // fill the gaps from the paper around them
    val fill = max(3, max(w, h) / 30)
    var rounds = 0
    while (known.any { it < 1f } && rounds++ < 40) {
        val den = window(known, w, h, fill, 2)
        val nums = Array(3) { c -> window(FloatArray(n) { channel[c][it] * known[it] }, w, h, fill, 2) }
        for (i in 0 until n) if (known[i] < 1f && den[i] > 0f) {
            for (c in 0 until 3) channel[c][i] = nums[c][i] / den[i]
            known[i] = 1f
        }
    }
    val side = radius * 2
    val count = ((side * 2 + 1) * (side * 2 + 1)).toFloat()
    val smooth = Array(3) { c ->
        val s = window(channel[c], w, h, side, 2)
        FloatArray(n) { max(24f, s[it] / count) }
    }
    return Paper(smooth[0], smooth[1], smooth[2], w, h)
}

/**
 * Changes [pixels] in place. [strength] 0 to 1 (how hard the clean-up is), [brightness] and [contrast] -1 to 1.
 */
fun enhancePage(
    pixels: IntArray, width: Int, height: Int,
    look: ScanLook, strength: Float, brightness: Float, contrast: Float, sharpen: Boolean
) {
    val paper = if (look == ScanLook.ORIGINAL) null else findPaper(pixels, width, height)
    val low = .05f + .3f * strength
    val span = max(.05f, (.95f - .1f * strength) - low)
    val mid = .62f + .28f * strength
    val push = 1f + contrast * .6f
    fun finish(v: Float): Int = (((v - .5f) * push + .5f + brightness * .25f) * 255f).roundToInt().coerceIn(0, 255)

    for (y in 0 until height) {
        var top = 0; var bottom = 0; var fy = 0f
        if (paper != null) {
            val sy = ((y + .5f) * paper.h / height - .5f).coerceIn(0f, paper.h - 1f)
            top = sy.toInt(); bottom = min(paper.h - 1, top + 1); fy = sy - top
        }
        for (x in 0 until width) {
            val i = y * width + x
            val p = pixels[i]
            var r = (p shr 16 and 255) / 255f
            var g = (p shr 8 and 255) / 255f
            var b = (p and 255) / 255f
            if (paper != null) {
                val sx = ((x + .5f) * paper.w / width - .5f).coerceIn(0f, paper.w - 1f)
                val left = sx.toInt(); val right = min(paper.w - 1, left + 1); val fx = sx - left
                fun at(a: FloatArray): Float {
                    val t = a[top * paper.w + left] * (1 - fx) + a[top * paper.w + right] * fx
                    val u = a[bottom * paper.w + left] * (1 - fx) + a[bottom * paper.w + right] * fx
                    return (t * (1 - fy) + u * fy) / 255f
                }
                r /= at(paper.r); g /= at(paper.g); b /= at(paper.b)
                val lum = r * .299f + g * .587f + b * .114f
                when (look) {
                    ScanLook.AUTO -> {
                        r = ((r - low) / span).coerceIn(0f, 1f)
                        g = ((g - low) / span).coerceIn(0f, 1f)
                        b = ((b - low) / span).coerceIn(0f, 1f)
                    }
                    ScanLook.GREY -> { r = ((lum - low) / span).coerceIn(0f, 1f); g = r; b = r }
                    ScanLook.BW -> {
                        val t = ((lum - (mid - .08f)) / .16f).coerceIn(0f, 1f)
                        r = t * t * (3 - 2 * t); g = r; b = r
                    }
                    else -> {
                        // Soft: only the shadows and the colour of the light are taken out
                        r = min(1f, r * .94f); g = min(1f, g * .94f); b = min(1f, b * .94f)
                    }
                }
            }
            pixels[i] = (255 shl 24) or (finish(r) shl 16) or (finish(g) shl 8) or finish(b)
        }
    }
    if (sharpen) sharpenPixels(pixels, width, height)
}

private fun sharpenPixels(pixels: IntArray, width: Int, height: Int) {
    var above = pixels.copyOfRange(0, width)
    for (y in 1 until height - 1) {
        val row = pixels.copyOfRange(y * width, (y + 1) * width)
        for (x in 1 until width - 1) {
            var out = 255 shl 24
            for (shift in intArrayOf(16, 8, 0)) {
                val c = row[x] shr shift and 255
                val around = (above[x] shr shift and 255) + (pixels[(y + 1) * width + x] shr shift and 255) +
                        (row[x - 1] shr shift and 255) + (row[x + 1] shr shift and 255)
                out = out or (((c + (c * 4 - around) * .2f).roundToInt().coerceIn(0, 255)) shl shift)
            }
            pixels[y * width + x] = out
        }
        above = row
    }
}

// ------------------------------------------------------------------ PDF

/** A small PDF writer: each page is one JPEG picture, stored as it is, so the file stays small. */
class PdfWriter(private val out: OutputStream) {
    private var written = 0L
    private val offsets = HashMap<Int, Long>()
    private val pages = ArrayList<Int>()
    private var next = 3   // 1 is the catalog, 2 the list of pages

    init { text("%PDF-1.4\n") }

    private fun bytes(b: ByteArray) { out.write(b); written += b.size }
    private fun text(s: String) = bytes(s.toByteArray(Charsets.US_ASCII))
    private fun start(id: Int) { offsets[id] = written; text("$id 0 obj\n") }
    private fun num(v: Float) = String.format(Locale.US, "%.2f", v)

    /** The page is [pageW] by [pageH] points; the picture is fitted in the middle of it. */
    fun addPage(jpeg: ByteArray, imageW: Int, imageH: Int, pageW: Float, pageH: Float) {
        val image = next++; val content = next++; val page = next++
        start(image)
        text("<< /Type /XObject /Subtype /Image /Width $imageW /Height $imageH /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpeg.size} >>\nstream\n")
        bytes(jpeg)
        text("\nendstream\nendobj\n")
        val k = min(pageW / imageW, pageH / imageH)
        val w = imageW * k; val h = imageH * k
        val draw = "q ${num(w)} 0 0 ${num(h)} ${num((pageW - w) / 2)} ${num((pageH - h) / 2)} cm /Im Do Q"
        start(content)
        text("<< /Length ${draw.length} >>\nstream\n$draw\nendstream\nendobj\n")
        start(page)
        text("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${num(pageW)} ${num(pageH)}] /Resources << /XObject << /Im $image 0 R >> >> /Contents $content 0 R >>\nendobj\n")
        pages.add(page)
    }

    fun finish() {
        start(1); text("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        start(2); text("<< /Type /Pages /Kids [${pages.joinToString(" ") { "$it 0 R" }}] /Count ${pages.size} >>\nendobj\n")
        val table = written
        text("xref\n0 $next\n0000000000 65535 f \n")
        for (id in 1 until next) text(String.format(Locale.US, "%010d 00000 n \n", offsets[id]))
        text("trailer\n<< /Size $next /Root 1 0 R >>\nstartxref\n$table\n%%EOF\n")
        out.flush()
    }
}