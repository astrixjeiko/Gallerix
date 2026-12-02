package com.astrix.gallerix.ui.components

import kotlin.math.abs
import kotlin.math.roundToInt

/** Colors in Gallerix are plain ARGB Ints (0xAARRGGBB). Alpha 0 means "transparent". */
const val TRANSPARENT_ARGB: Int = 0x00000000

/** Pure color maths, no Android or Compose in here so it is easy to test. */
object ColorMath {

    /** hue 0..360, saturation 0..1, value 0..1, alpha 0..255 -> ARGB. */
    fun hsvToArgb(hue: Float, sat: Float, value: Float, alpha: Int = 255): Int {
        val h = ((hue % 360f) + 360f) % 360f
        val s = sat.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = v - c
        val r: Float
        val g: Float
        val b: Float
        when {
            h < 60f -> { r = c; g = x; b = 0f }
            h < 120f -> { r = x; g = c; b = 0f }
            h < 180f -> { r = 0f; g = c; b = x }
            h < 240f -> { r = 0f; g = x; b = c }
            h < 300f -> { r = x; g = 0f; b = c }
            else -> { r = c; g = 0f; b = x }
        }
        return (alpha.coerceIn(0, 255) shl 24) or
            (to255(r + m) shl 16) or
            (to255(g + m) shl 8) or
            to255(b + m)
    }

    /** ARGB -> [hue 0..360, saturation 0..1, value 0..1]. Alpha is ignored. */
    fun argbToHsv(argb: Int): FloatArray {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val d = max - min
        val h = when {
            d == 0f -> 0f
            max == r -> 60f * (((g - b) / d) % 6f)
            max == g -> 60f * (((b - r) / d) + 2f)
            else -> 60f * (((r - g) / d) + 4f)
        }
        val hue = if (h < 0f) h + 360f else h
        val sat = if (max == 0f) 0f else d / max
        return floatArrayOf(hue, sat, max)
    }

    /** "RRGGBB", or "AARRGGBB" when withAlpha is true. Upper case, no "#". */
    fun toHex(argb: Int, withAlpha: Boolean = false): String =
        if (withAlpha) String.format("%08X", argb)
        else String.format("%06X", argb and 0xFFFFFF)

    /**
     * Reads "RGB", "RRGGBB" or "AARRGGBB" (with or without "#").
     * Returns an ARGB Int, or null when the text is not a color.
     */
    fun parseHex(text: String): Int? {
        var t = text.trim().removePrefix("#")
        if (t.length == 3) t = t.map { "$it$it" }.joinToString("")
        if (t.length != 6 && t.length != 8) return null
        if (!t.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        val value = t.toLong(16)
        return if (t.length == 6) (0xFF000000L or value).toInt() else value.toInt()
    }

    /** Alpha part of an ARGB Int, 0..255. */
    fun alphaOf(argb: Int): Int = (argb ushr 24) and 0xFF

    private fun to255(f: Float): Int = (f * 255f).roundToInt().coerceIn(0, 255)
}
