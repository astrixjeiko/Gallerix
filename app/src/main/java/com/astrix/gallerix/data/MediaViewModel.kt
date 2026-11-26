package com.astrix.gallerix.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One cell in the Recent grid: either a date header or a photo/video. */
sealed interface GridEntry {
    val key: String
    data class Header(val label: String) : GridEntry {
        override val key: String get() = "h_$label"
    }
    data class Media(val item: GalleryItem) : GridEntry {
        override val key: String get() = "m_${item.id}"
    }
}

class MediaViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = MediaRepository(app)

    private val _items = MutableStateFlow<List<GalleryItem>>(emptyList())
    val items: StateFlow<List<GalleryItem>> = _items

    private val _entries = MutableStateFlow<List<GridEntry>>(emptyList())
    val entries: StateFlow<List<GridEntry>> = _entries

    private val _albums = MutableStateFlow<List<Album>>(emptyList())
    val albums: StateFlow<List<Album>> = _albums

    private var job: Job? = null

    // What the full-screen viewer is currently browsing
    var viewerItems: List<GalleryItem> = emptyList()
        private set
    var viewerStart: Int = 0
        private set

    fun openViewer(list: List<GalleryItem>, index: Int) {
        viewerItems = list
        viewerStart = index.coerceAtLeast(0)
    }

    var editorItem: GalleryItem? = null
        private set

    fun openEditor(item: GalleryItem) {
        editorItem = item
    }

    fun refresh() {
        job?.cancel()
        job = viewModelScope.launch {
            publish(repo.load(limit = 300))   // newest 300: the first screen appears almost instantly
            publish(repo.load())              // then everything else
        }
    }

    private suspend fun publish(list: List<GalleryItem>) {
        val (grouped, albumList) = withContext(Dispatchers.Default) {
            groupByDay(list) to groupAlbums(list)
        }
        _items.value = list
        _entries.value = grouped
        _albums.value = albumList
    }

    private fun groupAlbums(list: List<GalleryItem>): List<Album> =
        list.groupBy { it.bucketId }
            .map { (id, group) -> Album(id, group.first().bucketName, group.size, group.first()) }
            .sortedByDescending { it.cover.dateAdded }

    private fun groupByDay(list: List<GalleryItem>): List<GridEntry> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val format = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
        val out = ArrayList<GridEntry>(list.size + 64)
        var lastDay: LocalDate? = null
        for (item in list) {
            val day = Instant.ofEpochSecond(item.dateAdded).atZone(zone).toLocalDate()
            if (day != lastDay) {
                val label = when (day) {
                    today -> "Today"
                    today.minusDays(1) -> "Yesterday"
                    else -> day.format(format)
                }
                out.add(GridEntry.Header(label))
                lastDay = day
            }
            out.add(GridEntry.Media(item))
        }
        return out
    }
}

data class Album(
    val id: Long,
    val name: String,
    val count: Int,
    val cover: GalleryItem   // the newest item, used as the album picture
)