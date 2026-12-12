package com.astrix.gallerix.ui.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.provider.MediaStore
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

enum class ImageFormat(val label: String, val mime: String, val ext: String) {
    JPEG("JPG", "image/jpeg", "jpg"),
    PNG("PNG", "image/png", "png"),
    WEBP("WEBP", "image/webp", "webp")
}

object BitmapOps {

    /** Loads a photo, already rotated correctly, at most about maxSide px. */
    suspend fun load(context: Context, uri: Uri, maxSide: Int = 3072): Bitmap? {
        val request = ImageRequest.Builder(context)
            .data(uri)
            .size(Size(maxSide, maxSide))
            .allowHardware(false)   // editable bitmaps cannot be hardware bitmaps
            .build()
        val result = SingletonImageLoader.get(context).execute(request)
        return (result as? SuccessResult)?.image?.toBitmap()
    }

    fun rotate90(src: Bitmap): Bitmap {
        val m = Matrix().apply { postRotate(90f) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    fun flipHorizontal(src: Bitmap): Bitmap {
        val m = Matrix().apply { postScale(-1f, 1f) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    fun flipVertical(src: Bitmap): Bitmap {
        val m = Matrix().apply { postScale(1f, -1f) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    /** How much to zoom a tilted photo so no empty corners show. */
    fun tiltScale(w: Int, h: Int, degrees: Float): Float {
        val rad = Math.toRadians(abs(degrees).toDouble())
        val aspect = max(w.toFloat() / h, h.toFloat() / w)
        return (cos(rad) + sin(rad) * aspect).toFloat()
    }

    /** Tilts the photo and zooms in just enough to hide the corners. */
    fun straighten(src: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return src
        val w = src.width
        val h = src.height
        val s = tiltScale(w, h, degrees)
        val out = createBitmap(w, h)
        val m = Matrix().apply {
            postRotate(degrees, w / 2f, h / 2f)
            postScale(s, s, w / 2f, h / 2f)
        }
        Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** l, t, r, b are fractions from 0 to 1 of the width and height. */
    fun crop(src: Bitmap, l: Float, t: Float, r: Float, b: Float): Bitmap {
        val x = (l * src.width).toInt().coerceIn(0, src.width - 1)
        val y = (t * src.height).toInt().coerceIn(0, src.height - 1)
        val w = ((r - l) * src.width).toInt().coerceIn(1, src.width - x)
        val h = ((b - t) * src.height).toInt().coerceIn(1, src.height - y)
        return Bitmap.createBitmap(src, x, y, w, h)
    }

    /** Saves a NEW file into Pictures/Gallerix. Returns its Uri, or null if it failed. */
    suspend fun save(
        context: Context,
        bitmap: Bitmap,
        format: ImageFormat,
        quality: Int,
        exifFrom: Uri? = null   // copy camera details from this photo (JPG only)
    ): Uri? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "Gallerix_${System.currentTimeMillis()}.${format.ext}")
            put(MediaStore.MediaColumns.MIME_TYPE, format.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Gallerix")
            put(MediaStore.MediaColumns.IS_PENDING, 1)   // hidden from other apps until finished
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@withContext null
        try {
            // JPG has no transparency, so put transparent areas on white
            val toWrite = if (format == ImageFormat.JPEG && bitmap.hasAlpha()) flattenOnWhite(bitmap) else bitmap
            val compress = when (format) {
                ImageFormat.JPEG -> Bitmap.CompressFormat.JPEG
                ImageFormat.PNG -> Bitmap.CompressFormat.PNG
                ImageFormat.WEBP ->
                    if (quality >= 100) Bitmap.CompressFormat.WEBP_LOSSLESS
                    else Bitmap.CompressFormat.WEBP_LOSSY
            }
            val ok = resolver.openOutputStream(uri)?.use { out ->
                toWrite.compress(compress, quality, out)
            } ?: false
            if (!ok) {
                resolver.delete(uri, null, null)
                return@withContext null
            }
            if (exifFrom != null && format == ImageFormat.JPEG) copyExif(context, exifFrom, uri)
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    // The details worth keeping. Size and rotation are left out: the edited picture has its own.
    @Suppress("DEPRECATION")
    private val EXIF_TAGS = listOf(
        ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_ISO_SPEED_RATINGS,
        ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FLASH, ExifInterface.TAG_WHITE_BALANCE,
        "LensModel",
        ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF
    )

    /** Copies camera details from the original photo into the new JPG. Fails quietly. */
    private fun copyExif(context: Context, from: Uri, to: Uri) {
        try {
            val source = context.contentResolver.openInputStream(from)?.use { ExifInterface(it) } ?: return
            context.contentResolver.openFileDescriptor(to, "rw")?.use { pfd ->
                val target = ExifInterface(pfd.fileDescriptor)
                for (tag in EXIF_TAGS) {
                    source.getAttribute(tag)?.let { target.setAttribute(tag, it) }
                }
                target.saveAttributes()
            }
        } catch (_: Exception) {
            // The picture is saved anyway, just without the extra details
        }
    }

    private fun flattenOnWhite(src: Bitmap): Bitmap {
        val out = createBitmap(src.width, src.height)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(src, 0f, 0f, null)
        return out
    }
}
