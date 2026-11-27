package com.astrix.gallerix.data

import android.app.Application
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    private val _trash = MutableStateFlow<List<GalleryItem>>(emptyList())
    val trash: StateFlow<List<GalleryItem>> = _trash

    // ---- Multi-select: the ids of the selected items ----
    private val _selected = MutableStateFlow<Set<Long>>(emptySet())
    val selected: StateFlow<Set<Long>> = _selected

    fun toggleSelect(id: Long) {
        _selected.update { if (id in it) it - id else it + id }
    }

    fun selectAll(items: List<GalleryItem>) {
        _selected.value = items.mapTo(HashSet()) { it.id }
    }

    fun clearSelection() {
        if (_selected.value.isNotEmpty()) _selected.value = emptySet()
    }

    /** The selected items, resolved from the full list at the moment you call it. */
    fun selectedItems(): List<GalleryItem> {
        val ids = _selected.value
        return _items.value.filter { it.id in ids }
    }

    /** Forget selected ids that no longer exist (deleted or moved elsewhere). */
    private fun pruneSelection() {
        val current = _selected.value
        if (current.isEmpty()) return
        val existing = _items.value.mapTo(HashSet()) { it.id }
        _selected.value = current.filterTo(HashSet()) { it in existing }
    }

    private var job: Job? = null

    private var debounce: Job? = null

    // Android tells us when the photo database changes
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            debounce?.cancel()
            debounce = viewModelScope.launch {
                delay(500.milliseconds)      // wait for a burst of changes to finish
                refresh()
            }
        }
    }

    init {
        val resolver = app.contentResolver
        resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        resolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
    }

    override fun onCleared() {
        getApplication<Application>().contentResolver.unregisterContentObserver(observer)
    }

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

    var collageItems: List<GalleryItem> = emptyList()
        private set

    fun openCollage(list: List<GalleryItem>) {
        collageItems = list
    }

    fun refresh() {
        job?.cancel()
        job = viewModelScope.launch {
            try {
                if (_items.value.isEmpty()) {
                    publish(repo.load(limit = 300))   // first launch only: the first screen appears almost instantly
                }
                publish(repo.load())                  // then everything else
                pruneSelection()
                _trash.value = repo.load(trashed = true)
            } catch (_: SecurityException) {
                // permission not granted yet: nothing to show
            }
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