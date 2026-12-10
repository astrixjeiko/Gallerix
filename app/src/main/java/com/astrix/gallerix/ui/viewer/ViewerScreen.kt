@file:OptIn(UnstableApi::class)

package com.astrix.gallerix.ui.viewer

import android.annotation.SuppressLint
import android.content.Intent
import android.view.MotionEvent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import kotlinx.coroutines.launch

/** Hold-to-fast-forward: playback speed while a side of the screen is held. */
private const val HOLD_SPEED = 2f

/** How much of the screen width, on each side, reacts to the hold (0.30 = 30% left and 30% right). */
private const val HOLD_EDGE_FRACTION = 0.30f

@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
fun ViewerScreen(
    vm: MediaViewModel,
    onBack: () -> Unit,
    loopVideo: Boolean = true,
    muteVideo: Boolean = false,
    favorites: Set<String> = emptySet(),
    onToggleFavorite: (GalleryItem) -> Unit = {},
    onEdit: (GalleryItem) -> Unit = {},
    onRename: (GalleryItem) -> Unit = {},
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
    var fastForward by remember { mutableStateOf(false) }   // true while a side is held
    val haptic = LocalHapticFeedback.current

    // ONE player for the whole viewer, created only when the first video is shown
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    DisposableEffect(Unit) { onDispose { player?.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        player?.pause()
        player?.setPlaybackSpeed(1f)
        fastForward = false
    }
    LaunchedEffect(loopVideo, player) {
        player?.repeatMode = if (loopVideo) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
    }
    LaunchedEffect(muteVideo, player) {
        player?.volume = if (muteVideo) 0f else 1f
    }

    val settled = pagerState.settledPage
    val current = items[settled]

    LaunchedEffect(settled) {
        zoomed = false
        val item = items[settled]
        if (item.isVideo) {
            val p = player ?: ExoPlayer.Builder(context).build().apply {
                repeatMode = Player.REPEAT_MODE_ALL   // videos loop forever
            }.also { player = it }
            p.setPlaybackSpeed(1f)
            fastForward = false
            p.setMediaItem(MediaItem.fromUri(item.uri))
            p.prepare()
            p.playWhenReady = true
        } else {
            player?.stop()
            player?.clearMediaItems()
        }
    }
    val density = LocalDensity.current
    val screenHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val dismissDistance = with(density) { 120.dp.toPx() }
    val scope = rememberCoroutineScope()
    var dragY by remember { mutableFloatStateOf(0f) }
    val progress = (dragY / (screenHeightPx * 0.5f)).coerceIn(0f, 1f)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 1f - progress * 0.7f))
            .pointerInput(zoomed) {
                if (zoomed) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var started = false
                    // Only a downward drag that nobody else (pager, zoom) has taken
                    awaitVerticalTouchSlopOrCancellation(down.id) { change, overSlop ->
                        if (overSlop > 0f) {
                            change.consume()
                            started = true
                            dragY += overSlop
                        }
                    }
                    if (!started) return@awaitEachGesture
                    verticalDrag(down.id) { change ->
                        dragY = (dragY + change.positionChange().y).coerceAtLeast(0f)
                        tracker.addPosition(change.uptimeMillis, change.position)
                        change.consume()
                    }
                    val velocity = tracker.calculateVelocity().y
                    if (dragY > dismissDistance || velocity > 1500f) {
                        scope.launch {
                            animate(dragY, screenHeightPx, animationSpec = tween(180)) { v, _ -> dragY = v }
                            onBack()
                        }
                    } else {
                        scope.launch {
                            animate(dragY, 0f, animationSpec = spring()) { v, _ -> dragY = v }
                        }
                    }
                }
            }
            // Hold the left or right side of a video to play it at 2x. Let go to go back to normal.
            .pointerInput(current.isVideo, player) {
                if (!current.isVideo) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val edge = size.width * HOLD_EDGE_FRACTION
                    val onSide = down.position.x < edge || down.position.x > size.width - edge
                    if (!onSide) return@awaitEachGesture
                    val p = player ?: return@awaitEachGesture
                    // Returns null when the finger moved (a swipe) or lifted early (a tap)
                    awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture

                    fastForward = true
                    p.setPlaybackSpeed(HOLD_SPEED)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    try {
                        // Keep the finger's events away from the pager until it lifts
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    } finally {
                        fastForward = false
                        p.setPlaybackSpeed(1f)
                    }
                }
            }
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !zoomed,
            beyondViewportPageCount = 1,
            key = { items[it].id },
            modifier = Modifier.fillMaxSize().graphicsLayer {
                translationY = dragY
                val s = 1f - progress * 0.15f
                scaleX = s
                scaleY = s
            }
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
            visible = fastForward,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                Modifier
                    .statusBarsPadding()
                    .padding(top = 16.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Filled.FastForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text("${HOLD_SPEED.toInt()}x", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        AnimatedVisibility(
            visible = barsVisible && dragY == 0f && !fastForward,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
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
                Spacer(Modifier.weight(1f))
                val liked = current.id.toString() in favorites
                IconButton(onClick = { onToggleFavorite(current) }) {
                    Icon(
                        if (liked) Icons.Filled.Favorite
                        else Icons.Outlined.FavoriteBorder,
                        if (liked) "Remove from favorites" else "Add to favorites",
                        tint = Color.White
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = barsVisible && dragY == 0f && !fastForward,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                    .navigationBarsPadding().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ViewerAction(Icons.Outlined.Edit, "Edit") { onEdit(current) }
                ViewerAction(Icons.Outlined.DriveFileRenameOutline, "Rename") { onRename(current) }
                ViewerAction(Icons.AutoMirrored.Outlined.DriveFileMove, "Move") { onMove(current) }
                ViewerAction(Icons.Outlined.Delete, "Delete") { onDelete(current) }
                ViewerAction(Icons.Outlined.Info, "Info") { onInfo(current) }
            }
        }
    }
}

@Composable
private fun ViewerAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .widthIn(min = 60.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(24.dp)
        )
        Text(label, color = Color.White, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun VideoPage(player: ExoPlayer?, isCurrent: Boolean, bottomPadding: Dp) {
    AndroidView(
        factory = { ctx ->
            PassThroughPlayerView(ctx).apply {
                useController = true
                controllerShowTimeoutMs = 0   // controls stay visible, since tapping the picture no longer toggles them
            }
        },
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

/** A PlayerView that lets taps and drags on the picture pass through. Its buttons still work. */
private class PassThroughPlayerView(context: android.content.Context) : PlayerView(context) {
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = false
}