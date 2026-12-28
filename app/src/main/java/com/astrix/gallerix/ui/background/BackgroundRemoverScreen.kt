package com.astrix.gallerix.ui.background

import android.graphics.Bitmap
import android.graphics.RectF
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.ColorMath
import com.astrix.gallerix.ui.components.ColorSelector
import com.astrix.gallerix.ui.components.EditorPanel
import com.astrix.gallerix.ui.components.EditorTopBar
import com.astrix.gallerix.ui.components.OptionButton
import com.astrix.gallerix.ui.components.OptionGrid
import com.astrix.gallerix.ui.components.SaveImageDialog
import com.astrix.gallerix.ui.components.SaveMode
import com.astrix.gallerix.ui.components.SegmentedControl
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.TRANSPARENT_ARGB
import com.astrix.gallerix.ui.components.ValueTag
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.originalImageFormat
import com.astrix.gallerix.ui.components.rememberOriginalReplacer
import com.astrix.gallerix.ui.editor.BitmapOps
import com.astrix.gallerix.ui.editor.ImageFormat
import com.astrix.gallerix.ui.theme.PillCyan
import com.astrix.gallerix.ui.theme.PillViolet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Tools > Remove background.
 *
 * 1. The chosen photo is on screen straight away while a scan animation plays and the subject is found.
 * 2. A last scan sweep uncovers the cutout.
 * 3. Background tab: transparent or any color behind the subject.
 *    Ratio tab: change the picture's shape (drag the bar, or tap a shape), then drag the subject around
 *    and pinch to resize it. It snaps to the middle, thirds and edges.
 * The photo comes from [MediaViewModel.editorItem].
 */
@Composable
fun BackgroundRemoverScreen(
    vm: MediaViewModel,
    onClose: () -> Unit,
    defaultFormat: ImageFormat = ImageFormat.JPEG,
    defaultQuality: Int = 92
) {
    val item = vm.editorItem
    if (item == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var source by remember { mutableStateOf<Bitmap?>(null) }
    var cutout by remember { mutableStateOf<Bitmap?>(null) }            // the subject, background transparent
    var bounds by remember { mutableStateOf(RectF(0f, 0f, 1f, 1f)) }    // tight box around the subject (0 to 1)
    var notice by remember { mutableStateOf<String?>(null) }
    val reveal = remember { Animatable(0f) }                            // 0 = photo, 1 = cutout fully shown

    var bgColor by remember { mutableIntStateOf(TRANSPARENT_ARGB) }
    var section by remember { mutableStateOf("background") }
    var reversed by remember { mutableStateOf(false) }                  // shapes turned on their side
    var ratio by remember { mutableFloatStateOf(1f) }                   // canvas width / height
    var scale by remember { mutableFloatStateOf(1f) }                   // subject size, 1 = fits the canvas
    var tilt by remember { mutableFloatStateOf(0f) }                    // subject turn in degrees, -45 to 45
    var offX by remember { mutableFloatStateOf(0f) }                    // subject middle vs canvas middle (fractions)
    var offY by remember { mutableFloatStateOf(0f) }
    // The finger's own movement, before snapping. The subject shows the snapped version.
    var rawX by remember { mutableFloatStateOf(0f) }
    var rawY by remember { mutableFloatStateOf(0f) }
    var rawScale by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }
    var guideX by remember { mutableStateOf<Float?>(null) }
    var guideY by remember { mutableStateOf<Float?>(null) }

    var showSave by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(item.uri) {
        val photo = BitmapOps.load(context, item.uri)
        if (photo == null) {
            Toast.makeText(context, "Could not open this photo", Toast.LENGTH_LONG).show()
            onClose()
            return@LaunchedEffect
        }
        source = photo
        ratio = photo.width.toFloat() / photo.height
        try {
            val found = BackgroundRemover.cutout(photo) {
                notice = "Getting the cutout model ready. This only happens the first time, please wait..."
            }
            bounds = withContext(Dispatchers.Default) { BackgroundRemover.subjectBounds(found) }
            cutout = found
            reveal.animateTo(1f, tween(1000, easing = FastOutSlowInEasing))   // the last scan sweep
        } catch (e: CancellationException) {
            throw e
        } catch (e: BackgroundRemover.RemovalException) {
            val message = when (e.reason) {
                BackgroundRemover.Reason.NO_SUBJECT -> "No subject found in this photo"
                BackgroundRemover.Reason.MODEL_UNAVAILABLE ->
                    "Background removal is not available right now. Check your internet and Google Play services, then try again."
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            onClose()
        } catch (e: OutOfMemoryError) {
            Toast.makeText(context, "Not enough memory for this photo", Toast.LENGTH_LONG).show()
            onClose()
        }
    }

    val photo = source
    val ready = cutout != null && reveal.value >= 1f
    val originalRatio = if (photo != null) photo.width.toFloat() / photo.height else 1f

    fun resetPlacement() {
        rawX = 0f
        rawY = 0f
        rawScale = 1f
        offX = 0f
        offY = 0f
        scale = 1f
    }

    // Called for every drag / pinch movement. [canvasW] and [canvasH] are the preview's size in pixels.
    fun moveSubject(pan: Offset, zoom: Float, canvasW: Float, canvasH: Float, thresholdPx: Float) {
        rawX = (rawX + pan.x).coerceIn(-1.5f, 1.5f)
        rawY = (rawY + pan.y).coerceIn(-1.5f, 1.5f)
        rawScale = (rawScale * zoom).coerceIn(0.1f, 6f)

        val fitW = CanvasMath.fitWidth(originalRatio, ratio)
        val fitH = CanvasMath.fitHeight(originalRatio, ratio)
        val boxW = (bounds.right - bounds.left).coerceAtLeast(0.01f)
        val boxH = (bounds.bottom - bounds.top).coerceAtLeast(0.01f)

        // Size: snap to "fits", "subject fills the width", "subject fills the height"
        scale = CanvasMath.snapScale(rawScale, listOf(1f, 1f / (fitW * boxW), 1f / (fitH * boxH)), 0.03f) ?: rawScale

        // Position: where the subject's real edges are, in canvas fractions
        val fw = fitW * scale
        val fh = fitH * scale
        val left = 0.5f + rawX + (bounds.left - 0.5f) * fw
        val right = 0.5f + rawX + (bounds.right - 0.5f) * fw
        val top = 0.5f + rawY + (bounds.top - 0.5f) * fh
        val bottom = 0.5f + rawY + (bounds.bottom - 0.5f) * fh
        val sx = CanvasMath.snapAxis(left, right, thresholdPx / canvasW)
        val sy = CanvasMath.snapAxis(top, bottom, thresholdPx / canvasH)
        offX = rawX + sx.delta
        offY = rawY + sy.delta

        if ((sx.guide != null && sx.guide != guideX) || (sy.guide != null && sy.guide != guideY)) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        guideX = sx.guide
        guideY = sy.guide
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        EditorTopBar(
            title = "Remove Background",
            saveLabel = "Save",
            onSave = { showSave = true },
            onClose = { if (!saving) onClose() },
            saveEnabled = ready && !saving,
        )

        // The preview
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .neuInset(26.dp)
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (photo == null) {
                // The photo is on screen right away, while it is being opened
                AsyncImage(
                    model = item.uri,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val shownRatio by animateFloatAsState(ratio, spring(stiffness = 500f), label = "shownRatio")
                val fitWidth = maxHeight * shownRatio
                val canvasW = if (fitWidth <= maxWidth) fitWidth else maxWidth
                val canvasH = if (fitWidth <= maxWidth) maxHeight else maxWidth / shownRatio
                StageCanvas(
                    modifier = Modifier.size(canvasW, canvasH),
                    photo = photo,
                    cutout = cutout,
                    bgColor = bgColor,
                    ratio = shownRatio,
                    scale = scale,
                    tilt = tilt,
                    offX = offX,
                    offY = offY,
                    reveal = reveal.value,
                    interactive = ready && (section == "ratio" || section == "tilt"),
                    dragging = dragging,
                    guideX = guideX,
                    guideY = guideY,
                    onStart = {
                        dragging = true
                        rawX = offX
                        rawY = offY
                        rawScale = scale
                    },
                    onMove = { pan, zoom, w, h, threshold -> moveSubject(pan, zoom, w, h, threshold) },
                    onEnd = {
                        dragging = false
                        guideX = null
                        guideY = null
                        rawX = offX
                        rawY = offY
                        rawScale = scale
                    }
                )
            }
            if (saving) CircularProgressIndicator()
        }

        // The controls
        EditorPanel {
            Column(
                Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!ready) {
                    Text(
                        when {
                            cutout != null -> "Almost there..."
                            photo == null -> "Opening photo..."
                            else -> notice ?: "Finding the subject..."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    SegmentedControl(
                        listOf("background" to "Background", "ratio" to "Ratio", "tilt" to "Tilt"),
                        selected = section,
                        onSelect = { section = it }
                    )
                    if (section == "background") {
                        ColorSelector(
                            color = bgColor,
                            onColorChange = { bgColor = it },
                            allowTransparent = true
                        )
                        if (ColorMath.alphaOf(bgColor) == 0) {
                            Text(
                                "Transparent is kept in PNG and WEBP. JPG fills it with white.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    } else if (section == "tilt") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Tilt", fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            ValueTag("%.1f\u00B0".format(tilt))
                        }
                        SoftSlider(
                            value = (tilt + 45f) / 90f,
                            onValueChange = { v ->
                                val a = v * 90f - 45f
                                tilt = if (abs(a) < 1f) 0f else (a * 2f).roundToInt() / 2f   // easy to land on 0, steps of 0.5
                            }
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            SoftButton("Reset tilt", onClick = { tilt = 0f }, icon = Icons.Outlined.RestartAlt)
                        }
                        Text(
                            "Slide to turn the subject. You can still drag it to move it and pinch to resize it.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        // The same arrangement of shapes as in the editors: Free, Original, 1:1, 2:3 / 3:4, 4:5, 9:16 and a
                        // swap button. "Free" means the shape you made with the bar below.
                        val presets = listOf(
                            Triple("1:1", 1f, 1f), Triple("2:3", 2f, 3f), Triple("3:4", 3f, 4f),
                            Triple("4:5", 4f, 5f), Triple("9:16", 9f, 16f)
                        )
                        fun valueOf(a: Float, b: Float) = if (reversed) b / a else a / b
                        val matching = presets.firstOrNull { abs(ratio - valueOf(it.second, it.third)) < 0.003f }
                        val isOriginal = abs(ratio - originalRatio) < 0.003f
                        val canReverse = matching != null && matching.second != matching.third
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                RatioMath.label(ratio, originalRatio),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            SoftButton("Reset position", onClick = { resetPlacement() }, icon = Icons.Outlined.RestartAlt)
                        }
                        OptionGrid(
                            listOf("free", "orig") + presets.map { it.first } + "swap",
                            perRow = 4
                        ) { key, cell ->
                            when (key) {
                                "free" -> OptionButton(selected = matching == null && !isOriginal, text = "Free", modifier = cell, onClick = {})
                                "orig" -> OptionButton(selected = isOriginal, text = "Original", modifier = cell, onClick = { ratio = originalRatio })
                                "swap" -> OptionButton(
                                    selected = false, icon = Icons.Outlined.SwapHoriz, modifier = cell,
                                    onClick = {
                                        reversed = !reversed
                                        if (matching != null && canReverse) ratio = valueOf(matching.second, matching.third)
                                    }
                                )
                                else -> {
                                    val p = presets.first { it.first == key }
                                    OptionButton(
                                        selected = matching?.first == key,
                                        text = if (reversed && p.second != p.third) "${p.third.toInt()}:${p.second.toInt()}" else p.first,
                                        modifier = cell,
                                        onClick = { ratio = valueOf(p.second, p.third) }
                                    )
                                }
                            }
                        }
                        RatioBar(
                            ratio = ratio,
                            originalRatio = originalRatio,
                            onRatioChange = { ratio = it }
                        )
                        Text(
                            "Drag the photo to move it and pinch to resize. It snaps to the middle, the thirds and the edges.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    val subject = cutout
    val replacer = rememberOriginalReplacer()
    if (showSave && subject != null) {
        SaveImageDialog(
            defaultFormat = defaultFormat,
            defaultQuality = defaultQuality,
            hasTransparency = ColorMath.alphaOf(bgColor) == 0,
            replaceFormat = originalImageFormat(context, item.uri),
            onDismiss = { showSave = false },
            onSave = { format, quality, mode ->
                showSave = false
                val color = bgColor
                val r = ratio
                val s = scale
                val t = tilt
                val x = offX
                val y = offY
                scope.launch {
                    saving = true
                    val uri = try {
                        val result = withContext(Dispatchers.Default) {
                            BackgroundRemover.composeOnCanvas(subject, color, r, s, x, y, t)
                        }
                        BitmapOps.save(context, result, format, quality)
                    } catch (e: OutOfMemoryError) {
                        null
                    }
                    saving = false
                    if (uri != null && mode == SaveMode.REPLACE) {
                        replacer(item.uri, uri) { if (it) { vm.refresh(); onClose() } }
                    } else if (uri != null) {
                        Toast.makeText(context, "Saved to Pictures/Gallerix", Toast.LENGTH_SHORT).show()
                        vm.refresh()
                        onClose()
                    } else {
                        Toast.makeText(context, "Could not save", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}

/**
 * The picture being made: the original photo with the scan animation while the subject is found,
 * then the cutout on its background. Sized by the caller to the canvas shape.
 */
@Composable
private fun StageCanvas(
    modifier: Modifier,
    photo: Bitmap,
    cutout: Bitmap?,
    bgColor: Int,
    ratio: Float,
    scale: Float,
    tilt: Float,
    offX: Float,
    offY: Float,
    reveal: Float,
    interactive: Boolean,
    dragging: Boolean,
    guideX: Float?,
    guideY: Float?,
    onStart: () -> Unit,
    onMove: (pan: Offset, zoom: Float, canvasW: Float, canvasH: Float, thresholdPx: Float) -> Unit,
    onEnd: () -> Unit
) {
    val srcRatio = photo.width.toFloat() / photo.height
    val photoImage = remember(photo) { photo.asImageBitmap() }
    val cutImage = remember(cutout) { cutout?.asImageBitmap() }

    Box(
        modifier
            .clipToBounds()
            .pointerInput(interactive) {
                if (!interactive) return@pointerInput
                val threshold = 8.dp.toPx()
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onStart()
                    do {
                        val event = awaitPointerEvent()
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (zoom != 1f || pan != Offset.Zero) {
                            onMove(
                                Offset(pan.x / size.width, pan.y / size.height),
                                zoom, size.width.toFloat(), size.height.toFloat(), threshold
                            )
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    onEnd()
                }
            }
    ) {
        // The original photo, until the cutout has been uncovered
        if (reveal < 1f) {
            Image(
                bitmap = photoImage,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        }

        // The result: background plus subject. While revealing, only the part above the scan line shows.
        if (cutImage != null) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        clipRect(left = 0f, top = 0f, right = size.width, bottom = size.height * reveal) {
                            this@drawWithContent.drawContent()
                        }
                    }
            ) {
                if (ColorMath.alphaOf(bgColor) == 0) drawCheckerboard(8.dp.toPx())
                else drawRect(Color(bgColor))

                val w = CanvasMath.fitWidth(srcRatio, ratio) * scale * size.width
                val h = CanvasMath.fitHeight(srcRatio, ratio) * scale * size.height
                val cx = (0.5f + offX) * size.width
                val cy = (0.5f + offY) * size.height
                rotate(tilt, Offset(cx, cy)) {
                    drawImage(
                        cutImage,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(cutImage.width, cutImage.height),
                        dstOffset = IntOffset((cx - w / 2f).roundToInt(), (cy - h / 2f).roundToInt()),
                        dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
                        filterQuality = FilterQuality.Medium
                    )
                }
            }
        }

        // The animations
        if (cutImage == null) ScanningOverlay(Modifier.fillMaxSize())
        else if (reveal < 1f) RevealScanLine(reveal, Modifier.fillMaxSize())

        // Guide lines while dragging: faint thirds and middle, bright where the subject has snapped
        if (interactive && dragging) {
            Canvas(Modifier.fillMaxSize()) {
                val faint = PillViolet.copy(alpha = 0.35f)
                for (f in listOf(1f / 3f, 0.5f, 2f / 3f)) {
                    drawLine(faint, Offset(f * size.width, 0f), Offset(f * size.width, size.height), 1.dp.toPx())
                    drawLine(faint, Offset(0f, f * size.height), Offset(size.width, f * size.height), 1.dp.toPx())
                }
                val bright = PillCyan.copy(alpha = 0.95f)
                val line = 2.dp.toPx()
                guideX?.let {
                    val gx = (it * size.width).coerceIn(line / 2f, size.width - line / 2f)
                    drawLine(bright, Offset(gx, 0f), Offset(gx, size.height), line)
                }
                guideY?.let {
                    val gy = (it * size.height).coerceIn(line / 2f, size.height - line / 2f)
                    drawLine(bright, Offset(0f, gy), Offset(size.width, gy), line)
                }
            }
        }
    }
}

/** Grey and white squares: what "transparent" looks like. */
private fun DrawScope.drawCheckerboard(cell: Float) {
    drawRect(Color.White)
    val dark = Color(0xFFD0D0D0)
    val cols = ceil(size.width / cell).toInt()
    val rows = ceil(size.height / cell).toInt()
    for (y in 0 until rows) {
        for (x in 0 until cols) {
            if ((x + y) % 2 == 1) drawRect(dark, Offset(x * cell, y * cell), Size(cell, cell))
        }
    }
}