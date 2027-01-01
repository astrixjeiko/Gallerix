package com.astrix.gallerix.ui.albums

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.Album
import com.astrix.gallerix.data.AppSettings
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaFilter
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.PinnedAlbums
import com.astrix.gallerix.data.filterEmptyText
import com.astrix.gallerix.ui.components.FastScrollbar
import com.astrix.gallerix.ui.components.MediaFilterButton
import com.astrix.gallerix.ui.components.PrefetchThumbs
import com.astrix.gallerix.ui.components.PullRefresh
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.ScrollToTopPill
import com.astrix.gallerix.ui.components.Thumb
import com.astrix.gallerix.ui.components.dragToSelect
import com.astrix.gallerix.ui.components.hideBarOnScroll
import com.astrix.gallerix.ui.components.pinchToChangeColumns
import com.astrix.gallerix.ui.components.slideshowPool

@Composable
fun AlbumDetailScreen(
    vm: MediaViewModel,
    albumId: Long,
    onBack: () -> Unit,
    onOpen: (List<GalleryItem>, Int) -> Unit,
    onOpenFolder: (Album) -> Unit = {},
    settings: AppSettings = AppSettings(),
    onOpenTrash: () -> Unit = {},
    columns: Int = 4,
    onColumnsChange: (Int) -> Unit = {},
    onHideBar: (Boolean) -> Unit = {}
) {
    val all by vm.items.collectAsStateWithLifecycle()
    val tree by vm.tree.collectAsStateWithLifecycle()                // the folder itself: always found
    val albumTree by vm.albumTree.collectAsStateWithLifecycle()      // the albums as the filter shows them
    val filter by vm.albumFilter.collectAsStateWithLifecycle()
    val date by vm.albumDate.collectAsStateWithLifecycle()
    val trash by vm.trash.collectAsStateWithLifecycle()
    val album = tree.byId[albumId]
    // Everything in this folder (subfolders too): the filter sheet lists the years and months found in it
    val scopeItems = remember(all, album?.path) {
        if (album == null) emptyList() else all.filter { it.folderPath.startsWith(album.path, ignoreCase = true) }
    }
    val subAlbums = if (album == null) emptyList() else albumTree.children[album.path].orEmpty()
    // Only the files that sit directly in this album, and that the filter lets through
    val list = remember(all, album?.path, filter, date) {
        if (album == null) emptyList() else all.filter { it.folderPath == album.path && filter.accepts(it) && date.accepts(it) }
    }
    // The album slideshow (Settings): the albums inside this one take turns showing their pictures
    val slideshow = settings.slideshow
    val poolCache = remember(all, slideshow, filter, date) { HashMap<String, List<GalleryItem>>() }
    val poolFor: (Album) -> List<GalleryItem> = { sub ->
        if (!slideshow.enabled) emptyList()
        else poolCache.getOrPut(sub.path.lowercase()) { slideshowPool(all, sub.path, filter, slideshow, date) }
    }
    val name = album?.name ?: "Album"
    val selected by vm.selected.collectAsStateWithLifecycle()
    val selecting = selected.isNotEmpty()
    // Albums inside this folder can be selected too (long press), to pin or unpin them
    val albumSelection by vm.albumSelection.collectAsStateWithLifecycle()
    val albumSelecting = albumSelection.isNotEmpty()
    val gridState = rememberLazyGridState()

    // When the last thing in this album is moved or deleted the album is gone, so leave instead of showing an
    // empty page. Nothing happens for an album that was opened empty, or while a filter hides everything.
    var seenContent by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(album == null, list.isEmpty(), subAlbums.isEmpty(), filter, date) {
        val gone = album == null && tree.byId.isNotEmpty()
        val emptied = album != null && seenContent && list.isEmpty() && subAlbums.isEmpty() && filter == MediaFilter.ALL && !date.isOn
        if (list.isNotEmpty() || subAlbums.isNotEmpty()) seenContent = true
        if ((gone || emptied) && !leaving) {
            leaving = true
            onBack()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding()
                // Exactly the padding and height of the tabs' header (ScreenHeader: 20 dp at the sides), so the back
                // button lines up with the logo, the filter button with the one in the Albums tab, and the gap
                // under the header is the same
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp)
                .heightIn(min = 38.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // The same two buttons, in the same order, as in Recent and the Albums tab: Trash, then the filter
            RoundIconButton(
                icon = Icons.Outlined.Delete,
                description = "Trash",
                onClick = onOpenTrash,
                badge = trash.size
            )
            Spacer(Modifier.width(8.dp))
            MediaFilterButton(
                filter = filter, onPick = { vm.setAlbumFilter(it) },
                dateFilter = date, onPickDate = { vm.setAlbumDate(it) },
                scope = scopeItems
            )
        }

        // The grid has twice as many slots as photos per row: a photo takes 2, an album tile takes
        // `columns`, so two album tiles always fit side by side whatever the photo size.
        PullRefresh(vm, Modifier.weight(1f).fillMaxWidth(), enabled = !selecting && !albumSelecting) {
            // The filter matches nothing in this folder
            if (list.isEmpty() && subAlbums.isEmpty() && (filter != MediaFilter.ALL || date.isOn)) {
                Text(
                    filterEmptyText(filter, date),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp)
                )
            }
            // The grid starts with the album tiles and a title; the pictures come after them
            val photosFrom = if (subAlbums.isNotEmpty()) subAlbums.size + (if (list.isNotEmpty()) 1 else 0) else 0
            PrefetchThumbs(gridState, columns * 6) { list.getOrNull(it - photosFrom) }
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(columns * 2),
                // The first thing starts 9 dp under the header: the same place as Recent's first label (an album card
                // already has 4 dp of its own above it, hence 5)
                contentPadding = PaddingValues(
                    start = 20.dp, end = 20.dp,
                    // enough room above the first row for the soft top edge of the cards (a list cuts off
                    // anything that sticks out above it)
                    top = if (subAlbums.isNotEmpty()) 18.dp else 12.dp,
                    bottom = 120.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .pinchToChangeColumns(columns, onChange = onColumnsChange)
                    .hideBarOnScroll(onHideBar)
                    // one for the pictures and one for the folder tiles: the two are never selected together
                    .dragToSelect(
                        gridState, list, gridKey = { it.id }, id = { it.id },
                        selected = selected, onSelect = { vm.setSelection(it) },
                        enabled = !albumSelecting, bottomCovered = 120.dp
                    )
                    .dragToSelect(
                        gridState, subAlbums, gridKey = { "album_${it.id}" }, id = { it.path.lowercase() },
                        selected = albumSelection, onSelect = { vm.setAlbumSelection(it) },
                        enabled = !selecting, bottomCovered = 120.dp
                    )
            ) {
                if (subAlbums.isNotEmpty()) {
                    // Two album tiles per row. Same margins as the Albums tab: 16 dp at the screen edge and 16 dp
                    // between the tiles (4 dp grid gap + 6 + 6 dp), so the padding is on the inner sides only.
                    itemsIndexed(
                        subAlbums,
                        key = { _, album -> "album_${album.id}" },
                        span = { _, _ -> GridItemSpan(columns) }
                    ) { index, sub ->
                        val key = sub.path.lowercase()
                        val leftTile = index % 2 == 0
                        AlbumCard(
                            sub,
                            onClick = {
                                when {
                                    albumSelecting -> vm.toggleAlbumSelect(key)
                                    !selecting -> onOpenFolder(it)
                                    else -> {}
                                }
                            },
                            modifier = Modifier.padding(
                                start = if (leftTile) 0.dp else 6.dp,
                                end = if (leftTile) 6.dp else 0.dp,
                                bottom = 12.dp   // + the grid's 4 dp = the 16 dp between rows, like the Albums tab
                            ),
                            selectionMode = albumSelecting,
                            selected = key in albumSelection,
                            pinned = PinnedAlbums.isPinned(sub, settings.pinnedAlbums, settings.unpinnedAlbums),
                            slideshow = slideshow,
                            pool = poolFor(sub),
                            // Photos and albums are not selected together
                            onLongClick = { if (!selecting) vm.toggleAlbumSelect(key) }
                        )
                    }
                    if (list.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "media_title") {
                            SectionTitle("Photos & videos")
                        }
                    }
                }
                if (subAlbums.isEmpty() && list.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                        Text(
                            "Nothing here",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                }
                itemsIndexed(
                    list,
                    key = { _, item -> item.id },
                    span = { _, _ -> GridItemSpan(2) }
                ) { index, item ->
                    Thumb(
                        item = item,
                        onOpen = {
                            when {
                                albumSelecting -> {}   // finish with the albums first
                                selecting -> vm.toggleSelect(item.id)
                                else -> onOpen(list, index)
                            }
                        },
                        selectionMode = selecting,
                        selected = item.id in selected,
                        onLongClick = { if (!albumSelecting) vm.toggleSelect(item.id) }
                    )
                }
            }
            ScrollToTopPill(
                state = gridState,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
            )
            FastScrollbar(
                state = gridState,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, bottom = 120.dp)
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 2.dp, top = 10.dp, bottom = 4.dp)
    )
}