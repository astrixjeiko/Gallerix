package com.astrix.gallerix.data

import android.app.Application
import android.database.ContentObserver
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.time.Duration.Companion.milliseconds

/** One cell in the Recent grid: either a date header or a photo/video. */
sealed interface GridEntry {
    val key: String
    data class Header(val label: String, val count: Int = 0) : GridEntry {
        override val key: String get() = "h_$label"
    }
    data class Media(val item: GalleryItem) : GridEntry {
        override val key: String get() = "m_${item.id}"
    }
}

/** All folders of the phone as a tree. */
data class FolderTree(
    /** Parent path -> the folders directly inside it. The top level is stored under "". */
    val children: Map<String, List<Album>> = emptyMap(),
    val byId: Map<Long, Album> = emptyMap()
)

class MediaViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = MediaRepository(app)

    // The filter choices (type and date) are remembered after the app is closed
    private val filterPrefs = app.getSharedPreferences("gallerix_filters", android.content.Context.MODE_PRIVATE)

    private fun savedKind(key: String): MediaFilter =
        MediaFilter.entries.firstOrNull { it.name == filterPrefs.getString(key, null) } ?: MediaFilter.ALL

    private fun savedDate(key: String): DateFilter =
        DateFilter(filterPrefs.getString(key, null) ?: "any").let { if (it.isOn) it else DateFilter.ANY }

    private fun saveFilters() {
        filterPrefs.edit {
            putString("recent_type", _filter.value.name)
                .putString("recent_date", _dateFilter.value.key)
                .putString("albums_type", _albumFilter.value.name)
                .putString("albums_date", _albumDate.value.key)
        }
    }

    private val _items = MutableStateFlow<List<GalleryItem>>(emptyList())
    val items: StateFlow<List<GalleryItem>> = _items

    private val _entries = MutableStateFlow<List<GridEntry>>(emptyList())
    val entries: StateFlow<List<GridEntry>> = _entries

    /** The top-level folders (DCIM, Pictures, Movies, ...). */
    private val _albums = MutableStateFlow<List<Album>>(emptyList())
    val albums: StateFlow<List<Album>> = _albums

    /** Every folder that has photos directly in it, as one flat list (the classic view). */
    private val _flatAlbums = MutableStateFlow<List<Album>>(emptyList())
    val flatAlbums: StateFlow<List<Album>> = _flatAlbums

    /** Every folder with its subfolders. */
    private val _tree = MutableStateFlow(FolderTree())
    val tree: StateFlow<FolderTree> = _tree

    private val _trash = MutableStateFlow<List<GalleryItem>>(emptyList())
    val trash: StateFlow<List<GalleryItem>> = _trash

    // ---- Recent filter: all, photos, videos or GIFs ----
    private val _filter = MutableStateFlow(savedKind("recent_type"))
    val filter: StateFlow<MediaFilter> = _filter

    /** What Recent shows: everything, with the filter applied. (items stays the full list.) */
    private val _shown = MutableStateFlow<List<GalleryItem>>(emptyList())
    val shown: StateFlow<List<GalleryItem>> = _shown
    private var filterJob: Job? = null

    fun setFilter(kind: MediaFilter) {
        if (kind == _filter.value) return
        _filter.value = kind
        saveFilters()
        clearSelection()
        filterJob?.cancel()
        filterJob = viewModelScope.launch { rebuildShown() }
    }

    // ---- Recent date filter: any time, today, last 7 days, a year or a month ----
    private val _dateFilter = MutableStateFlow(savedDate("recent_date"))
    val dateFilter: StateFlow<DateFilter> = _dateFilter

    fun setDateFilter(date: DateFilter) {
        if (date == _dateFilter.value) return
        _dateFilter.value = date
        saveFilters()
        clearSelection()
        filterJob?.cancel()
        filterJob = viewModelScope.launch { rebuildShown() }
    }

    // ---- Where the Recent grid was scrolled to, so it comes back to the same place ----
    var recentScrollIndex = 0
    var recentScrollOffset = 0

    // ---- Albums filter: all, photos, videos or GIFs (one choice for the Albums tab and every folder) ----
    private val _albumFilter = MutableStateFlow(savedKind("albums_type"))
    val albumFilter: StateFlow<MediaFilter> = _albumFilter

    /** The folders as they look with the filter: counts, covers and which albums exist all follow it. */
    private val _albumTree = MutableStateFlow(FolderTree())
    val albumTree: StateFlow<FolderTree> = _albumTree
    private val _albumFlat = MutableStateFlow<List<Album>>(emptyList())
    val albumFlat: StateFlow<List<Album>> = _albumFlat
    private var albumFilterJob: Job? = null

    // The date filter of the Albums tab and every folder (one choice for all of them, like the type filter)
    private val _albumDate = MutableStateFlow(savedDate("albums_date"))
    val albumDate: StateFlow<DateFilter> = _albumDate

    fun setAlbumDate(date: DateFilter) {
        if (date == _albumDate.value) return
        _albumDate.value = date
        saveFilters()
        clearAlbumSelection()
        albumFilterJob?.cancel()
        albumFilterJob = viewModelScope.launch { rebuildAlbumViews() }
    }

    fun setAlbumFilter(kind: MediaFilter) {
        if (kind == _albumFilter.value) return
        _albumFilter.value = kind
        saveFilters()
        clearAlbumSelection()
        albumFilterJob?.cancel()
        albumFilterJob = viewModelScope.launch { rebuildAlbumViews() }
    }

    private suspend fun rebuildAlbumViews() {
        val kind = _albumFilter.value
        val date = _albumDate.value
        val source = rawItems
        val tree = if (kind == MediaFilter.ALL && !date.isOn) {
            _tree.value
        } else {
            withContext(Dispatchers.Default) { buildTree(source.filter { kind.accepts(it) && date.accepts(it) }) }
        }
        _albumTree.value = tree
        _albumFlat.value = tree.byId.values
            .mapNotNull { a ->
                a.directCover?.let { a.copy(count = a.directCount, subfolders = 0, cover = it) }
            }
            .sortedByDescending { it.cover.dateCreated }
    }

    // ---- Sorting ----
    private var rawItems: List<GalleryItem> = emptyList()
    private var sortBy: String = SortBy.CREATED
    private var sortDescending: Boolean = true
    private var groupBy: String = GroupBy.DAY

    /** Called whenever the sorting or grouping setting changes. */
    fun setSort(by: String, descending: Boolean, group: String) {
        if (by == sortBy && descending == sortDescending && group == groupBy) return
        sortBy = by
        sortDescending = descending
        groupBy = group
        if (rawItems.isNotEmpty()) viewModelScope.launch { publish(rawItems) }
    }

    // ---- Albums tab multi-select: the folder paths of the selected albums ----
    private val _albumSelection = MutableStateFlow<Set<String>>(emptySet())
    val albumSelection: StateFlow<Set<String>> = _albumSelection

    fun toggleAlbumSelect(path: String) {
        _albumSelection.update { if (path in it) it - path else it + path }
    }

    fun clearAlbumSelection() {
        _albumSelection.value = emptySet()
    }

    fun setAlbumSelection(paths: Set<String>) {
        _albumSelection.value = paths
    }

    // ---- Multi-select: the ids of the selected items ----
    private val _selected = MutableStateFlow<Set<Long>>(emptySet())
    val selected: StateFlow<Set<Long>> = _selected

    fun toggleSelect(id: Long) {
        _selected.update { if (id in it) it - id else it + id }
    }

    /** Used by drag-to-select, which works out the whole selection itself. */
    fun setSelection(ids: Set<Long>) {
        _selected.value = ids
    }

    fun selectAll(items: List<GalleryItem>) {
        _selected.value = items.mapTo(HashSet()) { it.id }
    }

    /** Selects every item of a day or month. If they are all selected already, unselects them. */
    fun toggleGroup(items: List<GalleryItem>) {
        val ids = items.map { it.id }
        _selected.update { current ->
            if (ids.isNotEmpty() && ids.all { it in current }) current - ids.toSet() else current + ids
        }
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

    // What the last full load of the library looked like. Android also reports changes that change nothing in the list
    // (a thumbnail was made, the app was reopened): then there is nothing to rebuild.
    private var lastLoaded: List<GalleryItem>? = null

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

    var joinItems: List<GalleryItem> = emptyList()
        private set

    fun openJoin(list: List<GalleryItem>) {
        joinItems = list
    }

    var collageItems: List<GalleryItem> = emptyList()
        private set

    fun openCollage(list: List<GalleryItem>) {
        collageItems = list
    }

    var compressItems: List<GalleryItem> = emptyList()
        private set

    fun openCompress(list: List<GalleryItem>) {
        compressItems = list
    }

    // ---- Coming back to the app after a while ----
    private val _reloadTick = MutableStateFlow(0)

    /** Goes up each time the app returns after a while; pictures that gave up start again. */
    val reloadTick: StateFlow<Int> = _reloadTick
    private var leftAt = 0L

    fun onAppStopped() {
        leftAt = SystemClock.elapsedRealtime()
    }

    fun onAppStarted() {
        val away = if (leftAt == 0L) 0L else SystemClock.elapsedRealtime() - leftAt
        leftAt = 0L
        if (away < 20_000L) return        // a quick switch to another app: nothing to do
        ghostIds.clear()                  // pictures hidden as "missing" are checked again
        lastLoaded = null                 // so the list is rebuilt even if the files are the same
        refresh()
        val running = job
        viewModelScope.launch {
            running?.join()               // wait until the fresh list is in place
            _reloadTick.value += 1
        }
    }

    private val _pulling = MutableStateFlow(false)
    /** True while a pull-to-refresh is under way. */
    val pulling: StateFlow<Boolean> = _pulling

    private var folderCheck: Job? = null

    /**
     * Pull to refresh: has unfinished or failed thumbnails start over and reads the library again. The spinner
     * only lasts a moment; asking Android to look through the folders is slow, so that carries on unseen.
     */
    fun forceRefresh() {
        if (_pulling.value) return
        _pulling.value = true
        viewModelScope.launch {
            try {
                ghostIds.clear()          // pictures hidden as "missing" are checked again
                lastLoaded = null
                _reloadTick.value += 1    // thumbnails start over at once
                refresh()
                // long enough to be seen, never long enough to be in the way: a big library keeps loading after
                val reading = job
                delay(400L.milliseconds)
                withTimeoutOrNull(800L.milliseconds) { reading?.join() }
                checkFolders()
            } finally {
                _pulling.value = false
            }
        }
    }

    /** Finds files Android has not listed yet. The list is only rebuilt if something turns up. */
    private fun checkFolders() {
        if (folderCheck?.isActive == true) return
        folderCheck = viewModelScope.launch {
            val standard = listOf(
                Environment.DIRECTORY_DCIM, Environment.DIRECTORY_PICTURES,
                Environment.DIRECTORY_DOWNLOADS, Environment.DIRECTORY_MOVIES
            ).map { Environment.getExternalStoragePublicDirectory(it).absolutePath }
            LibraryRepair.scan(getApplication(), (LibraryRepair.rootFolders(rawItems) + standard).distinct())
            refresh()
        }
    }

    fun refresh() {
        job?.cancel()
        job = viewModelScope.launch {
            try {
                if (_items.value.isEmpty()) {
                    publish(repo.load(limit = 300))   // first launch only: the first screen appears almost instantly
                }
                val fresh = repo.load()               // then everything else
                if (fresh != lastLoaded) {
                    lastLoaded = fresh
                    publish(fresh)
                }
                pruneSelection()
                _trash.value = repo.load(trashed = true)
            } catch (_: SecurityException) {
                // permission not granted yet: nothing to show
            }
        }
    }

    /**
     * A thumbnail gave up loading. If the file really cannot be opened, the database entry is stale:
     * hide it, and ask Android to drop it.
     */
    fun reportUnreadable(item: GalleryItem) {
        if (item.id in ghostIds) return
        viewModelScope.launch {
            val app = getApplication<Application>()
            if (!LibraryRepair.isReadable(app, item.uri)) {
                ghostIds.add(item.id)
                publish(rawItems)
                LibraryRepair.scan(app, listOf(LibraryRepair.absolutePath(item)))
            }
        }
    }

    private val _repairing = MutableStateFlow(false)
    val repairing: StateFlow<Boolean> = _repairing

    // Where the check is, for the count on the Settings screen (null when nothing is running)
    private val _repairProgress = MutableStateFlow<RepairProgress?>(null)
    val repairProgress: StateFlow<RepairProgress?> = _repairProgress

    /**
     * "Fix missing thumbnails": checks every file, hides entries whose file is gone, asks Android to re-read
     * the folders (so files moved by other apps are found at their new place), then checks again.
     */
    fun repairLibrary(onDone: (String) -> Unit) {
        if (_repairing.value) return
        _repairing.value = true
        viewModelScope.launch {
            val app = getApplication<Application>()
            val message = try {
                _repairProgress.value = RepairProgress("Reading the library", 0, 0)
                val all = repo.load()
                var shown = 0
                val broken = LibraryRepair.findUnreadable(app, all) { done ->
                    // the count moves every couple of hundred files, not at every little step
                    if (done - shown >= 200 || done == all.size) {
                        shown = done
                        _repairProgress.value = RepairProgress("Checking files", done, all.size)
                    }
                }
                ghostIds.clear()
                ghostIds.addAll(broken.map { it.id })
                publish(all)

                _repairProgress.value = RepairProgress("Asking Android to read the folders again", 0, 0)
                val paths = broken.map { LibraryRepair.absolutePath(it) } + LibraryRepair.rootFolders(all)
                LibraryRepair.scan(app, paths.distinct())
                delay(1000.milliseconds)

                val after = repo.load()
                val suspects = after.filter { it.id in ghostIds }
                if (suspects.isNotEmpty()) _repairProgress.value = RepairProgress("Checking the missing ones again", 0, suspects.size)
                val stillBroken = LibraryRepair.findUnreadable(app, suspects) { done ->
                    _repairProgress.value = RepairProgress("Checking the missing ones again", done, suspects.size)
                }
                ghostIds.clear()
                ghostIds.addAll(stillBroken.map { it.id })
                publish(after)
                lastLoaded = after
                pruneSelection()
                _trash.value = repo.load(trashed = true)

                when {
                    broken.isEmpty() -> "All ${all.size} files open fine. Nothing to fix."
                    stillBroken.isEmpty() -> "Fixed ${broken.size} broken entries."
                    else -> "Fixed ${broken.size - stillBroken.size}. ${stillBroken.size} entries point to files " +
                            "that no longer exist, so they are hidden."
                }
            } catch (e: SecurityException) {
                "Allow access to photos first"
            } catch (e: Exception) {
                "Could not check the library"
            }
            _repairing.value = false
            _repairProgress.value = null
            onDone(message)
        }
    }

    private class Published(
        val sorted: List<GalleryItem>,
        val shown: List<GalleryItem>,
        val entries: List<GridEntry>,
        val tree: FolderTree
    )

    // Entries of the photo database whose files are gone (for example moved by another app).
    // They would show as blank pictures, so they are kept out of every list.
    private val ghostIds = HashSet<Long>()

    /**
     * One spelling per folder: "Pictures" and "pictures" are the same folder on the phone, so they become one album.
     * Only the folder text of the item changes, never the file.
     */
    private fun unifyFolderCase(items: List<GalleryItem>): List<GalleryItem> {
        val counts = HashMap<String, Int>()
        for (item in items) {
            if (item.relativePath.isNotBlank()) counts[item.folderPath] = (counts[item.folderPath] ?: 0) + 1
        }
        val canonical = FolderCase.canonicalize(counts)
        if (canonical.all { (path, spelling) -> path == spelling }) return items   // nothing to unify
        return items.map { item ->
            val spelling = if (item.relativePath.isBlank()) null else canonical[item.folderPath]
            if (spelling != null && spelling != item.folderPath) item.copy(relativePath = spelling) else item
        }
    }

    private suspend fun publish(loaded: List<GalleryItem>) {
        val all = withContext(Dispatchers.Default) { unifyFolderCase(loaded) }
        if (ghostIds.isNotEmpty()) ghostIds.retainAll(all.mapTo(HashSet()) { it.id })   // Android dropped some
        val list = if (ghostIds.isEmpty()) all else all.filter { it.id !in ghostIds }
        rawItems = list
        val by = sortBy
        val descending = sortDescending
        val group = groupBy
        val kind = _filter.value
        val date = _dateFilter.value
        val result = withContext(Dispatchers.Default) {
            coroutineScope {
                // The folder tree does not depend on the order, so it is built while the list is being sorted
                val tree = async { buildTree(list) }
                val sorted = sortItems(list, by, descending)
                val shown = if (kind == MediaFilter.ALL && !date.isOn) sorted else sorted.filter { kind.accepts(it) && date.accepts(it) }
                Published(sorted, shown, entriesFor(shown, by, group), tree.await())
            }
        }
        _items.value = result.sorted
        _shown.value = result.shown
        _entries.value = result.entries
        _tree.value = result.tree
        _albums.value = result.tree.children[""].orEmpty()
        rebuildAlbumViews()
        _flatAlbums.value = result.tree.byId.values
            .mapNotNull { a ->
                a.directCover?.let { a.copy(count = a.directCount, subfolders = 0, cover = it) }
            }
            .sortedByDescending { it.cover.dateCreated }
        // The filter was changed while this was being prepared: show the right one
        if (_filter.value != kind || _dateFilter.value != date) rebuildShown()
    }

    private fun entriesFor(sorted: List<GalleryItem>, by: String, group: String): List<GridEntry> =
        if (by == SortBy.NAME || by == SortBy.SIZE) {
            sorted.map { GridEntry.Media(it) }      // date headers make no sense here
        } else {
            groupByDate(sorted, by, group)
        }

    /** Rebuilds what Recent shows from everything, using the current filter. */
    private suspend fun rebuildShown() {
        val kind = _filter.value
        val date = _dateFilter.value
        val by = sortBy
        val group = groupBy
        val all = _items.value
        val (list, entries) = withContext(Dispatchers.Default) {
            val l = if (kind == MediaFilter.ALL && !date.isOn) all else all.filter { kind.accepts(it) && date.accepts(it) }
            l to entriesFor(l, by, group)
        }
        _shown.value = list
        _entries.value = entries
    }

    private fun sortItems(list: List<GalleryItem>, by: String, descending: Boolean): List<GalleryItem> {
        // Plain number comparisons: no boxing of a number for every comparison, which makes a big list sort much faster
        val base: Comparator<GalleryItem> = when (by) {
            SortBy.MODIFIED -> Comparator { a, b -> a.dateModified.compareTo(b.dateModified) }
            SortBy.NAME -> Comparator { a, b -> String.CASE_INSENSITIVE_ORDER.compare(a.displayName, b.displayName) }
            SortBy.SIZE -> Comparator { a, b -> a.size.compareTo(b.size) }
            else -> Comparator { a, b -> a.dateCreated.compareTo(b.dateCreated) }   // exact time, so a day is ordered by time too
        }
        val full = Comparator<GalleryItem> { a, b ->
            val c = base.compare(a, b)
            if (c != 0) c else a.id.compareTo(b.id)
        }
        return list.sortedWith(if (descending) full.reversed() else full)
    }

    // ---- Folder tree ----

    private class Acc(val path: String, val name: String) {
        var count = 0
        var cover: GalleryItem? = null
        var direct = 0                    // files sitting directly in this folder
        var directCover: GalleryItem? = null
        var modified = 0L                 // newest dateModified inside
        var size = 0L                     // total bytes inside
    }

    private fun buildTree(list: List<GalleryItem>): FolderTree {
        // 1. Count every item in each folder on its way down: "DCIM/Camera/" counts for DCIM/ and DCIM/Camera/
        val folders = LinkedHashMap<String, Acc>()
        // The folders on the way down are worked out once for each different folder, not once for each picture
        val ways = HashMap<String, List<Pair<String, String>>>()
        for (item in list) {
            val way = ways.getOrPut(item.folderPath) {
                val steps = ArrayList<Pair<String, String>>()
                var built = ""
                for (part in item.folderPath.split('/')) {
                    if (part.isEmpty()) continue
                    built += "$part/"
                    steps.add(built to part)
                }
                steps
            }
            for ((path, part) in way) {
                val acc = folders.getOrPut(path) { Acc(path, part) }
                acc.count++
                acc.size += item.size
                if (item.dateModified > acc.modified) acc.modified = item.dateModified
                val best = acc.cover
                if (best == null || item.dateCreated > best.dateCreated) acc.cover = item
                if (path == item.folderPath) {
                    acc.direct++
                    val bestDirect = acc.directCover
                    if (bestDirect == null || item.dateCreated > bestDirect.dateCreated) acc.directCover = item
                }
            }
        }

        // 2. Find each folder's parent ("DCIM/Camera/" -> "DCIM/", "DCIM/" -> "")
        val childrenOf = HashMap<String, MutableList<Acc>>()
        for (acc in folders.values) {
            val parent = acc.path.removeSuffix("/").substringBeforeLast('/', "")
            val parentPath = if (parent.isEmpty()) "" else "$parent/"
            childrenOf.getOrPut(parentPath) { ArrayList() }.add(acc)
        }

        // 3. Turn them into Album objects
        val byId = HashMap<Long, Album>()
        val byPath = HashMap<String, Album>()
        for (acc in folders.values) {
            val cover = acc.cover ?: continue
            val album = Album(
                id = folderId(acc.path),
                path = acc.path,
                name = acc.name,
                count = acc.count,
                subfolders = childrenOf[acc.path]?.size ?: 0,
                cover = cover,
                directCount = acc.direct,
                directCover = acc.directCover,
                modified = acc.modified,
                totalSize = acc.size
            )
            byId[album.id] = album
            byPath[acc.path] = album
        }
        val children = childrenOf.mapValues { (_, accs) ->
            accs.mapNotNull { byPath[it.path] }.sortedByDescending { it.cover.dateCreated }
        }
        return FolderTree(children, byId)
    }

    /** A number that always comes out the same for the same folder path (FNV-1a hash). */
    private fun folderId(path: String): Long {
        var h = -3750763034362895579L
        for (ch in path) {
            h = (h xor ch.code.toLong()) * 1099511628211L
        }
        return h
    }

    private fun groupByDate(list: List<GalleryItem>, by: String, group: String): List<GridEntry> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val thisMonth = YearMonth.from(today)
        val dayFormat = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
        val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy")
        val byMonth = group == GroupBy.MONTH
        val out = ArrayList<GridEntry>(list.size + 64)
        var lastKey: Any? = null
        var headerAt = -1
        var count = 0

        // The header is written first, so its item count is filled in when the section ends
        fun closeSection() {
            if (headerAt >= 0) {
                val h = out[headerAt] as GridEntry.Header
                out[headerAt] = h.copy(count = count)
            }
        }

        // Pictures come in date order, so most are on the same day as the one before: that day is not worked out again
        var cachedDay: LocalDate? = null
        var cachedKey: Any = ""
        var dayFrom = Long.MAX_VALUE
        var dayTo = Long.MIN_VALUE
        for (item in list) {
            val millis = if (by == SortBy.MODIFIED) item.dateModified else item.dateCreated
            val day: LocalDate
            if (cachedDay != null && millis >= dayFrom && millis < dayTo) {
                day = cachedDay
            } else {
                day = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
                dayFrom = day.atStartOfDay(zone).toInstant().toEpochMilli()
                dayTo = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                cachedDay = day
                cachedKey = if (byMonth) YearMonth.from(day) else day
            }
            val key: Any = cachedKey
            if (key != lastKey) {
                closeSection()
                val label = if (byMonth) {
                    when (val month = key as YearMonth) {
                        thisMonth -> "This month"
                        thisMonth.minusMonths(1) -> "Last month"
                        else -> month.format(monthFormat)
                    }
                } else {
                    when (day) {
                        today -> "Today"
                        today.minusDays(1) -> "Yesterday"
                        else -> day.format(dayFormat)
                    }
                }
                headerAt = out.size
                out.add(GridEntry.Header(label))
                lastKey = key
                count = 0
            }
            out.add(GridEntry.Media(item))
            count++
        }
        closeSection()
        return out
    }
}

data class Album(
    val id: Long,
    val path: String,        // for example "DCIM/Camera/"
    val name: String,        // for example "Camera"
    val count: Int,          // everything inside, subfolders included
    val subfolders: Int,     // how many folders sit directly inside
    val cover: GalleryItem,  // the newest item inside, used as the folder picture
    val directCount: Int = count,        // files directly in this folder, not in its subfolders
    val directCover: GalleryItem? = null, // newest of those files
    val modified: Long = 0L,             // newest change of any file inside (milliseconds)
    val totalSize: Long = 0L             // bytes of everything inside
)