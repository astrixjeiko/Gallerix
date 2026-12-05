package com.astrix.gallerix.ui.viewer

import android.app.Activity
import android.widget.Toast
import java.util.Locale
import java.time.ZoneId
import com.astrix.gallerix.ui.components.formatDuration
import com.astrix.gallerix.data.DateText
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import android.text.format.Formatter
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.FileOps
import com.astrix.gallerix.ui.components.DeleteChoiceDialog
import com.astrix.gallerix.ui.components.RenameDialog
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ViewerRoute(
    vm: MediaViewModel,
    onBack: () -> Unit,
    loopVideo: Boolean = true,
    muteVideo: Boolean = false,
    onEdit: (GalleryItem) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allItems by vm.items.collectAsStateWithLifecycle()

    var moveItem by remember { mutableStateOf<GalleryItem?>(null) }
    var infoItem by remember { mutableStateOf<GalleryItem?>(null) }
    var copyItem by remember { mutableStateOf<GalleryItem?>(null) }
    var pendingMove by remember { mutableStateOf<Pair<GalleryItem, String>?>(null) }
    var pendingDelete by remember { mutableStateOf(false) }
    var pendingPermanent by remember { mutableStateOf(false) }
    var deleteItem by remember { mutableStateOf<GalleryItem?>(null) }
    var renameItem by remember { mutableStateOf<GalleryItem?>(null) }
    var pendingRename by remember { mutableStateOf<Pair<GalleryItem, String>?>(null) }

    // Runs when the user answers the system's "Allow?" dialog
    val approval = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val move = pendingMove
        val rename = pendingRename
        val deleting = pendingDelete
        val permanent = pendingPermanent
        pendingMove = null
        pendingRename = null
        pendingDelete = false
        pendingPermanent = false
        if (result.resultCode == Activity.RESULT_OK) {
            if (rename != null) {
                scope.launch {
                    val ok = FileOps.rename(context, rename.first.uri, rename.second)
                    Toast.makeText(context, if (ok) "Renamed" else "Could not rename", Toast.LENGTH_SHORT).show()
                    vm.refresh()
                }
            } else if (move != null) {
                scope.launch {
                    val ok = FileOps.moveToFolder(context, move.first.uri, move.second)
                    Toast.makeText(context, if (ok) "Moved" else "Could not move", Toast.LENGTH_SHORT).show()
                    vm.refresh()
                    onBack()
                }
            } else if (deleting) {
                Toast.makeText(context, "Moved to Trash", Toast.LENGTH_SHORT).show()
                vm.refresh()
                onBack()
            } else if (permanent) {
                Toast.makeText(context, "Deleted forever", Toast.LENGTH_SHORT).show()
                vm.refresh()
                onBack()
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { tree ->
        val item = copyItem
        copyItem = null
        if (tree != null && item != null) {
            scope.launch {
                val ok = FileOps.copyToTree(context, item, tree)
                Toast.makeText(context, if (ok) "Copied" else "Could not copy", Toast.LENGTH_SHORT).show()
            }
        }
    }

    ViewerScreen(
        vm = vm,
        onBack = onBack,
        onEdit = onEdit,
        onRename = { renameItem = it },
        onMove = { moveItem = it },
        onDelete = { item -> deleteItem = item },   // ask first: Trash or permanent
        onInfo = { infoItem = it },
        loopVideo = loopVideo,
        muteVideo = muteVideo,
    )

    renameItem?.let { item ->
        RenameDialog(
            currentName = item.displayName,
            onConfirm = { newName ->
                renameItem = null
                pendingRename = item to newName
                approval.launch(
                    IntentSenderRequest.Builder(FileOps.writeRequest(context, listOf(item.uri))).build()
                )
            },
            onDismiss = { renameItem = null }
        )
    }

    deleteItem?.let { item ->
        DeleteChoiceDialog(
            count = 1,
            onTrash = {
                deleteItem = null
                pendingDelete = true
                approval.launch(
                    IntentSenderRequest.Builder(FileOps.trashRequest(context, listOf(item.uri), true)).build()
                )
            },
            onPermanent = {
                deleteItem = null
                pendingPermanent = true
                approval.launch(
                    IntentSenderRequest.Builder(FileOps.deleteRequest(context, listOf(item.uri))).build()
                )
            },
            onDismiss = { deleteItem = null }
        )
    }

    moveItem?.let { item ->
        // Only folders that Android allows for this kind of file
        val roots = if (item.isVideo) listOf("Movies/", "DCIM/") else listOf("Pictures/", "DCIM/")
        val folders = remember(allItems, item) {
            allItems.map { it.relativePath }.distinct()
                .filter { p -> roots.any { p.startsWith(it) } && p != item.relativePath }
                .sorted()
        }
        MoveDialog(
            root = roots.first().trimEnd('/'),
            folders = folders,
            onPick = { path ->
                moveItem = null
                pendingMove = item to path
                approval.launch(
                    IntentSenderRequest.Builder(FileOps.writeRequest(context, listOf(item.uri))).build()
                )
            },
            onCopyElsewhere = {
                moveItem = null
                copyItem = item
                folderPicker.launch(null)
            },
            onDismiss = { moveItem = null }
        )
    }

    infoItem?.let { item -> InfoDialog(item) { infoItem = null } }
}

@Composable
internal fun MoveDialog(
    root: String,
    folders: List<String>,
    onPick: (String) -> Unit,
    onCopyElsewhere: () -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move to") },
        text = {
            Column {
                LazyColumn(Modifier.heightIn(max = 240.dp)) {
                    items(folders) { path ->
                        Text(
                            path.trimEnd('/'),
                            modifier = Modifier.fillMaxWidth().clickable { onPick(path) }.padding(vertical = 12.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                TextButton(onClick = onCopyElsewhere) { Text("Copy to any other folder...") }
            }
        },
        confirmButton = {
            val clean = newName.trim().replace("/", "")
            Button(enabled = clean.isNotEmpty(), onClick = { onPick("$root/$clean/") }) {
                Text("Create and move")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun InfoDialog(item: GalleryItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val zone = remember { ZoneId.systemDefault() }
    val locale = remember { Locale.getDefault() }
    val use24h = remember { DateFormat.is24HourFormat(context) }
    // The picture size is not in the list data, so it is read when the dialog opens
    val details by produceState<FileOps.FileDetails?>(null, item.uri) {
        value = withContext(Dispatchers.IO) { FileOps.readDetails(context, item.uri) }
    }
    val kind = when {
        item.isVideo -> "Video"
        item.isGif -> "GIF"
        else -> "Photo"
    }
    val size = details?.let { d ->
        if (d.width > 0 && d.height > 0) {
            val base = "${d.width} x ${d.height}"
            if (item.isVideo) base else base + "  (" + String.format(Locale.US, "%.1f", d.width.toLong() * d.height / 1_000_000.0) + " MP)"
        } else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Details") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DetailRow("Name", item.displayName)
                DetailRow("Created", DateText.full(item.dateCreated, zone, locale, use24h))
                DetailRow("Modified", DateText.full(item.dateModified, zone, locale, use24h))
                DetailRow("Added to your phone", DateText.fullFromSeconds(item.dateAdded, zone, locale, use24h))
                DetailRow("Type", "$kind  \u2022  ${item.mime}")
                DetailRow("File size", Formatter.formatFileSize(context, item.size))
                DetailRow("Dimensions", size ?: if (details == null) "Reading..." else "Unknown")
                if (item.isVideo && item.durationMs > 0) DetailRow("Length", formatDuration(item.durationMs))
                DetailRow("Folder", item.folderPath)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

/** A small grey label with its value under it. */
@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(
            label,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
    }
}