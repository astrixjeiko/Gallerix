package com.astrix.gallerix.ui.gif

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.RotateLeft
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.ChoiceRow
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.EditorPanel
import com.astrix.gallerix.ui.components.EditorToolBar
import com.astrix.gallerix.ui.components.EditorTopBar
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.OptionButton
import com.astrix.gallerix.ui.components.OptionGrid
import com.astrix.gallerix.ui.components.PanelTitle
import com.astrix.gallerix.ui.components.SaveMode
import com.astrix.gallerix.ui.components.SaveModeSheet
import com.astrix.gallerix.ui.components.SettingHint
import com.astrix.gallerix.ui.components.SettingLabel
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.TabSpec
import com.astrix.gallerix.ui.components.ValueTag
import com.astrix.gallerix.ui.components.formatDuration
import com.astrix.gallerix.ui.components.rememberOriginalReplacer
import com.astrix.gallerix.ui.theme.gallerix
import com.astrix.gallerix.ui.video.CropOverlay
import com.astrix.gallerix.ui.video.NormRect
import com.astrix.gallerix.ui.video.TrimBar
import com.astrix.gallerix.ui.video.cropFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds

private enum class GifTool(val label: String) {
    Trim("Trim"), Play("Play"), Crop("Crop"), Rotate("Rotate")   // resizing moved to Tools > Upscale and Resize
}

private fun GifTool.icon(): ImageVector = when (this) {
    GifTool.Trim -> Icons.Outlined.ContentCut
    GifTool.Play -> Icons.Outlined.PlayArrow
    GifTool.Crop -> Icons.Outlined.Crop
    GifTool.Rotate -> Icons.AutoMirrored.Outlined.RotateRight
}

/** How the saved GIF is built: how many colours, and whether to dither. */
private enum class GifQuality(val label: String, val options: GifEncodeOptions) {
    Best("Best looks", GifEncodeOptions(256, dither = true, optimize = true)),
    Balanced("Balanced", GifEncodeOptions(128, dither = true, optimize = true)),
    Small("Smallest file", GifEncodeOptions(64, dither = false, optimize = true))
}

/**
 * The GIF editor (the Edit button on a GIF). Same layout as the video editor.
 * Trim, play speed and direction, turn / mirror / flip, crop, and size. Everything shows live in the preview and is
 * applied when you save; the result is a NEW GIF, the original is never changed.
 * The GIF comes from [MediaViewModel.editorItem].
 */
@Composable
fun GifEditorScreen(vm: MediaViewModel, onClose: () -> Unit) {
    val item = vm.editorItem
    if (item == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val context = LocalContext.current
    // null = still loading, failed = could not open
    var failed by remember { mutableStateOf(false) }
    val loaded by produceState<LoadedGif?>(null, item.uri) {
        val gif = GifFiles.load(context, item.uri)
        if (gif == null) failed = true
        value = gif
    }
    val gif = loaded
    DisposableEffect(gif) { onDispose { gif?.recycle() } }

    when {
        gif != null -> GifEditorContent(vm, gif, onClose)
        failed -> Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("This GIF could not be opened", textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            SoftButton("Close", onClose, icon = Icons.Outlined.Close)
        }
        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
}

@Composable
private fun GifEditorContent(vm: MediaViewModel, gif: LoadedGif, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val starts = remember(gif) { GifOps.starts(gif.delays) }
    val duration = starts.last().toFloat()
    val originalPlayOnce = gif.loopCount == -1

    var tool by remember { mutableStateOf(GifTool.Trim) }
    var trim by remember { mutableStateOf(0f..duration) }
    var speed by remember { mutableDoubleStateOf(1.0) }
    var direction by remember { mutableStateOf(GifOps.Direction.FORWARD) }
    var playOnce by remember { mutableStateOf(originalPlayOnce) }
    var rotation by remember { mutableIntStateOf(0) }            // clockwise: 0, 90, 180, 270
    var flipH by remember { mutableStateOf(false) }              // of the original picture, before turning
    var flipV by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf(NormRect.Full) }
    var cropAspect by remember { mutableStateOf<Float?>(null) }  // null = free
    var cropChoice by remember { mutableStateOf("original") }
    var scale by remember { mutableDoubleStateOf(1.0) }
    var playing by remember { mutableStateOf(true) }
    var shown by remember { mutableIntStateOf(0) }               // the frame on screen
    var lastSnap by remember { mutableStateOf<Double?>(null) }
    var askSave by remember { mutableStateOf(false) }
    var quality by remember { mutableStateOf(GifQuality.Best) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var exportJob by remember { mutableStateOf<Job?>(null) }

    // The frames that are kept, in the order and speed chosen
    val firstFrame = GifOps.frameAt(starts, trim.start.toLong())
    val lastFrame = GifOps.frameAt(starts, max(trim.start, trim.endInclusive - 1f).toLong())
    val plan = remember(gif, firstFrame, lastFrame, speed, direction) {
        GifOps.plan(gif.delays, firstFrame, lastFrame, speed, direction)
    }

    // Playing: show each picture for its time, again and again
    LaunchedEffect(playing, plan) {
        if (!playing) return@LaunchedEffect
        var i = 0
        while (true) {
            shown = plan[i].source
            delay(plan[i].delayMs.toLong().milliseconds)
            i = (i + 1) % plan.size
        }
    }

    val (orientedW, orientedH) = GifOps.orientedSize(gif.width, gif.height, rotation)
    val frameAspect = orientedW.toFloat() / orientedH
    val (outW, outH) = GifOps.outputSize(
        gif.width, gif.height, rotation,
        crop.left, crop.top, crop.right, crop.bottom, scale
    )

    val changed = trim.start > 0f || trim.endInclusive < duration - 5f || abs(speed - 1.0) > 0.001 ||
            direction != GifOps.Direction.FORWARD || playOnce != originalPlayOnce || rotation != 0 ||
            flipH || flipV || !crop.isFull || scale != 1.0

    val replacer = rememberOriginalReplacer()
    val original = vm.editorItem?.uri
    fun save(mode: SaveMode) {
        playing = false
        askSave = false
        progress = 0f
        exportJob = scope.launch {
            val edits = GifEdits(
                start = firstFrame, end = lastFrame, speed = speed, direction = direction, playOnce = playOnce,
                rotation = rotation, flipHorizontal = flipH, flipVertical = flipV, crop = crop, scale = scale
            )
            try {
                val uri = GifFiles.export(context, gif, edits, quality.options) { progress = it }
                if (uri != null && mode == SaveMode.REPLACE && original != null) {
                    replacer(original, uri) { if (it) { vm.refresh(); onClose() } }
                } else if (uri != null) {
                    Toast.makeText(context, "Saved to Pictures/Gallerix", Toast.LENGTH_SHORT).show()
                    vm.refresh()
                    onClose()
                } else {
                    Toast.makeText(context, "Could not save the GIF", Toast.LENGTH_SHORT).show()
                }
            } catch (e: CancellationException) {
                Toast.makeText(context, "Cancelled", Toast.LENGTH_SHORT).show()
            } finally {
                progress = null
                exportJob = null
            }
        }
    }

    fun chooseCrop(choice: String) {
        cropChoice = choice
        if (choice == "free") {
            cropAspect = null            // keep the window, but let it be any shape
        } else {
            val (rect, aspect) = cropFor(choice, frameAspect)
            crop = rect
            cropAspect = aspect
        }
    }

    fun resetCrop() {
        crop = NormRect.Full
        cropAspect = null
        cropChoice = "original"
    }

    BackHandler { if (progress == null) onClose() }

    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        EditorTopBar(
            title = "Edit GIF",
            saveLabel = "Export",
            onSave = { askSave = true },
            onClose = { if (progress == null) onClose() },
            modifier = Modifier.statusBarsPadding(),
            saveEnabled = changed && progress == null,
        )

        // ---------- preview ----------
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            // While cropping you see the whole picture with the frame on it; otherwise only what is kept
            val viewCrop = if (tool == GifTool.Crop) NormRect.Full else crop
            val boxAspect = frameAspect * (viewCrop.right - viewCrop.left) / (viewCrop.bottom - viewCrop.top)
            Box(
                Modifier.aspectRatio(boxAspect).clip(RoundedCornerShape(26.dp)).background(Color.Black)
            ) {
                GifStage(
                    frame = gif.frames[shown.coerceIn(0, gif.frames.size - 1)],
                    rotation = rotation, flipH = flipH, flipV = flipV, crop = viewCrop,
                    modifier = Modifier.fillMaxSize()
                )
                if (tool == GifTool.Crop) {
                    CropOverlay(
                        rect = crop,
                        aspect = cropAspect,
                        frameAspect = frameAspect,
                        interactive = true,
                        onChange = { crop = it; cropChoice = if (cropAspect == null) "free" else cropChoice },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    // a small tag with the speed, and the big play / pause button in the middle
                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .background(Color(0xB3111317), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "GIF \u00B7 ${GifOps.speedLabel(speed)}",
                            fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFF3F4F6)
                        )
                    }
                    if (!playing) {
                        Box(
                            Modifier.align(Alignment.Center).size(92.dp)
                                .background(Color(0x40FFFFFF), CircleShape)
                        )
                    }
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(58.dp)
                            .background(Color(0xCC15171C), CircleShape)
                            .clip(CircleShape)
                            .clickable { playing = !playing },
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.material3.Icon(
                            if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            if (playing) "Pause" else "Play",
                            tint = Color(0xFFF3F4F6),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }

        // ---------- options of the chosen tool ----------
        when (tool) {
            GifTool.Trim -> EditorPanel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    GifStat("START", formatDuration(trim.start.toLong()), Alignment.Start)
                    GifStat("LENGTH", formatDuration((trim.endInclusive - trim.start).toLong()), Alignment.CenterHorizontally)
                    GifStat("END", formatDuration(trim.endInclusive.toLong()), Alignment.End)
                }
                Spacer(Modifier.height(6.dp))
                TrimBar(
                    start = trim.start, end = trim.endInclusive, total = duration,
                    playhead = starts[shown.coerceIn(0, starts.size - 2)].toFloat(),
                    onChange = { s, e, movedStart ->
                        trim = s..e
                        // Pause on the picture at the handle that is being moved
                        playing = false
                        shown = GifOps.frameAt(starts, if (movedStart) s.toLong() else max(s, e - 1f).toLong())
                    }
                )
                SettingHint(
                    "${plan.size} pictures  \u2022  ${formatDuration(GifOps.duration(plan).toLong())}  \u2022  $outW x $outH",
                    Modifier.padding(top = 8.dp)
                )
            }

            GifTool.Play -> {
                EditorPanel {
                    PanelTitle("Speed") { ValueTag(GifOps.speedLabel(speed)) }
                    SoftSlider(
                        value = GifOps.positionOf(speed),
                        onValueChange = { position ->
                            val raw = GifOps.speedAt(position)
                            val snap = GifOps.snapSpeed(raw)
                            if (snap != lastSnap) {
                                if (snap != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                lastSnap = snap
                            }
                            speed = snap ?: raw
                        }
                    )
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("0.5\u00D7", "1.0\u00D7", "1.5\u00D7", "2.0\u00D7", "3.0\u00D7").forEach {
                            Text(it, fontSize = 10.sp, lineHeight = 13.sp, color = MaterialTheme.gallerix.textTertiary)
                        }
                    }
                }
                EditorPanel(Modifier.padding(top = 0.dp)) {
                    PanelTitle("Playback Direction")
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(
                            Triple(GifOps.Direction.FORWARD, "Forward", Icons.AutoMirrored.Filled.ArrowForward),
                            Triple(GifOps.Direction.REVERSE, "Reverse", Icons.AutoMirrored.Filled.ArrowBack),
                            Triple(GifOps.Direction.BOOMERANG, "Boomerang", Icons.Filled.SwapHoriz)
                        ).forEach { (dir, label, icon) ->
                            OptionButton(
                                selected = direction == dir, text = label, icon = icon,
                                height = 46.dp, modifier = Modifier.weight(1f),
                                onClick = { direction = dir }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        SettingLabel("Repeat", Modifier.weight(1f))
                        ChoiceRow(
                            listOf("forever" to "Forever", "once" to "Once"),
                            selected = if (playOnce) "once" else "forever",
                            onSelect = { playOnce = it == "once" },
                            modifier = Modifier.padding(top = 0.dp)
                        )
                    }
                }
            }

            GifTool.Crop -> EditorPanel {
                PanelTitle("Aspect Ratio")
                Spacer(Modifier.height(12.dp))
                OptionGrid(
                    listOf("free" to "Free", "original" to "Original", "1:1" to "1:1",
                        "4:5" to "4:5", "16:9" to "16:9", "9:16" to "9:16"),
                    perRow = 3
                ) { (key, label), cell ->
                    OptionButton(selected = cropChoice == key, text = label, modifier = cell, onClick = { chooseCrop(key) })
                }
                SettingHint(
                    "Drag the corners of the frame on the GIF, or drag inside it to move it.",
                    Modifier.padding(top = 12.dp)
                )
            }

            GifTool.Rotate -> EditorPanel {
                PanelTitle("Rotate") { ValueTag("$rotation\u00B0") }
                Spacer(Modifier.height(12.dp))
                OptionGrid(
                    listOf(
                        Triple("left", "Left", Icons.AutoMirrored.Outlined.RotateLeft),
                        Triple("right", "Right", Icons.AutoMirrored.Outlined.RotateRight),
                        Triple("mirror", "Mirror", Icons.Outlined.Flip),
                        Triple("flip", "Flip", Icons.Outlined.SwapVert)
                    ),
                    perRow = 2
                ) { (key, label, icon), cell ->
                    OptionButton(
                        selected = false, text = label, icon = icon, height = 46.dp, modifier = cell,
                        onClick = {
                            when (key) {
                                "left" -> rotation = (rotation + 270) % 360
                                "right" -> rotation = (rotation + 90) % 360
                                // Mirror and Flip are as you see them: after turning sideways, the two swap sides
                                "mirror" -> if (rotation % 180 == 0) flipH = !flipH else flipV = !flipV
                                else -> if (rotation % 180 == 0) flipV = !flipV else flipH = !flipH
                            }
                            resetCrop()
                        }
                    )
                }
                SettingHint(
                    "Turned $rotation\u00B0 clockwise. Turning, mirroring or flipping resets the crop.",
                    Modifier.padding(top = 12.dp)
                )
            }
        }

        EditorToolBar(
            tabs = GifTool.entries.map { TabSpec(it.label, it.icon()) },
            selectedIndex = tool.ordinal,
            onSelect = { tool = GifTool.entries[it] }
        )
    }

    SaveModeSheet(
        askSave, { askSave = false },
        if (original != null && context.contentResolver.getType(original) == "image/gif") null else "it only works on GIF files.",
        extra = {
            SettingLabel("Quality")
            ChoiceRow(
                GifQuality.entries.map { it.name to it.label },
                selected = quality.name,
                onSelect = { quality = GifQuality.valueOf(it) }
            )
            SettingHint("A GIF can show only 256 colours. Fewer colours make a smaller file but can look rougher.")
        }
    ) { mode -> save(mode) }

    progress?.let { p ->
        NeuAlertDialog(
            onDismissRequest = {},
            title = { Text("Saving GIF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LinearProgressIndicator(progress = { p.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    Text("${(p * 100).toInt()}%")
                }
            },
            confirmButton = { DialogTextButton(onClick = { exportJob?.cancel() }) { Text("Cancel") } }
        )
    }
}

/**
 * Draws one picture of the GIF turned, mirrored and cropped, filling this box.
 * The box already has the shape of the kept part; the picture is drawn big enough that only that part shows.
 */
@Composable
private fun GifStage(
    frame: Bitmap,
    rotation: Int,
    flipH: Boolean,
    flipV: Boolean,
    crop: NormRect,
    modifier: Modifier = Modifier
) {
    val image = remember(frame) { frame.asImageBitmap() }
    Canvas(modifier.clipToBounds()) {
        val keptW = crop.right - crop.left
        val keptH = crop.bottom - crop.top
        // the whole turned picture, scaled so that the kept part fills this box
        val fullW = size.width / keptW
        val fullH = size.height / keptH
        val centerX = -crop.left * fullW + fullW / 2f
        val centerY = -crop.top * fullH + fullH / 2f
        val sideways = rotation % 180 != 0
        // the picture's own size before it is turned
        val drawW = (if (sideways) fullH else fullW).toInt().coerceAtLeast(1)
        val drawH = (if (sideways) fullW else fullH).toInt().coerceAtLeast(1)
        withTransform({
            translate(centerX, centerY)
            rotate(rotation.toFloat(), Offset.Zero)
            scale(if (flipH) -1f else 1f, if (flipV) -1f else 1f, Offset.Zero)
        }) {
            drawImage(
                image,
                dstOffset = IntOffset(-drawW / 2, -drawH / 2),
                dstSize = IntSize(drawW, drawH),
                filterQuality = FilterQuality.Medium
            )
        }
    }
}

/** "START / 0:08": a tiny caps label over a big time. */
@Composable
private fun GifStat(label: String, value: String, align: Alignment.Horizontal) {
    Column(horizontalAlignment = align) {
        Text(
            label, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp, color = MaterialTheme.gallerix.textTertiary
        )
        Text(value, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    }
}