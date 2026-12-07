package com.astrix.gallerix.ui.gif

/** What a GIF file contains, without its pictures. */
class GifInfo(
    val width: Int,
    val height: Int,
    val frameCount: Int,
    /** How often it repeats: 0 = forever, -1 = plays once (no repeat information in the file). */
    val loopCount: Int
)

/**
 * Reads GIF files, one frame at a time. Plain Kotlin, no Android, so it can be tested.
 *
 * Every frame is handed over as the whole picture as it looks at that moment (all the "disposal" and
 * see-through rules already applied), as ARGB ints, together with how long it stays on screen.
 */
object GifDecoder {

    private const val MIN_DELAY_MS = 20      // many files ask for 0 or 10 ms; players show those as 100 ms
    private const val FALLBACK_DELAY_MS = 100

    /** The size and number of frames, found without decoding the pictures (fast). */
    fun scan(data: ByteArray): GifInfo? {
        val r = Reader(data)
        val header = readHeader(r) ?: return null
        var frames = 0
        var loop = -1
        try {
            while (r.hasMore()) {
                when (r.u8()) {
                    0x21 -> {
                        val label = r.u8()
                        if (label == 0xFF) {
                            val size = r.u8()
                            val id = r.bytes(size)
                            val isLoop = size == 11 && String(id, Charsets.ISO_8859_1).startsWith("NETSCAPE")
                            while (true) {
                                val n = r.u8()
                                if (n == 0) break
                                val block = r.bytes(n)
                                if (isLoop && n >= 3 && block[0].toInt() == 1) loop = (block[1].toInt() and 0xFF) or ((block[2].toInt() and 0xFF) shl 8)
                            }
                        } else {
                            skipSubBlocks(r)
                        }
                    }
                    0x2C -> {
                        r.skip(8)
                        val packed = r.u8()
                        if (packed and 0x80 != 0) r.skip(3 * (1 shl ((packed and 7) + 1)))
                        r.skip(1)   // minimum code size
                        skipSubBlocks(r)
                        frames++
                    }
                    0x3B -> break
                    else -> break
                }
            }
        } catch (e: IndexOutOfBoundsException) {
            // a cut-off file: count what was complete
        }
        return GifInfo(header.width, header.height, frames, loop)
    }

    /**
     * Decodes every frame. [shrink] 1 keeps the size, 2 halves each side, and so on (to save memory on huge GIFs);
     * the frames given to [onFrame] are then (width + shrink - 1) / shrink wide.
     * [onFrame] gets the frame number, its pixels (the SAME array every time: copy it if you keep it) and its delay in ms.
     * Returns null when the data is not a GIF.
     */
    fun decode(
        data: ByteArray,
        shrink: Int = 1,
        onFrame: (index: Int, argb: IntArray, delayMs: Int) -> Unit
    ): GifInfo? {
        val r = Reader(data)
        val header = readHeader(r) ?: return null
        val w = header.width
        val h = header.height
        val canvas = IntArray(w * h)            // what is on screen now (0 = see-through)
        var saved: IntArray? = null             // for "restore to previous"
        val s = shrink.coerceAtLeast(1)
        val outW = (w + s - 1) / s
        val outH = (h + s - 1) / s
        val out = IntArray(outW * outH)

        val globalTable = header.globalTable
        var delayMs = FALLBACK_DELAY_MS
        var disposal = 0
        var transparentIndex = -1
        var prevDisposal = 0
        var prevRect = intArrayOf(0, 0, 0, 0)
        var loop = -1
        var index = 0

        try {
            loop@ while (r.hasMore()) {
                when (r.u8()) {
                    0x21 -> {
                        val label = r.u8()
                        when (label) {
                            0xF9 -> {
                                val size = r.u8()
                                val b = r.bytes(size)
                                if (size >= 4) {
                                    val packed = b[0].toInt() and 0xFF
                                    disposal = (packed shr 2) and 7
                                    val cs = (b[1].toInt() and 0xFF) or ((b[2].toInt() and 0xFF) shl 8)
                                    delayMs = if (cs * 10 < MIN_DELAY_MS) FALLBACK_DELAY_MS else cs * 10
                                    transparentIndex = if (packed and 1 != 0) b[3].toInt() and 0xFF else -1
                                }
                                skipSubBlocks(r)
                            }
                            0xFF -> {
                                val size = r.u8()
                                val id = r.bytes(size)
                                val isLoop = size == 11 && String(id, Charsets.ISO_8859_1).startsWith("NETSCAPE")
                                while (true) {
                                    val n = r.u8()
                                    if (n == 0) break
                                    val block = r.bytes(n)
                                    if (isLoop && n >= 3 && block[0].toInt() == 1) loop = (block[1].toInt() and 0xFF) or ((block[2].toInt() and 0xFF) shl 8)
                                }
                            }
                            else -> skipSubBlocks(r)
                        }
                    }
                    0x2C -> {
                        val left = r.u16()
                        val top = r.u16()
                        val fw = r.u16()
                        val fh = r.u16()
                        val packed = r.u8()
                        val interlaced = packed and 0x40 != 0
                        var table = globalTable
                        if (packed and 0x80 != 0) table = readTable(r, 1 shl ((packed and 7) + 1))
                        val minCode = r.u8()
                        val compressed = readSubBlocks(r)
                        val indices = lzwDecode(compressed, minCode, fw * fh)

                        // Undo what the previous frame asked for
                        when (prevDisposal) {
                            2 -> clearRect(canvas, w, h, prevRect)
                            3 -> saved?.let { System.arraycopy(it, 0, canvas, 0, canvas.size) }
                        }
                        if (disposal == 3) {
                            val copy = saved ?: IntArray(canvas.size).also { saved = it }
                            System.arraycopy(canvas, 0, copy, 0, canvas.size)
                        }

                        // Draw this frame
                        val rows = if (interlaced) interlaceOrder(fh) else null
                        for (row in 0 until fh) {
                            val y = top + (rows?.get(row) ?: row)
                            if (y !in 0..<h) continue
                            for (col in 0 until fw) {
                                val x = left + col
                                if (x !in 0..<w) continue
                                val idx = indices[row * fw + col].toInt() and 0xFF
                                if (idx == transparentIndex) continue
                                if (table != null && idx < table.size) canvas[y * w + x] = table[idx]
                            }
                        }

                        publish(canvas, w, h, s, out, outW, outH)
                        onFrame(index, out, delayMs)
                        index++

                        prevDisposal = disposal
                        prevRect = intArrayOf(left, top, fw, fh)
                        // each picture starts with fresh settings unless a new control block follows
                        disposal = 0
                        transparentIndex = -1
                        delayMs = FALLBACK_DELAY_MS
                    }
                    0x3B -> break@loop
                    else -> break@loop
                }
            }
        } catch (e: IndexOutOfBoundsException) {
            // a cut-off file: keep the frames that were complete
        }
        return GifInfo(w, h, index, loop)
    }

    // ---------------------------------------------------------------- pieces

    private class Header(val width: Int, val height: Int, val globalTable: IntArray?)

    private fun readHeader(r: Reader): Header? {
        if (r.size < 13) return null
        val sig = String(r.bytes(6), Charsets.ISO_8859_1)
        if (sig != "GIF87a" && sig != "GIF89a") return null
        val w = r.u16()
        val h = r.u16()
        val packed = r.u8()
        r.skip(2)   // background colour index, pixel aspect
        if (w <= 0 || h <= 0) return null
        val table = if (packed and 0x80 != 0) readTable(r, 1 shl ((packed and 7) + 1)) else null
        return Header(w, h, table)
    }

    private fun readTable(r: Reader, entries: Int): IntArray =
        IntArray(entries) { 
            val red = r.u8()
            val green = r.u8()
            val blue = r.u8()
            (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
        }

    private fun skipSubBlocks(r: Reader) {
        while (true) {
            val n = r.u8()
            if (n == 0) return
            r.skip(n)
        }
    }

    private fun readSubBlocks(r: Reader): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        while (true) {
            val n = r.u8()
            if (n == 0) break
            out.write(r.bytes(n))
        }
        return out.toByteArray()
    }

    private fun clearRect(canvas: IntArray, w: Int, h: Int, rect: IntArray) {
        for (y in rect[1] until minOf(h, rect[1] + rect[3])) {
            if (y < 0) continue
            for (x in rect[0] until minOf(w, rect[0] + rect[2])) {
                if (x >= 0) canvas[y * w + x] = 0
            }
        }
    }

    /** The row of the picture that each stored row belongs to, for interlaced frames. */
    private fun interlaceOrder(height: Int): IntArray {
        val order = IntArray(height)
        var i = 0
        for ((start, step) in listOf(0 to 8, 4 to 8, 2 to 4, 1 to 2)) {
            var y = start
            while (y < height) { order[i++] = y; y += step }
        }
        return order
    }

    /** Copies the picture to [out], averaging blocks when it is made smaller. */
    private fun publish(canvas: IntArray, w: Int, h: Int, s: Int, out: IntArray, outW: Int, outH: Int) {
        if (s == 1) {
            System.arraycopy(canvas, 0, out, 0, canvas.size)
            return
        }
        for (oy in 0 until outH) {
            for (ox in 0 until outW) {
                var a = 0; var rr = 0; var g = 0; var b = 0; var n = 0
                for (y in oy * s until minOf(h, oy * s + s)) {
                    for (x in ox * s until minOf(w, ox * s + s)) {
                        val p = canvas[y * w + x]
                        val pa = p ushr 24
                        a += pa; rr += ((p shr 16) and 0xFF) * pa; g += ((p shr 8) and 0xFF) * pa; b += (p and 0xFF) * pa
                        n++
                    }
                }
                out[oy * outW + ox] = if (a == 0) 0 else {
                    ((a / n) shl 24) or ((rr / a) shl 16) or ((g / a) shl 8) or (b / a)
                }
            }
        }
    }

    /** The GIF flavour of LZW. Returns [count] colour indices (missing ones stay 0). */
    private fun lzwDecode(data: ByteArray, minCodeSize: Int, count: Int): ByteArray {
        val out = ByteArray(count)
        if (minCodeSize !in 1..11) return out
        val clear = 1 shl minCodeSize
        val end = clear + 1
        val prefix = IntArray(4096)
        val suffix = ByteArray(4096)
        val stack = ByteArray(4097)
        for (i in 0 until clear) suffix[i] = i.toByte()

        var codeSize = minCodeSize + 1
        var available = clear + 2
        var previous = -1
        var first = 0
        var bits = 0
        var bitCount = 0
        var pos = 0
        var o = 0

        while (o < count) {
            while (bitCount < codeSize) {
                if (pos >= data.size) return out
                bits = bits or ((data[pos++].toInt() and 0xFF) shl bitCount)
                bitCount += 8
            }
            var code = bits and ((1 shl codeSize) - 1)
            bits = bits ushr codeSize
            bitCount -= codeSize

            if (code == clear) {
                codeSize = minCodeSize + 1
                available = clear + 2
                previous = -1
                continue
            }
            if (code == end) break
            if (previous == -1) {
                if (code >= clear) return out
                out[o++] = suffix[code]
                previous = code
                first = code
                continue
            }
            val inCode = code
            var sp = 0
            if (code >= available) {          // a code that is being defined right now
                stack[sp++] = first.toByte()
                code = previous
            }
            while (code >= clear) {
                if (sp >= stack.size - 1) return out
                stack[sp++] = suffix[code]
                code = prefix[code]
            }
            first = suffix[code].toInt() and 0xFF
            stack[sp++] = first.toByte()
            if (available < 4096) {
                prefix[available] = previous
                suffix[available] = first.toByte()
                available++
                if (available == (1 shl codeSize) && codeSize < 12) codeSize++
            }
            previous = inCode
            while (sp > 0 && o < count) out[o++] = stack[--sp]
        }
        return out
    }

    /** Bytes of the file, read forward. */
    private class Reader(val data: ByteArray) {
        var pos = 0
        val size get() = data.size
        fun hasMore() = pos < data.size
        fun u8(): Int {
            if (pos >= data.size) throw IndexOutOfBoundsException()
            return data[pos++].toInt() and 0xFF
        }
        fun u16(): Int = u8() or (u8() shl 8)
        fun skip(n: Int) {
            if (pos + n > data.size) throw IndexOutOfBoundsException()
            pos += n
        }
        fun bytes(n: Int): ByteArray {
            if (pos + n > data.size) throw IndexOutOfBoundsException()
            val b = data.copyOfRange(pos, pos + n)
            pos += n
            return b
        }
    }
}
