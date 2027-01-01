@file:OptIn(UnstableApi::class)

package com.astrix.gallerix.ui.viewer

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.BitmapFactory
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.astrix.gallerix.R
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.VideoThumbnails
import com.astrix.gallerix.ui.components.LocalUndo
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.formatDuration
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

/** Hold-to-fast-forward: playback speed while a side of the screen is held. */
private const val HOLD_SPEED = 2f
private val Speeds = listOf(0.25f, 0.5f, 1f, 1.25f, 1.5f, 2f)

private fun speedLabel(speed: Float) =
    (if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()) + "\u00D7"

/** How much of the screen width, on each side, reacts to the hold (0.30 = 30% left and 30% right). */
private const val HOLD_EDGE_FRACTION = 0.30f

@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
fun ViewerScreen(
    vm: MediaViewModel,
    onBack: () -> Unit,
    loopVideo: Boolean = true,
    muteVideo: Boolean = false,
    holdFor2x: Boolean = true,
    blackBackground: Boolean = false,
    blackOnlyHidden: Boolean = false,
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
    val undo = LocalUndo.current
    val pagerState = rememberPagerState(
        initialPage = vm.viewerStart.coerceIn(0, items.lastIndex)
    ) { items.size }
    var zoomed by remember { mutableStateOf(false) }
    var barsVisible by remember { mutableStateOf(true) }
    var fastForward by remember { mutableStateOf(false) }   // true while a side is held
    // the playback speed chosen in the video controls; kept for as long as the viewer is open
    var speed by remember { mutableFloatStateOf(1f) }
    val haptic = LocalHapticFeedback.current

    // ONE player for the whole viewer, created only when the first video is shown
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    DisposableEffect(Unit) { onDispose { player?.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        player?.pause()
        player?.setPlaybackSpeed(speed)
        fastForward = false
    }
    LaunchedEffect(loopVideo, player) {
        player?.repeatMode = if (loopVideo) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
    }
    // The speaker button in the video controls mutes or unmutes while watching. It starts from the Settings choice
    // ("Mute by default") and is kept for as long as the viewer is open.
    var mutedNow by remember(muteVideo) { mutableStateOf(muteVideo) }
    LaunchedEffect(mutedNow, player) {
        player?.volume = if (mutedNow) 0f else 1f
    }

    val settled = pagerState.settledPage
    val current = items[settled]

    // "Landscape" in the video controls turns the screen sideways. It stays on while you swipe through
    // wide videos, and turns itself off on anything else or when you leave the viewer.
    var tilted by remember { mutableStateOf(false) }
    val sideways = tilted && current.isVideo && current.shape >= 1f
    LaunchedEffect(settled) { if (!current.isVideo || current.shape < 1f) tilted = false }
    DisposableEffect(sideways) {
        val activity = context.findActivity()
        if (sideways) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            if (sideways) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(settled) {
        zoomed = false
        val item = items[settled]
        if (item.isVideo) {
            val p = player ?: ExoPlayer.Builder(context).build().apply {
                repeatMode = Player.REPEAT_MODE_ALL   // videos loop forever
            }.also { player = it }
            p.setPlaybackSpeed(speed)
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

    // When the bars slide away, the phone's own status bar and navigation bar go too. They come back with the bars,
    // and always when you leave the viewer.
    val hostView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(barsVisible) {
        val controller = hostView.context.findActivity()?.window?.let { WindowCompat.getInsetsController(it, hostView) }
        if (barsVisible) {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { }
    }
    DisposableEffect(Unit) {
        onDispose {
            hostView.context.findActivity()?.window?.let { WindowCompat.getInsetsController(it, hostView) }
                ?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    // black all the time, only once the controls are hidden, or not at all (the app's own colour)
    val black = blackBackground && (!blackOnlyHidden || !barsVisible)
    val screenColor by animateColorAsState(
        if (black) Color.Black else MaterialTheme.colorScheme.background, tween(260), label = "viewerColour"
    )
    // on black, the phone's own clock and buttons must be light; put back on the way out
    val alwaysBlack = blackBackground && !blackOnlyHidden
    DisposableEffect(alwaysBlack) {
        val controller = hostView.context.findActivity()?.window?.let { WindowCompat.getInsetsController(it, hostView) }
        val lightStatus = controller?.isAppearanceLightStatusBars ?: false
        val lightNavigation = controller?.isAppearanceLightNavigationBars ?: false
        if (alwaysBlack) {
            controller?.isAppearanceLightStatusBars = false
            controller?.isAppearanceLightNavigationBars = false
        }
        onDispose {
            controller?.isAppearanceLightStatusBars = lightStatus
            controller?.isAppearanceLightNavigationBars = lightNavigation
        }
    }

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
            // Videos: a tap slides the bars away or back, and holding the left or right side plays at 2x until you let
            // go. Both are read here, without taking the touch away from anyone, so the pager still swipes and the
            // controls still get their own taps.
            .pointerInput(current.isVideo, player, holdFor2x) {
                if (!current.isVideo) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val edge = size.width * HOLD_EDGE_FRACTION
                    val onSide = holdFor2x && (down.position.x < edge || down.position.x > size.width - edge)
                    // Watch the finger until it lifts (a tap), moves (a swipe) or stays down long enough (a hold)
                    val outcome = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        var result: String? = null
                        while (result == null) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            result = when {
                                change == null || change.isConsumed -> "cancel"
                                !change.pressed -> "up"
                                (change.position - down.position).getDistance() > viewConfiguration.touchSlop -> "moved"
                                else -> null
                            }
                        }
                        result
                    }
                    when (outcome) {
                        "up" -> barsVisible = !barsVisible
                        null if onSide -> {
                            val p = player ?: return@awaitEachGesture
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
                                p.setPlaybackSpeed(speed)
                            }
                        }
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
                VideoPage(player = player, isCurrent = page == settled)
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
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(screenColor.copy(alpha = 0f), screenColor.copy(alpha = 0.92f))))
                    .navigationBarsPadding()
            ) {
                Spacer(Modifier.height(24.dp))
                // (player is a delegated value, so it is read once into a plain one for the null check)
                val videoPlayer = player
                if (current.isVideo && videoPlayer != null) {
                    VideoControls(
                        videoPlayer,
                        muted = mutedNow,
                        onToggleMute = { mutedNow = !mutedNow },
                        tilted = tilted,
                        onTilt = { tilted = !tilted },
                        speed = speed,
                        onSpeed = {
                            speed = it
                            videoPlayer.setPlaybackSpeed(it)
                        },
                        hasThumbnail = VideoThumbnails.frameFor(context, current.id) != null,
                        onSetThumbnail = { ms ->
                            // the frame you paused on becomes this video's thumbnail inside Gallerix
                            val id = current.id
                            val before = VideoThumbnails.frameFor(context, id)
                            VideoThumbnails.set(context, id, ms)
                            undo.show("Thumbnail set to ${formatDuration(ms)}") {
                                if (before == null) VideoThumbnails.clear(context, id)
                                else VideoThumbnails.set(context, id, before)
                            }
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, bottom = 14.dp)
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

/** Only the picture: the player's controls are drawn by [VideoControls]. It sits in the middle of the screen. */
@SuppressLint("InflateParams")
@Composable
private fun VideoPage(player: ExoPlayer?, isCurrent: Boolean) {
    AndroidView(
        // Made from a layout file so that it uses a TextureView (see res/layout/gx_player_view.xml)
        factory = { ctx ->
            (LayoutInflater.from(ctx).inflate(R.layout.gx_player_view, null, false) as PlayerView).apply {
                useController = false
            }
        },
        // Only the page you are looking at gets the player; the others are detached
        update = { view -> view.player = if (isCurrent) player else null },
        onRelease = { view -> view.player = null },
        modifier = Modifier.fillMaxSize()
    )
}

/** The app's own video controls: a raised pill with play / pause, the time, a seek bar and the length. */
@Composable
private fun VideoControls(
    player: ExoPlayer,
    muted: Boolean,
    onToggleMute: () -> Unit,
    tilted: Boolean,
    onTilt: () -> Unit,
    speed: Float,
    onSpeed: (Float) -> Unit,
    hasThumbnail: Boolean,
    onSetThumbnail: (Long) -> Unit
) {
    val x = MaterialTheme.gallerix
    var playing by remember { mutableStateOf(player.isPlaying) }
    var position by remember { mutableLongStateOf(player.currentPosition) }
    var duration by remember { mutableLongStateOf(player.duration.coerceAtLeast(0L)) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlaybackStateChanged(playbackState: Int) { duration = player.duration.coerceAtLeast(0L) }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    // Keep the clock moving
    LaunchedEffect(player) {
        while (true) {
            if (!scrubbing) position = player.currentPosition
            duration = player.duration.coerceAtLeast(0L)
            playing = player.isPlaying
            delay(150.milliseconds)
        }
    }

    var choosing by remember { mutableStateOf(false) }
    // is this video wider than it is tall? The player knows once it has read the file
    var wide by remember { mutableStateOf(player.videoSize.width > player.videoSize.height) }
    DisposableEffect(player) {
        val sizes = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0) wide = videoSize.width * videoSize.pixelWidthHeightRatio > videoSize.height
            }
        }
        player.addListener(sizes)
        onDispose { player.removeListener(sizes) }
    }

    // back leaves landscape first, then the viewer
    BackHandler(enabled = tilted) { onTilt() }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        // above the bar, so the seek slider keeps its full width
        Row(verticalAlignment = Alignment.CenterVertically) {
            if ((wide || tilted) && !choosing) Box(
                Modifier.neuRaised(999.dp, NeuDepth.Button).clip(CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTilt)
                    .size(40.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.ScreenRotation, if (tilted) "Back to upright" else "View in landscape",
                    Modifier.size(20.dp),
                    tint = if (tilted) MaterialTheme.gallerix.accent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SpeedPicker(speed, choosing, onToggle = { choosing = !choosing }) {
                onSpeed(it)
                choosing = false
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .neuRaised(30.dp, NeuDepth.Card)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .neuRaised(999.dp, NeuDepth.Button)
                    .clip(CircleShape)
                    .clickable {
                        if (playing) player.pause()
                        else {
                            if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
                            player.play()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    if (playing) "Pause" else "Play",
                    tint = x.accent, modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                formatDuration(if (scrubbing) (scrubFraction * duration).toLong() else position),
                fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SoftSlider(
                value = if (scrubbing) scrubFraction
                else if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                onValueChange = {
                    scrubbing = true
                    scrubFraction = it
                    if (duration > 0) player.seekTo((it * duration).toLong())
                },
                onValueChangeFinished = { scrubbing = false },
                modifier = Modifier.weight(1f)
            )
            Text(
                formatDuration(duration),
                fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(10.dp))
            // mute / unmute
            Box(
                Modifier
                    .size(38.dp)
                    .then(if (muted) Modifier.neuInset(999.dp) else Modifier.neuRaised(999.dp, NeuDepth.Button))
                    .clip(CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggleMute),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    if (muted) "Unmute" else "Mute",
                    tint = if (muted) x.textTertiary else x.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            // use the frame on screen as this video's thumbnail (inside Gallerix)
            Box(
                Modifier
                    .size(38.dp)
                    .then(if (hasThumbnail) Modifier.neuInset(999.dp) else Modifier.neuRaised(999.dp, NeuDepth.Button))
                    .clip(CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        onSetThumbnail(player.currentPosition)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.Image,
                    "Use this frame as the thumbnail",
                    tint = if (hasThumbnail) x.accent else x.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
        }
    }
}

/** A small pill showing the speed. Tapping it opens the choices in the same place. */
@Composable
private fun SpeedPicker(speed: Float, open: Boolean, onToggle: () -> Unit, onPick: (Float) -> Unit) {
    val x = MaterialTheme.gallerix
    Row(
        Modifier.padding(horizontal = 20.dp).neuRaised(999.dp, NeuDepth.Button).clip(CircleShape).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        (if (open) Speeds else listOf(speed)).forEach { value ->
            val chosen = value == speed
            Box(
                Modifier.height(32.dp).widthIn(min = 46.dp).clip(CircleShape)
                    .background(if (open && chosen) x.accent else Color.Transparent)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        if (open) onPick(value) else onToggle()
                    }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    speedLabel(value), fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = when {
                        open && chosen -> MaterialTheme.colorScheme.background
                        chosen && value != 1f -> x.accent
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

/** The Activity behind a Compose view's context (the context can be wrapped). */
private fun android.content.Context.findActivity(): android.app.Activity? {
    var c: android.content.Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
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