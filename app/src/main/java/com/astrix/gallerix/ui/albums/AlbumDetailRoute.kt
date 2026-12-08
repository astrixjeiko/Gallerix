package com.astrix.gallerix.ui.albums

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.Album
import com.astrix.gallerix.data.AppSettings
import com.astrix.gallerix.data.PinnedAlbums
import com.astrix.gallerix.data.FileOps
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.selection.SelectionOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AlbumDetailRoute(
    vm: MediaViewModel,
    vault: VaultViewModel,
    albumId: Long,
    onBack: () -> Unit,
    onOpen: (List<GalleryItem>, Int) -> Unit,
    onSetupLock: () -> Unit,
    onCollage: (List<GalleryItem>) -> Unit = {},
    onJoin: (List<GalleryItem>) -> Unit = {},
    onOpenFolder: (Album) -> Unit = {},
    settings: AppSettings = AppSettings(),
    onSetPinned: (Collection<String>, Boolean) -> Unit = { _, _ -> },
    columns: Int = 4,
    onColumnsChange: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val all by vm.items.collectAsStateWithLifecycle()
    val tree by vm.tree.collectAsStateWithLifecycle()
    val folderPath = tree.byId[albumId]?.path
    val hasSubfolders = folderPath != null && tree.children[folderPath].orEmpty().isNotEmpty()
    // Only the files that sit directly in this folder (what the grid shows)
    val directItems = remember(all, folderPath) {
        if (folderPath == null) emptyList() else all.filter { it.folderPath == folderPath }
    }
    // Everything inside, subfolders included (what "Hide" works on)
    val albumItems = remember(all, folderPath) {
        if (folderPath == null) emptyList() else all.filter { it.folderPath.startsWith(folderPath) }
    }

    // Selecting albums inside this folder (to pin or unpin them)
    val albumSelection by vm.albumSelection.collectAsStateWithLifecycle()
    val albumSelecting = albumSelection.isNotEmpty()
    val subAlbums = remember(tree, folderPath) {
        if (folderPath == null) emptyList() else tree.children[folderPath].orEmpty()
    }
    val selectedAlbums = remember(albumSelection, tree) {
        tree.byId.values.filter { it.path.lowercase() in albumSelection }
    }
    val allPinned = selectedAlbums.isNotEmpty() && selectedAlbums.all {
        PinnedAlbums.isPinned(it, settings.pinnedAlbums, settings.unpinnedAlbums)
    }
    BackHandler(enabled = albumSelecting) { vm.clearAlbumSelection() }
    DisposableEffect(Unit) { onDispose { vm.clearAlbumSelection() } }

    var showConfirm by remember { mutableStateOf(false) }
    var showSetup by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var idsBefore by remember { mutableStateOf(emptySet<String>()) }

    // Android asks the user to approve deleting the originals
    val deleteApproval = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            Toast.makeText(context, "Hidden in your Vault", Toast.LENGTH_SHORT).show()
            vm.refresh()
            onBack()
        } else {
            // The user said no: remove the vault copies so nothing is duplicated
            scope.launch {
                val added = withContext(Dispatchers.IO) {
                    vault.store.loadIndex().filter { it.id !in idsBefore }
                }
                vault.deleteForever(added)
                Toast.makeText(context, "Cancelled. Nothing was hidden.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun startHide() {
        scope.launch {
            progress = 0
            idsBefore = withContext(Dispatchers.IO) { vault.store.loadIndex().map { it.id }.toSet() }
            val done = vault.hide(albumItems) { progress = it }
            progress = null
            if (done.isEmpty()) {
                Toast.makeText(context, "Could not hide these files", Toast.LENGTH_SHORT).show()
            } else {
                // Delete the originals ONLY for files that were safely encrypted
                deleteApproval.launch(
                    IntentSenderRequest.Builder(
                        FileOps.deleteRequest(context, done.map { it.uri })
                    ).build()
                )
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        AlbumDetailScreen(
            vm = vm,
            albumId = albumId,
            onBack = onBack,
            onOpen = onOpen,
            onOpenFolder = onOpenFolder,
            settings = settings,
            columns = columns,
            onColumnsChange = onColumnsChange,
            onHide = { if (vault.lock.mode == null) showSetup = true else showConfirm = true }
        )
        SelectionOverlay(
            vm = vm,
            vault = vault,
            scopeItems = { directItems },
            onSetupLock = onSetupLock,
            onCollage = onCollage,
            onJoin = onJoin
        )
        AlbumPinBar(
            visible = albumSelecting,
            allPinned = allPinned,
            onSelectAll = { vm.setAlbumSelection(subAlbums.map { it.path.lowercase() }.toSet()) },
            onPin = {
                pinSelection(context, selectedAlbums, !allPinned, onSetPinned)
                vm.clearAlbumSelection()
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (showSetup) {
        AlertDialog(
            onDismissRequest = { showSetup = false },
            title = { Text("Set up your Vault lock first") },
            text = { Text("Open the Vault once to choose how it unlocks, then come back and hide this folder.") },
            confirmButton = { Button(onClick = { showSetup = false; onSetupLock() }) { Text("Open Vault") } },
            dismissButton = { TextButton(onClick = { showSetup = false }) { Text("Not now") } }
        )
    }
    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Hide ${albumItems.size} item(s)?") },
            text = {
                Text(
                    (if (hasSubfolders) "This includes everything inside its subfolders. " else "") +
                            "They will be encrypted and removed from your gallery and other apps. " +
                            "Uninstalling Gallerix deletes them forever."
                )
            },
            confirmButton = { Button(onClick = { showConfirm = false; startHide() }) { Text("Hide") } },
            dismissButton = { TextButton(onClick = { showConfirm = false }) { Text("Cancel") } }
        )
    }
    progress?.let { done ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Hiding...") },
            text = {
                Column {
                    LinearProgressIndicator(
                        progress = { done.toFloat() / albumItems.size.coerceAtLeast(1) }
                    )
                    Text("$done / ${albumItems.size}")
                }
            },
            confirmButton = {}
        )
    }
}