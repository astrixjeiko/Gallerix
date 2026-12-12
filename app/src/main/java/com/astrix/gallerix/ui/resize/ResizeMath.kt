package com.astrix.gallerix.ui.resize

import com.astrix.gallerix.ui.resize.ResizeMath.MAX_PIXELS
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Sizes, scale steps and video quality maths for Upscale and Resize. Plain Kotlin, easy to test. */
object ResizeMath {

    /** The largest picture it will make, in pixels (40 million = 40 MP). Bigger could run out of memory. */
    const val MAX_PIXELS = 40_000_000L

    class Size(val width: Int, val height: Int) {
        val pixels: Long get() = width.toLong() * height
        override fun toString() = "$width x $height"
    }

    /** The source picture times [factor], never above [MAX_PIXELS] and never below 1 pixel. */
    fun scaled(srcW: Int, srcH: Int, factor: Double): Size {
        var f = factor.coerceAtLeast(0.0001)
        val wanted = srcW.toDouble() * f * srcH.toDouble() * f
        if (wanted > MAX_PIXELS) {
            // too big: shrink it to just under the limit (rounding down, so it can never go over)
            f *= sqrt(MAX_PIXELS / wanted)
            return Size(max(1, (srcW * f).toInt()), max(1, (srcH * f).toInt()))
        }
        return Size(max(1, (srcW * f).roundToInt()), max(1, (srcH * f).roundToInt()))
    }

    /** The source picture sized so that its longer side is [longSide] pixels (limited by [MAX_PIXELS]). */
    fun fitLongSide(srcW: Int, srcH: Int, longSide: Int): Size =
        scaled(srcW, srcH, longSide.toDouble() / max(srcW, srcH))

    /** The scale factor that [size] is of the source (by width). */
    fun factorOf(srcW: Int, size: Size): Double = size.width.toDouble() / srcW

    /** "12.0 MP" */
    fun megapixels(size: Size): String = String.format(java.util.Locale.US, "%.1f MP", size.pixels / 1_000_000.0)

    /** Handy enlarging / shrinking steps. */
    val scaleSteps = listOf(0.25, 0.5, 0.75, 1.0, 1.5, 2.0, 3.0, 4.0)

    const val MIN_FACTOR = 0.25
    const val MAX_FACTOR = 4.0

    /** The slider runs on a log scale, so 50% and 200% are the same distance from 100%. [position] is 0 to 1. */
    fun factorAt(position: Float): Double = MIN_FACTOR * (MAX_FACTOR / MIN_FACTOR).pow(
        position.coerceIn(
            0f,
            1f
        ).toDouble()
    )

    fun positionOf(factor: Double): Float =
        (kotlin.math.ln(factor.coerceIn(MIN_FACTOR, MAX_FACTOR) / MIN_FACTOR) / kotlin.math.ln(MAX_FACTOR / MIN_FACTOR)).toFloat()

    /** The handy step that [factor] is within [tolerance] (relative, 0.03 = 3 percent) of, or null. */
    fun snapFactor(factor: Double, tolerance: Double = 0.03): Double? =
        scaleSteps.firstOrNull { kotlin.math.abs(factor - it) / it <= tolerance }

    /** "50%", "100%", "2x" */
    fun scaleLabel(factor: Double): String = when {
        factor >= 1.995 && kotlin.math.abs(factor - factor.roundToInt()) < 0.005 -> "${factor.roundToInt()}x"
        else -> "${(factor * 100).roundToInt()}%"
    }

    /** The sharpening amounts offered. */
    class Sharpness(val label: String, val amount: Float)

    val sharpness = listOf(
        Sharpness("Off", 0f),
        Sharpness("Soft", 0.4f),
        Sharpness("Medium", 0.8f),
        Sharpness("Strong", 1.3f)
    )

    // ------------------------------------------------------------------ video

    /** A target size for video, named after its shorter side: 720p, 1080p ... 0 means "keep the original size". */
    class VideoResolution(val label: String, val shortSide: Int)

    val videoResolutions = listOf(
        VideoResolution("Original", 0),
        VideoResolution("480p", 480),
        VideoResolution("720p HD", 720),
        VideoResolution("1080p Full HD", 1080),
        VideoResolution("1440p 2K", 1440),
        VideoResolution("2160p 4K", 2160)
    )

    /**
     * The size of a video of [srcW] x [srcH] (as it is watched, the right way up) whose shorter side is [shortSide].
     * Both numbers are even, because video needs that. [shortSide] 0 keeps the size.
     */
    fun videoSize(srcW: Int, srcH: Int, shortSide: Int): Size {
        val scale = if (shortSide <= 0) 1.0 else shortSide.toDouble() / min(srcW, srcH)
        return Size(even((srcW * scale).roundToInt()), even((srcH * scale).roundToInt()))
    }

    private fun even(v: Int): Int = max(2, v - v % 2)

    /** True when the target makes the video bigger than it is now. */
    fun isVideoUpscale(srcW: Int, srcH: Int, shortSide: Int): Boolean = shortSide > 0 && shortSide > min(srcW, srcH)

    /** How much video detail to keep. [bitsPerPixel] is spent on each pixel of each frame. */
    enum class VideoQuality(val label: String, val bitsPerPixel: Double) {
        SMALL("Small file", 0.04),
        BALANCED("Balanced", 0.07),
        HIGH("High", 0.11),
        BEST("Best", 0.16)
    }

    /** Bits per second for a video of this size and speed. */
    fun videoBitrate(width: Int, height: Int, fps: Float, quality: VideoQuality): Int {
        val bits = width.toDouble() * height * fps.coerceIn(10f, 120f) * quality.bitsPerPixel
        return bits.coerceIn(300_000.0, 80_000_000.0).roundToInt()
    }

    /** About how many bytes the finished video takes: the picture plus 128 kbit/s of sound. */
    fun estimatedVideoBytes(videoBitrate: Int, durationMs: Long, audioBitrate: Int = 128_000): Long =
        ((videoBitrate + audioBitrate).toDouble() * durationMs / 1000.0 / 8.0).toLong()

    /** "6.2 Mbps" */
    fun mbps(bitrate: Int): String = String.format(java.util.Locale.US, "%.1f Mbps", bitrate / 1_000_000.0)
}
