package com.astrix.gallerix.ui.albums

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.Album
import com.astrix.gallerix.data.AppSettings
import com.astrix.gallerix.data.PinnedAlbums
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.FastScrollbar
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.ScrollToTopPill
import com.astrix.gallerix.ui.components.Thumb
import com.astrix.gallerix.ui.components.pinchToChangeColumns

@Composable
fun AlbumDetailScreen(
    vm: MediaViewModel,
    albumId: Long,
    onBack: () -> Unit,
    onOpen: (List<GalleryItem>, Int) -> Unit,
    onOpenFolder: (Album) -> Unit = {},
    onHide: () -> Unit = {},
    settings: AppSettings = AppSettings(),
    columns: Int = 4,
    onColumnsChange: (Int) -> Unit = {}
) {
    val all by vm.items.collectAsStateWithLifecycle()
    val tree by vm.tree.collectAsStateWithLifecycle()
    val album = tree.byId[albumId]
    val subAlbums = if (album == null) emptyList() else tree.children[album.path].orEmpty()
    // Only the files that sit directly in this album
    val list = remember(all, album?.path) {
        if (album == null) emptyList() else all.filter { it.folderPath == album.path }
    }
    val name = album?.name ?: "Album"
    // "Albums / DCIM" : the albums above this one
    val crumbs = remember(album?.path) {
        val parents = album?.path?.split('/')?.filter { it.isNotEmpty() }?.dropLast(1).orEmpty()
        (listOf("Albums") + parents).joinToString(" / ")
    }
    val selected by vm.selected.collectAsStateWithLifecycle()
    val selecting = selected.isNotEmpty()
    // Albums inside this folder can be selected too (long press), to pin or unpin them
    val albumSelection by vm.albumSelection.collectAsStateWithLifecycle()
    val albumSelecting = albumSelection.isNotEmpty()
    val gridState = rememberLazyGridState()

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (albumSelecting) {
                RoundIconButton(Icons.Outlined.Close, "Cancel selecting", { vm.clearAlbumSelection() })
                Spacer(Modifier.width(12.dp))
                Text(
                    "${albumSelection.size} selected",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    modifier = Modifier.weight(1f)
                )
            } else {
                RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        crumbs,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClick = onBack)
                    )
                    Text(
                        name,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                RoundIconButton(Icons.Outlined.VisibilityOff, "Hide in Vault", onHide)
            }
        }

        // The grid has twice as many slots as photos per row: a photo takes 2, an album tile takes
        // `columns`, so two album tiles always fit side by side whatever the photo size.
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(columns * 2),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 120.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .pinchToChangeColumns(columns, onChange = onColumnsChange)
            ) {
                if (subAlbums.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "albums_title") {
                        SectionTitle("Albums")
                    }
                    items(subAlbums, key = { "album_${it.id}" }, span = { GridItemSpan(columns) }) { sub ->
                        val key = sub.path.lowercase()
                        AlbumCard(
                            sub,
                            onClick = {
                                when {
                                    albumSelecting -> vm.toggleAlbumSelect(key)
                                    !selecting -> onOpenFolder(it)
                                    else -> {}
                                }
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                            selectionMode = albumSelecting,
                            selected = key in albumSelection,
                            pinned = PinnedAlbums.isPinned(sub, settings.pinnedAlbums, settings.unpinnedAlbums),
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