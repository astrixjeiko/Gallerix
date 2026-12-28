package com.astrix.gallerix.ui.recent

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.GridEntry
import com.astrix.gallerix.data.MediaFilter
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.data.filterEmptyText
import com.astrix.gallerix.ui.components.DateLabel
import com.astrix.gallerix.ui.components.FastScrollbar
import com.astrix.gallerix.ui.components.MediaFilterButton
import com.astrix.gallerix.ui.components.PrefetchThumbs
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.ScreenHeader
import com.astrix.gallerix.ui.components.ScrollToTopPill
import com.astrix.gallerix.ui.components.TabBarClearance
import com.astrix.gallerix.ui.components.Thumb
import com.astrix.gallerix.ui.components.dragToSelect
import com.astrix.gallerix.ui.components.hideBarOnScroll
import com.astrix.gallerix.ui.components.pinchToChangeColumns
import com.astrix.gallerix.ui.selection.SelectionOverlay
import com.astrix.gallerix.ui.theme.gallerix

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentScreen(
    vm: MediaViewModel,
    vault: VaultViewModel,
    columns: Int = 4,
    onColumnsChange: (Int) -> Unit = {},
    onSetupLock: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    onCollage: (List<GalleryItem>) -> Unit = {},
    onJoin: (List<GalleryItem>) -> Unit = {},
    favoriteIds: Set<String> = emptySet(),
    onSetFavorite: (Collection<Long>, Boolean) -> Unit = { _, _ -> },
    onHideBar: (Boolean) -> Unit = {},
    onOpen: (GalleryItem) -> Unit = {}
) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val date by vm.dateFilter.collectAsStateWithLifecycle()
    val allItems by vm.items.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val selecting = selected.isNotEmpty()
    val trash by vm.trash.collectAsStateWithLifecycle()
    // Remember where the grid was scrolled to (kept in the view model), so closing the viewer or coming back from
    // another tab returns to the same spot instead of the top
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = vm.recentScrollIndex,
        initialFirstVisibleItemScrollOffset = vm.recentScrollOffset
    )
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                vm.recentScrollIndex = index
                vm.recentScrollOffset = offset
            }
    }

    // The photos of each day or month, so a header can select its whole section
    val sections = remember(entries) {
        val map = HashMap<String, List<GalleryItem>>()
        var key: String? = null
        var current = ArrayList<GalleryItem>()
        for (e in entries) {
            when (e) {
                is GridEntry.Header -> {
                    key?.let { map[it] = current }
                    key = e.key
                    current = ArrayList()
                }
                is GridEntry.Media -> current.add(e.item)
            }
        }
        key?.let { map[it] = current }
        map
    }
    LaunchedEffect(Unit) { vm.refresh() }
    val refreshing by vm.pulling.collectAsStateWithLifecycle()
    val pull = rememberPullToRefreshState()
    // The pictures without the date headers, for drag-to-select
    val mediaEntries = remember(entries) { entries.filterIsInstance<GridEntry.Media>() }
    // "Original shapes": pictures keep their own proportions. Remembered for next time.
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("recent_view", Context.MODE_PRIVATE) }
    var originalShapes by remember { mutableStateOf(prefs.getBoolean("original_shapes", false)) }
    // wider cells need a little more detail than the small squares
    val thumbSize = if (originalShapes) 384 else 256
    // Choosing a different filter starts again from the top. The first run (when the screen opens, including
    // coming back from the viewer) must NOT scroll, or the position would be lost.
    val firstRun = remember { booleanArrayOf(true) }
    LaunchedEffect(filter, date) {
        if (firstRun[0]) firstRun[0] = false else gridState.scrollToItem(0)
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("Recent") {
                // Same two buttons, in the same order, as in the Albums tab: Trash, then the filter on the far right
                RoundIconButton(
                    icon = Icons.Outlined.Delete,
                    description = "Trash",
                    onClick = onOpenTrash,
                    badge = trash.size
                )
                Spacer(Modifier.width(8.dp))
                RoundIconButton(
                    icon = if (originalShapes) Icons.Outlined.GridView else Icons.Outlined.Dashboard,
                    description = if (originalShapes) "Show as squares" else "Show original shapes",
                    onClick = {
                        originalShapes = !originalShapes
                        prefs.edit { putBoolean("original_shapes", originalShapes) }
                    }
                )
                Spacer(Modifier.width(8.dp))
                MediaFilterButton(
                    filter = filter, onPick = { vm.setFilter(it) },
                    dateFilter = date, onPickDate = { vm.setDateFilter(it) },
                    scope = allItems
                )
            }
            // Pull down from the top of the list to refresh
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().pullToRefresh(
                    isRefreshing = refreshing, state = pull, enabled = !selecting,
                    onRefresh = { vm.forceRefresh() }
                )
            ) {
                // The thumbnails a few rows ahead are loaded before you get to them
                // In original shapes every picture gets its own width and row height, worked out once per change.
                // Pinching still works: more columns means lower rows.
                val rowWidth = (maxWidth - 34.dp).value
                val tiles = remember(entries, columns, rowWidth, originalShapes) {
                    if (!originalShapes) null else {
                        val map = HashMap<Any, Tile>(entries.size)
                        val group = ArrayList<GridEntry.Media>()
                        fun layOut() {
                            ratioRows(group.map { it.item.shape }, rowWidth, rowWidth / columns * 1.3f)
                                .forEachIndexed { i, tile -> map[group[i].key] = tile }
                            group.clear()
                        }
                        for (e in entries) if (e is GridEntry.Media) group.add(e) else layOut()
                        layOut()
                        map
                    }
                }
                // the square grid puts its gaps between cells; this one puts them inside, around each picture
                val side = if (tiles == null) 20.dp else 17.dp
                val gap = if (tiles == null) 6.dp else 0.dp
                PrefetchThumbs(gridState, columns * 6, thumbSize) { (entries.getOrNull(it) as? GridEntry.Media)?.item }
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(if (tiles == null) columns else RatioSlots),
                    // Extra room at the bottom so the floating bars never hide the last row
                    contentPadding = PaddingValues(
                        start = side, end = side, top = 0.dp, bottom = TabBarClearance
                    ),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalArrangement = Arrangement.spacedBy(gap),
                    modifier = Modifier
                        .fillMaxSize()
                        .hideBarOnScroll(onHideBar)
                        .pinchToChangeColumns(columns, onChange = onColumnsChange)
                        .dragToSelect(
                            gridState, mediaEntries, gridKey = { it.key }, id = { it.item.id },
                            selected = selected, onSelect = { vm.setSelection(it) },
                            sidePadding = side, bottomCovered = TabBarClearance
                        )
                ) {
                    items(
                        items = entries,
                        key = { it.key },
                        span = { e ->
                            if (e is GridEntry.Header) GridItemSpan(maxLineSpan)
                            else GridItemSpan((tiles?.get(e.key)?.span ?: 1).coerceAtMost(maxLineSpan))
                        },
                        contentType = { if (it is GridEntry.Header) 0 else 1 }
                    ) { entry ->
                        when (entry) {
                            is GridEntry.Header -> {
                                val group = sections[entry.key].orEmpty()
                                Box(Modifier.padding(horizontal = if (tiles == null) 0.dp else 3.dp)) {
                                    DateLabel(
                                        entry.label, entry.count,
                                        first = entry === entries.firstOrNull(),
                                        selected = group.isNotEmpty() && group.all { it.id in selected },
                                        onSelect = { vm.toggleGroup(group) }
                                    )
                                }
                            }
                            is GridEntry.Media -> {
                                val item = entry.item
                                val tile = tiles?.get(entry.key)
                                Box(Modifier.padding(if (tile == null) 0.dp else 3.dp)) {
                                    Thumb(
                                        item = item,
                                        // While selecting, a tap adds or removes instead of opening
                                        onOpen = { if (selecting) vm.toggleSelect(item.id) else onOpen(item) },
                                        selectionMode = selecting,
                                        selected = item.id in selected,
                                        onLongClick = { vm.toggleSelect(item.id) },
                                        height = tile?.let { (it.height - 6f).dp },
                                        thumbSize = thumbSize
                                    )
                                }
                            }
                        }
                    }
                }

                // The filter matches nothing
                if (entries.isEmpty() && (filter != MediaFilter.ALL || date.isOn) && allItems.isNotEmpty()) {
                    Text(
                        filterEmptyText(filter, date),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).padding(32.dp)
                    )
                }

                ScrollToTopPill(
                    state = gridState,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
                    onJumped = { onHideBar(false) }   // bring the tab bar back
                )

                PullToRefreshDefaults.Indicator(
                    state = pull, isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = MaterialTheme.colorScheme.background,
                    color = MaterialTheme.gallerix.accent
                )

                // Fast-scroll handle. The bubble shows the date section you are passing.
                FastScrollbar(
                    state = gridState,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp, bottom = TabBarClearance),
                    label = { index ->
                        // The nearest date header at or above this position
                        var i = index.coerceAtMost(entries.lastIndex)
                        var found: String? = null
                        while (i >= 0 && found == null) {
                            (entries[i] as? GridEntry.Header)?.let { found = it.label }
                            i--
                        }
                        found
                    }
                )
            }
        }

        SelectionOverlay(
            vm = vm,
            vault = vault,
            scopeItems = { vm.shown.value },   // "Select all" follows the filter
            onSetupLock = onSetupLock,
            onCollage = onCollage,
            onJoin = onJoin,
            favoriteIds = favoriteIds,
            onSetFavorite = onSetFavorite
        )
    }
}