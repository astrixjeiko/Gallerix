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
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Deblur
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Details
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FilterTiltShift
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.Healing
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RemoveRedEye
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WbSunny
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
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.media3.common.Effect
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.TextureOverlay
import coil3.compose.AsyncImage
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.EditorFrame
import com.astrix.gallerix.ui.components.EditorTabStrip
import com.astrix.gallerix.ui.components.EditorTopBar
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.NeuTextField
import com.astrix.gallerix.ui.components.SaveMode
import com.astrix.gallerix.ui.components.SaveModeSheet
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.TabSpec
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.rememberBatchReplacer
import com.astrix.gallerix.ui.components.rememberOriginalReplacer
import com.astrix.gallerix.ui.components.sameFileType
import com.astrix.gallerix.ui.gif.GifEdits
import com.astrix.gallerix.ui.gif.GifEncodeOptions
import com.astrix.gallerix.ui.gif.GifFiles
import com.astrix.gallerix.ui.gif.GifOps
import com.astrix.gallerix.ui.overlay.Card
import com.astrix.gallerix.ui.overlay.IconKey
import com.astrix.gallerix.ui.overlay.Key
import com.astrix.gallerix.ui.overlay.NoRipple
import com.astrix.gallerix.ui.overlay.ToolKey
import com.astrix.gallerix.ui.overlay.lengthMs
import com.astrix.gallerix.ui.overlay.loadFrame
import com.astrix.gallerix.ui.overlay.loadPicture
import com.astrix.gallerix.ui.theme.gallerix
import com.astrix.gallerix.ui.video.NormRect
import com.astrix.gallerix.ui.video.VideoEdits
import com.astrix.gallerix.ui.video.exportVideo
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
    /** Curves for red, green and blue: three points each */
    val chan = mutableStateListOf<Float>().apply { repeat(3) { add(0.25f); add(0.5f); add(0.75f) } }
    val strokes = mutableStateListOf<Stroke>()

    val changed get() = (exposure != 0f || brightness != 0f || contrast != 0f || saturation != 0f || vibrance != 0f ||
            warmth != 0f || tint != 0f || fade != 0f || vignette != 0f || filter != 0 ||
            sharpen != 0f || clarity != 0f || noise != 0f || blur != 0f || grain != 0f || strokes.isNotEmpty() ||
            highlights != 0f || shadows != 0f || whites != 0f || blacks != 0f || curved || chanCurved || glow != 0f || focus != 0 || teeth != 0f || eyes != 0f || redEye ||
            mix.any { it != 0f })

    val curved get() = c1 != 0.25f || c2 != 0.5f || c3 != 0.75f
    val chanCurved get() = chan.indices.any { chan[it] != listOf(0.25f, 0.5f, 0.75f)[it % 3] }

    fun reset() {
        exposure = 0f; brightness = 0f; contrast = 0f; saturation = 0f; vibrance = 0f
        warmth = 0f; tint = 0f; fade = 0f; vignette = 0f; feather = 0.6f; filter = 0; intensity = 0.75f
        sharpen = 0f; clarity = 0f; noise = 0f; blur = 0f; grain = 0f; strokes.clear()
        highlights = 0f; shadows = 0f; whites = 0f; blacks = 0f; c1 = 0.25f; c2 = 0.5f; c3 = 0.75f
        glow = 0f; teeth = 0f; eyes = 0f; redEye = false; focus = 0; focusAmount = 0.7f; focusSize = 0.35f; focusFeather = 0.5f; focusAngle = 0f; fx = 0.5f; fy = 0.5f
        for (n in mix.indices) mix[n] = 0f
        for (n in chan.indices) chan[n] = listOf(0.25f, 0.5f, 0.75f)[n % 3]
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
    "Noir" to ColorMatrix(satOf(0f)).apply { postConcat(ColorMatrix(contrastOf(1.4f))) }.array.copyOf(),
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
private fun curveAt(e: Edits, x: Float) = curveAt(e.c1, e.c2, e.c3, x)

private fun curveChan(e: Edits, ch: Int, x: Float) = curveAt(e.chan[ch * 3], e.chan[ch * 3 + 1], e.chan[ch * 3 + 2], x)

private fun curveAt(c1: Float, c2: Float, c3: Float, x: Float): Float {
    val pts = floatArrayOf(0f, c1, c2, c3, 1f)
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
    repeat(steps + kotlin.math.round(kotlin.math.log2(w / 1600f)).toInt().coerceAtLeast(0)) {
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
    val bmp = createBitmap(mw, mh, Bitmap.Config.ARGB_8888)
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
    return createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(px, 0, w, 0, 0, w, h) }
}

/** Every look setting with its starting value. Brush strokes and faces belong to one photo, so a look leaves them out. */
private fun Edits.fields(): List<Triple<String, kotlin.reflect.KMutableProperty0<Float>, Float>> = listOf(
    Triple("exposure", this::exposure, 0f), Triple("brightness", this::brightness, 0f), Triple("contrast", this::contrast, 0f),
    Triple("saturation", this::saturation, 0f), Triple("vibrance", this::vibrance, 0f), Triple("warmth", this::warmth, 0f),
    Triple("tint", this::tint, 0f), Triple("fade", this::fade, 0f), Triple("vignette", this::vignette, 0f),
    Triple("feather", this::feather, 0.6f), Triple("intensity", this::intensity, 0.75f), Triple("sharpen", this::sharpen, 0f),
    Triple("clarity", this::clarity, 0f), Triple("noise", this::noise, 0f), Triple("blur", this::blur, 0f),
    Triple("grain", this::grain, 0f), Triple("glow", this::glow, 0f), Triple("highlights", this::highlights, 0f),
    Triple("shadows", this::shadows, 0f), Triple("whites", this::whites, 0f), Triple("blacks", this::blacks, 0f),
    Triple("c1", this::c1, 0.25f), Triple("c2", this::c2, 0.5f), Triple("c3", this::c3, 0.75f),
    Triple("focusAmount", this::focusAmount, 0.7f), Triple("focusSize", this::focusSize, 0.35f),
    Triple("focusFeather", this::focusFeather, 0.5f), Triple("focusAngle", this::focusAngle, 0f),
    Triple("fx", this::fx, 0.5f), Triple("fy", this::fy, 0.5f)
)

private fun Edits.toJson(): String = org.json.JSONObject().apply {
    fields().forEach { (name, prop, _) -> put(name, prop.get().toDouble()) }
    put("filter", filter)
    put("focus", focus)
    put("chan", org.json.JSONArray(chan.map { it.toDouble() }))
    put("mix", org.json.JSONArray(mix.map { it.toDouble() }))
}.toString()

/** Applies a saved look. Anything it does not mention goes back to its starting value. */
private fun Edits.load(json: String) {
    val o = org.json.JSONObject(json)
    fields().forEach { (name, prop, start) -> prop.set(o.optDouble(name, start.toDouble()).toFloat()) }
    filter = o.optInt("filter", 0).coerceIn(0, Filters.lastIndex)
    focus = o.optInt("focus", 0)
    o.optJSONArray("chan")?.let { a -> for (n in chan.indices) chan[n] = a.optDouble(n, listOf(0.25, 0.5, 0.75)[n % 3]).toFloat() }
    o.optJSONArray("mix")?.let { a -> for (n in mix.indices) mix[n] = a.optDouble(n, 0.0).toFloat() }
}

/** Saved looks live on the phone: name to settings. */
private object LookStore {
    private fun prefs(c: Context) = c.getSharedPreferences("enhance_looks", Context.MODE_PRIVATE)
    private fun read(c: Context) = try { org.json.JSONObject(prefs(c).getString("looks", "{}") ?: "{}") } catch (_: Exception) { org.json.JSONObject() }
    fun all(c: Context): List<Pair<String, String>> {
        val o = read(c)
        return o.keys().asSequence().map { it to o.getString(it) }.sortedBy { it.first.lowercase() }.toList()
    }
    fun put(c: Context, name: String, json: String) { prefs(c).edit { putString("looks", read(c).put(name, json).toString()) } }
    fun remove(c: Context, name: String) { prefs(c).edit { putString("looks", read(c).apply { remove(name) }.toString()) } }
}

private class HistoryItem(val label: String, val value: String, val clear: () -> Unit)

private val Tools = listOf("Heal", "Smooth", "Blur", "Sharpen", "Dodge", "Burn", "Restore")

private val ToolIcons = listOf(
    Icons.Outlined.Healing, Icons.Outlined.Face, Icons.Outlined.BlurOn, Icons.Outlined.Deblur,
    Icons.Outlined.WbSunny, Icons.Outlined.DarkMode, Icons.Outlined.Restore
)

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
                val count = maxOf(1, ceil((b - a).getDistance() / (r * 0.25f)).toInt())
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
    return createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(cur, 0, w, 0, 0, w, h) }
}

/** Sharpen, clarity, noise reduction, blur and grain. Sizes follow the picture's width, so the preview and the saved file match. */
private fun detail(src: Bitmap, e: Edits): Bitmap {
    val toned = e.highlights != 0f || e.shadows != 0f || e.whites != 0f || e.blacks != 0f || e.curved || e.chanCurved || e.mix.any { it != 0f }
    if (e.sharpen == 0f && e.clarity == 0f && e.noise == 0f && e.blur == 0f && e.grain == 0f && e.glow == 0f && !(e.focus != 0 && e.focusAmount > 0f) && !toned) return src
    // tone curve: each of the four sliders moves its own part of the brightness range
    // one 256-step table per colour: the main curve, then the tone sliders, then that colour's own curve
    val luts = if (!(e.highlights != 0f || e.shadows != 0f || e.whites != 0f || e.blacks != 0f || e.curved || e.chanCurved)) null else Array(3) { ch ->
        IntArray(256) { v ->
            val t = curveAt(e, v / 255f)
            val level = (t * 255f + e.shadows * 80f * (1 - t) * (1 - t) + e.highlights * 80f * t * t +
                    e.whites * 50f * t.pow(4) + e.blacks * 50f * (1 - t).pow(4)).coerceIn(0f, 255f)
            (curveChan(e, ch, level / 255f) * 255f).toInt().coerceIn(0, 255)
        }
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
            luts?.let { x = it[if (shift == 16) 0 else if (shift == 8) 1 else 2][x.coerceIn(0f, 255f).toInt()].toFloat() }
            packed = packed or (x.coerceIn(0f, 255f).toInt() shl shift)
        }
        if (mixOn) packed = colorMix(packed, mixed, hsv)
        out[i] = packed
    }
    return createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(out, 0, w, 0, 0, w, h) }
}

/** The soft dark edge as a paint, or null when the vignette is off. */
private fun vignettePaint(w: Int, h: Int, e: Edits): Paint? {
    if (e.vignette <= 0f) return null
    val shader = RadialGradient(
        w / 2f, h / 2f, hypot(w / 2f, h / 2f),
        intArrayOf(0, 0, android.graphics.Color.argb((e.vignette * 255).toInt(), 0, 0, 0)),
        floatArrayOf(0f, 0.8f * (1f - e.feather), 1f), Shader.TileMode.CLAMP
    )
    return Paint().apply { this.shader = shader }
}

/** A GIF: the colour edits, fade and vignette on every frame. Detail, curves and retouch are for photos only. */
private suspend fun renderGif(context: Context, uri: Uri, e: Edits): Uri? {
    val gif = GifFiles.load(context, uri) ?: return null
    val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(matrixOf(e))) }
    val vignette = vignettePaint(gif.width, gif.height, e)
    gif.frames.forEach { frame ->
        val source = frame.copy(Bitmap.Config.ARGB_8888, false)
        val canvas = Canvas(frame)
        canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
        canvas.drawBitmap(source, 0f, 0f, paint)
        vignette?.let { canvas.drawPaint(it) }
        source.recycle()
    }
    val edits = GifEdits(
        start = 0, end = gif.frames.size - 1, speed = 1.0, direction = GifOps.Direction.FORWARD,
        playOnce = gif.loopCount == -1, rotation = 0, flipHorizontal = false, flipVertical = false,
        crop = NormRect.Full, scale = 1.0
    )
    val saved = GifFiles.export(context, gif, edits, GifEncodeOptions()) { }
    gif.recycle()
    return saved
}

/** A video: the colour edits as one colour matrix on the GPU, and the vignette as a picture laid over each frame. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private suspend fun renderVideo(context: Context, uri: Uri, e: Edits): Uri? {
    val frame = loadFrame(context, uri) ?: return null
    val length = lengthMs(context, uri)
    if (length <= 0) return null
    // Android's 4x5 colour matrix as a 4x4 one (column by column). Video frames are opaque, so the offset rides on alpha.
    val a = matrixOf(e)
    val rgb = FloatArray(16)
    for (row in 0..3) for (col in 0..3) {
        rgb[col * 4 + row] = when {
            row == 3 -> if (col == 3) 1f else 0f
            col == 3 -> a[row * 5 + 3] + a[row * 5 + 4] / 255f
            else -> a[row * 5 + col]
        }
    }
    val effects = ArrayList<Effect>()
    effects.add(object : RgbMatrix {
        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray = rgb
    })
    val bw = 512
    val bh = maxOf(1, frame.height * bw / frame.width)
    vignettePaint(bw, bh, e)?.let { paint ->
        val bmp = createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawPaint(paint)
        effects.add(OverlayEffect(listOf<TextureOverlay>(BitmapOverlay.createStaticBitmapOverlay(bmp))))
    }
    frame.recycle()
    return exportVideo(context, uri, VideoEdits(0, length, length, 0, NormRect.Full, false, 1f), effects)
}

private fun render(context: Context, uri: Uri, e: Edits, format: Int, quality: Int): Uri? {
    val original = loadPicture(context, uri, 4096) ?: return null
    val src = detail(faceFix(retouch(original, e.strokes), e, e.faces), e)
    val out = createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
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
    val target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    return try {
        val ok = resolver.openOutputStream(target)?.use { out.compress(
            when (format) {
                0 -> Bitmap.CompressFormat.JPEG
                1 -> Bitmap.CompressFormat.PNG
                else -> Bitmap.CompressFormat.WEBP_LOSSY
            }, quality, it
        ) } == true
        if (!ok) resolver.delete(target, null, null)
        if (ok) target else null
    } catch (_: Exception) {
        resolver.delete(target, null, null)
        null
    }
}

@Composable
fun EnhanceScreen(vm: MediaViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val item = vm.editorItem ?: return
    val photo by produceState<Bitmap?>(null, item) { value = withContext(Dispatchers.IO) {
        if (item.isVideo) {
            loadFrame(context, item.uri)?.let { b ->
                val side = maxOf(b.width, b.height)
                if (side > 1600) Bitmap.createScaledBitmap(b, b.width * 1600 / side, b.height * 1600 / side, true) else b
            }
        } else loadPicture(context, item.uri, 1600)
    } }
    val e = remember { Edits() }
    val colourOnly = item.isVideo || item.isGif
    var tab by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    var split by remember { mutableStateOf(false) }
    var splitAt by remember { mutableFloatStateOf(0.5f) }
    var tool by remember { mutableIntStateOf(0) }
    var detected by remember { mutableStateOf(false) }
    var channel by remember { mutableIntStateOf(0) }
    var loupe by remember { mutableStateOf<Offset?>(null) }
    var looks by remember { mutableStateOf(LookStore.all(context)) }
    var naming by remember { mutableStateOf(false) }
    var lookName by remember { mutableStateOf("") }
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
        e.teeth, e.eyes, e.redEye, e.faces, e.chan.toList()) {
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
        if (e.filter != 0) add(HistoryItem("Filter \u00B7 ${Filters[e.filter].first}", ((e.intensity * 100).roundToInt()).toString()) { e.filter = 0 })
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
        for (c in 0..2) if ((0..2).any { e.chan[c * 3 + it] != listOf(0.25f, 0.5f, 0.75f)[it] }) {
            add(HistoryItem("Curves \u00B7 ${listOf("Red", "Green", "Blue")[c]}", "") { for (k in 0..2) e.chan[c * 3 + k] = listOf(0.25f, 0.5f, 0.75f)[k] })
        }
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
    val replacer = rememberOriginalReplacer()
    val originalType = remember(item) { context.contentResolver.getType(item.uri) }
    // Replace keeps the original's own format, so it works for JPG, PNG and WebP photos
    val originalFormat = listOf("image/jpeg", "image/png", "image/webp").indexOf(originalType).takeIf { it >= 0 }
    fun doSave(mode: SaveMode) {
        saving = true
        scope.launch {
            val kind = if (mode == SaveMode.REPLACE) originalFormat ?: format else format
            val copy = withContext(Dispatchers.IO) {
                when {
                    item.isVideo -> renderVideo(context, item.uri, e)
                    item.isGif -> renderGif(context, item.uri, e)
                    else -> render(context, item.uri, e, kind, quality)
                }
            }
            saving = false
            when {
                copy == null -> Toast.makeText(context, "Could not save", Toast.LENGTH_SHORT).show()
                mode == SaveMode.COPY -> { Toast.makeText(context, "Saved a copy", Toast.LENGTH_SHORT).show(); onClose() }
                else -> replacer(item.uri, copy) { if (it) onClose() }
            }
        }
    }

    var confirmClose by remember { mutableStateOf(false) }
    BackHandler(enabled = e.changed) { confirmClose = true }
    if (confirmClose) NeuAlertDialog(
        onDismissRequest = { confirmClose = false },
        title = { Text("Discard changes?") },
        text = { Text("Your edits have not been saved. If you close now, they will be lost.") },
        confirmButton = {
            DialogTextButton(onClick = { confirmClose = false; onClose() }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            DialogTextButton(onClick = { confirmClose = false }) { Text("Keep editing", color = MaterialTheme.colorScheme.onSurface) }
        }
    )

    if (naming) NeuAlertDialog(
        onDismissRequest = { naming = false },
        title = { Text("Save this look") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Saves your sliders, filter, curves and effects. Brush strokes and faces stay with this photo.", fontSize = 12.sp)
                NeuTextField(lookName, { lookName = it }, singleLine = true)
            }
        },
        confirmButton = {
            DialogTextButton(onClick = {
                if (lookName.isNotBlank()) {
                    LookStore.put(context, lookName.trim(), e.toJson())
                    looks = LookStore.all(context)
                    lookName = ""
                    naming = false
                }
            }) { Text("Save") }
        },
        dismissButton = { DialogTextButton(onClick = { naming = false }) { Text("Cancel") } }
    )

    CompositionLocalProvider(LocalIndication provides NoRipple) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                EditorTopBar(
                    "Enhance", "Export",
                    onSave = { showExport = true },
                    onClose = { if (e.changed) confirmClose = true else onClose() },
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
                                                live += Offset(change.position.x / size.width, change.position.y / size.height)
                                            }
                                        }
                                )
                                .then(
                                    // Detail tab: touch and hold to magnify the spot under the finger
                                    if (tab != 3 || split) Modifier else Modifier
                                        .pointerInput(Unit) {
                                            detectTapGestures(onPress = {
                                                loupe = Offset(it.x / size.width, it.y / size.height)
                                                tryAwaitRelease()
                                                loupe = null
                                            })
                                        }
                                        .pointerInput(Unit) {
                                            detectDragGestures(onDragEnd = { loupe = null }, onDragCancel = { loupe = null }) { change, _ ->
                                                change.consume()
                                                loupe = Offset(change.position.x / size.width, change.position.y / size.height)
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
                    val spot = loupe
                    val sharp = processed ?: photo
                    if (spot != null && sharp != null && tab == 3) {
                        val image = remember(sharp) { sharp.asImageBitmap() }
                        androidx.compose.foundation.Canvas(
                            Modifier.align(if (spot.y < 0.35f) Alignment.BottomCenter else Alignment.TopCenter).zIndex(2f).padding(8.dp)
                                .size(130.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(Color.Black)
                                .border(2.dp, Color.White, androidx.compose.foundation.shape.CircleShape)
                        ) {
                            // a 160-pixel square of the picture at its real size, so sharpening and noise can be judged
                            val side = minOf(160, image.width, image.height)
                            val left = (spot.x * image.width - side / 2).toInt().coerceIn(0, image.width - side)
                            val top = (spot.y * image.height - side / 2).toInt().coerceIn(0, image.height - side)
                            drawImage(
                                image,
                                srcOffset = androidx.compose.ui.unit.IntOffset(left, top),
                                srcSize = androidx.compose.ui.unit.IntSize(side, side),
                                dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
                                colorFilter = filter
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
                EditorTabStrip(
                    listOf(TabSpec("Adjust", Icons.Outlined.Tune), TabSpec("Filters", Icons.Outlined.Palette), TabSpec("Effects", Icons.Outlined.BlurOn), TabSpec("Detail", Icons.Outlined.Details), TabSpec("Retouch", Icons.Outlined.Brush)).let { if (colourOnly) it.take(3) else it },
                    tab
                ) { tab = it }
                Column(
                    Modifier.fillMaxWidth().height(290.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (tab) {
                        0 -> {
                            if (colourOnly) Text("Videos and GIFs get colour edits, filters, fade and vignette. The picture shows the first frame.", fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                GradientButton("Auto Enhance", {
                                    e.exposure = 0.1f; e.contrast = 0.2f; e.saturation = 0.15f; e.vibrance = 0.2f; e.fade = 0f
                                }, Modifier.weight(1f), icon = Icons.Outlined.AutoFixHigh)
                                IconKey(Icons.Outlined.RestartAlt, false) { e.reset() }
                            }
                            Card {
                                Text("Light", fontWeight = FontWeight.SemiBold)
                                Row2("Exposure", e.exposure) { e.exposure = it }
                                Row2("Brightness", e.brightness) { e.brightness = it }
                                Row2("Contrast", e.contrast) { e.contrast = it }
                            }
                            if (!colourOnly) {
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
                                        IconKey(Icons.Outlined.RestartAlt, false) {
                                            if (channel == 0) {
                                                e.c1 = 0.25f; e.c2 = 0.5f; e.c3 = 0.75f
                                            } else for (k in 0..2) e.chan[(channel - 1) * 3 + k] =
                                                listOf(0.25f, 0.5f, 0.75f)[k]
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        listOf("RGB", "Red", "Green", "Blue").forEachIndexed { n, name -> Key(name, channel == n) { channel = n } }
                                    }
                                    CurveBox(e, channel)
                                }
                                Card {
                                    Text("Color mix", fontWeight = FontWeight.SemiBold)
                                    ColorMix(e)
                                }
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
                            Card {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("My looks", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                    IconKey(Icons.Outlined.BookmarkAdd, false) { naming = true }
                                }
                                if (looks.isEmpty()) Text("Nothing saved yet. Set up an edit you like, then save it to reuse on any photo.", fontSize = 12.sp)
                                looks.forEach { (name, json) ->
                                    Row(Modifier.fillMaxWidth().neuInset(16.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(name, Modifier.weight(1f), fontSize = 13.sp, maxLines = 1)
                                        IconKey(Icons.Outlined.Check, false) { try { e.load(json) } catch (_: Exception) { } }
                                        Box(Modifier.size(44.dp).clickable { LookStore.remove(context, name); looks = LookStore.all(context) }, contentAlignment = Alignment.Center) {
                                            Icon(Icons.Outlined.Delete, "Delete look", Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                        4 -> {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Tools.forEachIndexed { n, name -> ToolKey(ToolIcons[n], name, tool == n) { tool = n } }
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
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { ToolKey(Icons.Outlined.RemoveRedEye, "Red-eye", e.redEye) { e.redEye = !e.redEye } }
                                }
                            }
                        }
                        3 -> {
                            Text("Touch and hold the picture to magnify the spot under your finger.", fontSize = 11.sp)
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
                            if (!colourOnly) {
                                Card {
                                    Text("Focus blur", fontWeight = FontWeight.SemiBold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        listOf(Icons.Outlined.Block, Icons.Outlined.FilterTiltShift, Icons.Outlined.Gradient).forEachIndexed { n, icon ->
                                            ToolKey(icon, listOf("Off", "Radial", "Linear")[n], e.focus == n) { e.focus = n }
                                        }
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
            }
            SaveModeSheet(
                showExport, { showExport = false },
                when {
                    item.isVideo -> if (originalType == "video/mp4") null else "it only works on MP4 videos."
                    item.isGif -> if (originalType == "image/gif") null else "it only works on GIF files."
                    originalFormat == null -> "it only works on JPG, PNG and WebP photos."
                    else -> null
                },
                extra = { mode ->
                    if (colourOnly) Text("Saved as the same kind of file as the original.", fontSize = 12.sp) else {
                        val kind = if (mode == SaveMode.REPLACE) originalFormat ?: format else format
                        if (mode == SaveMode.COPY) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("JPG", "PNG", "WebP").forEachIndexed { n, name -> Key(name, format == n) { format = n } }
                        } else Text("Saved in the original's format: ${listOf("JPG", "PNG", "WebP")[kind]}.", fontSize = 12.sp)
                        if (kind != 1) Card {
                            Row(Modifier.fillMaxWidth()) {
                                Text("Quality", Modifier.weight(1f), fontSize = 13.sp)
                                Text("$quality", fontSize = 12.sp)
                            }
                            SoftSlider((quality - 50) / 50f, { quality = (50 + it * 50).roundToInt() })
                        }
                    }
                }
            ) { mode -> showExport = false; doSave(mode) }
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
                    if (history.isNotEmpty()) SoftButton("Reset all", { e.reset(); showHistory = false }, icon = Icons.Outlined.RestartAlt)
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
private fun CurveBox(e: Edits, ch: Int) {
    var picked by remember { mutableIntStateOf(1) }
    // channel 0 is the main curve; 1 to 3 are red, green and blue
    fun get(n: Int): Float = if (ch == 0) listOf(e.c1, e.c2, e.c3)[n] else e.chan[(ch - 1) * 3 + n]
    fun put(n: Int, y: Float) {
        if (ch == 0) when (n) { 0 -> e.c1 = y; 1 -> e.c2 = y; else -> e.c3 = y } else e.chan[(ch - 1) * 3 + n] = y
    }
    val line = listOf(MaterialTheme.gallerix.accent, Color(0xFFFF5A5A), Color(0xFF5AD05A), Color(0xFF5A8CFF))[ch]
    androidx.compose.foundation.Canvas(
        Modifier.fillMaxWidth().height(170.dp).neuInset(16.dp)
            .pointerInput(ch) {
                detectDragGestures(onDragStart = { picked = ((it.x / size.width * 4).roundToInt() - 1).coerceIn(0, 2) }) { change, _ ->
                    change.consume()
                    put(picked, 1f - (change.position.y / size.height).coerceIn(0f, 1f))
                }
            }
    ) {
        drawLine(Color(0x44FFFFFF), Offset(0f, size.height), Offset(size.width, 0f), 2f)
        val path = androidx.compose.ui.graphics.Path()
        for (i in 0..40) {
            val x = i / 40f
            val y = (1f - (if (ch == 0) curveAt(e, x) else curveChan(e, ch - 1, x))) * size.height
            if (i == 0) path.moveTo(0f, y) else path.lineTo(x * size.width, y)
        }
        drawPath(path, line, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f))
        for (n in 0..2) drawCircle(line, 11f, Offset((n + 1) / 4f * size.width, (1f - get(n)) * size.height))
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

/**
 * Apply one saved Enhance look to many photos. The photos come in through the Compress hand-off ([MediaViewModel.compressItems]),
 * since both tools work on a chosen list. Each photo keeps its own format (JPG, PNG or WebP; anything else becomes a JPG copy).
 */
@Composable
fun BatchLooksScreen(vm: MediaViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items = remember { vm.compressItems }
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val looks = remember { LookStore.all(context) }
    var picked by remember { mutableStateOf<String?>(null) }
    var showSave by remember { mutableStateOf(false) }
    var done by remember { mutableIntStateOf(-1) }
    val batchReplacer = rememberBatchReplacer()
    val json = looks.firstOrNull { it.first == picked }?.second
    val preview = remember(json) { json?.let { j -> Edits().apply { try { load(j) } catch (_: Exception) { } } } }

    fun run(mode: SaveMode) {
        val look = json ?: return
        scope.launch {
            val saved = ArrayList<Pair<Uri, Uri>>()
            var failed = 0
            items.forEachIndexed { i, item ->
                done = i
                val e = Edits().apply { load(look) }
                val type = context.contentResolver.getType(item.uri)
                val format = listOf("image/jpeg", "image/png", "image/webp").indexOf(type).takeIf { it >= 0 } ?: 0
                val copy = withContext(Dispatchers.IO) { render(context, item.uri, e, format, 92) }
                if (copy == null) failed++ else saved.add(item.uri to copy)
            }
            done = -1
            if (mode == SaveMode.REPLACE) {
                // only a copy of the same type can safely overwrite its original
                val pairs = saved.filter { sameFileType(context, it.first, it.second) }
                if (pairs.isNotEmpty()) {
                    batchReplacer(pairs) { replaced ->
                        vm.refresh()
                        if (replaced != null) onClose()
                    }
                    return@launch
                }
            }
            vm.refresh()
            Toast.makeText(
                context,
                if (failed == 0) "Saved ${saved.size} copies" else "Saved ${saved.size}, $failed could not be saved",
                Toast.LENGTH_LONG
            ).show()
            onClose()
        }
    }

    SaveModeSheet(
        showSave, { showSave = false }, null,
        extra = { Text("Photos that are not JPG, PNG or WebP are saved as JPG copies.", fontSize = 12.sp) }
    ) { mode -> showSave = false; run(mode) }

    CompositionLocalProvider(LocalIndication provides NoRipple) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            EditorTopBar(
                "Apply Look", "Apply",
                onSave = { showSave = true },
                onClose = { if (done < 0) onClose() },
                saveEnabled = json != null && done < 0
            )
            EditorFrame(Modifier.weight(1f)) {
                AsyncImage(
                    model = items.first().uri, contentDescription = null, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                    colorFilter = preview?.let { ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(matrixOf(it))) }
                )
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("${items.size} photo${if (items.size == 1) "" else "s"}", fontWeight = FontWeight.SemiBold)
                when {
                    done >= 0 -> Text("Applying ${done + 1} of ${items.size}\u2026", fontSize = 13.sp)
                    looks.isEmpty() -> Text(
                        "No saved looks yet. Open Enhance, set up an edit you like, and tap Save current look in the Filters tab.",
                        fontSize = 13.sp
                    )
                    else -> {
                        Text("Choose a look", fontSize = 13.sp)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            looks.forEach { (name, _) -> Key(name, picked == name) { picked = name } }
                        }
                        Text("The preview shows colour only. Vignette, blur and other effects are applied when you save.", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}