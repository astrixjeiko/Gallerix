package com.astrix.gallerix.ui.recent

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.GridEntry
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.components.pinchToChangeColumns
import com.astrix.gallerix.ui.components.Thumb
import com.astrix.gallerix.ui.selection.SelectionOverlay

@Composable
fun RecentScreen(
    vm: MediaViewModel,
    vault: VaultViewModel,
    columns: Int = 4,
    onColumnsChange: (Int) -> Unit = {},
    onSetupLock: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    onCollage: (List<GalleryItem>) -> Unit = {},
    onOpen: (GalleryItem) -> Unit = {}
) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val selecting = selected.isNotEmpty()
    val trash by vm.trash.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            // Extra room at the bottom so the action bar never hides the last row
            contentPadding = PaddingValues(
                start = 2.dp, end = 2.dp, top = 2.dp,
                bottom = if (selecting) 100.dp else 2.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .pinchToChangeColumns(columns, onChange = onColumnsChange)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "title") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                        .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 8.dp)
                ) {
                    Text(
                        "Recent",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onOpenTrash) {
                        BadgedBox(badge = {
                            if (trash.isNotEmpty()) Badge { Text("${trash.size}") }
                        }) {
                            Icon(Icons.Outlined.Delete, "Trash")
                        }
                    }
                }
            }
            items(
                items = entries,
                key = { it.key },
                span = { e ->
                    if (e is GridEntry.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1)
                },
                contentType = { if (it is GridEntry.Header) 0 else 1 }
            ) { entry ->
                when (entry) {
                    is GridEntry.Header -> Text(
                        entry.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 14.dp, top = 14.dp, bottom = 6.dp)
                    )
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

        SelectionOverlay(
            vm = vm,
            vault = vault,
            scopeItems = { vm.items.value },
            onSetupLock = onSetupLock,
            onCollage = onCollage
        )
    }
}