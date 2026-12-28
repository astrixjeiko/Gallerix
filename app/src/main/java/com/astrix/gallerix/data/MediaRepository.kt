package com.astrix.gallerix.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaRepository(private val context: Context) {

    /** limit = null loads everything. A number loads only the newest N items. */
    suspend fun load(limit: Int? = null, trashed: Boolean = false): List<GalleryItem> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            FileColumns._ID,
            FileColumns.MEDIA_TYPE,
            FileColumns.MIME_TYPE,
            FileColumns.DATE_ADDED,
            FileColumns.DATE_TAKEN,
            FileColumns.DATE_MODIFIED,
            FileColumns.SIZE,
            FileColumns.DURATION,
            FileColumns.DATE_EXPIRES,
            FileColumns.DISPLAY_NAME,
            FileColumns.BUCKET_ID,
            FileColumns.BUCKET_DISPLAY_NAME,
            FileColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.ORIENTATION
        )
        val query = Bundle().apply {
            putString(
                ContentResolver.QUERY_ARG_SQL_SELECTION,
                "${FileColumns.MEDIA_TYPE} IN (?, ?)"
            )
            putStringArray(
                ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                arrayOf(
                    FileColumns.MEDIA_TYPE_IMAGE.toString(),
                    FileColumns.MEDIA_TYPE_VIDEO.toString()
                )
            )
            putString(
                ContentResolver.QUERY_ARG_SQL_SORT_ORDER,
                "${FileColumns.DATE_ADDED} DESC, ${FileColumns._ID} DESC"
            )
            if (limit != null) putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
            putInt(
                MediaStore.QUERY_ARG_MATCH_TRASHED,
                if (trashed) MediaStore.MATCH_ONLY else MediaStore.MATCH_EXCLUDE
            )
        }

        context.contentResolver.query(collection, projection, query, null)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(FileColumns._ID)
            val typeCol = c.getColumnIndexOrThrow(FileColumns.MEDIA_TYPE)
            val mimeCol = c.getColumnIndexOrThrow(FileColumns.MIME_TYPE)
            val addedCol = c.getColumnIndexOrThrow(FileColumns.DATE_ADDED)
            val takenCol = c.getColumnIndexOrThrow(FileColumns.DATE_TAKEN)
            val modifiedCol = c.getColumnIndexOrThrow(FileColumns.DATE_MODIFIED)
            val sizeCol = c.getColumnIndexOrThrow(FileColumns.SIZE)
            val durationCol = c.getColumnIndexOrThrow(FileColumns.DURATION)
            val expiresCol = c.getColumnIndexOrThrow(FileColumns.DATE_EXPIRES)
            val fileNameCol = c.getColumnIndexOrThrow(FileColumns.DISPLAY_NAME)
            val bucketCol = c.getColumnIndexOrThrow(FileColumns.BUCKET_ID)
            val nameCol = c.getColumnIndexOrThrow(FileColumns.BUCKET_DISPLAY_NAME)
            val pathCol = c.getColumnIndexOrThrow(FileColumns.RELATIVE_PATH)

            val widthCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
            val heightCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
            val turnCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.ORIENTATION)

            val out = ArrayList<GalleryItem>(c.count)
            // The same few words ("image/jpeg", "DCIM/Camera/") repeat on thousands of items: keep one copy of each
            val words = HashMap<String, String>()
            fun same(text: String): String = words.getOrPut(text) { text }
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val isVideo = c.getInt(typeCol) == FileColumns.MEDIA_TYPE_VIDEO
                val base = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val added = c.getLong(addedCol)
                val taken = c.getLong(takenCol)   // milliseconds, 0 when the file has none
                // a quarter turn swaps the sides
                val turned = c.getInt(turnCol).let { it == 90 || it == 270 }
                val wide = c.getInt(if (turned) heightCol else widthCol)
                val high = c.getInt(if (turned) widthCol else heightCol)
                out.add(
                    GalleryItem(
                        id = id,
                        uri = ContentUris.withAppendedId(base, id),
                        mime = same(c.getString(mimeCol) ?: ""),
                        isVideo = isVideo,
                        dateAdded = added,
                        dateCreated = if (taken > 0) taken else added * 1000,
                        dateModified = c.getLong(modifiedCol) * 1000,
                        size = c.getLong(sizeCol),
                        durationMs = if (isVideo) c.getLong(durationCol) else 0L,
                        expiresAt = c.getLong(expiresCol) * 1000,   // seconds -> milliseconds, 0 when empty
                        displayName = c.getString(fileNameCol) ?: "",
                        bucketId = c.getLong(bucketCol),
                        bucketName = same(c.getString(nameCol) ?: "Unknown"),
                        relativePath = same(c.getString(pathCol) ?: ""),
                        width = wide,
                        height = high
                    )
                )
            }
            out as List<GalleryItem>
        } ?: emptyList()
    }
}