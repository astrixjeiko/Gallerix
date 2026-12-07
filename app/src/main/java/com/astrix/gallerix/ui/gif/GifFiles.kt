package com.astrix.gallerix.ui.gif

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.provider.MediaStore
import com.astrix.gallerix.ui.video.NormRect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.core.graphics.createBitmap

/** A GIF opened for editing: every picture as a bitmap, and how long each is shown. */
class LoadedGif(
    val frames: List<Bitmap>,
    val delays: IntArray,
    val width: Int,
    val height: Int,
    val originalWidth: Int,
    val originalHeight: Int,
    /** 1 when it is at full size; 2 when each side was halved to save memory, and so on. */
    val shrink: Int,
    /** 0 = repeats forever, -1 = plays once. */
    val loopCount: Int,
    val fileBytes: Long
) {
    fun recycle() {
        for (f in frames) if (!f.isRecycled) f.recycle()
    }
}

/** Everything the user chose in the GIF editor. */
class GifEdits(
    val start: Int,                 // first frame kept
    val end: Int,                   // last frame kept (included)
    val speed: Double,
    val direction: GifOps.Direction,
    val playOnce: Boolean,
    val rotation: Int,              // clockwise: 0, 90, 180, 270
    val flipHorizontal: Boolean,    // applied to the original picture, before turning
    val flipVertical: Boolean,
    val crop: NormRect,             // a fraction of the picture AFTER turning, like the preview
    val scale: Double
)

object GifFiles {

    /** Frames of all pictures together are kept under this many pixels (30 million = about 120 MB). */
    private const val MAX_TOTAL_PIXELS = 30_000_000L

    /** Opens a GIF. Returns null when it cannot be read or is not a GIF. Huge GIFs are made smaller to fit in memory. */
    suspend fun load(context: Context, uri: Uri): LoadedGif? = withContext(Dispatchers.IO) {
        val data = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
        val info = GifDecoder.scan(data) ?: return@withContext null
        if (info.frameCount < 1) return@withContext null

        var shrink = 1
        while (shrink < 16 &&
            ((info.width + shrink - 1) / shrink).toLong() * ((info.height + shrink - 1) / shrink) * info.frameCount > MAX_TOTAL_PIXELS
        ) shrink++
        val w = (info.width + shrink - 1) / shrink
        val h = (info.height + shrink - 1) / shrink

        val frames = ArrayList<Bitmap>()
        val delays = ArrayList<Int>()
        try {
            GifDecoder.decode(data, shrink) { _, argb, delay ->
                val bitmap = createBitmap(w, h)
                bitmap.setPixels(argb, 0, w, 0, 0, w, h)
                frames.add(bitmap)
                delays.add(delay)
            }
        } catch (e: OutOfMemoryError) {
            for (f in frames) f.recycle()
            return@withContext null
        }
        if (frames.isEmpty()) return@withContext null
        LoadedGif(frames, delays.toIntArray(), w, h, info.width, info.height, shrink, info.loopCount, data.size.toLong())
    }

    /**
     * Makes the edited GIF and saves it as a NEW file in Pictures/Gallerix; the original is not touched.
     * Returns its Uri, or null if it failed. Cancelling the coroutine stops the work and removes the half-made file.
     */
    suspend fun export(
        context: Context,
        gif: LoadedGif,
        edits: GifEdits,
        options: GifEncodeOptions,
        onProgress: (Float) -> Unit
    ): Uri? = withContext(Dispatchers.IO) {
        val job = coroutineContext[Job]
        val steps = GifOps.plan(gif.delays, edits.start, edits.end, edits.speed, edits.direction)
        val (orientedW, orientedH) = GifOps.orientedSize(gif.width, gif.height, edits.rotation)

        // The part that is kept, in pixels of the turned picture, and the size it is scaled to
        val cropLeft = edits.crop.left * orientedW
        val cropTop = edits.crop.top * orientedH
        val cropW = max(1f, (edits.crop.right - edits.crop.left) * orientedW)
        val cropH = max(1f, (edits.crop.bottom - edits.crop.top) * orientedH)
        val outW = max(1, (cropW * edits.scale).roundToInt())
        val outH = max(1, (cropH * edits.scale).roundToInt())

        // One matrix does it all: flip and turn around the middle, then crop, then scale
        val matrix = Matrix().apply {
            postTranslate(-gif.width / 2f, -gif.height / 2f)
            if (edits.flipHorizontal) postScale(-1f, 1f)
            if (edits.flipVertical) postScale(1f, -1f)
            postRotate(edits.rotation.toFloat())
            postTranslate(orientedW / 2f, orientedH / 2f)
            postTranslate(-cropLeft, -cropTop)
            postScale(outW / cropW, outH / cropH)
        }
        val canvasBitmap = createBitmap(outW, outH)
        val canvas = Canvas(canvasBitmap)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "Gallerix_${System.currentTimeMillis()}.gif")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/gif")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Gallerix")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        try {
            val stream = resolver.openOutputStream(uri) ?: throw IllegalStateException("no stream")
            BufferedOutputStream(stream, 1 shl 16).use { out ->
                GifEncoder.encode(
                    width = outW, height = outH, frameCount = steps.size,
                    delaysMs = IntArray(steps.size) { steps[it].delayMs },
                    loopCount = if (edits.playOnce) -1 else 0,
                    options = options,
                    frame = { index, dest ->
                        canvasBitmap.eraseColor(0)
                        canvas.drawBitmap(gif.frames[steps[index].source], matrix, paint)
                        canvasBitmap.getPixels(dest, 0, outW, 0, 0, outW, outH)
                    },
                    out = out,
                    isCancelled = { job?.isActive == false },
                    onProgress = onProgress
                )
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (e: GifCancelled) {
            resolver.delete(uri, null, null)
            throw CancellationException("GIF export cancelled")
        } catch (e: CancellationException) {
            resolver.delete(uri, null, null)
            throw e
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        } catch (e: OutOfMemoryError) {
            resolver.delete(uri, null, null)
            null
        } finally {
            canvasBitmap.recycle()
        }
    }
}
