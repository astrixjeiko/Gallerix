package com.astrix.gallerix.ui.collage

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import androidx.core.graphics.createBitmap

enum class CollageRatio(val label: String, val w: Int, val h: Int) {
    SQUARE("1:1", 1, 1),
    PORTRAIT_45("4:5", 4, 5),
    PORTRAIT_34("3:4", 3, 4),
    STORY("9:16", 9, 16),
    WIDE("16:9", 16, 9);

    val aspect: Float get() = w.toFloat() / h
}

/** One cell as fractions (0 to 1) of the whole canvas, before spacing is applied. */
data class CellRect(val l: Float, val t: Float, val r: Float, val b: Float)

data class CollageTemplate(val name: String, val cells: List<CellRect>)

/** Per-photo zoom and pan. zoom is 1 or more; pan goes from -1 to 1 (0 = centered). */
data class CellAdjust(val zoom: Float = 1f, val panX: Float = 0f, val panY: Float = 0f)

data class CollageStyle(
    val ratio: CollageRatio,
    val template: CollageTemplate,
    val spacing: Float,     // slider 0..1
    val corner: Float,      // slider 0..1
    val background: Int     // ARGB color
)

object CollageTemplates {

    /** Rows of equal height; counts says how many photos each row holds. */
    private fun rows(vararg counts: Int): List<CellRect> {
        val out = ArrayList<CellRect>()
        val rowH = 1f / counts.size
        counts.forEachIndexed { row, n ->
            for (i in 0 until n) {
                out.add(CellRect(i / n.toFloat(), row * rowH, (i + 1) / n.toFloat(), (row + 1) * rowH))
            }
        }
        return out
    }

    private fun c(l: Float, t: Float, r: Float, b: Float) = CellRect(l, t, r, b)

    fun forCount(n: Int): List<CollageTemplate> = when (n) {
        1 -> listOf(CollageTemplate("Single", rows(1)))
        2 -> listOf(
            CollageTemplate("Side by side", rows(2)),
            CollageTemplate("Stacked", rows(1, 1)),
            CollageTemplate("Wide + narrow", listOf(c(0f, 0f, .62f, 1f), c(.62f, 0f, 1f, 1f)))
        )
        3 -> listOf(
            CollageTemplate("Columns", rows(3)),
            CollageTemplate("Rows", rows(1, 1, 1)),
            CollageTemplate("Big left", listOf(c(0f, 0f, .6f, 1f), c(.6f, 0f, 1f, .5f), c(.6f, .5f, 1f, 1f))),
            CollageTemplate("Big top", listOf(c(0f, 0f, 1f, .6f), c(0f, .6f, .5f, 1f), c(.5f, .6f, 1f, 1f)))
        )
        4 -> listOf(
            CollageTemplate("Grid", rows(2, 2)),
            CollageTemplate("Big left", listOf(
                c(0f, 0f, .6f, 1f), c(.6f, 0f, 1f, 1f / 3), c(.6f, 1f / 3, 1f, 2f / 3), c(.6f, 2f / 3, 1f, 1f)
            )),
            CollageTemplate("Big top", listOf(
                c(0f, 0f, 1f, .6f), c(0f, .6f, 1f / 3, 1f), c(1f / 3, .6f, 2f / 3, 1f), c(2f / 3, .6f, 1f, 1f)
            ))
        )
        5 -> listOf(
            CollageTemplate("2 + 3", rows(2, 3)),
            CollageTemplate("3 + 2", rows(3, 2)),
            CollageTemplate("Big left", listOf(
                c(0f, 0f, .5f, 1f), c(.5f, 0f, .75f, .5f), c(.75f, 0f, 1f, .5f),
                c(.5f, .5f, .75f, 1f), c(.75f, .5f, 1f, 1f)
            ))
        )
        6 -> listOf(
            CollageTemplate("3 x 2", rows(3, 3)),
            CollageTemplate("2 x 3", rows(2, 2, 2)),
            CollageTemplate("Big corner", listOf(
                c(0f, 0f, 2f / 3, 2f / 3), c(2f / 3, 0f, 1f, 1f / 3), c(2f / 3, 1f / 3, 1f, 2f / 3),
                c(0f, 2f / 3, 1f / 3, 1f), c(1f / 3, 2f / 3, 2f / 3, 1f), c(2f / 3, 2f / 3, 1f, 1f)
            ))
        )
        7 -> listOf(
            CollageTemplate("2 + 3 + 2", rows(2, 3, 2)),
            CollageTemplate(
                "Big top",
                listOf(c(0f, 0f, 1f, .4f)) +
                        rows(3, 3).map { CellRect(it.l, .4f + it.t * .6f, it.r, .4f + it.b * .6f) }
            )
        )
        8 -> listOf(
            CollageTemplate("4 x 2", rows(4, 4)),
            CollageTemplate("3 + 2 + 3", rows(3, 2, 3))
        )
        9 -> listOf(
            CollageTemplate("3 x 3", rows(3, 3, 3)),
            CollageTemplate("2 + 3 + 4", rows(2, 3, 4))
        )
        else -> emptyList()
    }
}

object CollageRenderer {
    /** About 16.8 megapixels: 4096 x 4096 still fits, anything bigger is scaled down. */
    const val MAX_PIXELS = 16_800_000L
    private const val EPS = 0.001f

    /** Pixel size for a ratio and a "long side" in pixels, never above MAX_PIXELS in total. */
    fun outputSize(ratio: CollageRatio, longSide: Int): Pair<Int, Int> {
        val a = ratio.aspect.toDouble()
        var w: Double
        var h: Double
        if (a >= 1.0) {
            w = longSide.toDouble(); h = longSide / a
        } else {
            h = longSide.toDouble(); w = longSide * a
        }
        val px = w * h
        if (px > MAX_PIXELS) {
            val s = sqrt(MAX_PIXELS / px)
            w *= s; h *= s
        }
        return max(2, w.roundToInt()) to max(2, h.roundToInt())
    }

    fun spacingPx(style: CollageStyle, w: Float, h: Float): Float = style.spacing * 0.05f * min(w, h)
    fun radiusPx(style: CollageStyle, w: Float, h: Float): Float = style.corner * 0.10f * min(w, h)

    /**
     * Turns template cells into pixel rectangles. Edges on the border of the canvas get the
     * full spacing (the margin), edges between two photos get half each (the gap).
     */
    fun cellRects(cells: List<CellRect>, w: Float, h: Float, spacing: Float): List<RectF> =
        cells.map { c ->
            RectF(
                c.l * w + (if (c.l <= EPS) spacing else spacing / 2f),
                c.t * h + (if (c.t <= EPS) spacing else spacing / 2f),
                c.r * w - (if (c.r >= 1f - EPS) spacing else spacing / 2f),
                c.b * h - (if (c.b >= 1f - EPS) spacing else spacing / 2f)
            )
        }

    fun drawBackground(canvas: Canvas, color: Int) {
        canvas.drawColor(color)
    }

    /** Draws one photo so it fills dst (cropped), with zoom, pan and rounded corners. */
    fun drawCell(canvas: Canvas, bitmap: Bitmap, dst: RectF, adjust: CellAdjust, radius: Float) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        val cw = dst.width()
        val ch = dst.height()
        if (cw <= 0f || ch <= 0f || bw <= 0f || bh <= 0f) return

        val scale = max(cw / bw, ch / bh) * adjust.zoom.coerceAtLeast(1f)
        val visW = cw / scale
        val visH = ch / scale
        val slackX = (bw - visW).coerceAtLeast(0f)
        val slackY = (bh - visH).coerceAtLeast(0f)
        val left = (slackX / 2f) * (1f + adjust.panX.coerceIn(-1f, 1f))
        val top = (slackY / 2f) * (1f + adjust.panY.coerceIn(-1f, 1f))
        val src = RectF(left, top, left + visW, top + visH)

        val matrix = Matrix()
        matrix.setRectToRect(src, dst, Matrix.ScaleToFit.FILL)
        val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        shader.setLocalMatrix(matrix)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = shader
        paint.isFilterBitmap = true

        val r = min(radius, min(cw, ch) / 2f)
        canvas.drawRoundRect(dst, r, r, paint)   // rounded corners stay smooth this way
    }

    /** Draws the whole collage into a new bitmap. Used for the preview. */
    fun render(
        width: Int,
        height: Int,
        style: CollageStyle,
        bitmaps: List<Bitmap?>,
        adjusts: List<CellAdjust>
    ): Bitmap {
        val out = createBitmap(width, height)
        val canvas = Canvas(out)
        drawBackground(canvas, style.background)
        val w = width.toFloat()
        val h = height.toFloat()
        val rects = cellRects(style.template.cells, w, h, spacingPx(style, w, h))
        val radius = radiusPx(style, w, h)
        rects.forEachIndexed { i, rect ->
            val bmp = bitmaps.getOrNull(i) ?: return@forEachIndexed
            drawCell(canvas, bmp, rect, adjusts.getOrElse(i) { CellAdjust() }, radius)
        }
        return out
    }
}