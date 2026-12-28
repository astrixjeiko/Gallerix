package com.astrix.gallerix.ui.components

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What is going on during one drag. Plain values: changing them does not redraw anything. */
private class DragRun {
    /** Scrolls the grid this many pixels a second while the finger is near the top or bottom. */
    var speed = 0f
    /** Selects up to whatever is under the finger now. */
    var update: () -> Unit = {}
}

/**
 * Touch and hold a picture, then drag: everything from that one to the one under your finger gets selected.
 * Dragging back shrinks the range again. If you start on something already selected, the drag unselects instead.
 * Near the top or bottom edge the grid scrolls by itself.
 *
 * The long press itself (selecting the first one) is still done by the cell's own onLongClick.
 * [items] are the things that can be selected, in the order the grid shows them.
 * [bottomCovered] is how much of the bottom of the grid is hidden behind floating bars.
 * [cellAt] is for things the grid does not lay out itself (the Pinned tiles): the key at a point, or null.
 * [onTouch] says when a finger is down, so a screen can wait before it moves things around.
 */
@Composable
fun <I, K> Modifier.dragToSelect(
    gridState: ScrollableState,
    items: List<I>,
    gridKey: (I) -> Any,
    id: (I) -> K,
    selected: Set<K>,
    onSelect: (Set<K>) -> Unit,
    enabled: Boolean = true,
    sidePadding: Dp = 20.dp,
    bottomCovered: Dp = 0.dp,
    onTouch: (Boolean) -> Unit = {},
    cellAt: ((Offset) -> Any?)? = null
): Modifier {
    val latestItems by rememberUpdatedState(items)
    val latestKey by rememberUpdatedState(gridKey)
    val latestId by rememberUpdatedState(id)
    val latestSelected by rememberUpdatedState(selected)
    val latestSelect by rememberUpdatedState(onSelect)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestSide by rememberUpdatedState(sidePadding)
    val latestBottom by rememberUpdatedState(bottomCovered)
    val latestTouch by rememberUpdatedState(onTouch)
    val latestCellAt by rememberUpdatedState(cellAt)
    val haptic = LocalHapticFeedback.current
    val run = remember { DragRun() }
    var dragging by remember { mutableStateOf(false) }

    LaunchedEffect(dragging, gridState) {
        if (!dragging) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val seconds = (now - last) / 1_000_000_000f
            last = now
            if (run.speed != 0f && gridState.scrollBy(run.speed * seconds) != 0f) run.update()
        }
    }

    return this.pointerInput(gridState) {
        // The grid key of the cell at this point, or null between cells
        fun keyAt(p: Offset): Any? {
            latestCellAt?.let { return it(p) }
            val info = (gridState as? LazyGridState)?.layoutInfo ?: return null
            val cells = info.visibleItemsInfo
            if (cells.isEmpty()) return null
            val x = p.x - (latestSide.toPx() - cells.minOf { it.offset.x })
            val y = p.y + info.viewportStartOffset
            return cells.firstOrNull {
                x >= it.offset.x && x < it.offset.x + it.size.width &&
                        y >= it.offset.y && y < it.offset.y + it.size.height
            }?.key
        }

        // Everything is watched on the way down (Initial), so it is seen before the cells and the scrolling
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            // a touch that only stops a moving list must not select anything
            if (!latestEnabled || gridState.isScrollInProgress) return@awaitEachGesture
            val anchorKey = keyAt(down.position) ?: return@awaitEachGesture
            val base = latestSelected.toSet()
            latestTouch(true)
            try {
                // Has the finger rested long enough? Moving, lifting or a second finger ends it.
                val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed || event.changes.count { it.pressed } > 1 ||
                            (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                        ) break
                    }
                    false
                } == null
                if (!held) return@awaitEachGesture

                val list = latestItems
                val order = HashMap<Any, Int>(list.size * 2)
                list.forEachIndexed { i, item -> order[latestKey(item)] = i }
                val anchor = order[anchorKey] ?: return@awaitEachGesture
                val ids = list.map { latestId(it) }
                val removing = ids[anchor] in base
                var current = anchor
                var finger = down.position
                var started = false

                run.update = {
                    val lowest = (size.height - latestBottom.toPx() - 1f).coerceAtLeast(1f)
                    val hit = keyAt(Offset(finger.x, finger.y.coerceIn(1f, lowest)))?.let { order[it] }
                    if (hit != null && hit != current) {
                        current = hit
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    val range = if (anchor <= current) anchor..current else anchor downTo current
                    val next = LinkedHashSet(base)
                    range.forEach { if (removing) next.remove(ids[it]) else next.add(ids[it]) }
                    if (next != latestSelected) latestSelect(next)
                }

                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!started && change.pressed &&
                        (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                    ) {
                        started = true
                        dragging = true
                    }
                    if (started) {
                        // taken here, so the grid does not scroll and the tabs do not swipe
                        event.changes.forEach { it.consume() }
                        finger = change.position
                        val zone = 72.dp.toPx()
                        val bottom = size.height - latestBottom.toPx()
                        val fastest = 1100.dp.toPx()
                        // only scroll towards an edge the finger was actually moved towards
                        run.speed = when {
                            finger.y < zone && finger.y < down.position.y - viewConfiguration.touchSlop ->
                                -fastest * ((zone - finger.y) / zone).coerceIn(0f, 1f)
                            finger.y > bottom - zone && finger.y > down.position.y + viewConfiguration.touchSlop ->
                                fastest * ((finger.y - (bottom - zone)) / zone).coerceIn(0f, 1f)
                            else -> 0f
                        }
                        run.update()
                    }
                    if (!change.pressed) break
                }
            } finally {
                run.speed = 0f
                run.update = {}
                dragging = false
                latestTouch(false)
            }
        }
    }
}