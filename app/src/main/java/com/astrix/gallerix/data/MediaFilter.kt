package com.astrix.gallerix.data

/** What the Recent tab shows. Photos are still images only: GIFs have their own choice. */
enum class MediaFilter(val label: String, val emptyText: String) {
    ALL("All", "Nothing here yet"),
    PHOTOS("Photos", "No photos here"),
    VIDEOS("Videos", "No videos here"),
    GIFS("GIFs", "No GIFs here");

    fun accepts(item: GalleryItem): Boolean = when (this) {
        ALL -> true
        PHOTOS -> !item.isVideo && !item.isGif
        VIDEOS -> item.isVideo
        GIFS -> item.isGif
    }
}