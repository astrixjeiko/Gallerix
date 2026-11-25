package com.astrix.gallerix.ui.viewer

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel

@Composable
fun ViewerScreen(
    vm: MediaViewModel,
    onBack: () -> Unit,
    onEdit: (GalleryItem) -> Unit = {},
    onMove: (GalleryItem) -> Unit = {},
    onDelete: (GalleryItem) -> Unit = {},
    onInfo: (GalleryItem) -> Unit = {}
) {
    val items = vm.viewerItems
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val context = LocalContext.current
    val pagerState = rememberPagerState(
        initialPage = vm.viewerStart.coerceIn(0, items.lastIndex)
    ) { items.size }
    var zoomed by remember { mutableStateOf(false) }
    var barsVisible by remember { mutableStateOf(true) }

    // ONE player for the whole viewer, created only when the first video is shown
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    DisposableEffect(Unit) { onDispose { player?.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { player?.pause() }

    val settled = pagerState.settledPage
    val current = items[settled]

    LaunchedEffect(settled) {
        zoomed = false
        val item = items[settled]
        if (item.isVideo) {
            val p = player ?: ExoPlayer.Builder(context).build().apply {
                repeatMode = Player.REPEAT_MODE_ALL   // videos loop forever
            }.also { player = it }
            p.setMediaItem(MediaItem.fromUri(item.uri))
            p.prepare()
            p.playWhenReady = true
        } else {
            player?.stop()
            player?.clearMediaItems()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !zoomed,
            beyondViewportPageCount = 1,
            key = { items[it].id },
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = items[page]
            if (item.isVideo) {
                VideoPage(
                    player = player,
                    isCurrent = page == settled,
                    bottomPadding = if (barsVisible) 72.dp else 0.dp
                )
            } else {
                ZoomableImage(
                    item = item,
                    onZoomedChange = { zoomed = it },
                    onTap = { barsVisible = !barsVisible }
                )
            }
        }

        AnimatedVisibility(
            visible = barsVisible,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent)))
                    .statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                }
                Text(
                    "${settled + 1} / ${items.size}",
                    color = Color.White, fontSize = 14.sp
                )
            }
        }

        AnimatedVisibility(
            visible = barsVisible,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                    .navigationBarsPadding().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ViewerAction(Icons.Outlined.Share, "Share") { shareItem(context, current) }
                ViewerAction(Icons.Outlined.Edit, "Edit") { onEdit(current) }
                ViewerAction(Icons.AutoMirrored.Outlined.DriveFileMove, "Move") { onMove(current) }
                ViewerAction(Icons.Outlined.Delete, "Delete") { onDelete(current) }
                ViewerAction(Icons.Outlined.Info, "Info") { onInfo(current) }
            }
        }
    }
}

@Composable
private fun ViewerAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, label, tint = Color.White)
            Text(label, color = Color.White, fontSize = 10.sp)
        }
    }
}

@Composable
private fun VideoPage(player: ExoPlayer?, isCurrent: Boolean, bottomPadding: Dp) {
    AndroidView(
        factory = { ctx -> PlayerView(ctx).apply { useController = true } },
        // Only the page you are looking at gets the player; the others are detached
        update = { view -> view.player = if (isCurrent) player else null },
        onRelease = { view -> view.player = null },
        modifier = Modifier.fillMaxSize().padding(bottom = bottomPadding)
    )
}

private fun shareItem(context: android.content.Context, item: GalleryItem) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = item.mime.ifEmpty { "*/*" }
        putExtra(Intent.EXTRA_STREAM, item.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share"))
}