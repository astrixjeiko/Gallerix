package com.astrix.gallerix.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/** The ways the gallery can be sorted. */
object SortBy {
    const val CREATED = "created"
    const val MODIFIED = "modified"
    const val NAME = "name"
    const val SIZE = "size"
}

/** How the Recent grid is split into sections. */
object GroupBy {
    const val DAY = "day"
    const val MONTH = "month"
}

data class AppSettings(
    val theme: String = "system",      // system, light, dark
    val gridColumns: Int = 4,
    val loopVideo: Boolean = true,
    val saveFormat: String = "JPEG",   // JPEG, PNG, WEBP
    val saveQuality: Int = 92,
    val sortBy: String = SortBy.CREATED,
    val sortDescending: Boolean = true,  // newest, largest or Z to A first
    val groupBy: String = GroupBy.DAY,
    val groupAlbums: Boolean = true,     // show folders with sub-albums as one stacked collection
    val muteVideo: Boolean = false,
    val preserveExif: Boolean = false,   // keep camera details when saving an edited photo
    // Album pins, folder paths in lower case ("dcim/camera/"). Camera, Screenshots and other important
    // folders are pinned by default; "unpinned" remembers the ones you took off.
    val pinnedAlbums: Set<String> = emptySet(),
    val unpinnedAlbums: Set<String> = emptySet(),
    // The order you gave the pinned albums (paths in lower case). Albums not listed come after, in the sort order.
    val pinnedOrder: List<String> = emptyList(),
    // Photos and videos you tapped the heart on (MediaStore ids as text). They appear in Albums > Favorites.
    val favoriteIds: Set<String> = emptySet()
)

class SettingsRepository(private val context: Context) {
    private val theme = stringPreferencesKey("theme")
    private val grid = intPreferencesKey("grid")
    private val loop = booleanPreferencesKey("loop")
    private val format = stringPreferencesKey("format")
    private val quality = intPreferencesKey("quality")
    private val sortByKey = stringPreferencesKey("sort_by")
    private val sortDescKey = booleanPreferencesKey("sort_desc")
    private val groupByKey = stringPreferencesKey("group_by")
    private val groupAlbumsKey = booleanPreferencesKey("group_albums")
    private val muteKey = booleanPreferencesKey("mute_video")
    private val exifKey = booleanPreferencesKey("preserve_exif")
    private val pinnedKey = stringSetPreferencesKey("pinned_albums")
    private val unpinnedKey = stringSetPreferencesKey("unpinned_albums")
    private val pinnedOrderKey = stringPreferencesKey("pinned_order")
    private val favoritesKey = stringSetPreferencesKey("favorite_ids")

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            theme = p[theme] ?: "system",
            gridColumns = p[grid] ?: 4,
            loopVideo = p[loop] ?: true,
            saveFormat = p[format] ?: "JPEG",
            saveQuality = p[quality] ?: 92,
            sortBy = p[sortByKey] ?: SortBy.CREATED,
            sortDescending = p[sortDescKey] ?: true,
            groupBy = p[groupByKey] ?: GroupBy.DAY,
            groupAlbums = p[groupAlbumsKey] ?: true,
            muteVideo = p[muteKey] ?: false,
            preserveExif = p[exifKey] ?: false,
            pinnedAlbums = p[pinnedKey] ?: emptySet(),
            unpinnedAlbums = p[unpinnedKey] ?: emptySet(),
            pinnedOrder = (p[pinnedOrderKey] ?: "").split("\n").filter { it.isNotEmpty() },
            favoriteIds = p[favoritesKey] ?: emptySet()
        )
    }

    suspend fun setTheme(v: String) { context.dataStore.edit { it[theme] = v } }
    suspend fun setGrid(v: Int) { context.dataStore.edit { it[grid] = v } }
    suspend fun setLoop(v: Boolean) { context.dataStore.edit { it[loop] = v } }
    suspend fun setFormat(v: String) { context.dataStore.edit { it[format] = v } }
    suspend fun setQuality(v: Int) { context.dataStore.edit { it[quality] = v } }

    /** Picking a sort also picks its natural order: A to Z for names, newest or largest first otherwise. */
    suspend fun setSortBy(v: String) {
        context.dataStore.edit {
            it[sortByKey] = v
            it[sortDescKey] = v != SortBy.NAME
        }
    }

    suspend fun setSortDescending(v: Boolean) { context.dataStore.edit { it[sortDescKey] = v } }

    /** Sets the sort and its order in one step, so "Reverse sort" can survive a change of sort. */
    suspend fun setSort(by: String, descending: Boolean) {
        context.dataStore.edit {
            it[sortByKey] = by
            it[sortDescKey] = descending
        }
    }

    /** Hearts (or un-hearts) photos and videos. */
    suspend fun setFavorite(ids: Collection<Long>, favorite: Boolean) {
        context.dataStore.edit { p ->
            val now = (p[favoritesKey] ?: emptySet()).toMutableSet()
            for (id in ids) { if (favorite) now += id.toString() else now -= id.toString() }
            p[favoritesKey] = now
        }
    }
    suspend fun setGroupBy(v: String) { context.dataStore.edit { it[groupByKey] = v } }
    suspend fun setGroupAlbums(v: Boolean) { context.dataStore.edit { it[groupAlbumsKey] = v } }
    suspend fun setMute(v: Boolean) { context.dataStore.edit { it[muteKey] = v } }
    suspend fun setPreserveExif(v: Boolean) { context.dataStore.edit { it[exifKey] = v } }

    /** Saves the order of the pinned albums (the order you set with Rearrange). */
    suspend fun setPinnedOrder(order: List<String>) {
        context.dataStore.edit { it[pinnedOrderKey] = order.joinToString("\n") }
    }

    /** Pins or unpins folders. Paths are stored in lower case, so "Pictures/" and "pictures/" are one folder. */
    suspend fun setPinned(paths: Collection<String>, pinned: Boolean) {
        context.dataStore.edit { p ->
            val pins = (p[pinnedKey] ?: emptySet()).toMutableSet()
            val unpins = (p[unpinnedKey] ?: emptySet()).toMutableSet()
            for (path in paths) {
                val key = path.lowercase()
                if (pinned) { pins += key; unpins -= key } else { pins -= key; unpins += key }
            }
            p[pinnedKey] = pins
            p[unpinnedKey] = unpins
        }
    }
}