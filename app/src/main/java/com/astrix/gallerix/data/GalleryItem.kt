package com.astrix.gallerix.data

import android.net.Uri

data class GalleryItem(
    val id: Long,
    val uri: Uri,
    val mime: String,
    val isVideo: Boolean,
    val dateAdded: Long,      // seconds: when Android first saw the file
    val dateCreated: Long,    // milliseconds: when it was taken, or added if that is unknown
    val dateModified: Long,   // milliseconds: last time the file was changed
    val size: Long,           // bytes
    val durationMs: Long,     // videos only, 0 when unknown
    val expiresAt: Long,      // milliseconds: when Android empties it from the trash, 0 when not trashed
    val displayName: String,  // file name, for example IMG_2026.jpg
    val bucketId: Long,
    val bucketName: String,
    val relativePath: String,
    val width: Int = 0,       // pixels as shown (already turned upright), 0 when unknown
    val height: Int = 0
) {
    /** Width divided by height; 1 (square) when unknown. */
    val shape: Float get() = if (width > 0 && height > 0) width.toFloat() / height else 1f

    val isGif: Boolean get() = mime == "image/gif"

    /** The folder this file lives in. Always ends with "/", for example "DCIM/Camera/". */
    val folderPath: String = when {
        relativePath.isBlank() -> "$bucketName/"
        relativePath.endsWith("/") -> relativePath
        else -> "$relativePath/"
    }
}