package com.astrix.gallerix.ui.duplicates

import android.app.Activity
import android.content.Context
import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.astrix.gallerix.data.FileOps
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.DialogButton
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.SafeThumbnail
import com.astrix.gallerix.ui.components.SegmentedControl
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Keeps the results while you look at them or turn the phone. */
class DuplicatesViewModel : ViewModel() {
    private var files: List<Scanned> = emptyList()
    var groups by mutableStateOf<List<DupGroup>>(emptyList())
        private set
    var grouping by mutableStateOf(false)
        private set
    var sorted by mutableStateOf(0f)   // 0 to 1 while grouping
        private set
    var level by mutableStateOf(Likeness.NORMAL)
        private set
    var selected by mutableStateOf<Set<Long>>(emptySet())

    private var job: Job? = null
    private var favourites: Set<String> = emptySet()

    /** Takes the scanner's results, and again whenever files leave them. */
    fun use(context: Context, found: List<Scanned>, favouriteIds: Set<String>) {
        if (found === files) return
        files = found
        favourites = favouriteIds
        val ids = found.mapTo(HashSet()) { it.item.id }
        selected = selected.filter { it in ids }.toSet()
        regroup(context)
    }

    private fun regroup(context: Context) {
        val app = context.applicationContext
        job?.cancel()
        job = viewModelScope.launch { group(app) }
    }

    fun changeLevel(context: Context, value: Likeness) {
        level = value
        selected = emptySet()
        regroup(context)
    }

    private fun prefs(context: Context) = context.getSharedPreferences("duplicates", Context.MODE_PRIVATE)

    private suspend fun group(context: Context) {
        val list = files
        grouping = true
        sorted = 0f
        val ignored = prefs(context).getStringSet("ignored", emptySet()).orEmpty()
        groups = withContext(Dispatchers.Default) {
            findGroups(list, favourites, level) {
                ensureActive()   // a newer request stops this one
                sorted = it
            }
        }.filter { it.key !in ignored }
        grouping = false
    }

    /** "These are not duplicates": never show this same set again. */
    fun ignore(context: Context, group: DupGroup) {
        val prefs = prefs(context)
        val ignored = prefs.getStringSet("ignored", emptySet()).orEmpty() + group.key
        prefs.edit { putStringSet("ignored", ignored) }
        groups = groups - group
        selected = selected - group.files.map { it.item.id }.toSet()
    }
}

@Composable
fun DuplicatesScreen(vm: MediaViewModel, favouriteIds: Set<String>, onClose: () -> Unit) {
    val context = LocalContext.current
    val finder: DuplicatesViewModel = viewModel()
    val library by vm.items.collectAsStateWithLifecycle()
    val scanner by DuplicateScanner.state.collectAsStateWithLifecycle()
    val files = scanner.files
    // no results (Android closed the app since the scan): go back to Settings, where it can be run again
    LaunchedEffect(files) {
        if (files == null) onClose() else finder.use(context, files, favouriteIds)
    }
    var show by remember { mutableStateOf("all") }
    var viewing by remember { mutableStateOf<Pair<String, Int>?>(null) }   // group key and position
    var confirm by remember { mutableStateOf(false) }
    var waiting by remember { mutableStateOf<List<Scanned>>(emptyList()) }   // still to be trashed

    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    // files deleted elsewhere leave the results too
    LaunchedEffect(library, files) {
        val known = files ?: return@LaunchedEffect
        if (library.isEmpty()) return@LaunchedEffect
        val alive = library.mapTo(HashSet()) { it.id }
        val gone = known.filter { it.item.id !in alive }.map { it.item.id }.toSet()
        if (gone.isNotEmpty()) DuplicateScanner.removed(gone)
    }

    // Android asks you to approve; very large selections go in several rounds
    val trash = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val sent = waiting.take(500)
            DuplicateScanner.removed(sent.map { it.item.id }.toSet())
            waiting = waiting.drop(500)
            vm.refresh()
        } else waiting = emptyList()
    }
    LaunchedEffect(waiting) {
        if (waiting.isNotEmpty()) trash.launch(
            IntentSenderRequest.Builder(
                FileOps.trashRequest(context, waiting.take(500).map { it.item.uri }, true)
            ).build()
        )
    }

    BackHandler { onClose() }

    val all = finder.groups
    val shown = all.filter { show == "all" || it.exact == (show == "exact") }
    val chosen = all.flatMap { it.files }.filter { it.item.id in finder.selected }.distinctBy { it.item.id }

    fun toggle(id: Long) {
        finder.selected = if (id in finder.selected) finder.selected - id else finder.selected + id
    }
    /** Everything but the first, never a favourite. */
    fun extras(g: DupGroup) = g.files.drop(1).filter { it.item.id.toString() !in favouriteIds }.map { it.item.id }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Duplicates", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            // the progress shows in Settings, so go back there
            SoftButton("Scan again", onClick = {
                DuplicateScanner.start(context, library)
                onClose()
            }, icon = Icons.Outlined.Refresh)
            Spacer(Modifier.width(10.dp))
            RoundIconButton(Icons.Filled.Close, "Close", onClose)
        }

        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SegmentedControl(listOf("all" to "All", "exact" to "Exact copies", "similar" to "Similar"), show, { show = it })
            SegmentedControl(
                Likeness.entries.map { it.name to it.label }, finder.level.name,
                { finder.changeLevel(context, Likeness.valueOf(it)) }
            )
            Text(
                if (finder.grouping) "Sorting... ${(finder.sorted * 100).toInt()}%"
                else "${shown.size} ${if (shown.size == 1) "group" else "groups"} \u00B7 up to ${size(shown.sumOf { it.extra })} in extras",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (shown.any { it.exact }) SoftButton("Select exact copies", onClick = {
                    finder.selected += shown.filter { it.exact }.flatMap { extras(it) }
                }, icon = Icons.Outlined.DoneAll)
                if (finder.selected.isNotEmpty()) SoftButton("Clear", onClick = { finder.selected = emptySet() }, icon = Icons.Outlined.Close)
            }
        }

        if (shown.isEmpty() && !finder.grouping) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("Nothing to clean up here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(shown, key = { "${it.exact}:${it.key}" }) { group ->
                Column(Modifier.fillMaxWidth().neuRaised(22.dp, NeuDepth.Card).padding(14.dp)) {
                    Text(
                        "${group.files.size} ${if (group.exact) "identical copies" else "similar shots"} \u00B7 ${size(group.files.sumOf { it.item.size })}",
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(
                        Modifier.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(group.files, key = { it.item.id }) { file ->
                            val picked = file.item.id in finder.selected
                            Column(Modifier.width(104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier.size(104.dp).clip(RoundedCornerShape(14.dp))
                                        .border(
                                            2.dp, if (picked) MaterialTheme.gallerix.accent else Color.Transparent,
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable { viewing = group.key to group.files.indexOf(file) }
                                ) {
                                    SafeThumbnail(item = file.item, size = 240, contentDescription = file.item.displayName, modifier = Modifier.fillMaxSize())
                                    Box(
                                        Modifier.align(Alignment.TopEnd).size(40.dp).clickable { toggle(file.item.id) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            Modifier.size(22.dp)
                                                .background(if (picked) MaterialTheme.gallerix.accent else Color(0x88000000), CircleShape)
                                                .border(1.5.dp, Color.White, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (picked) Icon(
                                                Icons.Filled.Check, "Selected", Modifier.size(14.dp),
                                                tint = MaterialTheme.colorScheme.background
                                            )
                                        }
                                    }
                                    if (file === group.files.first()) Text(
                                        "Keep", color = Color.White, fontSize = 10.sp,
                                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                                            .background(Color(0xAA000000), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Text(size(file.item.size), fontSize = 11.sp)
                                Text(
                                    file.item.folderPath.trimEnd('/').substringAfterLast('/'), fontSize = 10.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SoftButton("Select extras", onClick = { finder.selected += extras(group) }, icon = Icons.Outlined.DoneAll)
                        SoftButton("Not duplicates", onClick = { finder.ignore(context, group) }, icon = Icons.Outlined.Block)
                    }
                }
            }
        }

        if (chosen.isNotEmpty()) Box(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), contentAlignment = Alignment.Center
        ) {
            GradientButton(
                "Move ${chosen.size} to Trash \u00B7 ${size(chosen.sumOf { it.item.size })}",
                onClick = { confirm = true }, enabled = waiting.isEmpty(), icon = Icons.Outlined.Delete
            )
        } else Spacer(Modifier.navigationBarsPadding())
    }

    if (confirm) {
        val emptied = all.count { g -> g.files.all { it.item.id in finder.selected } }
        NeuAlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Move ${chosen.size} to Trash?") },
            text = {
                Text(
                    (if (emptied > 0) "In $emptied ${if (emptied == 1) "group" else "groups"} every copy is selected, so none would be left. " else "") +
                            "You can restore them from Trash for about 30 days. The space is freed when the Trash is emptied."
                )
            },
            confirmButton = {
                DialogButton(onClick = { confirm = false; waiting = chosen }, danger = true) { Text("Move to Trash") }
            },
            dismissButton = { DialogTextButton(onClick = { confirm = false }) { Text("Cancel") } }
        )
    }

    viewing?.let { (key, at) ->
        val group = all.firstOrNull { it.key == key }
        val file = group?.files?.getOrNull(at)
        if (file == null) viewing = null
        else Dialog(onDismissRequest = { viewing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AsyncImage(
                    file.item.uri, file.item.displayName, Modifier.weight(1f).fillMaxWidth(),
                    contentScale = ContentScale.Fit
                )
                Text(file.item.displayName, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        "${at + 1} of ${group.files.size}",
                        size(file.item.size),
                        if (file.pixels > 0) "%.1f MP".format(file.pixels / 1_000_000f) else null,
                        DateFormat.getMediumDateFormat(context).format(file.item.dateCreated) + " " +
                                DateFormat.getTimeFormat(context).format(file.item.dateCreated),
                        file.item.folderPath
                    ).joinToString("  \u00B7  "),
                    color = Color(0xFFBBBBBB), fontSize = 12.sp, textAlign = TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton("Previous", onClick = { viewing = key to (at - 1 + group.files.size) % group.files.size }, icon = Icons.Outlined.ChevronLeft)
                    GradientButton(
                        if (file.item.id in finder.selected) "Unselect" else "Select",
                        onClick = { toggle(file.item.id) }, icon = Icons.Outlined.CheckCircle
                    )
                    SoftButton("Next", onClick = { viewing = key to (at + 1) % group.files.size }, icon = Icons.Outlined.ChevronRight)
                }
                SoftButton("Close", onClick = { viewing = null }, icon = Icons.Outlined.Close)
            }
        }
    }
}
