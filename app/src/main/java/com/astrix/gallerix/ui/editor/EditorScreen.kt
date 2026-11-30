package com.astrix.gallerix.ui.editor

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.dp
import com.astrix.gallerix.data.MediaViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class Tool { None, Tilt, Crop }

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
    var tool by remember { mutableStateOf(Tool.None) }
    var angle by remember { mutableFloatStateOf(0f) }
    var crop by remember { mutableStateOf(Rect(0f, 0f, 1f, 1f)) }
    var showSave by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(item.uri) {
        BitmapOps.load(context, item.uri)?.let { history = listOf(it) }
    }
    val current = history.lastOrNull()

    // Runs one edit in the background and pushes the result onto the history
    fun edit(op: (Bitmap) -> Bitmap) {
        val src = current ?: return
        scope.launch {
            busy = true
            val result = withContext(Dispatchers.Default) { op(src) }
            history = (history + result).takeLast(4)
            crop = Rect(0f, 0f, 1f, 1f)
            busy = false
        }
    }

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
            TextButton(onClick = onClose) { Text("Cancel") }
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = { history = history.dropLast(1); tool = Tool.None; angle = 0f },
                enabled = history.size > 1 && !busy
            ) { Text("Undo") }
            Button(onClick = { showSave = true }, enabled = current != null && !busy) { Text("Save") }
        }

        // Preview
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            if (current == null || busy) CircularProgressIndicator()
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
                }
            }
        }

        // Options for the selected tool
        when (tool) {
            Tool.Tilt -> Column(Modifier.padding(horizontal = 24.dp)) {
                Text("Tilt: ${angle.roundToInt()}°")
                Slider(state = rememberSliderState(value = angle, steps = 0, trackRange = -45f..45f), onValueChange = { angle = it }, modifier = Modifier, enabled = true, onValueChangeFinished = null, colors = SliderDefaults.colors(), interactionSource = remember { MutableInteractionSource() })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { angle = 0f; tool = Tool.None }) { Text("Cancel") }
                    Button(onClick = {
                        val a = angle
                        angle = 0f
                        tool = Tool.None
                        edit { BitmapOps.straighten(it, a) }
                    }) { Text("Apply") }
                }
            }
            Tool.Crop -> Column(Modifier.padding(horizontal = 16.dp)) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Free" to 0f, "1:1" to 1f, "4:3" to 4f / 3f, "3:4" to 3f / 4f, "16:9" to 16f / 9f)
                        .forEach { (label, ratio) ->
                            FilterChip(
                                selected = false,
                                onClick = { current?.let { crop = presetRect(ratio, it) } },
                                label = { Text(label) }
                            )
                        }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { crop = Rect(0f, 0f, 1f, 1f); tool = Tool.None }) { Text("Cancel") }
                    Button(onClick = {
                        val c = crop
                        tool = Tool.None
                        edit { BitmapOps.crop(it, c.left, c.top, c.right, c.bottom) }
                    }) { Text("Apply") }
                }
            }
            Tool.None -> {}
        }

        // Tool buttons
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            ToolButton(Icons.AutoMirrored.Outlined.RotateRight, "Rotate") { edit { BitmapOps.rotate90(it) } }
            ToolButton(Icons.Outlined.Flip, "Mirror") { edit { BitmapOps.flipHorizontal(it) } }
            ToolButton(Icons.Outlined.SwapVert, "Flip") { edit { BitmapOps.flipVertical(it) } }
            ToolButton(Icons.Outlined.Straighten, "Tilt", tool == Tool.Tilt) {
                angle = 0f
                tool = if (tool == Tool.Tilt) Tool.None else Tool.Tilt
            }
            ToolButton(Icons.Outlined.Crop, "Crop", tool == Tool.Crop) {
                angle = 0f
                tool = if (tool == Tool.Crop) Tool.None else Tool.Crop
            }
        }
    }

    if (showSave && current != null) {
        SaveDialog(
            defaultFormat,
            defaultQuality,
            onDismiss = { showSave = false },
            onSave = { format, quality ->
                showSave = false
                scope.launch {
                    busy = true
                    val uri = BitmapOps.save(context, current, format, quality, if (preserveExif) item.uri else null)
                    busy = false
                    if (uri != null) {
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

/** Makes a centered crop box with the wanted shape. ratio 0 means free (whole photo). */
private fun presetRect(ratio: Float, bmp: Bitmap): Rect {
    if (ratio <= 0f) return Rect(0f, 0f, 1f, 1f)
    val a = bmp.width.toFloat() / bmp.height
    val fw: Float
    val fh: Float
    if (ratio / a >= 1f) { fw = 1f; fh = a / ratio } else { fw = ratio / a; fh = 1f }
    return Rect((1 - fw) / 2, (1 - fh) / 2, (1 + fw) / 2, (1 + fh) / 2)
}

@Composable
private fun ToolButton(
    icon: ImageVector,
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            icon, label,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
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

@Composable
private fun SaveDialog(
    defaultFormat: ImageFormat,
    defaultQuality: Int,
    onDismiss: () -> Unit,
    onSave: (ImageFormat, Int) -> Unit
) {
    var format by remember { mutableStateOf(defaultFormat) }
    var quality by remember { mutableFloatStateOf(defaultQuality.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save as new copy") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Your original photo is never changed.")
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
                    Text("Quality: ${quality.roundToInt()}")
                    Slider(state = rememberSliderState(
                        value = quality,
                        steps = 0, trackRange = 50f..100f
                    ), onValueChange = { quality = it }, modifier = Modifier, enabled = true, onValueChangeFinished = null, colors = SliderDefaults.colors(), interactionSource = remember { MutableInteractionSource() })
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(format, quality.roundToInt()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
