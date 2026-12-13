package com.astrix.gallerix.ui.selection

import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.FileOps
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.components.DeleteChoiceDialog
import com.astrix.gallerix.ui.components.DialogButton
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.LocalUndo
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.RenameDialog
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.theme.gallerix
import com.astrix.gallerix.ui.viewer.MoveDialog
import com.astrix.gallerix.ui.viewer.rememberDownloadsMover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Put this inside a Box, after the grid. It draws nothing until something is selected.
 * scopeItems = what "Select all" should select on this screen.
 */
@Composable
fun BoxScope.SelectionOverlay(
    vm: MediaViewModel,
    vault: VaultViewModel,
    scopeItems: () -> List<GalleryItem>,
    onSetupLock: () -> Unit,
    onCollage: (List<GalleryItem>) -> Unit = {},
    onJoin: (List<GalleryItem>) -> Unit = {},
    favoriteIds: Set<String> = emptySet(),
    onSetFavorite: (Collection<Long>, Boolean) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val selecting = selected.isNotEmpty()

    // The Collage button only appears for 2 to 9 photos (no videos or GIFs)
    // Join: two or more videos and nothing else
    val canJoin = remember(selected) {
        val chosen = vm.selectedItems()
        chosen.size in 2..10 && chosen.all { it.isVideo }
    }
    // Favorite: if every selected item is already a favorite the button takes them out again
    val allFavorite = remember(selected, favoriteIds) {
        val chosen = vm.selectedItems()
        chosen.isNotEmpty() && chosen.all { it.id.toString() in favoriteIds }
    }
    val canCollage = remember(selected) {
        val chosen = vm.selectedItems()
        chosen.size in 2..9 && chosen.none { it.isVideo || it.isGif }
    }

    // Snapshots taken when an action starts, so later changes can't affect it
    var moveBatch by remember { mutableStateOf<List<GalleryItem>?>(null) }
    var pendingMove by remember { mutableStateOf<Pair<List<GalleryItem>, String>?>(null) }
    var copyBatch by remember { mutableStateOf<List<GalleryItem>?>(null) }
    var hideBatch by remember { mutableStateOf<List<GalleryItem>>(emptyList()) }
    var deleteBatch by remember { mutableStateOf<List<GalleryItem>?>(null) }
    var renameItem by remember { mutableStateOf<GalleryItem?>(null) }
    var pendingRename by remember { mutableStateOf<Pair<GalleryItem, String>?>(null) }

    var showSetup by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var idsBefore by remember { mutableStateOf(emptySet<String>()) }
    var busy by remember { mutableStateOf<String?>(null) }

    fun toast(message: String) =
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    BackHandler(enabled = selecting) { vm.clearSelection() }
    DisposableEffect(Unit) { onDispose { vm.clearSelection() } }

    // ---------- system approval dialogs ----------

    val undo = LocalUndo.current
    var pendingTrash by remember { mutableStateOf<List<Uri>>(emptyList()) }

    // Delete: one approval for the whole selection
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            // the bar at the bottom says it, with an Undo that brings them back
            undo.showTrashed(pendingTrash)
            vm.clearSelection()
            vm.refresh()
        }
    }

    // Delete permanently: one approval, then the files are gone for good
    val permanentDeleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            toast("Deleted forever")
            vm.clearSelection()
            vm.refresh()
        }
    }

    // Rename: after approval, change the file's name
    val renameLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val rename = pendingRename
        pendingRename = null
        if (result.resultCode == Activity.RESULT_OK && rename != null) {
            scope.launch {
                val ok = FileOps.rename(context, rename.first.uri, rename.second)
                toast(if (ok) "Renamed" else "Could not rename")
                vm.clearSelection()
                vm.refresh()
            }
        }
    }

    // Move: after approval, move every file
    val moveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val move = pendingMove
        pendingMove = null
        if (result.resultCode == Activity.RESULT_OK && move != null) {
            scope.launch {
                busy = "Moving..."
                var ok = 0
                for (item in move.first) {
                    if (FileOps.moveToFolder(context, item.uri, move.second)) ok++
                }
                busy = null
                toast(if (ok == move.first.size) "Moved $ok" else "Moved $ok of ${move.first.size}")
                vm.clearSelection()
                vm.refresh()
            }
        }
    }

    // Move into Download: Android cannot move photos there directly, so copy first, then remove the originals
    val downloadsMover = rememberDownloadsMover {
        vm.clearSelection()
        vm.refresh()
    }

    // Copy to any folder (system folder picker)
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { tree ->
        val batch = copyBatch
        copyBatch = null
        if (tree != null && batch != null) {
            scope.launch {
                busy = "Copying..."
                var ok = 0
                for (item in batch) {
                    if (FileOps.copyToTree(context, item, tree)) ok++
                }
                busy = null
                toast(if (ok == batch.size) "Copied $ok" else "Copied $ok of ${batch.size}")
                vm.clearSelection()
            }
        }
    }

    // Hide in Vault: approval to delete the originals AFTER they were encrypted
    val hideDeleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            toast("Hidden in your Vault")
            vm.clearSelection()
            vm.refresh()
        } else {
            // The user said no: remove the vault copies so nothing is duplicated
            scope.launch {
                val added = withContext(Dispatchers.IO) {
                    vault.store.loadIndex().filter { it.id !in idsBefore }
                }
                vault.deleteForever(added)
                toast("Cancelled. Nothing was hidden.")
            }
        }
    }

    // ---------- actions ----------

    fun doRename() {
        // Only offered when exactly one item is selected
        val item = vm.selectedItems().singleOrNull() ?: return
        renameItem = item
    }

    fun doFavorite() {
        val batch = vm.selectedItems()
        if (batch.isEmpty()) return
        val add = !allFavorite
        onSetFavorite(batch.map { it.id }, add)
        // taking hearts away shows the Undo bar instead of a message
        if (add) toast(if (batch.size == 1) "Added to Favorites" else "Added ${batch.size} to Favorites")
        vm.clearSelection()
    }

    fun doJoin() {
        val videos = vm.selectedItems()
        if (videos.size !in 2..10 || videos.any { !it.isVideo }) return
        vm.clearSelection()
        onJoin(videos)
    }

    fun doCollage() {
        val photos = vm.selectedItems()
        if (photos.size !in 2..9 || photos.any { it.isVideo || it.isGif }) return
        vm.clearSelection()
        onCollage(photos)
    }

    fun doDelete() {
        // Ask first: Trash or permanent
        val batch = vm.selectedItems()
        if (batch.isNotEmpty()) deleteBatch = batch
    }

    fun doMove() {
        val batch = vm.selectedItems()
        if (batch.isNotEmpty()) moveBatch = batch
    }

    fun doHide() {
        if (vault.lock.mode == null) {
            showSetup = true
            return
        }
        val batch = vm.selectedItems()
        if (batch.isEmpty()) return
        hideBatch = batch
        showConfirm = true
    }

    fun startHide() {
        val batch = hideBatch
        scope.launch {
            progress = 0
            idsBefore = withContext(Dispatchers.IO) { vault.store.loadIndex().map { it.id }.toSet() }
            val done = vault.hide(batch) { progress = it }
            progress = null
            if (done.isEmpty()) {
                toast("Could not hide these files")
            } else {
                // Delete the originals ONLY for files that were safely encrypted
                hideDeleteLauncher.launch(
                    IntentSenderRequest.Builder(
                        FileOps.deleteRequest(context, done.map { it.uri })
                    ).build()
                )
            }
        }
    }

    // ---------- top bar ----------
    AnimatedVisibility(
        visible = selecting,
        modifier = Modifier.align(Alignment.TopCenter),
        enter = slideInVertically { -it },
        exit = ExitTransition.None
    ) {
        Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundIconButton(Icons.Filled.Close, "Cancel selection", { vm.clearSelection() })
                Spacer(Modifier.width(14.dp))
                Text(
                    "${selected.size} selected",
                    fontSize = 20.sp, lineHeight = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                RoundIconButton(Icons.Outlined.SelectAll, "Select all", { vm.selectAll(scopeItems()) })
            }
        }
    }

    // ---------- bottom bar ----------
    AnimatedVisibility(
        visible = selecting,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically { it },
        exit = ExitTransition.None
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
                // The same order every time, safest to most final: Favorite, then the one slot that changes
                // (Rename for a single item, Collage for several photos, Join for several videos; it keeps its
                // place, empty, when none applies), then Move, Hide and Delete last.
                ActionButton(
                    if (allFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    if (allFavorite) "Unfavorite" else "Favorite",
                    { doFavorite() }, Modifier.weight(1f)
                )
                if (selected.size == 1) {
                    ActionButton(Icons.Outlined.DriveFileRenameOutline, "Rename", { doRename() }, Modifier.weight(1f))
                } else if (canCollage) {
                    ActionButton(Icons.Outlined.GridView, "Collage", { doCollage() }, Modifier.weight(1f))
                } else if (canJoin) {
                    ActionButton(Icons.Outlined.VideoLibrary, "Join", { doJoin() }, Modifier.weight(1f))
                } else {
                    Spacer(Modifier.weight(1f))
                }
                ActionButton(Icons.Outlined.FolderOpen, "Move", { doMove() }, Modifier.weight(1f))
                ActionButton(Icons.Outlined.VisibilityOff, "Hide", { doHide() }, Modifier.weight(1f))
                ActionButton(Icons.Outlined.Delete, "Delete", { doDelete() }, Modifier.weight(1f))
            }
        }
    }

    // ---------- dialogs ----------

    moveBatch?.let { batch ->
        // Only folders that Android allows for what is selected
        val hasVideo = batch.any { it.isVideo }
        val hasImage = batch.any { !it.isVideo }
        val roots = when {
            hasVideo && hasImage -> listOf("Pictures/", "DCIM/")
            hasVideo -> listOf("Movies/", "Pictures/", "DCIM/")
            else -> listOf("Pictures/", "DCIM/")
        }
        val folders = remember(batch) {
            vm.items.value.map { it.relativePath }.distinct()
                .filter { p ->
                    (roots.any { p.startsWith(it) } || p.startsWith("Download/")) &&
                            !batch.all { it.relativePath == p }
                }
                .sorted()
        }
        MoveDialog(
            roots = roots.map { it.trimEnd('/') },
            folders = folders,
            from = batch.map { it.relativePath }.distinct().singleOrNull(),
            onPick = { path ->
                moveBatch = null
                if (path.startsWith("Download/")) {
                    downloadsMover(batch, path)
                } else {
                    pendingMove = batch to path
                    moveLauncher.launch(
                        IntentSenderRequest.Builder(
                            FileOps.writeRequest(context, batch.map { it.uri })
                        ).build()
                    )
                }
            },
            onCopyElsewhere = {
                moveBatch = null
                copyBatch = batch
                folderPicker.launch(null)
            },
            onDismiss = { moveBatch = null }
        )
    }

    deleteBatch?.let { batch ->
        DeleteChoiceDialog(
            count = batch.size,
            onTrash = {
                deleteBatch = null
                pendingTrash = batch.map { it.uri }
                deleteLauncher.launch(
                    IntentSenderRequest.Builder(
                        FileOps.trashRequest(context, batch.map { it.uri }, true)
                    ).build()
                )
            },
            onPermanent = {
                deleteBatch = null
                permanentDeleteLauncher.launch(
                    IntentSenderRequest.Builder(
                        FileOps.deleteRequest(context, batch.map { it.uri })
                    ).build()
                )
            },
            onDismiss = { deleteBatch = null }
        )
    }

    renameItem?.let { item ->
        RenameDialog(
            currentName = item.displayName,
            onConfirm = { newName ->
                renameItem = null
                pendingRename = item to newName
                renameLauncher.launch(
                    IntentSenderRequest.Builder(FileOps.writeRequest(context, listOf(item.uri))).build()
                )
            },
            onDismiss = { renameItem = null }
        )
    }

    if (showSetup) {
        NeuAlertDialog(
            onDismissRequest = { showSetup = false },
            title = { Text("Set up your Vault lock first") },
            text = { Text("Open the Vault once to choose how it unlocks, then come back and hide these items.") },
            confirmButton = {
                DialogButton(onClick = {
                    showSetup = false
                    vm.clearSelection()
                    onSetupLock()
                }) { Text("Open Vault") }
            },
            dismissButton = { DialogTextButton(onClick = { showSetup = false }) { Text("Not now") } }
        )
    }
    if (showConfirm) {
        NeuAlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Hide ${hideBatch.size} item(s)?") },
            text = {
                Text(
                    "They will be encrypted and removed from your gallery and other apps. " +
                            "Uninstalling Gallerix deletes them forever."
                )
            },
            confirmButton = { DialogButton(onClick = { showConfirm = false; startHide() }) { Text("Hide") } },
            dismissButton = { DialogTextButton(onClick = { showConfirm = false }) { Text("Cancel") } }
        )
    }
    progress?.let { done ->
        NeuAlertDialog(
            onDismissRequest = {},
            title = { Text("Hiding...") },
            text = {
                Column {
                    LinearProgressIndicator(
                        progress = { done.toFloat() / hideBatch.size.coerceAtLeast(1) }
                    )
                    Text("$done / ${hideBatch.size}")
                }
            },
            confirmButton = {}
        )
    }
    busy?.let { message ->
        NeuAlertDialog(
            onDismissRequest = {},
            title = { Text(message) },
            text = { LinearProgressIndicator() },
            confirmButton = {}
        )
    }
}

@Composable
internal fun ActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = MaterialTheme.gallerix.accent
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = tint, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}