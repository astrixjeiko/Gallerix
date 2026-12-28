package com.astrix.gallerix.ui.tools

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.AlbumChipRow
import com.astrix.gallerix.ui.components.FastScrollbar
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.Thumb
import com.astrix.gallerix.ui.components.albumSections
import com.astrix.gallerix.ui.components.dragToSelect
import com.astrix.gallerix.ui.components.groupIntoAlbums
import com.astrix.gallerix.ui.components.itemsLabel
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.components.pinchToChangeColumns
import com.astrix.gallerix.ui.theme.gallerix

/**
 * The gallery picker that opens after you choose a tool.
 * Collage and Remove background only show photos, Join only shows videos.
 * The order you tap is the order that is used (the numbers show it).
 * A tool that needs just one file (maxItems = 1) opens as soon as you tap a photo.
 */
@Composable
fun MediaPickerScreen(
    vm: MediaViewModel,
    tool: ToolKind,
    columns: Int,
    onBack: () -> Unit,
    onConfirm: (List<GalleryItem>) -> Unit,
    onColumnsChange: (Int) -> Unit = {},
    // For adding more to something already started (Join Videos > Add video):
    excludeIds: Set<Long> = emptySet(),      // files that are already in, so they are not listed again
    maxPicks: Int? = null,                   // how many more can be added
    confirmLabel: String? = null             // wording of the button
) {
    val context = LocalContext.current
    val all by vm.items.collectAsStateWithLifecycle()
    val candidates = remember(all, tool) {
        all.filter { tool.accepts(it) && it.id !in excludeIds }
    }
    val limit = maxPicks ?: tool.maxItems
    val minPicks = if (maxPicks != null) 1 else tool.minItems
    val byId = remember(candidates) { candidates.associateBy { it.id } }
    var picked by remember { mutableStateOf(listOf<Long>()) }
    val single = tool.maxItems == 1

    // The grid's own column count: pinching changes it right away, and the setting is saved too
    var cols by remember { mutableIntStateOf(columns) }
    LaunchedEffect(columns) { cols = columns }
    val noun = tool.noun

    // The pictures sorted into albums: chips at the top, and under "All" a name above each album's pictures
    val albums = remember(candidates) { groupIntoAlbums(candidates) }
    var albumKey by rememberSaveable { mutableStateOf<String?>(null) }
    val activeKey = albumKey?.takeIf { k -> albums.any { it.key == k } }
    val pickedSet = remember(picked) { picked.toSet() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundIconButton(Icons.Filled.Close, "Cancel", onBack, modifier = Modifier.padding(start = 12.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(tool.pickTitle, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (single) "Tap one to open it in ${tool.title}"
                    else "Select $minPicks to $limit $noun",
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (candidates.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.TopCenter) {
                Text("No $noun found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            AlbumChipRow(
                albums = albums,
                selectedKey = activeKey,
                total = candidates.size,
                totalPicked = picked.size,
                badge = { album -> album.items.count { it.id in pickedSet } },
                onSelect = { albumKey = it }
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val gridState = rememberLazyGridState()
                // choosing another album starts at its top
                LaunchedEffect(activeKey) { gridState.scrollToItem(0) }
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(cols),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .pinchToChangeColumns(cols) {
                            cols = it
                            onColumnsChange(it)
                        }
                        .dragToSelect(
                            gridState,
                            // in the order the grid shows them
                            albums.firstOrNull { it.key == activeKey }?.items ?: albums.flatMap { it.items },
                            gridKey = { it.id }, id = { it.id },
                            selected = pickedSet,
                            onSelect = { wanted ->
                                // keep the numbers already given, and add the new ones after them
                                val all = picked.filter { it in wanted } + wanted.filter { it !in pickedSet }
                                val next = all.take(limit)
                                if (next != picked) {
                                    if (all.size > limit) Toast.makeText(context, "Up to $limit $noun", Toast.LENGTH_SHORT).show()
                                    picked = next
                                }
                            },
                            enabled = !single
                        )
                ) {
                    albumSections(albums, activeKey) { item ->
                        val index = picked.indexOf(item.id)
                        Box {
                            Thumb(
                                item = item,
                                selectionMode = !single,
                                selected = index >= 0,
                                onOpen = {
                                    when {
                                        single -> onConfirm(listOf(item))
                                        index >= 0 -> picked = picked - item.id
                                        picked.size >= limit ->
                                            Toast.makeText(context, "Up to $limit $noun", Toast.LENGTH_SHORT).show()
                                        else -> picked = picked + item.id
                                    }
                                },
                                onLongClick = {
                                    when {
                                        single -> {}
                                        index >= 0 -> picked = picked - item.id
                                        picked.size >= limit ->
                                            Toast.makeText(context, "Up to $limit $noun", Toast.LENGTH_SHORT).show()
                                        else -> picked = picked + item.id
                                    }
                                }
                            )
                            if (index >= 0) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .background(MaterialTheme.gallerix.accent, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${index + 1}", color = MaterialTheme.colorScheme.background, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                FastScrollbar(state = gridState, modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, bottom = 16.dp))
            }
        }

        if (!single) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, bottom = 14.dp, top = 6.dp)
                    .neuRaised(34.dp, NeuDepth.Dock)
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    if (picked.isEmpty()) "Nothing selected" else "${itemsLabel(picked.size)} selected",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                GradientButton(
                    text = confirmLabel ?: tool.actionLabel,
                    enabled = picked.size >= minPicks,
                    onClick = { onConfirm(picked.mapNotNull { byId[it] }) }, icon = Icons.Outlined.Check
                )
            }
        }
    }
}