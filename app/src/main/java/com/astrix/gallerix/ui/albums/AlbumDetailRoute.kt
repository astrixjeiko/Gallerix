package com.astrix.gallerix.ui.albums

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.Album
import com.astrix.gallerix.data.AppSettings
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.selection.SelectionOverlay

@Composable
fun AlbumDetailRoute(
    vm: MediaViewModel,
    vault: VaultViewModel,
    albumId: Long,
    onBack: () -> Unit,
    onOpen: (List<GalleryItem>, Int) -> Unit,
    onSetupLock: () -> Unit,
    onCollage: (List<GalleryItem>) -> Unit = {},
    onJoin: (List<GalleryItem>) -> Unit = {},
    onOpenFolder: (Album) -> Unit = {},
    settings: AppSettings = AppSettings(),
    onSetPinned: (Collection<String>, Boolean) -> Unit = { _, _ -> },
    onSetFavorite: (Collection<Long>, Boolean) -> Unit = { _, _ -> },
    onOpenTrash: () -> Unit = {},
    columns: Int = 4,
    onColumnsChange: (Int) -> Unit = {},
    onHideBar: (Boolean) -> Unit = {}
) {
    val all by vm.items.collectAsStateWithLifecycle()
    val tree by vm.tree.collectAsStateWithLifecycle()
    val albumTree by vm.albumTree.collectAsStateWithLifecycle()
    val filter by vm.albumFilter.collectAsStateWithLifecycle()
    val folderPath = tree.byId[albumId]?.path
    // Only the files that sit directly in this folder and pass the filter (what the grid shows)
    val date by vm.albumDate.collectAsStateWithLifecycle()
    val directItems = remember(all, folderPath, filter, date) {
        if (folderPath == null) emptyList() else all.filter { it.folderPath == folderPath && filter.accepts(it) && date.accepts(it) }
    }
    // The albums inside this folder, as the filter shows them (what "Select all" selects)
    val subAlbums = remember(albumTree, folderPath) {
        if (folderPath == null) emptyList() else albumTree.children[folderPath].orEmpty()
    }

    Box(Modifier.fillMaxSize()) {
        AlbumDetailScreen(
            vm = vm,
            albumId = albumId,
            onBack = onBack,
            onOpen = onOpen,
            onOpenFolder = onOpenFolder,
            settings = settings,
            onOpenTrash = onOpenTrash,
            columns = columns,
            onColumnsChange = onColumnsChange,
            onHideBar = onHideBar
        )
        // Selecting photos and videos (same bars as the Recent tab)
        SelectionOverlay(
            vm = vm,
            vault = vault,
            scopeItems = { directItems },
            onSetupLock = onSetupLock,
            onCollage = onCollage,
            onJoin = onJoin,
            favoriteIds = settings.favoriteIds,
            onSetFavorite = onSetFavorite
        )
        // Selecting albums: Pin / Unpin and Hide
        AlbumSelectionOverlay(
            vm = vm,
            vault = vault,
            settings = settings,
            onSetPinned = onSetPinned,
            scopeAlbums = { subAlbums },
            onSetupLock = onSetupLock
        )
    }
}