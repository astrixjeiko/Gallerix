package com.astrix.gallerix.ui.compress

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.ChoiceRow
import com.astrix.gallerix.ui.components.DialogButton
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.FastScrollbar
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.NeuCard
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.SaveMode
import com.astrix.gallerix.ui.components.SaveModeSheet
import com.astrix.gallerix.ui.components.SegmentedControl
import com.astrix.gallerix.ui.components.SettingHint
import com.astrix.gallerix.ui.components.SettingLabel
import com.astrix.gallerix.ui.components.SettingToggleRow
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.rememberBatchReplacer
import com.astrix.gallerix.ui.components.sameFileType
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Tools > Compress. Makes photos, videos and GIFs smaller in file size, one or many at once.
 * "Keep original resolution" (on by default) only squeezes the file; turn it off to also shrink the pixels.
 * The new copies are saved next to your other Gallerix files, the originals are never changed.
 * The files come from [MediaViewModel.compressItems].
 */
@Composable
fun CompressScreen(
    vm: MediaViewModel,
    onClose: () -> Unit,
    keepExif: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val files = remember { vm.compressItems }
    if (files.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    var level by remember { mutableStateOf(CompressLevel.BALANCED) }
    var keepResolution by remember { mutableStateOf(true) }
    var tier by remember { mutableStateOf(SizeTier.MEDIUM) }
    var photoFormat by remember { mutableStateOf(PhotoFormat.AUTO) }

    var progress by remember { mutableStateOf<Float?>(null) }   // not null while working
    var working by remember { mutableIntStateOf(0) }              // which file is being made, from 1
    var job by remember { mutableStateOf<Job?>(null) }
    var summary by remember { mutableStateOf<List<CompressResult>?>(null) }
    var cancelled by remember { mutableStateOf(false) }

    val photos = files.count { !it.isVideo && !it.isGif }
    val videos = files.count { it.isVideo }
    val gifs = files.count { it.isGif }
    val totalBytes = files.sumOf { it.size }

    var showSave by remember { mutableStateOf(false) }
    val batchReplacer = rememberBatchReplacer()

    fun start(mode: SaveMode) {
        val settings = CompressSettings(level, keepResolution, tier, photoFormat, keepExif)
        progress = 0f
        cancelled = false
        job = scope.launch {
            val results = ArrayList<CompressResult>()
            try {
                files.forEachIndexed { i, item ->
                    working = i + 1
                    val report: (Float) -> Unit = { p -> progress = ((i + p) / files.size).coerceIn(0f, 1f) }
                    val result = try {
                        when {
                            item.isVideo -> CompressOps.video(context, item, settings, report)
                            item.isGif -> CompressOps.gif(context, item, settings, report)
                            else -> CompressOps.photo(context, item, settings, report)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: OutOfMemoryError) {
                        CompressResult(CompressStatus.FAILED, item.size)
                    } catch (e: Exception) {
                        CompressResult(CompressStatus.FAILED, item.size)
                    }
                    results += result
                }
            } catch (e: CancellationException) {
                cancelled = true
            } finally {
                progress = null
                job = null
            }
            if (mode == SaveMode.REPLACE && !cancelled) {
                // only files whose compressed copy is the same type can safely overwrite the original
                val pairs = results.mapIndexedNotNull { i, r ->
                    val out = r.outUri
                    if (r.status == CompressStatus.DONE && out != null && sameFileType(context, files[i].uri, out)) files[i].uri to out else null
                }
                if (pairs.isNotEmpty()) {
                    batchReplacer(pairs) { replaced ->
                        vm.refresh()
                        if (replaced != null) summary = results
                    }
                    return@launch
                }
            }
            vm.refresh()
            summary = results
        }
    }

    SaveModeSheet(
        showSave, { showSave = false }, null,
        extra = {
            Text(
                "Replace overwrites each original with its compressed version. A file whose compressed version is a different type stays as a separate copy.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    ) { mode -> showSave = false; start(mode) }

    CompressFrame(
        onClose = onClose,
        onCompress = { showSave = true },
        compressEnabled = progress == null,
        preview = {
            if (files.size == 1) {
                AsyncImage(
                    model = files.first().uri,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp))
                )
            } else {
                val gridState = rememberLazyGridState()
                Box(Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(96.dp),
                        contentPadding = PaddingValues(end = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(files, key = { it.id }) { Tile(it) }
                    }
                    FastScrollbar(state = gridState, modifier = Modifier.align(Alignment.TopEnd))
                }
            }
        }
    ) {
        // What was chosen
        Text(
            buildList {
                if (photos > 0) add(if (photos == 1) "1 photo" else "$photos photos")
                if (videos > 0) add(if (videos == 1) "1 video" else "$videos videos")
                if (gifs > 0) add(if (gifs == 1) "1 GIF" else "$gifs GIFs")
            }.joinToString("  \u2022  "),
            fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.gallerix.accent
        )
        Text(
            "Now ${Formatter.formatFileSize(context, totalBytes)}",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SettingLabel("Compression")
        SegmentedControl(
            CompressLevel.entries.map { it.name to it.label },
            selected = level.name,
            onSelect = { level = CompressLevel.valueOf(it) }
        )
        SettingHint(level.hint)

        SettingToggleRow(
            title = "Keep original resolution",
            subtitle = if (keepResolution) "Only the file gets smaller. The pictures keep every pixel."
            else "Pictures are also made smaller in pixels, as set below.",
            checked = keepResolution,
            onChange = { keepResolution = it }
        )
        if (!keepResolution) {
            SettingLabel("Largest size")
            SegmentedControl(
                SizeTier.entries.map { it.name to it.label },
                selected = tier.name,
                onSelect = { tier = SizeTier.valueOf(it) }
            )
            SettingHint(tier.description + " Anything already smaller is left at its size.")
        }

        if (photos > 0) {
            SettingLabel("Photos are saved as")
            ChoiceRow(
                PhotoFormat.entries.map { it.name to it.label },
                selected = photoFormat.name,
                onSelect = { photoFormat = PhotoFormat.valueOf(it) }
            )
            SettingHint(
                "Auto saves JPG, or WEBP for photos with see-through areas."
            )
        }
    }

    progress?.let { p ->
        NeuAlertDialog(
            onDismissRequest = {},
            title = { Text(if (files.size == 1) "Compressing" else "Compressing $working of ${files.size}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LinearProgressIndicator(progress = { p.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    Text("${(p * 100).roundToInt()}%")
                    Text("Keep Gallerix open until it finishes.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { DialogTextButton(onClick = { job?.cancel() }) { Text("Cancel") } }
        )
    }

    summary?.let { results ->
        val done = results.filter { it.status == CompressStatus.DONE }
        val small = results.count { it.status == CompressStatus.ALREADY_SMALL }
        val failed = results.count { it.status == CompressStatus.FAILED }
        val before = done.sumOf { it.originalBytes }
        val after = done.sumOf { it.outBytes }
        val saved = (before - after).coerceAtLeast(0L)
        NeuAlertDialog(
            onDismissRequest = {},
            title = { Text(if (cancelled) "Stopped" else if (done.isEmpty()) "Nothing to save" else "Done") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (done.isNotEmpty()) {
                        Text(
                            "${done.size} compressed. Saved ${Formatter.formatFileSize(context, saved)}" +
                                    if (before > 0) " (${(saved * 100 / before)}% smaller)." else ".",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (small > 0) {
                        Text(
                            "$small already small enough, so ${if (small == 1) "it was" else "they were"} left alone.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (failed > 0) {
                        Text(
                            "$failed could not be compressed.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (cancelled && results.size < files.size) {
                        Text(
                            "${files.size - results.size} not started.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (done.isNotEmpty()) {
                        Text(
                            "The new copies are in your gallery. Your originals are untouched.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = { DialogButton(onClick = onClose) { Text("Done") } },
            dismissButton = {
                if (done.isNotEmpty()) DialogTextButton(onClick = { summary = null }) { Text("Compress again") }
            }
        )
    }
}

/** One picture in the grid, with its size and a small badge for videos and GIFs. */
@Composable
private fun Tile(item: GalleryItem) {
    val context = LocalContext.current
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Text(
            Formatter.formatShortFileSize(context, item.size),
            color = Color.White, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(5.dp)
                .background(Color(0x99000000), RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
        if (item.isVideo) {
            Icon(
                Icons.Outlined.Videocam, null, tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(18.dp)
            )
        } else if (item.isGif) {
            Text(
                "GIF", color = Color.White, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .background(Color(0x99000000), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

/** The layout all tools share: top bar, the picture(s) in a sunken frame, and the options on a raised card. */
@Composable
private fun CompressFrame(
    onClose: () -> Unit,
    onCompress: () -> Unit,
    compressEnabled: Boolean,
    preview: @Composable () -> Unit,
    options: @Composable () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GradientButton("Start", onClick = onCompress, enabled = compressEnabled)
            Spacer(Modifier.width(14.dp))
            Text(
                "Compress", fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, modifier = Modifier.weight(1f)
            )
            RoundIconButton(Icons.Filled.Close, "Close", onClose)
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .neuInset(26.dp)
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) { preview() }

        Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            NeuCard(radius = 26.dp, padding = PaddingValues(16.dp)) {
                Column(
                    Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) { options() }
            }
        }
    }
}