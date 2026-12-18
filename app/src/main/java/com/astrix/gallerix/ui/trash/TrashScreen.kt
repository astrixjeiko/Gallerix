package com.astrix.gallerix.ui.trash

import android.app.Activity
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.astrix.gallerix.data.FileOps
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.ChoiceRow
import com.astrix.gallerix.ui.components.DialogButton
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.FastScrollbar
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.NeuChip
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.NeuDialogFrame
import com.astrix.gallerix.ui.components.NeuIconWell
import com.astrix.gallerix.ui.components.NeuRadio
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.SoftCard
import com.astrix.gallerix.ui.components.Thumb
import com.astrix.gallerix.ui.components.formatDuration
import com.astrix.gallerix.ui.components.itemsLabel
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.theme.Danger
import com.astrix.gallerix.ui.theme.gallerix

/** How the Trash grid is ordered. */
private enum class TrashSort(val label: String) {
    RECENT("Recently deleted"),
    SOONEST("Deleting soonest"),
    LARGEST("Largest first")
}

/** Whole days until Android empties the trash for this item, or null when unknown. */
private fun daysLeftCount(item: GalleryItem): Int? {
    if (item.expiresAt <= 0) return null
    return ((item.expiresAt - System.currentTimeMillis() + 86_399_999L) / 86_400_000L).toInt().coerceAtLeast(0)
}

private fun daysText(days: Int?): String? = when {
    days == null -> null
    days <= 0 -> "Today"
    else -> "${days}d"
}

/** Trashed files are hidden from normal reads unless this flag is on the uri. */
private fun GalleryItem.trashedUri(): Uri =
    uri.buildUpon().appendQueryParameter("includeTrashed", "1").build()

@Composable
fun TrashScreen(vm: MediaViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val trash by vm.trash.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf(setOf<Long>()) }
    val selecting = selected.isNotEmpty()
    var confirmEmpty by remember { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<GalleryItem?>(null) }
    var filterKey by rememberSaveable { mutableStateOf("all") }
    var sortKey by rememberSaveable { mutableStateOf(TrashSort.RECENT.name) }
    val sort = TrashSort.entries.firstOrNull { it.name == sortKey } ?: TrashSort.RECENT
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // What the grid shows: the filter first, then the order
    val visible = remember(trash, filterKey, sort) {
        val filtered = when (filterKey) {
            "photos" -> trash.filter { !it.isVideo }
            "videos" -> trash.filter { it.isVideo }
            "soon" -> trash.filter { (daysLeftCount(it) ?: Int.MAX_VALUE) <= 7 }
            else -> trash
        }
        when (sort) {
            TrashSort.RECENT -> filtered.sortedByDescending { if (it.expiresAt > 0) it.expiresAt else it.dateModified }
            TrashSort.SOONEST -> filtered.sortedBy { if (it.expiresAt > 0) it.expiresAt else Long.MAX_VALUE }
            TrashSort.LARGEST -> filtered.sortedByDescending { it.size }
        }
    }
    val photoCount = remember(trash) { trash.count { !it.isVideo } }
    val videoCount = remember(trash) { trash.count { it.isVideo } }
    val totalSize = remember(trash) { trash.sumOf { it.size } }
    val selectedSize = remember(trash, selected) { trash.filter { it.id in selected }.sumOf { it.size } }

    // Forget selected ids that disappeared (restored or deleted)
    LaunchedEffect(trash) {
        val ids = trash.mapTo(HashSet()) { it.id }
        selected = selected.filterTo(HashSet()) { it in ids }
        preview = preview?.takeIf { it.id in ids }
    }
    BackHandler(enabled = selecting) { selected = emptySet() }

    fun toggle(id: Long) {
        selected = if (id in selected) selected - id else selected + id
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            Toast.makeText(context, "Restored", Toast.LENGTH_SHORT).show()
            selected = emptySet()
            preview = null
            vm.refresh()
        }
    }
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            Toast.makeText(context, "Deleted forever", Toast.LENGTH_SHORT).show()
            selected = emptySet()
            preview = null
            vm.refresh()
        }
    }

    fun restore(items: List<GalleryItem>) {
        if (items.isEmpty()) return
        restoreLauncher.launch(
            IntentSenderRequest.Builder(FileOps.trashRequest(context, items.map { it.uri }, false)).build()
        )
    }

    fun deleteForever(items: List<GalleryItem>) {
        if (items.isEmpty()) return
        deleteLauncher.launch(
            IntentSenderRequest.Builder(FileOps.deleteRequest(context, items.map { it.uri })).build()
        )
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            // ---------------------------------------------------------------- header
            Row(
                Modifier.fillMaxWidth().statusBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selecting) {
                    RoundIconButton(Icons.Filled.Close, "Cancel selection", { selected = emptySet() })
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${selected.size} selected", fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(
                            Formatter.formatShortFileSize(context, selectedSize),
                            fontSize = 12.sp, lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    RoundIconButton(
                        Icons.Outlined.SelectAll, "Select all",
                        {
                            val ids = visible.mapTo(HashSet()) { it.id }
                            selected = if (selected.containsAll(ids)) emptySet() else ids
                        }
                    )
                } else {
                    RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Trash", fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(
                            if (trash.isEmpty()) "Nothing here"
                            else "${itemsLabel(trash.size)} \u2022 ${Formatter.formatShortFileSize(context, totalSize)}",
                            fontSize = 12.sp, lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (trash.isNotEmpty()) {
                        RoundIconButton(Icons.Filled.SwapVert, "Sort", { showSort = true })
                        Spacer(Modifier.width(10.dp))
                        EmptyTrashButton(onClick = { confirmEmpty = true })
                    }
                }
            }

            if (trash.isEmpty()) {
                // ---------------------------------------------------------------- empty state
                Column(
                    Modifier.fillMaxSize().padding(40.dp).padding(bottom = 60.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    NeuIconWell(Icons.Outlined.Delete, size = 72.dp)
                    Spacer(Modifier.height(18.dp))
                    Text("Trash is empty", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Photos and videos you delete wait here for about 30 days, so you can still bring them back.",
                        fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            } else {
                // ---------------------------------------------------------------- filter
                if (!selecting) {
                    ChoiceRow(
                        options = listOf("all" to "All", "photos" to "Photos", "videos" to "Videos", "soon" to "Ending soon"),
                        selected = filterKey,
                        onSelect = { filterKey = it },
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
                    )
                }

                // ---------------------------------------------------------------- grid
                Box(Modifier.fillMaxSize()) {
                    val gridState = rememberLazyGridState()
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(4),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 110.dp + navBottom),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (!selecting) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "info") {
                                TrashInfoCard(
                                    photos = photoCount,
                                    videos = videoCount,
                                    sizeText = Formatter.formatShortFileSize(context, totalSize),
                                    onRestoreAll = { restore(trash) },
                                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
                                )
                            }
                        }
                        if (visible.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "nothing") {
                                Text(
                                    "Nothing matches this filter.",
                                    fontSize = 13.sp, textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp)
                                )
                            }
                        }
                        items(visible, key = { it.id }) { item ->
                            val days = daysLeftCount(item)
                            val label = daysText(days)
                            val urgent = days != null && days <= 3
                            Box(Modifier.fillMaxWidth()) {
                                Thumb(
                                    item = item.copy(uri = item.trashedUri()),
                                    // A tap opens a preview; while selecting it adds or removes instead
                                    onOpen = { if (selecting) toggle(item.id) else preview = item },
                                    selectionMode = selecting,
                                    selected = item.id in selected,
                                    onLongClick = { toggle(item.id) }
                                )
                                if (label != null) {
                                    // Days left. Red when it is about to disappear for good
                                    Text(
                                        label, color = Color.White, fontSize = 9.sp, lineHeight = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd).padding(5.dp)
                                            .background(if (urgent) Danger else Color(0xC7111317), CircleShape)
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                    FastScrollbar(
                        state = gridState,
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, bottom = 110.dp + navBottom)
                    )
                }
            }
        }

        // ---------------------------------------------------------------- selection bar
        AnimatedVisibility(
            visible = selecting,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                Modifier.fillMaxWidth().navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, bottom = 14.dp)
                    .height(68.dp)
                    .neuRaised(34.dp, NeuDepth.Dock)
            ) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrashAction(
                        Icons.Outlined.Restore, "Restore", MaterialTheme.gallerix.accent,
                        { restore(trash.filter { it.id in selected }) },
                        Modifier.weight(1f)
                    )
                    TrashAction(
                        Icons.Outlined.DeleteForever, "Delete forever", Danger,
                        { deleteForever(trash.filter { it.id in selected }) },
                        Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // -------------------------------------------------------------------- dialogs
    preview?.let { item ->
        TrashPreview(
            item = item,
            onClose = { preview = null },
            onRestore = { restore(listOf(item)) },
            onDelete = { deleteForever(listOf(item)) }
        )
    }

    if (showSort) {
        NeuDialogFrame(onDismissRequest = { showSort = false }) {
            Text("Sort by", fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            TrashSort.entries.forEach { option ->
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            sortKey = option.name
                            showSort = false
                        }
                        .padding(vertical = 12.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeuRadio(
                        selected = option == sort,
                        onClick = { sortKey = option.name; showSort = false }
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(option.label, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }

    if (confirmEmpty) {
        NeuAlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("Empty Trash?") },
            text = {
                Text(
                    "${itemsLabel(trash.size)} (${Formatter.formatShortFileSize(context, totalSize)}) " +
                            "will be deleted forever. This cannot be undone."
                )
            },
            confirmButton = {
                DialogButton(danger = true, onClick = {
                    confirmEmpty = false
                    deleteForever(trash)
                }) { Text("Delete all") }
            },
            dismissButton = { DialogTextButton(onClick = { confirmEmpty = false }) { Text("Cancel") } }
        )
    }
}

// -------------------------------------------------------------------- pieces

/** The Empty button: a raised red-tinted capsule with a bin icon. */
@Composable
private fun EmptyTrashButton(onClick: () -> Unit) {
    Row(
        Modifier
            .neuRaised(999.dp, NeuDepth.Button)
            .clip(CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(Icons.Outlined.Delete, contentDescription = null, tint = Danger, modifier = Modifier.size(16.dp))
        Text("Empty", color = Danger, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** The note at the top of the grid: how long things stay, what is inside, and Restore all. */
@Composable
private fun TrashInfoCard(
    photos: Int,
    videos: Int,
    sizeText: String,
    onRestoreAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    SoftCard(modifier, padding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NeuIconWell(Icons.Outlined.Timer, size = 44.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Kept for about 30 days", fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "After that they are deleted for good. Tap a picture to look at it first.",
                    fontSize = 12.sp, lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (photos > 0) NeuChip(if (photos == 1) "1 photo" else "$photos photos")
            if (videos > 0) NeuChip(if (videos == 1) "1 video" else "$videos videos")
            NeuChip(sizeText)
        }
        Spacer(Modifier.height(14.dp))
        SoftButton("Restore all", onRestoreAll, Modifier.fillMaxWidth())
    }
}

/** One action on the selection bar. Like the shared ActionButton, but the colour can be chosen (red for delete). */
@Composable
private fun TrashAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = tint, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** A closer look at one trashed picture, with Restore and Delete right there. */
@Composable
private fun TrashPreview(
    item: GalleryItem,
    onClose: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val x = MaterialTheme.gallerix
    val days = daysLeftCount(item)
    val urgent = days != null && days <= 3
    val request = remember(item.id) {
        ImageRequest.Builder(context).data(item.trashedUri()).size(1080).build()
    }
    NeuDialogFrame(onDismissRequest = onClose) {
        Box(
            Modifier.fillMaxWidth().height(300.dp).neuInset(20.dp).padding(6.dp)
                .clip(RoundedCornerShape(15.dp)),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = request,
                contentDescription = item.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            item.displayName, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        val details = buildList {
            add(Formatter.formatShortFileSize(context, item.size))
            if (item.isVideo && item.durationMs > 0) add(formatDuration(item.durationMs))
            if (item.folderPath.isNotBlank()) add(item.folderPath.trimEnd('/'))
        }.joinToString(" \u2022 ")
        Text(
            details, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp)
        )
        if (days != null) {
            Text(
                when {
                    days <= 0 -> "Will be deleted for good today"
                    days == 1 -> "Will be deleted for good in 1 day"
                    else -> "Will be deleted for good in $days days"
                },
                fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium,
                color = if (urgent) Danger else x.textTertiary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DialogTextButton(onClick = onClose) { Text("Close") }
            DialogButton(danger = true, onClick = onDelete) { Text("Delete") }
            DialogButton(onClick = onRestore) { Text("Restore") }
        }
    }
}