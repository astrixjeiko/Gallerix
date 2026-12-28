package com.astrix.gallerix.ui.editor

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.RotateLeft
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.EditorFrame
import com.astrix.gallerix.ui.components.EditorPanel
import com.astrix.gallerix.ui.components.EditorToolBar
import com.astrix.gallerix.ui.components.EditorTopBar
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.HintStrip
import com.astrix.gallerix.ui.components.OptionButton
import com.astrix.gallerix.ui.components.OptionGrid
import com.astrix.gallerix.ui.components.PanelTitle
import com.astrix.gallerix.ui.components.SaveImageDialog
import com.astrix.gallerix.ui.components.SaveMode
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.TabSpec
import com.astrix.gallerix.ui.components.ValueTag
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.originalImageFormat
import com.astrix.gallerix.ui.components.rememberOriginalReplacer
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

private enum class Tool(val label: String, val icon: ImageVector) {
    Crop("Crop", Icons.Outlined.Crop),
    Rotate("Rotate", Icons.AutoMirrored.Outlined.RotateRight),
    Flip("Flip", Icons.Outlined.Flip),
    Tilt("Tilt", Icons.Outlined.Straighten)
}

/** The crop shapes offered. ratio = width / height as written; "Reverse" turns it on its side. 0 = free, -1 = original. */
private class Ratio(val key: String, val label: String, val a: Float, val b: Float)

private val Ratios = listOf(
    Ratio("free", "Free", 0f, 0f),
    Ratio("orig", "Original", -1f, -1f),
    Ratio("1:1", "1:1", 1f, 1f),
    Ratio("2:3", "2:3", 2f, 3f),
    Ratio("3:4", "3:4", 3f, 4f),
    Ratio("4:5", "4:5", 4f, 5f),
    Ratio("9:16", "9:16", 9f, 16f)
)

private val FullRect = Rect(0f, 0f, 1f, 1f)

/**
 * Edit Image: Crop, Rotate, Flip and Tilt, with Undo (the last 3 steps) and Save.
 * Crop: pick a shape (or Free), drag the box; the crop is applied when you switch tool or press Save.
 * Flip: swipe up or down on the photo to flip it, sideways to mirror it.
 */
@Composable
fun EditorScreen(
    vm: MediaViewModel,
    onClose: () -> Unit,
    defaultFormat: ImageFormat = ImageFormat.JPEG,
    defaultQuality: Int = 92,
    preserveExif: Boolean = false
) {
    val item = vm.editorItem
    if (item == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var history by remember { mutableStateOf<List<Bitmap>>(emptyList()) } // for Undo
    var turns by remember { mutableStateOf<List<Int>>(emptyList()) }      // quarter turns done by each edit
    var tool by remember { mutableStateOf(Tool.Crop) }
    var angle by remember { mutableFloatStateOf(0f) }
    var crop by remember { mutableStateOf(FullRect) }
    var ratioKey by remember { mutableStateOf("free") }
    var reversed by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(item.uri) {
        BitmapOps.load(context, item.uri)?.let { history = listOf(it) }
    }
    val current = history.lastOrNull()

    fun isFull(r: Rect) = r.left <= 0.001f && r.top <= 0.001f && r.right >= 0.999f && r.bottom >= 0.999f

    // Runs one edit in the background and pushes the result onto the history
    fun edit(quarterTurns: Int = 0, op: (Bitmap) -> Bitmap) {
        val src = current ?: return
        scope.launch {
            busy = true
            try {
                val result = withContext(Dispatchers.Default) { op(src) }
                history = (history + result).takeLast(4)
                turns = turns + quarterTurns
                crop = FullRect
            } catch (e: OutOfMemoryError) {
                Toast.makeText(context, "Not enough memory for this photo", Toast.LENGTH_LONG).show()
            } finally {
                busy = false
            }
        }
    }

    // Cuts the photo to the crop box (if one is set), then carries on
    fun commitCrop(after: () -> Unit = {}) {
        val src = current ?: return
        val c = crop
        if (isFull(c)) { after(); return }
        scope.launch {
            busy = true
            try {
                val result = withContext(Dispatchers.Default) { BitmapOps.crop(src, c.left, c.top, c.right, c.bottom) }
                history = (history + result).takeLast(4)
                turns = turns + 0
                crop = FullRect
                after()
            } catch (e: OutOfMemoryError) {
                Toast.makeText(context, "Not enough memory for this photo", Toast.LENGTH_LONG).show()
            } finally {
                busy = false
            }
        }
    }

    fun pickRatio(r: Ratio, reverse: Boolean) {
        val bmp = current ?: return
        ratioKey = r.key
        crop = when {
            r.a == 0f || r.a < 0f -> FullRect                       // Free and Original start as the whole photo
            else -> presetRect(if (reverse) r.b / r.a else r.a / r.b, bmp)
        }
    }

    fun selectTool(next: Tool) {
        if (next == tool) return
        if (tool == Tool.Crop) commitCrop()
        angle = 0f
        tool = next
    }

    // The swipe gesture lives in a block that keeps running between edits. If it called edit() directly it would
    // keep flipping the photo it saw first, so it goes through these, which always hold the newest version.
    val swipeMirror = rememberUpdatedState { edit { BitmapOps.flipHorizontal(it) } }
    val swipeFlip = rememberUpdatedState { edit { BitmapOps.flipVertical(it) } }

    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding().navigationBarsPadding()
    ) {
        EditorTopBar(
            title = "Edit Image",
            saveLabel = "Save",
            onSave = { commitCrop { showSave = true } },
            onClose = onClose,
            saveEnabled = current != null && !busy,
            onUndo = if (history.size > 1) {
                { history = history.dropLast(1); turns = turns.dropLast(1); angle = 0f; crop = FullRect }
            } else null,
            undoEnabled = !busy,
        )

        // The picture, with a small info chip on each side
        EditorFrame(Modifier.weight(1f)) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(tool) {
                            if (tool != Tool.Flip) return@pointerInput
                            var dx = 0f
                            var dy = 0f
                            detectDragGestures(
                                onDragStart = { dx = 0f; dy = 0f },
                                onDrag = { change, drag -> change.consume(); dx += drag.x; dy += drag.y },
                                onDragEnd = {
                                    if (max(abs(dx), abs(dy)) > 80f) {
                                        // (the .value is read now, so it is always the newest photo)
                                        if (abs(dx) > abs(dy)) swipeMirror.value() else swipeFlip.value()
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (current != null) {
                        val picture = remember(current) { current.asImageBitmap() }
                        val aspect = current.width.toFloat() / current.height
                        val zoom = BitmapOps.tiltScale(current.width, current.height, angle)
                        Box(Modifier.aspectRatio(aspect).clipToBounds()) {
                            Image(
                                bitmap = picture,
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    rotationZ = angle
                                    scaleX = zoom
                                    scaleY = zoom
                                }
                            )
                            if (tool == Tool.Crop) CropOverlay(crop) { crop = it }
                            // a fixed grid to line the horizon or a building up against while tilting
                            if (tool == Tool.Tilt) TiltGrid()
                        }
                    }
                    if (current == null || busy) CircularProgressIndicator()
                }
            }
        }

        // Options for the chosen tool
        EditorPanel {
            when (tool) {
                Tool.Crop -> {
                    val chosen = Ratios.firstOrNull { it.key == ratioKey }
                    val canReverse = chosen != null && chosen.a > 0f && chosen.a != chosen.b
                    PanelTitle("Aspect Ratio") {
                        val flipText = if (canReverse) {
                            // what you get when you press it: the other way round
                            if (reversed) chosen.label else "${chosen.b.toInt()}:${chosen.a.toInt()}"
                        } else ""
                        ReverseChip(
                            text = if (flipText.isEmpty()) "Reverse" else "Reverse $flipText",
                            enabled = canReverse
                        ) {
                            reversed = !reversed
                            chosen?.let { pickRatio(it, reversed) }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OptionGrid(Ratios + Ratio("swap", "", 0f, 0f), perRow = 4) { r, cellModifier ->
                        if (r.key == "swap") {
                            OptionButton(
                                selected = false, icon = Icons.Outlined.SwapHoriz, modifier = cellModifier,
                                onClick = {
                                    if (canReverse) { reversed = !reversed; pickRatio(chosen, reversed)
                                    }
                                }
                            )
                        } else {
                            val shown = if (reversed && r.a > 0f && r.a != r.b && r.key == ratioKey)
                                "${r.b.toInt()}:${r.a.toInt()}" else r.label
                            OptionButton(
                                selected = r.key == ratioKey, text = shown, modifier = cellModifier,
                                onClick = { pickRatio(r, reversed) }
                            )
                        }
                    }
                }
                Tool.Rotate -> {
                    PanelTitle("Rotate")
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OptionButton(
                            selected = false, text = "Left 90\u00B0", icon = Icons.AutoMirrored.Outlined.RotateLeft,
                            height = 46.dp, modifier = Modifier.weight(1f),
                            onClick = { edit(quarterTurns = -1) { BitmapOps.rotate90(BitmapOps.rotate90(BitmapOps.rotate90(it))) } }
                        )
                        OptionButton(
                            selected = false, text = "Right 90\u00B0", icon = Icons.AutoMirrored.Outlined.RotateRight,
                            height = 46.dp, modifier = Modifier.weight(1f),
                            onClick = { edit(quarterTurns = 1) { BitmapOps.rotate90(it) } }
                        )
                    }
                }
                Tool.Flip -> {
                    HintStrip(
                        Icons.Outlined.SwapVert, "Flip / Mirror Gesture",
                        "Swipe up/down to flip, sideways to mirror"
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OptionButton(
                            selected = false, text = "Mirror", icon = Icons.Outlined.Flip,
                            height = 46.dp, modifier = Modifier.weight(1f),
                            onClick = { edit { BitmapOps.flipHorizontal(it) } }
                        )
                        OptionButton(
                            selected = false, text = "Flip", icon = Icons.Outlined.SwapVert,
                            height = 46.dp, modifier = Modifier.weight(1f),
                            onClick = { edit { BitmapOps.flipVertical(it) } }
                        )
                    }
                }
                Tool.Tilt -> {
                    PanelTitle("Tilt") { ValueTag("%.1f\u00B0".format(angle)) }
                    SoftSlider(
                        value = (angle + 45f) / 90f,
                        onValueChange = { v ->
                            val a = v * 90f - 45f
                            angle = if (abs(a) < 1f) 0f else a   // easy to land exactly on 0
                        }
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                    ) {
                        SoftButton("Cancel", onClick = { angle = 0f }, icon = Icons.Outlined.Close)
                        GradientButton("Apply", enabled = abs(angle) > 0.05f && !busy, onClick = {
                            val a = angle
                            angle = 0f
                            edit { BitmapOps.straighten(it, a) }
                        }, icon = Icons.Outlined.Check)
                    }
                }
            }
        }

        EditorToolBar(
            tabs = Tool.entries.map { TabSpec(it.label, it.icon) },
            selectedIndex = tool.ordinal,
            onSelect = { selectTool(Tool.entries[it]) }
        )
    }

    val replacer = rememberOriginalReplacer()
    if (showSave && current != null) {
        SaveImageDialog(
            defaultFormat,
            defaultQuality,
            onDismiss = { showSave = false },
            replaceFormat = originalImageFormat(context, item.uri),
            onSave = { format, quality, mode ->
                showSave = false
                scope.launch {
                    busy = true
                    val uri = BitmapOps.save(context, current, format, quality, if (preserveExif) item.uri else null)
                    busy = false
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

/** "Reverse 16:9": a small raised capsule that turns the crop shape on its side. */
@Composable
private fun ReverseChip(text: String, enabled: Boolean, onClick: () -> Unit) {
    val x = MaterialTheme.gallerix
    Row(
        Modifier
            .then(if (enabled) Modifier else Modifier.graphicsLayer { alpha = 0.45f })
            .neuInset(999.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(Icons.Outlined.SwapHoriz, null, tint = x.accent, modifier = Modifier.size(14.dp))
        Text(text, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = x.accent)
    }
}

/** Makes a centered crop box with the wanted shape (width / height). */
private fun presetRect(ratio: Float, bmp: Bitmap): Rect {
    if (ratio <= 0f) return FullRect
    val a = bmp.width.toFloat() / bmp.height
    val fw: Float
    val fh: Float
    if (ratio / a >= 1f) { fw = 1f; fh = a / ratio } else { fw = ratio / a; fh = 1f }
    return Rect((1 - fw) / 2, (1 - fh) / 2, (1 + fw) / 2, (1 + fh) / 2)
}

/** Draggable crop box. crop is stored as fractions (0 to 1) of the picture. */
@Composable
private fun CropOverlay(crop: Rect, onChange: (Rect) -> Unit) {
    val latest by rememberUpdatedState(crop)
    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            var active = -1   // 0..3 = corners, 4 = move the whole box
            detectDragGestures(
                onDragStart = { p ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val c = latest
                    val hit = 56.dp.toPx()
                    val corners = listOf(
                        Offset(c.left * w, c.top * h), Offset(c.right * w, c.top * h),
                        Offset(c.left * w, c.bottom * h), Offset(c.right * w, c.bottom * h)
                    )
                    val near = corners.indexOfFirst { (it - p).getDistance() < hit }
                    active = when {
                        near >= 0 -> near
                        Rect(c.left * w, c.top * h, c.right * w, c.bottom * h).contains(p) -> 4
                        else -> -1
                    }
                },
                onDrag = { change, drag ->
                    change.consume()
                    if (active >= 0) {
                        val dx = drag.x / size.width
                        val dy = drag.y / size.height
                        val c = latest
                        val min = 0.1f
                        var l = c.left
                        var t = c.top
                        var r = c.right
                        var b = c.bottom
                        when (active) {
                            0 -> { l = (l + dx).coerceIn(0f, r - min); t = (t + dy).coerceIn(0f, b - min) }
                            1 -> { r = (r + dx).coerceIn(l + min, 1f); t = (t + dy).coerceIn(0f, b - min) }
                            2 -> { l = (l + dx).coerceIn(0f, r - min); b = (b + dy).coerceIn(t + min, 1f) }
                            3 -> { r = (r + dx).coerceIn(l + min, 1f); b = (b + dy).coerceIn(t + min, 1f) }
                            4 -> {
                                val cw = r - l
                                val ch = b - t
                                l = (l + dx).coerceIn(0f, 1f - cw)
                                t = (t + dy).coerceIn(0f, 1f - ch)
                                r = l + cw
                                b = t + ch
                            }
                        }
                        onChange(Rect(l, t, r, b))
                    }
                }
            )
        }
    ) {
        val l = crop.left * size.width
        val t = crop.top * size.height
        val r = crop.right * size.width
        val b = crop.bottom * size.height
        val dim = Color(0x99000000)
        // Darken everything outside the crop box
        drawRect(dim, Offset.Zero, Size(size.width, t))
        drawRect(dim, Offset(0f, b), Size(size.width, size.height - b))
        drawRect(dim, Offset(0f, t), Size(l, b - t))
        drawRect(dim, Offset(r, t), Size(size.width - r, b - t))
        drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(3.dp.toPx()))
        listOf(l to t, r to t, l to b, r to b).forEach { (x, y) ->
            drawCircle(Color.White, 9.dp.toPx(), Offset(x, y))
        }
    }
}

/**
 * Straightening grid for the Tilt tool: it stays still while the photo turns under it, so a horizon or a
 * building edge can be lined up with its lines. A little stronger through the middle.
 */
@Composable
private fun TiltGrid() {
    Canvas(Modifier.fillMaxSize()) {
        val divisions = 8
        val hair = 1.dp.toPx()
        for (i in 1 until divisions) {
            val strong = i == divisions / 2
            val x = size.width * i / divisions
            val y = size.height * i / divisions
            val light = Color.White.copy(alpha = if (strong) 0.85f else 0.5f)
            val shade = Color.Black.copy(alpha = 0.3f)    // a thin dark edge so the line shows on bright photos too
            drawLine(shade, Offset(x + hair, 0f), Offset(x + hair, size.height), hair)
            drawLine(light, Offset(x, 0f), Offset(x, size.height), hair)
            drawLine(shade, Offset(0f, y + hair), Offset(size.width, y + hair), hair)
            drawLine(light, Offset(0f, y), Offset(size.width, y), hair)
        }
    }
}