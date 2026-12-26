package com.astrix.gallerix.ui.vault

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.R
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.VaultItem
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.components.ChoiceRow
import com.astrix.gallerix.ui.components.DialogButton
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.FastScrollbar
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.SecureScreen
import com.astrix.gallerix.ui.components.SettingHint
import com.astrix.gallerix.ui.components.SettingLabel
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.dragToSelect
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.components.pinchToChangeColumns
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun VaultScreen(
    vault: VaultViewModel,
    media: MediaViewModel,
    columns: Int = 4,
    onBack: () -> Unit,
    onOpen: (Int) -> Unit,
    onColumnsChange: (Int) -> Unit = {},
    onHideMedia: () -> Unit = {}          // opens the picker for choosing what to hide
) {
    SecureScreen()
    val unlocked by vault.unlocked.collectAsStateWithLifecycle()
    if (!unlocked) {
        VaultLockScreen(vault)
        return
    }

    val context = LocalContext.current
    val items by vault.items.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf(setOf<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showLockSettings by remember { mutableStateOf(false) }
    // The grid's own column count: pinching changes it right away, and the setting is saved too
    var cols by remember { mutableIntStateOf(columns) }
    LaunchedEffect(columns) { cols = columns }
    BackHandler(selected.isNotEmpty()) { selected = emptySet() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (selected.isEmpty()) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp)
                        .heightIn(min = 38.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        "Vault", fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, modifier = Modifier.weight(1f)
                    )
                    RoundIconButton(
                        icon = Icons.Outlined.Settings,
                        description = "Vault lock settings",
                        onClick = { showLockSettings = true }
                    )
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding()
                        .padding(start = 24.dp, end = 20.dp, top = 12.dp, bottom = 10.dp)
                        .heightIn(min = 38.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${selected.size} selected", fontSize = 20.sp, lineHeight = 26.sp,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
                    )
                    SoftButton("Unhide", onClick = {
                        val chosen = items.filter { it.id in selected }
                        selected = emptySet()
                        vault.unhide(chosen) { n ->
                            Toast.makeText(context, "Unhid $n item(s)", Toast.LENGTH_SHORT).show()
                            media.refresh()
                        }
                    })
                    Spacer(Modifier.width(10.dp))
                    GradientButton("Delete", onClick = { confirmDelete = true })
                }
            }

            // The status card: "Encrypted Storage . Unlocked" and what is inside
            val images = items.count { !it.isVideo && it.mime != "image/gif" }
            val videos = items.count { it.isVideo }
            val gifs = items.count { it.mime == "image/gif" }
            val summary = listOfNotNull(
                if (images > 0) "$images ${if (images == 1) "Image" else "Images"}" else null,
                if (videos > 0) "$videos ${if (videos == 1) "Video" else "Videos"}" else null,
                if (gifs > 0) "$gifs ${if (gifs == 1) "GIF" else "GIFs"}" else null
            ).joinToString(" \u00B7 ").ifEmpty { "Nothing hidden yet" }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 10.dp)
                    .neuInset(22.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painterResource(R.drawable.gallerix_logo), null,
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(11.dp))
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        "Encrypted Storage \u00B7 Unlocked",
                        fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        summary, fontSize = 11.sp, lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // "HIDDEN ITEMS ......... 18 files"
            Row(Modifier.fillMaxWidth().padding(start = 26.dp, end = 24.dp, top = 6.dp, bottom = 8.dp)) {
                Text(
                    "HIDDEN ITEMS", fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp, color = MaterialTheme.gallerix.textTertiary, modifier = Modifier.weight(1f)
                )
                Text(
                    "${items.size} ${if (items.size == 1) "file" else "files"}",
                    fontSize = 11.sp, lineHeight = 14.sp, color = MaterialTheme.gallerix.textTertiary
                )
            }

            if (items.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.TopCenter) {
                    Text(
                        "Nothing hidden yet. Open Albums, open a folder, and tap the eye icon to hide it here.",
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Box(Modifier.fillMaxSize()) {
                    val gridState = rememberLazyGridState()
                    val dragBottom = 110.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(cols),
                        contentPadding = PaddingValues(
                            start = 20.dp, end = 20.dp, top = 0.dp,
                            bottom = 110.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        ),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize()
                            .pinchToChangeColumns(cols) {
                                cols = it
                                onColumnsChange(it)
                            }
                            .dragToSelect(
                                gridState, items, gridKey = { it.id }, id = { it.id },
                                selected = selected, onSelect = { selected = it },
                                bottomCovered = dragBottom
                            )
                    ) {
                        itemsIndexed(items, key = { _, it -> it.id }) { index, item ->
                            VaultThumb(
                                vault = vault, item = item,
                                selected = item.id in selected,
                                onClick = {
                                    if (selected.isNotEmpty()) selected = selected.toggle(item.id)
                                    else onOpen(index)
                                },
                                onLongClick = { selected = selected + item.id }
                            )
                        }
                        item(span = { GridItemSpan(maxLineSpan) }, key = "note") {
                            Text(
                                "Uninstalling Gallerix or clearing its data permanently deletes the Vault. " +
                                        "Use Unhide first to keep a file.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                    FastScrollbar(state = gridState, modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, bottom = 110.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()))
                }
            }
        }

        // The bottom bar: hide more, or lock and leave
        if (selected.isEmpty()) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, bottom = 14.dp)
                    .height(68.dp)
                    .neuRaised(34.dp, NeuDepth.Dock)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .neuInset(999.dp)
                        .clip(CircleShape)
                        .clickable { onHideMedia() },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.VisibilityOff, null, tint = MaterialTheme.gallerix.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Hide media", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .size(48.dp)
                        .neuRaised(999.dp, NeuDepth.Button)
                        .clip(CircleShape)
                        .clickable { vault.relock(); onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Lock, "Lock and leave", tint = MaterialTheme.gallerix.accent, modifier = Modifier.size(20.dp))
                }
            }
        }
    }

    if (confirmDelete) {
        NeuAlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete forever?") },
            text = { Text("${selected.size} item(s) will be permanently deleted. This cannot be undone.") },
            confirmButton = {
                DialogButton(danger = true, onClick = {
                    vault.deleteForever(items.filter { it.id in selected })
                    selected = emptySet()
                    confirmDelete = false
                }) { Text("Delete") }
            },
            dismissButton = { DialogTextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }

    if (showLockSettings) {
        var lockMode by remember { mutableStateOf(vault.lock.mode) }
        NeuAlertDialog(
            onDismissRequest = { showLockSettings = false },
            title = { Text("Vault lock") },
            text = {
                Column {
                    SettingLabel("Unlock with")
                    ChoiceRow(
                        listOf("device" to "Phone lock", "pin" to "Gallerix PIN"),
                        selected = lockMode ?: "device",
                        onSelect = { vault.lock.mode = it; lockMode = it }
                    )
                    SettingHint(
                        "If you pick Gallerix PIN and have not made one yet, you will create it the next time the Vault locks.",
                        Modifier.padding(top = 8.dp)
                    )
                }
            },
            confirmButton = { DialogTextButton(onClick = { showLockSettings = false }) { Text("Done") } }
        )
    }
}

private fun Set<String>.toggle(id: String): Set<String> = if (id in this) this - id else this + id

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultThumb(
    vault: VaultViewModel,
    item: VaultItem,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val bitmap by produceState<Bitmap?>(null, item.id) {
        value = withContext(Dispatchers.IO) { vault.store.thumbnail(item.id) }
    }
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        bitmap?.let {
            Image(
                bitmap = it.asImageBitmap(), contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
            )
        }
        if (item.isVideo) {
            Icon(
                Icons.Filled.PlayArrow, null, tint = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart).padding(5.dp)
                    .background(Color(0xC7111317), CircleShape)
                    .padding(2.dp)
                    .size(12.dp)
            )
        }
        if (selected) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Icon(
                    Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape).padding(3.dp)
                )
            }
        }
    }
}