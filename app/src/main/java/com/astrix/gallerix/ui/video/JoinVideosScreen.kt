package com.astrix.gallerix.ui.video

import android.text.format.Formatter
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.SettingHint
import com.astrix.gallerix.ui.components.formatDuration
import com.astrix.gallerix.ui.theme.BrandGradient
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
fun JoinVideosScreen(vm: MediaViewModel, onClose: () -> Unit) {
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
        exportJob = scope.launch {
            val uri = try {
                exportJoined(context, uris, width, height)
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

    Column(Modifier.fillMaxSize()) {
        // ---------- top bar ----------
        Row(
            Modifier.fillMaxWidth().statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundIconButton(Icons.Filled.Close, "Close", { if (!saving) onClose() })
            Spacer(Modifier.width(12.dp))
            Text(
                "Join videos", fontSize = 20.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            GradientButton("Save", onClick = { save() }, enabled = canSave)
        }

        // ---------- preview ----------
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .height(220.dp)
                .clip(RoundedCornerShape(14.dp))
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
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundIconButton(
                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                if (playing) "Pause" else "Play",
                onClick = {
                    if (player.isPlaying) {
                        player.pause()
                    } else {
                        if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition(0)
                        player.play()
                    }
                }
            )
            Spacer(Modifier.width(12.dp))
            Text(
                "Clip ${(currentIndex + 1).coerceAtMost(clips.size)} of ${clips.size}  •  ${formatDuration(totalMs)} in total",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // ---------- the clips, in play order ----------
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(clips, key = { _, clip -> clip.id }) { index, clip ->
                ClipRow(
                    number = index + 1,
                    clip = clip,
                    canMoveUp = index > 0,
                    canMoveDown = index < clips.lastIndex,
                    onMoveUp = {
                        val above = clips[index - 1]
                        clips[index - 1] = clip
                        clips[index] = above
                    },
                    onMoveDown = {
                        val below = clips[index + 1]
                        clips[index + 1] = clip
                        clips[index] = below
                    },
                    onRemove = { clips.removeAt(index) }
                )
            }
            item(key = "hint") {
                SettingHint(
                    if (clips.size < 2) "Add at least two videos to join them. Go back and select more."
                    else "The videos play in this order. Clips with a different shape are fitted with " +
                            "black bars. The new video is saved to Movies/Gallerix, and your originals stay as they are.",
                    Modifier.padding(top = 6.dp).navigationBarsPadding()
                )
            }
        }
    }

    if (saving) {
        AlertDialog(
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
            dismissButton = { TextButton(onClick = { exportJob?.cancel() }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ClipRow(
    number: Int,
    clip: GalleryItem,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val x = MaterialTheme.gallerix
    val shape = RoundedCornerShape(16.dp)
    val request = remember(clip.uri) {
        ImageRequest.Builder(context).data(clip.uri).size(200).build()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(4.dp, shape, ambientColor = x.shadow, spotColor = x.shadow)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, x.border, shape)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .size(18.dp)
                    .background(BrandGradient, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("$number", color = Color.White, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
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
                "${formatDuration(clip.durationMs)}  •  ${Formatter.formatShortFileSize(context, clip.size)}",
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        MiniButton(Icons.Filled.KeyboardArrowUp, "Move up", canMoveUp, onMoveUp)
        Spacer(Modifier.width(6.dp))
        MiniButton(Icons.Filled.KeyboardArrowDown, "Move down", canMoveDown, onMoveDown)
        Spacer(Modifier.width(6.dp))
        MiniButton(Icons.Filled.Close, "Remove", true, onRemove)
    }
}

@Composable
private fun MiniButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(32.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, modifier = Modifier.size(18.dp))
    }
}
