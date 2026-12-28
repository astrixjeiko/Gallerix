package com.astrix.gallerix.ui.collage

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.material.icons.outlined.ViewStream
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.ChoiceRow
import com.astrix.gallerix.ui.components.ColorSelector
import com.astrix.gallerix.ui.components.DialogButton
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.EditorFrame
import com.astrix.gallerix.ui.components.EditorPanel
import com.astrix.gallerix.ui.components.EditorTopBar
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.NeuRadio
import com.astrix.gallerix.ui.components.OptionButton
import com.astrix.gallerix.ui.components.PanelTitle
import com.astrix.gallerix.ui.components.SegmentedControl
import com.astrix.gallerix.ui.components.SettingHint
import com.astrix.gallerix.ui.components.SlidingPicker
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.ValueTag
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.editor.BitmapOps
import com.astrix.gallerix.ui.editor.ImageFormat
import com.astrix.gallerix.ui.theme.gallerix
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

    // Touch, hold and drag a photo onto another cell: the two photos trade places
    fun moveCell(from: Int, to: Int) {
        if (from == to || from !in order.indices || to !in order.indices) return
        order = order.toMutableList().also {
            val t = it[from]; it[from] = it[to]; it[to] = t
        }
        // the selection follows its photo; a photo that was not selected stays unselected
        val sel = selectedCell
        selectedCell = when (sel) { from -> to; to -> from; else -> sel }
        swapping = false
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
        EditorTopBar(
            title = "Collage",
            saveLabel = "Save",
            onSave = { showSave = true },
            onClose = { if (busy == null) { if (edited) showDiscard = true else onClose() } },
            saveEnabled = orderedSources != null && preview != null && busy == null,
        )

        // Preview, with a touch layer on top
        EditorFrame(Modifier.weight(1f)) {
            val bmp = preview
            if (bmp == null) {
                CircularProgressIndicator()
            } else {
                Box(Modifier.aspectRatio(bmp.width.toFloat() / bmp.height).clip(RoundedCornerShape(14.dp))) {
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
                        ghosts = remember(orderedBitmaps) { orderedBitmaps.map { it?.asImageBitmap() } },
                        onTapCell = { handleTap(it) },
                        onTransform = { pan, zoom -> transformSelected(pan, zoom) },
                        onMoveCell = { from, to -> moveCell(from, to) }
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
                Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState())
            ) {
                EditorPanel {
                    SegmentedControl(
                        listOf(CollageMode.FIT.name to "Fit (No Crop)", CollageMode.FILL.name to "Fill (Crop)"),
                        selected = mode.name,
                        onSelect = { mode = CollageMode.valueOf(it) }
                    )
                    Spacer(Modifier.height(4.dp))
                    if (mode == CollageMode.FILL) {
                        Box(Modifier.horizontalScroll(rememberScrollState())) {
                            ChoiceRow(
                                CollageRatio.entries.map { it.name to it.label },
                                selected = ratio.name,
                                onSelect = { ratio = CollageRatio.valueOf(it) }
                            )
                        }
                        if (fillTemplates.size > 1) {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                fillTemplates.forEachIndexed { i, t ->
                                    LayoutThumb(t, ratio, selected = i == fillSel) { fillIndex = i }
                                }
                            }
                        }
                    } else {
                        val current = fitTemplates[fitSel]
                        fun indexOf(vertical: Boolean, count: Int) =
                            fitTemplates.indexOfFirst { it.vertical == vertical && it.groups.size == count }
                        FitLayoutControl(
                            vertical = current.vertical,
                            count = current.groups.size,
                            counts = fitTemplates.filter { it.vertical == current.vertical }.map { it.groups.size }.distinct(),
                            onOrientation = { v ->
                                val i = indexOf(v, current.groups.size)
                                if (i >= 0) fitIndex = i
                            },
                            onCount = { c ->
                                val i = indexOf(current.vertical, c)
                                if (i >= 0) fitIndex = i
                            }
                        )
                        SettingHint("The canvas follows your photos. Nothing is cropped.", Modifier.padding(top = 10.dp))
                    }
                }

                EditorPanel {
                    // the "px" figures are only a friendly scale for the two sliders
                    PanelTitle("Spacing") { ValueTag("${(spacing * 40).roundToInt()} px") }
                    SmoothSlider(value = spacing, onValueChange = { spacing = it })
                    Spacer(Modifier.height(6.dp))
                    PanelTitle("Corner rounding") { ValueTag("${(corner * 70).roundToInt()} px") }
                    SmoothSlider(value = corner, onValueChange = { corner = it })
                }

                EditorPanel {
                    val transparent = Color(background).alpha == 0f
                    PanelTitle("Background color") {
                        ValueTag(if (transparent) "None" else "#%06X".format(background and 0xFFFFFF))
                    }
                    Spacer(Modifier.height(12.dp))
                    // Every color, with the full picker behind the rainbow button
                    ColorSelector(
                        color = background,
                        onColorChange = { background = it },
                        allowTransparent = true
                    )
                    if (transparent) {
                        SettingHint(
                            "Transparent is kept in PNG and WEBP. JPG fills it with white.",
                            Modifier.padding(top = 10.dp)
                        )
                    }
                }

                SettingHint(
                    "Tap a photo in the preview to move, zoom or swap it. Or touch and hold a photo, then drag it onto another to swap them.",
                    Modifier.padding(start = 26.dp, end = 26.dp, bottom = 8.dp)
                )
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
        NeuAlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text("Discard this collage?") },
            text = { Text("Your changes to the photos will be lost.") },
            confirmButton = {
                DialogButton(danger = true, onClick = { showDiscard = false; onClose() }) { Text("Discard") }
            },
            dismissButton = { DialogTextButton(onClick = { showDiscard = false }) { Text("Keep editing") } }
        )
    }

    busy?.let { message ->
        NeuAlertDialog(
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

/**
 * Sits on top of the preview: finds which photo you touched, and handles tap, drag and pinch.
 * Touch and hold a photo, then drag: a small copy follows your finger, the cell under it lights up, and letting go
 * there swaps the two photos ([onMoveCell]). A normal quick drag still moves the selected photo inside its frame.
 */
@Composable
private fun PreviewOverlay(
    plan: CollagePlan,
    selected: Int?,
    swapping: Boolean,
    ghosts: List<ImageBitmap?>,
    onTapCell: (Int?) -> Unit,
    onTransform: (Offset, Float) -> Unit,
    onMoveCell: (Int, Int) -> Unit
) {
    val latestPlan by rememberUpdatedState(plan)
    val latestTap by rememberUpdatedState(onTapCell)
    val latestTransform by rememberUpdatedState(onTransform)
    val latestMove by rememberUpdatedState(onMoveCell)
    val latestSwapping by rememberUpdatedState(swapping)
    val haptic = LocalHapticFeedback.current
    val accent = MaterialTheme.gallerix.accent
    val outline = if (swapping) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary

    var dragFrom by remember { mutableStateOf<Int?>(null) }      // the cell being dragged
    var dragTo by remember { mutableStateOf<Int?>(null) }        // the cell under the finger (not the same one)
    var dragAt by remember { mutableStateOf(Offset.Zero) }       // where the finger is, in this layer's pixels
    val dragEndedAt = remember { longArrayOf(0L) }               // so the lift of the finger is not also a tap

    fun finishDrag(drop: Boolean) {
        val from = dragFrom
        val to = dragTo
        dragFrom = null
        dragTo = null
        dragEndedAt[0] = System.nanoTime()
        if (drop && from != null && to != null) latestMove(from, to)
    }

    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { p ->
                    if (System.nanoTime() - dragEndedAt[0] < 300_000_000L) return@detectTapGestures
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
            // Last in the chain, so it gets the touch first once a hold has started and the others step aside
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { p ->
                        if (latestSwapping) return@detectDragGesturesAfterLongPress
                        val k = latestPlan.width / size.width.toFloat()
                        val hit = latestPlan.rects.indexOfFirst { it.contains(p.x * k, p.y * k) }
                        if (hit >= 0) {
                            dragFrom = hit
                            dragTo = null
                            dragAt = p
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                    onDrag = { change, _ ->
                        val from = dragFrom
                        if (from != null) {
                            dragAt = change.position
                            val k = latestPlan.width / size.width.toFloat()
                            val hit = latestPlan.rects.indexOfFirst { it.contains(change.position.x * k, change.position.y * k) }
                            dragTo = if (hit >= 0 && hit != from) hit else null
                        }
                    },
                    onDragEnd = { finishDrag(true) },
                    onDragCancel = { finishDrag(false) }
                )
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

        val from = dragFrom
        val fromRect = from?.let { plan.rects.getOrNull(it) }
        if (from != null && fromRect != null) {
            // the photo being moved fades back, and the cell it would land in lights up
            drawRoundRect(
                Color.Black.copy(alpha = 0.4f),
                Offset(fromRect.left * k, fromRect.top * k),
                Size(fromRect.width() * k, fromRect.height() * k),
                CornerRadius(plan.radius * k)
            )
            dragTo?.let { to -> plan.rects.getOrNull(to) }?.let { t ->
                drawRoundRect(
                    accent.copy(alpha = 0.22f),
                    Offset(t.left * k, t.top * k),
                    Size(t.width() * k, t.height() * k),
                    CornerRadius(plan.radius * k)
                )
                drawRoundRect(
                    accent,
                    Offset(t.left * k, t.top * k),
                    Size(t.width() * k, t.height() * k),
                    CornerRadius(plan.radius * k),
                    style = Stroke(4.dp.toPx())
                )
            }
            // a small copy of the photo follows the finger
            val image = ghosts.getOrNull(from)
            if (image != null && image.width > 0 && image.height > 0) {
                val aspect = fromRect.width() / fromRect.height()
                val longest = 110.dp.toPx()
                val gw = if (aspect >= 1f) longest else longest * aspect
                val gh = if (aspect >= 1f) longest / aspect else longest
                val srcW: Int
                val srcH: Int
                if (image.width.toFloat() / image.height > aspect) {
                    srcH = image.height; srcW = (image.height * aspect).toInt().coerceAtLeast(1)
                } else {
                    srcW = image.width; srcH = (image.width / aspect).toInt().coerceAtLeast(1)
                }
                val topLeft = Offset(dragAt.x - gw / 2f, dragAt.y - gh / 2f)
                drawImage(
                    image,
                    srcOffset = IntOffset((image.width - srcW) / 2, (image.height - srcH) / 2),
                    srcSize = IntSize(srcW, srcH),
                    dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
                    dstSize = IntSize(gw.roundToInt(), gh.roundToInt()),
                    alpha = 0.92f
                )
                drawRoundRect(Color.White, topLeft, Size(gw, gh), CornerRadius(8.dp.toPx()), style = Stroke(2.dp.toPx()))
            }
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
    EditorPanel {
        if (swapping) {
            PanelTitle("Tap the photo you want to swap with.")
        } else {
            PanelTitle("Photo $number") { ValueTag("${"%.1f".format(adjust.zoom)}x") }
            SettingHint(
                if (fitMode && adjust.zoom <= 1f) "Zoom in to move this photo inside its frame."
                else "Drag to move. Pinch or use the slider to zoom.",
                Modifier.padding(top = 2.dp)
            )
            SmoothSlider(
                value = (adjust.zoom - 1f) / 4f,
                onValueChange = { onZoom(1f + it * 4f) }
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SoftButton(if (swapping) "Cancel swap" else "Swap", onClick = onSwap, icon = if (swapping) Icons.Outlined.Close else Icons.Outlined.SwapHoriz)
            if (!swapping) SoftButton("Reset", onClick = onReset, icon = Icons.Outlined.RestartAlt)
            Spacer(Modifier.weight(1f))
            GradientButton("Done", onClick = onDone, icon = Icons.Outlined.Check)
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

    NeuAlertDialog(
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
                        NeuRadio(selected = preset == p, onClick = { preset = p }, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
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
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ImageFormat.entries.forEach { f ->
                        OptionButton(
                            selected = f == format,
                            onClick = { format = f },
                            text = f.label,
                            modifier = Modifier.weight(1f)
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
            DialogButton(onClick = { onSave(preset, format, quality.roundToInt()) }) { Text("Save") }
        },
        dismissButton = { DialogTextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** The shared slider (a sunken groove and a raised knob). Range 0 to 1. */
@Composable
private fun SmoothSlider(value: Float, onValueChange: (Float) -> Unit) {
    SoftSlider(value = value, onValueChange = onValueChange)
}

/**
 * A tiny drawing of a layout, in the shape of the chosen ratio (Fill mode). Raised when not chosen; when chosen it
 * sinks in and its squares take the accent colour.
 */
@Composable
private fun LayoutThumb(
    template: CollageTemplate,
    ratio: CollageRatio,
    selected: Boolean,
    onClick: () -> Unit
) {
    val x = MaterialTheme.gallerix
    val cellColor by animateColorAsState(
        if (selected) x.accent else x.textTertiary.copy(alpha = 0.8f), tween(250), label = "thumbCells"
    )
    Box(
        Modifier
            .then(if (selected) Modifier.neuInset(14.dp) else Modifier.neuRaised(14.dp, NeuDepth.Button))
            .clip(RoundedCornerShape(14.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(7.dp)
    ) {
        Canvas(
            Modifier
                .height(44.dp)
                .aspectRatio(ratio.aspect)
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
}

/**
 * Fit mode: how the photos are lined up. The left switch picks the direction (columns side by side, or rows
 * on top of each other), the bar beside it picks how many. 1 is one long strip. Both slide to the new choice.
 */
@Composable
private fun FitLayoutControl(
    vertical: Boolean,
    count: Int,
    counts: List<Int>,
    onOrientation: (Boolean) -> Unit,
    onCount: (Int) -> Unit
) {
    val x = MaterialTheme.gallerix
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // direction: rows or columns (two slots of 44 dp)
        SlidingPicker(
            count = 2,
            selectedIndex = if (vertical) 1 else 0,
            onSelect = { onOrientation(it == 1) },
            modifier = Modifier.width(100.dp)
        ) { i, active ->
            val tint by animateColorAsState(if (active) x.accent else x.textTertiary, tween(250), label = "dirTint")
            Icon(
                if (i == 1) Icons.Outlined.ViewColumn else Icons.Outlined.ViewStream,
                if (i == 1) "Columns" else "Rows",
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        // how many
        SlidingPicker(
            count = counts.size,
            selectedIndex = counts.indexOf(count),
            onSelect = { onCount(counts[it]) },
            modifier = Modifier.weight(1f)
        ) { i, active ->
            val tint by animateColorAsState(if (active) x.accent else x.textTertiary, tween(250), label = "countTint")
            Text(
                "${counts[i]}",
                fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
                color = tint
            )
        }
    }
}