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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import com.astrix.gallerix.ui.components.ChoiceRow
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.NeuCard
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.SaveImageDialog
import com.astrix.gallerix.ui.components.SaveMode
import com.astrix.gallerix.ui.components.SaveModeSheet
import com.astrix.gallerix.ui.components.SegmentedControl
import com.astrix.gallerix.ui.components.SettingHint
import com.astrix.gallerix.ui.components.SettingLabel
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.formatDuration
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.originalImageFormat
import com.astrix.gallerix.ui.components.rememberOriginalReplacer
import com.astrix.gallerix.ui.editor.BitmapOps
import com.astrix.gallerix.ui.editor.ImageFormat
import com.astrix.gallerix.ui.gif.GifEdits
import com.astrix.gallerix.ui.gif.GifEncodeOptions
import com.astrix.gallerix.ui.gif.GifFiles
import com.astrix.gallerix.ui.gif.GifOps
import com.astrix.gallerix.ui.gif.LoadedGif
import com.astrix.gallerix.ui.theme.gallerix
import com.astrix.gallerix.ui.video.NormRect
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
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Tools > Upscale and Resize. Changes the resolution (the number of pixels) of a photo, a video or a GIF.
 * Photos: make it bigger (upscale) or smaller, with optional sharpening. Videos: pick a resolution
 * (480p to 4K) and a quality, which sets how big the file gets. GIFs: pick a scale; the animation is kept.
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
    when {
        item.isVideo -> VideoResizePane(vm, item, onClose)
        item.isGif -> GifResizePane(vm, item, onClose)
        else -> PhotoResizePane(vm, item, onClose, defaultFormat, defaultQuality)
    }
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

    val replacer = rememberOriginalReplacer()
    fun start(format: ImageFormat, quality: Int, mode: SaveMode) {
        val src = photo ?: return
        val size = target ?: return
        val sharp = ResizeMath.sharpness[sharpIndex].amount
        progress = 0f
        job = scope.launch {
            try {
                val result = ImageResize.resize(src, size.width, size.height, sharp) { progress = it }
                val uri = withContext(Dispatchers.IO) { BitmapOps.save(context, result, format, quality) }
                result.recycle()
                if (uri != null && mode == SaveMode.REPLACE) {
                    replacer(item.uri, uri) { if (it) { vm.refresh(); onClose() } }
                } else if (uri != null) {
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

    ResizeFrame(
        title = "Upscale and Resize",
        saveLabel = "Save",
        saveEnabled = photo != null && progress == null,
        onClose = onClose,
        onSave = { showSave = true },
        preview = {
            AsyncImage(
                model = item.uri,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp))
            )
            if (photo == null) CircularProgressIndicator()
        }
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
                lineHeight = 22.sp,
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

            SettingLabel("Scale")
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                ChoiceRow(
                    ResizeMath.scaleSteps.map { it.toString() to ResizeMath.scaleLabel(it) },
                    selected = ResizeMath.scaleSteps.firstOrNull { abs(factor - it) < 0.005 }?.toString() ?: "",
                    onSelect = { factor = it.toDouble() },
                    modifier = Modifier.padding(top = 0.dp)
                )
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

            SettingLabel("Fit the longer side to")
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                val sides = listOf(1280, 1920, 2560, 3840)
                fun factorFor(side: Int) =
                    ResizeMath.factorOf(photo.width, ResizeMath.fitLongSide(photo.width, photo.height, side))
                        .coerceIn(ResizeMath.MIN_FACTOR, ResizeMath.MAX_FACTOR)
                ChoiceRow(
                    sides.map { it.toString() to "$it px" },
                    // The raised holder always sits on one of them: the size closest to where the scale is now, like a
                    // slider that snaps. It is exactly that size when the new size line above matches it.
                    selected = sides.minByOrNull { abs(factor - factorFor(it)) }.toString(),
                    onSelect = { side -> factor = factorFor(side.toInt()) }
                )
            }

            SettingLabel("Sharpening")
            SegmentedControl(
                ResizeMath.sharpness.mapIndexed { i, s -> i.toString() to s.label },
                selected = sharpIndex.toString(),
                onSelect = { sharpIndex = it.toInt() }
            )
            SettingHint(
                if (factor > 1.0)
                    "Upscaling smooths the picture and keeps edges clean. It cannot add detail the camera never captured; sharpening makes edges look crisper."
                else
                    "Making a picture smaller keeps it clean, and a little sharpening brings back crispness."
            )
        }
    }

    if (showSave && photo != null) {
        SaveImageDialog(
            defaultFormat = defaultFormat,
            defaultQuality = defaultQuality,
            hasTransparency = photo.hasAlpha(),
            replaceFormat = originalImageFormat(context, item.uri),
            onDismiss = { showSave = false },
            onSave = { format, quality, mode ->
                showSave = false
                start(format, quality, mode)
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

    val replacer = rememberOriginalReplacer()
    var showSave by remember { mutableStateOf(false) }
    fun start(mode: SaveMode) {
        if (video == null) return
        val size = target ?: return
        val rate = bitrate ?: return
        progress = 0f
        job = scope.launch {
            try {
                // The height of the new video as it is watched: the longer side when it is upright
                val height = if (resolution.shortSide <= 0) 0 else size.height
                val uri = exportResized(context, item.uri, height, rate) { progress = it }
                if (uri != null && mode == SaveMode.REPLACE) {
                    replacer(item.uri, uri) { if (it) { vm.refresh(); onClose() } }
                } else if (uri != null) {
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
    SaveModeSheet(
        showSave, { showSave = false },
        if (context.contentResolver.getType(item.uri) == "video/mp4") null else "it only works on MP4 files."
    ) { mode -> showSave = false; start(mode) }

    ResizeFrame(
        title = "Upscale and Resize",
        saveLabel = "Export",
        saveEnabled = video != null && progress == null,
        onClose = onClose,
        onSave = { showSave = true },
        preview = {
            AsyncImage(
                model = item.uri,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp))
            )
            if (video == null) CircularProgressIndicator()
        }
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
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.gallerix.ocean
            )
            Text(
                "About ${Formatter.formatFileSize(context, bytes)}  \u2022  ${ResizeMath.mbps(bitrate)}",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SettingLabel("Resolution")
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                ChoiceRow(
                    ResizeMath.videoResolutions.mapIndexed { i, r -> i.toString() to r.label },
                    selected = resolutionIndex.toString(),
                    onSelect = { resolutionIndex = it.toInt() }
                )
            }

            SettingLabel("Quality")
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                ChoiceRow(
                    ResizeMath.VideoQuality.entries.map { it.name to it.label },
                    selected = quality.name,
                    onSelect = { quality = ResizeMath.VideoQuality.valueOf(it) }
                )
            }
            SettingHint(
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
                }
            )
        }
    }

    progress?.let { p -> WorkingDialog("Making the new video", p) { job?.cancel() } }
}

// ====================================================================== GIF

/** How the new GIF is built: how many colours, and whether to dither (the same choices as the GIF editor had). */
private enum class GifQuality(val label: String, val options: GifEncodeOptions) {
    Best("Best looks", GifEncodeOptions(256, dither = true, optimize = true)),
    Balanced("Balanced", GifEncodeOptions(128, dither = true, optimize = true)),
    Small("Smallest file", GifEncodeOptions(64, dither = false, optimize = true))
}

/** The sizes offered for a GIF. Bigger GIFs get big fast, so the top is 2x. */
private val GifScaleSteps = listOf(0.25, 0.33, 0.5, 0.75, 1.0, 1.5, 2.0)
private const val GifMaxSide = 4096

@Composable
private fun GifResizePane(vm: MediaViewModel, item: GalleryItem, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var failed by remember { mutableStateOf(false) }
    val loaded by produceState<LoadedGif?>(null, item.uri) {
        val gif = GifFiles.load(context, item.uri)
        if (gif == null) failed = true
        value = gif
    }
    val gif = loaded
    DisposableEffect(gif) { onDispose { gif?.recycle() } }
    LaunchedEffect(failed) {
        if (failed) {
            Toast.makeText(context, "Could not open this GIF", Toast.LENGTH_LONG).show()
            onClose()
        }
    }

    var factor by remember { mutableDoubleStateOf(1.0) }
    var quality by remember { mutableStateOf(GifQuality.Best) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    // Sizes are counted from the ORIGINAL GIF. A huge GIF is opened smaller to fit in memory (gif.shrink),
    // so the scale used for drawing is multiplied back up.
    val originalW = gif?.originalWidth ?: 0
    val originalH = gif?.originalHeight ?: 0
    val longest = max(originalW, originalH)
    val maxFactor = if (longest > 0) GifMaxSide.toDouble() / longest else 1.0
    val appliedFactor = factor.coerceAtMost(maxFactor)
    val capped = gif != null && factor > maxFactor
    val outW = max(1, (originalW * appliedFactor).roundToInt())
    val outH = max(1, (originalH * appliedFactor).roundToInt())
    val estimate = gif?.let {
        GifOps.estimateBytes(it.fileBytes, it.originalWidth, it.originalHeight, it.delays.size, outW, outH, it.delays.size)
    } ?: 0L

    val replacer = rememberOriginalReplacer()
    var showSave by remember { mutableStateOf(false) }
    fun start(mode: SaveMode) {
        val g = gif ?: return
        progress = 0f
        job = scope.launch {
            try {
                val edits = GifEdits(
                    start = 0, end = g.frames.size - 1, speed = 1.0, direction = GifOps.Direction.FORWARD,
                    playOnce = g.loopCount == -1,
                    rotation = 0, flipHorizontal = false, flipVertical = false,
                    crop = NormRect.Full,
                    scale = appliedFactor * g.shrink
                )
                val uri = GifFiles.export(context, g, edits, quality.options) { progress = it }
                if (uri != null && mode == SaveMode.REPLACE) {
                    replacer(item.uri, uri) { if (it) { vm.refresh(); onClose() } }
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
                job = null
            }
        }
    }
    SaveModeSheet(
        showSave, { showSave = false },
        if (context.contentResolver.getType(item.uri) == "image/gif") null else "it only works on GIF files."
    ) { mode -> showSave = false; start(mode) }

    ResizeFrame(
        title = "Upscale and Resize",
        saveLabel = "Export",
        saveEnabled = gif != null && progress == null && abs(appliedFactor - 1.0) > 0.001,
        onClose = onClose,
        onSave = { showSave = true },
        preview = {
            AsyncImage(
                model = item.uri,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp))
            )
            if (gif == null) CircularProgressIndicator()
        }
    ) {
        if (gif != null) {
            Text(
                "$originalW x $originalH  \u2022  ${gif.delays.size} pictures  \u2022  ${Formatter.formatFileSize(context, gif.fileBytes)}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "New GIF: $outW x $outH",
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.gallerix.ocean
            )
            Text(
                "About ${Formatter.formatFileSize(context, estimate)}",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (capped) {
                Text(
                    "Limited to $GifMaxSide px on the longer side.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }

            SettingLabel("Scale")
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                ChoiceRow(
                    GifScaleSteps.map { it.toString() to "${(it * 100).roundToInt()}%" },
                    selected = GifScaleSteps.firstOrNull { abs(factor - it) < 0.005 }?.toString() ?: "",
                    onSelect = { factor = it.toDouble() },
                    modifier = Modifier.padding(top = 0.dp)
                )
            }

            SettingLabel("Quality")
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                ChoiceRow(
                    GifQuality.entries.map { it.name to it.label },
                    selected = quality.name,
                    onSelect = { quality = GifQuality.valueOf(it) }
                )
            }
            SettingHint(
                "The animation, speed and loop stay exactly as they are. A smaller GIF is a smaller file. " +
                        "Making it bigger smooths it; it cannot add detail the GIF never had. A GIF can show only 256 colours." +
                        if (gif.shrink > 1) " This GIF is very large, so it is processed at 1/${gif.shrink} of its size." else ""
            )
        }
    }

    progress?.let { p -> WorkingDialog("Making the new GIF", p) { job?.cancel() } }
}

// ====================================================================== shared pieces

/**
 * The layout every pane shares: top bar (Save / title / Close), the picture in a sunken frame,
 * and the options on a raised card.
 */
@Composable
private fun ResizeFrame(
    title: String,
    saveLabel: String,
    saveEnabled: Boolean,
    onClose: () -> Unit,
    onSave: () -> Unit,
    preview: @Composable () -> Unit,
    options: @Composable () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GradientButton(saveLabel, onClick = onSave, enabled = saveEnabled)
            Spacer(Modifier.width(14.dp))
            Text(
                title, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, modifier = Modifier.weight(1f)
            )
            RoundIconButton(Icons.Filled.Close, "Close", onClose)
        }

        // The picture in a sunken frame
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .neuInset(26.dp)
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) { preview() }

        // The options on a raised card
        Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            NeuCard(radius = 26.dp, padding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
                Column(
                    Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) { options() }
            }
        }
    }
}

/** A small box with a progress bar and a Cancel button, shown while the work runs. */
@Composable
private fun WorkingDialog(title: String, progress: Float, onCancel: () -> Unit) {
    NeuAlertDialog(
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
        confirmButton = { DialogTextButton(onClick = onCancel) { Text("Cancel") } }
    )
}