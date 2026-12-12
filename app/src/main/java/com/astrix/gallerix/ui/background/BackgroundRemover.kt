package com.astrix.gallerix.ui.background

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withRotation
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/**
 * Removes the background of a photo.
 *
 * 1. Google ML Kit "subject segmentation" finds the subject (people, pets, objects).
 *    It runs on the phone. The model itself is downloaded once by Google Play services.
 * 2. [MaskRefiner] then snaps the rough outline to the real edges of the photo.
 * 3. The cleaned outline is applied to the full-size photo.
 */
object BackgroundRemover {

    /** The outline is worked out at this size (long side). The result is scaled up to the full photo. */
    private const val WORK_SIDE = 1536

    private const val DOWNLOAD_WAIT_MS = 4000L

    enum class Reason { NO_SUBJECT, MODEL_UNAVAILABLE }

    class RemovalException(val reason: Reason) : Exception(reason.name)

    // Set once ML Kit has answered properly, so we stop waiting for the first-time download
    @Volatile
    private var modelReady = false

    private val segmenter by lazy {
        SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder()
                .enableForegroundConfidenceMask()
                .build()
        )
    }

    /**
     * Returns a copy of [source] where everything except the subject is transparent.
     * Throws [RemovalException] when no subject is found or ML Kit is not available.
     * [onModelDownload] is called when we have to wait for the one-time model download.
     */
    suspend fun cutout(source: Bitmap, onModelDownload: () -> Unit = {}): Bitmap =
        withContext(Dispatchers.Default) {
            val scale = min(1f, WORK_SIDE.toFloat() / max(source.width, source.height))
            val sw = max(1, (source.width * scale).roundToInt())
            val sh = max(1, (source.height * scale).roundToInt())
            val small = if (scale < 1f) source.scale(sw, sh) else source

            val rough = findSubject(small, onModelDownload)

            val clean = try {
                val pixels = IntArray(sw * sh)
                small.getPixels(pixels, 0, sw, 0, 0, sw, sh)
                MaskRefiner.refine(MaskRefiner.luminance(pixels), rough, sw, sh)
            } catch (e: OutOfMemoryError) {
                // Not enough memory for the edge clean-up: use the plain outline
                MaskRefiner.sharpen(rough, 0.25f, 0.75f)
                rough
            }
            if (small !== source) small.recycle()

            val colors = IntArray(sw * sh) { (clean[it] * 255f).roundToInt().coerceIn(0, 255) shl 24 }
            val mask = Bitmap.createBitmap(colors, sw, sh, Bitmap.Config.ARGB_8888)
            val result = applyMask(source, mask)
            mask.recycle()
            result
        }

    /** The photo with a flat color behind the cutout. Alpha 0 keeps it transparent. */
    fun composite(cutout: Bitmap, background: Int): Bitmap {
        val out = createBitmap(cutout.width, cutout.height)
        val canvas = Canvas(out)
        if ((background ushr 24) != 0) canvas.drawColor(background)
        canvas.drawBitmap(cutout, 0f, 0f, null)
        return out
    }

    /**
     * A tight box around the subject, as fractions of the cutout (left, top, right, bottom, all 0 to 1).
     * Used so the Ratio tool snaps the subject's real edges, not the edges of the whole photo.
     */
    fun subjectBounds(cutout: Bitmap): RectF {
        val scale = min(1f, 256f / max(cutout.width, cutout.height))
        val w = max(1, (cutout.width * scale).roundToInt())
        val h = max(1, (cutout.height * scale).roundToInt())
        val small = if (scale < 1f) cutout.scale(w, h) else cutout
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== cutout) small.recycle()
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            for (x in 0 until w) {
                if ((pixels[y * w + x] ushr 24) > 32) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < 0) return RectF(0f, 0f, 1f, 1f)
        return RectF(minX.toFloat() / w, minY.toFloat() / h, (maxX + 1).toFloat() / w, (maxY + 1).toFloat() / h)
    }

    /**
     * The final picture: a canvas of the chosen [ratio] (width divided by height), filled with [background]
     * (alpha 0 = transparent), with the cutout placed on it.
     * [scale] 1 means "fits inside the canvas". [offsetX] and [offsetY] move the cutout's middle away from the
     * canvas middle, as fractions of the canvas width and height.
     * The long side of the result matches the long side of the cutout (at most 4096).
     */
    fun composeOnCanvas(
        cutout: Bitmap,
        background: Int,
        ratio: Float,
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        tilt: Float = 0f          // degrees, the subject turns around its own middle
    ): Bitmap {
        val longSide = min(4096, max(cutout.width, cutout.height))
        val cw: Int
        val ch: Int
        if (ratio >= 1f) {
            cw = longSide
            ch = max(1, (longSide / ratio).roundToInt())
        } else {
            ch = longSide
            cw = max(1, (longSide * ratio).roundToInt())
        }
        val srcRatio = cutout.width.toFloat() / cutout.height
        val w = CanvasMath.fitWidth(srcRatio, ratio) * scale * cw
        val h = CanvasMath.fitHeight(srcRatio, ratio) * scale * ch
        val cx = (0.5f + offsetX) * cw
        val cy = (0.5f + offsetY) * ch

        val out = createBitmap(cw, ch)
        val canvas = Canvas(out)
        if ((background ushr 24) != 0) canvas.drawColor(background)
        canvas.withRotation(tilt, cx, cy) {
            drawBitmap(
                cutout, null,
                RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
        }
        return out
    }

    /** Keeps the photo only where the mask is opaque. The mask may be smaller; it is scaled up smoothly. */
    private fun applyMask(source: Bitmap, mask: Bitmap): Bitmap {
        val out = createBitmap(source.width, source.height)
        val canvas = Canvas(out)
        canvas.drawBitmap(source, 0f, 0f, null)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        canvas.drawBitmap(mask, null, Rect(0, 0, out.width, out.height), paint)
        return out
    }

    /**
     * Asks ML Kit for the outline. The very first time, Google Play services may still be
     * downloading the model and answers with nothing, so we wait and try again a few times.
     */
    private suspend fun findSubject(bitmap: Bitmap, onModelDownload: () -> Unit): FloatArray {
        var failures = 0
        var empties = 0
        while (true) {
            val result = try {
                segment(bitmap)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (result != null && MaskRefiner.hasSubject(result)) {
                modelReady = true
                return result
            }
            if (result == null) {
                if (modelReady || failures >= 3) throw RemovalException(Reason.MODEL_UNAVAILABLE)
                failures++
            } else {
                // ML Kit answered but found nothing. It may be real, or the model may still be downloading.
                if (modelReady || empties >= 1) throw RemovalException(Reason.NO_SUBJECT)
                empties++
            }
            onModelDownload()
            delay(DOWNLOAD_WAIT_MS.milliseconds)
        }
    }

    private suspend fun segment(bitmap: Bitmap): FloatArray? {
        val result = segmenter.process(InputImage.fromBitmap(bitmap, 0)).await()
        val buffer = result.foregroundConfidenceMask ?: return null
        val n = bitmap.width * bitmap.height
        buffer.rewind()
        if (buffer.remaining() < n) return null
        val out = FloatArray(n)
        buffer.get(out)
        return out
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }
}