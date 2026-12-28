package com.astrix.gallerix.ui.vault

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.components.AlbumChipRow
import com.astrix.gallerix.ui.components.DialogButton
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.FastScrollbar
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.Thumb
import com.astrix.gallerix.ui.components.albumSections
import com.astrix.gallerix.ui.components.dragToSelect
import com.astrix.gallerix.ui.components.groupIntoAlbums
import com.astrix.gallerix.ui.components.itemsLabel
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Vault > Hide media. The whole library as a picker: tap what you want to hide (as many as you like), then Hide.
 * It works the same way as Hide on the selection bar: the files are encrypted into the Vault first, and only then
 * does Android ask for approval to delete the originals. If you say no, the Vault copies are removed again.
 */
@Composable
fun VaultHideScreen(
    vm: MediaViewModel,
    vault: VaultViewModel,
    columns: Int,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val all by vm.items.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf(setOf<Long>()) }
    // The library sorted into albums: chips at the top, and under "All" a name above each album's pictures
    val albums = remember(all) { groupIntoAlbums(all) }
    var albumKey by rememberSaveable { mutableStateOf<String?>(null) }
    val activeKey = albumKey?.takeIf { k -> albums.any { it.key == k } }
    var batch by remember { mutableStateOf<List<GalleryItem>>(emptyList()) }
    var showConfirm by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var idsBefore by remember { mutableStateOf(emptySet<String>()) }

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    // Approval to delete the originals, asked AFTER they were encrypted
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            toast("Hidden in your Vault")
            vm.refresh()
            onBack()
        } else {
            // The user said no: remove the Vault copies so nothing is duplicated
            scope.launch {
                val added = withContext(Dispatchers.IO) {
                    vault.store.loadIndex().filter { it.id !in idsBefore }
                }
                vault.deleteForever(added)
                toast("Cancelled. Nothing was hidden.")
            }
        }
    }

    fun startHide() {
        scope.launch {
            progress = 0
            idsBefore = withContext(Dispatchers.IO) { vault.store.loadIndex().map { it.id }.toSet() }
            val done = vault.hide(batch) { progress = it }
            progress = null
            if (done.isEmpty()) {
                toast("Could not hide these files")
            } else {
                // Delete the originals ONLY for files that were safely encrypted
                deleteLauncher.launch(
                    IntentSenderRequest.Builder(FileOps.deleteRequest(context, done.map { it.uri })).build()
                )
            }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundIconButton(Icons.Filled.Close, "Cancel", onBack)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Hide media", fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(
                    "Tap the photos and videos to hide",
                    fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (all.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.TopCenter) {
                Text("Nothing to hide.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            AlbumChipRow(
                albums = albums,
                selectedKey = activeKey,
                total = all.size,
                totalPicked = picked.size,
                badge = { album -> album.items.count { it.id in picked } },
                onSelect = { albumKey = it }
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val gridState = rememberLazyGridState()
                LaunchedEffect(activeKey) { gridState.scrollToItem(0) }
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize().dragToSelect(
                        gridState,
                        // in the order the grid shows them
                        albums.firstOrNull { it.key == activeKey }?.items ?: albums.flatMap { it.items },
                        gridKey = { it.id }, id = { it.id },
                        selected = picked, onSelect = { picked = it }
                    )
                ) {
                    albumSections(albums, activeKey) { item ->
                        val on = item.id in picked
                        Box {
                            Thumb(
                                item = item,
                                selectionMode = true,
                                selected = on,
                                onOpen = { picked = if (on) picked - item.id else picked + item.id },
                                onLongClick = { picked = if (on) picked - item.id else picked + item.id }
                            )
                            if (on) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .background(MaterialTheme.gallerix.accent, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "\u2713", color = MaterialTheme.colorScheme.background,
                                        fontSize = 12.sp, fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
                FastScrollbar(state = gridState, modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, bottom = 16.dp))
            }
        }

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
                text = "Hide",
                enabled = picked.isNotEmpty() && progress == null,
                onClick = {
                    batch = all.filter { it.id in picked }
                    if (batch.isNotEmpty()) showConfirm = true
                }, icon = Icons.Outlined.VisibilityOff
            )
        }
    }

    if (showConfirm) {
        NeuAlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Hide ${batch.size} item(s)?") },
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
                    LinearProgressIndicator(progress = { done.toFloat() / batch.size.coerceAtLeast(1) })
                    Text("$done / ${batch.size}")
                }
            },
            confirmButton = {}
        )
    }
}