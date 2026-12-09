package com.astrix.gallerix.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Android does not let a photo or video be moved into the Download folder with a normal "move": photos may only
 * live under DCIM and Pictures, videos under DCIM, Movies and Pictures. The Download folder belongs to a
 * different part of storage, which any app can write new files into. So "moving" there means: make a copy in
 * Download first, check it is complete, and only then remove the original (the caller does that last step).
 */
object DownloadsOps {

    /**
     * Copies [item] into [relativePath] ("Download/" or "Download/Something/"). Returns the new file, or null when
     * anything went wrong (a half-written copy is removed again).
     */
    suspend fun copyInto(context: Context, item: GalleryItem, relativePath: String): Uri? =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, item.displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, item.mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                // Keep the "taken" date, so the picture stays in the same place in Recent
                if (item.dateCreated > 0L) put(MediaStore.MediaColumns.DATE_TAKEN, item.dateCreated)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val target = try {
                resolver.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            } catch (_: Exception) {
                null
            } ?: return@withContext null
            try {
                val copied = resolver.openOutputStream(target)?.use { out ->
                    resolver.openInputStream(item.uri)?.use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("Could not open the files")
                // A copy that is not the same size must never replace the original
                if (item.size > 0L && copied != item.size) throw IllegalStateException("Size differs")
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(target, done, null, null)
                target
            } catch (_: Exception) {
                try {
                    resolver.delete(target, null, null)
                } catch (_: Exception) {
                }
                null
            }
        }
}