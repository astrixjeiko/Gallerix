package com.astrix.gallerix.ui.storage

import android.os.Environment
import android.os.StatFs
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.albums.MoreButton
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.SafeThumbnail
import com.astrix.gallerix.ui.components.SegmentedControl
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.theme.PillCyan
import com.astrix.gallerix.ui.theme.PillOcean
import com.astrix.gallerix.ui.theme.PillViolet
import com.astrix.gallerix.ui.theme.gallerix

/** Compress takes this many files at once. */
private const val CompressLimit = 30
private const val Largest = 100
/** Large files shown at first, and how many each "See more" adds. */
private const val FirstShown = 8
private const val MoreShown = 12

private class Folder(val path: String, val files: List<GalleryItem>) {
    val bytes = files.sumOf { it.size }
    val name = path.trimEnd('/').substringAfterLast('/').ifEmpty { "Phone storage" }
}

/** What takes up space. [onOpen] goes to another screen of the app by its route. */
@Composable
fun StorageScreen(vm: MediaViewModel, onOpen: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val library by vm.items.collectAsStateWithLifecycle()
    val trash by vm.trash.collectAsStateWithLifecycle()
    var view by rememberSaveable { mutableStateOf("files") }
    var kind by rememberSaveable { mutableStateOf("all") }
    var folderPath by rememberSaveable { mutableStateOf<String?>(null) }   // showing one folder's files
    var chosen by rememberSaveable { mutableStateOf(longArrayOf()) }

    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    // read again when the library changes
    val phone = remember(library, trash) {
        runCatching { StatFs(Environment.getDataDirectory().path).let { it.totalBytes to it.availableBytes } }
            .getOrDefault(0L to 0L)
    }
    val videos = remember(library) { library.filter { it.isVideo }.sumOf { it.size } }
    val gifs = remember(library) { library.filter { it.isGif }.sumOf { it.size } }
    val photos = remember(library) { library.sumOf { it.size } - videos - gifs }
    val trashed = remember(trash) { trash.sumOf { it.size } }
    val folders = remember(library) {
        library.groupBy { it.folderPath }.map { Folder(it.key, it.value) }.sortedByDescending { it.bytes }
    }
    val files = remember(library, kind, folderPath) {
        library.asSequence()
            .filter { folderPath == null || it.folderPath == folderPath }
            .filter {
                when (kind) {
                    "videos" -> it.isVideo
                    "photos" -> !it.isVideo
                    else -> true
                }
            }
            .sortedByDescending { it.size }
            .take(Largest)
            .toList()
    }
    // starts short again when you change the filter or folder
    var shown by rememberSaveable(kind, folderPath) { mutableIntStateOf(FirstShown) }
    // in the order of the list, and without anything that has since gone
    val selected = remember(library, chosen) {
        val ids = chosen.toHashSet()
        library.filter { it.id in ids }
    }

    fun toggle(id: Long) {
        chosen = when {
            id in chosen -> chosen.filter { it != id }.toLongArray()
            selected.size >= CompressLimit -> {
                Toast.makeText(context, "Compress takes up to $CompressLimit files at once", Toast.LENGTH_SHORT).show()
                chosen
            }
            else -> chosen + id
        }
    }

    // one large file
    val fileRow: @Composable (GalleryItem) -> Unit = { file ->
        val picked = file.id in chosen
        Row(
            Modifier.fillMaxWidth().neuRaised(18.dp, NeuDepth.Card)
                .clip(RoundedCornerShape(18.dp)).clickable { toggle(file.id) }.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).clickable {
                    vm.openViewer(files, files.indexOf(file))
                    onOpen("viewer")
                }
            ) {
                SafeThumbnail(item = file, size = 180, contentDescription = file.displayName, modifier = Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(file.displayName, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(if (file.isVideo) "Video" else if (file.isGif) "GIF" else "Photo", file.folderPath)
                        .joinToString(" \u00B7 "),
                    fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(size(file.size), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(
                Modifier.size(24.dp)
                    .background(if (picked) MaterialTheme.gallerix.accent else Color.Transparent, CircleShape)
                    .border(1.5.dp, MaterialTheme.gallerix.accent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (picked) Icon(
                    Icons.Filled.Check, "Selected", Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.background
                )
            }
        }
    }

    BackHandler {
        when {
            folderPath != null -> folderPath = null
            chosen.isNotEmpty() -> chosen = longArrayOf()
            else -> onClose()
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Storage", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            RoundIconButton(Icons.Filled.Close, "Close", onClose)
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "summary") {
                val (total, free) = phone
                val other = (total - free - photos - videos - gifs - trashed).coerceAtLeast(0)
                val parts = listOf(
                    Triple("Videos", videos, PillViolet),
                    Triple("Photos", photos, PillCyan),
                    Triple("GIFs", gifs, PillOcean),
                    Triple("Trash", trashed, Color(0xFFE5737A)),
                    Triple("Everything else", other, Color(0xFF8A8A8E))
                )
                Column(Modifier.fillMaxWidth().neuRaised(22.dp, NeuDepth.Card).padding(16.dp)) {
                    Text("${size(free)} free of ${size(total)}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        Modifier.padding(vertical = 12.dp).fillMaxWidth().height(14.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = .08f))
                    ) {
                        parts.forEach { (_, bytes, colour) ->
                            if (bytes > 0) Box(Modifier.weight(bytes.toFloat()).fillMaxHeight().background(colour))
                        }
                        if (free > 0) Spacer(Modifier.weight(free.toFloat()))
                    }
                    parts.forEach { (label, bytes, colour) ->
                        Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).background(colour, CircleShape))
                            Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
                            Text(size(bytes), fontSize = 13.sp)
                        }
                    }
                    if (trashed > 0) Box(Modifier.padding(top = 12.dp)) {
                        SoftButton("Open Trash to free ${size(trashed)}", onClick = { onOpen("trash") }, icon = Icons.Outlined.Delete)
                    }
                }
            }

            item(key = "tabs") {
                val path = folderPath
                if (path != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        folders.firstOrNull { it.path == path }?.name ?: "Folder",
                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
                    )
                    SoftButton("All folders", onClick = { folderPath = null }, icon = Icons.Outlined.FolderOpen)
                } else SegmentedControl(listOf("files" to "Large files", "folders" to "Big folders"), view, { view = it })
            }

            if (view == "folders" && folderPath == null) {
                val biggest = folders.firstOrNull()?.bytes?.coerceAtLeast(1) ?: 1L
                items(folders, key = { "folder:${it.path}" }) { folder ->
                    Column(
                        Modifier.fillMaxWidth().neuRaised(18.dp, NeuDepth.Card)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { folderPath = folder.path; kind = "all" }
                            .padding(14.dp)
                    ) {
                        Row {
                            Text(
                                folder.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                            )
                            Text(size(folder.bytes), fontSize = 13.sp)
                        }
                        Text(
                            "${folder.files.size} ${if (folder.files.size == 1) "file" else "files"} \u00B7 ${folder.path}",
                            fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        // how it compares with the biggest folder
                        Box(
                            Modifier.padding(top = 8.dp).fillMaxWidth((folder.bytes.toFloat() / biggest).coerceIn(.01f, 1f))
                                .height(6.dp).background(MaterialTheme.gallerix.accent, CircleShape)
                        )
                    }
                }
            } else {
                item(key = "kind") {
                    SegmentedControl(listOf("all" to "All", "videos" to "Videos", "photos" to "Photos"), kind, { kind = it })
                }
                item(key = "hint") {
                    Text(
                        "Tap a row to select it for Compress, or the picture to look at it.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(files.take(shown), key = { it.id }) { file -> fileRow(file) }
                if (files.size > shown) item(key = "more") {
                    val background = MaterialTheme.colorScheme.background
                    // the next file shows through a fade, like the Pinned albums
                    Box {
                        Box(Modifier.padding(bottom = 20.dp)) { fileRow(files[shown]) }
                        Box(
                            Modifier.matchParentSize().background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.15f to Color.Transparent,
                                    0.78f to background,
                                    1f to background
                                )
                            )
                            // taps on the faded row do nothing
                            .pointerInput(Unit) { detectTapGestures { } }
                        )
                        MoreButton(
                            "See more", Icons.Filled.KeyboardArrowDown,
                            Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)
                        ) { shown += MoreShown }
                    }
                } else if (files.size > FirstShown) item(key = "less") {
                    Box(Modifier.fillMaxWidth().padding(top = 2.dp), contentAlignment = Alignment.Center) {
                        MoreButton("Show less", Icons.Filled.KeyboardArrowUp) { shown = FirstShown }
                    }
                }
            }
        }

        if (selected.isNotEmpty()) Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SoftButton("Clear", onClick = { chosen = longArrayOf() }, icon = Icons.Outlined.Close)
            GradientButton(
                "Compress ${selected.size} \u00B7 ${size(selected.sumOf { it.size })}",
                onClick = {
                    vm.openCompress(selected.sortedByDescending { it.size })
                    chosen = longArrayOf()
                    onOpen("compress")
                }, icon = Icons.Outlined.Compress
            )
        } else Spacer(Modifier.navigationBarsPadding())
    }
}
