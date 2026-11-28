package com.astrix.gallerix.ui.collage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.net.Uri
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.astrix.gallerix.data.GalleryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import androidx.core.graphics.createBitmap

enum class SizePreset(val label: String, val longSide: Int) {
    AUTO("Auto (recommended)", 0),
    SMALL("Small", 1080),
    MEDIUM("Medium", 2048),
    LARGE("Large", 4096)
}

data class SizeInfo(val width: Int, val height: Int, val enlarged: Boolean)

/** Everything needed to draw the final image, in output pixels. */
class CollagePlan(
    val width: Int,
    val height: Int,
    val rects: List<RectF>,
    val radius: Float,
    val background: Int
)

object CollageExporter {

    /** Photos may be enlarged by at most this factor before Auto picks a smaller size. */
    const val MAX_ENLARGE = 1.25f

    // ---------- plans ----------

    fun planFill(style: CollageStyle, longSide: Int): CollagePlan {
        val (w, h) = CollageRenderer.outputSize(style.ratio, longSide)
        val wf = w.toFloat()
        val hf = h.toFloat()
        val rects = CollageRenderer.cellRects(
            style.template.cells, wf, hf, CollageRenderer.spacingPx(style, wf, hf)
        )
        return CollagePlan(w, h, rects, CollageRenderer.radiusPx(style, wf, hf), style.background)
    }

    fun planFit(fit: FitResult, corner: Float, background: Int, longSide: Int): CollagePlan {
        val (w, h) = FitCollage.outputSize(fit.width / fit.height, longSide)
        val sx = w / fit.width
        val sy = h / fit.height
        val rects = fit.rects.map { RectF(it.left * sx, it.top * sy, it.right * sx, it.bottom * sy) }
        val radius = corner * 0.10f * min(fit.width, fit.height) * min(sx, sy)
        return CollagePlan(w, h, rects, radius, background)
    }

    // ---------- Auto size ----------

    /** The biggest enlargement any photo gets in this plan (1.0 = shown at its own pixels). */
    fun maxEnlarge(
        plan: CollagePlan,
        sources: List<Pair<Int, Int>>,
        adjusts: List<CellAdjust> = emptyList()
    ): Float {
        var worst = 0f
        plan.rects.forEachIndexed { i, r ->
            val (bw, bh) = sources.getOrElse(i) { 1000 to 1000 }
            val zoom = adjusts.getOrElse(i) { CellAdjust() }.zoom.coerceAtLeast(1f)
            val f = max(r.width() / max(bw, 1), r.height() / max(bh, 1)) * zoom
            if (f > worst) worst = f
        }
        return worst
    }

    fun autoLongSide(
        planFor: (Int) -> CollagePlan,
        sources: List<Pair<Int, Int>>,
        adjusts: List<CellAdjust> = emptyList()
    ): Int {
        for (l in listOf(4096, 2048, 1080)) {
            if (maxEnlarge(planFor(l), sources, adjusts) <= MAX_ENLARGE) return l
        }
        return 1080
    }

    // ---------- real photo sizes (reads only the file header, no pixels) ----------

    /** hintAspects = width/height of the correctly rotated preview, used to fix sideways files. */
    suspend fun sourceSizes(
        context: Context,
        items: List<GalleryItem>,
        hintAspects: List<Float?>
    ): List<Pair<Int, Int>> = withContext(Dispatchers.IO) {
        items.mapIndexed { i, item -> readSize(context, item.uri, hintAspects.getOrNull(i)) }
    }

    private fun readSize(context: Context, uri: Uri, hint: Float?): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        } catch (_: Exception) {
        }
        var w = o.outWidth
        var h = o.outHeight
        if (w <= 0 || h <= 0) return 1000 to 1000
        if (hint != null) {
            val rawAspect = w.toFloat() / h
            val sideways = (rawAspect > 1f) != (hint > 1f) &&
                    abs(hint - 1f) > 0.02f && abs(rawAspect - 1f) > 0.02f
            if (sideways) { val t = w; w = h; h = t }
        }
        return w to h
    }

    // ---------- export (one photo in memory at a time) ----------

    /** Returns null if the phone ran out of memory. */
    suspend fun export(
        context: Context,
        items: List<GalleryItem>,
        sources: List<Pair<Int, Int>>,
        plan: CollagePlan,
        adjusts: List<CellAdjust>,
        onProgress: (Int) -> Unit
    ): Bitmap? = withContext(Dispatchers.Default) {
        val out = try {
            createBitmap(plan.width, plan.height)
        } catch (_: OutOfMemoryError) {
            return@withContext null
        }
        try {
            val canvas = Canvas(out)
            canvas.drawColor(plan.background)
            for (i in items.indices) {
                val rect = plan.rects.getOrNull(i) ?: continue
                val (bw, bh) = sources.getOrElse(i) { 1000 to 1000 }
                // Decode only as large as the cell needs, and never larger than the original
                val adjust = adjusts.getOrElse(i) { CellAdjust() }
                // Zooming in needs more source pixels, so decode bigger (never above the original)
                val cover = (max(rect.width() / max(bw, 1), rect.height() / max(bh, 1)) *
                        adjust.zoom.coerceAtLeast(1f)).coerceAtMost(1f)
                val reqW = ceil(bw * cover).toInt().coerceAtLeast(1)
                val reqH = ceil(bh * cover).toInt().coerceAtLeast(1)
                val bmp = loadSized(context, items[i].uri, reqW, reqH)
                if (bmp != null) {
                    CollageRenderer.drawCell(canvas, bmp, rect, adjust, plan.radius)
                    bmp.recycle()
                }
                onProgress(i + 1)
            }
            // An opaque result lets JPG skip the extra white-flatten copy (saves memory)
            if (Color.alpha(plan.background) == 255) out.setHasAlpha(false)
            out
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private suspend fun loadSized(context: Context, uri: Uri, w: Int, h: Int): Bitmap? {
        val request = ImageRequest.Builder(context)
            .data(uri)
            .size(Size(w, h))
            .allowHardware(false)
            .memoryCachePolicy(CachePolicy.DISABLED)   // big temporary bitmaps stay out of the cache
            .build()
        val result = SingletonImageLoader.get(context).execute(request)
        return (result as? SuccessResult)?.image?.toBitmap()
    }
}