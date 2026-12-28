package com.astrix.gallerix.ui.video

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.RotateLeft
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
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
import com.astrix.gallerix.ui.components.SettingToggleRow
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.TabSpec
import com.astrix.gallerix.ui.components.ValueTag
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.rememberOriginalReplacer
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

private enum class VideoTool(val label: String) { Trim("Trim"), Crop("Crop"), Rotate("Rotate"), Audio("Volume") }

private fun VideoTool.icon(): ImageVector = when (this) {
    VideoTool.Trim -> Icons.Outlined.ContentCut
    VideoTool.Crop -> Icons.Outlined.Crop
    VideoTool.Rotate -> Icons.AutoMirrored.Outlined.RotateRight
    VideoTool.Audio -> Icons.AutoMirrored.Outlined.VolumeUp
}

/** 74_000 ms -> "01:14" (the trim readout uses two digits for the minutes) */
private fun clock(ms: Long): String {
    val total = ms / 1000
    return "%02d:%02d".format(total / 60, total % 60)
}

/** Size of the video as it looks when played upright, and how long it is. */
internal class VideoInfo(val width: Int, val height: Int, val durationMs: Long)

/** null inside = the video could not be read. */
private class Loaded(val info: VideoInfo?)

internal fun readInfo(context: Context, uri: Uri): VideoInfo? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
        val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        if (w == null || h == null || w <= 0 || h <= 0 || duration <= 0) null
        else if (rotation == 90 || rotation == 270) VideoInfo(h, w, duration)
        else VideoInfo(w, h, duration)
    } catch (_: Exception) {
        null
    } finally {
        retriever.release()
    }
}

@Composable
fun VideoEditorScreen(vm: MediaViewModel, onClose: () -> Unit) {
    val item = vm.editorItem
    if (item == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val context = LocalContext.current
    val loaded by produceState<Loaded?>(null, item.uri) {
        value = Loaded(withContext(Dispatchers.IO) { readInfo(context, item.uri) })
    }
    val info = loaded?.info
    when {
        loaded == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        info == null -> Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("This video could not be opened", textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            SoftButton("Close", onClose, icon = Icons.Outlined.Close)
        }
        else -> VideoEditorContent(vm, item, info, onClose)
    }
}

@Composable
private fun VideoEditorContent(vm: MediaViewModel, item: GalleryItem, info: VideoInfo, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val duration = info.durationMs.toFloat()

    var tool by remember { mutableStateOf(VideoTool.Trim) }
    var trim by remember { mutableStateOf(0f..duration) }
    var rotation by remember { mutableIntStateOf(0) }            // clockwise: 0, 90, 180, 270
    var crop by remember { mutableStateOf(NormRect.Full) }
    var cropAspect by remember { mutableStateOf<Float?>(null) }  // null = free
    var cropChoice by remember { mutableStateOf("original") }
    var muted by remember { mutableStateOf(false) }
    var volume by remember { mutableFloatStateOf(1f) }           // 1 = unchanged, up to 2
    var playing by remember { mutableStateOf(false) }
    var activeStart by remember { mutableStateOf(true) }          // which trim handle the -0.5s / +0.5s buttons move
    var position by remember { mutableLongStateOf(0L) }
    var saving by remember { mutableStateOf(false) }
    var exportJob by remember { mutableStateOf<Job?>(null) }

    // ---------- preview player ----------
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(item.uri))
            prepare()
            playWhenReady = false
        }
    }
    DisposableEffect(Unit) { onDispose { player.release() } }
    LaunchedEffect(muted, volume) { player.volume = if (muted) 0f else volume.coerceAtMost(1f) }
    LaunchedEffect(playing) { player.playWhenReady = playing }
    // Update the clock, and keep playback inside the trimmed part
    LaunchedEffect(playing, trim) {
        while (true) {
            position = player.currentPosition
            if (playing && position >= trim.endInclusive.toLong()) {
                player.seekTo(trim.start.toLong())
            }
            delay(50.milliseconds)
        }
    }

    val baseAspect = info.width.toFloat() / info.height
    val frameAspect = if (rotation % 180 == 0) baseAspect else 1f / baseAspect

    val changed = trim.start > 0f || trim.endInclusive < duration - 50f || rotation != 0 ||
            !crop.isFull || muted || abs(volume - 1f) > 0.01f

    var showSave by remember { mutableStateOf(false) }
    val replacer = rememberOriginalReplacer()
    fun save(mode: SaveMode) {
        player.pause()
        playing = false
        saving = true
        exportJob = scope.launch {
            val edits = VideoEdits(
                startMs = trim.start.toLong(),
                endMs = trim.endInclusive.toLong(),
                fullDurationMs = info.durationMs,
                rotationClockwise = rotation,
                crop = crop,
                muted = muted,
                volume = volume
            )
            val uri = try {
                exportVideo(context, item.uri, edits)
            } finally {
                saving = false
            }
            if (uri != null && mode == SaveMode.REPLACE) {
                replacer(item.uri, uri) { if (it) { vm.refresh(); onClose() } }
            } else if (uri != null) {
                Toast.makeText(context, "Saved to Movies/Gallerix", Toast.LENGTH_SHORT).show()
                vm.refresh()
                onClose()
            } else {
                Toast.makeText(context, "Could not save the video", Toast.LENGTH_SHORT).show()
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

    SaveModeSheet(
        showSave, { showSave = false },
        if (context.contentResolver.getType(item.uri) == "video/mp4") null else "it only works on MP4 videos."
    ) { mode -> showSave = false; save(mode) }
    BackHandler { if (!saving) onClose() }

    // Moves the handle you touched last by a little, for exact trims
    fun nudge(deltaMs: Float) {
        val gap = minOf(500f, duration / 4f)
        if (activeStart) {
            val s = (trim.start + deltaMs).coerceIn(0f, trim.endInclusive - gap)
            trim = s..trim.endInclusive
            player.seekTo(s.toLong())
        } else {
            val e = (trim.endInclusive + deltaMs).coerceIn(trim.start + gap, duration)
            trim = trim.start..e
            player.seekTo((e - 200f).coerceAtLeast(trim.start).toLong())
        }
    }

    fun togglePlay() {
        if (!playing && player.currentPosition !in trim.start.toLong()..trim.endInclusive.toLong()) {
            player.seekTo(trim.start.toLong())
        }
        playing = !playing
    }

    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        EditorTopBar(
            title = "Edit Video",
            saveLabel = "Export",
            onSave = { showSave = true },
            onClose = { if (!saving) onClose() },
            modifier = Modifier.statusBarsPadding(),
            saveEnabled = changed && !saving,
        )

        // ---------- preview ----------
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.aspectRatio(frameAspect).clip(RoundedCornerShape(26.dp)).background(Color.Black)
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    // The video view keeps its own shape and is turned, so a sideways turn needs
                    // a view whose width and height are swapped
                    val sideways = rotation % 180 != 0
                    val innerW = if (sideways) maxHeight else maxWidth
                    val innerH = if (sideways) maxWidth else maxHeight
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        AndroidView(
                            factory = { ctx -> TextureView(ctx).also { player.setVideoTextureView(it) } },
                            modifier = Modifier
                                .requiredSize(innerW, innerH)
                                .graphicsLayer { rotationZ = rotation.toFloat() }
                        )
                    }
                }
                if (tool == VideoTool.Crop || !crop.isFull) {
                    CropOverlay(
                        rect = crop,
                        aspect = cropAspect,
                        frameAspect = frameAspect,
                        interactive = tool == VideoTool.Crop,
                        onChange = { crop = it; cropChoice = if (cropAspect == null) "free" else cropChoice },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                // The big play button in the middle (hidden while cropping, so it never blocks the crop frame)
                if (tool != VideoTool.Crop) {
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(58.dp)
                            .background(Color(0xCC15171C), CircleShape)
                            .clip(CircleShape)
                            .clickable { togglePlay() },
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
                // Where you are in the video
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .background(Color(0xB3111317), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        "${clock(position)} / ${clock(info.durationMs)}",
                        fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFF3F4F6)
                    )
                }
            }
        }

        // ---------- options of the chosen tool ----------
        EditorPanel {
            when (tool) {
                VideoTool.Trim -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TrimStat("START", clock(trim.start.toLong()), Alignment.Start)
                        TrimStat("LENGTH", clock((trim.endInclusive - trim.start).toLong()), Alignment.CenterHorizontally)
                        TrimStat("END", clock(trim.endInclusive.toLong()), Alignment.End)
                    }
                    Spacer(Modifier.height(6.dp))
                    TrimBar(
                        start = trim.start, end = trim.endInclusive, total = duration,
                        playhead = position.toFloat(),
                        onChange = { s, e, movedStart ->
                            trim = s..e
                            activeStart = movedStart
                            // Show the frame at the handle being moved
                            player.seekTo(if (movedStart) s.toLong() else (e - 200f).coerceAtLeast(s).toLong())
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().neuInset(18.dp).padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "\u22120.5s", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { nudge(-500f) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                        Text(
                            "Drag handles to trim clip",
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "+0.5s", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { nudge(500f) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                VideoTool.Crop -> {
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
                        "Drag the corners of the frame on the video, or drag inside it to move it.",
                        Modifier.padding(top = 12.dp)
                    )
                }

                VideoTool.Rotate -> {
                    PanelTitle("Rotate") { ValueTag("$rotation\u00B0") }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OptionButton(
                            selected = false, text = "Left", icon = Icons.AutoMirrored.Outlined.RotateLeft,
                            height = 46.dp, modifier = Modifier.weight(1f),
                            onClick = {
                                rotation = (rotation + 270) % 360
                                crop = NormRect.Full; cropAspect = null; cropChoice = "original"
                            }
                        )
                        OptionButton(
                            selected = false, text = "Right", icon = Icons.AutoMirrored.Outlined.RotateRight,
                            height = 46.dp, modifier = Modifier.weight(1f),
                            onClick = {
                                rotation = (rotation + 90) % 360
                                crop = NormRect.Full; cropAspect = null; cropChoice = "original"
                            }
                        )
                    }
                    SettingHint(
                        "Turned $rotation\u00B0 clockwise. Turning the video resets the crop.",
                        Modifier.padding(top = 12.dp)
                    )
                }

                VideoTool.Audio -> {
                    SettingToggleRow(
                        title = "Mute",
                        subtitle = "Remove the sound from the new video",
                        checked = muted,
                        onChange = { muted = it }
                    )
                    Spacer(Modifier.height(8.dp))
                    PanelTitle("Volume") { ValueTag("${(volume * 100).roundToInt()}%") }
                    SoftSlider(
                        value = volume / 2f,
                        enabled = !muted,
                        onValueChange = {
                            val v = it * 2f
                            volume = if (abs(v - 1f) < 0.04f) 1f else v   // easy to land on 100%
                        }
                    )
                    SettingHint("Above 100% makes it louder. The preview cannot play louder than normal.")
                }
            }
        }

        EditorToolBar(
            tabs = VideoTool.entries.map { TabSpec(it.label, it.icon()) },
            selectedIndex = tool.ordinal,
            onSelect = { tool = VideoTool.entries[it] }
        )
    }

    if (saving) {
        NeuAlertDialog(
            onDismissRequest = {},
            title = { Text("Saving video") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(16.dp))
                    Text("This can take a while for long videos.")
                }
            },
            confirmButton = {},
            dismissButton = { DialogTextButton(onClick = { exportJob?.cancel() }) { Text("Cancel") } }
        )
    }
}

// ------------------------------------------------------------------ crop

/** A crop window of the right shape, as large as possible and centered. */
private fun fitAspect(aspect: Float, frameAspect: Float): NormRect {
    val w: Float
    val h: Float
    if (aspect >= frameAspect) {
        w = 1f
        h = frameAspect / aspect
    } else {
        h = 1f
        w = aspect / frameAspect
    }
    val left = (1f - w) / 2f
    val top = (1f - h) / 2f
    return NormRect(left, top, left + w, top + h)
}

/**
 * The crop window and shape lock for a ready-made choice. "free" is handled by the caller,
 * because it keeps the window where it is.
 */
internal fun cropFor(choice: String, frameAspect: Float): Pair<NormRect, Float?> = when (choice) {
    "original" -> NormRect.Full to null
    else -> {
        val aspect = when (choice) {
            "1:1" -> 1f
            "4:5" -> 4f / 5f
            "16:9" -> 16f / 9f
            else -> 9f / 16f
        }
        fitAspect(aspect, frameAspect) to aspect
    }
}

/**
 * Moves or resizes the crop window. mode: 1 top-left, 2 top-right, 3 bottom-left,
 * 4 bottom-right, 5 move. dx and dy are fractions of the frame.
 */
private fun dragCrop(r: NormRect, mode: Int, dx: Float, dy: Float, aspect: Float?, frameAspect: Float): NormRect {
    if (mode == 5) {
        val w = r.width
        val h = r.height
        val left = (r.left + dx).coerceIn(0f, 1f - w)
        val top = (r.top + dy).coerceIn(0f, 1f - h)
        return NormRect(left, top, left + w, top + h)
    }
    val leftSide = mode == 1 || mode == 3
    val topSide = mode == 1 || mode == 2
    // The opposite corner stays where it is
    val ax = if (leftSide) r.right else r.left
    val ay = if (topSide) r.bottom else r.top
    val px = ((if (leftSide) r.left else r.right) + dx).coerceIn(0f, 1f)
    val py = ((if (topSide) r.top else r.bottom) + dy).coerceIn(0f, 1f)
    val maxW = if (leftSide) ax else 1f - ax
    val maxH = if (topSide) ay else 1f - ay
    val minSize = 0.1f
    var w = abs(px - ax)
    var h = abs(py - ay)
    if (aspect != null) {
        // The picture's real shape is (w * frameAspect) / h, so keep h = w * frameAspect / aspect
        w = w.coerceAtMost(maxW).coerceAtMost(maxH * aspect / frameAspect).coerceAtLeast(minSize)
        h = w * frameAspect / aspect
    } else {
        w = w.coerceAtLeast(minSize).coerceAtMost(maxW)
        h = h.coerceAtLeast(minSize).coerceAtMost(maxH)
    }
    val left = if (leftSide) ax - w else ax
    val top = if (topSide) ay - h else ay
    return NormRect(left, top, left + w, top + h)
}

@Composable
internal fun CropOverlay(
    rect: NormRect,
    aspect: Float?,
    frameAspect: Float,
    interactive: Boolean,
    onChange: (NormRect) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentRect by rememberUpdatedState(rect)
    val currentAspect by rememberUpdatedState(aspect)
    val currentFrame by rememberUpdatedState(frameAspect)
    val currentOnChange by rememberUpdatedState(onChange)
    val accent = MaterialTheme.colorScheme.primary

    val touch = if (interactive) {
        Modifier.pointerInput(Unit) {
            var mode = 0
            detectDragGestures(
                onDragStart = { p ->
                    val r = currentRect
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val reach = 36.dp.toPx()
                    fun near(cx: Float, cy: Float) = abs(p.x - cx) < reach && abs(p.y - cy) < reach
                    mode = when {
                        near(r.left * w, r.top * h) -> 1
                        near(r.right * w, r.top * h) -> 2
                        near(r.left * w, r.bottom * h) -> 3
                        near(r.right * w, r.bottom * h) -> 4
                        p.x in (r.left * w)..(r.right * w) && p.y in (r.top * h)..(r.bottom * h) -> 5
                        else -> 0
                    }
                },
                onDragEnd = { mode = 0 },
                onDragCancel = { mode = 0 },
                onDrag = { change, drag ->
                    if (mode != 0) {
                        change.consume()
                        currentOnChange(
                            dragCrop(
                                currentRect, mode,
                                drag.x / size.width, drag.y / size.height,
                                currentAspect, currentFrame
                            )
                        )
                    }
                }
            )
        }
    } else {
        Modifier
    }

    Canvas(modifier.then(touch)) {
        val w = size.width
        val h = size.height
        val l = rect.left * w
        val t = rect.top * h
        val r = rect.right * w
        val b = rect.bottom * h
        val dim = Color(0x99000000)
        // Darken everything outside the window
        drawRect(dim, Offset(0f, 0f), Size(w, t))
        drawRect(dim, Offset(0f, b), Size(w, h - b))
        drawRect(dim, Offset(0f, t), Size(l, b - t))
        drawRect(dim, Offset(r, t), Size(w - r, b - t))
        drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(2.dp.toPx()))
        if (interactive) {
            val third = Color.White.copy(alpha = 0.35f)
            for (i in 1..2) {
                val x = l + (r - l) * i / 3f
                val y = t + (b - t) * i / 3f
                drawLine(third, Offset(x, t), Offset(x, b), 1.dp.toPx())
                drawLine(third, Offset(l, y), Offset(r, y), 1.dp.toPx())
            }
            for (c in listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b))) {
                drawCircle(Color.White, 8.dp.toPx(), c)
                drawCircle(accent, 5.dp.toPx(), c)
            }
        }
    }
}

// ------------------------------------------------------------------ trim bar and slider

/** "START / 00:08": a tiny caps label over a big time. */
@Composable
private fun TrimStat(label: String, value: String, align: Alignment.Horizontal) {
    Column(horizontalAlignment = align) {
        Text(
            label, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp, color = MaterialTheme.gallerix.textTertiary
        )
        Text(value, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    }
}

/** A bar with two handles for the start and end of the part to keep, and a line for where playback is. */
@Composable
internal fun TrimBar(
    start: Float,
    end: Float,
    total: Float,
    playhead: Float,
    onChange: (start: Float, end: Float, movedStart: Boolean) -> Unit
) {
    val currentStart by rememberUpdatedState(start)
    val currentEnd by rememberUpdatedState(end)
    val currentTotal by rememberUpdatedState(total)
    val currentOnChange by rememberUpdatedState(onChange)
    val track = MaterialTheme.colorScheme.surfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .pointerInput(Unit) {
                val pad = 14.dp.toPx()
                var movingStart = true
                fun valueAt(x: Float) =
                    ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f) * currentTotal
                detectDragGestures(
                    onDragStart = { p ->
                        val v = valueAt(p.x)
                        // Grab whichever handle is closer
                        movingStart = abs(v - currentStart) <= abs(v - currentEnd) &&
                                !(currentStart == currentEnd && v > currentEnd)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val v = valueAt(change.position.x)
                        val gap = minOf(500f, currentTotal / 4f)
                        if (movingStart) {
                            currentOnChange(v.coerceAtMost(currentEnd - gap).coerceAtLeast(0f), currentEnd, true)
                        } else {
                            currentOnChange(currentStart, v.coerceAtLeast(currentStart + gap).coerceAtMost(currentTotal), false)
                        }
                    }
                )
            }
    ) {
        val pad = 14.dp.toPx()
        val usable = size.width - 2 * pad
        val barTop = 8.dp.toPx()
        val barHeight = size.height - 16.dp.toPx()
        fun xOf(v: Float) = pad + usable * (v / total).coerceIn(0f, 1f)

        val radius = CornerRadius(10.dp.toPx())
        drawRoundRect(track, Offset(pad, barTop), Size(usable, barHeight), radius)
        val x1 = xOf(start)
        val x2 = xOf(end)
        drawRoundRect(
            Brush.horizontalGradient(
                listOf(accent, accent.copy(alpha = 0.6f)), startX = x1, endX = x2
            ),
            Offset(x1, barTop), Size((x2 - x1).coerceAtLeast(1f), barHeight), radius,
            alpha = 0.55f
        )
        // Handles
        val handleWidth = 12.dp.toPx()
        for (x in listOf(x1, x2)) {
            drawRoundRect(
                accent,
                Offset(x - handleWidth / 2f, barTop - 4.dp.toPx()),
                Size(handleWidth, barHeight + 8.dp.toPx()),
                CornerRadius(6.dp.toPx())
            )
            drawLine(
                onAccent,
                Offset(x, barTop + 8.dp.toPx()), Offset(x, barTop + barHeight - 8.dp.toPx()),
                strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round
            )
        }
        // Where playback is
        val px = xOf(playhead)
        if (px in x1..x2) {
            drawLine(accent, Offset(px, barTop), Offset(px, barTop + barHeight), 2.dp.toPx())
        }
    }
}