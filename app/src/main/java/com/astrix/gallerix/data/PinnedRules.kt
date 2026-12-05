package com.astrix.gallerix.data

/**
 * Which folders are pinned without you doing anything, and how pinned albums are ordered.
 * Plain Kotlin, no Android, so it is easy to test.
 */
object PinnedRules {

    /** Folder names (any capitals) that are pinned by default. You can unpin any of them. */
    private val important = setOf(
        "camera",
        "screenshots", "screenshot",
        "screen recordings", "screen recorder", "screenrecorder",
        "download", "downloads",
        "whatsapp images", "whatsapp video",
        "telegram",
        "instagram"
    )

    fun isImportant(folderName: String): Boolean = folderName.trim().lowercase() in important

    /**
     * Orders anything that behaves like an album the same way the photos are ordered (Settings > Sorting):
     * by date created, date modified, name or size, newest / largest / Z to A first when [descending].
     */
    fun <T> sort(
        items: List<T>,
        sortBy: String,
        descending: Boolean,
        created: (T) -> Long,
        modified: (T) -> Long,
        name: (T) -> String,
        size: (T) -> Long,
        tieBreak: (T) -> String
    ): List<T> {
        val base: Comparator<T> = when (sortBy) {
            SortBy.MODIFIED -> compareBy { modified(it) }
            SortBy.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { name(it) }
            SortBy.SIZE -> compareBy { size(it) }
            else -> compareBy { created(it) }
        }
        val full = base.thenBy { tieBreak(it) }
        return items.sortedWith(if (descending) full.reversed() else full)
    }
}
