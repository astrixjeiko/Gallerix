package com.astrix.gallerix.ui.duplicates

import android.content.Context
import android.graphics.Bitmap
import android.provider.MediaStore
import android.util.AtomicFile
import android.util.Size
import com.astrix.gallerix.data.GalleryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.MessageDigest

/** What is known about one file. */
class Scanned(
    val item: GalleryItem,
    val pixels: Long,            // width x height, 0 when unknown
    val shape: Float,
    val signature: Signature?,   // photos only
    val exact: String?           // a fingerprint of the whole file, only when another file has the same size
)

class DupGroup(val exact: Boolean, val files: List<Scanned>) {   // the one worth keeping comes first
    val key: String = files.map { it.item.id }.sorted().joinToString(",")
    /** Bytes freed by keeping only the first. */
    val extra: Long get() = files.drop(1).sumOf { it.item.size }
}

private class Cached(
    val modified: Long, val size: Long, val shape: Float, val signature: Signature?, val exact: String?
)

// ------------------------------------------------------------------ remembering earlier scans

private fun cacheFile(context: Context) = AtomicFile(File(context.filesDir, "duplicates_cache.bin"))

private fun readCache(context: Context): HashMap<Long, Cached> {
    val map = HashMap<Long, Cached>()
    runCatching {
        DataInputStream(ByteArrayInputStream(cacheFile(context).readFully())).use { input ->
            if (input.readInt() != 1) return map
            repeat(input.readInt()) {
                val id = input.readLong()
                val modified = input.readLong()
                val size = input.readLong()
                val shape = input.readFloat()
                val signature = if (input.readBoolean()) {
                    val a = input.readLong()
                    val b = input.readLong()
                    val grey = ByteArray(1024).also(input::readFully)
                    val colour = ByteArray(192).also(input::readFully)
                    Signature(a, b, grey, colour, input.readFloat())
                } else null
                map[id] = Cached(modified, size, shape, signature, input.readUTF().ifEmpty { null })
            }
        }
    }
    return map
}

private fun writeCache(context: Context, map: Map<Long, Cached>) {
    val bytes = ByteArrayOutputStream()
    DataOutputStream(bytes).use { out ->
        out.writeInt(1)
        out.writeInt(map.size)
        for ((id, c) in map) {
            out.writeLong(id); out.writeLong(c.modified); out.writeLong(c.size); out.writeFloat(c.shape)
            out.writeBoolean(c.signature != null)
            c.signature?.let {
                out.writeLong(it.hashA); out.writeLong(it.hashB)
                out.write(it.grey); out.write(it.colour); out.writeFloat(it.sharpness)
            }
            out.writeUTF(c.exact ?: "")
        }
    }
    val file = cacheFile(context)
    runCatching {
        val stream = file.startWrite()
        try {
            stream.write(bytes.toByteArray())
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
        }
    }
}

// ------------------------------------------------------------------ scanning

private fun dimensions(context: Context): HashMap<Long, Long> {
    val map = HashMap<Long, Long>()
    runCatching {
        val columns = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.WIDTH, MediaStore.MediaColumns.HEIGHT)
        context.contentResolver.query(MediaStore.Files.getContentUri("external"), columns, null, null, null)?.use {
            while (it.moveToNext()) map[it.getLong(0)] = it.getLong(1) * it.getLong(2)
        }
    }
    return map
}

private fun fileHash(context: Context, item: GalleryItem, check: () -> Unit): String? = try {
    val digest = MessageDigest.getInstance("SHA-256")
    context.contentResolver.openInputStream(item.uri)?.use { input ->
        val buffer = ByteArray(1 shl 16)
        while (true) {
            check()   // a long video must still be cancellable
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }
} catch (e: kotlin.coroutines.cancellation.CancellationException) {
    throw e
} catch (e: Exception) {
    null
}

private fun fingerprint(context: Context, item: GalleryItem): Pair<Float, Signature>? = runCatching {
    var picture = context.contentResolver.loadThumbnail(item.uri, Size(320, 320), null)
    if (picture.config != Bitmap.Config.ARGB_8888) picture = picture.copy(Bitmap.Config.ARGB_8888, false)
    val pixels = IntArray(picture.width * picture.height)
    picture.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
    picture.width.toFloat() / picture.height to signatureOf(pixels, picture.width, picture.height)
}.getOrNull()

/** Looks at every file. Files seen in an earlier scan and not changed since are not read again. */
suspend fun scanFiles(
    context: Context, items: List<GalleryItem>, onProgress: (Int, Int) -> Unit
): List<Scanned> = withContext(Dispatchers.Default) {
    val cache = readCache(context)
    val sizes = dimensions(context)
    val sameSize = items.filter { it.size > 0 }.groupBy { it.size }.filter { it.value.size > 1 }.keys
    var done = 0
    val result = ArrayList<Scanned>(items.size)
    val fresh = HashMap<Long, Cached>(items.size * 2)
    try {
        // four at a time
        for (batch in items.chunked(4)) {
            ensureActive()
            val looked = coroutineScope {
                batch.map { item ->
                    async(Dispatchers.IO) {
                        val old = cache[item.id]?.takeIf { it.modified == item.dateModified && it.size == item.size }
                        val photo = !item.isVideo && !item.isGif
                        var shape = old?.shape ?: 0f
                        var signature = old?.signature
                        if (photo && signature == null) fingerprint(context, item)?.let {
                            shape = it.first
                            signature = it.second
                        }
                        var exact = old?.exact
                        if (exact == null && item.size in sameSize) exact = fileHash(context, item) { ensureActive() }
                        item to Cached(item.dateModified, item.size, shape, signature, exact)
                    }
                }.awaitAll()
            }
            for ((item, c) in looked) {
                fresh[item.id] = c
                result.add(
                    Scanned(item, sizes[item.id] ?: 0L, c.shape, c.signature, c.exact.takeIf { item.size in sameSize })
                )
            }
            done += batch.size
            // save now and then, so little is lost if Android stops the app
            if (done % 200 == 0) writeCache(context, cache + fresh)
            onProgress(done, items.size)
        }
    } finally {
        // even a cancelled scan keeps what it has worked out
        writeCache(context, if (done == items.size) fresh else cache + fresh)
    }
    result
}

/** Exact copies first, then look-alikes among what is left. Biggest savings at the top. */
fun findGroups(
    files: List<Scanned>, favourites: Set<String>, level: Likeness, onStep: (Float) -> Unit = {}
): List<DupGroup> {
    fun favourite(f: Scanned) = f.item.id.toString() in favourites
    // identical files: keep a favourite, else the one that has been on the phone longest
    val exact = files.filter { it.exact != null }
        .groupBy { it.item.size to it.exact }.values
        .filter { it.size > 1 }
        .map { g -> DupGroup(true, g.sortedWith(compareByDescending<Scanned> { favourite(it) }.thenBy { it.item.dateAdded })) }
    val spare = exact.flatMapTo(HashSet()) { g -> g.files.drop(1).map { it.item.id } }

    val byId = files.associateBy { it.item.id }
    val candidates = files.filter { it.signature != null && it.item.id !in spare }
        .map { Candidate(it.item.id, it.signature!!, it.item.dateCreated, it.shape) }
    // look-alikes: keep a favourite, else the most detailed, then the sharpest
    val similar = groupAlike(candidates, level) { onStep(it.toFloat() / candidates.size.coerceAtLeast(1)) }.map { ids ->
        DupGroup(
            false,
            ids.mapNotNull { byId[it] }.sortedWith(
                compareByDescending<Scanned> { favourite(it) }
                    .thenByDescending { it.pixels }
                    .thenByDescending { it.signature?.sharpness ?: 0f }
                    .thenByDescending { it.item.size }
            )
        )
    }
    return (exact + similar).sortedByDescending { it.extra }
}