package com.astrix.gallerix.ui.components

import android.annotation.SuppressLint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/**
 * A slim raised handle on the right edge of a photo grid (or list).
 * It appears while you scroll and fades away afterwards. Grab it to jump through a long
 * list fast, and a bubble shows where you are (for example "Today" or "October 2026").
 *
 * Place it inside a Box on top of the grid. Its height is the track, so give it padding
 * to keep the handle clear of the floating bars. label gets the index of the first visible
 * item and returns the text for the bubble, or null for no bubble.
 */
@SuppressLint("FrequentlyChangingValue")
@Composable
fun FastScrollbar(
    state: LazyGridState,
    modifier: Modifier = Modifier,
    label: (Int) -> String? = { null }
) {
    val scope = rememberCoroutineScope()
    ScrollbarCore(
        modifier = modifier,
        isScrolling = { state.isScrollInProgress },
        canBack = { state.canScrollBackward },
        canForward = { state.canScrollForward },
        totalItems = { state.layoutInfo.totalItemsCount },
        visibleItems = { state.layoutInfo.visibleItemsInfo.size },
        firstIndex = { state.firstVisibleItemIndex },
        jumpTo = { index -> scope.launch { state.scrollToItem(index) } },
        label = label
    )
}

/** The same handle for a masonry (staggered) grid. */
@SuppressLint("FrequentlyChangingValue")
@Composable
fun FastScrollbar(
    state: LazyStaggeredGridState,
    modifier: Modifier = Modifier,
    label: (Int) -> String? = { null }
) {
    val scope = rememberCoroutineScope()
    ScrollbarCore(
        modifier = modifier,
        isScrolling = { state.isScrollInProgress },
        canBack = { state.canScrollBackward },
        canForward = { state.canScrollForward },
        totalItems = { state.layoutInfo.totalItemsCount },
        visibleItems = { state.layoutInfo.visibleItemsInfo.size },
        firstIndex = { state.firstVisibleItemIndex },
        jumpTo = { index -> scope.launch { state.scrollToItem(index) } },
        label = label
    )
}

/** The same handle for a LazyColumn. */
@SuppressLint("FrequentlyChangingValue")
@Composable
fun FastScrollbar(
    state: LazyListState,
    modifier: Modifier = Modifier,
    label: (Int) -> String? = { null }
) {
    val scope = rememberCoroutineScope()
    ScrollbarCore(
        modifier = modifier,
        isScrolling = { state.isScrollInProgress },
        canBack = { state.canScrollBackward },
        canForward = { state.canScrollForward },
        totalItems = { state.layoutInfo.totalItemsCount },
        visibleItems = { state.layoutInfo.visibleItemsInfo.size },
        firstIndex = { state.firstVisibleItemIndex },
        jumpTo = { index -> scope.launch { state.scrollToItem(index) } },
        label = label
    )
}

@Composable
private fun ScrollbarCore(
    modifier: Modifier,
    isScrolling: () -> Boolean,
    canBack: () -> Boolean,
    canForward: () -> Boolean,
    totalItems: () -> Int,
    visibleItems: () -> Int,
    firstIndex: () -> Int,
    jumpTo: (Int) -> Unit,
    label: (Int) -> String?
) {
    val x = MaterialTheme.gallerix
    val density = LocalDensity.current
    val handleHeight = 56.dp

    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var recentlyScrolled by remember { mutableStateOf(false) }
    val scrolling = isScrolling()

    // Show while scrolling, hide a moment after it stops
    LaunchedEffect(scrolling, dragging) {
        if (scrolling || dragging) {
            recentlyScrolled = true
        } else {
            delay(1200.milliseconds)
            recentlyScrolled = false
        }
    }
    val alpha by animateFloatAsState(
        if (recentlyScrolled || dragging) 1f else 0f, tween(200), label = "fastScrollAlpha"
    )

    // How far down the list we are, 0 to 1. The index of the first visible item never gets all the way to the last
    // item, so at the very top and the very end the handle is placed exactly at the top and the bottom.
    val scrollFraction by remember {
        derivedStateOf {
            when {
                !canBack() -> 0f
                !canForward() -> 1f
                else -> {
                    val range = (totalItems() - visibleItems()).coerceAtLeast(1)
                    (firstIndex().toFloat() / range).coerceIn(0f, 0.99f)
                }
            }
        }
    }
    val canScroll by remember { derivedStateOf { canForward() || canBack() } }

    BoxWithConstraints(modifier.fillMaxHeight().width(28.dp)) {
        val trackPx by rememberUpdatedState(
            with(density) { (maxHeight - handleHeight).toPx() }.coerceAtLeast(1f)
        )
        val fraction = if (dragging) dragFraction else scrollFraction
        val y = (fraction * trackPx).roundToInt()

        if (alpha > 0.01f && canScroll) {
            // The handle: a raised capsule, a little wider while you hold it
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, y) }
                    .width(28.dp)
                    .height(handleHeight)
                    .alpha(alpha)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                dragging = true
                                dragFraction = scrollFraction
                            },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false }
                        ) { change, dy ->
                            change.consume()
                            dragFraction = (dragFraction + dy / trackPx).coerceIn(0f, 1f)
                            val total = totalItems()
                            val range = (total - visibleItems()).coerceAtLeast(0)
                            // Dragged all the way down: go to the very last item so the last row is fully on screen
                            val target = if (dragFraction >= 0.995f) {
                                (total - 1).coerceAtLeast(0)
                            } else {
                                (dragFraction * range).roundToInt()
                            }
                            jumpTo(target)
                        }
                    }
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 5.dp)
                        .width(if (dragging) 10.dp else 6.dp)
                        .fillMaxHeight(0.8f)
                        .neuRaised(999.dp, NeuDepth.Button)
                        .padding(1.5.dp)
                        .background(
                            if (dragging) x.accent.copy(alpha = 0.30f) else x.textTertiary.copy(alpha = 0.35f),
                            CircleShape
                        )
                )
            }

            // The bubble, only while dragging
            val text = if (dragging) label(firstIndex()) else null
            if (text != null) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset { IntOffset(0, y) }
                        .height(handleHeight)
                        .wrapContentWidth(align = Alignment.End, unbounded = true)
                        .padding(end = 40.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Text(
                        text,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .neuRaised(999.dp, NeuDepth.Button)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

/**
 * Tells the caller to hide something (the tab bar) while the list scrolls down
 * and to show it again as soon as it scrolls back up.
 */
@Composable
fun Modifier.hideBarOnScroll(onHidden: (Boolean) -> Unit): Modifier {
    val callback by rememberUpdatedState(onHidden)
    val connection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -6f) callback(true)       // finger moving up = list going down
                else if (available.y > 6f) callback(false)
                return Offset.Zero                           // we only watch, we never take the scroll
            }
        }
    }
    return this.nestedScroll(connection)
}

/**
 * A small raised pill that slides down from the top once you have scrolled a long way,
 * saying "Scroll back to the top". Tap it to jump back up. It hides itself a few seconds
 * after you stop scrolling and comes back when you scroll again.
 *
 * Place it inside the same Box as the grid, aligned to the top center.
 */
@Composable
fun ScrollToTopPill(state: LazyGridState, modifier: Modifier = Modifier, onJumped: () -> Unit = {}) {
    TopPill(
        modifier, { state.layoutInfo.visibleItemsInfo.size }, { state.firstVisibleItemIndex },
        { state.isScrollInProgress }, { state.animateScrollToItem(0) }, onJumped
    )
}

@Composable
fun ScrollToTopPill(state: LazyStaggeredGridState, modifier: Modifier = Modifier, onJumped: () -> Unit = {}) {
    TopPill(
        modifier, { state.layoutInfo.visibleItemsInfo.size }, { state.firstVisibleItemIndex },
        { state.isScrollInProgress }, { state.animateScrollToItem(0) }, onJumped
    )
}

@Composable
private fun TopPill(
    modifier: Modifier,
    visibleCount: () -> Int,
    firstIndex: () -> Int,
    scrolling: () -> Boolean,
    toTop: suspend () -> Unit,
    onJumped: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val x = MaterialTheme.gallerix
    // "Far" means more than about three screens down
    val far by remember {
        derivedStateOf {
            val onScreen = visibleCount()
            onScreen > 0 && firstIndex() > onScreen * 3
        }
    }
    var show by remember { mutableStateOf(false) }
    var tapped by remember { mutableStateOf(false) }   // so it stays away while the jump animates

    val moving = scrolling()
    LaunchedEffect(far, moving, tapped) {
        when {
            !far -> { show = false; tapped = false }
            tapped -> show = false
            moving -> show = true
            else -> { delay(3500.milliseconds); show = false }
        }
    }

    AnimatedVisibility(
        visible = show,
        enter = slideInVertically(tween(250)) { -it } + fadeIn(tween(250)),
        exit = slideOutVertically(tween(250)) { -it } + fadeOut(tween(250)),
        // room around it so the raised shadows are not cut off
        modifier = modifier.padding(6.dp)
    ) {
        Row(
            Modifier
                .neuRaised(999.dp, NeuDepth.Button)
                .clip(CircleShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    tapped = true
                    scope.launch { toTop() }
                    onJumped()
                }
                .padding(start = 12.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Filled.KeyboardArrowUp, null, tint = x.accent, modifier = Modifier.size(18.dp))
            Text(
                "Scroll back to the top",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}