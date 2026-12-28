package com.astrix.gallerix.ui.recent

import kotlin.math.abs
import kotlin.math.roundToInt

/** The grid is cut into this many thin columns, and each picture spans as many as its shape needs. */
const val RatioSlots = 600

/** Where one picture goes: how many thin columns it spans, and how tall its row is (in dp). */
class Tile(val span: Int, val height: Float)

/**
 * Lays pictures of one date group out in rows that fill the width exactly, keeping each picture's shape.
 * [shapes] are width divided by height, [width] is the room for a row and [target] the row height to aim for.
 * Very long or tall pictures are trimmed a little, so none becomes a sliver.
 */
fun ratioRows(shapes: List<Float>, width: Float, target: Float): List<Tile> {
    val out = ArrayList<Tile>(shapes.size)
    val row = ArrayList<Float>()
    var sum = 0f

    fun place(height: Float, full: Boolean) {
        var used = 0
        row.forEachIndexed { i, shape ->
            val span = if (full && i == row.lastIndex) RatioSlots - used
            else (shape * height / width * RatioSlots).roundToInt().coerceIn(1, RatioSlots - used - (row.lastIndex - i))
            used += span
            out.add(Tile(span, height))
        }
        row.clear()
        sum = 0f
    }

    for (raw in shapes) {
        val shape = raw.coerceIn(.55f, 2.4f)
        // would the row be nearer the wanted height without this one? Then close it first.
        if (row.isNotEmpty() && (sum + shape) * target > width &&
            abs(width / sum - target) < abs(width / (sum + shape) - target)
        ) place(width / sum, full = true)
        row.add(shape)
        sum += shape
        if (sum * target >= width) place(width / sum, full = true)
    }
    // a last row that does not fill the width is not stretched
    if (row.isNotEmpty()) place(target, full = false)
    return out
}