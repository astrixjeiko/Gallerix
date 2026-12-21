package com.astrix.gallerix.ui.reverse

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.ImageFormat
import android.media.AudioFormat
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Reverse Video.
 *
 * A video cannot be decoded backwards, because every picture is built on the ones before it. So the video is cut at its
 * "key pictures" into short groups (a group is usually one or two seconds). The groups are taken from the last to the
 * first. Each group is decoded forwards into memory, then its pictures are handed to the encoder from the last to the
 * first. If a group is too long to hold in memory it is decoded again in pieces. The sound is decoded to a file, read from
 * its end, and encoded again. At the end the picture and the sound are put in one file.
 */

/** What happens to the sound. */
internal enum class ReverseSound { FOLLOW, ORIGINAL, OFF }

/** How much of the original quality to keep. The numbers scale the bitrate of the original video. */
internal enum class ReverseQuality(val label: String, val scale: Double) {
    HIGH("High", 1.0),
    BALANCED("Balanced", 0.75),
    SMALL("Small", 0.5)
}

/**
 * [startUs]..[endUs] is the part to use (microseconds). [boomerang] plays it forwards and then backwards.
 * [speed] is 0.5, 1 or 2. The sound is only kept at speed 1.
 */
internal class ReverseOptions(
    val startUs: Long,
    val endUs: Long,
    val boomerang: Boolean,
    val speed: Float,
    val sound: ReverseSound,
    val quality: ReverseQuality
)

/** What the video is like: shown on the screen and used to guess the size of the result. */
internal class ReverseSource(
    val width: Int,            // as it looks when played upright
    val height: Int,
    val rotation: Int,
    val fps: Float,
    val durationMs: Long,
    val mime: String,
    val videoBitrate: Int,
    val hasAudio: Boolean,
    val hdr: Boolean
)

/** [uri] is the new video, or null when it failed. [message] says why it failed, or adds a note to a success. */
internal class ReverseResult(val uri: Uri?, val message: String?)

/** Something went wrong that the person can be told about in plain words. */
private class ReverseFailure(message: String) : Exception(message)

// ------------------------------------------------------------------ looking at the video

/** Reads what the video is like, or null when it cannot be read. [sizeBytes] helps to guess the bitrate. */
internal fun probeReverse(context: Context, uri: Uri, sizeBytes: Long): ReverseSource? {
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(context, uri, null)
        var video: MediaFormat? = null
        var hasAudio = false
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("video/") && video == null) video = format
            if (mime.startsWith("audio/")) hasAudio = true
        }
        val format = video ?: return null
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
        var w = format.getInteger(MediaFormat.KEY_WIDTH)
        var h = format.getInteger(MediaFormat.KEY_HEIGHT)
        val rotation = if (format.containsKey(MediaFormat.KEY_ROTATION)) format.getInteger(MediaFormat.KEY_ROTATION) else readRotation(context, uri)
        if (rotation == 90 || rotation == 270) { val t = w; w = h; h = t }
        var duration = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1000L else 0L
        if (duration <= 0L) duration = readDurationMs(context, uri)
        if (duration <= 0L) return null
        val fps = frameRateOf(format)
        val bitrate = when {
            format.containsKey(MediaFormat.KEY_BIT_RATE) && format.getInteger(MediaFormat.KEY_BIT_RATE) > 0 -> format.getInteger(MediaFormat.KEY_BIT_RATE)
            sizeBytes > 0 -> (sizeBytes * 8.0 * 1000.0 / duration - 128_000.0).toLong().coerceIn(1_000_000L, 200_000_000L).toInt()
            else -> 8_000_000
        }
        val transfer = if (format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) format.getInteger(MediaFormat.KEY_COLOR_TRANSFER) else 0
        // 6 = PQ and 7 = HLG: the two kinds of HDR
        ReverseSource(w, h, rotation, fps, duration, mime, bitrate, hasAudio, transfer == 6 || transfer == 7)
    } catch (_: Exception) {
        null
    } finally {
        extractor.release()
    }
}

private fun frameRateOf(format: MediaFormat): Float {
    if (!format.containsKey(MediaFormat.KEY_FRAME_RATE)) return 30f
    val rate = try {
        format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
    } catch (_: Exception) {
        try { format.getFloat(MediaFormat.KEY_FRAME_RATE) } catch (_: Exception) { 30f }
    }
    return rate.coerceIn(1f, 240f)
}

private fun readRotation(context: Context, uri: Uri): Int {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(context, uri)
        r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
    } catch (_: Exception) {
        0
    } finally {
        r.release()
    }
}

private fun readDurationMs(context: Context, uri: Uri): Long {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(context, uri)
        r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } catch (_: Exception) {
        0L
    } finally {
        r.release()
    }
}

/** The bitrate the new video is made with. */
internal fun reverseBitrate(source: ReverseSource, quality: ReverseQuality, speed: Float, encoderIsHevc: Boolean): Int {
    var rate = source.videoBitrate * quality.scale
    if (encoderIsHevc && source.mime != "video/hevc") rate *= 0.75   // HEVC needs fewer bits for the same look
    val fps = (source.fps * speed).coerceIn(1f, 120f)
    val floor = source.width.toDouble() * source.height * fps * 0.05   // never so low that it looks blocky
    return max(rate, min(floor, source.videoBitrate.toDouble())).coerceIn(500_000.0, 120_000_000.0).toInt()
}

/** A guess of the size of the new video, for the screen. */
internal fun estimateReverseBytes(source: ReverseSource, o: ReverseOptions): Long {
    val partMs = (min(o.endUs, source.durationMs * 1000L) - max(0L, o.startUs)).coerceAtLeast(0L) / 1000L
    val seconds = partMs / 1000.0 / o.speed * (if (o.boomerang) 2 else 1)
    val bitrate = reverseBitrate(source, o.quality, o.speed, source.mime == "video/hevc")
    val sound = if (source.hasAudio && o.sound != ReverseSound.OFF && o.speed == 1f) 128_000 else 0
    return ((bitrate + sound) * seconds / 8.0).toLong()
}

// ------------------------------------------------------------------ planning (plain arithmetic, no Android)

/** One group of pictures: decoding starts at the key picture at [seekPts]; [pts] are the pictures to use, oldest first. */
internal class Gop(val seekPts: Long, val pts: LongArray)

/**
 * Cuts the list of samples at the key pictures. Only pictures inside startUs until endUs are kept.
 * [samplePts] and [sampleSync] are in the order the samples are stored in the file.
 */
internal fun planGops(samplePts: LongArray, sampleSync: BooleanArray, count: Int, startUs: Long, endUs: Long): List<Gop> {
    val starts = ArrayList<Int>()
    for (i in 0 until count) if (sampleSync[i]) starts.add(i)
    if (starts.isEmpty() || starts[0] != 0) starts.add(0, 0)
    val gops = ArrayList<Gop>()
    for (g in starts.indices) {
        val from = starts[g]
        val to = if (g + 1 < starts.size) starts[g + 1] else count
        val seek = samplePts[from]
        val keep = ArrayList<Long>()
        for (i in from until to) {
            val p = samplePts[i]
            // pictures shown before the key picture belong to the group before it
            if (p >= seek && p >= startUs && p < endUs) keep.add(p)
        }
        if (keep.isEmpty()) continue
        val sorted = keep.toLongArray()
        sorted.sort()
        gops.add(Gop(seek, sorted))
    }
    return gops
}

/** [lo, hi) pieces of a group of [n] pictures, last piece first, each piece at most [m] pictures. */
internal fun reversePieces(n: Int, m: Int): List<IntRange> {
    val pieces = ArrayList<IntRange>()
    var hi = n
    while (hi > 0) {
        val lo = max(0, hi - m)
        pieces.add(lo until hi)
        hi = lo
    }
    return pieces
}

// ------------------------------------------------------------------ the whole job

/**
 * Makes a NEW video in Movies/Gallerix. The original is never touched. Cancelling the coroutine stops the work and
 * removes every temporary file. [onProgress] says what is happening and how far along it is (0 to 1).
 */
internal suspend fun reverseVideo(
    context: Context,
    source: Uri,
    sourceInfo: ReverseSource,
    o: ReverseOptions,
    onProgress: (String, Float) -> Unit
): ReverseResult = withContext(Dispatchers.IO) {
    val ctx = currentCoroutineContext()
    val cancel = { ctx.ensureActive() }
    val temps = ArrayList<File>()
    try {
        doReverse(context, source, sourceInfo, o, onProgress, cancel, temps)
    } catch (e: CancellationException) {
        throw e
    } catch (e: ReverseFailure) {
        ReverseResult(null, e.message)
    } catch (_: OutOfMemoryError) {
        ReverseResult(null, "The phone ran out of memory. Try a shorter part of the video.")
    } catch (_: Exception) {
        ReverseResult(null, "This video could not be reversed.")
    } finally {
        temps.forEach { it.delete() }
    }
}

private class Scan(
    val videoIndex: Int,
    val audioIndex: Int,
    val format: MediaFormat,
    val mime: String,
    val samplePts: LongArray,
    val sampleSync: BooleanArray,
    val count: Int
)

private fun scanVideo(context: Context, uri: Uri, cancel: () -> Unit): Scan {
    val ex = MediaExtractor()
    try {
        ex.setDataSource(context, uri, null)
        var video = -1
        var audio = -1
        for (i in 0 until ex.trackCount) {
            val mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("video/") && video < 0) video = i
            if (mime.startsWith("audio/") && audio < 0) audio = i
        }
        if (video < 0) throw ReverseFailure("This file has no video.")
        val format = ex.getTrackFormat(video)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: throw ReverseFailure("This video format is not supported.")
        ex.selectTrack(video)
        var pts = LongArray(8192)
        var sync = BooleanArray(8192)
        var n = 0
        while (true) {
            val t = ex.sampleTime
            if (t < 0) break
            if (n == pts.size) {
                pts = pts.copyOf(n * 2)
                sync = sync.copyOf(n * 2)
            }
            pts[n] = t
            sync[n] = (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
            n++
            ex.advance()
            if (n % 2048 == 0) cancel()
        }
        if (n == 0) throw ReverseFailure("This video has no pictures.")
        return Scan(video, audio, format, mime, pts, sync, n)
    } finally {
        ex.release()
    }
}

@SuppressLint("UsableSpace")
private fun doReverse(
    context: Context,
    uri: Uri,
    info: ReverseSource,
    o: ReverseOptions,
    onProgress: (String, Float) -> Unit,
    cancel: () -> Unit,
    temps: MutableList<File>
): ReverseResult {
    onProgress("Reading the video", 0f)
    val scan = scanVideo(context, uri, cancel)
    val gops = planGops(scan.samplePts, scan.sampleSync, scan.count, max(0L, o.startUs), o.endUs)
    if (gops.isEmpty()) throw ReverseFailure("There is nothing to reverse in the chosen part.")
    val frames = gops.sumOf { it.pts.size }
    if (o.boomerang && frames < 2) throw ReverseFailure("The chosen part is too short.")

    val firstPts = gops.first().pts.first()
    val lastPts = gops.last().pts.last()
    val format = scan.format
    val w = format.getInteger(MediaFormat.KEY_WIDTH) and 1.inv()
    val h = format.getInteger(MediaFormat.KEY_HEIGHT) and 1.inv()
    if (w < 16 || h < 16) throw ReverseFailure("This video is too small.")
    val frameBytes = w * h * 3 / 2

    // Pictures per second of the real file, and how long one picture lasts
    val spanUs = lastPts - firstPts
    val fps = if (frames > 1 && spanUs > 0) ((frames - 1) * 1_000_000.0 / spanUs).toFloat().coerceIn(1f, 240f) else info.fps
    val frameDurUs = if (frames > 1 && spanUs > 0) spanUs / (frames - 1) else (1_000_000f / fps).toLong()
    val speed = o.speed
    val outFps = (fps * speed).roundToInt().coerceIn(1, 120)

    // Room on the disk: the new video, the temporary copy and the sound
    val needed = estimateReverseBytes(info, o) * 3 + 20_000_000L
    if (context.cacheDir.usableSpace < needed) throw ReverseFailure("There is not enough free space on the phone for this.")

    val stamp = System.currentTimeMillis()
    val videoTmp = File(context.cacheDir, "gallerix_rev_v_$stamp.mp4").also { temps.add(it) }
    val audioTmp = File(context.cacheDir, "gallerix_rev_a_$stamp.m4a").also { temps.add(it) }
    val pcmTmp = File(context.cacheDir, "gallerix_rev_p_$stamp.pcm").also { temps.add(it) }
    val finalTmp = File(context.cacheDir, "gallerix_rev_f_$stamp.mp4").also { temps.add(it) }

    // ---------------- the picture ----------------
    val encoderMimes = if (scan.mime == "video/hevc") listOf("video/hevc", "video/avc") else listOf("video/avc", "video/hevc")
    // The bitrate depends on which encoder starts, so it is worked out when the first picture is written
    val writer = VideoWriter(videoTmp, w, h, outFps, info.rotation, encoderMimes, cancel) { hevc ->
        reverseBitrate(info, o.quality, speed, hevc)
    }
    val extractor = MediaExtractor()
    var decoder: MediaCodec? = null
    try {
        extractor.setDataSource(context, uri, null)
        extractor.selectTrack(scan.videoIndex)
        val dec = openDecoder(scan)
        decoder = dec

        val total = frames * (if (o.boomerang) 2 else 1)
        var emitted = 0
        fun reportPicture() {
            if (emitted % 4 == 0) onProgress("Reversing the picture", 0.02f + 0.80f * emitted / total)
        }

        // Pieces of a group that fit in about 96 MB
        val piece = ((96L shl 20) / frameBytes).toInt().coerceIn(4, 120)
        val scratch = ByteArray(frameBytes)
        val store = FrameStore(piece, frameBytes)

        // where each picture goes on the new timeline
        val revBase = if (o.boomerang) ((spanUs + frameDurUs) / speed.toDouble()).toLong() else 0L
        fun forwardTime(p: Long) = ((p - firstPts) / speed.toDouble()).toLong()
        fun reverseTime(p: Long) = revBase + ((lastPts - p) / speed.toDouble()).toLong()

        if (o.boomerang) {
            // forwards first: each picture goes straight to the encoder, in the order it comes out of the decoder
            for (gop in gops) {
                cancel()
                decodePass(extractor, dec, gop.seekPts, gop.pts.first(), gop.pts.last(), w, h, cancel) { pts, image ->
                    copyToI420(image, scratch, w, h)
                    writer.write(scratch, forwardTime(pts))
                    emitted++
                    reportPicture()
                }
            }
        }

        // then backwards: the last group first, and inside it the last pictures first
        for (gi in gops.indices.reversed()) {
            val gop = gops[gi]
            for (range in reversePieces(gop.pts.size, piece)) {
                cancel()
                val from = gop.pts[range.first]
                val to = gop.pts[range.last]
                store.clear()
                decodePass(extractor, dec, gop.seekPts, from, to, w, h, cancel) { pts, image ->
                    val slot = store.slot()
                    if (slot != null) {
                        copyToI420(image, slot, w, h)
                        store.commit(pts)
                    }
                }
                val order = (0 until store.count).sortedByDescending { store.pts[it] }
                for (i in order) {
                    // in a boomerang the last picture was already shown at the end of the forwards part
                    if (!(o.boomerang && store.pts[i] == lastPts)) {
                        writer.write(store.data[i]!!, reverseTime(store.pts[i]))
                    }
                    emitted++
                    reportPicture()
                }
            }
        }
        onProgress("Finishing the picture", 0.82f)
        writer.finish()
    } finally {
        try { decoder?.stop() } catch (_: Exception) { }
        try { decoder?.release() } catch (_: Exception) { }
        extractor.release()
        writer.release()
    }

    // ---------------- the sound ----------------
    var note: String? = null
    var withSound = false
    val wantSound = info.hasAudio && scan.audioIndex >= 0 && o.sound != ReverseSound.OFF && speed == 1f
    if (wantSound) {
        try {
            onProgress("Reversing the sound", 0.84f)
            val pcm = decodeAudioToPcm(context, uri, scan.audioIndex, max(0L, o.startUs), o.endUs, pcmTmp, cancel)
            if (pcm.frames > 0) {
                val parts = when (o.sound) {
                    ReverseSound.FOLLOW -> if (o.boomerang) listOf(false, true) else listOf(true)
                    else -> if (o.boomerang) listOf(false, false) else listOf(false)
                }
                encodeAudio(pcmTmp, pcm, parts, audioTmp, onProgress, cancel)
                withSound = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            note = "Saved without sound, because the sound of this video could not be processed."
        } catch (_: OutOfMemoryError) {
            note = "Saved without sound, because the phone ran out of memory."
        }
    } else if (info.hasAudio && o.sound != ReverseSound.OFF && speed != 1f) {
        note = "The sound was left out, because it only stays at normal speed."
    }

    // ---------------- put it together ----------------
    val finished: File
    if (withSound) {
        onProgress("Putting picture and sound together", 0.95f)
        muxFinal(videoTmp, audioTmp, info.rotation, finalTmp, cancel)
        finished = finalTmp
    } else {
        finished = videoTmp
    }
    onProgress("Saving", 0.98f)
    val saved = saveToMovies(context, finished) ?: throw ReverseFailure("The new video could not be saved.")
    onProgress("Done", 1f)
    return ReverseResult(saved, note)
}

// ------------------------------------------------------------------ decoding

private fun openDecoder(scan: Scan): MediaCodec {
    val format = MediaFormat(scan.format)
    // "flexible" means: hand the pictures over as an Image, whatever the phone's own layout is
    format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
    val codec = try {
        MediaCodec.createDecoderByType(scan.mime)
    } catch (_: Exception) {
        throw ReverseFailure("This phone cannot play this kind of video here.")
    }
    try {
        codec.configure(format, null, null, 0)
        codec.start()
    } catch (e: Exception) {
        codec.release()
        throw ReverseFailure("This phone could not start the video decoder.")
    }
    return codec
}

/**
 * Decodes ONE group forwards, from its key picture, and calls [onFrame] for each picture whose time is between
 * [from] and [to]. The Image is only valid inside the call.
 */
private fun decodePass(
    ex: MediaExtractor,
    codec: MediaCodec,
    seekPts: Long,
    from: Long,
    to: Long,
    width: Int,
    height: Int,
    cancel: () -> Unit,
    onFrame: (Long, Image) -> Unit
) {
    ex.seekTo(seekPts, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
    codec.flush()
    val info = MediaCodec.BufferInfo()
    var inputDone = false
    var outputDone = false
    var first = true
    var idle = 0
    while (!outputDone) {
        cancel()
        var moved = false
        if (!inputDone) {
            val ii = codec.dequeueInputBuffer(2_000)
            if (ii >= 0) {
                moved = true
                val t = ex.sampleTime
                // the next key picture starts the next group: stop before it
                val nextGroup = t >= 0 && !first && (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                if (t < 0 || nextGroup) {
                    codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputDone = true
                } else {
                    val size = ex.readSampleData(codec.getInputBuffer(ii)!!, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(ii, 0, size, t, 0)
                        ex.advance()
                        first = false
                    }
                }
            }
        }
        val oi = codec.dequeueOutputBuffer(info, 2_000)
        if (oi >= 0) {
            moved = true
            if (info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                val image = codec.getOutputImage(oi)
                    ?: throw ReverseFailure("This video's picture format is not supported.")
                if (image.format != ImageFormat.YUV_420_888) {
                    throw ReverseFailure("This video uses a colour format that is not supported (it may be HDR).")
                }
                val crop = image.cropRect
                if (crop.width() < width || crop.height() < height) throw ReverseFailure("The video pictures have an unexpected size.")
                if (info.presentationTimeUs in from..to) onFrame(info.presentationTimeUs, image)
            }
            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
            codec.releaseOutputBuffer(oi, false)
        } else if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            moved = true
        }
        if (moved) idle = 0 else if (++idle > 5_000) throw ReverseFailure("The video decoder stopped responding.")
    }
}

/** Copies a decoded picture into one tight block: all of Y, then U, then V (so width x height x 3/2 bytes). */
private fun copyToI420(image: Image, out: ByteArray, w: Int, h: Int) {
    val crop = image.cropRect
    val planes = image.planes
    var pos = 0
    for (p in 0 until 3) {
        val plane = planes[p]
        val buf = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val pw = if (p == 0) w else w / 2
        val ph = if (p == 0) h else h / 2
        val cx = if (p == 0) crop.left else crop.left / 2
        val cy = if (p == 0) crop.top else crop.top / 2
        for (row in 0 until ph) {
            var index = (cy + row) * rowStride + cx * pixelStride
            if (pixelStride == 1) {
                buf.position(index)
                buf.get(out, pos, pw)
                pos += pw
            } else {
                for (col in 0 until pw) {
                    out[pos++] = buf.get(index)
                    index += pixelStride
                }
            }
        }
    }
}

/** The other way: fills the encoder's Image from a block made by [copyToI420]. */
private fun copyFromI420(image: Image, src: ByteArray, w: Int, h: Int) {
    val planes = image.planes
    var pos = 0
    for (p in 0 until 3) {
        val plane = planes[p]
        val buf = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val pw = if (p == 0) w else w / 2
        val ph = if (p == 0) h else h / 2
        for (row in 0 until ph) {
            var index = row * rowStride
            if (pixelStride == 1) {
                buf.position(index)
                buf.put(src, pos, pw)
                pos += pw
            } else {
                for (col in 0 until pw) {
                    buf.put(index, src[pos++])
                    index += pixelStride
                }
            }
        }
    }
}

/** Pictures of one piece of a group, kept in memory. The arrays are made once and used again. */
private class FrameStore(val capacity: Int, private val frameBytes: Int) {
    val data = arrayOfNulls<ByteArray>(capacity)
    val pts = LongArray(capacity)
    var count = 0
        private set

    fun clear() { count = 0 }

    /** A free block to copy a picture into, or null when the store is full. */
    fun slot(): ByteArray? {
        if (count >= capacity) return null
        return data[count] ?: ByteArray(frameBytes).also { data[count] = it }
    }

    fun commit(p: Long) {
        pts[count] = p
        count++
    }
}

// ------------------------------------------------------------------ encoding the picture

private class VideoWriter(
    out: File,
    private val width: Int,
    private val height: Int,
    fps: Int,
    rotation: Int,
    mimes: List<String>,
    private val cancel: () -> Unit,
    bitrateFor: (Boolean) -> Int
) {
    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var track = -1
    private var started = false
    private var lastPts = -1L
    private val info = MediaCodec.BufferInfo()

    init {
        for (mime in mimes) {
            try {
                val c = MediaCodec.createEncoderByType(mime)
                try {
                    val f = MediaFormat.createVideoFormat(mime, width, height)
                    f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                    f.setInteger(MediaFormat.KEY_BIT_RATE, bitrateFor(mime == "video/hevc"))
                    f.setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                    c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    c.start()
                    codec = c
                    break
                } catch (e: Exception) {
                    c.release()
                }
            } catch (_: Exception) {
                // try the next kind
            }
        }
        if (codec == null) throw ReverseFailure("This phone could not start a video encoder for this size.")
        muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also {
            if (rotation == 90 || rotation == 180 || rotation == 270) it.setOrientationHint(rotation)
        }
    }

    fun write(frame: ByteArray, ptsUs: Long) {
        val c = codec!!
        var pts = ptsUs
        if (pts <= lastPts) pts = lastPts + 1   // the encoder needs time to go forwards
        lastPts = pts
        while (true) {
            cancel()
            val index = c.dequeueInputBuffer(5_000)
            if (index >= 0) {
                val image = c.getInputImage(index) ?: throw ReverseFailure("The video encoder did not accept the picture format.")
                copyFromI420(image, frame, width, height)
                c.queueInputBuffer(index, 0, width * height * 3 / 2, pts, 0)
                break
            }
            drain(false)
        }
        drain(false)
    }

    private fun drain(end: Boolean) {
        val c = codec!!
        val m = muxer!!
        var idle = 0
        while (true) {
            cancel()
            val index = c.dequeueOutputBuffer(info, if (end) 10_000 else 0)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!end) return
                    if (++idle > 3_000) throw ReverseFailure("The video encoder stopped responding.")
                }
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    track = m.addTrack(c.outputFormat)
                    m.start()
                    started = true
                }
                index >= 0 -> {
                    idle = 0
                    val buf = c.getOutputBuffer(index)!!
                    if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0
                    if (info.size > 0 && started) {
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        m.writeSampleData(track, buf, info)
                    }
                    c.releaseOutputBuffer(index, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                }
            }
        }
    }

    fun finish() {
        val c = codec!!
        while (true) {
            cancel()
            val index = c.dequeueInputBuffer(5_000)
            if (index >= 0) {
                c.queueInputBuffer(index, 0, 0, lastPts + 1, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                break
            }
            drain(false)
        }
        drain(true)
        if (!started) throw ReverseFailure("No picture was made.")
        muxer!!.stop()
    }

    fun release() {
        try { codec?.stop() } catch (_: Exception) { }
        try { codec?.release() } catch (_: Exception) { }
        try { muxer?.release() } catch (_: Exception) { }
    }
}

// ------------------------------------------------------------------ the sound

private class Pcm(val sampleRate: Int, val channels: Int, val frames: Long)

/** Decodes the sound of the chosen part into a file of plain 16 bit samples. */
private fun decodeAudioToPcm(
    context: Context,
    uri: Uri,
    audioIndex: Int,
    startUs: Long,
    endUs: Long,
    out: File,
    cancel: () -> Unit
): Pcm {
    val ex = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        ex.setDataSource(context, uri, null)
        ex.selectTrack(audioIndex)
        val inFormat = ex.getTrackFormat(audioIndex)
        val mime = inFormat.getString(MediaFormat.KEY_MIME) ?: throw ReverseFailure("The sound format is not supported.")
        var rate = inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        if (channels !in 1..2) throw ReverseFailure("The sound has more than two channels.")
        ex.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val config = MediaFormat(inFormat)
        config.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        val c = MediaCodec.createDecoderByType(mime)
        codec = c
        c.configure(config, null, null, 0)
        c.start()

        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        var frames = 0L
        var idle = 0
        BufferedOutputStream(FileOutputStream(out), 1 shl 16).use { sink ->
            while (!outputDone) {
                cancel()
                var moved = false
                if (!inputDone) {
                    val ii = c.dequeueInputBuffer(2_000)
                    if (ii >= 0) {
                        moved = true
                        val t = ex.sampleTime
                        if (t !in 0..<endUs) {
                            c.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val size = ex.readSampleData(c.getInputBuffer(ii)!!, 0)
                            if (size < 0) {
                                c.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                c.queueInputBuffer(ii, 0, size, t, 0)
                                ex.advance()
                            }
                        }
                    }
                }
                val oi = c.dequeueOutputBuffer(info, 2_000)
                if (oi >= 0) {
                    moved = true
                    if (info.size > 0) {
                        val frameBytes = 2 * channels
                        val total = info.size / frameBytes
                        val bufStart = info.presentationTimeUs
                        // keep only what lies between startUs and endUs
                        var skip = 0
                        if (bufStart < startUs) skip = min(total.toLong(), (startUs - bufStart) * rate / 1_000_000L).toInt()
                        var take = total - skip
                        val bufEnd = bufStart + total * 1_000_000L / rate
                        if (bufEnd > endUs) take -= ((bufEnd - endUs) * rate / 1_000_000L).toInt()
                        take = take.coerceIn(0, total - skip)
                        if (take > 0) {
                            val buf = c.getOutputBuffer(oi)!!
                            val bytes = ByteArray(take * frameBytes)
                            buf.position(info.offset + skip * frameBytes)
                            buf.get(bytes)
                            sink.write(bytes)
                            frames += take
                        }
                    }
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                    c.releaseOutputBuffer(oi, false)
                } else if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    moved = true
                    val f = c.outputFormat
                    if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (channels !in 1..2) throw ReverseFailure("The sound has more than two channels.")
                    if (f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        f.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT
                    ) throw ReverseFailure("The sound format is not supported.")
                }
                if (moved) idle = 0 else if (++idle > 5_000) throw ReverseFailure("The sound decoder stopped responding.")
            }
        }
        return Pcm(rate, channels, frames)
    } finally {
        try { codec?.stop() } catch (_: Exception) { }
        try { codec?.release() } catch (_: Exception) { }
        ex.release()
    }
}

/** Turns the plain samples back into AAC. Each entry of [parts] plays the whole sound once: true = backwards. */
private fun encodeAudio(
    pcmFile: File,
    pcm: Pcm,
    parts: List<Boolean>,
    out: File,
    onProgress: (String, Float) -> Unit,
    cancel: () -> Unit
) {
    val mime = MediaFormat.MIMETYPE_AUDIO_AAC
    val frameBytes = 2 * pcm.channels
    val enc = MediaCodec.createEncoderByType(mime)
    var muxer: MediaMuxer? = null
    try {
        val f = MediaFormat.createAudioFormat(mime, pcm.sampleRate, pcm.channels)
        f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        f.setInteger(MediaFormat.KEY_BIT_RATE, if (pcm.channels == 1) 96_000 else 128_000)
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1 shl 16)
        enc.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        enc.start()
        val m = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        muxer = m
        var track = -1
        var started = false
        val info = MediaCodec.BufferInfo()

        fun drain(end: Boolean) {
            var idle = 0
            while (true) {
                cancel()
                val index = enc.dequeueOutputBuffer(info, if (end) 10_000 else 0)
                when {
                    index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!end) return
                        if (++idle > 3_000) throw ReverseFailure("The sound encoder stopped responding.")
                    }
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = m.addTrack(enc.outputFormat)
                        m.start()
                        started = true
                    }
                    index >= 0 -> {
                        idle = 0
                        val buf = enc.getOutputBuffer(index)!!
                        if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0
                        if (info.size > 0 && started) {
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            m.writeSampleData(track, buf, info)
                        }
                        enc.releaseOutputBuffer(index, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                    }
                }
            }
        }

        var written = 0L
        fun feed(bytes: ByteArray, length: Int) {
            var offset = 0
            while (offset < length) {
                cancel()
                val ii = enc.dequeueInputBuffer(5_000)
                if (ii < 0) {
                    drain(false)
                    continue
                }
                val b = enc.getInputBuffer(ii)!!
                b.clear()
                val n = min(b.capacity() / frameBytes * frameBytes, length - offset)
                b.put(bytes, offset, n)
                enc.queueInputBuffer(ii, 0, n, written * 1_000_000L / pcm.sampleRate, 0)
                written += n / frameBytes
                offset += n
                drain(false)
            }
        }

        RandomAccessFile(pcmFile, "r").use { raf ->
            val block = 4096 * frameBytes
            val buf = ByteArray(block)
            val totalBytes = pcm.frames * frameBytes
            for ((partIndex, backwards) in parts.withIndex()) {
                if (!backwards) {
                    var pos = 0L
                    raf.seek(0)
                    while (pos < totalBytes) {
                        val n = min(block.toLong(), totalBytes - pos).toInt()
                        raf.readFully(buf, 0, n)
                        feed(buf, n)
                        pos += n
                    }
                } else {
                    var end = totalBytes
                    while (end > 0) {
                        val n = min(block.toLong(), end).toInt()
                        raf.seek(end - n)
                        raf.readFully(buf, 0, n)
                        reverseFrames(buf, n, frameBytes)
                        feed(buf, n)
                        end -= n
                    }
                }
                onProgress("Reversing the sound", 0.84f + 0.10f * (partIndex + 1) / parts.size)
            }
        }
        // end of stream
        while (true) {
            cancel()
            val ii = enc.dequeueInputBuffer(5_000)
            if (ii >= 0) {
                enc.queueInputBuffer(ii, 0, 0, written * 1_000_000L / pcm.sampleRate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                break
            }
            drain(false)
        }
        drain(true)
        if (!started) throw ReverseFailure("No sound was made.")
        m.stop()
    } finally {
        try { enc.stop() } catch (_: Exception) { }
        try { enc.release() } catch (_: Exception) { }
        try { muxer?.release() } catch (_: Exception) { }
    }
}

/** Reverses the order of the sound samples (a sample is [frameBytes] long: one value for each channel). */
internal fun reverseFrames(buf: ByteArray, bytes: Int, frameBytes: Int) {
    var i = 0
    var j = bytes - frameBytes
    val tmp = ByteArray(frameBytes)
    while (i < j) {
        System.arraycopy(buf, i, tmp, 0, frameBytes)
        System.arraycopy(buf, j, buf, i, frameBytes)
        System.arraycopy(tmp, 0, buf, j, frameBytes)
        i += frameBytes
        j -= frameBytes
    }
}

// ------------------------------------------------------------------ the finished file

private fun firstTrack(ex: MediaExtractor, prefix: String): Int {
    for (i in 0 until ex.trackCount) {
        if ((ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: "").startsWith(prefix)) return i
    }
    throw ReverseFailure("A part of the new video is missing.")
}

/** Puts the new picture and the new sound in one file, without encoding anything again. */
private fun muxFinal(video: File, audio: File, rotation: Int, out: File, cancel: () -> Unit) {
    val vx = MediaExtractor()
    val ax = MediaExtractor()
    var muxer: MediaMuxer? = null
    try {
        vx.setDataSource(video.absolutePath)
        ax.setDataSource(audio.absolutePath)
        val vi = firstTrack(vx, "video/")
        val ai = firstTrack(ax, "audio/")
        vx.selectTrack(vi)
        ax.selectTrack(ai)
        val m = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        muxer = m
        if (rotation == 90 || rotation == 180 || rotation == 270) m.setOrientationHint(rotation)
        val videoTrack = m.addTrack(vx.getTrackFormat(vi))
        val audioTrack = m.addTrack(ax.getTrackFormat(ai))
        m.start()
        val buffer = ByteBuffer.allocate(8 shl 20)
        val info = MediaCodec.BufferInfo()
        fun copy(ex: MediaExtractor, track: Int) {
            buffer.clear()
            val size = ex.readSampleData(buffer, 0)
            if (size >= 0) {
                info.offset = 0
                info.size = size
                info.presentationTimeUs = ex.sampleTime
                info.flags = if ((ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                m.writeSampleData(track, buffer, info)
            }
            ex.advance()
        }
        var count = 0
        while (true) {
            if (++count % 256 == 0) cancel()
            val vt = vx.sampleTime
            val at = ax.sampleTime
            if (vt < 0 && at < 0) break
            // whichever comes first in time goes first, so the file stays in step
            if (at < 0 || (vt in 0..at)) copy(vx, videoTrack) else copy(ax, audioTrack)
        }
        m.stop()
    } finally {
        try { muxer?.release() } catch (_: Exception) { }
        vx.release()
        ax.release()
    }
}

private fun saveToMovies(context: Context, file: File): Uri? {
    val resolver = context.contentResolver
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "Gallerix_REV_$stamp.mp4")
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