package com.astrix.gallerix.ui.gif

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/** The editing decisions for a GIF, with no Android in them so they can be tested. */
object GifOps {

    enum class Direction { FORWARD, REVERSE, BOOMERANG }

    /** One picture of the finished GIF: which original frame to show, and for how long (ms). */
    class Step(val source: Int, val delayMs: Int)

    /** The shortest time a GIF picture can be shown reliably (players treat anything lower as slower). */
    const val MIN_DELAY_MS = 20

    /**
     * The pictures of the finished GIF.
     * Frames [start]..[end] (both included) are kept, played in the chosen [direction] at [speed] times normal speed.
     * Fast speeds can ask for pictures shorter than a player can show, so some pictures are skipped and their
     * time is given to the next one, which keeps the overall speed right.
     * Delays are rounded to 10 ms, the unit of a GIF file.
     */
    fun plan(delays: IntArray, start: Int, end: Int, speed: Double, direction: Direction): List<Step> {
        val s = start.coerceIn(0, delays.size - 1)
        val e = end.coerceIn(s, delays.size - 1)
        val order = ArrayList<Int>()
        when (direction) {
            Direction.FORWARD -> for (i in s..e) order.add(i)
            Direction.REVERSE -> for (i in e downTo s) order.add(i)
            Direction.BOOMERANG -> {
                for (i in s..e) order.add(i)
                for (i in e - 1 downTo s + 1) order.add(i)    // back again, without repeating the two end pictures
            }
        }
        val steps = ArrayList<Step>()
        var pending = 0.0
        for (src in order) {
            pending += delays[src] / speed.coerceAtLeast(0.01)
            if (pending >= MIN_DELAY_MS - 1e-9) {
                steps.add(Step(src, round10(pending)))
                pending = 0.0
            }
        }
        if (pending > 0.0) {
            if (steps.isEmpty()) steps.add(Step(order.last(), max(MIN_DELAY_MS, round10(pending))))
            else {
                val last = steps.removeAt(steps.size - 1)
                steps.add(Step(last.source, last.delayMs + round10(pending)))
            }
        }
        return steps
    }

    private fun round10(ms: Double): Int = max(10, ((ms + 5.0) / 10.0).toInt() * 10)

    fun duration(steps: List<Step>): Int = steps.sumOf { it.delayMs }

    /** Where each frame starts on the timeline (ms); the last entry is the total length. */
    fun starts(delays: IntArray): LongArray {
        val t = LongArray(delays.size + 1)
        for (i in delays.indices) t[i + 1] = t[i] + delays[i]
        return t
    }

    /** The frame showing at time [ms]. */
    fun frameAt(starts: LongArray, ms: Long): Int {
        val last = starts.size - 2
        if (last < 0) return 0
        var lo = 0
        var hi = last
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (starts[mid] <= ms) lo = mid else hi = mid - 1
        }
        return lo
    }

    // ------------------------------------------------------------------ size

    /** The size after turning by [rotation] degrees (0, 90, 180 or 270). */
    fun orientedSize(w: Int, h: Int, rotation: Int): Pair<Int, Int> =
        if (rotation % 180 == 0) w to h else h to w

    /** The size of the finished GIF: turned, cropped (fractions 0 to 1 of the turned picture), then scaled. */
    fun outputSize(
        w: Int, h: Int, rotation: Int,
        cropLeft: Float, cropTop: Float, cropRight: Float, cropBottom: Float,
        scale: Double
    ): Pair<Int, Int> {
        val (ow, oh) = orientedSize(w, h, rotation)
        val cw = ow * (cropRight - cropLeft)
        val ch = oh * (cropBottom - cropTop)
        return max(1, (cw * scale).roundToInt()) to max(1, (ch * scale).roundToInt())
    }

    /** The sizes offered in the Size tool. */
    val scaleSteps = listOf(1.0, 0.75, 0.5, 0.33, 0.25)

    /** A rough guess at the new file size from how the number of pixels and pictures changes. */
    fun estimateBytes(
        originalBytes: Long, originalW: Int, originalH: Int, originalFrames: Int,
        newW: Int, newH: Int, newFrames: Int
    ): Long {
        val before = originalW.toDouble() * originalH * max(1, originalFrames)
        val after = newW.toDouble() * newH * max(1, newFrames)
        return (originalBytes * (after / before)).toLong().coerceAtLeast(1)
    }

    // ------------------------------------------------------------------ speed slider

    const val MIN_SPEED = 0.25
    const val MAX_SPEED = 4.0
    val speedSteps = listOf(0.25, 0.5, 0.75, 1.0, 1.5, 2.0, 3.0, 4.0)

    /** The speed slider is logarithmic, so half speed and double speed sit the same distance from normal. */
    fun speedAt(position: Float): Double = MIN_SPEED * (MAX_SPEED / MIN_SPEED).pow(position.coerceIn(0f, 1f).toDouble())

    fun positionOf(speed: Double): Float =
        (ln(speed.coerceIn(MIN_SPEED, MAX_SPEED) / MIN_SPEED) / ln(MAX_SPEED / MIN_SPEED)).toFloat()

    fun snapSpeed(speed: Double, tolerance: Double = 0.03): Double? =
        speedSteps.firstOrNull { abs(speed - it) / it <= tolerance }

    /** "1x", "0.5x", "2x" */
    fun speedLabel(speed: Double): String {
        val r = (speed * 100).roundToInt() / 100.0
        return if (r == r.toInt().toDouble()) "${r.toInt()}x" else "${r}x"
    }
}
