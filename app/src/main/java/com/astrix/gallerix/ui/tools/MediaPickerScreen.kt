package com.astrix.gallerix.ui.tools

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.Thumb
import com.astrix.gallerix.ui.components.itemsLabel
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
    onColumnsChange: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val all by vm.items.collectAsStateWithLifecycle()
    val candidates = remember(all, tool) {
        all.filter { if (tool.wantsVideos) it.isVideo else !it.isVideo && !it.isGif }
    }
    val byId = remember(candidates) { candidates.associateBy { it.id } }
    var picked by remember { mutableStateOf(listOf<Long>()) }
    val single = tool.maxItems == 1

    // The grid's own column count: pinching changes it right away, and the setting is saved too
    var cols by remember { mutableIntStateOf(columns) }
    LaunchedEffect(columns) { cols = columns }
    val noun = if (tool.wantsVideos) "videos" else "photos"

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("Cancel") }
            Column(Modifier.weight(1f)) {
                Text(tool.pickTitle, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (single) "Tap one to open it in ${tool.title}"
                    else "Select ${tool.minItems} to ${tool.maxItems} $noun",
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
            LazyVerticalGrid(
                columns = GridCells.Fixed(cols),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pinchToChangeColumns(cols) {
                        cols = it
                        onColumnsChange(it)
                    }
            ) {
                items(candidates, key = { it.id }) { item ->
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
                                    picked.size >= tool.maxItems ->
                                        Toast.makeText(context, "Up to ${tool.maxItems} $noun", Toast.LENGTH_SHORT).show()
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
                                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("${index + 1}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (!single) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.gallerix.glass)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    if (picked.isEmpty()) "Nothing selected" else "${itemsLabel(picked.size)} selected",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                GradientButton(
                    text = tool.actionLabel,
                    enabled = picked.size >= tool.minItems,
                    onClick = { onConfirm(picked.mapNotNull { byId[it] }) }
                )
            }
        }
    }
}