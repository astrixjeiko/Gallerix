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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Details
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.EditorFrame
import com.astrix.gallerix.ui.components.EditorToolBar
import com.astrix.gallerix.ui.components.EditorTopBar
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.TabSpec
import com.astrix.gallerix.ui.overlay.Card
import com.astrix.gallerix.ui.overlay.NoRipple
import com.astrix.gallerix.ui.overlay.loadPicture
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import androidx.core.graphics.createBitmap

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

    val changed get() = exposure != 0f || brightness != 0f || contrast != 0f || saturation != 0f || vibrance != 0f ||
            warmth != 0f || tint != 0f || fade != 0f || vignette != 0f || filter != 0 ||
            sharpen != 0f || clarity != 0f || noise != 0f || blur != 0f || grain != 0f

    fun reset() {
        exposure = 0f; brightness = 0f; contrast = 0f; saturation = 0f; vibrance = 0f
        warmth = 0f; tint = 0f; fade = 0f; vignette = 0f; feather = 0.6f; filter = 0; intensity = 0.75f
        sharpen = 0f; clarity = 0f; noise = 0f; blur = 0f; grain = 0f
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

/** Sharpen, clarity, noise reduction, blur and grain. Sizes follow the picture's width, so the preview and the saved file match. */
private fun detail(src: Bitmap, e: Edits): Bitmap {
    if (e.sharpen == 0f && e.clarity == 0f && e.noise == 0f && e.blur == 0f && e.grain == 0f) return src
    val w = src.width
    val h = src.height
    val extra = kotlin.math.log2(w / 1600f).roundToInt().coerceAtLeast(0)
    fun blurred(steps: Int): IntArray {
        var b = src
        repeat(steps + extra) {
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
    val o = IntArray(w * h)
    src.getPixels(o, 0, w, 0, 0, w, h)
    val noiseMap = if (e.noise > 0f) blurred(1) else null
    val sharpMap = if (e.sharpen > 0f) blurred(2) else null
    val clearMap = if (e.clarity > 0f) blurred(4) else null
    val blurMap = if (e.blur > 0f) blurred(4) else null
    val random = java.util.Random(7)
    val out = IntArray(w * h)
    for (i in o.indices) {
        val grainNow = if (e.grain > 0f) (random.nextFloat() - 0.5f) * 90f * e.grain else 0f
        var packed = 0xFF shl 24
        for (shift in intArrayOf(16, 8, 0)) {
            val v = ((o[i] shr shift) and 255).toFloat()
            var x = v
            noiseMap?.let { x += (((it[i] shr shift) and 255) - x) * e.noise }
            sharpMap?.let { x += e.sharpen * 1.5f * (v - ((it[i] shr shift) and 255)) }
            clearMap?.let { x += e.clarity * (v - ((it[i] shr shift) and 255)) }
            blurMap?.let { x += (((it[i] shr shift) and 255) - x) * e.blur }
            x += grainNow
            packed = packed or (x.coerceIn(0f, 255f).toInt() shl shift)
        }
        out[i] = packed
    }
    return createBitmap(w, h).also { it.setPixels(out, 0, w, 0, 0, w, h) }
}

private fun render(context: Context, uri: Uri, e: Edits): Boolean {
    val original = loadPicture(context, uri, 4096) ?: return false
    val src = detail(original, e)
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
        put(MediaStore.MediaColumns.DISPLAY_NAME, "Gallerix_${System.currentTimeMillis()}.jpg")
        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Gallerix")
    }
    val resolver = context.contentResolver
    val target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    return try {
        val ok = resolver.openOutputStream(target)?.use { out.compress(Bitmap.CompressFormat.JPEG, 95, it) } == true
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
    var saving by remember { mutableStateOf(false) }
    // the slow edits are redone a moment after the slider stops, off the main thread
    var processed by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(photo, e.sharpen, e.clarity, e.noise, e.blur, e.grain) {
        val bmp = photo ?: return@LaunchedEffect
        delay(150.milliseconds)
        processed = withContext(Dispatchers.Default) { detail(bmp, e) }
    }
    val filter = ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(matrixOf(e)))

    CompositionLocalProvider(LocalIndication provides NoRipple) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            EditorTopBar(
                "Enhance", "Export",
                onSave = {
                    saving = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { render(context, item.uri, e) }
                        saving = false
                        Toast.makeText(context, if (ok) "Saved a copy" else "Could not save", Toast.LENGTH_SHORT).show()
                        if (ok) onClose()
                    }
                },
                onClose = onClose,
                saveEnabled = !saving && photo != null && e.changed
            )
            EditorFrame(Modifier.weight(1f)) {
                photo?.let { bmp ->
                    Box(
                        Modifier.aspectRatio(bmp.width.toFloat() / bmp.height).drawWithContent {
                            drawContent()
                            if (e.vignette > 0f && !held) {
                                val inner = 0.8f * (1f - e.feather)
                                drawRect(
                                    Brush.radialGradient(
                                        inner to Color.Transparent, 1f to Color.Black.copy(alpha = e.vignette),
                                        center = Offset(size.width / 2, size.height / 2), radius = hypot(size.width / 2, size.height / 2)
                                    )
                                )
                            }
                        }
                    ) {
                        Image(
                            (if (held) bmp else processed ?: bmp).asImageBitmap(), null, Modifier.fillMaxSize(),
                            contentScale = ContentScale.FillBounds, colorFilter = if (held) null else filter
                        )
                    }
                }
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
                listOf(TabSpec("Adjust", Icons.Outlined.Tune), TabSpec("Filters", Icons.Outlined.Palette), TabSpec("Effects", Icons.Outlined.BlurOn), TabSpec("Detail", Icons.Outlined.Details)),
                tab
            ) { tab = it }
        }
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