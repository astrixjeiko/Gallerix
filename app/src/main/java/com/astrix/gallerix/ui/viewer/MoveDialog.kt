package com.astrix.gallerix.ui.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.astrix.gallerix.ui.components.FastScrollbar

/** Android keeps Download apart from Pictures, DCIM and Movies; see DownloadsOps. */
internal const val DOWNLOAD_PATH = "Download/"

/** One folder in the tree. [path] always ends with "/", for example "Pictures/Instagram/". */
private class FolderNode(val name: String, val path: String, val children: List<FolderNode>)

private class FolderRow(val node: FolderNode, val depth: Int)

/**
 * "Move to": a small file manager. The folders are nested (tap the arrow to open or close a folder), you pick
 * where the files go, see the path on top, and confirm with "Move here".
 *
 * [roots] are the top folders Android allows for this kind of file (for example "Pictures" and "DCIM"); they are
 * always shown, even when empty. "Download" is always shown too: Android cannot move photos there directly, so
 * the screens that use this dialog copy them and then remove the originals (see DownloadsMover).
 * [folders] are the allowed folders that already hold pictures or videos, for example
 * "Pictures/Screenshots/". Folders between them (like
 * "Pictures/Instagram/" above "Pictures/Instagram/Stories/") are added automatically.
 * [from] is the folder the files are in now, if they all share one: it cannot be the destination.
 * [onPick] gets the chosen folder with a trailing "/".
 */
@Composable
internal fun MoveDialog(
    roots: List<String>,
    folders: List<String>,
    onPick: (String) -> Unit,
    onCopyElsewhere: () -> Unit,
    onDismiss: () -> Unit,
    from: String? = null
) {
    val rootPaths = roots.map { "${it.trim('/')}/" }
    val firstRoot = rootPaths.firstOrNull() ?: ""
    val fromPath = from?.let { "${it.trim('/')}/" }

    var created by remember { mutableStateOf(listOf<String>()) }   // new folders made in this dialog
    val tree = remember(folders, created, rootPaths) {
        buildFolderTree(folders + created + rootPaths + DOWNLOAD_PATH)
    }
    var expanded by remember { mutableStateOf(setOf(firstRoot)) }
    var selected by remember { mutableStateOf<String?>(null) }
    var showNewFolder by remember { mutableStateOf(false) }

    // The tree as a flat list of what is visible (a closed folder hides everything inside it)
    val rows = remember(tree, expanded) {
        val out = ArrayList<FolderRow>()
        fun walk(nodes: List<FolderNode>, depth: Int) {
            for (node in nodes) {
                out.add(FolderRow(node, depth))
                if (node.path in expanded) walk(node.children, depth + 1)
            }
        }
        walk(tree, 0)
        out
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .heightIn(max = 680.dp)
        ) {
            Column(Modifier.fillMaxWidth()) {
                // ---- title ----
                Row(
                    Modifier.fillMaxWidth().padding(start = 22.dp, end = 8.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Move to",
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close") }
                }

                // ---- where you are going: the path, each part can be tapped ----
                Breadcrumb(
                    selected = selected,
                    blocked = fromPath,
                    onPick = { selected = it }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // ---- the nested folders ----
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val listState = rememberLazyListState()
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 6.dp)
                    ) {
                        items(rows, key = { it.node.path }) { row ->
                            val node = row.node
                            val isCurrent = node.path == fromPath
                            FolderRowItem(
                                node = node,
                                depth = row.depth,
                                open = node.path in expanded,
                                selected = node.path == selected,
                                isCurrent = isCurrent,
                                note = if (node.path == DOWNLOAD_PATH) "Copies, then removes the original" else null,
                                onToggle = {
                                    expanded = if (node.path in expanded) expanded - node.path else expanded + node.path
                                },
                                onSelect = {
                                    // The folder the files are in now cannot be chosen, but it can still be opened
                                    if (!isCurrent) selected = node.path
                                    if (node.children.isNotEmpty()) expanded = expanded + node.path
                                }
                            )
                        }
                    }
                    FastScrollbar(state = listState, modifier = Modifier.align(Alignment.TopEnd).padding(vertical = 6.dp))
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // ---- actions ----
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { showNewFolder = true }) {
                            Icon(Icons.Outlined.CreateNewFolder, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("New folder")
                        }
                        TextButton(onClick = onCopyElsewhere) { Text("Copy elsewhere...") }
                    }
                    Button(
                        enabled = selected != null,
                        onClick = { selected?.let(onPick) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (selected == null) "Choose a folder" else "Move here")
                    }
                }
            }
        }
    }

    if (showNewFolder) {
        val parent = selected ?: firstRoot
        NewFolderDialog(
            parent = parent,
            onCreate = { name ->
                val path = "$parent$name/"
                showNewFolder = false
                if (path !in created) created = created + path
                expanded = expanded + parent
                if (path != fromPath) selected = path
            },
            onDismiss = { showNewFolder = false }
        )
    }
}

/** "Pictures > Instagram > Stories". Tap a part to go back to that folder. */
@Composable
private fun Breadcrumb(selected: String?, blocked: String?, onPick: (String) -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(selected) { scroll.animateScrollTo(scroll.maxValue) }   // keep the end of a long path visible
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            Modifier.horizontalScroll(scroll).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected == null) {
                Text(
                    "Choose a folder to move to",
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val parts = selected.trim('/').split('/')
                var path = ""
                parts.forEachIndexed { index, part ->
                    path += "$part/"
                    val target = path
                    val last = index == parts.lastIndex
                    if (index > 0) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        part,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = if (last) FontWeight.Bold else FontWeight.Medium,
                        color = if (last) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = !last && target != blocked) { onPick(target) }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderRowItem(
    node: FolderNode,
    depth: Int,
    open: Boolean,
    selected: Boolean,
    isCurrent: Boolean,
    note: String?,
    onToggle: () -> Unit,
    onSelect: () -> Unit
) {
    val hasChildren = node.children.isNotEmpty()
    val primary = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) primary.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClick = onSelect)
            .heightIn(min = 46.dp)
            .padding(start = 4.dp + (depth * 20).dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The arrow opens and closes the folder (empty space when there is nothing inside)
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).clickable(enabled = hasChildren, onClick = onToggle),
            contentAlignment = Alignment.Center
        ) {
            if (hasChildren) {
                Icon(
                    Icons.Filled.KeyboardArrowDown, if (open) "Close folder" else "Open folder",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp).rotate(if (open) 0f else -90f)
                )
            }
        }
        Icon(
            if (open && hasChildren) Icons.Outlined.FolderOpen else Icons.Outlined.Folder,
            contentDescription = null,
            tint = primary,
            modifier = Modifier.size(24.dp).alpha(if (isCurrent) 0.5f else 1f)
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).alpha(if (isCurrent) 0.6f else 1f)) {
            Text(
                node.name,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = if (isCurrent) "Current folder" else note
            if (subtitle != null) {
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (selected) {
            Icon(Icons.Filled.Check, "Selected", tint = primary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun NewFolderDialog(parent: String, onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    // Characters that Android does not allow in a folder name
    val clean = name.replace(Regex("[\\\\/:*?\"<>|]"), "").trim()
    val valid = clean.isNotEmpty() && clean != "." && clean != ".."
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New folder") },
        text = {
            Column {
                Text(
                    "In ${parent.trim('/')}",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                )
            }
        },
        confirmButton = { Button(enabled = valid, onClick = { onCreate(clean) }) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * Turns flat paths ("Pictures/Instagram/Stories/") into a tree. Every folder on the way is included, so
 * "Pictures/Instagram/" appears even if only its subfolders hold pictures. Siblings are sorted by name.
 */
private fun buildFolderTree(paths: Collection<String>): List<FolderNode> {
    val all = HashSet<String>()
    for (p in paths) {
        var current = ""
        for (part in p.trim('/').split('/')) {
            if (part.isEmpty()) continue
            current += "$part/"
            all.add(current)
        }
    }
    val childrenOf = HashMap<String, MutableList<String>>()
    for (p in all) {
        val parent = p.trimEnd('/').substringBeforeLast('/', "")
        val key = if (parent.isEmpty()) "" else "$parent/"
        childrenOf.getOrPut(key) { ArrayList() }.add(p)
    }
    fun make(path: String): FolderNode = FolderNode(
        name = path.trimEnd('/').substringAfterLast('/'),
        path = path,
        children = childrenOf[path].orEmpty()
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it })
            .map { make(it) }
    )
    return childrenOf[""].orEmpty()
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it })
        .map { make(it) }
}