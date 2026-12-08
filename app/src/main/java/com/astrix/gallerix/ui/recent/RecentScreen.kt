package com.astrix.gallerix.ui.recent

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.GridEntry
import com.astrix.gallerix.data.MediaFilter
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.components.DateLabel
import com.astrix.gallerix.ui.components.FastScrollbar
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.ScrollToTopPill
import com.astrix.gallerix.ui.components.ScreenHeader
import com.astrix.gallerix.ui.components.TabBarClearance
import com.astrix.gallerix.ui.components.Thumb
import com.astrix.gallerix.ui.components.hideBarOnScroll
import com.astrix.gallerix.ui.components.pinchToChangeColumns
import com.astrix.gallerix.ui.selection.SelectionOverlay
import com.astrix.gallerix.ui.theme.PillViolet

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
    onHideBar: (Boolean) -> Unit = {},
    onOpen: (GalleryItem) -> Unit = {}
) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val allItems by vm.items.collectAsStateWithLifecycle()
    var filterMenu by remember { mutableStateOf(false) }
    val selected by vm.selected.collectAsStateWithLifecycle()
    val selecting = selected.isNotEmpty()
    val trash by vm.trash.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()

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
    // A new filter starts again from the top
    LaunchedEffect(filter) { gridState.scrollToItem(0) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("Recent") {
                // Filter: show everything, or only photos, videos or GIFs
                Box {
                    RoundIconButton(
                        icon = Icons.Outlined.FilterList,
                        description = "Filter",
                        onClick = { filterMenu = true },
                        // Violet while a filter is on, so you can see that not everything is shown
                        tint = if (filter == MediaFilter.ALL) MaterialTheme.colorScheme.onSurface else PillViolet
                    )
                    DropdownMenu(expanded = filterMenu, onDismissRequest = { filterMenu = false }) {
                        for (option in MediaFilter.entries) {
                            val picked = option == filter
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                leadingIcon = { Icon(filterIcon(option), null) },
                                trailingIcon = { if (picked) Icon(Icons.Filled.Check, "Selected") },
                                onClick = {
                                    filterMenu = false
                                    vm.setFilter(option)
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                RoundIconButton(
                    icon = Icons.Outlined.Delete,
                    description = "Trash",
                    onClick = onOpenTrash,
                    badge = trash.size
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    // Extra room at the bottom so the floating bars never hide the last row
                    contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp, top = 0.dp, bottom = TabBarClearance
                    ),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .hideBarOnScroll(onHideBar)
                        .pinchToChangeColumns(columns, onChange = onColumnsChange)
                ) {
                    items(
                        items = entries,
                        key = { it.key },
                        span = { e ->
                            if (e is GridEntry.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1)
                        },
                        contentType = { if (it is GridEntry.Header) 0 else 1 }
                    ) { entry ->
                        when (entry) {
                            is GridEntry.Header -> {
                                val group = sections[entry.key].orEmpty()
                                DateLabel(
                                    entry.label, entry.count,
                                    first = entry === entries.firstOrNull(),
                                    selected = group.isNotEmpty() && group.all { it.id in selected },
                                    onSelect = { vm.toggleGroup(group) }
                                )
                            }
                            is GridEntry.Media -> {
                                val item = entry.item
                                Thumb(
                                    item = item,
                                    // While selecting, a tap adds or removes instead of opening
                                    onOpen = { if (selecting) vm.toggleSelect(item.id) else onOpen(item) },
                                    selectionMode = selecting,
                                    selected = item.id in selected,
                                    onLongClick = { vm.toggleSelect(item.id) }
                                )
                            }
                        }
                    }
                }

                // The filter matches nothing
                if (entries.isEmpty() && filter != MediaFilter.ALL && allItems.isNotEmpty()) {
                    Text(
                        filter.emptyText,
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
            onJoin = onJoin
        )
    }
}
private fun filterIcon(filter: MediaFilter): ImageVector = when (filter) {
    MediaFilter.ALL -> Icons.Outlined.GridView
    MediaFilter.PHOTOS -> Icons.Outlined.Image
    MediaFilter.VIDEOS -> Icons.Outlined.Videocam
    MediaFilter.GIFS -> Icons.Outlined.Gif
}