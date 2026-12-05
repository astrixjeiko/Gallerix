package com.astrix.gallerix.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.format.Formatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object FileOps {

    /** The system shows a confirmation dialog for this request. */
    fun deleteRequest(context: Context, uris: List<Uri>): IntentSender =
        MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender

    fun writeRequest(context: Context, uris: List<Uri>): IntentSender =
        MediaStore.createWriteRequest(context.contentResolver, uris).intentSender

    /** trash = true moves to Trash, trash = false restores. The system shows a confirmation dialog. */
    fun trashRequest(context: Context, uris: List<Uri>, trash: Boolean): IntentSender =
        MediaStore.createTrashRequest(context.contentResolver, uris, trash).intentSender

    /** Opens the Android share sheet for one or many photos/videos. */
    fun share(context: Context, items: List<GalleryItem>) {
        if (items.isEmpty()) return
        val uris = ArrayList(items.map { it.uri })
        val mime = when {
            items.all { it.isVideo } -> "video/*"
            items.none { it.isVideo } -> "image/*"
            else -> "*/*"
        }
        val intent = Intent(
            if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE
        ).apply {
            type = mime
            if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris[0])
            else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share"))
    }

    /** Call this only AFTER the user approved a writeRequest for this uri. */
    suspend fun moveToFolder(context: Context, uri: Uri, relativePath: String): Boolean =
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            }
            try {
                context.contentResolver.update(uri, values, null, null) > 0
            } catch (_: Exception) {
                false
            }
        }

    /** Call this only AFTER the user approved a writeRequest for this uri. */
    suspend fun rename(context: Context, uri: Uri, newDisplayName: String): Boolean =
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, newDisplayName)
            }
            try {
                context.contentResolver.update(uri, values, null, null) > 0
            } catch (_: Exception) {
                false
            }
        }

    /** What the photo database knows about a file that GalleryItem does not carry. */
    class FileDetails(val width: Int, val height: Int)

    /** The picture size of a file, or null when it cannot be read. */
    fun readDetails(context: Context, uri: Uri): FileDetails? {
        val columns = arrayOf(MediaStore.MediaColumns.WIDTH, MediaStore.MediaColumns.HEIGHT)
        return try {
            context.contentResolver.query(uri, columns, null, null, null)?.use { c ->
                if (c.moveToFirst()) FileDetails(c.getInt(0), c.getInt(1)) else null
            }
        } catch (e: Exception) {
            null
        }
    }

    fun describe(context: Context, uri: Uri): String {
        val columns = arrayOf(
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.RELATIVE_PATH
        )
        context.contentResolver.query(uri, columns, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val size = Formatter.formatShortFileSize(context, c.getLong(1))
                return "Name: ${c.getString(0)}\nSize: $size\n" +
                        "Dimensions: ${c.getInt(2)} x ${c.getInt(3)}\n" +
                        "Type: ${c.getString(4)}\nFolder: ${c.getString(5)}"
            }
        }
        return "No details available"
    }

    /** Copies a file into a folder the user picked with the system folder picker. */
    suspend fun copyToTree(context: Context, item: GalleryItem, tree: Uri): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val name = resolver.query(item.uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "gallerix_copy"
                val parent = DocumentsContract.buildDocumentUriUsingTree(
                    tree, DocumentsContract.getTreeDocumentId(tree)
                )
                val target = DocumentsContract.createDocument(resolver, parent, item.mime, name)
                    ?: return@withContext false
                resolver.openOutputStream(target)?.use { out ->
                    resolver.openInputStream(item.uri)?.use { input -> input.copyTo(out) }
                }
                true
            } catch (_: Exception) {
                false
            }
        }
}