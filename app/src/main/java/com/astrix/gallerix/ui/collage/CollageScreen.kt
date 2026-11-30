package com.astrix.gallerix.ui.collage

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.editor.BitmapOps
import com.astrix.gallerix.ui.editor.ImageFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val BACKGROUNDS = listOf(
    0xFFFFFFFF.toInt(),   // white
    0xFF000000.toInt(),   // black
    0xFF9E47FF.toInt(),   // purple
    0xFF14B8FF.toInt(),   // cyan
    0xFFFF8AD4.toInt(),   // pink
    0x00000000            // transparent (PNG and WEBP only)
)

@Composable
fun CollageScreen(
    vm: MediaViewModel,
    onClose: () -> Unit,
    defaultFormat: ImageFormat = ImageFormat.JPEG,
    defaultQuality: Int = 92
) {
    val photos = vm.collageItems
    if (photos.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fillTemplates = remember(photos) { CollageTemplates.forCount(photos.size) }
    val fitTemplates = remember(photos) { FitTemplates.forCount(photos.size) }
    if (fillTemplates.isEmpty() || fitTemplates.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    var mode by remember { mutableStateOf(CollageMode.FIT) }   // FIT = nothing is cropped
    var ratio by remember { mutableStateOf(CollageRatio.SQUARE) }
    var fillIndex by remember { mutableIntStateOf(0) }
    var fitIndex by remember { mutableIntStateOf(-1) }          // -1 = the default layout
    var spacing by remember { mutableFloatStateOf(0.3f) }
    var corner by remember { mutableFloatStateOf(0.2f) }
    var background by remember { mutableIntStateOf(BACKGROUNDS[0]) }
    var loaded by remember { mutableStateOf<List<Bitmap?>>(emptyList()) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var sources by remember { mutableStateOf<List<Pair<Int, Int>>?>(null) }
    var showSave by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }

    // order[cell] = which photo sits in that cell. adjusts[photo] = its zoom and position.
    var order by remember(photos) { mutableStateOf(photos.indices.toList()) }
    var adjusts by remember(photos) { mutableStateOf(List(photos.size) { CellAdjust() }) }
    var selectedCell by remember { mutableStateOf<Int?>(null) }
    var swapping by remember { mutableStateOf(false) }
    var showDiscard by remember { mutableStateOf(false) }

    val fitSel = if (fitIndex in fitTemplates.indices) fitIndex
    else FitTemplates.defaultIndex(fitTemplates, photos.size)
    val fillSel = fillIndex.coerceIn(0, fillTemplates.lastIndex)

    // Everything below is in CELL order (the order you see on screen)
    val orderedItems = remember(photos, order) { order.map { photos[it] } }
    val orderedBitmaps = remember(loaded, order) {
        if (loaded.size == order.size) order.map { loaded[it] } else emptyList()
    }
    val orderedAdjusts = remember(adjusts, order) { order.map { adjusts[it] } }
    val orderedSources = remember(sources, order) { sources?.let { s -> order.map { s[it] } } }

    // True once you have swapped, moved or zoomed a photo
    val edited = order != photos.indices.toList() || adjusts.any { it != CellAdjust() }

    // Small versions of the photos, loaded once, for the preview
    LaunchedEffect(photos) {
        loaded = coroutineScope {
            photos.map { item ->
                async(Dispatchers.IO) { BitmapOps.load(context, item.uri, 1024) }
            }.awaitAll()
        }
    }

    // The real pixel size of each original photo (needed for Auto size and the export)
    LaunchedEffect(loaded) {
        if (loaded.isEmpty()) return@LaunchedEffect
        val hints = loaded.map { b -> if (b != null && b.height > 0) b.width.toFloat() / b.height else null }
        sources = CollageExporter.sourceSizes(context, photos, hints)
    }

    // Redraw the preview whenever anything changes (an older redraw is cancelled)
    LaunchedEffect(
        mode, ratio, fillSel, fitSel, spacing, corner, background, orderedBitmaps, orderedAdjusts
    ) {
        if (orderedBitmaps.isEmpty()) return@LaunchedEffect
        val longSide = 900
        preview = withContext(Dispatchers.Default) {
            if (mode == CollageMode.FILL) {
                val (pw, ph) = CollageRenderer.outputSize(ratio, longSide)
                val style = CollageStyle(ratio, fillTemplates[fillSel], spacing, corner, background)
                CollageRenderer.render(pw, ph, style, orderedBitmaps, orderedAdjusts)
            } else {
                val aspects = orderedBitmaps.map { b ->
                    if (b != null && b.height > 0) b.width.toFloat() / b.height else 1f
                }
                val fit = FitCollage.layout(aspects, fitTemplates[fitSel], spacing)
                val (pw, ph) = FitCollage.outputSize(fit.width / fit.height, longSide)
                FitCollage.render(pw, ph, fit, background, corner, orderedBitmaps, orderedAdjusts)
            }
        }
    }

    // ---- the layout in output pixels: used for the preview touch areas and for the export ----
    fun makePlan(longSide: Int): CollagePlan =
        if (mode == CollageMode.FILL) {
            CollageExporter.planFill(
                CollageStyle(ratio, fillTemplates[fillSel], spacing, corner, background), longSide
            )
        } else {
            val aspects = orderedBitmaps.map { b ->
                if (b != null && b.height > 0) b.width.toFloat() / b.height else 1f
            }
            CollageExporter.planFit(
                FitCollage.layout(aspects, fitTemplates[fitSel], spacing), corner, background, longSide
            )
        }

    fun longSideFor(preset: SizePreset): Int {
        return if (preset == SizePreset.AUTO) {
            if (orderedSources == null) 2048 else CollageExporter.autoLongSide({ makePlan(it) },
                orderedSources, orderedAdjusts)
        } else preset.longSide
    }

    fun infoFor(preset: SizePreset): SizeInfo {
        val plan = makePlan(longSideFor(preset))
        val enlarged = orderedSources != null &&
                CollageExporter.maxEnlarge(plan, orderedSources, orderedAdjusts) > CollageExporter.MAX_ENLARGE
        return SizeInfo(plan.width, plan.height, enlarged)
    }

    fun setAdjust(photoIndex: Int, adjust: CellAdjust) {
        adjusts = adjusts.toMutableList().also { it[photoIndex] = adjust }
    }

    // A tap in the preview: select a photo, or finish a swap
    fun handleTap(hit: Int?) {
        val sel = selectedCell
        when {
            swapping && sel != null && hit != null && hit != sel -> {
                order = order.toMutableList().also {
                    val t = it[sel]; it[sel] = it[hit]; it[hit] = t
                }
                selectedCell = hit
                swapping = false
            }
            swapping -> swapping = false
            hit == sel -> selectedCell = null
            else -> selectedCell = hit
        }
    }

    // Drag and pinch on the selected photo
    fun transformSelected(panPlan: Offset, zoomChange: Float) {
        val cell = selectedCell ?: return
        val photoIndex = order.getOrNull(cell) ?: return
        val rect = makePlan(900).rects.getOrNull(cell) ?: return
        val bmp = loaded.getOrNull(photoIndex) ?: return
        val a = adjusts[photoIndex]
        val newZoom = (a.zoom * zoomChange).coerceIn(1f, 5f)
        val (dx, dy) = CollageRenderer.panDelta(rect, bmp.width, bmp.height, newZoom, panPlan.x, panPlan.y)
        setAdjust(
            photoIndex,
            CellAdjust(newZoom, (a.panX + dx).coerceIn(-1f, 1f), (a.panY + dy).coerceIn(-1f, 1f))
        )
    }

    BackHandler(enabled = edited && selectedCell == null && busy == null) { showDiscard = true }

    // Back deselects first; while saving, back does nothing
    BackHandler(enabled = selectedCell != null) {
        selectedCell = null
        swapping = false
    }
    BackHandler(enabled = busy != null) { }

    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding().navigationBarsPadding()
    ) {
        // Top bar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = { if (edited) showDiscard = true else onClose() },
                enabled = busy == null
            ) { Text("Cancel") }
            Text(
                "Collage",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp)
            )
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { showSave = true },
                enabled = orderedSources != null && preview != null && busy == null
            ) { Text("Save") }
        }

        // Preview, with a touch layer on top
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp = preview
            if (bmp == null) {
                CircularProgressIndicator()
            } else {
                Box(Modifier.aspectRatio(bmp.width.toFloat() / bmp.height)) {
                    Image(
                        bitmap = remember(bmp) { bmp.asImageBitmap() },
                        contentDescription = "Collage preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                    PreviewOverlay(
                        plan = makePlan(900),
                        selected = selectedCell,
                        swapping = swapping,
                        onTapCell = { handleTap(it) },
                        onTransform = { pan, zoom -> transformSelected(pan, zoom) }
                    )
                }
            }
        }

        val cell = selectedCell
        if (cell != null && order.getOrNull(cell) != null) {
            // ---- panel for the selected photo ----
            val photoIndex = order[cell]
            PhotoPanel(
                number = cell + 1,
                adjust = adjusts[photoIndex],
                swapping = swapping,
                fitMode = mode == CollageMode.FIT,
                onZoom = { z -> setAdjust(photoIndex, adjusts[photoIndex].copy(zoom = z)) },
                onSwap = { swapping = !swapping },
                onReset = { setAdjust(photoIndex, CellAdjust()) },
                onDone = { selectedCell = null; swapping = false }
            )
        } else {
            // ---- controls for the whole collage ----
            Column(
                Modifier.fillMaxWidth().heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Tap a photo in the preview to move, zoom or swap it.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == CollageMode.FIT,
                        onClick = { mode = CollageMode.FIT },
                        label = { Text("Fit (no cropping)") }
                    )
                    FilterChip(
                        selected = mode == CollageMode.FILL,
                        onClick = { mode = CollageMode.FILL },
                        label = { Text("Fill (crop to ratio)") }
                    )
                }

                if (mode == CollageMode.FILL) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CollageRatio.entries.forEach { r ->
                            FilterChip(selected = r == ratio, onClick = { ratio = r }, label = { Text(r.label) })
                        }
                    }
                    if (fillTemplates.size > 1) {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            fillTemplates.forEachIndexed { i, t ->
                                LayoutThumb(t, ratio, selected = i == fillSel) { fillIndex = i }
                            }
                        }
                    }
                } else {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        fitTemplates.forEachIndexed { i, t ->
                            FilterChip(selected = i == fitSel, onClick = { fitIndex = i }, label = { Text(t.name) })
                        }
                    }
                    Text(
                        "The canvas follows your photos. Nothing is cropped.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Text("Spacing", style = MaterialTheme.typography.labelLarge)
                SmoothSlider(value = spacing, onValueChange = { spacing = it })

                Text("Corners", style = MaterialTheme.typography.labelLarge)
                SmoothSlider(value = corner, onValueChange = { corner = it })

                Text("Background", style = MaterialTheme.typography.labelLarge)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BACKGROUNDS.forEach { color ->
                        Swatch(color, selected = color == background) { background = color }
                    }
                }
                if (Color(background).alpha == 0f) {
                    Text(
                        "Transparent is kept in PNG and WEBP. JPG fills it with white.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showSave) {
        SaveDialog(
            defaultFormat = defaultFormat,
            defaultQuality = defaultQuality,
            transparentBackground = Color(background).alpha == 0f,
            infoFor = { infoFor(it) },
            onDismiss = { showSave = false },
            onSave = { preset, format, quality ->
                showSave = false
                if (orderedSources != null) {
                    // Snapshots, so nothing changes while the export runs
                    val items = orderedItems
                    scope.launch {
                        try {
                            val plan = makePlan(longSideFor(preset))
                            busy = "Preparing..."
                            val bitmap = CollageExporter.export(context, items,
                                orderedSources, plan, orderedAdjusts
                            ) { done ->
                                busy = "Placing photo $done of ${items.size}..."
                            }
                            if (bitmap == null) {
                                busy = null
                                Toast.makeText(
                                    context, "Not enough memory. Try a smaller size.", Toast.LENGTH_LONG
                                ).show()
                            } else {
                                busy = "Saving..."
                                val uri = BitmapOps.save(context, bitmap, format, quality)
                                busy = null
                                if (uri != null) {
                                    Toast.makeText(
                                        context,
                                        "Saved ${plan.width} x ${plan.height} to Pictures/Gallerix",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    vm.refresh()
                                    onClose()
                                } else {
                                    Toast.makeText(context, "Could not save", Toast.LENGTH_SHORT).show()
                                }
                            }
                        } catch (_: OutOfMemoryError) {
                            busy = null
                            Toast.makeText(
                                context, "Not enough memory. Try a smaller size.", Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }
        )
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text("Discard this collage?") },
            text = { Text("Your changes to the photos will be lost.") },
            confirmButton = {
                Button(onClick = { showDiscard = false; onClose() }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text("Keep editing") } }
        )
    }

    busy?.let { message ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Saving collage") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(message)
                }
            },
            confirmButton = {}
        )
    }
}

/** Sits on top of the preview: finds which photo you touched, and handles drag and pinch. */
@Composable
private fun PreviewOverlay(
    plan: CollagePlan,
    selected: Int?,
    swapping: Boolean,
    onTapCell: (Int?) -> Unit,
    onTransform: (Offset, Float) -> Unit
) {
    val latestPlan by rememberUpdatedState(plan)
    val latestTap by rememberUpdatedState(onTapCell)
    val latestTransform by rememberUpdatedState(onTransform)
    val outline = if (swapping) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary

    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { p ->
                    val k = latestPlan.width / size.width.toFloat()   // output pixels per screen pixel
                    val hit = latestPlan.rects.indexOfFirst { it.contains(p.x * k, p.y * k) }
                    latestTap(if (hit >= 0) hit else null)
                }
            }
            .pointerInput(selected != null) {
                if (selected == null) return@pointerInput
                detectTransformGestures { _, pan, zoom, _ ->
                    val k = latestPlan.width / size.width.toFloat()
                    latestTransform(Offset(pan.x * k, pan.y * k), zoom)
                }
            }
    ) {
        val k = size.width / plan.width.toFloat()
        val r = selected?.let { plan.rects.getOrNull(it) }
        if (r != null) {
            drawRoundRect(
                outline,
                Offset(r.left * k, r.top * k),
                Size(r.width() * k, r.height() * k),
                CornerRadius(plan.radius * k),
                style = Stroke(3.dp.toPx())
            )
        }
    }
}

@Composable
private fun PhotoPanel(
    number: Int,
    adjust: CellAdjust,
    swapping: Boolean,
    fitMode: Boolean,
    onZoom: (Float) -> Unit,
    onSwap: () -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (swapping) {
            Text("Tap the photo you want to swap with.", style = MaterialTheme.typography.titleSmall)
        } else {
            Text("Photo $number", style = MaterialTheme.typography.titleSmall)
            Text(
                if (fitMode && adjust.zoom <= 1f) "Zoom in to move this photo inside its frame."
                else "Drag to move. Pinch or use the slider to zoom.",
                style = MaterialTheme.typography.bodySmall
            )
            Text("Zoom: ${"%.1f".format(adjust.zoom)}x", style = MaterialTheme.typography.labelLarge)
            SmoothSlider(
                value = (adjust.zoom - 1f) / 4f,
                onValueChange = { onZoom(1f + it * 4f) }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onSwap) { Text(if (swapping) "Cancel swap" else "Swap") }
            if (!swapping) OutlinedButton(onClick = onReset) { Text("Reset") }
            Spacer(Modifier.weight(1f))
            Button(onClick = onDone) { Text("Done") }
        }
    }
}

@Composable
private fun SaveDialog(
    defaultFormat: ImageFormat,
    defaultQuality: Int,
    transparentBackground: Boolean,
    infoFor: (SizePreset) -> SizeInfo,
    onDismiss: () -> Unit,
    onSave: (SizePreset, ImageFormat, Int) -> Unit
) {
    var preset by remember { mutableStateOf(SizePreset.AUTO) }
    var format by remember { mutableStateOf(defaultFormat) }
    var quality by remember { mutableFloatStateOf(defaultQuality.coerceIn(50, 100).toFloat()) }
    val infos = remember { SizePreset.entries.associateWith { infoFor(it) } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save collage") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Size", style = MaterialTheme.typography.labelLarge)
                SizePreset.entries.forEach { p ->
                    val info = infos.getValue(p)
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { preset = p },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = preset == p, onClick = { preset = p })
                        Column {
                            Text(p.label)
                            Text(
                                "${info.width} x ${info.height} px" +
                                        if (info.enlarged) " - photos enlarged, may look soft" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (info.enlarged) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text("Format", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ImageFormat.entries.forEach { f ->
                        FilterChip(
                            selected = f == format,
                            onClick = { format = f },
                            label = { Text(f.label) }
                        )
                    }
                }
                if (format != ImageFormat.PNG) {
                    Text(
                        "Quality: ${quality.roundToInt()}" +
                                if (format == ImageFormat.WEBP) "  (100 = lossless)" else "",
                        style = MaterialTheme.typography.labelLarge
                    )
                    SmoothSlider(
                        value = (quality - 50f) / 50f,
                        onValueChange = { quality = 50f + it * 50f }
                    )
                }
                if (transparentBackground && format == ImageFormat.JPEG) {
                    Text(
                        "JPG cannot be transparent, so transparent areas become white.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    "Saved as a new image in Pictures/Gallerix. Your original photos are not changed. " +
                            "HEIC and AVIF cannot be created on Android.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(preset, format, quality.roundToInt()) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** A slider drawn by hand, so the handle always follows the value. Range 0 to 1. */
@Composable
private fun SmoothSlider(value: Float, onValueChange: (Float) -> Unit) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val activeColor = MaterialTheme.colorScheme.primary
    val latestChange by rememberUpdatedState(onValueChange)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .pointerInput(Unit) {
                val pad = 14.dp.toPx()
                detectTapGestures { p ->
                    latestChange(((p.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                val pad = 14.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { p ->
                        latestChange(((p.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        latestChange(((change.position.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f))
                    }
                )
            }
    ) {
        val pad = 14.dp.toPx()
        val usable = size.width - 2 * pad
        val cy = size.height / 2f
        val x = pad + usable * value.coerceIn(0f, 1f)
        drawLine(trackColor, Offset(pad, cy), Offset(pad + usable, cy), strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
        drawLine(activeColor, Offset(pad, cy), Offset(x, cy), strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(activeColor, 11.dp.toPx(), Offset(x, cy))
    }
}

/** A tiny drawing of a layout, in the shape of the chosen ratio (Fill mode). */
@Composable
private fun LayoutThumb(
    template: CollageTemplate,
    ratio: CollageRatio,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cellColor = MaterialTheme.colorScheme.onSurfaceVariant
    val border = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    Canvas(
        Modifier
            .height(52.dp)
            .aspectRatio(ratio.aspect)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(2.dp, border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        val gap = 3.dp.toPx()
        CollageRenderer.cellRects(template.cells, size.width, size.height, gap).forEach { r ->
            drawRoundRect(
                cellColor,
                Offset(r.left, r.top),
                Size(r.width(), r.height()),
                CornerRadius(2.dp.toPx())
            )
        }
    }
}

@Composable
private fun Swatch(argb: Int, selected: Boolean, onClick: () -> Unit) {
    val transparent = Color(argb).alpha == 0f
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (transparent) MaterialTheme.colorScheme.surfaceVariant else Color(argb))
            .border(
                if (selected) 3.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (transparent) Icon(Icons.Outlined.Block, "Transparent", Modifier.size(18.dp))
    }
}