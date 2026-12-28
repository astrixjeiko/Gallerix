package com.astrix.gallerix.ui.recent

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import kotlinx.coroutines.launch
import kotlin.math.abs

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
    // the masonry view ("original shapes") has its own grid
    val masonryState = rememberLazyStaggeredGridState(
        initialFirstVisibleItemIndex = vm.recentScrollIndex,
        initialFirstVisibleItemScrollOffset = vm.recentScrollOffset
    )
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("recent_view", Context.MODE_PRIVATE) }
    var originalShapes by remember { mutableStateOf(prefs.getBoolean("original_shapes", false)) }
    LaunchedEffect(gridState, masonryState, originalShapes) {
        snapshotFlow {
            if (originalShapes) masonryState.firstVisibleItemIndex to masonryState.firstVisibleItemScrollOffset
            else gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }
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
    // wider cells need a little more detail than the small squares
    val thumbSize = if (originalShapes) 384 else 256
    // Android's size information is missing or wrong for a few files: the loaded picture tells the truth
    val realShapes = remember { mutableStateMapOf<Long, Float>() }
    // Choosing a different filter starts again from the top. The first run (when the screen opens, including
    // coming back from the viewer) must NOT scroll, or the position would be lost.
    val firstRun = remember { booleanArrayOf(true) }
    LaunchedEffect(filter, date) {
        if (firstRun[0]) firstRun[0] = false
        else {
            gridState.scrollToItem(0)
            masonryState.scrollToItem(0)
        }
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
                        // stay at the same pictures in the other view
                        val at = if (originalShapes) masonryState.firstVisibleItemIndex else gridState.firstVisibleItemIndex
                        originalShapes = !originalShapes
                        scope.launch {
                            if (originalShapes) masonryState.scrollToItem(at) else gridState.scrollToItem(at)
                        }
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
            Box(
                Modifier.weight(1f).fillMaxWidth().pullToRefresh(
                    isRefreshing = refreshing, state = pull, enabled = !selecting,
                    onRefresh = { vm.forceRefresh() }
                )
            ) {
                // one date label and one picture, shared by both views
                val header: @Composable (GridEntry.Header) -> Unit = { entry ->
                    val group = sections[entry.key].orEmpty()
                    DateLabel(
                        entry.label, entry.count,
                        first = entry === entries.firstOrNull(),
                        selected = group.isNotEmpty() && group.all { it.id in selected },
                        onSelect = { vm.toggleGroup(group) }
                    )
                }
                val picture: @Composable (GalleryItem) -> Unit = { item ->
                    Thumb(
                        item = item,
                        // While selecting, a tap adds or removes instead of opening
                        onOpen = { if (selecting) vm.toggleSelect(item.id) else onOpen(item) },
                        selectionMode = selecting,
                        selected = item.id in selected,
                        onLongClick = { vm.toggleSelect(item.id) },
                        shape = if (originalShapes) realShapes[item.id] ?: item.shape else null,
                        thumbSize = thumbSize,
                        onShape = if (!originalShapes) null else { real ->
                            val used = realShapes[item.id] ?: item.shape
                            if (abs(real / used - 1f) > .05f) realShapes[item.id] = real
                        }
                    )
                }
                // The thumbnails a few rows ahead are loaded before you get to them
                val itemAt = { index: Int -> (entries.getOrNull(index) as? GridEntry.Media)?.item }
                // Extra room at the bottom so the floating bars never hide the last row
                val padding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = TabBarClearance)
                val gestures = Modifier
                    .fillMaxSize()
                    .hideBarOnScroll(onHideBar)
                    .pinchToChangeColumns(columns, onChange = onColumnsChange)

                if (originalShapes) {
                    PrefetchThumbs(masonryState, columns * 6, thumbSize, itemAt)
                    // where a point falls among the masonry cells, for drag-to-select
                    val density = LocalDensity.current
                    val cellAt: (Offset) -> Any? = { point ->
                        val info = masonryState.layoutInfo
                        val cells = info.visibleItemsInfo
                        val left = with(density) { 20.dp.toPx() } - (cells.minOfOrNull { it.offset.x } ?: 0)
                        val x = point.x - left
                        val y = point.y + info.viewportStartOffset
                        cells.firstOrNull {
                            x >= it.offset.x && x < it.offset.x + it.size.width &&
                                    y >= it.offset.y && y < it.offset.y + it.size.height
                        }?.key
                    }
                    LazyVerticalStaggeredGrid(
                        state = masonryState,
                        columns = StaggeredGridCells.Fixed(columns),
                        contentPadding = padding,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalItemSpacing = 6.dp,
                        modifier = gestures.dragToSelect(
                            masonryState, mediaEntries, gridKey = { it.key }, id = { it.item.id },
                            selected = selected, onSelect = { vm.setSelection(it) },
                            bottomCovered = TabBarClearance, cellAt = cellAt
                        )
                    ) {
                        items(
                            items = entries,
                            key = { it.key },
                            span = {
                                if (it is GridEntry.Header) StaggeredGridItemSpan.FullLine
                                else StaggeredGridItemSpan.SingleLane
                            },
                            contentType = { if (it is GridEntry.Header) 0 else 1 }
                        ) { entry ->
                            when (entry) {
                                is GridEntry.Header -> header(entry)
                                is GridEntry.Media -> picture(entry.item)
                            }
                        }
                    }
                } else {
                    PrefetchThumbs(gridState, columns * 6, thumbSize, itemAt)
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(columns),
                        contentPadding = padding,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = gestures.dragToSelect(
                            gridState, mediaEntries, gridKey = { it.key }, id = { it.item.id },
                            selected = selected, onSelect = { vm.setSelection(it) },
                            bottomCovered = TabBarClearance
                        )
                    ) {
                        items(
                            items = entries,
                            key = { it.key },
                            span = { e -> if (e is GridEntry.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1) },
                            contentType = { if (it is GridEntry.Header) 0 else 1 }
                        ) { entry ->
                            when (entry) {
                                is GridEntry.Header -> header(entry)
                                is GridEntry.Media -> picture(entry.item)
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

                val pillPlace = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
                if (originalShapes) ScrollToTopPill(masonryState, pillPlace) { onHideBar(false) }   // bring the tab bar back
                else ScrollToTopPill(gridState, pillPlace) { onHideBar(false) }

                PullToRefreshDefaults.Indicator(
                    state = pull, isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = MaterialTheme.colorScheme.background,
                    color = MaterialTheme.gallerix.accent
                )

                // Fast-scroll handle. The bubble shows the date section you are passing.
                val barPlace = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, bottom = TabBarClearance)
                // The nearest date header at or above this position
                val dateAt = { index: Int ->
                    var i = index.coerceAtMost(entries.lastIndex)
                    var found: String? = null
                    while (i >= 0 && found == null) {
                        (entries[i] as? GridEntry.Header)?.let { found = it.label }
                        i--
                    }
                    found
                }
                if (originalShapes) FastScrollbar(state = masonryState, modifier = barPlace, label = dateAt)
                else FastScrollbar(state = gridState, modifier = barPlace, label = dateAt)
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