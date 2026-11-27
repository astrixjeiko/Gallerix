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
            FileColumns.BUCKET_ID,
            FileColumns.BUCKET_DISPLAY_NAME,
            FileColumns.RELATIVE_PATH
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
            val dateCol = c.getColumnIndexOrThrow(FileColumns.DATE_ADDED)
            val bucketCol = c.getColumnIndexOrThrow(FileColumns.BUCKET_ID)
            val nameCol = c.getColumnIndexOrThrow(FileColumns.BUCKET_DISPLAY_NAME)
            val pathCol = c.getColumnIndexOrThrow(FileColumns.RELATIVE_PATH)

            val out = ArrayList<GalleryItem>(c.count)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val isVideo = c.getInt(typeCol) == FileColumns.MEDIA_TYPE_VIDEO
                val base = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                out.add(
                    GalleryItem(
                        id = id,
                        uri = ContentUris.withAppendedId(base, id),
                        mime = c.getString(mimeCol) ?: "",
                        isVideo = isVideo,
                        dateAdded = c.getLong(dateCol),
                        bucketId = c.getLong(bucketCol),
                        bucketName = c.getString(nameCol) ?: "Unknown",
                        relativePath = c.getString(pathCol) ?: ""
                    )
                )
            }
            out as List<GalleryItem>
        } ?: emptyList()
    }
}