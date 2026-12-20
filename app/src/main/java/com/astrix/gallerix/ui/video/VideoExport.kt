@file:OptIn(UnstableApi::class)
@file:Suppress("DEPRECATION", "OPT_IN_ARGUMENT_IS_NOT_MARKER")

package com.astrix.gallerix.ui.video

import android.content.ContentValues
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Codec
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.ceil

/** A rectangle as fractions (0 to 1) of the video frame. */
data class NormRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val isFull: Boolean get() = left <= 0.001f && top <= 0.001f && right >= 0.999f && bottom >= 0.999f

    companion object {
        val Full = NormRect(0f, 0f, 1f, 1f)
    }
}

/**
 * Everything the user changed. The crop is a fraction of the frame AFTER it was rotated,
 * which is what the preview shows.
 */
internal class VideoEdits(
    val startMs: Long,
    val endMs: Long,
    val fullDurationMs: Long,
    val rotationClockwise: Int,   // 0, 90, 180 or 270
    val crop: NormRect,
    val muted: Boolean,
    val volume: Float             // 1.0 = unchanged, 0 to 2
)

/**
 * The sound of a video clip that was put on top of a video (Add Overlay): it starts at [startMs], lasts [windowMs], and
 * repeats its first [periodMs] over and over, just like the picture of the clip loops. [volume] is 0 to 1.
 */
internal class ClipSound(val uri: Uri, val startMs: Long, val windowMs: Long, val periodMs: Long, val volume: Float)

/**
 * Makes a NEW video in Movies/Gallerix with the edits applied. The original is never touched.
 * Returns the new video's Uri, or null if it failed. Cancelling the coroutine stops the export.
 */
internal suspend fun exportVideo(
    context: Context,
    source: Uri,
    edits: VideoEdits,
    extraEffects: List<Effect> = emptyList(),
    sounds: List<ClipSound> = emptyList()
): Uri? {
    val temp = File(context.cacheDir, "gallerix_export_${System.currentTimeMillis()}.mp4")
    val finished = try {
        runTransformer(context, source, edits, temp, extraEffects, sounds)
    } catch (e: CancellationException) {
        temp.delete()
        throw e
    }
    if (!finished) {
        temp.delete()
        return null
    }
    val uri = withContext(Dispatchers.IO) { saveToMovies(context, temp) }
    temp.delete()
    return uri
}

/**
 * Makes ONE new video in Movies/Gallerix from several, played one after another in the given order.
 * Every clip is fitted into a frame of width x height (black bars where the shapes differ).
 * The originals are never touched. Returns the new Uri, or null if it failed.
 */
internal suspend fun exportJoined(
    context: Context,
    sources: List<Uri>,
    width: Int,
    height: Int,
    // How loud each clip is, in the same order as [sources]: 1 = as it is, 0 = silent, up to 2 = twice as loud
    volumes: List<Float> = emptyList()
): Uri? {
    val temp = File(context.cacheDir, "gallerix_join_${System.currentTimeMillis()}.mp4")
    val finished = try {
        runExport(context, temp) { transformer, path ->
            val fit = Presentation.createForWidthAndHeight(width, height, Presentation.LAYOUT_SCALE_TO_FIT)
            val sequence = EditedMediaItemSequence.Builder().apply {
                for ((index, uri) in sources.withIndex()) {
                    val volume = volumes.getOrElse(index) { 1f }.coerceIn(0f, 2f)
                    // Every clip gets its own sound processor. A silent clip keeps its sound track (turned all
                    // the way down) so the joined video's sound stays one unbroken track.
                    val audio = ArrayList<AudioProcessor>()
                    if (abs(volume - 1f) > 0.01f) {
                        val mixer = ChannelMixingAudioProcessor()
                        for (channels in 1..2) {
                            val coefficients = FloatArray(channels * channels)
                            for (i in 0 until channels) coefficients[i * channels + i] = volume
                            mixer.putChannelMixingMatrix(ChannelMixingMatrix(channels, channels, coefficients))
                        }
                        audio.add(mixer)
                    }
                    addItem(
                        EditedMediaItem.Builder(MediaItem.fromUri(uri))
                            .setEffects(Effects(audio, listOf<Effect>(fit)))
                            .build()
                    )
                }
            }.build()
            transformer.start(Composition.Builder(sequence).build(), path)
        }
    } catch (e: CancellationException) {
        temp.delete()
        throw e
    }
    if (!finished) {
        temp.delete()
        return null
    }
    val uri = withContext(Dispatchers.IO) { saveToMovies(context, temp) }
    temp.delete()
    return uri
}

/**
 * Makes a NEW video in Movies/Gallerix at a different size and quality. The original is never touched.
 * [targetHeight] is the height of the new video as it is watched (the video's longer side when it is
 * upright), 0 keeps the size. [bitrate] is bits per second. Returns the new Uri, or null if it failed.
 * [onProgress] gets 0 to 1. Cancelling the coroutine stops the export.
 */
internal suspend fun exportResized(
    context: Context,
    source: Uri,
    targetHeight: Int,
    bitrate: Int,
    onProgress: (Float) -> Unit
): Uri? {
    val temp = File(context.cacheDir, "gallerix_resize_${System.currentTimeMillis()}.mp4")
    val finished = try {
        val encoder = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bitrate).build())
            .build()
        runExport(context, temp, encoder, onProgress) { transformer, path ->
            val video = ArrayList<Effect>()
            if (targetHeight > 0) video.add(Presentation.createForHeight(targetHeight))
            val edited = EditedMediaItem.Builder(MediaItem.fromUri(source))
                .setEffects(Effects(emptyList(), video))
                .build()
            transformer.start(edited, path)
        }
    } catch (e: CancellationException) {
        temp.delete()
        throw e
    }
    if (!finished) {
        temp.delete()
        return null
    }
    val uri = withContext(Dispatchers.IO) { saveToMovies(context, temp) }
    temp.delete()
    return uri
}

/** Frames per second of the first video track, or 30 when it cannot be read. */
internal fun readFrameRate(context: Context, uri: Uri): Float {
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(context, uri, null)
        var rate = 30f
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            if ((format.getString(MediaFormat.KEY_MIME) ?: "").startsWith("video/") &&
                format.containsKey(MediaFormat.KEY_FRAME_RATE)
            ) {
                rate = try {
                    format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
                } catch (_: Exception) {
                    try { format.getFloat(MediaFormat.KEY_FRAME_RATE) } catch (_: Exception) { 30f }
                }
                break
            }
        }
        rate.coerceIn(10f, 120f)
    } catch (_: Exception) {
        30f
    } finally {
        extractor.release()
    }
}

private suspend fun runTransformer(
    context: Context,
    source: Uri,
    edits: VideoEdits,
    out: File,
    extraEffects: List<Effect> = emptyList(),
    sounds: List<ClipSound> = emptyList()
): Boolean = runExport(context, out) { transformer, path ->
    // ---- trim ----
    val mediaItem = MediaItem.Builder().setUri(source).apply {
        if (edits.startMs > 0 || edits.endMs < edits.fullDurationMs - 50) {
            setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(edits.startMs)
                    .setEndPositionMs(edits.endMs)
                    .build()
            )
        }
    }.build()

    // ---- picture: rotate first, then crop (the crop is drawn on the rotated frame) ----
    val video = ArrayList<Effect>()
    if (edits.rotationClockwise % 360 != 0) {
        video.add(
            ScaleAndRotateTransformation.Builder()
                // Media3 turns counterclockwise, the editor turns clockwise
                .setRotationDegrees(((360 - edits.rotationClockwise) % 360).toFloat())
                .build()
        )
    }
    val c = edits.crop
    if (!c.isFull) {
        // Crop wants left, right, bottom, top in the range -1 to 1, with up being positive
        video.add(Crop(-1f + 2f * c.left, -1f + 2f * c.right, 1f - 2f * c.bottom, 1f - 2f * c.top))
    }

    video.addAll(extraEffects)

    // ---- sound ----
    val audio = ArrayList<AudioProcessor>()
    if (!edits.muted && abs(edits.volume - 1f) > 0.01f) {
        val mixer = ChannelMixingAudioProcessor()
        // One matrix for mono and one for stereo: every channel passes through
        // unchanged, only multiplied by the volume
        for (channels in 1..2) {
            val coefficients = FloatArray(channels * channels)
            for (i in 0 until channels) coefficients[i * channels + i] = edits.volume
            mixer.putChannelMixingMatrix(ChannelMixingMatrix(channels, channels, coefficients))
        }
        audio.add(mixer)
    }

    val edited = EditedMediaItem.Builder(mediaItem)
        .setRemoveAudio(edits.muted)
        .setEffects(Effects(audio, video))
        .build()
    if (sounds.isEmpty()) {
        transformer.start(edited, path)
    } else {
        // The video (with its own sound) plus one sound-only line for each clip. Media3 mixes them together.
        val sequences = ArrayList<EditedMediaItemSequence>()
        sequences.add(EditedMediaItemSequence.Builder().apply { addItem(edited) }.build())
        for (sound in sounds) sequences.add(soundSequence(sound))
        transformer.start(Composition.Builder(sequences).build(), path)
    }
}

/** Only the sound of a clip: silence until it appears, then its sound, repeated to fill the time it is on screen. */
private fun soundSequence(sound: ClipSound): EditedMediaItemSequence {
    val loops = ceil(sound.windowMs.toDouble() / sound.periodMs).toInt().coerceIn(1, 60)
    return EditedMediaItemSequence.Builder().apply {
        if (sound.startMs > 0L) addGap(sound.startMs * 1000L)
        for (i in 0 until loops) {
            val length = minOf(sound.periodMs, sound.windowMs - i * sound.periodMs)
            if (length < 50L) break
            val clip = MediaItem.Builder().setUri(sound.uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder().setStartPositionMs(0L).setEndPositionMs(length).build()
                )
                .build()
            val audio = ArrayList<AudioProcessor>()
            if (abs(sound.volume - 1f) > 0.01f) {
                val mixer = ChannelMixingAudioProcessor()
                for (channels in 1..2) {
                    val coefficients = FloatArray(channels * channels)
                    for (c in 0 until channels) coefficients[c * channels + c] = sound.volume
                    mixer.putChannelMixingMatrix(ChannelMixingMatrix(channels, channels, coefficients))
                }
                audio.add(mixer)
            }
            addItem(
                EditedMediaItem.Builder(clip)
                    .setRemoveVideo(true)
                    .setEffects(Effects(audio, emptyList()))
                    .build()
            )
        }
    }.build()
}

/**
 * Runs one Transformer export and waits for it. start() is given the Transformer and the
 * output path and must call transformer.start(...). Transformer has to run on the main thread.
 */
private suspend fun runExport(
    context: Context,
    out: File,
    encoderFactory: Codec.EncoderFactory? = null,
    onProgress: ((Float) -> Unit)? = null,
    start: (Transformer, String) -> Unit
): Boolean = withContext(Dispatchers.Main) {
    suspendCancellableCoroutine { cont ->
        try {
            val transformer = Transformer.Builder(context)
                .apply { if (encoderFactory != null) setEncoderFactory(encoderFactory) }
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (cont.isActive) cont.resume(false)
                    }
                })
                .build()

            cont.invokeOnCancellation {
                Handler(Looper.getMainLooper()).post { transformer.cancel() }
            }
            start(transformer, out.absolutePath)

            // Report how far along it is, a few times a second
            if (onProgress != null) {
                val handler = Handler(Looper.getMainLooper())
                val holder = ProgressHolder()
                val poll = object : Runnable {
                    override fun run() {
                        if (!cont.isActive) return
                        if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress(holder.progress / 100f)
                        }
                        handler.postDelayed(this, 250)
                    }
                }
                handler.postDelayed(poll, 250)
            }
        } catch (_: Exception) {
            if (cont.isActive) cont.resume(false)
        }
    }
}

private fun saveToMovies(context: Context, file: File): Uri? {
    val resolver = context.contentResolver
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "Gallerix_VID_$stamp.mp4")
        put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/Gallerix")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    return try {
        resolver.openOutputStream(uri)?.use { output ->
            file.inputStream().use { it.copyTo(output) }
        } ?: throw IOException("Could not open the new file")
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        uri
    } catch (_: Exception) {
        resolver.delete(uri, null, null)
        null
    }
}