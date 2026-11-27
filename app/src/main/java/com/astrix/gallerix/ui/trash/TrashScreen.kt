package com.astrix.gallerix.ui.trash

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.FileOps
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.Thumb
import com.astrix.gallerix.ui.selection.ActionButton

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
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // ---- header ----
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                if (selecting) {
                    IconButton(onClick = { selected = emptySet() }) {
                        Icon(Icons.Filled.Close, "Cancel selection")
                    }
                    Text(
                        "${selected.size} selected",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { selected = trash.mapTo(HashSet()) { it.id } }) {
                        Icon(Icons.Outlined.SelectAll, "Select all")
                    }
                } else {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Text(
                        "Trash",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.weight(1f))
                    if (trash.isNotEmpty()) {
                        TextButton(onClick = { confirmEmpty = true }) { Text("Empty") }
                    }
                }
            }

            if (trash.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Trash is empty", style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                if (!selecting) {
                    Text(
                        "Android deletes items in the trash automatically after about 30 days.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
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
                            onLongClick = { toggle(item.id) }
                        )
                    }
                }
            }
        }

        // ---- bottom bar ----
        if (selecting) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 3.dp
            ) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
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
                        Modifier.weight(1f)
                    )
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
                        Modifier.weight(1f)
                    )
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