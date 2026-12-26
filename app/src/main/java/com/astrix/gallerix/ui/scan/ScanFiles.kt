package com.astrix.gallerix.ui.scan

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.core.graphics.createBitmap

enum class ScanShape(val label: String) { AUTO("Auto"), A4("A4"), LETTER("Letter"), CARD("ID card"), SQUARE("Square") }

enum class PaperSize(val label: String) { FIT("Fit page"), A4("A4"), LETTER("Letter") }

/** Everything that decides how one page comes out. */
data class PageSetup(
    val quad: List<Pt> = FullPage,
    val rotation: Int = 0,          // quarter turns clockwise
    val shape: ScanShape = ScanShape.AUTO,
    val look: ScanLook = ScanLook.AUTO,
    val strength: Float = .5f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val sharpen: Boolean = false
)

/** Reads a photo upright, no larger than [long] on its longer side. Null if it cannot be read. */
fun loadPhoto(context: Context, uri: Uri, long: Int): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val k = long.toFloat() / max(info.size.width, info.size.height)
        if (k < 1f) decoder.setTargetSize(
            max(1, (info.size.width * k).roundToInt()), max(1, (info.size.height * k).roundToInt())
        )
    }
}.getOrNull()

private fun pixelsOf(bitmap: Bitmap): IntArray =
    IntArray(bitmap.width * bitmap.height).also {
        bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    }

/** The corners of the page in this photo, or null when no page stands out. */
fun findCorners(bitmap: Bitmap): List<Pt>? {
    val (small, w, h) = shrink(pixelsOf(bitmap), bitmap.width, bitmap.height, 400)
    return detectPage(small, w, h)
}

/** Cuts the page out of [source], lays it flat, cleans it up and turns it. */
fun renderPage(source: Bitmap, setup: PageSetup, long: Int): Bitmap {
    val q = setup.quad.map { Pt(it.x * source.width, it.y * source.height) }
    fun side(a: Int, b: Int) = hypot(q[a].x - q[b].x, q[a].y - q[b].y)
    val auto = pageShape(setup.quad, source.width, source.height)
    fun fitted(shortByLong: Float) = if (auto > 1f) 1f / shortByLong else shortByLong
    val ratio = when (setup.shape) {
        ScanShape.AUTO -> auto
        ScanShape.A4 -> fitted(210f / 297f)
        ScanShape.LETTER -> fitted(8.5f / 11f)
        ScanShape.CARD -> fitted(53.98f / 85.6f)
        ScanShape.SQUARE -> 1f
    }.coerceIn(.1f, 10f)
    // never much bigger than the page is in the photo
    val biggest = max(max(side(0, 1), side(3, 2)), max(side(0, 3), side(1, 2)))
    val size = min(long.toFloat(), max(32f, biggest))
    val w = max(16, (if (ratio >= 1) size else size * ratio).roundToInt())
    val h = max(16, (if (ratio >= 1) size / ratio else size).roundToInt())

    val flat = createBitmap(w, h)
    val matrix = Matrix()
    val from = floatArrayOf(q[0].x, q[0].y, q[1].x, q[1].y, q[2].x, q[2].y, q[3].x, q[3].y)
    val to = floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat())
    matrix.setPolyToPoly(from, 0, to, 0, 4)
    Canvas(flat).apply {
        drawColor(android.graphics.Color.WHITE)
        drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }
    val pixels = pixelsOf(flat)
    enhancePage(pixels, w, h, setup.look, setup.strength, setup.brightness, setup.contrast, setup.sharpen)
    flat.setPixels(pixels, 0, w, 0, 0, w, h)
    if (setup.rotation % 4 == 0) return flat
    val turn = Matrix().apply { postRotate(90f * (setup.rotation % 4)) }
    return Bitmap.createBitmap(flat, 0, 0, w, h, turn, true)
}

private fun jpegBytes(bitmap: Bitmap, quality: Int): ByteArray =
    ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

/** Creates a new file through MediaStore and fills it. Removes it again if anything fails. */
private fun writeNew(
    context: Context, collection: Uri, name: String, mime: String, folder: String, fill: (OutputStream) -> Unit
): Uri? {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, mime)
        put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    var target: Uri? = null
    return try {
        target = resolver.insert(collection, values) ?: return null
        resolver.openOutputStream(target)!!.use(fill)
        resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        target
    } catch (t: Throwable) {   // also out of memory
        target?.let { runCatching { resolver.delete(it, null, null) } }
        null
    }
}

class ScanOutput(val name: String, val asPdf: Boolean, val paper: PaperSize, val highQuality: Boolean)

/**
 * Saves the pages as one PDF in Documents/Gallerix, or as JPG pictures in Pictures/Gallerix.
 * Returns the new files, or null if it failed (nothing half-saved is left behind).
 */
fun saveScan(context: Context, pages: List<Pair<Uri, PageSetup>>, output: ScanOutput, onPage: (Int) -> Unit): List<Uri>? {
    val long = if (output.highQuality) 2480 else 1754
    val quality = if (output.highQuality) 92 else 80

    fun render(index: Int): Bitmap {
        onPage(index + 1)
        val (uri, setup) = pages[index]
        // the photo is read larger than the page, because the page only fills part of it
        val source = loadPhoto(context, uri, (long * 3) / 2) ?: error("Cannot read page ${index + 1}")
        return renderPage(source, setup, long)
    }

    if (output.asPdf) {
        val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val saved = writeNew(context, files, "${output.name}.pdf", "application/pdf", "Documents/Gallerix") { stream ->
            val pdf = PdfWriter(stream.buffered())
            for (i in pages.indices) {
                val page = render(i)
                val (w, h) = when (output.paper) {
                    PaperSize.A4 -> 595f to 842f
                    PaperSize.LETTER -> 612f to 792f
                    PaperSize.FIT -> (842f / max(page.width, page.height)).let { page.width * it to page.height * it }
                }
                // a wide page goes on a sheet held sideways
                val sideways = output.paper != PaperSize.FIT && page.width > page.height
                pdf.addPage(jpegBytes(page, quality), page.width, page.height, if (sideways) h else w, if (sideways) w else h)
            }
            pdf.finish()
        }
        return saved?.let { listOf(it) }
    }

    val done = ArrayList<Uri>()
    for (i in pages.indices) {
        val name = if (pages.size == 1) "${output.name}.jpg" else "${output.name}-${i + 1}.jpg"
        val saved = runCatching {
            val page = render(i)
            writeNew(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, name, "image/jpeg", "Pictures/Gallerix") {
                page.compress(Bitmap.CompressFormat.JPEG, quality, it)
            }
        }.getOrNull()
        if (saved == null) {
            done.forEach { runCatching { context.contentResolver.delete(it, null, null) } }
            return null
        }
        done.add(saved)
    }
    return done
}