package com.astrix.gallerix.ui.compress

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.ui.editor.BitmapOps
import com.astrix.gallerix.ui.gif.GifEdits
import com.astrix.gallerix.ui.gif.GifEncodeOptions
import com.astrix.gallerix.ui.gif.GifFiles
import com.astrix.gallerix.ui.gif.GifOps
import com.astrix.gallerix.ui.resize.ImageResize
import com.astrix.gallerix.ui.resize.ResizeMath
import com.astrix.gallerix.ui.video.NormRect
import com.astrix.gallerix.ui.video.VideoInfo
import com.astrix.gallerix.ui.video.exportResized
import com.astrix.gallerix.ui.video.readFrameRate
import com.astrix.gallerix.ui.video.readInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How hard to squeeze. Each level sets the photo quality, the video bitrate and the GIF colours. */
enum class CompressLevel(
    val label: String,
    val photoQuality: Int,       // JPG / WEBP quality
    val videoBitsPerPixel: Double,
    val videoKeep: Double,       // at most this share of the original video bitrate
    val gif: GifEncodeOptions,
    val hint: String
) {
    LIGHT(
        "Light", 88, 0.10, 0.70, GifEncodeOptions(256, dither = true, optimize = true),
        "Looks the same as the original. Usually about a third to a half smaller."
    ),
    BALANCED(
        "Balanced", 78, 0.07, 0.50, GifEncodeOptions(128, dither = true, optimize = true),
        "A good mix. Usually about half to two thirds smaller, with no difference you would notice on a phone."
    ),
    STRONG(
        "Strong", 62, 0.045, 0.30, GifEncodeOptions(64, dither = false, optimize = true),
        "The smallest files. Usually two thirds to four fifths smaller, with some softness up close."
    )
}

/** Used when "Keep original resolution" is off: how small the picture may be. Files that are already smaller stay as they are. */
enum class SizeTier(val label: String, val photoLongSide: Int, val videoShortSide: Int, val gifScale: Double) {
    LARGE("Large", 2560, 1080, 0.75),
    MEDIUM("Medium", 1920, 720, 0.5),
    SMALL("Small", 1280, 480, 0.33);

    val description: String
        get() = "Photos up to $photoLongSide px on the longer side, videos up to ${videoShortSide}p, GIFs at ${(gifScale * 100).roundToInt()}% size."
}

enum class PhotoFormat(val label: String) { AUTO("Auto"), JPG("JPG"), WEBP("WEBP") }

enum class CompressStatus { DONE, ALREADY_SMALL, FAILED }

/** What happened to one file. [outBytes] is the size of the new file (0 when none was made). */
class CompressResult(val status: CompressStatus, val originalBytes: Long, val outBytes: Long = 0L, val outUri: Uri? = null)

/** The choices made on the screen. */
class CompressSettings(
    val level: CompressLevel,
    val keepResolution: Boolean,
    val tier: SizeTier,
    val photoFormat: PhotoFormat,
    val keepExif: Boolean
)

object CompressOps {

    // ------------------------------------------------------------------ photos

    /** A photo squeezed in memory: the bytes and whether they are WEBP. Nothing is saved yet. */
    private class Encoded(val bytes: ByteArray, val webp: Boolean)

    /** The shared part of compressing a photo. Both the real run and the size estimate use it, so they always agree. */
    private suspend fun encodePhoto(
        context: Context,
        item: GalleryItem,
        s: CompressSettings,
        onProgress: (Float) -> Unit
    ): Encoded? {
        val loaded = BitmapOps.load(context, item.uri, 8192) ?: BitmapOps.load(context, item.uri, 4096) ?: return null
        var working = loaded
        try {
            if (!s.keepResolution) {
                val longest = max(loaded.width, loaded.height)
                if (longest > s.tier.photoLongSide) {
                    val size = ResizeMath.fitLongSide(loaded.width, loaded.height, s.tier.photoLongSide)
                    working = ImageResize.resize(loaded, size.width, size.height, ResizeMath.sharpness[1].amount) {
                        onProgress(it * 0.8f)
                    }
                }
            }
            val webp = when (s.photoFormat) {
                PhotoFormat.WEBP -> true
                PhotoFormat.JPG -> false
                PhotoFormat.AUTO -> working.hasAlpha()   // see-through pictures cannot be JPG
            }
            val toWrite = if (!webp && working.hasAlpha()) flattenOnWhite(working) else working
            val bytes = withContext(Dispatchers.Default) {
                val out = ByteArrayOutputStream()
                val ok = toWrite.compress(
                    if (webp) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.JPEG,
                    s.level.photoQuality, out
                )
                if (toWrite !== working) toWrite.recycle()
                if (ok) out.toByteArray() else null
            } ?: return null
            return Encoded(bytes, webp)
        } finally {
            // Only free the resized copy we made. The loaded picture belongs to the image cache, which the
            // preview on this screen also draws from, so recycling it would crash the app.
            if (working !== loaded && !working.isRecycled) working.recycle()
        }
    }

    suspend fun photo(
        context: Context,
        item: GalleryItem,
        s: CompressSettings,
        onProgress: (Float) -> Unit
    ): CompressResult {
        val failed = CompressResult(CompressStatus.FAILED, item.size)
        val enc = encodePhoto(context, item, s, onProgress) ?: return failed
        onProgress(0.9f)

        // Never make a file bigger
        if (item.size > 0 && enc.bytes.size >= item.size * 0.95) {
            return CompressResult(CompressStatus.ALREADY_SMALL, item.size)
        }
        val base = item.displayName.substringBeforeLast('.', item.displayName)
        val ext = if (enc.webp) "webp" else "jpg"
        val uri = withContext(Dispatchers.IO) {
            saveImageBytes(context, enc.bytes, "${base}_compressed.$ext", if (enc.webp) "image/webp" else "image/jpeg",
                exifFrom = if (!enc.webp && s.keepExif) item.uri else null)
        } ?: return failed
        onProgress(1f)
        return CompressResult(CompressStatus.DONE, item.size, enc.bytes.size.toLong(), uri)
    }

    private fun flattenOnWhite(src: Bitmap): Bitmap {
        val out = createBitmap(src.width, src.height)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(src, 0f, 0f, null)
        return out
    }

    private fun saveImageBytes(context: Context, bytes: ByteArray, name: String, mime: String, exifFrom: Uri?): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Gallerix")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            val ok = resolver.openOutputStream(uri)?.use { it.write(bytes); true } ?: false
            if (!ok) {
                resolver.delete(uri, null, null)
                return null
            }
            if (exifFrom != null) copyExif(context, exifFrom, uri)
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    // The camera details worth keeping (size and rotation are left out: the new picture has its own)
    private val ExifTags = listOf(
        ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FLASH, ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF
    )

    private fun copyExif(context: Context, from: Uri, to: Uri) {
        try {
            val source = context.contentResolver.openInputStream(from)?.use { ExifInterface(it) } ?: return
            context.contentResolver.openFileDescriptor(to, "rw")?.use { pfd ->
                val target = ExifInterface(pfd.fileDescriptor)
                for (tag in ExifTags) source.getAttribute(tag)?.let { target.setAttribute(tag, it) }
                target.saveAttributes()
            }
        } catch (_: Exception) {
            // saved anyway, just without the extra details
        }
    }

    // ------------------------------------------------------------------ videos

    /** What a video will be made with: the new height (0 = unchanged) and the video bitrate. */
    private class VideoPlan(val targetHeight: Int, val bitrate: Int)

    private fun planVideo(info: VideoInfo, fps: Float, itemSize: Long, s: CompressSettings): VideoPlan {
        // Resolution: only ever smaller, and 0 means "leave the size as it is"
        val smaller = !s.keepResolution && s.tier.videoShortSide < min(info.width, info.height)
        val size = if (smaller) ResizeMath.videoSize(info.width, info.height, s.tier.videoShortSide) else null
        val targetHeight = size?.height ?: 0
        val w = size?.width ?: info.width
        val h = size?.height ?: info.height

        // The bitrate: by picture size, but never more than a share of what the original uses
        val byPixels = w.toDouble() * h * fps.coerceIn(10f, 120f) * s.level.videoBitsPerPixel
        val seconds = max(1.0, info.durationMs / 1000.0)
        val originalRate = if (itemSize > 0) itemSize * 8.0 / seconds - 128_000.0 else Double.MAX_VALUE
        val cap = if (originalRate == Double.MAX_VALUE) byPixels else max(300_000.0, originalRate * s.level.videoKeep)
        val bitrate = min(byPixels, cap).coerceIn(300_000.0, 80_000_000.0).roundToInt()
        return VideoPlan(targetHeight, bitrate)
    }

    suspend fun video(
        context: Context,
        item: GalleryItem,
        s: CompressSettings,
        onProgress: (Float) -> Unit
    ): CompressResult {
        val failed = CompressResult(CompressStatus.FAILED, item.size)
        val info = withContext(Dispatchers.IO) { readInfo(context, item.uri) } ?: return failed
        val fps = withContext(Dispatchers.IO) { readFrameRate(context, item.uri) }

        val plan = planVideo(info, fps, item.size, s)

        val uri = exportResized(context, item.uri, plan.targetHeight, plan.bitrate, onProgress) ?: return failed
        val out = sizeOf(context, uri)
        if (item.size > 0 && out >= item.size * 0.95) {
            // no gain: do not keep it
            withContext(Dispatchers.IO) { context.contentResolver.delete(uri, null, null) }
            return CompressResult(CompressStatus.ALREADY_SMALL, item.size)
        }
        return CompressResult(CompressStatus.DONE, item.size, out, uri)
    }

    // ------------------------------------------------------------------ GIFs

    suspend fun gif(
        context: Context,
        item: GalleryItem,
        s: CompressSettings,
        onProgress: (Float) -> Unit
    ): CompressResult {
        val failed = CompressResult(CompressStatus.FAILED, item.size)
        val g = withContext(Dispatchers.IO) { GifFiles.load(context, item.uri) } ?: return failed
        try {
            val factor = if (s.keepResolution) 1.0 else s.tier.gifScale
            val edits = GifEdits(
                start = 0, end = g.frames.size - 1, speed = 1.0, direction = GifOps.Direction.FORWARD,
                playOnce = g.loopCount == -1,
                rotation = 0, flipHorizontal = false, flipVertical = false,
                crop = NormRect.Full,
                scale = factor * g.shrink       // a very large GIF is opened smaller to fit in memory
            )
            val uri = GifFiles.export(context, g, edits, s.level.gif, onProgress) ?: return failed
            val out = sizeOf(context, uri)
            if (item.size > 0 && out >= item.size * 0.95) {
                withContext(Dispatchers.IO) { context.contentResolver.delete(uri, null, null) }
                return CompressResult(CompressStatus.ALREADY_SMALL, item.size)
            }
            return CompressResult(CompressStatus.DONE, item.size, out, uri)
        } finally {
            g.recycle()
        }
    }

    // ------------------------------------------------------------------ size estimate

    /** The size now and the size it would roughly be after compressing. */
    class CompressEstimate(val before: Long, val after: Long)

    private inline fun guess(fallback: Long, block: () -> Long): Long = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: OutOfMemoryError) {
        fallback
    } catch (e: Exception) {
        fallback
    }

    /**
     * A guess of the total size after compressing, shown before the person presses Start.
     * Photos: up to 3 of them are really compressed in memory (nothing is saved) and the rest follow the same ratio.
     * Videos: worked out from the bitrate that would be used. GIFs: a rough rule, as their size depends on the picture.
     * A file that would not get smaller is counted at its current size, just as the real run leaves it alone.
     */
    suspend fun estimate(context: Context, files: List<GalleryItem>, s: CompressSettings): CompressEstimate {
        var before = 0L
        var after = 0L

        val photos = files.filter { !it.isVideo && !it.isGif }.sortedBy { it.size }
        if (photos.isNotEmpty()) {
            val sample = if (photos.size <= 3) photos else listOf(photos.first(), photos[photos.size / 2], photos.last())
            val sampleAfter = HashMap<Long, Long>()
            for (p in sample) {
                sampleAfter[p.id] = guess(p.size) {
                    val enc = encodePhoto(context, p, s) { }
                    if (enc == null || (p.size > 0 && enc.bytes.size >= p.size * 0.95)) p.size else enc.bytes.size.toLong()
                }
            }
            val sampleBefore = sample.sumOf { it.size }
            val ratio = if (sampleBefore > 0) sampleAfter.values.sum().toDouble() / sampleBefore else 1.0
            for (p in photos) {
                before += p.size
                after += sampleAfter[p.id] ?: (p.size * ratio).toLong()
            }
        }
        for (v in files.filter { it.isVideo }) {
            before += v.size
            after += guess(v.size) {
                val info = withContext(Dispatchers.IO) { readInfo(context, v.uri) }
                if (info == null) v.size else {
                    val fps = withContext(Dispatchers.IO) { readFrameRate(context, v.uri) }
                    val plan = planVideo(info, fps, v.size, s)
                    val seconds = max(1.0, info.durationMs / 1000.0)
                    val est = ((plan.bitrate + 128_000.0) * seconds / 8.0).toLong()   // video + a typical sound track
                    if (v.size > 0 && est >= v.size * 0.95) v.size else est
                }
            }
        }
        for (g in files.filter { it.isGif }) {
            before += g.size
            val colours = when (s.level) {
                CompressLevel.LIGHT -> 0.80
                CompressLevel.BALANCED -> 0.62
                CompressLevel.STRONG -> 0.45
            }
            val pixels = if (s.keepResolution) 1.0 else s.tier.gifScale * s.tier.gifScale
            val est = (g.size * colours * pixels).toLong()
            after += if (g.size > 0 && est >= g.size * 0.95) g.size else est
        }
        return CompressEstimate(before, after)
    }

    private suspend fun sizeOf(context: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }
}