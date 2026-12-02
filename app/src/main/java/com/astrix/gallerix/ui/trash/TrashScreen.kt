package com.astrix.gallerix.ui.trash

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.FileOps
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.IconCarousel
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.Thumb
import com.astrix.gallerix.ui.components.itemsLabel
import com.astrix.gallerix.ui.selection.ActionButton
import com.astrix.gallerix.ui.theme.gallerix

/** "28d" until Android empties the trash for this item, or null when unknown. */
private fun daysLeft(item: GalleryItem): String? {
    if (item.expiresAt <= 0) return null
    val days = (item.expiresAt - System.currentTimeMillis() + 86_399_999L) / 86_400_000L
    return "${days.coerceAtLeast(0)}d"
}

@Composable
fun TrashScreen(vm: MediaViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val trash by vm.trash.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf(setOf<Long>()) }
    val selecting = selected.isNotEmpty()
    var confirmEmpty by remember { mutableStateOf(false) }

    // Forget selected ids that disappeared (restored or deleted)
    LaunchedEffect(trash) {
        val ids = trash.mapTo(HashSet()) { it.id }
        selected = selected.filterTo(HashSet()) { it in ids }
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
            vm.refresh()
        }
    }
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            Toast.makeText(context, "Deleted forever", Toast.LENGTH_SHORT).show()
            selected = emptySet()
            vm.refresh()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // ---- header ----
            Row(
                Modifier.fillMaxWidth().statusBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selecting) {
                    RoundIconButton(Icons.Filled.Close, "Cancel selection", { selected = emptySet() })
                    Spacer(Modifier.width(12.dp))
                    Text("${selected.size} selected", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    RoundIconButton(
                        Icons.Outlined.SelectAll, "Select all",
                        { selected = trash.mapTo(HashSet()) { it.id } }
                    )
                } else {
                    RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Recently deleted", fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
                        Text(
                            "${itemsLabel(trash.size)} • Android empties it after about 30 days",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (trash.isNotEmpty()) {
                        TextButton(onClick = { confirmEmpty = true }) {
                            Text("Empty", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (trash.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Trash is empty",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(trash, key = { it.id }) { item ->
                        Thumb(
                            // Trashed files are hidden from normal reads unless this flag is on the uri
                            item = item.copy(
                                uri = item.uri.buildUpon()
                                    .appendQueryParameter("includeTrashed", "1")
                                    .build()
                            ),
                            onOpen = { toggle(item.id) },
                            selectionMode = selecting,
                            selected = item.id in selected,
                            onLongClick = { toggle(item.id) },
                            badge = daysLeft(item)
                        )
                    }
                }
            }
        }

        // ---- bottom bar ----
        if (selecting) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                shape = CircleShape,
                color = MaterialTheme.gallerix.glass,
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, MaterialTheme.gallerix.border)
            ) {
                IconCarousel(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    item {
                        ActionButton(
                            Icons.Outlined.Restore, "Restore",
                            {
                                val uris = trash.filter { it.id in selected }.map { it.uri }
                                if (uris.isNotEmpty()) restoreLauncher.launch(
                                    IntentSenderRequest.Builder(
                                        FileOps.trashRequest(context, uris, false)
                                    ).build()
                                )
                            },
                            Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        ActionButton(
                            Icons.Outlined.DeleteForever, "Delete forever",
                            {
                                val uris = trash.filter { it.id in selected }.map { it.uri }
                                if (uris.isNotEmpty()) deleteLauncher.launch(
                                    IntentSenderRequest.Builder(
                                        FileOps.deleteRequest(context, uris)
                                    ).build()
                                )
                            },
                            Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("Empty Trash?") },
            text = { Text("${trash.size} item(s) will be deleted forever. This cannot be undone.") },
            confirmButton = {
                Button(onClick = {
                    confirmEmpty = false
                    val uris = trash.map { it.uri }
                    if (uris.isNotEmpty()) deleteLauncher.launch(
                        IntentSenderRequest.Builder(FileOps.deleteRequest(context, uris)).build()
                    )
                }) { Text("Delete all") }
            },
            dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text("Cancel") } }
        )
    }
}
