package com.astrix.gallerix.ui.components

import android.annotation.SuppressLint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.ui.theme.BrandGradient
import com.astrix.gallerix.ui.theme.PillCyan
import com.astrix.gallerix.ui.theme.PillViolet
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/**
 * A slim violet-to-cyan handle on the right edge of a photo grid.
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
    val density = LocalDensity.current
    val handleHeight = 56.dp

    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var recentlyScrolled by remember { mutableStateOf(false) }

    // Show while scrolling, hide a moment after it stops
    LaunchedEffect(state.isScrollInProgress, dragging) {
        if (state.isScrollInProgress || dragging) {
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
    // item (the screen is full of items by then), so the sum alone stops a little short of the end. At the very top
    // and the very end the handle is therefore placed exactly at the top and the bottom.
    val scrollFraction by remember {
        derivedStateOf {
            val info = state.layoutInfo
            when {
                !state.canScrollBackward -> 0f
                !state.canScrollForward -> 1f
                else -> {
                    val range = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(1)
                    // Below 1 until we really are at the end, so it never shows "the end" too early
                    (state.firstVisibleItemIndex.toFloat() / range).coerceIn(0f, 0.99f)
                }
            }
        }
    }
    val canScroll by remember { derivedStateOf { state.canScrollForward || state.canScrollBackward } }

    BoxWithConstraints(modifier.fillMaxHeight().width(28.dp)) {
        val trackPx by rememberUpdatedState(
            with(density) { (maxHeight - handleHeight).toPx() }.coerceAtLeast(1f)
        )
        val fraction = if (dragging) dragFraction else scrollFraction
        val y = (fraction * trackPx).roundToInt()

        if (alpha > 0.01f && canScroll) {
            // The handle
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
                            val info = state.layoutInfo
                            val range = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(0)
                            // Dragged all the way down: go to the very last item (the list stops at its end), so the
                            // last row is fully on screen. Otherwise it would stop a row or two short.
                            val target = if (dragFraction >= 0.995f) {
                                (info.totalItemsCount - 1).coerceAtLeast(0)
                            } else {
                                (dragFraction * range).roundToInt()
                            }
                            scope.launch { state.scrollToItem(target) }
                        }
                    }
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 3.dp)
                        .width(if (dragging) 10.dp else 5.dp)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(PillViolet, PillCyan)))
                )
            }

            // The bubble, only while dragging
            val text = if (dragging) label(state.firstVisibleItemIndex) else null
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
                        color = Color.White,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .shadow(6.dp, CircleShape)
                            .clip(CircleShape)
                            .background(BrandGradient)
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
 * A small pill that slides down from the top once you have scrolled a long way,
 * saying "Scroll back to the top". Tap it to jump back up. It hides itself a few seconds
 * after you stop scrolling and comes back when you scroll again.
 *
 * Place it inside the same Box as the grid, aligned to the top center.
 */
@Composable
fun ScrollToTopPill(
    state: LazyGridState,
    modifier: Modifier = Modifier,
    onJumped: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    // "Far" means more than about three screens down
    val far by remember {
        derivedStateOf {
            val onScreen = state.layoutInfo.visibleItemsInfo.size
            onScreen > 0 && state.firstVisibleItemIndex > onScreen * 3
        }
    }
    var show by remember { mutableStateOf(false) }
    var tapped by remember { mutableStateOf(false) }   // so it stays away while the jump animates

    LaunchedEffect(far, state.isScrollInProgress, tapped) {
        when {
            !far -> { show = false; tapped = false }
            tapped -> show = false
            state.isScrollInProgress -> show = true
            else -> { delay(3500.milliseconds); show = false }
        }
    }

    AnimatedVisibility(
        visible = show,
        enter = slideInVertically(tween(250)) { -it } + fadeIn(tween(250)),
        exit = slideOutVertically(tween(250)) { -it } + fadeOut(tween(250)),
        modifier = modifier
    ) {
        Row(
            Modifier
                .shadow(8.dp, CircleShape)
                .clip(CircleShape)
                .background(BrandGradient)
                .clickable {
                    tapped = true
                    scope.launch { state.animateScrollToItem(0) }
                    onJumped()
                }
                .padding(start = 12.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Filled.KeyboardArrowUp, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Text(
                "Scroll back to the top",
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}