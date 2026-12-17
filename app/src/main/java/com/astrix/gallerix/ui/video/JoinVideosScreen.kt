package com.astrix.gallerix.ui.video

import android.annotation.SuppressLint
import android.text.format.Formatter
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.DialogTextButton
import com.astrix.gallerix.ui.components.DragHandle
import com.astrix.gallerix.ui.components.EditorTopBar
import com.astrix.gallerix.ui.components.FastScrollbar
import com.astrix.gallerix.ui.components.NeuAlertDialog
import com.astrix.gallerix.ui.components.NeuCard
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.NeuSwitch
import com.astrix.gallerix.ui.components.SettingHint
import com.astrix.gallerix.ui.components.SettingLabel
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.ValueTag
import com.astrix.gallerix.ui.components.formatDuration
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.components.rememberLazyReorderState
import com.astrix.gallerix.ui.components.reorderContainer
import com.astrix.gallerix.ui.components.reorderHandle
import com.astrix.gallerix.ui.theme.gallerix
import com.astrix.gallerix.ui.tools.ToolKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/** The first video decides the shape of the joined one. info is null when it could not be read. */
private class FirstInfo(val info: VideoInfo?)

/** The frame of the joined video: the first clip's shape, at most 1920 pixels on the long side, even numbers. */
private fun outputSize(info: VideoInfo?): Pair<Int, Int> {
    val w = info?.width ?: 1280
    val h = info?.height ?: 720
    val scale = minOf(1f, 1920f / maxOf(w, h))
    val outW = (((w * scale) / 2f).toInt() * 2).coerceAtLeast(2)
    val outH = (((h * scale) / 2f).toInt() * 2).coerceAtLeast(2)
    return outW to outH
}

@Composable
fun JoinVideosScreen(
    vm: MediaViewModel,
    onClose: () -> Unit,
    // Called with the clips as they are now (order included), to open the picker for more
    onAddMore: (List<GalleryItem>) -> Unit = { onClose() }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clips = remember { mutableStateListOf<GalleryItem>().apply { addAll(vm.joinItems) } }

    if (clips.isEmpty()) {
        // Nothing to join (for example the app was restarted): go back
        LaunchedEffect(Unit) { onClose() }
        return
    }

    var saving by remember { mutableStateOf(false) }
    var exportJob by remember { mutableStateOf<Job?>(null) }
    var playing by remember { mutableStateOf(false) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var aspect by remember { mutableFloatStateOf(16f / 9f) }
    var positionMs by remember { mutableLongStateOf(0L) }       // how far into the whole joined video
    // Loudness of each clip (by clip id): 1 = as it is, 0 = silent. Saved, so it is still here after adding more videos.
    val volumes = rememberSaveable(
        saver = listSaver<SnapshotStateMap<Long, Float>, Any>(
            save = { map -> map.flatMap { (id, level) -> listOf(id, level) } },
            restore = { flat ->
                val restored = mutableStateMapOf<Long, Float>()
                var k = 0
                while (k + 1 < flat.size) { restored[flat[k] as Long] = flat[k + 1] as Float; k += 2 }
                restored
            }
        )
    ) { mutableStateMapOf() }

    // The first clip sets the shape of the result
    val firstUri = clips.firstOrNull()?.uri
    val first by produceState<FirstInfo?>(null, firstUri) {
        value = firstUri?.let { FirstInfo(withContext(Dispatchers.IO) { readInfo(context, it) }) }
    }
    LaunchedEffect(first) {
        first?.info?.let { aspect = it.width.toFloat() / it.height }
    }

    // ---------- preview player: plays the clips one after another, in the chosen order ----------
    val player = remember { ExoPlayer.Builder(context).build().apply { playWhenReady = false } }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentIndex = player.currentMediaItemIndex
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    val order = clips.map { it.id }
    LaunchedEffect(order) {
        player.setMediaItems(clips.map { MediaItem.fromUri(it.uri) })
        player.prepare()
        currentIndex = 0
    }

    val totalMs = clips.sumOf { it.durationMs }
    val canSave = clips.size >= 2 && first != null && !saving

    fun save() {
        player.pause()
        saving = true
        val (width, height) = outputSize(first?.info)
        val uris = clips.map { it.uri }
        val loudness = clips.map { volumes[it.id] ?: 1f }
        exportJob = scope.launch {
            val uri = try {
                exportJoined(context, uris, width, height, loudness)
            } finally {
                saving = false
            }
            if (uri != null) {
                Toast.makeText(context, "Saved to Movies/Gallerix", Toast.LENGTH_SHORT).show()
                vm.refresh()
                onClose()
            } else {
                Toast.makeText(context, "Could not join the videos", Toast.LENGTH_SHORT).show()
            }
        }
    }

    BackHandler { if (!saving) onClose() }

    // Keep the clock moving: the time before the current clip, plus how far into it
    LaunchedEffect(order) {
        while (true) {
            val index = player.currentMediaItemIndex.coerceIn(0, (clips.size - 1).coerceAtLeast(0))
            positionMs = clips.take(index).sumOf { it.durationMs } + player.currentPosition
            // The preview plays each clip at its own loudness (it cannot play louder than normal)
            player.volume = (volumes[clips.getOrNull(index)?.id] ?: 1f).coerceAtMost(1f)
            delay(100.milliseconds)
        }
    }

    fun togglePlay() {
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition(0)
            player.play()
        }
    }

    // Jumps to a point of the whole joined video
    fun seekTotal(target: Long) {
        var left = target.coerceIn(0L, totalMs)
        for ((index, clip) in clips.withIndex()) {
            if (left < clip.durationMs || index == clips.lastIndex) {
                player.seekTo(index, left.coerceAtMost(clip.durationMs))
                return
            }
            left -= clip.durationMs
        }
    }

    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        EditorTopBar(
            title = "Join Videos",
            saveLabel = "Export",
            onSave = { save() },
            onClose = { if (!saving) onClose() },
            modifier = Modifier.statusBarsPadding(),
            saveEnabled = canSave,
        )

        // ---------- preview and timeline, on one raised card ----------
        Box(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            NeuCard(radius = 26.dp, padding = PaddingValues(10.dp)) {
                BoxWithConstraints(
                    Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    // Fit the current clip inside the box without stretching it
                    val w = minOf(maxWidth, maxHeight * aspect)
                    val h = w / aspect
                    AndroidView(
                        factory = { ctx -> TextureView(ctx).also { player.setVideoTextureView(it) } },
                        modifier = Modifier.size(w, h)
                    )
                    Box(
                        Modifier
                            .size(54.dp)
                            .background(Color(0xCC15171C), CircleShape)
                            .clip(CircleShape)
                            .clickable { togglePlay() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            if (playing) "Pause" else "Play",
                            tint = Color(0xFFF3F4F6),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(formatDuration(positionMs), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SoftSlider(
                        value = if (totalMs > 0) (positionMs.toFloat() / totalMs).coerceIn(0f, 1f) else 0f,
                        onValueChange = { seekTotal((it * totalMs).toLong()) },
                        modifier = Modifier.weight(1f)
                    )
                    Text(formatDuration(totalMs), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // ---------- the clips, in play order ----------
        Row(
            Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Selected Videos (${clips.size})", fontSize = 14.sp, lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
            )
            ValueTag("Total ${formatDuration(totalMs)}")
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val listState = rememberLazyListState()
            // drag a clip by its grip to change the order; the others slide out of the way
            val reorder = rememberLazyReorderState(
                listState,
                onMove = { from, to -> clips.add(to, clips.removeAt(from)) }
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().reorderContainer(reorder),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                itemsIndexed(clips, key = { _, clip -> clip.id }) { index, clip ->
                    val dragging = reorder.isDragged(index)
                    val indexNow by rememberUpdatedState(index)
                    ClipRow(
                        clip = clip,
                        volume = volumes[clip.id] ?: 1f,
                        onVolume = { volumes[clip.id] = it },
                        handle = Modifier.reorderHandle(reorder) { indexNow },
                        dragging = dragging,
                        onRemove = { clips.removeAt(index) },
                        modifier = Modifier
                            // the clip being dragged is placed by the finger, the others glide to their new place
                            .animateItem(
                                placementSpec = if (dragging) null else spring(
                                    stiffness = Spring.StiffnessMediumLow,
                                    visibilityThreshold = IntOffset.VisibilityThreshold
                                )
                            )
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer { translationY = reorder.translationFor(index) }
                    )
                }
            }
            FastScrollbar(state = listState, modifier = Modifier.align(Alignment.TopEnd).padding(top = 10.dp, bottom = 12.dp))
        }

        // ---------- add more / reverse the order ----------
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 14.dp)
                .neuRaised(34.dp, NeuDepth.Dock)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .neuInset(999.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !saving) {
                        if (clips.size >= ToolKind.JOIN.maxItems) {
                            Toast.makeText(context, "Up to ${ToolKind.JOIN.maxItems} videos", Toast.LENGTH_SHORT).show()
                        } else {
                            onAddMore(clips.toList())
                        }
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Add, null, tint = MaterialTheme.gallerix.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add video", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .size(48.dp)
                    .neuRaised(999.dp, NeuDepth.Button)
                    .clip(CircleShape)
                    .clickable(enabled = clips.size > 1) { clips.reverse() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.SwapVert, "Reverse the order", tint = MaterialTheme.gallerix.accent, modifier = Modifier.size(20.dp))
            }
        }
    }

    if (saving) {
        NeuAlertDialog(
            onDismissRequest = {},
            title = { Text("Joining videos") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(16.dp))
                    Text("This can take a while for long videos.")
                }
            },
            confirmButton = {},
            dismissButton = { DialogTextButton(onClick = { exportJob?.cancel() }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ClipRow(
    clip: GalleryItem,
    volume: Float,
    onVolume: (Float) -> Unit,
    @SuppressLint("ModifierParameter") handle: Modifier,
    dragging: Boolean,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val request = remember(clip.uri) {
        ImageRequest.Builder(context).data(clip.uri).size(200).build()
    }
    var open by remember { mutableStateOf(false) }      // the volume controls of this clip
    val muted = volume <= 0.001f
    Column(
        modifier
            .fillMaxWidth()
            .neuRaised(24.dp, if (dragging) NeuDepth.Dock else NeuDepth.Card)
            .padding(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // the grip: hold it and drag the clip up or down
            DragHandle(handle)
            Spacer(Modifier.width(2.dp))
            Box {
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(24.dp)
                        .background(Color(0xCC15171C), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.PlayArrow, null, tint = Color(0xFFF3F4F6), modifier = Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    clip.displayName,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    Formatter.formatShortFileSize(context, clip.size),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ValueTag(formatDuration(clip.durationMs))
            Spacer(Modifier.width(6.dp))
            MiniButton(
                if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                "Volume of this clip", true, { open = !open }, size = 34.dp
            )
            MiniButton(Icons.Filled.Close, "Remove", true, onRemove, size = 34.dp)
        }
        // Volume of just this clip: mute it, or turn it down or up
        AnimatedVisibility(visible = open, enter = expandVertically(), exit = shrinkVertically()) {
            Column(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    SettingLabel("Mute this clip", Modifier.weight(1f))
                    NeuSwitch(checked = muted, onChange = { onVolume(if (it) 0f else 1f) })
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SettingLabel("Volume", Modifier.weight(1f))
                    ValueTag("${(volume * 100).roundToInt()}%")
                }
                SoftSlider(
                    value = volume / 2f,
                    onValueChange = {
                        val v = it * 2f
                        onVolume(if (abs(v - 1f) < 0.04f) 1f else v)   // easy to land on 100%
                    }
                )
                SettingHint("Above 100% makes it louder in the new video. The preview plays at normal volume at most.")
            }
        }
    }
}

@Composable
private fun MiniButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp = 26.dp
) {
    Box(
        Modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.3f)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, tint = MaterialTheme.gallerix.textTertiary, modifier = Modifier.size(18.dp))
    }
}