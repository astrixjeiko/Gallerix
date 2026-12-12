package com.astrix.gallerix.ui.resize

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlin.math.max

/** Makes a photo bigger or smaller with [Resampler]. */
object ImageResize {

    /**
     * A new bitmap of [outW] x [outH] made from [source]. [sharpen] is 0 (off) to about 1.3 (strong).
     * Runs on all CPU cores; [onProgress] gets 0 to 1. Cancelling the coroutine stops it.
     */
    suspend fun resize(
        source: Bitmap,
        outW: Int,
        outH: Int,
        sharpen: Float,
        onProgress: (Float) -> Unit
    ): Bitmap = withContext(Dispatchers.Default) {
        val out = createBitmap(outW, outH)
        val job = coroutineContext[Job]
        val enlargement = max(outW.toDouble() / source.width, outH.toDouble() / source.height)
        try {
            Resampler.resize(
                srcW = source.width, srcH = source.height, outW = outW, outH = outH,
                hasAlpha = source.hasAlpha(),
                sharpen = sharpen,
                source = { y, dest -> source.getPixels(dest, 0, source.width, 0, y, source.width, 1) },
                sink = { y, count, argb -> synchronized(out) { out.setPixels(argb, 0, outW, 0, y, outW, count) } },
                sharpenRadius = Resampler.radiusFor(enlargement),
                isCancelled = { job?.isActive == false },
                onProgress = onProgress
            )
        } catch (e: ResizeCancelled) {
            out.recycle()
            throw CancellationException("Resize cancelled")
        } catch (e: Throwable) {
            out.recycle()
            throw e
        }
        out
    }
}
