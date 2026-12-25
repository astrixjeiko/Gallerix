package com.astrix.gallerix.data

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.FileNotFoundException
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds

/** What the library check is doing right now: the step, and how many files are done of how many ([total] 0 = not countable). */
class RepairProgress(val step: String, val done: Int, val total: Int)

/**
 * Helps when Android's photo database (MediaStore) disagrees with the real files, for example after another
 * app moved a file without telling the database. The database then still lists the old file, which no longer
 * exists, so its picture is blank in every gallery app.
 */
object LibraryRepair {

    /**
     * False only when Android says the file is not there. Any other hiccup (for example the app having just come
     * back from the background) is "cannot tell", and the picture is kept instead of being hidden by mistake.
     */
    suspend fun isReadable(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (e: FileNotFoundException) {
            false
        } catch (e: Exception) {
            true
        }
    }

    /**
     * The items whose files cannot be opened. Checks a few at a time. [onProgress] is told how many have been checked
     * so far (after each few), for the progress count on the Settings screen.
     */
    suspend fun findUnreadable(context: Context, items: List<GalleryItem>, onProgress: (Int) -> Unit = {}): List<GalleryItem> {
        val broken = ArrayList<GalleryItem>()
        var done = 0
        for (chunk in items.chunked(16)) {
            val results = coroutineScope {
                chunk.map { item -> async { item to isReadable(context, item.uri) } }.awaitAll()
            }
            for ((item, ok) in results) if (!ok) broken.add(item)
            done += chunk.size
            onProgress(done)
        }
        return broken
    }

    /** Where the database thinks the file is, as a full path, for example /storage/emulated/0/DCIM/Camera/IMG_1.jpg */
    fun absolutePath(item: GalleryItem): String =
        Environment.getExternalStorageDirectory().absolutePath + "/" + item.relativePath + item.displayName

    /** The top-level folders that hold photos (DCIM, Pictures, ...), as full paths. */
    fun rootFolders(items: List<GalleryItem>): List<String> {
        val base = Environment.getExternalStorageDirectory().absolutePath
        val names = LinkedHashSet<String>()
        names.addAll(listOf("DCIM", "Pictures", "Movies", "Download"))
        for (item in items) {
            val first = item.relativePath.substringBefore('/')
            if (first.isNotBlank()) names.add(first)
        }
        return names.map { "$base/$it" }
    }

    /**
     * Asks Android to re-read these files or folders. A path whose file is gone makes Android drop its stale
     * entry; a file at its new place gets added. Returns how many paths Android answered for.
     */
    suspend fun scan(context: Context, paths: List<String>): Int {
        if (paths.isEmpty()) return 0
        return withTimeoutOrNull(25_000L.milliseconds) {
            suspendCancellableCoroutine<Int> { cont ->
                val lock = Any()
                var remaining = paths.size
                var answered = 0
                MediaScannerConnection.scanFile(context, paths.toTypedArray(), null) { _, _ ->
                    synchronized(lock) {
                        answered++
                        remaining--
                        if (remaining == 0 && cont.isActive) cont.resume(answered)
                    }
                }
            }
        } ?: 0
    }
}