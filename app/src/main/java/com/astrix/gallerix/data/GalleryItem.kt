package com.astrix.gallerix.data

import android.net.Uri

data class GalleryItem(
    val id: Long,
    val uri: Uri,
    val mime: String,
    val isVideo: Boolean,
    val dateAdded: Long,
    val bucketId: Long,
    val bucketName: String,
    val relativePath: String
) {
    val isGif: Boolean get() = mime == "image/gif"
}