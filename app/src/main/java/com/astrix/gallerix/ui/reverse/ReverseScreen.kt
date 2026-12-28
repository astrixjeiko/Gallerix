package com.astrix.gallerix.ui.reverse

import android.text.format.Formatter
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.ChoiceRow
import com.astrix.gallerix.ui.components.DialogButton
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.EditorPanel
import com.astrix.gallerix.ui.components.EditorToolBar
import com.astrix.gallerix.ui.components.EditorTopBar
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.PanelTitle
import com.astrix.gallerix.ui.components.SaveMode
import com.astrix.gallerix.ui.components.SaveModeSheet
import com.astrix.gallerix.ui.components.SegmentedControl
import com.astrix.gallerix.ui.components.SettingHint
import com.astrix.gallerix.ui.components.SettingToggleRow
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.TabSpec
import com.astrix.gallerix.ui.components.ValueTag
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.rememberOriginalReplacer
import com.astrix.gallerix.ui.theme.gallerix
import com.astrix.gallerix.ui.video.TrimBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds

private enum class RevTab(val label: String, val icon: ImageVector) {
    Part("Part", Icons.Outlined.ContentCut),
    Mode("Mode", Icons.Outlined.Restore),
    Sound("Sound", Icons.AutoMirrored.Outlined.VolumeUp),
    Quality("Quality", Icons.Outlined.Compress)
}

/** 74_000 ms -> "1:14" */
private fun clock(ms: Long): String {
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}

/** null inside = the video could not be read. */
private class Probed(val info: ReverseSource?)

/**
 * Reverse Video. The video comes from [MediaViewModel.editorItem]. You choose the part to use, whether to play it
 * backwards or forwards-then-backwards (a boomerang), the speed, what happens to the sound and the quality. A new
 * video is made; the original stays, or is replaced if you choose that.
 */
@Composable
fun ReverseScreen(vm: MediaViewModel, onClose: () -> Unit) {
    val item = vm.editorItem
    if (item == null || !item.isVideo) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val context = LocalContext.current
    val probed by produceState<Probed?>(null, item.uri) {
        value = Probed(withContext(Dispatchers.IO) { probeReverse(context, item.uri, item.size) })
    }
    val info = probed?.info
    when {
        probed == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        info == null -> Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("This video could not be opened", textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            SoftButton("Close", onClose, icon = Icons.Outlined.Close)
        }
        else -> ReverseContent(vm, item, info, onClose)
    }
}

@Composable
private fun ReverseContent(vm: MediaViewModel, item: GalleryItem, info: ReverseSource, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val duration = info.durationMs.toFloat()

    var tab by remember { mutableStateOf(RevTab.Part) }
    var trim by remember { mutableStateOf(0f..duration) }
    var boomerang by remember { mutableStateOf(false) }
    var speedKey by remember { mutableStateOf("1") }
    var sound by remember { mutableStateOf(if (info.hasAudio) ReverseSound.FOLLOW else ReverseSound.OFF) }
    var quality by remember { mutableStateOf(ReverseQuality.HIGH) }
    var playing by remember { mutableStateOf(false) }
    var backwardsPreview by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var activeStart by remember { mutableStateOf(true) }
    var showSave by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf("") }
    var progress by remember { mutableFloatStateOf(0f) }
    var job by remember { mutableStateOf<Job?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val speed = when (speedKey) { "0.5" -> 0.5f; "2" -> 2f; else -> 1f }

    fun options(): ReverseOptions {
        val toEnd = trim.endInclusive >= duration - 50f
        return ReverseOptions(
            startUs = if (trim.start <= 0f) 0L else (trim.start.toDouble() * 1000.0).toLong(),
            endUs = if (toEnd) Long.MAX_VALUE / 4 else (trim.endInclusive.toDouble() * 1000.0).toLong(),
            boomerang = boomerang,
            speed = speed,
            sound = sound,
            quality = quality
        )
    }

    // ---------- preview player ----------
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(item.uri))
            prepare()
            playWhenReady = false
        }
    }
    DisposableEffect(Unit) { onDispose { player.release() } }
    // While busy the screen stays on, so the phone does not go to sleep in the middle of the work
    val view = LocalView.current
    DisposableEffect(busy) {
        view.keepScreenOn = busy
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(playing, backwardsPreview) { player.playWhenReady = playing && !backwardsPreview }
    // The clock, the loop inside the chosen part, and the rough backwards preview (stepping back a little at a time)
    LaunchedEffect(playing, trim, backwardsPreview) {
        while (true) {
            position = player.currentPosition
            if (playing && backwardsPreview) {
                val start = trim.start.toLong()
                val next = position - 150L
                val target = if (next <= start) (trim.endInclusive.toLong() - 100L).coerceAtLeast(start) else next
                player.seekTo(target)
                position = target
                delay(150.milliseconds)
                continue
            }
            if (playing && position >= trim.endInclusive.toLong()) player.seekTo(trim.start.toLong())
            delay(50.milliseconds)
        }
    }

    fun togglePlay() {
        if (!playing && player.currentPosition !in trim.start.toLong()..trim.endInclusive.toLong()) {
            player.seekTo(trim.start.toLong())
        }
        playing = !playing
    }

    fun nudge(deltaMs: Float) {
        val gap = minOf(500f, duration / 4f)
        if (activeStart) {
            val s = (trim.start + deltaMs).coerceIn(0f, trim.endInclusive - gap)
            trim = s..trim.endInclusive
            player.seekTo(s.toLong())
        } else {
            val e = (trim.endInclusive + deltaMs).coerceIn(trim.start + gap, duration)
            trim = trim.start..e
            player.seekTo((e - 200f).coerceAtLeast(trim.start).toLong())
        }
    }

    // ---------- the work ----------
    val replacer = rememberOriginalReplacer()
    fun start(mode: SaveMode) {
        player.pause()
        playing = false
        busy = true
        progress = 0f
        phase = "Starting"
        job = scope.launch {
            val result = try {
                reverseVideo(context, item.uri, info, options()) { text, fraction ->
                    phase = text
                    progress = fraction
                }
            } finally {
                busy = false
            }
            val made = result.uri
            if (made == null) {
                problem = result.message ?: "This video could not be reversed."
            } else {
                result.message?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
                if (mode == SaveMode.REPLACE) {
                    replacer(item.uri, made) { done -> if (done) { vm.refresh(); onClose() } }
                } else {
                    Toast.makeText(context, "Saved to Movies/Gallerix", Toast.LENGTH_SHORT).show()
                    vm.refresh()
                    onClose()
                }
            }
        }
    }

    SaveModeSheet(
        showSave, { showSave = false },
        if (context.contentResolver.getType(item.uri) == "video/mp4") null else "it only works on MP4 videos."
    ) { mode -> showSave = false; start(mode) }
    BackHandler { if (!busy) onClose() }

    val frameAspect = info.width.toFloat() / info.height
    val estimate = estimateReverseBytes(info, options())
    val partMs = (trim.endInclusive - trim.start).toLong()

    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        EditorTopBar(
            title = "Reverse Video",
            saveLabel = "Reverse",
            onSave = { showSave = true },
            onClose = { if (!busy) onClose() },
            modifier = Modifier.statusBarsPadding(),
            saveEnabled = !busy
        )

        // ---------- preview ----------
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.aspectRatio(frameAspect).clip(RoundedCornerShape(26.dp)).background(Color.Black)) {
                AndroidView(
                    factory = { ctx -> TextureView(ctx).also { player.setVideoTextureView(it) } },
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(58.dp)
                        .background(Color(0xCC15171C), CircleShape)
                        .clip(CircleShape)
                        .clickable { togglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        if (playing) "Pause" else "Play",
                        tint = Color(0xFFF3F4F6),
                        modifier = Modifier.size(28.dp)
                    )
                }
                if (backwardsPreview) {
                    Text(
                        "Backwards preview",
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .background(Color(0xB3111317), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFF3F4F6)
                    )
                }
                Text(
                    "${clock(position)} / ${clock(info.durationMs)}",
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .background(Color(0xB3111317), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFF3F4F6)
                )
            }
        }

        // ---------- options of the chosen tab ----------
        EditorPanel {
            when (tab) {
                RevTab.Part -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        RevStat("START", clock(trim.start.toLong()), Alignment.Start)
                        RevStat("LENGTH", clock(partMs), Alignment.CenterHorizontally)
                        RevStat("END", clock(trim.endInclusive.toLong()), Alignment.End)
                    }
                    Spacer(Modifier.height(6.dp))
                    TrimBar(
                        start = trim.start, end = trim.endInclusive, total = duration,
                        playhead = position.toFloat(),
                        onChange = { s, e, movedStart ->
                            trim = s..e
                            activeStart = movedStart
                            player.seekTo(if (movedStart) s.toLong() else (e - 200f).coerceAtLeast(s).toLong())
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().neuInset(18.dp).padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "\u22120.5s", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { nudge(-500f) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                        Text(
                            if (trim.start <= 0f && trim.endInclusive >= duration - 50f) "The whole video is used" else "Only this part is used",
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "+0.5s", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { nudge(500f) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                    SettingHint("Drag the handles to choose the part to reverse. The new video is only this part.", Modifier.padding(top = 10.dp))
                    if (trim.start > 0f || trim.endInclusive < duration - 50f) {
                        Spacer(Modifier.height(8.dp))
                        SoftButton("Use the whole video", { trim = 0f..duration }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Fullscreen)
                    }
                }

                RevTab.Mode -> {
                    PanelTitle("Mode")
                    Spacer(Modifier.height(10.dp))
                    SegmentedControl(
                        options = listOf("reverse" to "Reverse", "boomerang" to "Boomerang"),
                        selected = if (boomerang) "boomerang" else "reverse",
                        onSelect = { boomerang = it == "boomerang" }
                    )
                    SettingHint(
                        if (boomerang) "Plays the part forwards and then backwards, so it can loop smoothly."
                        else "Plays the part from its end back to its start.",
                        Modifier.padding(top = 8.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    PanelTitle("Speed") { ValueTag(if (speedKey == "1") "Normal" else "$speedKey\u00D7") }
                    ChoiceRow(
                        options = listOf("0.5" to "0.5\u00D7", "1" to "1\u00D7", "2" to "2\u00D7"),
                        selected = speedKey,
                        onSelect = { speedKey = it }
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingToggleRow(
                        title = "Preview backwards",
                        subtitle = "A rough look at the result, a few pictures a second and no sound. The saved video is smooth.",
                        checked = backwardsPreview,
                        onChange = { backwardsPreview = it }
                    )
                }

                RevTab.Sound -> {
                    if (!info.hasAudio) {
                        PanelTitle("Sound")
                        SettingHint("This video has no sound.", Modifier.padding(top = 8.dp))
                    } else {
                        PanelTitle("Sound")
                        Spacer(Modifier.height(10.dp))
                        ChoiceRow(
                            options = listOf("follow" to "Reversed", "original" to "Original", "off" to "Off"),
                            selected = when (sound) {
                                ReverseSound.FOLLOW -> "follow"
                                ReverseSound.ORIGINAL -> "original"
                                ReverseSound.OFF -> "off"
                            },
                            onSelect = {
                                sound = when (it) {
                                    "follow" -> ReverseSound.FOLLOW
                                    "original" -> ReverseSound.ORIGINAL
                                    else -> ReverseSound.OFF
                                }
                            }
                        )
                        SettingHint(
                            when (sound) {
                                ReverseSound.FOLLOW -> "The sound plays backwards, together with the picture."
                                ReverseSound.ORIGINAL -> "The sound plays normally while the picture runs backwards."
                                ReverseSound.OFF -> "The new video has no sound."
                            },
                            Modifier.padding(top = 8.dp)
                        )
                        if (speed != 1f && sound != ReverseSound.OFF) {
                            SettingHint("The sound is left out when the speed is not 1\u00D7.", Modifier.padding(top = 6.dp))
                        }
                    }
                }

                RevTab.Quality -> {
                    PanelTitle("Quality") { ValueTag("About ${Formatter.formatShortFileSize(context, estimate)}") }
                    Spacer(Modifier.height(10.dp))
                    ChoiceRow(
                        options = ReverseQuality.entries.map { it.name to it.label },
                        selected = quality.name,
                        onSelect = { name -> quality = ReverseQuality.entries.first { it.name == name } }
                    )
                    SettingHint(
                        "The video is made again from the first picture to the last, so it is never exactly as sharp as the original. " +
                                "High keeps about the same detail, Small makes a smaller file.",
                        Modifier.padding(top = 8.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingHint(
                        "${info.width}\u00D7${info.height}, ${info.fps.toInt()} pictures a second, ${clock(info.durationMs)} long." +
                                " It takes roughly ${workEstimate(info, partMs, boomerang)}.",
                    )
                    if (info.hdr) {
                        SettingHint(
                            "This is an HDR video. It may fail, or look flatter after reversing.",
                            Modifier.padding(top = 6.dp)
                        )
                    }
                    if (partMs > 5 * 60_000L) {
                        SettingHint(
                            "This is a long part. Keep Gallerix open and the screen on while it works.",
                            Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
        }

        EditorToolBar(
            tabs = RevTab.entries.map { TabSpec(it.label, it.icon) },
            selectedIndex = tab.ordinal,
            onSelect = { tab = RevTab.entries[it] }
        )
    }

    if (busy) {
        NeuAlertDialog(
            onDismissRequest = {},
            title = { Text(phase.ifBlank { "Working" }) },
            text = {
                Column {
                    LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    Text("${(progress * 100).toInt()}%", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Keep Gallerix open while it works. Longer videos take longer.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            },
            confirmButton = {},
            dismissButton = { DialogTextButton(onClick = { job?.cancel() }) { Text("Cancel") } }
        )
    }
    problem?.let { message ->
        NeuAlertDialog(
            onDismissRequest = { problem = null },
            title = { Text("Could not reverse") },
            text = { Text(message) },
            confirmButton = { DialogButton(onClick = { problem = null }) { Text("OK") } }
        )
    }
}

/** "1 minute", "3 to 4 minutes": a rough guess of the time, from the size of the picture and the length of the part. */
private fun workEstimate(info: ReverseSource, partMs: Long, boomerang: Boolean): String {
    val megapixels = info.width.toDouble() * info.height / 2_073_600.0
    val seconds = partMs / 1000.0 * megapixels.coerceIn(0.3, 4.0) * 0.7 * (if (boomerang) 1.8 else 1.0)
    val minutes = seconds / 60.0
    return when {
        minutes < 0.5 -> "less than a minute"
        minutes < 1.5 -> "a minute"
        else -> "${max(1, (minutes * 0.8).toInt())} to ${(minutes * 1.3).toInt() + 1} minutes"
    }
}

@Composable
private fun RevStat(label: String, value: String, align: Alignment.Horizontal) {
    Column(horizontalAlignment = align) {
        Text(
            label, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp, color = MaterialTheme.gallerix.textTertiary
        )
        Text(value, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    }
}