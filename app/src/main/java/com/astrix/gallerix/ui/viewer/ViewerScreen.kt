@file:OptIn(UnstableApi::class)

package com.astrix.gallerix.ui.viewer

import android.view.LayoutInflater
import androidx.compose.foundation.gestures.detectTapGestures
import com.astrix.gallerix.R

import android.annotation.SuppressLint
import android.content.Intent
import android.view.MotionEvent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import android.graphics.BitmapFactory
import android.text.format.DateUtils
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.MaterialTheme
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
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

    // The picture always fills the screen (no frame, no rounded corners). A tap only slides the bars away or back.
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val screenColor = MaterialTheme.colorScheme.background
    // A video's own controls rise above the dock while the dock is showing
    val videoBottom by animateDpAsState(if (barsVisible) navBottom + 100.dp else navBottom, label = "videoBottom")

    // "4032x3024" for photos (read from the file's header, which is quick)
    val dimensions by produceState<String?>(null, current.uri, current.isVideo) {
        value = null
        if (!current.isVideo) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(current.uri)?.use { stream ->
                        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeStream(stream, null, o)
                        if (o.outWidth > 0) "${o.outWidth}\u00D7${o.outHeight}" else null
                    }
                }.getOrNull()
            }
        }
    }
    val dateText = remember(current.id, current.dateModified) {
        val ms = current.dateCreated.takeIf { it > 0 } ?: current.dateModified
        val day = if (DateUtils.isToday(ms)) "Today"
        else java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(ms)
        day + " \u00B7 " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(ms)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(screenColor.copy(alpha = 1f - progress * 0.7f))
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
                    bottomPadding = videoBottom,
                    controlsVisible = barsVisible,
                    onTap = { barsVisible = !barsVisible }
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

        // ---- top: back, name and date, heart, and the picture size. Slides up out of sight on a tap ----
        AnimatedVisibility(
            visible = barsVisible && dragY == 0f && !fastForward,
            enter = slideInVertically(tween(260)) { -it } + fadeIn(tween(260)),
            exit = slideOutVertically(tween(260)) { -it } + fadeOut(tween(260)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            val liked = current.id.toString() in favorites
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(screenColor.copy(alpha = 0.92f), screenColor.copy(alpha = 0f))))
            ) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            current.displayName, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            "$dateText  \u2022  ${settled + 1}/${items.size}",
                            fontSize = 11.sp, lineHeight = 15.sp, color = MaterialTheme.gallerix.textTertiary, maxLines = 1
                        )
                    }
                    RoundIconButton(
                        if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        if (liked) "Remove from favorites" else "Add to favorites",
                        onClick = { onToggleFavorite(current) }
                    )
                }
                if (dimensions != null) {
                    Box(
                        Modifier
                            .padding(start = 20.dp, top = 2.dp, bottom = 14.dp)
                            .background(Color(0xC7111317), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(dimensions ?: "", color = Color(0xFFF3F4F6), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // ---- bottom: Edit, Rename, Move, Delete, Info. Slides down out of sight on a tap ----
        AnimatedVisibility(
            visible = barsVisible && dragY == 0f && !fastForward,
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(260)),
            exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(260)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(screenColor.copy(alpha = 0f), screenColor.copy(alpha = 0.92f))))
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 14.dp)
                        .height(68.dp)
                        .neuRaised(34.dp, NeuDepth.Dock)
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ViewerAction(Icons.Outlined.Edit, "Edit", bright = true) { onEdit(current) }
                    ViewerAction(Icons.Outlined.DriveFileRenameOutline, "Rename") { onRename(current) }
                    ViewerAction(Icons.AutoMirrored.Outlined.DriveFileMove, "Move") { onMove(current) }
                    ViewerAction(Icons.Outlined.Delete, "Delete") { onDelete(current) }
                    ViewerAction(Icons.Outlined.Info, "Info") { onInfo(current) }
                }
            }
        }
    }
}

@Composable
private fun ViewerAction(icon: ImageVector, label: String, bright: Boolean = false, onClick: () -> Unit) {
    val x = MaterialTheme.gallerix
    val tint = if (bright) x.accent else x.textTertiary
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .widthIn(min = 56.dp)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Text(label, color = tint, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@SuppressLint("InflateParams")
@Composable
private fun VideoPage(
    player: ExoPlayer?,
    isCurrent: Boolean,
    bottomPadding: Dp,
    controlsVisible: Boolean,
    onTap: () -> Unit
) {
    AndroidView(
        // Made from a layout file so that it uses a TextureView. The default SurfaceView can stay blank under
        // the sliding bars and the drag-down gesture; a TextureView is drawn like any other part of the screen.
        factory = { ctx ->
            (LayoutInflater.from(ctx).inflate(R.layout.gx_player_view, null, false) as PlayerView).apply {
                useController = controlsVisible
                controllerShowTimeoutMs = 0   // the controls stay until the bars are slid away with a tap
            }
        },
        // Only the page you are looking at gets the player; the others are detached
        update = { view ->
            view.player = if (isCurrent) player else null
            view.useController = controlsVisible
        },
        onRelease = { view -> view.player = null },
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = bottomPadding)
            // A tap on the picture slides the bars away or back. The controls' own buttons keep working:
            // they use the tap first, and this only sees taps that nobody used.
            .pointerInput(Unit) { detectTapGestures(onTap = { onTap() }) }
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
class PassThroughPlayerView @JvmOverloads constructor(
    context: android.content.Context,
    attrs: android.util.AttributeSet? = null
) : PlayerView(context, attrs) {
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = false
}