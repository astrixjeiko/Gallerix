package com.astrix.gallerix.ui.background

import android.annotation.SuppressLint
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min

/*
 * The maths behind the Ratio tool of Remove background. No Android classes in here, so it is easy to test.
 *
 * Everything is measured in "canvas fractions": 0 is the left (or top) edge of the output picture,
 * 1 is the right (or bottom) edge, 0.5 is the middle.
 */
object CanvasMath {

    /** Width of the subject as a fraction of the canvas, at scale 1 (the subject fits inside the canvas). */
    fun fitWidth(srcRatio: Float, ratio: Float): Float = min(1f, srcRatio / ratio)

    /** Height of the subject as a fraction of the canvas, at scale 1. */
    fun fitHeight(srcRatio: Float, ratio: Float): Float = min(1f, ratio / srcRatio)

    /** [delta]: how far to move the subject so it lands on the guide. [guide]: where that guide line is. */
    class Snap(val delta: Float, val guide: Float?)

    /**
     * The subject covers [lo]..[hi] on one axis. If one of its edges or its middle is within [threshold]
     * of an important line, returns how far to move to land exactly on it.
     * Important lines: its middle on the canvas middle or on a third, its start on the start edge,
     * its end on the end edge. The closest one wins, the canvas middle wins a tie.
     */
    fun snapAxis(lo: Float, hi: Float, threshold: Float): Snap {
        val center = (lo + hi) / 2f
        var bestAbs = Float.MAX_VALUE
        var bestDelta = 0f
        var bestGuide: Float? = null
        fun consider(from: Float, to: Float) {
            val d = to - from
            if (abs(d) <= threshold && abs(d) < bestAbs) {
                bestAbs = abs(d)
                bestDelta = d
                bestGuide = to
            }
        }
        consider(center, 0.5f)
        consider(lo, 0f)
        consider(hi, 1f)
        consider(center, 1f / 3f)
        consider(center, 2f / 3f)
        return Snap(bestDelta, bestGuide)
    }

    /** Snaps [scale] to a target when it is within [tolerance] (for example 0.03 = 3 percent) of it. */
    fun snapScale(scale: Float, targets: List<Float>, tolerance: Float): Float? {
        var best: Float? = null
        var bestRel = Float.MAX_VALUE
        for (t in targets) {
            if (t <= 0f) continue
            val rel = abs(scale - t) / t
            if (rel <= tolerance && rel < bestRel) {
                bestRel = rel
                best = t
            }
        }
        return best
    }
}

/** Picture shapes, and the position of a ratio on the drag bar (wide shapes on the right, tall on the left). */
object RatioMath {
    const val MAX_RATIO = 2.2f
    val MIN_RATIO = 1f / MAX_RATIO   // exactly mirrored, so 1:1 sits in the exact middle

    class Preset(val label: String, val value: Float)

    val presets = listOf(
        Preset("1:1", 1f),
        Preset("4:5", 4f / 5f),
        Preset("3:4", 3f / 4f),
        Preset("2:3", 2f / 3f),
        Preset("9:16", 9f / 16f),
        Preset("16:9", 16f / 9f),
        Preset("3:2", 3f / 2f),
        Preset("4:3", 4f / 3f)
    )

    private val lo = ln(MIN_RATIO)
    private val hi = ln(MAX_RATIO)

    /** 0 (tallest) to 1 (widest). The scale is logarithmic so 1:2 and 2:1 sit the same distance from the middle. */
    fun toPosition(ratio: Float): Float = ((ln(ratio) - lo) / (hi - lo)).coerceIn(0f, 1f)

    fun fromPosition(position: Float): Float = exp(lo + position.coerceIn(0f, 1f) * (hi - lo))

    /** The stop closest to [position] if it is within [tolerance] (in bar positions, 0 to 1), otherwise null. */
    fun snapToStop(position: Float, stops: List<Float>, tolerance: Float): Float? {
        var best: Float? = null
        var bestDist = Float.MAX_VALUE
        for (s in stops) {
            val d = abs(toPosition(s) - position)
            if (d <= tolerance && d < bestDist) {
                bestDist = d
                best = s
            }
        }
        return best
    }

    /** "4:5" for a known shape, otherwise something like "1.37 : 1". */
    @SuppressLint("DefaultLocale")
    fun label(ratio: Float, original: Float): String {
        if (abs(ratio - original) < 0.003f) return "Original"
        presets.firstOrNull { abs(it.value - ratio) < 0.003f }?.let { return it.label }
        return if (ratio >= 1f) String.format("%.2f : 1", ratio) else String.format("1 : %.2f", 1f / ratio)
    }
}
