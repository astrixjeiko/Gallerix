@file:OptIn(UnstableApi::class)
@file:Suppress("DEPRECATION", "OPT_IN_ARGUMENT_IS_NOT_MARKER")

package com.astrix.gallerix.ui.editor

import android.content.ContentValues
import android.content.Context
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
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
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

/** A rectangle as fractions (0 to 1) of the video frame. */
internal data class NormRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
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
 * Makes a NEW video in Movies/Gallerix with the edits applied. The original is never touched.
 * Returns the new video's Uri, or null if it failed. Cancelling the coroutine stops the export.
 */
internal suspend fun exportVideo(context: Context, source: Uri, edits: VideoEdits): Uri? {
    val temp = File(context.cacheDir, "gallerix_export_${System.currentTimeMillis()}.mp4")
    val finished = try {
        runTransformer(context, source, edits, temp)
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
internal suspend fun exportJoined(context: Context, sources: List<Uri>, width: Int, height: Int): Uri? {
    val temp = File(context.cacheDir, "gallerix_join_${System.currentTimeMillis()}.mp4")
    val finished = try {
        runExport(context, temp) { transformer, path ->
            val fit = Presentation.createForWidthAndHeight(width, height, Presentation.LAYOUT_SCALE_TO_FIT)
            val sequence = EditedMediaItemSequence.Builder().apply {
                for (uri in sources) {
                    addItem(
                        EditedMediaItem.Builder(MediaItem.fromUri(uri))
                            .setEffects(Effects(emptyList(), listOf<Effect>(fit)))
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

private suspend fun runTransformer(
    context: Context,
    source: Uri,
    edits: VideoEdits,
    out: File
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
    transformer.start(edited, path)
}

/**
 * Runs one Transformer export and waits for it. start() is given the Transformer and the
 * output path and must call transformer.start(...). Transformer has to run on the main thread.
 */
private suspend fun runExport(
    context: Context,
    out: File,
    start: (Transformer, String) -> Unit
): Boolean = withContext(Dispatchers.Main) {
    suspendCancellableCoroutine { cont ->
        try {
            val transformer = Transformer.Builder(context)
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