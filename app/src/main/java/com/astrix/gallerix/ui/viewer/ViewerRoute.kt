package com.astrix.gallerix.ui.viewer

import android.app.Activity
import android.net.Uri
import android.text.format.DateFormat
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.DateText
import com.astrix.gallerix.data.FileOps
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.VideoThumbnails
import com.astrix.gallerix.ui.components.DeleteChoiceDialog
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.LocalUndo
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.RenameDialog
import com.astrix.gallerix.ui.components.formatDuration
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.theme.GallerixTheme
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.util.Locale

@Composable
fun ViewerRoute(
    vm: MediaViewModel,
    onBack: () -> Unit,
    loopVideo: Boolean = true,
    muteVideo: Boolean = false,
    holdFor2x: Boolean = true,
    blackBackground: Boolean = false,
    blackOnlyHidden: Boolean = false,
    favorites: Set<String> = emptySet(),
    onToggleFavorite: (GalleryItem) -> Unit = {},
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
    var pendingTrashUri by remember { mutableStateOf<Uri?>(null) }
    val undo = LocalUndo.current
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
                // the bar at the bottom says it, with an Undo that brings it back
                pendingTrashUri?.let { undo.showTrashed(listOf(it)) }
                vm.refresh()
                onBack()
            } else if (permanent) {
                Toast.makeText(context, "Deleted forever", Toast.LENGTH_SHORT).show()
                vm.refresh()
                onBack()
            }
        }
    }

    // Move into Download: Android cannot move photos there directly, so copy first, then remove the original
    val downloadsMover = rememberDownloadsMover {
        vm.refresh()
        onBack()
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

    // a black viewer uses the dark controls, so that text and buttons stay readable on it
    val viewer: @Composable () -> Unit = {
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
            holdFor2x = holdFor2x,
            blackBackground = blackBackground,
            blackOnlyHidden = blackOnlyHidden,
            favorites = favorites,
            onToggleFavorite = onToggleFavorite,
        )
    }
    if (blackBackground && !blackOnlyHidden) GallerixTheme(forceDark = true) { viewer() } else viewer()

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
                pendingTrashUri = item.uri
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
        val roots = if (item.isVideo) listOf("Movies/", "Pictures/", "DCIM/") else listOf("Pictures/", "DCIM/")
        val folders = remember(allItems, item) {
            allItems.map { it.relativePath }.distinct()
                .filter { p -> (roots.any { p.startsWith(it) } || p.startsWith("Download/")) && p != item.relativePath }
                .sorted()
        }
        MoveDialog(
            roots = roots.map { it.trimEnd('/') },
            folders = folders,
            from = item.relativePath,
            onPick = { path ->
                moveItem = null
                if (path.startsWith("Download/")) {
                    downloadsMover(listOf(item), path)
                } else {
                    pendingMove = item to path
                    approval.launch(
                        IntentSenderRequest.Builder(FileOps.writeRequest(context, listOf(item.uri))).build()
                    )
                }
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
private fun InfoDialog(item: GalleryItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val undo = LocalUndo.current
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

    NeuAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Details") },
        text = {
            // the details sit in a sunken well and scroll inside it
            Column(
                Modifier
                    .fillMaxWidth()
                    .neuInset(18.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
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
                if (item.isVideo) {
                    // the frame chosen with "Set as thumbnail" in the viewer
                    val frame = VideoThumbnails.frameFor(context, item.id)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            DetailRow("Thumbnail", if (frame == null) "Default" else "Custom frame at ${formatDuration(frame)}")
                        }
                        if (frame != null) {
                            DialogTextButton(onClick = {
                                VideoThumbnails.clear(context, item.id)
                                undo.show("Thumbnail reset") { VideoThumbnails.set(context, item.id, frame) }
                            }) { Text("Reset") }
                        }
                    }
                }
            }
        },
        confirmButton = { DialogTextButton(onClick = onDismiss) { Text("Close") } }
    )
}

/** A small grey label with its value under it. */
@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(
            label.uppercase(),
            fontSize = 10.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            color = MaterialTheme.gallerix.textTertiary
        )
        Text(value, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
    }
}