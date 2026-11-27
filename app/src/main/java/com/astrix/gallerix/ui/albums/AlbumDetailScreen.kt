package com.astrix.gallerix.ui.albums

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.Thumb

@Composable
fun AlbumDetailScreen(
    vm: MediaViewModel,
    albumId: Long,
    onBack: () -> Unit,
    onOpen: (List<GalleryItem>, Int) -> Unit,
    onHide: () -> Unit = {}
) {
    val all by vm.items.collectAsStateWithLifecycle()
    val list = remember(all, albumId) { all.filter { it.bucketId == albumId } }
    val name = list.firstOrNull()?.bucketName ?: "Album"
    val selected by vm.selected.collectAsStateWithLifecycle()
    val selecting = selected.isNotEmpty()

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text(
                name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onHide) {
                Icon(Icons.Outlined.VisibilityOff, "Hide in Vault")
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(
                start = 2.dp, end = 2.dp, top = 2.dp,
                bottom = if (selecting) 100.dp else 2.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(list, key = { _, item -> item.id }) { index, item ->
                Thumb(
                    item = item,
                    onOpen = { if (selecting) vm.toggleSelect(item.id) else onOpen(list, index) },
                    selectionMode = selecting,
                    selected = item.id in selected,
                    onLongClick = { vm.toggleSelect(item.id) }
                )
            }
        }
    }
}