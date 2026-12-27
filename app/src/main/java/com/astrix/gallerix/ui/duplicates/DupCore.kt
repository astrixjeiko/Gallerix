package com.astrix.gallerix.ui.duplicates

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Deciding which pictures look alike. Plain Kotlin: pictures are lists of ARGB pixels. */

/** A picture boiled down to a fingerprint: 128 bits of light and dark, and two tiny copies of it. */
class Signature(
    val hashA: Long,
    val hashB: Long,
    val grey: ByteArray,     // 32 x 32
    val colour: ByteArray,   // 8 x 8 x 3
    val sharpness: Float     // higher is crisper
)

enum class Likeness(val label: String) { STRICT("Strict"), NORMAL("Normal"), LOOSE("Loose") }

/** Averages the picture down to [w] by [h]; returns three values (red, green, blue) for each cell. */
private fun average(pixels: IntArray, width: Int, height: Int, w: Int, h: Int): FloatArray {
    val sum = FloatArray(w * h * 3)
    for (cy in 0 until h) {
        val top = cy * height / h
        val bottom = max(top + 1, (cy + 1) * height / h)
        for (cx in 0 until w) {
            val left = cx * width / w
            val right = max(left + 1, (cx + 1) * width / w)
            var r = 0; var g = 0; var b = 0
            for (y in top until bottom) for (x in left until right) {
                val p = pixels[y * width + x]
                r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255
            }
            val n = ((bottom - top) * (right - left)).toFloat()
            val i = (cy * w + cx) * 3
            sum[i] = r / n; sum[i + 1] = g / n; sum[i + 2] = b / n
        }
    }
    return sum
}

private fun grey(rgb: FloatArray) = FloatArray(rgb.size / 3) { rgb[it * 3] * .299f + rgb[it * 3 + 1] * .587f + rgb[it * 3 + 2] * .114f }

fun signatureOf(pixels: IntArray, width: Int, height: Int): Signature {
    // left-to-right and top-to-bottom changes in brightness; a margin keeps flat areas from being random
    var a = 0L
    var b = 0L
    val wide = grey(average(pixels, width, height, 9, 8))
    val tall = grey(average(pixels, width, height, 8, 9))
    for (y in 0 until 8) for (x in 0 until 8) {
        if (wide[y * 9 + x] > wide[y * 9 + x + 1] + 2f) a = a or (1L shl (y * 8 + x))
        if (tall[y * 8 + x] > tall[(y + 1) * 8 + x] + 2f) b = b or (1L shl (y * 8 + x))
    }
    val small = grey(average(pixels, width, height, 32, 32))
    val colour = average(pixels, width, height, 8, 8)

    val w = min(width, 128); val h = min(height, 128)
    val detail = grey(average(pixels, width, height, w, h))
    var total = 0.0; var squares = 0.0; var n = 0
    for (y in 1 until h - 1) for (x in 1 until w - 1) {
        val i = y * w + x
        val v = (4 * detail[i] - detail[i - 1] - detail[i + 1] - detail[i - w] - detail[i + w]).toDouble()
        total += v; squares += v * v; n++
    }
    val mean = total / max(1, n)
    return Signature(
        a, b,
        ByteArray(small.size) { small[it].toInt().toByte() },
        ByteArray(colour.size) { colour[it].toInt().toByte() },
        (squares / max(1, n) - mean * mean).toFloat()
    )
}

private fun value(b: Byte) = b.toInt() and 255

private fun difference(a: ByteArray, b: ByteArray): Float {
    var sum = 0
    for (i in a.indices) sum += abs(value(a[i]) - value(b[i]))
    return sum.toFloat() / a.size
}

/**
 * Compares the small grey copies, ignoring one picture being a little brighter overall.
 * Returns the average difference, and the share of places that differ a lot (text that reads differently).
 */
private fun greyDifference(a: ByteArray, b: ByteArray): Pair<Float, Float> {
    var shift = 0
    for (i in a.indices) shift += value(a[i]) - value(b[i])
    val mean = shift.toFloat() / a.size
    var sum = 0f
    var far = 0
    for (i in a.indices) {
        val d = abs(value(a[i]) - value(b[i]) - mean)
        sum += d
        if (d > 40f) far++
    }
    return sum / a.size to far.toFloat() / a.size
}

fun hashDistance(a: Signature, b: Signature) =
    java.lang.Long.bitCount(a.hashA xor b.hashA) + java.lang.Long.bitCount(a.hashB xor b.hashB)

/** One picture to compare. [taken] is in milliseconds, [shape] is width divided by height. */
class Candidate(val id: Long, val signature: Signature, val taken: Long, val shape: Float)

/**
 * Two ways to be alike: the same picture saved again (any time apart, must be nearly identical),
 * or shots taken moments apart (may differ a fair amount).
 */
fun alike(a: Candidate, b: Candidate, level: Likeness): Boolean {
    if (a.shape > 0 && b.shape > 0 && abs(a.shape / b.shape - 1f) > .06f) return false
    val limit = limits[level.ordinal]
    val bits = hashDistance(a.signature, b.signature)
    val soon = abs(a.taken - b.taken) <= limit.seconds * 1000L
    if (bits > limit.copyBits && !(soon && bits <= limit.burstBits)) return false   // quick way out
    val (grey, far) = greyDifference(a.signature.grey, b.signature.grey)
    val colour = difference(a.signature.colour, b.signature.colour)
    if (bits <= limit.copyBits && grey <= limit.copyGrey && colour <= limit.copyColour) return true
    return soon && bits <= limit.burstBits && far <= limit.burstFar && colour <= limit.burstColour
}

// in the order of Likeness; made once, because they are looked up millions of times
private val limits by lazy {
    arrayOf(
        Limits(10, 3f, 9f, 14, .04f, 10f, 15),
        Limits(16, 5f, 13f, 30, .095f, 20f, 60),
        Limits(24, 8f, 18f, 44, .18f, 30f, 300)
    )
}

private class Limits(
    val copyBits: Int, val copyGrey: Float, val copyColour: Float,
    val burstBits: Int, val burstFar: Float, val burstColour: Float, val seconds: Int
)

/** A growing list of whole numbers, without the cost of boxing them. */
private class Numbers {
    var values = IntArray(4)
    var size = 0
    fun add(v: Int) {
        if (size == values.size) values = values.copyOf(size * 2)
        values[size++] = v
    }
}

/**
 * Finds which earlier pictures have a similar fingerprint without looking at all of them.
 * The 128 bits are cut into eight pieces of 16. Two fingerprints that differ in at most [bits] places
 * must have at least one piece that differs in no more than bits / 8 places.
 */
private class HashIndex(bits: Int) {
    private val buckets = arrayOfNulls<Numbers>(8 * 65536)

    // every way of flipping up to bits / 8 of the 16 places
    private val flips: IntArray = (0 until 65536).filter { Integer.bitCount(it) <= bits / 8 }.toIntArray()

    private fun piece(a: Long, b: Long, i: Int) =
        ((if (i < 4) a ushr (i * 16) else b ushr ((i - 4) * 16)).toInt()) and 0xFFFF

    fun add(a: Long, b: Long, group: Int) {
        for (i in 0 until 8) {
            val at = i * 65536 + piece(a, b, i)
            val list = buckets[at] ?: Numbers().also { buckets[at] = it }
            if (list.size == 0 || list.values[list.size - 1] != group) list.add(group)
        }
    }

    fun near(a: Long, b: Long, found: (Int) -> Unit) {
        for (i in 0 until 8) {
            val value = piece(a, b, i)
            for (flip in flips) {
                val list = buckets[i * 65536 + (value xor flip)] ?: continue
                for (j in 0 until list.size) found(list.values[j])
            }
        }
    }
}

/**
 * Groups of two or more. A picture joins a group only if it is like the group's first or latest picture,
 * so a long chain of small changes cannot pull unrelated pictures together.
 *
 * Only groups that could match are compared: those with a similar fingerprint, and those with a picture
 * taken moments before. [onStep] is called now and then with how many are done.
 */
fun groupAlike(items: List<Candidate>, level: Likeness, onStep: (Int) -> Unit = {}): List<List<Long>> {
    val limit = limits[level.ordinal]
    val window = limit.seconds * 1000L
    val sorted = items.sortedBy { it.taken }
    val n = sorted.size
    val groups = ArrayList<ArrayList<Candidate>>()
    val groupOf = IntArray(n)
    val index = HashIndex(limit.copyBits)
    val possible = IntArray(n)
    val marked = IntArray(n) { -1 }
    var recent = 0   // pictures from here on were taken within the burst time

    for ((done, item) in sorted.withIndex()) {
        if (done % 200 == 0) onStep(done)
        val a = item.signature.hashA
        val b = item.signature.hashB
        while (recent < done && item.taken - sorted[recent].taken > window) recent++

        var count = 0
        fun consider(group: Int) {
            if (marked[group] != done) {
                marked[group] = done
                possible[count++] = group
            }
        }
        index.near(a, b) { consider(it) }
        for (j in recent until done) consider(groupOf[j])
        possible.sort(0, count)   // oldest group first

        var home = -1
        for (k in 0 until count) {
            val g = possible[k]
            if (alike(groups[g].first(), item, level)) { home = g; break }
        }
        if (home < 0) for (k in count - 1 downTo 0) {
            val g = possible[k]
            if (alike(groups[g].last(), item, level) &&
                hashDistance(groups[g].first().signature, item.signature) <= 48
            ) { home = g; break }
        }

        if (home < 0) {
            home = groups.size
            groups.add(arrayListOf(item))
        } else groups[home].add(item)
        groupOf[done] = home
        index.add(a, b, home)
    }
    return groups.filter { it.size > 1 }.map { group -> group.map { it.id } }
}