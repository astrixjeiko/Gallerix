package com.astrix.gallerix.ui.enhance

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Details
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.createBitmap
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.EditorFrame
import com.astrix.gallerix.ui.components.EditorToolBar
import com.astrix.gallerix.ui.components.EditorTopBar
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.TabSpec
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.overlay.Card
import com.astrix.gallerix.ui.overlay.Key
import com.astrix.gallerix.ui.overlay.NoRipple
import com.astrix.gallerix.ui.overlay.loadPicture
import com.astrix.gallerix.ui.theme.gallerix
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/** Every slider is -1..1 (fade, vignette and feather are 0..1). */
private class Edits {
    var exposure by mutableFloatStateOf(0f)
    var brightness by mutableFloatStateOf(0f)
    var contrast by mutableFloatStateOf(0f)
    var saturation by mutableFloatStateOf(0f)
    var vibrance by mutableFloatStateOf(0f)
    var warmth by mutableFloatStateOf(0f)
    var tint by mutableFloatStateOf(0f)
    var fade by mutableFloatStateOf(0f)
    var vignette by mutableFloatStateOf(0f)
    var feather by mutableFloatStateOf(0.6f)
    var filter by mutableIntStateOf(0)
    var intensity by mutableFloatStateOf(0.75f)
    var sharpen by mutableFloatStateOf(0f)
    var clarity by mutableFloatStateOf(0f)
    var noise by mutableFloatStateOf(0f)
    var blur by mutableFloatStateOf(0f)
    var grain by mutableFloatStateOf(0f)
    var highlights by mutableFloatStateOf(0f)
    var shadows by mutableFloatStateOf(0f)
    var whites by mutableFloatStateOf(0f)
    var blacks by mutableFloatStateOf(0f)
    var c1 by mutableFloatStateOf(0.25f)
    var c2 by mutableFloatStateOf(0.5f)
    var c3 by mutableFloatStateOf(0.75f)
    var glow by mutableFloatStateOf(0f)
    var teeth by mutableFloatStateOf(0f)
    var eyes by mutableFloatStateOf(0f)
    var redEye by mutableStateOf(false)
    var faces by mutableStateOf<List<FaceShapes>>(emptyList())
    /** Focus blur: 0 off, 1 radial, 2 linear; the clear spot is (fx, fy) */
    var focus by mutableIntStateOf(0)
    var focusAmount by mutableFloatStateOf(0.7f)
    var focusSize by mutableFloatStateOf(0.35f)
    var focusFeather by mutableFloatStateOf(0.5f)
    var focusAngle by mutableFloatStateOf(0f)
    var fx by mutableFloatStateOf(0.5f)
    var fy by mutableFloatStateOf(0.5f)
    /** Colour mix: for each of 8 colours, hue, saturation and brightness, -1..1 */
    val mix = mutableStateListOf<Float>().apply { repeat(24) { add(0f) } }
    val strokes = mutableStateListOf<Stroke>()

    val changed get() = exposure != 0f || brightness != 0f || contrast != 0f || saturation != 0f || vibrance != 0f ||
            warmth != 0f || tint != 0f || fade != 0f || vignette != 0f || filter != 0 ||
            sharpen != 0f || clarity != 0f || noise != 0f || blur != 0f || grain != 0f || strokes.isNotEmpty() ||
            highlights != 0f || shadows != 0f || whites != 0f || blacks != 0f || curved || glow != 0f || focus != 0 || teeth != 0f || eyes != 0f || redEye ||
            mix.any { it != 0f }

    val curved get() = c1 != 0.25f || c2 != 0.5f || c3 != 0.75f

    fun reset() {
        exposure = 0f; brightness = 0f; contrast = 0f; saturation = 0f; vibrance = 0f
        warmth = 0f; tint = 0f; fade = 0f; vignette = 0f; feather = 0.6f; filter = 0; intensity = 0.75f
        sharpen = 0f; clarity = 0f; noise = 0f; blur = 0f; grain = 0f; strokes.clear()
        highlights = 0f; shadows = 0f; whites = 0f; blacks = 0f; c1 = 0.25f; c2 = 0.5f; c3 = 0.75f
        glow = 0f; teeth = 0f; eyes = 0f; redEye = false; focus = 0; focusAmount = 0.7f; focusSize = 0.35f; focusFeather = 0.5f; focusAngle = 0f; fx = 0.5f; fy = 0.5f
        for (n in mix.indices) mix[n] = 0f
    }
}

private fun cm(block: ColorMatrix.() -> Unit) = ColorMatrix().apply(block).array.copyOf()

private fun scale(r: Float, g: Float, b: Float) = cm { setScale(r, g, b, 1f) }

private fun contrastOf(k: Float) = floatArrayOf(k, 0f, 0f, 0f, 127.5f * (1 - k), 0f, k, 0f, 0f, 127.5f * (1 - k), 0f, 0f, k, 0f, 127.5f * (1 - k), 0f, 0f, 0f, 1f, 0f)

private fun satOf(s: Float) = cm { setSaturation(s) }

private val Filters: List<Pair<String, FloatArray>> = listOf(
    "Original" to cm { },
    "Natural" to contrastOf(1.08f),
    "Vivid" to ColorMatrix(satOf(1.5f)).apply { postConcat(ColorMatrix(contrastOf(1.12f))) }.array.copyOf(),
    "Warm" to scale(1.12f, 1.02f, 0.88f),
    "Cool" to scale(0.9f, 1.0f, 1.12f),
    "Film" to ColorMatrix(scale(1.08f, 1f, 0.92f)).apply { postConcat(ColorMatrix(contrastOf(0.9f))); postConcat(ColorMatrix(satOf(0.85f))) }.array.copyOf(),
    "Fade" to floatArrayOf(0.8f, 0f, 0f, 0f, 30f, 0f, 0.8f, 0f, 0f, 30f, 0f, 0f, 0.8f, 0f, 30f, 0f, 0f, 0f, 1f, 0f),
    "Mono" to satOf(0f),
    "Noir" to ColorMatrix(satOf(0f)).apply { postConcat(ColorMatrix(contrastOf(1.4f))) }.array.copyOf()
)

private fun blend(preset: FloatArray, amount: Float): FloatArray {
    val identity = cm { }
    return FloatArray(20) { identity[it] + (preset[it] - identity[it]) * amount }
}

/** One matrix for all colour edits: the same numbers are used on screen and in the saved file. */
private fun matrixOf(e: Edits): FloatArray {
    val m = ColorMatrix()
    val ev = 2f.pow(e.exposure * 1.5f)
    m.postConcat(ColorMatrix().apply { setScale(ev, ev, ev, 1f) })
    m.postConcat(ColorMatrix(contrastOf(1f + e.contrast * 0.6f)))
    val lift = e.brightness * 70f
    m.postConcat(ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, lift, 0f, 1f, 0f, 0f, lift, 0f, 0f, 1f, 0f, lift, 0f, 0f, 0f, 1f, 0f)))
    m.postConcat(ColorMatrix(satOf((1f + e.saturation + e.vibrance * 0.5f).coerceAtLeast(0f))))
    m.postConcat(ColorMatrix(scale(1f + e.warmth * 0.2f, 1f - e.tint * 0.15f, 1f - e.warmth * 0.2f)))
    val f = e.fade * 0.3f
    m.postConcat(ColorMatrix(floatArrayOf(1 - f, 0f, 0f, 0f, f * 120f, 0f, 1 - f, 0f, 0f, f * 120f, 0f, 0f, 1 - f, 0f, f * 120f, 0f, 0f, 0f, 1f, 0f)))
    m.postConcat(ColorMatrix(blend(Filters[e.filter].second, e.intensity)))
    return m.array.copyOf()
}

/** A soft copy of the picture: halved `steps` times, then stretched back. Bigger pictures get more steps. */
/** The tone curve: a smooth line through (0,0), three movable points at 1/4, 1/2 and 3/4, and (1,1). */
private fun curveAt(e: Edits, x: Float): Float {
    val pts = floatArrayOf(0f, e.c1, e.c2, e.c3, 1f)
    val seg = minOf(3, (x * 4).toInt())
    val u = x * 4 - seg
    val p0 = pts[maxOf(seg - 1, 0)]; val p1 = pts[seg]; val p2 = pts[seg + 1]; val p3 = pts[minOf(seg + 2, 4)]
    val y = 0.5f * (2 * p1 + (-p0 + p2) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u * u + (-p0 + 3 * p1 - 3 * p2 + p3) * u * u * u)
    return y.coerceIn(0f, 1f)
}

private val BandCenters = floatArrayOf(0f, 30f, 60f, 120f, 180f, 240f, 280f, 320f)
private val BandNames = listOf("Red", "Orange", "Yellow", "Green", "Aqua", "Blue", "Purple", "Magenta")
private val BandColors = listOf(0xFFFF4D4D, 0xFFFF9A3D, 0xFFF5D84A, 0xFF4CC15A, 0xFF3CC8C8, 0xFF4D7DFF, 0xFF9A5CFF, 0xFFE04DB5)

/** Shifts the hue, saturation and brightness of one pixel, by how close its colour is to each of the 8 colours. */
private fun colorMix(pixel: Int, m: List<Float>, hsv: FloatArray): Int {
    android.graphics.Color.colorToHSV(pixel, hsv)
    if (hsv[1] < 0.06f) return pixel
    var dh = 0f; var ds = 0f; var dl = 0f
    for (b in 0 until 8) {
        val w = 1f - kotlin.math.abs(((hsv[0] - BandCenters[b] + 540f) % 360f) - 180f) / 40f
        if (w > 0f) { dh += w * m[b * 3] * 30f; ds += w * m[b * 3 + 1]; dl += w * m[b * 3 + 2] * 0.25f }
    }
    hsv[0] = (hsv[0] + dh + 360f) % 360f
    hsv[1] = (hsv[1] * (1f + ds)).coerceIn(0f, 1f)
    hsv[2] = (hsv[2] + dl).coerceIn(0f, 1f)
    return android.graphics.Color.HSVToColor(hsv)
}

/** How blurred a pixel is for focus blur: 0 inside the clear area, 1 well outside it. */
private fun focusWeight(e: Edits, px: Int, py: Int, w: Int, h: Int): Float {
    val dx = px - e.fx * w
    val dy = py - e.fy * h
    val d = if (e.focus == 1) hypot(dx, dy) / w else {
        val a = Math.toRadians(e.focusAngle * 180.0).toFloat()
        kotlin.math.abs(-dx * kotlin.math.sin(a) + dy * kotlin.math.cos(a)) / w
    }
    val t = ((d - (0.05f + 0.45f * e.focusSize)) / (0.02f + 0.3f * e.focusFeather)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

private fun blurPixels(src: Bitmap, steps: Int): IntArray {
    val w = src.width
    val h = src.height
    var b = src
    repeat(steps + kotlin.math.log2(w / 1600f).roundToInt().coerceAtLeast(0)) {
        val next = Bitmap.createScaledBitmap(b, maxOf(1, b.width / 2), maxOf(1, b.height / 2), true)
        if (b !== src) b.recycle()
        b = next
    }
    val back = Bitmap.createScaledBitmap(b, w, h, true)
    val out = IntArray(w * h)
    back.getPixels(out, 0, w, 0, 0, w, h)
    if (b !== src) b.recycle()
    if (back !== b) back.recycle()
    return out
}

/** The mouth opening and the eyes of each face, as fractions of the picture. */
private class FaceShapes(val mouth: List<Offset>, val eyes: List<List<Offset>>)

private fun hull(points: List<Offset>): List<Offset> {
    if (points.size < 3) return points
    val p = points.sortedWith(compareBy({ it.x }, { it.y }))
    fun cross(o: Offset, a: Offset, b: Offset) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
    val lower = ArrayList<Offset>()
    for (q in p) { while (lower.size >= 2 && cross(lower[lower.size - 2], lower.last(), q) <= 0) lower.removeAt(lower.lastIndex); lower.add(q) }
    val upper = ArrayList<Offset>()
    for (q in p.reversed()) { while (upper.size >= 2 && cross(upper[upper.size - 2], upper.last(), q) <= 0) upper.removeAt(upper.lastIndex); upper.add(q) }
    lower.removeAt(lower.lastIndex); upper.removeAt(upper.lastIndex)
    return lower + upper
}

private suspend fun findFaces(bmp: Bitmap): List<FaceShapes> = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
    val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).build()
    )
    fun shape(face: com.google.mlkit.vision.face.Face, type: Int) =
        face.getContour(type)?.points.orEmpty().map { Offset(it.x / bmp.width, it.y / bmp.height) }
    detector.process(InputImage.fromBitmap(bmp, 0))
        .addOnSuccessListener { found ->
            cont.resume(found.map { f ->
                FaceShapes(
                    hull(shape(f, FaceContour.UPPER_LIP_BOTTOM) + shape(f, FaceContour.LOWER_LIP_TOP)),
                    listOf(FaceContour.LEFT_EYE, FaceContour.RIGHT_EYE).map { hull(shape(f, it)) }
                )
            })
            detector.close()
        }
        .addOnFailureListener { cont.resume(emptyList()); detector.close() }
}

/** A soft white shape for each polygon, as 0..255, at a size of at most 1024 across. */
private fun faceMask(shapes: List<List<Offset>>, mw: Int, mh: Int): IntArray {
    val bmp = createBitmap(mw, mh)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        maskFilter = android.graphics.BlurMaskFilter(2f, android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    shapes.filter { it.size >= 3 }.forEach { poly ->
        val path = android.graphics.Path()
        poly.forEachIndexed { n, p -> if (n == 0) path.moveTo(p.x * mw, p.y * mh) else path.lineTo(p.x * mw, p.y * mh) }
        path.close()
        canvas.drawPath(path, paint)
    }
    val out = IntArray(mw * mh)
    bmp.getPixels(out, 0, mw, 0, 0, mw, mh)
    for (i in out.indices) out[i] = out[i] ushr 24
    bmp.recycle()
    return out
}

/** Teeth whitening, brighter eyes and red-eye removal, only inside the detected mouth and eyes. */
private fun faceFix(src: Bitmap, e: Edits, faces: List<FaceShapes>): Bitmap {
    if (faces.isEmpty() || (e.teeth == 0f && e.eyes == 0f && !e.redEye)) return src
    val w = src.width
    val h = src.height
    val mw = minOf(w, 1024)
    val mh = maxOf(1, h * mw / w)
    val teethMask = faceMask(faces.map { it.mouth }, mw, mh)
    val eyeMask = faceMask(faces.flatMap { it.eyes }, mw, mh)
    val px = IntArray(w * h)
    src.getPixels(px, 0, w, 0, 0, w, h)
    for (y in 0 until h) for (x in 0 until w) {
        val m = (y * mh / h) * mw + x * mw / w
        val mt = teethMask[m]
        val me = eyeMask[m]
        if (mt == 0 && me == 0) continue
        val i = y * w + x
        var r = ((px[i] shr 16) and 255).toFloat()
        var g = ((px[i] shr 8) and 255).toFloat()
        var b = (px[i] and 255).toFloat()
        val lum = (r + g + b) / 3f
        if (mt > 0 && e.teeth > 0f) {
            // only the bright, whitish parts: shadows between teeth and the lips stay as they were
            val k = mt / 255f * e.teeth * ((lum - 90f) / 50f).coerceIn(0f, 1f) * 0.8f
            val target = lum * 1.1f + 25f
            r += (target - r) * k; g += (target - g) * k; b += (target - b) * k
        }
        if (me > 0) {
            if (e.eyes > 0f) {
                val k = me / 255f * e.eyes * ((lum - 100f) / 40f).coerceIn(0f, 1f) * 35f
                r += k; g += k; b += k
            }
            if (e.redEye && r > 1.4f * maxOf(g, b) + 10f && r > 70f) r += ((g + b) / 2f * 0.9f - r) * (me / 255f)
        }
        px[i] = (0xFF shl 24) or (r.coerceIn(0f, 255f).toInt() shl 16) or (g.coerceIn(0f, 255f).toInt() shl 8) or b.coerceIn(0f, 255f).toInt()
    }
    return createBitmap(w, h).also { it.setPixels(px, 0, w, 0, 0, w, h) }
}

private class HistoryItem(val label: String, val value: String, val clear: () -> Unit)

private val Tools = listOf("Heal", "Smooth", "Blur", "Sharpen", "Dodge", "Burn", "Restore")

/** One brush stroke. Points and size are fractions of the picture, so the saved file gets the same stroke. */
private class Stroke(val tool: Int, val size: Float, val hardness: Float, val strength: Float, val points: List<Offset>)

private fun retouch(src: Bitmap, strokes: List<Stroke>): Bitmap {
    if (strokes.isEmpty()) return src
    val w = src.width
    val h = src.height
    val orig = IntArray(w * h)
    src.getPixels(orig, 0, w, 0, 0, w, h)
    val cur = orig.copyOf()
    val maps = HashMap<Int, IntArray>()
    for (st in strokes) {
        val r = st.size * w
        val ref = when (st.tool) { 0, 2 -> 3; 1 -> 1; 3 -> 2; else -> 0 }.let { if (it > 0) maps.getOrPut(it) { blurPixels(src, it) } else orig }
        // walk along the stroke, a stamp every quarter of the brush
        val stamps = ArrayList<Offset>()
        st.points.forEachIndexed { n, p ->
            if (n == 0) stamps.add(Offset(p.x * w, p.y * h)) else {
                val a = Offset(st.points[n - 1].x * w, st.points[n - 1].y * h)
                val b = Offset(p.x * w, p.y * h)
                val count = maxOf(1, ceil((b - a).getDistance() / (r * 0.25f).toDouble()).toInt())
                for (i in 1..count) stamps.add(a + (b - a) * (i / count.toFloat()))
            }
        }
        for (c in stamps) {
            val x0 = maxOf(0, (c.x - r).toInt()); val x1 = minOf(w - 1, (c.x + r).toInt())
            val y0 = maxOf(0, (c.y - r).toInt()); val y1 = minOf(h - 1, (c.y + r).toInt())
            for (y in y0..y1) for (x in x0..x1) {
                val d = hypot(x - c.x, y - c.y)
                if (d >= r) continue
                val edge = r * st.hardness
                val k = (if (d <= edge) 1f else 1f - (d - edge) / (r - edge + 0.001f)) * st.strength * (if (st.tool == 0) 1f else 0.35f)
                val i = y * w + x
                var packed = 0xFF shl 24
                for (shift in intArrayOf(16, 8, 0)) {
                    val v = ((cur[i] shr shift) and 255).toFloat()
                    val q = ((ref[i] shr shift) and 255).toFloat()
                    val n = when (st.tool) {
                        3 -> v + k * 1.2f * (v - q)
                        4 -> v + k * 30f
                        5 -> v - k * 30f
                        else -> v + (q - v) * k
                    }
                    packed = packed or (n.coerceIn(0f, 255f).toInt() shl shift)
                }
                cur[i] = packed
            }
        }
    }
    return createBitmap(w, h).also { it.setPixels(cur, 0, w, 0, 0, w, h) }
}

/** Sharpen, clarity, noise reduction, blur and grain. Sizes follow the picture's width, so the preview and the saved file match. */
private fun detail(src: Bitmap, e: Edits): Bitmap {
    val toned = e.highlights != 0f || e.shadows != 0f || e.whites != 0f || e.blacks != 0f || e.curved || e.mix.any { it != 0f }
    if (e.sharpen == 0f && e.clarity == 0f && e.noise == 0f && e.blur == 0f && e.grain == 0f && e.glow == 0f && !(e.focus != 0 && e.focusAmount > 0f) && !toned) return src
    // tone curve: each of the four sliders moves its own part of the brightness range
    val lut = if (!(e.highlights != 0f || e.shadows != 0f || e.whites != 0f || e.blacks != 0f || e.curved)) null else IntArray(256) { v ->
        val t = curveAt(e, v / 255f)
        (t * 255f + e.shadows * 80f * (1 - t) * (1 - t) + e.highlights * 80f * t * t +
                e.whites * 50f * t.pow(4) + e.blacks * 50f * (1 - t).pow(4)).coerceIn(0f, 255f).toInt()
    }
    val w = src.width
    val h = src.height
    fun blurred(steps: Int) = blurPixels(src, steps)
    val o = IntArray(w * h)
    src.getPixels(o, 0, w, 0, 0, w, h)
    val noiseMap = if (e.noise > 0f) blurred(1) else null
    val sharpMap = if (e.sharpen > 0f) blurred(2) else null
    val clearMap = if (e.clarity > 0f) blurred(4) else null
    val blurMap = if (e.blur > 0f) blurred(4) else null
    val random = java.util.Random(7)
    val mixed = e.mix.toList()
    val mixOn = mixed.any { it != 0f }
    val hsv = FloatArray(3)
    val glowMap = if (e.glow > 0f) blurred(4) else null
    val focusMap = if (e.focus != 0 && e.focusAmount > 0f) blurred(4) else null
    val out = IntArray(w * h)
    for (i in o.indices) {
        val grainNow = if (e.grain > 0f) (random.nextFloat() - 0.5f) * 90f * e.grain else 0f
        val focusNow = if (focusMap != null) focusWeight(e, i % w, i / w, w, h) * e.focusAmount else 0f
        var packed = 0xFF shl 24
        for (shift in intArrayOf(16, 8, 0)) {
            val v = ((o[i] shr shift) and 255).toFloat()
            var x = v
            noiseMap?.let { x += (((it[i] shr shift) and 255) - x) * e.noise }
            sharpMap?.let { x += e.sharpen * 1.5f * (v - ((it[i] shr shift) and 255)) }
            clearMap?.let { x += e.clarity * (v - ((it[i] shr shift) and 255)) }
            blurMap?.let { x += (((it[i] shr shift) and 255) - x) * e.blur }
            focusMap?.let { x += (((it[i] shr shift) and 255) - x) * focusNow }
            glowMap?.let {
                val q = ((it[i] shr shift) and 255).toFloat()
                x += e.glow * ((255f - (255f - v) * (255f - q) / 255f) - x)
            }
            x += grainNow
            lut?.let { x = it[x.coerceIn(0f, 255f).toInt()].toFloat() }
            packed = packed or (x.coerceIn(0f, 255f).toInt() shl shift)
        }
        if (mixOn) packed = colorMix(packed, mixed, hsv)
        out[i] = packed
    }
    return createBitmap(w, h).also { it.setPixels(out, 0, w, 0, 0, w, h) }
}

private fun render(context: Context, uri: Uri, e: Edits, format: Int, quality: Int): Boolean {
    val original = loadPicture(context, uri, 4096) ?: return false
    val src = detail(faceFix(retouch(original, e.strokes), e, e.faces), e)
    val out = createBitmap(src.width, src.height)
    val canvas = Canvas(out)
    canvas.drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(matrixOf(e))) })
    if (e.vignette > 0f) {
        val inner = 0.8f * (1f - e.feather)
        val shader = RadialGradient(
            out.width / 2f, out.height / 2f, hypot(out.width / 2f, out.height / 2f),
            intArrayOf(0, 0, android.graphics.Color.argb((e.vignette * 255).toInt(), 0, 0, 0)),
            floatArrayOf(0f, inner, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawPaint(Paint().apply { this.shader = shader })
    }
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "Gallerix_${System.currentTimeMillis()}." + listOf("jpg", "png", "webp")[format])
        put(MediaStore.MediaColumns.MIME_TYPE, listOf("image/jpeg", "image/png", "image/webp")[format])
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Gallerix")
    }
    val resolver = context.contentResolver
    val target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    return try {
        val ok = resolver.openOutputStream(target)?.use { out.compress(
            when (format) {
                0 -> Bitmap.CompressFormat.JPEG
                1 -> Bitmap.CompressFormat.PNG
                else -> Bitmap.CompressFormat.WEBP_LOSSY
            }, quality, it
        ) } == true
        if (!ok) resolver.delete(target, null, null)
        ok
    } catch (_: Exception) {
        resolver.delete(target, null, null)
        false
    }
}

@Composable
fun EnhanceScreen(vm: MediaViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val item = vm.editorItem ?: return
    val photo by produceState<Bitmap?>(null, item) { value = withContext(Dispatchers.IO) { loadPicture(context, item.uri, 1600) } }
    val e = remember { Edits() }
    var tab by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    var split by remember { mutableStateOf(false) }
    var splitAt by remember { mutableFloatStateOf(0.5f) }
    var tool by remember { mutableIntStateOf(0) }
    var detected by remember { mutableStateOf(false) }
    // faces are looked for once, the first time the Retouch tab is opened
    LaunchedEffect(photo, tab) {
        val bmp = photo
        if (tab == 4 && !detected && bmp != null) {
            e.faces = findFaces(bmp)
            detected = true
        }
    }
    var brush by remember { mutableFloatStateOf(0.4f) }
    var hardness by remember { mutableFloatStateOf(0.5f) }
    var power by remember { mutableFloatStateOf(0.8f) }
    var live by remember { mutableStateOf<List<Offset>>(emptyList()) }
    fun finish(points: List<Offset>) {
        if (points.isNotEmpty()) e.strokes.add(Stroke(tool, 0.015f + 0.085f * brush, hardness, power, points))
        live = emptyList()
    }
    var saving by remember { mutableStateOf(false) }
    // the slow edits are redone a moment after the slider stops, off the main thread
    var processed by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(photo, e.sharpen, e.clarity, e.noise, e.blur, e.grain, e.strokes.size, e.highlights, e.shadows, e.whites, e.blacks, e.c1, e.c2, e.c3, e.glow, e.mix.toList(),
        e.focus, e.focusAmount, e.focusSize, e.focusFeather, e.focusAngle, e.fx, e.fy,
        e.teeth, e.eyes, e.redEye, e.faces) {
        val bmp = photo ?: return@LaunchedEffect
        delay(150.milliseconds)
        processed = withContext(Dispatchers.Default) { detail(faceFix(retouch(bmp, e.strokes.toList()), e, e.faces), e) }
    }
    val filter = ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(matrixOf(e)))

    var showExport by remember { mutableStateOf(false) }
    var format by remember { mutableIntStateOf(0) }
    var quality by remember { mutableIntStateOf(92) }
    var showHistory by remember { mutableStateOf(false) }
    // everything that is not at its starting value, each with a way to undo just that one
    val history = buildList {
        fun slider(name: String, v: Float, clear: () -> Unit) {
            if (v != 0f) add(HistoryItem(name, (if (v > 0) "+" else "") + (v * 100).roundToInt(), clear))
        }
        if (e.filter != 0) add(HistoryItem("Filter \u00B7 ${Filters[e.filter].first}", "${(e.intensity * 100).roundToInt()}") { e.filter = 0 })
        slider("Exposure", e.exposure) { e.exposure = 0f }
        slider("Brightness", e.brightness) { e.brightness = 0f }
        slider("Contrast", e.contrast) { e.contrast = 0f }
        slider("Highlights", e.highlights) { e.highlights = 0f }
        slider("Shadows", e.shadows) { e.shadows = 0f }
        slider("Whites", e.whites) { e.whites = 0f }
        slider("Blacks", e.blacks) { e.blacks = 0f }
        slider("Saturation", e.saturation) { e.saturation = 0f }
        slider("Vibrance", e.vibrance) { e.vibrance = 0f }
        slider("Warmth", e.warmth) { e.warmth = 0f }
        slider("Tint", e.tint) { e.tint = 0f }
        if (e.curved) add(HistoryItem("Curves", "") { e.c1 = 0.25f; e.c2 = 0.5f; e.c3 = 0.75f })
        for (b in 0 until 8) if ((0..2).any { e.mix[b * 3 + it] != 0f }) {
            add(HistoryItem("Color mix \u00B7 ${BandNames[b]}", "") { for (k in 0..2) e.mix[b * 3 + k] = 0f })
        }
        slider("Sharpen", e.sharpen) { e.sharpen = 0f }
        slider("Clarity", e.clarity) { e.clarity = 0f }
        slider("Noise reduction", e.noise) { e.noise = 0f }
        slider("Vignette", e.vignette) { e.vignette = 0f }
        slider("Fade", e.fade) { e.fade = 0f }
        slider("Glow", e.glow) { e.glow = 0f }
        slider("Teeth whitening", e.teeth) { e.teeth = 0f }
        slider("Brighter eyes", e.eyes) { e.eyes = 0f }
        if (e.redEye) add(HistoryItem("Red-eye removal", "") { e.redEye = false })
        if (e.focus != 0) add(HistoryItem("Focus blur \u00B7 ${if (e.focus == 1) "Radial" else "Linear"}", "${(e.focusAmount * 100).roundToInt()}") { e.focus = 0 })
        slider("Blur", e.blur) { e.blur = 0f }
        slider("Grain", e.grain) { e.grain = 0f }
        e.strokes.forEachIndexed { n, st -> add(HistoryItem("Retouch \u00B7 ${Tools[st.tool]}", "") { e.strokes.removeAt(n) }) }
    }
    fun doSave() {
        saving = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { render(context, item.uri, e, format, quality) }
            saving = false
            Toast.makeText(context, if (ok) "Saved a copy" else "Could not save", Toast.LENGTH_SHORT).show()
            if (ok) onClose()
        }
    }

    CompositionLocalProvider(LocalIndication provides NoRipple) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                EditorTopBar(
                    "Enhance", "Export",
                    onSave = { showExport = true },
                    onClose = onClose,
                    onUndo = { if (e.strokes.isNotEmpty()) e.strokes.removeAt(e.strokes.lastIndex) },
                    undoEnabled = e.strokes.isNotEmpty(),
                    saveEnabled = !saving && photo != null && e.changed
                )
                EditorFrame(Modifier.weight(1f)) {
                    photo?.let { bmp ->
                        Box(
                            Modifier.aspectRatio(bmp.width.toFloat() / bmp.height)
                                .then(
                                    if (tab != 4) Modifier else Modifier
                                        .pointerInput(Unit) { detectTapGestures { finish(listOf(Offset(it.x / size.width, it.y / size.height))) } }
                                        .pointerInput(Unit) {
                                            detectDragGestures(
                                                onDragStart = { live = listOf(Offset(it.x / size.width, it.y / size.height)) },
                                                onDragEnd = { finish(live) },
                                                onDragCancel = { finish(live) }
                                            ) { change, _ ->
                                                change.consume()
                                                live = live + Offset(change.position.x / size.width, change.position.y / size.height)
                                            }
                                        }
                                )
                                .then(
                                    if (tab != 2 || e.focus == 0 || split) Modifier else Modifier.pointerInput(Unit) {
                                        detectDragGestures(onDragStart = { e.fx = (it.x / size.width).coerceIn(0f, 1f); e.fy = (it.y / size.height).coerceIn(0f, 1f) }) { change, _ ->
                                            change.consume()
                                            e.fx = (change.position.x / size.width).coerceIn(0f, 1f)
                                            e.fy = (change.position.y / size.height).coerceIn(0f, 1f)
                                        }
                                    }
                                )
                                .then(
                                    if (!split || tab == 4) Modifier else Modifier.pointerInput(Unit) {
                                        detectDragGestures { change, _ -> change.consume(); splitAt = (change.position.x / size.width).coerceIn(0f, 1f) }
                                    }
                                )
                                .drawWithContent {
                                    drawContent()
                                    val cut = if (split) splitAt * size.width else 0f
                                    if (split) {
                                        drawLine(Color.White, Offset(cut, 0f), Offset(cut, size.height), 3f)
                                        drawCircle(Color.White, 16f, Offset(cut, size.height / 2))
                                    }
                                    if (tab == 2 && e.focus != 0) {
                                        val centre = Offset(e.fx * size.width, e.fy * size.height)
                                        val reach = (0.05f + 0.45f * e.focusSize) * size.width
                                        val dash = androidx.compose.ui.graphics.drawscope.Stroke(
                                            width = 3f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(16f, 10f))
                                        )
                                        if (e.focus == 1) drawCircle(Color.White, reach, centre, style = dash) else {
                                            val a = Math.toRadians(e.focusAngle * 180.0).toFloat()
                                            val along = Offset(kotlin.math.cos(a), kotlin.math.sin(a)) * (size.width + size.height)
                                            val across = Offset(-kotlin.math.sin(a), kotlin.math.cos(a)) * reach
                                            for (side in listOf(-1f, 1f)) drawLine(Color.White, centre + across * side - along, centre + across * side + along, 3f)
                                        }
                                        drawCircle(Color.White, 10f, centre)
                                    }
                                    if (live.size > 1) drawPath(
                                        androidx.compose.ui.graphics.Path().apply {
                                            live.forEachIndexed { n, p -> if (n == 0) moveTo(p.x * size.width, p.y * size.height) else lineTo(p.x * size.width, p.y * size.height) }
                                        },
                                        Color(0x66FFFFFF),
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                                            width = (0.015f + 0.085f * brush) * size.width * 2,
                                            cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round
                                        )
                                    )
                                    if (e.vignette > 0f && !held) {
                                        val inner = 0.8f * (1f - e.feather)
                                        drawRect(
                                            topLeft = Offset(cut, 0f), size = androidx.compose.ui.geometry.Size(size.width - cut, size.height),
                                            brush = Brush.radialGradient(
                                                inner to Color.Transparent, 1f to Color.Black.copy(alpha = e.vignette),
                                                center = Offset(size.width / 2, size.height / 2), radius = hypot(size.width / 2, size.height / 2)
                                            )
                                        )
                                    }
                                }
                        ) {
                            if (split) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                            Image(
                                (if (held) bmp else processed ?: bmp).asImageBitmap(), null,
                                Modifier.fillMaxSize().then(
                                    if (!split) Modifier else Modifier.drawWithContent {
                                        clipRect(left = splitAt * size.width) { this@drawWithContent.drawContent() }
                                    }
                                ),
                                contentScale = ContentScale.FillBounds, colorFilter = if (held) null else filter
                            )
                        }
                    }
                    Text(
                        "Edits \u00B7 ${history.size}",
                        Modifier.align(Alignment.TopStart).zIndex(1f).padding(6.dp)
                            .background(Color(0xCC111317), RoundedCornerShape(999.dp))
                            .clickable { showHistory = true }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (split) "Split on" else "Split",
                        Modifier.align(Alignment.TopEnd).zIndex(1f).padding(6.dp)
                            .background(Color(0xCC111317), RoundedCornerShape(999.dp))
                            .clickable { split = !split }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold
                    )
                    if (split) Text(
                        "Before  \u2190  \u2192  After", Modifier.align(Alignment.TopCenter).zIndex(1f).padding(10.dp),
                        color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Hold to compare",
                        Modifier.align(Alignment.BottomStart).zIndex(1f).padding(6.dp)
                            .background(Color(0xCC111317), RoundedCornerShape(999.dp))
                            .pointerInput(Unit) { detectTapGestures(onPress = { held = true; tryAwaitRelease(); held = false }) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold
                    )
                }
                Column(
                    Modifier.fillMaxWidth().height(250.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (tab) {
                        0 -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                GradientButton("Auto Enhance", {
                                    e.exposure = 0.1f; e.contrast = 0.2f; e.saturation = 0.15f; e.vibrance = 0.2f; e.fade = 0f
                                }, Modifier.weight(1f))
                                SoftButton("Reset all", { e.reset() })
                            }
                            Card {
                                Text("Light", fontWeight = FontWeight.SemiBold)
                                Row2("Exposure", e.exposure) { e.exposure = it }
                                Row2("Brightness", e.brightness) { e.brightness = it }
                                Row2("Contrast", e.contrast) { e.contrast = it }
                            }
                            Card {
                                Text("Tone", fontWeight = FontWeight.SemiBold)
                                Row2("Highlights", e.highlights) { e.highlights = it }
                                Row2("Shadows", e.shadows) { e.shadows = it }
                                Row2("Whites", e.whites) { e.whites = it }
                                Row2("Blacks", e.blacks) { e.blacks = it }
                            }
                            Card {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Curves", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                    SoftButton("Reset curve", { e.c1 = 0.25f; e.c2 = 0.5f; e.c3 = 0.75f })
                                }
                                CurveBox(e)
                            }
                            Card {
                                Text("Color mix", fontWeight = FontWeight.SemiBold)
                                ColorMix(e)
                            }
                            Card {
                                Text("Color", fontWeight = FontWeight.SemiBold)
                                Row2("Saturation", e.saturation) { e.saturation = it }
                                Row2("Vibrance", e.vibrance) { e.vibrance = it }
                                Row2("Warmth", e.warmth) { e.warmth = it }
                                Row2("Tint", e.tint) { e.tint = it }
                            }
                        }
                        1 -> {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Filters.forEachIndexed { i, (name, matrix) ->
                                    Column(Modifier.clickable { e.filter = i }, horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(Modifier.size(68.dp).clip(RoundedCornerShape(16.dp)).then(
                                            if (e.filter == i) Modifier.border(2.dp, MaterialTheme.gallerix.accent, RoundedCornerShape(16.dp)) else Modifier
                                        )) {
                                            photo?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                                                colorFilter = ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(matrix))) }
                                        }
                                        Text(name, fontSize = 11.sp, color = if (e.filter == i) MaterialTheme.gallerix.accent else MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                            Card {
                                Row(Modifier.fillMaxWidth()) {
                                    Text("Intensity", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                    Text("${(e.intensity * 100).roundToInt()}", fontSize = 12.sp)
                                }
                                SoftSlider(e.intensity, { e.intensity = it })
                            }
                        }
                        4 -> {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Tools.forEachIndexed { n, name -> Key(name, tool == n) { tool = n } }
                            }
                            Card {
                                Text("Brush", fontWeight = FontWeight.SemiBold)
                                Row2("Size", brush * 2 - 1, true) { brush = (it + 1) / 2 }
                                Row2("Hardness", hardness * 2 - 1, true) { hardness = (it + 1) / 2 }
                                Row2("Strength", power * 2 - 1, true) { power = (it + 1) / 2 }
                                Text("Paint on the picture. Undo (top right) removes the last stroke.", fontSize = 11.sp)
                            }
                            Card {
                                Text("Faces", fontWeight = FontWeight.SemiBold)
                                Text(
                                    when {
                                        !detected -> "Looking for faces\u2026"
                                        e.faces.isEmpty() -> "No faces found in this photo."
                                        else -> "${e.faces.size} face(s) found."
                                    },
                                    fontSize = 11.sp
                                )
                                if (e.faces.isNotEmpty()) {
                                    Row2("Teeth whitening", e.teeth * 2 - 1, true) { e.teeth = (it + 1) / 2 }
                                    Row2("Brighten eyes", e.eyes * 2 - 1, true) { e.eyes = (it + 1) / 2 }
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Key("Remove red-eye", e.redEye) { e.redEye = !e.redEye } }
                                }
                            }
                        }
                        3 -> {
                            Card {
                                Text("Sharpen", fontWeight = FontWeight.SemiBold)
                                Row2("Amount", e.sharpen * 2 - 1, true) { e.sharpen = (it + 1) / 2 }
                                Row2("Clarity", e.clarity * 2 - 1, true) { e.clarity = (it + 1) / 2 }
                            }
                            Card {
                                Text("Noise reduction", fontWeight = FontWeight.SemiBold)
                                Row2("Amount", e.noise * 2 - 1, true) { e.noise = (it + 1) / 2 }
                            }
                        }
                        else -> {
                            Card {
                                Text("Focus blur", fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    listOf("Off", "Radial", "Linear").forEachIndexed { n, name -> Key(name, e.focus == n) { e.focus = n } }
                                }
                                if (e.focus != 0) {
                                    Row2("Strength", e.focusAmount * 2 - 1, true) { e.focusAmount = (it + 1) / 2 }
                                    Row2("Clear area", e.focusSize * 2 - 1, true) { e.focusSize = (it + 1) / 2 }
                                    Row2("Softness", e.focusFeather * 2 - 1, true) { e.focusFeather = (it + 1) / 2 }
                                    if (e.focus == 2) Row2("Angle", e.focusAngle * 2 - 1, true) { e.focusAngle = (it + 1) / 2 }
                                    Text("Drag on the picture to move the sharp area.", fontSize = 11.sp)
                                }
                            }
                            Card {
                                Text("Glow", fontWeight = FontWeight.SemiBold)
                                Row2("Amount", e.glow * 2 - 1, true) { e.glow = (it + 1) / 2 }
                            }
                            Card {
                                Text("Blur", fontWeight = FontWeight.SemiBold)
                                Row2("Strength", e.blur * 2 - 1, true) { e.blur = (it + 1) / 2 }
                            }
                            Card {
                                Text("Grain", fontWeight = FontWeight.SemiBold)
                                Row2("Amount", e.grain * 2 - 1, true) { e.grain = (it + 1) / 2 }
                            }
                            Card {
                                Text("Vignette", fontWeight = FontWeight.SemiBold)
                                Row2("Amount", e.vignette * 2 - 1, true) { e.vignette = (it + 1) / 2 }
                                Row2("Feather", e.feather * 2 - 1, true) { e.feather = (it + 1) / 2 }
                            }
                            Card {
                                Text("Fade", fontWeight = FontWeight.SemiBold)
                                Row2("Amount", e.fade * 2 - 1, true) { e.fade = (it + 1) / 2 }
                            }
                        }
                    }
                }
                EditorToolBar(
                    listOf(TabSpec("Adjust", Icons.Outlined.Tune), TabSpec("Filters", Icons.Outlined.Palette), TabSpec("Effects", Icons.Outlined.BlurOn), TabSpec("Detail", Icons.Outlined.Details), TabSpec("Retouch", Icons.Outlined.Brush)),
                    tab
                ) { tab = it }
            }
            if (showExport) Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { showExport = false }) {
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .clickable(enabled = false) { }
                        .navigationBarsPadding().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("Export", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("JPG", "PNG", "WebP").forEachIndexed { n, name -> Key(name, format == n) { format = n } }
                    }
                    if (format != 1) Card {
                        Row(Modifier.fillMaxWidth()) {
                            Text("Quality", Modifier.weight(1f), fontSize = 13.sp)
                            Text("$quality", fontSize = 12.sp)
                        }
                        SoftSlider((quality - 50) / 50f, { quality = (50 + it * 50).roundToInt() })
                    }
                    Text("Saved as a new copy. Your original is not changed.", fontSize = 11.sp)
                    GradientButton("Save a copy", { showExport = false; doSave() }, Modifier.fillMaxWidth())
                }
            }
            if (showHistory) Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { showHistory = false }) {
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .clickable(enabled = false) { }
                        .navigationBarsPadding().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Edits", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    if (history.isEmpty()) Text("Nothing changed yet.", fontSize = 13.sp)
                    Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        history.forEach { item ->
                            Row(Modifier.fillMaxWidth().neuInset(16.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(item.label, Modifier.weight(1f), fontSize = 13.sp)
                                Text(item.value, fontSize = 12.sp)
                                Box(Modifier.size(44.dp).clickable { item.clear() }, contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.Delete, "Remove", Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                    if (history.isNotEmpty()) SoftButton("Reset all", { e.reset(); showHistory = false })
                }
            }
        }
    }
}

@Composable
private fun ColorMix(e: Edits) {
    var band by remember { mutableIntStateOf(0) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        BandColors.forEachIndexed { n, c ->
            Box(
                Modifier.size(30.dp).background(Color(c), androidx.compose.foundation.shape.CircleShape)
                    .then(if (band == n) Modifier.border(3.dp, Color.White, androidx.compose.foundation.shape.CircleShape) else Modifier)
                    .clickable { band = n }
            )
        }
    }
    Text(BandNames[band], fontSize = 12.sp)
    Row2("Hue", e.mix[band * 3]) { e.mix[band * 3] = it }
    Row2("Saturation", e.mix[band * 3 + 1]) { e.mix[band * 3 + 1] = it }
    Row2("Brightness", e.mix[band * 3 + 2]) { e.mix[band * 3 + 2] = it }
}

@Composable
private fun CurveBox(e: Edits) {
    var picked by remember { mutableIntStateOf(1) }
    val accent = MaterialTheme.gallerix.accent
    androidx.compose.foundation.Canvas(
        Modifier.fillMaxWidth().height(170.dp).neuInset(16.dp)
            .pointerInput(Unit) {
                detectDragGestures(onDragStart = { picked = ((it.x / size.width * 4).roundToInt() - 1).coerceIn(0, 2) }) { change, _ ->
                    change.consume()
                    val y = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                    when (picked) { 0 -> e.c1 = y; 1 -> e.c2 = y; else -> e.c3 = y }
                }
            }
    ) {
        drawLine(Color(0x44FFFFFF), Offset(0f, size.height), Offset(size.width, 0f), 2f)
        val path = androidx.compose.ui.graphics.Path()
        for (i in 0..40) {
            val x = i / 40f
            val y = (1f - curveAt(e, x)) * size.height
            if (i == 0) path.moveTo(0f, y) else path.lineTo(x * size.width, y)
        }
        drawPath(path, accent, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f))
        listOf(e.c1, e.c2, e.c3).forEachIndexed { n, y -> drawCircle(accent, 11f, Offset((n + 1) / 4f * size.width, (1f - y) * size.height)) }
    }
}

/** A labelled slider. Adjust values show -100 to +100; the one-way ones show 0 to 100. */
@Composable
private fun Row2(label: String, value: Float, oneWay: Boolean = false, onChange: (Float) -> Unit) {
    val shown = if (oneWay) ((value + 1) * 50).roundToInt() else (value * 100).roundToInt()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 13.sp)
        Text(if (!oneWay && shown > 0) "+$shown" else "$shown", fontSize = 12.sp)
    }
    SoftSlider((value + 1) / 2, { onChange(it * 2 - 1) })
}