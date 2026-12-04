package com.astrix.gallerix.ui.vault

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.LockOpen
import com.astrix.gallerix.ui.components.SettingLabel
import com.astrix.gallerix.ui.components.SettingHint
import com.astrix.gallerix.ui.components.ChoiceRow
import com.astrix.gallerix.ui.components.pinchToChangeColumns
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.VaultItem
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.ScreenHeader
import com.astrix.gallerix.ui.components.SecureScreen
import com.astrix.gallerix.ui.components.itemsLabel
import com.astrix.gallerix.ui.theme.PillCyan
import com.astrix.gallerix.ui.theme.PillOcean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun VaultScreen(
    vault: VaultViewModel,
    media: MediaViewModel,
    columns: Int = 4,
    onBack: () -> Unit,
    onOpen: (Int) -> Unit,
    onColumnsChange: (Int) -> Unit = {}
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

    Column(Modifier.fillMaxSize()) {
        if (selected.isEmpty()) {
            ScreenHeader("Vault") {
                RoundIconButton(
                    icon = Icons.Outlined.Settings,
                    description = "Vault lock settings",
                    onClick = { showLockSettings = true },
                    tint = PillCyan
                )
                Spacer(Modifier.width(8.dp))
                RoundIconButton(
                    icon = Icons.Outlined.LockOpen,
                    description = "Lock and leave",
                    onClick = { vault.relock(); onBack() },
                    tint = PillCyan
                )
            }
        } else {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding()
                    .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${selected.size} selected", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    val chosen = items.filter { it.id in selected }
                    selected = emptySet()
                    vault.unhide(chosen) { n ->
                        Toast.makeText(context, "Unhid $n item(s)", Toast.LENGTH_SHORT).show()
                        media.refresh()
                    }
                }) { Text("Unhide") }
                TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
            }
        }

        // "Vault unlocked \u2022 6 hidden items ........ Encrypted"
        val bannerShape = RoundedCornerShape(16.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)
                .clip(bannerShape)
                .background(Brush.linearGradient(listOf(PillCyan.copy(alpha = 0.14f), PillOcean.copy(alpha = 0.16f))))
                .border(1.dp, PillCyan.copy(alpha = 0.28f), bannerShape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Vault unlocked") }
                    append(" \u2022 ${itemsLabel(items.size)} hidden")
                },
                fontSize = 12.sp
            )
            Text("Encrypted", color = PillCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }

        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.TopCenter) {
                Text(
                    "Nothing hidden yet. Open Albums, open a folder, and tap the eye icon to hide it here.",
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(cols),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = 0.dp,
                    bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                ),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize().pinchToChangeColumns(cols) {
                    cols = it
                    onColumnsChange(it)
                }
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
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete forever?") },
            text = { Text("${selected.size} item(s) will be permanently deleted. This cannot be undone.") },
            confirmButton = {
                Button(onClick = {
                    vault.deleteForever(items.filter { it.id in selected })
                    selected = emptySet()
                    confirmDelete = false
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }

    if (showLockSettings) {
        var lockMode by remember { mutableStateOf(vault.lock.mode) }
        AlertDialog(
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
            confirmButton = { TextButton(onClick = { showLockSettings = false }) { Text("Done") } }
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
            .clip(RoundedCornerShape(8.dp))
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
                    .align(Alignment.BottomEnd).padding(4.dp)
                    .background(Color(0xB80D101D), CircleShape)
                    .padding(2.dp)
                    .size(12.dp)
            )
        }
        if (selected) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Icon(
                    Icons.Filled.CheckCircle, null, tint = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp)
                )
            }
        }
    }
}