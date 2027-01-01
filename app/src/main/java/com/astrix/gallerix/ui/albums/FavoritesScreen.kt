package com.astrix.gallerix.ui.albums

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.components.FastScrollbar
import com.astrix.gallerix.ui.components.NeuIconWell
import com.astrix.gallerix.ui.components.PrefetchThumbs
import com.astrix.gallerix.ui.components.PullRefresh
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.Thumb
import com.astrix.gallerix.ui.components.dragToSelect
import com.astrix.gallerix.ui.components.itemsLabel
import com.astrix.gallerix.ui.selection.SelectionOverlay

/**
 * Albums > Favorites: every photo, video and GIF you tapped the heart on in the viewer.
 * [favoriteIds] are MediaStore ids as text (they come from Settings). Tap one to open it; the viewer's
 * heart un-likes it again.
 */
@Composable
fun FavoritesScreen(
    vm: MediaViewModel,
    vault: VaultViewModel,
    favoriteIds: Set<String>,
    columns: Int,
    onBack: () -> Unit,
    onOpen: (List<GalleryItem>, Int) -> Unit,
    onSetupLock: () -> Unit = {},
    onCollage: (List<GalleryItem>) -> Unit = {},
    onJoin: (List<GalleryItem>) -> Unit = {},
    onSetFavorite: (Collection<Long>, Boolean) -> Unit = { _, _ -> }
) {
    val all by vm.items.collectAsStateWithLifecycle()
    // Press and hold a picture to start selecting, like in Recent and in albums
    val selected by vm.selected.collectAsStateWithLifecycle()
    val selecting = selected.isNotEmpty()
    val favorites = remember(all, favoriteIds) { all.filter { it.id.toString() in favoriteIds } }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Favorites", fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        itemsLabel(favorites.size), fontSize = 12.sp, lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (favorites.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    NeuIconWell(Icons.Outlined.FavoriteBorder, size = 72.dp)
                    Spacer(Modifier.height(18.dp))
                    Text("No favorites yet", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Open a photo or video and tap the heart in the top right corner. It will show up here.",
                        fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            } else {
                PullRefresh(vm, Modifier.fillMaxSize(), enabled = selected.isEmpty()) {
                    val gridState = rememberLazyGridState()
                    PrefetchThumbs(gridState, columns * 6) { favorites.getOrNull(it) }
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(columns),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 110.dp + navBottom),   // room for the selection bar
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize().dragToSelect(
                            gridState, favorites, gridKey = { it.id }, id = { it.id },
                            selected = selected, onSelect = { vm.setSelection(it) },
                            bottomCovered = 110.dp + navBottom
                        )
                    ) {
                        itemsIndexed(favorites, key = { _, item -> item.id }) { index, item ->
                            Thumb(
                                item = item,
                                // While selecting, a tap adds or removes instead of opening
                                onOpen = { if (selecting) vm.toggleSelect(item.id) else onOpen(favorites, index) },
                                selectionMode = selecting,
                                selected = item.id in selected,
                                onLongClick = { vm.toggleSelect(item.id) },
                                showFavorite = false   // everything here is liked already
                            )
                        }
                    }
                    FastScrollbar(state = gridState, modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, bottom = 110.dp + navBottom))
                }
            }
        }
        SelectionOverlay(
            vm = vm,
            vault = vault,
            scopeItems = { favorites },
            onSetupLock = onSetupLock,
            onCollage = onCollage,
            onJoin = onJoin,
            favoriteIds = favoriteIds,
            onSetFavorite = onSetFavorite
        )
    }
}