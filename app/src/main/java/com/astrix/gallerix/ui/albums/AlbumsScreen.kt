package com.astrix.gallerix.ui.albums

import android.annotation.SuppressLint
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.astrix.gallerix.data.SlideshowSettings
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.data.filterEmptyText
import com.astrix.gallerix.ui.components.AlbumThumbnail
import com.astrix.gallerix.ui.components.DragHandle
import com.astrix.gallerix.ui.components.FastScrollbar
import com.astrix.gallerix.ui.components.MediaFilterButton
import com.astrix.gallerix.ui.components.NeuChip
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.PullRefresh
import com.astrix.gallerix.ui.components.ReorderableColumn
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.SafeThumbnail
import com.astrix.gallerix.ui.components.ScreenHeader
import com.astrix.gallerix.ui.components.dragToSelect
import com.astrix.gallerix.ui.components.hideBarOnScroll
import com.astrix.gallerix.ui.components.itemsLabel
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.theme.gallerix

/**
 * Albums tab. From the top: the Favorites card, the Pinned albums (a compact list that fades out with a
 * "Show more" button), then every album as a card. Collections (a folder that holds other albums) show a
 * small mosaic of the albums inside.
 *
 * grouped = true: top-level folders, and folders that hold other albums show up as collections.
 * grouped = false: one flat list of every album.
 * The header has Trash, the filter and Search. Long press an album to select several and pin, unpin or hide them.
 */
@Composable
fun AlbumsScreen(
    vm: MediaViewModel,
    settings: AppSettings,
    onSetPinned: (Collection<String>, Boolean) -> Unit,
    onReorderPinned: (List<String>) -> Unit = {},
    vault: VaultViewModel,
    onSetupLock: () -> Unit,
    onOpenTrash: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenFavorites: () -> Unit = {},
    onHideBar: (Boolean) -> Unit = {},      // true while scrolling down: the tab bar slides away, like in Recent
    grouped: Boolean = true,
    onOpenAlbum: (Album) -> Unit
) {
    // The albums as they look with the filter (all / photos / videos / GIFs): counts and covers follow it
    val filter by vm.albumFilter.collectAsStateWithLifecycle()
    val date by vm.albumDate.collectAsStateWithLifecycle()
    val trash by vm.trash.collectAsStateWithLifecycle()
    val flat by vm.albumFlat.collectAsStateWithLifecycle()
    val tree by vm.albumTree.collectAsStateWithLifecycle()
    val allItems by vm.items.collectAsStateWithLifecycle()
    val top = remember(tree) { tree.children[""].orEmpty() }
    val selection by vm.albumSelection.collectAsStateWithLifecycle()
    val selecting = selection.isNotEmpty()
    val albums = if (grouped) top else flat
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // The hearted photos and videos (the library is already sorted the way Settings says)
    val favorites = remember(allItems, settings.favoriteIds) {
        allItems.filter { it.id.toString() in settings.favoriteIds }
    }

    // The album slideshow (Settings): which pictures each album cycles through. Worked out once per album, only when needed.
    val slideshow = settings.slideshow
    val poolCache = remember(allItems, slideshow.enabled, slideshow.count, slideshow.videos, slideshow.gifs, filter, date) {
        HashMap<String, List<GalleryItem>>()
    }
    val poolFor: (Album) -> List<GalleryItem> = { album ->
        if (!slideshow.enabled) emptyList()
        else poolCache.getOrPut(album.path.lowercase()) {
            val prefix = album.path.lowercase()
            sampleEvenly(
                allItems.filter {
                    filter.accepts(it) && date.accepts(it) && (slideshow.videos || !it.isVideo) && (slideshow.gifs || !it.isGif) &&
                            it.folderPath.lowercase().startsWith(prefix)
                },
                slideshow.count
            )
        }
    }
    val favoritePool = remember(favorites, slideshow.enabled, slideshow.count, slideshow.videos, slideshow.gifs) {
        if (!slideshow.enabled) emptyList()
        else sampleEvenly(favorites.filter { (slideshow.videos || !it.isVideo) && (slideshow.gifs || !it.isGif) }, slideshow.count)
    }

    // Pinned albums, ordered like the photos (Settings > Sorting)
    val pinned = remember(tree, settings.pinnedAlbums, settings.unpinnedAlbums, settings.pinnedOrder, settings.sortBy, settings.sortDescending, grouped) {
        PinnedAlbums.resolve(
            tree, settings.pinnedAlbums, settings.unpinnedAlbums,
            settings.sortBy, settings.sortDescending, flatten = !grouped,
            order = settings.pinnedOrder
        )
    }
    // Two pinned folders with the same name (for example two "Screenshots"): say where each one is
    val sameName = remember(pinned) {
        pinned.groupBy { it.name.lowercase() }.filter { it.value.size > 1 }.keys
    }
    fun isPinned(album: Album) = PinnedAlbums.isPinned(album, settings.pinnedAlbums, settings.unpinnedAlbums)
    fun parentOf(album: Album): String? =
        album.path.removeSuffix("/").substringBeforeLast('/', "").substringAfterLast('/').ifEmpty { null }

    val open: (Album) -> Unit = { album ->
        if (selecting) vm.toggleAlbumSelect(album.path.lowercase()) else onOpenAlbum(album)
    }
    val startSelecting: (Album) -> Unit = { album -> vm.toggleAlbumSelect(album.path.lowercase()) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("Albums") {
                RoundIconButton(
                    icon = Icons.Outlined.Delete,
                    description = "Trash",
                    onClick = onOpenTrash,
                    badge = trash.size
                )
                Spacer(Modifier.width(10.dp))
                MediaFilterButton(
                    filter = filter, onPick = { vm.setAlbumFilter(it) },
                    dateFilter = date, onPickDate = { vm.setAlbumDate(it) },
                    scope = allItems
                )
                Spacer(Modifier.width(10.dp))
                RoundIconButton(
                    icon = Icons.Outlined.Search,
                    description = "Search",
                    onClick = onOpenSearch
                )
            }
            // where the grid is on screen, so dragging a pinned album near its top or bottom edge scrolls it
            var gridBounds by remember { mutableStateOf(0f to 0f) }
            var gridOrigin by remember { mutableStateOf(Offset.Zero) }
            // where each Pinned tile is on screen, for drag-to-select
            val pinnedBounds = remember { HashMap<String, Rect>() }
            PullRefresh(
                vm,
                enabled = !selecting,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned {
                        val top = it.positionInWindow().y
                        gridBounds = top to (top + it.size.height)
                        gridOrigin = it.positionInWindow()
                    }
            ) {
                val gridState = rememberLazyGridState()
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(
                        start = 20.dp, end = 20.dp,
                        top = 8.dp,
                        bottom = 100.dp + navBottom
                    ),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .hideBarOnScroll(onHideBar)
                        .dragToSelect(
                            gridState, albums, gridKey = { it.id }, id = { it.path.lowercase() },
                            selected = selection, onSelect = { vm.setAlbumSelection(it) },
                            bottomCovered = 100.dp + navBottom
                        )
                        // the Pinned tiles share one grid cell, so they are found by their own positions
                        .dragToSelect(
                            gridState, pinned, gridKey = { it.path.lowercase() }, id = { it.path.lowercase() },
                            selected = selection, onSelect = { vm.setAlbumSelection(it) },
                            bottomCovered = 100.dp + navBottom,
                            cellAt = { point ->
                                val at = point + gridOrigin
                                pinnedBounds.entries.firstOrNull { it.value.contains(at) }?.key
                            }
                        )
                ) {
                    item(key = "favorites_card", span = { GridItemSpan(maxLineSpan) }) {
                        FavoritesCard(
                            count = favorites.size, cover = favorites.firstOrNull(), onClick = onOpenFavorites,
                            pool = favoritePool, slideshow = slideshow
                        )
                    }
                    if (pinned.isNotEmpty()) {
                        item(key = "pinned_section", span = { GridItemSpan(maxLineSpan) }) {
                            PinnedSection(
                                pinned = pinned,
                                tileBounds = pinnedBounds,
                                selection = selection,
                                selecting = selecting,
                                hintFor = { if (it.name.lowercase() in sameName) parentOf(it) else null },
                                onClick = open,
                                onLongClick = startSelecting,
                                onReorder = onReorderPinned,
                                onScrollBy = { gridState.scrollBy(it) },
                                gridViewport = { gridBounds },
                                slideshow = slideshow,
                                poolFor = poolFor,
                                onUnpin = { onSetPinned(listOf(it.path), false) }
                            )
                        }
                    }
                    item(key = "all_albums_title", span = { GridItemSpan(maxLineSpan) }) {
                        SectionHeader("All albums", "${albums.size} ${if (albums.size == 1) "album" else "albums"}")
                    }
                    items(albums, key = { it.id }) { album ->
                        AlbumCard(
                            album, open,
                            // In the flat list, say which folder an album lives in
                            hint = if (grouped) null
                            else album.path.removeSuffix("/").substringBeforeLast('/', "").ifEmpty { null },
                            selectionMode = selecting,
                            selected = album.path.lowercase() in selection,
                            pinned = isPinned(album),
                            onLongClick = startSelecting,
                            slideshow = slideshow,
                            pool = poolFor(album),
                            subCovers = if (album.subfolders > 0)
                                tree.children[album.path].orEmpty().take(4).map { it.cover }
                            else emptyList(),
                            // each picture of the mosaic cycles through its own album's pictures
                            subPools = if (album.subfolders > 0 && slideshow.enabled)
                                tree.children[album.path].orEmpty().take(4).map { poolFor(it) }
                            else emptyList()
                        )
                    }
                }
                FastScrollbar(state = gridState, modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, bottom = 100.dp + navBottom))
            }
        }

        // The filter matches no album
        if (albums.isEmpty() && (filter != MediaFilter.ALL || date.isOn)) {
            Text(
                filterEmptyText(filter, date),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center).padding(32.dp)
            )
        }

        AlbumSelectionOverlay(
            vm = vm,
            vault = vault,
            settings = settings,
            onSetPinned = onSetPinned,
            scopeAlbums = { albums },
            onSetupLock = onSetupLock
        )
    }
}

/** "ALL ALBUMS ............ 6 albums" */
@Composable
private fun SectionHeader(title: String, trailing: String) {
    val x = MaterialTheme.gallerix
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title.uppercase(), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp, color = x.textTertiary, modifier = Modifier.weight(1f)
        )
        Text(trailing, fontSize = 11.sp, lineHeight = 14.sp, color = x.textTertiary)
    }
}

// ------------------------------------------------------------------ favorites

/** The wide card at the top: the newest favorite, how many there are, and a chevron. */
@Composable
private fun FavoritesCard(
    count: Int,
    cover: GalleryItem?,
    onClick: () -> Unit,
    pool: List<GalleryItem> = emptyList(),
    slideshow: SlideshowSettings = SlideshowSettings()
) {
    val x = MaterialTheme.gallerix
    val shape = RoundedCornerShape(26.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .neuRaised(26.dp, NeuDepth.Card)
            .clip(shape)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(60.dp)) {
            if (cover != null) {
                AlbumThumbnail(
                    cover = cover, pool = pool, config = slideshow, seed = 7,
                    size = 200, contentDescription = "Favorites",
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))
                )
            } else {
                Box(Modifier.fillMaxSize().neuInset(16.dp))
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .size(20.dp)
                    .background(Color(0xE6111317), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Favorite, null, tint = Color(0xFFF3F4F6), modifier = Modifier.size(11.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Favorites", fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                NeuChip("FAV")
            }
            Text(
                when (count) {
                    0 -> "Tap the heart on a photo or video"
                    1 -> "1 liked item"
                    else -> "${java.text.NumberFormat.getInstance().format(count)} liked items"
                },
                fontSize = 12.sp, lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        Box(Modifier.size(38.dp).neuRaised(999.dp, NeuDepth.Button), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = x.accent, modifier = Modifier.size(20.dp))
        }
    }
}

// ------------------------------------------------------------------ pinned

/** The compact Pinned list: two per row, the first rows in full, the next one fading out under "Show more". */
@Composable
private fun PinnedSection(
    pinned: List<Album>,
    tileBounds: MutableMap<String, Rect>,
    selection: Set<String>,
    selecting: Boolean,
    hintFor: (Album) -> String?,
    onClick: (Album) -> Unit,
    onLongClick: (Album) -> Unit,
    onReorder: (List<String>) -> Unit,
    onScrollBy: (suspend (Float) -> Float)? = null,
    gridViewport: (() -> Pair<Float, Float>)? = null,
    slideshow: SlideshowSettings = SlideshowSettings(),
    poolFor: (Album) -> List<GalleryItem> = { emptyList() },
    onUnpin: (Album) -> Unit = {}
) {
    val background = MaterialTheme.colorScheme.background
    var expanded by rememberSaveable { mutableStateOf(false) }
    var arranging by rememberSaveable { mutableStateOf(false) }
    // nothing to arrange with fewer than two, and not while albums are being selected
    val showArrange = arranging && pinned.size >= 2 && !selecting
    val rows = remember(pinned) { pinned.chunked(2) }
    val needsMore = rows.size > 2
    val collapsed = needsMore && !expanded
    val visible = if (collapsed) rows.take(3) else rows

    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (pinned.size >= 2) 32.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) { SectionHeader("Pinned", "${pinned.size} pinned") }
            if (pinned.size >= 2 && !selecting) {
                Spacer(Modifier.width(12.dp))
                if (showArrange) MoreButton("Done", Icons.Filled.Check) { arranging = false }
                else MoreButton("Rearrange", Icons.Filled.KeyboardArrowDown) { arranging = true; expanded = true }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (showArrange) {
            // One album per row. Hold the grip on the left and drag a row up or down; the new order is saved when you let go.
            ReorderableColumn(
                items = pinned,
                key = { it.path.lowercase() },
                onReorder = { list -> onReorder(list.map { it.path.lowercase() }) },
                spacing = 12.dp,
                scrollBy = onScrollBy,
                viewport = gridViewport,
                bottomGuard = 110.dp          // the floating tab bar covers the bottom of the list
            ) { album, handle, dragging ->
                ArrangeRow(album = album, hint = hintFor(album), handle = handle, dragging = dragging, onUnpin = { onUnpin(album) })
            }
        } else Box {
            Column(
                // a little room under the last row, covered by the fade, so its shadow never shows below it
                Modifier.fillMaxWidth().padding(bottom = if (collapsed) 20.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                visible.forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        pair.forEach { album ->
                            key(album.path) {
                                val id = album.path.lowercase()
                                DisposableEffect(id) { onDispose { tileBounds.remove(id) } }
                                PinnedTile(
                                    album, onClick, onLongClick,
                                    modifier = Modifier.weight(1f)
                                        .onGloballyPositioned { tileBounds[id] = it.boundsInWindow() },
                                    hint = hintFor(album),
                                    selectionMode = selecting,
                                    selected = id in selection,
                                    slideshow = slideshow,
                                    pool = poolFor(album)
                                )
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            if (collapsed) {
                // The fade is a gradient into the screen colour laid over the last row. (A see-through fade
                // would cut the tiles' soft shadows off at the edge of the list.)
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.56f to Color.Transparent,
                                0.88f to background,
                                1f to background
                            )
                        )
                )
                MoreButton("Show more", Icons.Filled.KeyboardArrowDown, Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)) {
                    expanded = true
                }
            }
        }
        // "Show less" belongs to the compact list, so it is not shown while rearranging
        if (needsMore && expanded && !showArrange) {
            Box(Modifier.fillMaxWidth().padding(top = 14.dp), contentAlignment = Alignment.Center) {
                MoreButton("Show less", Icons.Filled.KeyboardArrowUp) { expanded = false }
            }
        }
    }
}

/** One row in Rearrange mode: a grip on the left, then the album. It lifts (a deeper shadow) while it is dragged. */
@Composable
private fun ArrangeRow(
    album: Album,
    hint: String?,
    @SuppressLint("ModifierParameter") handle: Modifier,
    dragging: Boolean,
    onUnpin: () -> Unit
) {
    val x = MaterialTheme.gallerix
    Row(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .neuRaised(22.dp, if (dragging) NeuDepth.Dock else NeuDepth.Button)
            .padding(start = 4.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DragHandle(handle)
        SafeThumbnail(
            item = album.cover, size = 120, contentDescription = album.name,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(album.name, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (hint != null) "$hint \u2022 ${itemsLabel(album.count)}" else itemsLabel(album.count),
                fontSize = 11.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        // take the pin off (it can be undone from the bar that appears at the bottom)
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(36.dp)
                .neuRaised(999.dp, NeuDepth.Button)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onUnpin
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Close, "Unpin ${album.name}", tint = x.textTertiary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun MoreButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val x = MaterialTheme.gallerix
    Row(
        modifier
            .neuRaised(999.dp, NeuDepth.Button)
            .clip(CircleShape)
            .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(text, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = x.accent)
        Icon(icon, null, tint = x.accent, modifier = Modifier.size(16.dp))
    }
}

/** One small pinned album: its picture, name and count, and a pin. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedTile(
    album: Album,
    onClick: (Album) -> Unit,
    onLongClick: (Album) -> Unit,
    modifier: Modifier = Modifier,
    hint: String?,
    selectionMode: Boolean,
    selected: Boolean,
    slideshow: SlideshowSettings = SlideshowSettings(),
    pool: List<GalleryItem> = emptyList()
) {
    val x = MaterialTheme.gallerix
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier
            .height(56.dp)
            .neuRaised(20.dp, NeuDepth.Button)
            .then(if (selected) Modifier.border(1.5.dp, x.accent, shape) else Modifier)
            .clip(shape)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onClick(album) },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick(album)
                }
            )
            .padding(start = 10.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumThumbnail(
            cover = album.cover, pool = pool, config = slideshow, seed = album.path.hashCode(),
            size = 120, contentDescription = album.name,
            modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(album.name, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (hint != null) "$hint \u2022 ${itemsLabel(album.count)}" else itemsLabel(album.count),
                fontSize = 10.sp, lineHeight = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (selectionMode) {
            Box(
                Modifier.size(18.dp).then(if (selected) Modifier.background(x.accent, CircleShape) else Modifier.neuInset(999.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (selected) Icon(Icons.Filled.Check, null, tint = x.onAccent, modifier = Modifier.size(11.dp))
            }
        } else {
            Icon(Icons.Outlined.PushPin, "Pinned", tint = x.textTertiary, modifier = Modifier.size(13.dp))
        }
    }
}

// ------------------------------------------------------------------ album card

/** "3 albums" / "1 album" */
private fun albumsLabel(n: Int) = if (n == 1) "1 album" else "$n albums"

/**
 * One album card. A card that holds other albums is a collection: its picture is a small mosaic of the
 * albums inside ([subCovers]), and the line under the name starts with how many albums it holds.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumCard(
    album: Album,
    onClick: (Album) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    pinned: Boolean = false,
    onLongClick: ((Album) -> Unit)? = null,
    subCovers: List<GalleryItem> = emptyList(),
    slideshow: SlideshowSettings = SlideshowSettings(),
    pool: List<GalleryItem> = emptyList(),
    subPools: List<List<GalleryItem>> = emptyList()
) {
    val x = MaterialTheme.gallerix
    val haptic = LocalHapticFeedback.current
    // A selected album shrinks a little, like a selected photo
    val scale by animateFloatAsState(if (selected) 0.95f else 1f, label = "albumScale")
    // Touch feedback: the card dips a little
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, tween(110), label = "albumPress")
    val isCollection = album.subfolders > 0
    val shape = RoundedCornerShape(26.dp)

    Column(
        modifier
            .graphicsLayer {
                val s = scale * (1f - 0.025f * press)
                scaleX = s; scaleY = s
            }
            .fillMaxWidth()
            .neuRaised(26.dp, NeuDepth.Card)
            .then(if (selected) Modifier.border(2.dp, x.accent, shape) else Modifier)
            .clip(shape)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = { onClick(album) },
                onLongClick = onLongClick?.let { callback ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        callback(album)
                    }
                }
            )
            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 14.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (isCollection && subCovers.size >= 2) {
                // A mosaic of the albums inside: 2 pictures side by side, 3 (one tall + two small) or 4 (2 x 2).
                // The divider lines use the card's own colour, so they look like part of the card.
                val gap = 3.dp
                val mosaic = subCovers.take(4)
                @Composable
                fun Tile(index: Int, modifier: Modifier) {
                    val cover = mosaic[index]
                    Box(modifier.background(MaterialTheme.colorScheme.surface)) {
                        AlbumThumbnail(
                            cover = cover,
                            pool = subPools.getOrNull(index).orEmpty(),
                            config = slideshow,
                            seed = cover.id.hashCode() + index * 7919,
                            size = 200, contentDescription = null,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(x.cardTop, x.cardBottom)))
                ) {
                    when (mosaic.size) {
                        2 -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            Tile(0, Modifier.weight(1f).fillMaxHeight())
                            Tile(1, Modifier.weight(1f).fillMaxHeight())
                        }
                        3 -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            Tile(0, Modifier.weight(1f).fillMaxHeight())
                            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                                Tile(1, Modifier.weight(1f).fillMaxWidth())
                                Tile(2, Modifier.weight(1f).fillMaxWidth())
                            }
                        }
                        else -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
                            for (r in 0..1) {
                                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                                    Tile(r * 2, Modifier.weight(1f).fillMaxHeight())
                                    Tile(r * 2 + 1, Modifier.weight(1f).fillMaxHeight())
                                }
                            }
                        }
                    }
                }
            } else {
                AlbumThumbnail(
                    cover = album.cover, pool = pool, config = slideshow, seed = album.path.hashCode(),
                    size = 400, contentDescription = album.name,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // Top left: a tick circle while selecting, otherwise a small pin if the album is pinned
            if (selectionMode) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(22.dp)
                        .background(if (selected) x.accent else Color(0x99111317), CircleShape)
                        .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) Icon(Icons.Filled.Check, null, tint = x.onAccent, modifier = Modifier.size(14.dp))
                }
            } else if (pinned) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(22.dp)
                        .background(Color(0xB3111317), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.PushPin, "Pinned", tint = Color(0xFFF3F4F6), modifier = Modifier.size(12.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            album.name,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Row(
            // A fixed height, so a collection (which has an "N albums" tag) is as tall as a plain album
            Modifier.padding(start = 4.dp, end = 4.dp, top = 3.dp).height(22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isCollection) NeuChip(albumsLabel(album.subfolders))
            Text(
                if (hint != null && !isCollection) "$hint \u2022 ${itemsLabel(album.count)}" else itemsLabel(album.count),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** [count] pictures spread evenly through the list (so an album's pictures are not all from the same day). */
private fun sampleEvenly(list: List<GalleryItem>, count: Int): List<GalleryItem> =
    if (list.size <= count) list else List(count) { list[(it * list.size.toLong() / count).toInt()] }