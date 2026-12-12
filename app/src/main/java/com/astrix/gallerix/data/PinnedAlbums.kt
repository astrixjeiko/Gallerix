package com.astrix.gallerix.data

/** Works out which albums are pinned, and in what order, from the folders and the pin settings. */
object PinnedAlbums {

    /**
     * True when the album is pinned: you pinned it, or it is one of the important folders (Camera, Screenshots, ...)
     * that has photos of its own and that you have not unpinned.
     */
    fun isPinned(album: Album, pinned: Set<String>, unpinned: Set<String>): Boolean {
        val key = album.path.lowercase()
        if (key in pinned) return true
        if (key in unpinned) return false
        return album.directCount > 0 && PinnedRules.isImportant(album.name)
    }

    /**
     * Every pinned album, ordered like the photos (Settings > Sorting).
     * [flatten]: show a folder that holds other folders as just its own photos (the flat albums view).
     */
    fun resolve(
        tree: FolderTree,
        pinned: Set<String>,
        unpinned: Set<String>,
        sortBy: String,
        descending: Boolean,
        flatten: Boolean,
        order: List<String> = emptyList()
    ): List<Album> {
        val chosen = tree.byId.values
            .filter { isPinned(it, pinned, unpinned) }
            .map { album ->
                val own = album.directCover
                if (album.subfolders > 0 && own != null && (flatten || !pinned.contains(album.path.lowercase()))) {
                    // a default pin that also holds folders (for example Telegram): show only its own photos
                    album.copy(count = album.directCount, subfolders = 0, cover = own)
                } else {
                    album
                }
            }
        val sorted = PinnedRules.sort(
            chosen, sortBy, descending,
            created = { it.cover.dateCreated },
            modified = { it.modified },
            name = { it.name },
            size = { it.totalSize },
            tieBreak = { it.path }
        )
        if (order.isEmpty()) return sorted
        // Your own order first; anything you have not placed yet follows in the normal sort order (the sort is stable)
        val place = HashMap<String, Int>()
        order.forEachIndexed { i, path -> place[path] = i }
        return sorted.sortedBy { place[it.path.lowercase()] ?: Int.MAX_VALUE }
    }
}
