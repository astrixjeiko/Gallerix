package com.astrix.gallerix.ui.resize

import android.graphics.Bitmap
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.SaveImageDialog
import com.astrix.gallerix.ui.components.SegmentedControl
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.formatDuration
import com.astrix.gallerix.ui.editor.BitmapOps
import com.astrix.gallerix.ui.editor.ImageFormat
import com.astrix.gallerix.ui.theme.gallerix
import com.astrix.gallerix.ui.video.VideoInfo
import com.astrix.gallerix.ui.video.exportResized
import com.astrix.gallerix.ui.video.readFrameRate
import com.astrix.gallerix.ui.video.readInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Tools > Upscale and Resize. Changes the resolution (the number of pixels) of a photo or a video.
 * Photos: make it bigger (upscale) or smaller, with optional sharpening. Videos: pick a resolution
 * (480p to 4K) and a quality, which sets how big the file gets.
 * The new copy is saved next to your other Gallerix files, the original is never changed.
 * The file comes from [MediaViewModel.editorItem].
 */
@Composable
fun ResizeScreen(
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
    if (item.isVideo) VideoResizePane(vm, item, onClose)
    else PhotoResizePane(vm, item, onClose, defaultFormat, defaultQuality)
}

// ====================================================================== photo

@Composable
private fun PhotoResizePane(
    vm: MediaViewModel,
    item: GalleryItem,
    onClose: () -> Unit,
    defaultFormat: ImageFormat,
    defaultQuality: Int
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var source by remember { mutableStateOf<Bitmap?>(null) }
    var factor by remember { mutableDoubleStateOf(2.0) }
    var sharpIndex by remember { mutableIntStateOf(1) }                // Soft
    var showSave by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }          // not null while working
    var job by remember { mutableStateOf<Job?>(null) }
    var lastSnap by remember { mutableStateOf<Double?>(null) }

    LaunchedEffect(item.uri) {
        // The whole picture at full size, so nothing is lost before resizing
        var bitmap = BitmapOps.load(context, item.uri, 8192)
        if (bitmap == null) bitmap = BitmapOps.load(context, item.uri, 4096)
        if (bitmap == null) {
            Toast.makeText(context, "Could not open this photo", Toast.LENGTH_LONG).show()
            onClose()
        } else {
            source = bitmap
        }
    }

    val photo = source
    val target = photo?.let { ResizeMath.scaled(it.width, it.height, factor) }
    val capped = photo != null && photo.width.toDouble() * factor * photo.height * factor > ResizeMath.MAX_PIXELS

    fun start(format: ImageFormat, quality: Int) {
        val src = photo ?: return
        val size = target ?: return
        val sharp = ResizeMath.sharpness[sharpIndex].amount
        progress = 0f
        job = scope.launch {
            try {
                val result = ImageResize.resize(src, size.width, size.height, sharp) { progress = it }
                val uri = withContext(Dispatchers.IO) { BitmapOps.save(context, result, format, quality) }
                result.recycle()
                if (uri != null) {
                    Toast.makeText(context, "Saved to Pictures/Gallerix", Toast.LENGTH_SHORT).show()
                    vm.refresh()
                    onClose()
                } else {
                    Toast.makeText(context, "Could not save", Toast.LENGTH_SHORT).show()
                }
            } catch (e: CancellationException) {
                Toast.makeText(context, "Cancelled", Toast.LENGTH_SHORT).show()
            } catch (e: OutOfMemoryError) {
                Toast.makeText(context, "Not enough memory. Try a smaller size.", Toast.LENGTH_LONG).show()
            } finally {
                progress = null
                job = null
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ResizeTopBar(onClose, saveEnabled = photo != null && progress == null) { showSave = true }

        // The picture, with its current size
        Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = item.uri,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))
            )
            if (photo == null) CircularProgressIndicator()
        }

        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .heightIn(max = 400.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (photo != null && target != null) {
                Text(
                    "${photo.width} x ${photo.height}  (${ResizeMath.megapixels(ResizeMath.Size(photo.width, photo.height))})",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "New size: ${target.width} x ${target.height}  (${ResizeMath.megapixels(target)})",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.gallerix.ocean
                )
                if (capped) {
                    Text(
                        "Limited to ${ResizeMath.MAX_PIXELS / 1_000_000} MP so your phone does not run out of memory.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                SectionLabel("Scale")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ResizeMath.scaleSteps.forEach { step ->
                        FilterChip(
                            selected = abs(factor - step) < 0.005,
                            onClick = { factor = step },
                            label = { Text(ResizeMath.scaleLabel(step)) }
                        )
                    }
                }
                SoftSlider(
                    value = ResizeMath.positionOf(factor),
                    onValueChange = { position ->
                        val raw = ResizeMath.factorAt(position)
                        val snap = ResizeMath.snapFactor(raw)
                        if (snap != lastSnap) {
                            if (snap != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastSnap = snap
                        }
                        factor = snap ?: raw
                    }
                )

                SectionLabel("Fit the longer side to")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1280, 1920, 2560, 3840).forEach { side ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                factor = ResizeMath.factorOf(photo.width, ResizeMath.fitLongSide(photo.width, photo.height, side))
                                    .coerceIn(ResizeMath.MIN_FACTOR, ResizeMath.MAX_FACTOR)
                            },
                            label = { Text("$side px") }
                        )
                    }
                }

                SectionLabel("Sharpening")
                SegmentedControl(
                    ResizeMath.sharpness.mapIndexed { i, s -> i.toString() to s.label },
                    selected = sharpIndex.toString(),
                    onSelect = { sharpIndex = it.toInt() }
                )
                Text(
                    if (factor > 1.0)
                        "Upscaling smooths the picture and keeps edges clean. It cannot add detail the camera never captured; sharpening makes edges look crisper."
                    else
                        "Making a picture smaller keeps it clean, and a little sharpening brings back crispness.",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showSave && photo != null) {
        SaveImageDialog(
            defaultFormat = defaultFormat,
            defaultQuality = defaultQuality,
            hasTransparency = photo.hasAlpha(),
            onDismiss = { showSave = false },
            onSave = { format, quality ->
                showSave = false
                start(format, quality)
            }
        )
    }
    progress?.let { p ->
        WorkingDialog("Resizing the photo", p) { job?.cancel() }
    }
}

// ====================================================================== video

@Composable
private fun VideoResizePane(vm: MediaViewModel, item: GalleryItem, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var info by remember { mutableStateOf<VideoInfo?>(null) }
    var fps by remember { mutableFloatStateOf(30f) }
    var resolutionIndex by remember { mutableIntStateOf(0) }            // Original
    var quality by remember { mutableStateOf(ResizeMath.VideoQuality.BALANCED) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(item.uri) {
        val read = withContext(Dispatchers.IO) { readInfo(context, item.uri) }
        if (read == null) {
            Toast.makeText(context, "Could not open this video", Toast.LENGTH_LONG).show()
            onClose()
        } else {
            info = read
            fps = withContext(Dispatchers.IO) { readFrameRate(context, item.uri) }
        }
    }

    val video = info
    val resolution = ResizeMath.videoResolutions[resolutionIndex]
    val target = video?.let { ResizeMath.videoSize(it.width, it.height, resolution.shortSide) }
    val bitrate = target?.let { ResizeMath.videoBitrate(it.width, it.height, fps, quality) }
    val bytes = if (video != null && bitrate != null) ResizeMath.estimatedVideoBytes(bitrate, video.durationMs) else 0L
    val upscale = video != null && ResizeMath.isVideoUpscale(video.width, video.height, resolution.shortSide)

    fun start() {
        if (video == null) return
        val size = target ?: return
        val rate = bitrate ?: return
        progress = 0f
        job = scope.launch {
            try {
                // The height of the new video as it is watched: the longer side when it is upright
                val height = if (resolution.shortSide <= 0) 0 else size.height
                val uri = exportResized(context, item.uri, height, rate) { progress = it }
                if (uri != null) {
                    Toast.makeText(context, "Saved to Movies/Gallerix", Toast.LENGTH_SHORT).show()
                    vm.refresh()
                    onClose()
                } else {
                    Toast.makeText(
                        context,
                        "Could not make the video. Your phone may not support this size, try a lower resolution.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: CancellationException) {
                Toast.makeText(context, "Cancelled", Toast.LENGTH_SHORT).show()
            } finally {
                progress = null
                job = null
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ResizeTopBar(onClose, saveEnabled = video != null && progress == null) { start() }

        Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = item.uri,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))
            )
            if (video == null) CircularProgressIndicator()
        }

        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .heightIn(max = 400.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (video != null && target != null && bitrate != null) {
                Text(
                    "${video.width} x ${video.height}  \u2022  ${fps.roundToInt()} fps  \u2022  " +
                        "${formatDuration(video.durationMs)}  \u2022  ${Formatter.formatFileSize(context, item.size)}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "New video: ${target.width} x ${target.height}",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.gallerix.ocean
                )
                Text(
                    "About ${Formatter.formatFileSize(context, bytes)}  \u2022  ${ResizeMath.mbps(bitrate)}",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SectionLabel("Resolution")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ResizeMath.videoResolutions.forEachIndexed { i, r ->
                        FilterChip(
                            selected = i == resolutionIndex,
                            onClick = { resolutionIndex = i },
                            label = { Text(r.label) }
                        )
                    }
                }

                SectionLabel("Quality")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ResizeMath.VideoQuality.entries.forEach { q ->
                        FilterChip(
                            selected = q == quality,
                            onClick = { quality = q },
                            label = { Text(q.label) }
                        )
                    }
                }
                Text(
                    buildString {
                        append(
                            when {
                                upscale -> "Making a video bigger smooths it to the new size. It cannot add detail the camera never captured. "
                                resolution.shortSide in 1 until minOf(video.width, video.height) ->
                                    "A smaller video makes a smaller file that is easier to share. "
                                else -> ""
                            }
                        )
                        append("Higher quality keeps more detail and makes a bigger file. Sound is kept as it is.")
                    },
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    progress?.let { p -> WorkingDialog("Making the new video", p) { job?.cancel() } }
}

// ====================================================================== shared pieces

@Composable
private fun ResizeTopBar(onClose: () -> Unit, saveEnabled: Boolean, onSave: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onClose) { Text("Cancel") }
        Spacer(Modifier.weight(1f))
        Button(onClick = onSave, enabled = saveEnabled) { Text("Save") }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge)
}

/** A small box with a progress bar and a Cancel button, shown while the work runs. */
@Composable
private fun WorkingDialog(title: String, progress: Float, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                Text("${(progress * 100).roundToInt()}%")
                Text(
                    "Keep Gallerix open until it finishes.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text("Cancel") } }
    )
}
