package com.astrix.gallerix.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

/*
 * Drag to rearrange.
 *
 *  - ReorderableColumn: a plain column of rows (used for the Pinned albums).
 *  - rememberLazyReorderState: the same for a LazyColumn (used for Join Videos).
 *
 * Every row gets a handle (Modifier.reorderHandle). Put a finger on it and drag: the row follows the finger, the
 * other rows slide out of the way, and the list scrolls by itself when the finger nears the top or bottom.
 */

/** Where one row is, in the coordinates of the list container. */
class ItemGeo(val top: Float, val height: Float)

@Stable
class ReorderState internal constructor(
    private val scope: CoroutineScope,
    private val itemInfo: (Int) -> ItemGeo?,
    private val itemCount: () -> Int,
    private val move: (from: Int, to: Int) -> Unit,
    private val onDrop: () -> Unit,
    private val scrollBy: (suspend (Float) -> Float)?,
    /** true when scrolling moves the whole container on screen (a plain Column inside a scrolling parent) */
    private val containerScrolls: Boolean,
    /** The visible part of the scrolling list, in window coordinates: top and bottom. Null = the container itself. */
    private val viewport: (() -> Pair<Float, Float>)?,
    /** How close to the top or bottom of the viewport the finger must get before the list scrolls. */
    private val edgeMargin: Float,
    /** Part of the bottom of the viewport that is covered (for example by the floating tab bar). */
    private val bottomGuard: Float,
    private val haptic: HapticFeedback
) {
    /** The row being dragged, or -1. It follows the row as it passes others. */
    var draggedIndex by mutableIntStateOf(-1)
        private set
    private var fingerY by mutableFloatStateOf(0f)     // the finger, in container coordinates
    private var grab = 0f                              // where in the row the finger holds it
    internal var containerWindowY = 0f
    internal var containerHeight = 0f
    internal var handleWindowY = 0f
    private var settling = false
    private var job: Job? = null

    val isDragging: Boolean get() = draggedIndex >= 0
    fun isDragged(index: Int): Boolean = index == draggedIndex

    /** How far the dragged row is pulled away from where the list placed it. 0 for the other rows. */
    fun translationFor(index: Int): Float {
        if (index != draggedIndex) return 0f
        val top = itemInfo(index)?.top ?: return 0f
        return fingerY - grab - top
    }

    internal fun start(index: Int, fingerInHandle: Float) {
        val geo = itemInfo(index) ?: return
        val finger = handleWindowY + fingerInHandle - containerWindowY
        draggedIndex = index
        fingerY = finger
        grab = finger - geo.top
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        job?.cancel()
        job = scope.launch { autoScroll() }
    }

    internal fun drag(dy: Float) {
        if (draggedIndex < 0) return
        fingerY += dy
        checkSwap()
    }

    internal fun end() {
        if (draggedIndex < 0) return
        draggedIndex = -1
        job?.cancel()
        job = null
        onDrop()
    }

    /** When the middle of the dragged row is over another row, they swap places. */
    private fun checkSwap() {
        if (settling) return
        val i = draggedIndex
        val geo = itemInfo(i) ?: return
        val center = fingerY - grab + geo.height / 2f
        for (j in 0 until itemCount()) {
            if (j == i) continue
            val g = itemInfo(j) ?: continue
            if (center >= g.top && center <= g.top + g.height) {
                move(i, j)
                draggedIndex = j
                // wait for the list to lay out again before judging the next swap
                settling = true
                scope.launch {
                    androidx.compose.runtime.withFrameNanos { }
                    androidx.compose.runtime.withFrameNanos { }
                    settling = false
                }
                return
            }
        }
    }

    private suspend fun autoScroll() {
        val scroll = scrollBy ?: return
        while (scope.isActive && draggedIndex >= 0) {
            val fingerInWindow = containerWindowY + fingerY
            val bounds = viewport?.invoke() ?: (containerWindowY to containerWindowY + containerHeight)
            val top = bounds.first + edgeMargin
            val bottom = bounds.second - bottomGuard - edgeMargin
            val delta = when {
                fingerInWindow < top -> -min(36f, (top - fingerInWindow) * 0.18f)
                fingerInWindow > bottom -> min(36f, (fingerInWindow - bottom) * 0.18f)
                else -> 0f
            }
            if (delta != 0f) {
                val used = scroll(delta)
                if (containerScrolls) fingerY += used
                checkSwap()
            }
            androidx.compose.runtime.withFrameNanos { }
        }
    }
}

/** Marks the list as the place rows are dragged in. */
fun Modifier.reorderContainer(state: ReorderState): Modifier =
    this.onGloballyPositioned {
        state.containerWindowY = it.positionInWindow().y
        state.containerHeight = it.size.height.toFloat()
    }

/** Put this on the grip of a row. [index] says which row it is now (it changes as rows swap). */
fun Modifier.reorderHandle(state: ReorderState, index: () -> Int): Modifier =
    this
        .onGloballyPositioned { state.handleWindowY = it.positionInWindow().y }
        .pointerInput(state) {
            detectDragGestures(
                onDragStart = { offset -> state.start(index(), offset.y) },
                onDrag = { change, amount ->
                    change.consume()
                    state.drag(amount.y)
                },
                onDragEnd = { state.end() },
                onDragCancel = { state.end() }
            )
        }

/** The grip icon. Give the box around it Modifier.reorderHandle(...). */
@Composable
fun DragHandleIcon(modifier: Modifier = Modifier) {
    Icon(
        Icons.Filled.DragHandle, "Drag to rearrange",
        tint = MaterialTheme.gallerix.textTertiary,
        modifier = modifier.size(24.dp)
    )
}

/** A grip with a comfortable touch area. */
@Composable
fun DragHandle(handle: Modifier, modifier: Modifier = Modifier) {
    Box(modifier.then(handle).size(width = 36.dp, height = 48.dp).clip(androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
        DragHandleIcon()
    }
}

// ----------------------------------------------------------------------------- for a LazyColumn

/**
 * For a LazyColumn. Use it like this:
 *   val reorder = rememberLazyReorderState(listState, onMove = { from, to -> list.add(to, list.removeAt(from)) })
 *   LazyColumn(state = listState, modifier = Modifier.reorderContainer(reorder)) {
 *       itemsIndexed(list, key = ...) { index, item ->
 *           val dragging = reorder.isDragged(index)
 *           Row(Modifier
 *               .animateItem(placementSpec = if (dragging) null else spring())
 *               .zIndex(if (dragging) 1f else 0f)
 *               .graphicsLayer { translationY = reorder.translationFor(index) }) { ... Modifier.reorderHandle(reorder) { index } }
 */
@Composable
fun rememberLazyReorderState(
    listState: LazyListState,
    onMove: (from: Int, to: Int) -> Unit,
    onDrop: () -> Unit = {},
    bottomGuard: Dp = 0.dp
): ReorderState {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val latestMove by rememberUpdatedState(onMove)
    val latestDrop by rememberUpdatedState(onDrop)
    return remember(listState) {
        ReorderState(
            scope = scope,
            itemInfo = { i ->
                listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == i }
                    ?.let { ItemGeo(it.offset.toFloat(), it.size.toFloat()) }
            },
            itemCount = { listState.layoutInfo.totalItemsCount },
            move = { a, b -> latestMove(a, b) },
            onDrop = { latestDrop() },
            scrollBy = { listState.scrollBy(it) },
            containerScrolls = false,
            viewport = null,
            edgeMargin = with(density) { 72.dp.toPx() },
            bottomGuard = with(density) { bottomGuard.toPx() },
            haptic = haptic
        )
    }
}

// ----------------------------------------------------------------------------- for a plain Column

/**
 * A column of rows that can be rearranged by dragging. [onReorder] is called once, when the finger lifts, with the
 * new order. [scrollBy] is the scrolling of the list this column sits in (for example gridState::scrollBy), so the
 * list scrolls by itself while a row is dragged near the top or bottom of the screen.
 */
@Composable
fun <T : Any> ReorderableColumn(
    items: List<T>,
    key: (T) -> Any,
    onReorder: (List<T>) -> Unit,
    modifier: Modifier = Modifier,
    spacing: Dp = 12.dp,
    scrollBy: (suspend (Float) -> Float)? = null,
    /** The visible part of the scrolling list this column is in (top and bottom, window coordinates). */
    viewport: (() -> Pair<Float, Float>)? = null,
    /** Height at the bottom of the viewport that is covered, for example by the floating tab bar. */
    bottomGuard: Dp = 0.dp,
    content: @Composable (item: T, handle: Modifier, dragging: Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val viewportNow by rememberUpdatedState(viewport)
    // a working copy, so the rows can swap at once while dragging (the saved order may arrive a moment later)
    val local = remember(items) { mutableStateListOf<T>().apply { addAll(items) } }
    val localNow by rememberUpdatedState(local)
    val keyNow by rememberUpdatedState(key)
    val reorderNow by rememberUpdatedState(onReorder)
    val tops = remember { mutableStateMapOf<Any, Float>() }
    val heights = remember { mutableStateMapOf<Any, Float>() }

    val state = remember {
        ReorderState(
            scope = scope,
            itemInfo = { i ->
                val item = localNow.getOrNull(i)
                val k = if (item == null) null else keyNow(item)
                val t = if (k == null) null else tops[k]
                val h = if (k == null) null else heights[k]
                if (t != null && h != null) ItemGeo(t, h) else null
            },
            itemCount = { localNow.size },
            move = { a, b -> localNow.add(b, localNow.removeAt(a)) },
            onDrop = { reorderNow(localNow.toList()) },
            scrollBy = scrollBy,
            containerScrolls = true,
            viewport = { viewportNow?.invoke() ?: (0f to Float.MAX_VALUE) },
            edgeMargin = with(density) { 72.dp.toPx() },
            bottomGuard = with(density) { bottomGuard.toPx() },
            haptic = haptic
        )
    }

    Column(
        modifier.reorderContainer(state),
        verticalArrangement = Arrangement.spacedBy(spacing)
    ) {
        local.forEachIndexed { index, item ->
            val k = key(item)
            androidx.compose.runtime.key(k) {
                val slide = remember { Animatable(0f) }
                val lastTop = remember { floatArrayOf(Float.NaN) }
                val dragging = state.isDragged(index)
                val scale by animateFloatAsState(if (dragging) 1.02f else 1f, label = "dragScale")
                val indexNow by rememberUpdatedState(index)
                Box(
                    Modifier
                        .onPlaced { c ->
                            val top = c.positionInParent().y
                            tops[k] = top
                            heights[k] = c.size.height.toFloat()
                            val previous = lastTop[0]
                            // a row that was pushed aside slides from where it was to where it is now
                            if (!previous.isNaN() && abs(previous - top) > 0.5f && !state.isDragged(indexNow)) {
                                scope.launch {
                                    slide.snapTo(slide.value + (previous - top))
                                    slide.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 380f))
                                }
                            }
                            lastTop[0] = top
                        }
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = slide.value + state.translationFor(index)
                            scaleX = scale
                            scaleY = scale
                        }
                ) {
                    content(item, Modifier.reorderHandle(state) { indexNow }, dragging)
                }
            }
        }
    }
}