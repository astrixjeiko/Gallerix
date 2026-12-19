package com.astrix.gallerix.ui.albums

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.VisibilityOff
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.Album
import com.astrix.gallerix.data.AppSettings
import com.astrix.gallerix.data.FileOps
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.PinnedAlbums
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.components.DialogButton
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.selection.ActionButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Multi-select for albums, built like the photo selection in Recent so it feels the same everywhere:
 * a bar slides down from the top (Close, "N selected", Select all on the right) and a floating bar rises at the
 * bottom (Pin / Unpin and Hide).
 *
 * Put this inside a Box, after the grid. It draws nothing until an album is selected.
 * [scopeAlbums] = what "Select all" should select on this screen.
 * Hide puts everything inside the selected albums (their subfolders too) into the Vault.
 */
@Composable
fun BoxScope.AlbumSelectionOverlay(
    vm: MediaViewModel,
    vault: VaultViewModel,
    settings: AppSettings,
    onSetPinned: (Collection<String>, Boolean) -> Unit,
    scopeAlbums: () -> List<Album>,
    onSetupLock: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selection by vm.albumSelection.collectAsStateWithLifecycle()
    val tree by vm.albumTree.collectAsStateWithLifecycle()   // the albums as shown (filter applied)
    val selecting = selection.isNotEmpty()

    val selectedAlbums = remember(selection, tree) {
        tree.byId.values.filter { it.path.lowercase() in selection }
    }
    // "Unpin" when everything selected is already pinned, otherwise "Pin"
    val allPinned = selectedAlbums.isNotEmpty() && selectedAlbums.all {
        PinnedAlbums.isPinned(it, settings.pinnedAlbums, settings.unpinnedAlbums)
    }

    // Snapshot taken when Hide starts, so later changes can't affect it
    var hideBatch by remember { mutableStateOf<List<GalleryItem>>(emptyList()) }
    var hideHasSubfolders by remember { mutableStateOf(false) }
    var showSetup by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var idsBefore by remember { mutableStateOf(emptySet<String>()) }

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    BackHandler(enabled = selecting) { vm.clearAlbumSelection() }
    DisposableEffect(Unit) { onDispose { vm.clearAlbumSelection() } }   // leaving the screen ends selecting

    // Hide in Vault: approval to delete the originals AFTER they were encrypted
    val hideDeleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            toast("Hidden in your Vault")
            vm.clearAlbumSelection()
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

    fun doPin() {
        pinSelection(context, selectedAlbums, !allPinned, onSetPinned)
        vm.clearAlbumSelection()
    }

    fun doHide() {
        if (vault.lock.mode == null) {
            showSetup = true
            return
        }
        // Everything inside the selected albums, subfolders included (album paths end with "/")
        val keys = selectedAlbums.map { it.path.lowercase() }
        // Only what the filter shows: with "Videos" on, hiding an album hides its videos, not its photos
        val kind = vm.albumFilter.value
        val date = vm.albumDate.value
        val batch = vm.items.value.filter { item ->
            val folder = item.folderPath.lowercase()
            kind.accepts(item) && date.accepts(item) && keys.any { folder.startsWith(it) }
        }
        if (batch.isEmpty()) {
            toast("Nothing to hide")
            return
        }
        hideBatch = batch
        hideHasSubfolders = selectedAlbums.any { it.subfolders > 0 }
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
                RoundIconButton(Icons.Filled.Close, "Cancel selection", { vm.clearAlbumSelection() })
                Spacer(Modifier.width(14.dp))
                Text(
                    "${selection.size} selected",
                    fontSize = 20.sp, lineHeight = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                RoundIconButton(Icons.Outlined.SelectAll, "Select all", { vm.setAlbumSelection(scopeAlbums().map { it.path.lowercase() }.toSet()) })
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
                ActionButton(Icons.Outlined.PushPin, if (allPinned) "Unpin" else "Pin", { doPin() }, Modifier.weight(1f))
                ActionButton(Icons.Outlined.VisibilityOff, "Hide", { doHide() }, Modifier.weight(1f))
            }
        }
    }

    // ---------- dialogs ----------
    if (showSetup) {
        NeuAlertDialog(
            onDismissRequest = { showSetup = false },
            title = { Text("Set up your Vault lock first") },
            text = { Text("Open the Vault once to choose how it unlocks, then come back and hide these albums.") },
            confirmButton = {
                DialogButton(onClick = {
                    showSetup = false
                    vm.clearAlbumSelection()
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
                    (if (hideHasSubfolders) "This includes everything inside their subfolders. " else "") +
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
}

/** Pins or unpins the selected albums and says so in a small message. */
internal fun pinSelection(
    context: android.content.Context,
    albums: List<Album>,
    pin: Boolean,
    onSetPinned: (Collection<String>, Boolean) -> Unit
) {
    val paths = albums.map { it.path }
    onSetPinned(paths, pin)
    Toast.makeText(
        context,
        (if (pin) "Pinned " else "Unpinned ") + (if (paths.size == 1) "1 album" else "${paths.size} albums"),
        Toast.LENGTH_SHORT
    ).show()
}