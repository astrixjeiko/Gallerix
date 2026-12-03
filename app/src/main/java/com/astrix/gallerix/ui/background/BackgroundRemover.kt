package com.astrix.gallerix.ui.background

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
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

            val colors =
                IntArray(sw * sh) { (clean[it] * 255f).roundToInt().coerceIn(0, 255) shl 24 }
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