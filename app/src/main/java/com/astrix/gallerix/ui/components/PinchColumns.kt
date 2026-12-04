package com.astrix.gallerix.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Pinch on a grid to change how many columns it has: spread two fingers for fewer, bigger columns,
 * pinch them together for more, smaller ones.
 *
 * It watches the touches before the grid does (so scrolling cannot steal them) and keeps its own list of
 * which fingers are down, so it works however the system groups the touch events.
 * While two fingers are down the grid does not scroll.
 */
@Composable
fun Modifier.pinchToChangeColumns(
    columns: Int,
    min: Int = 2,
    max: Int = 6,
    zoomInThreshold: Float = 1.15f,
    zoomOutThreshold: Float = 0.87f,
    maxStepsPerPinch: Int = 5,
    onChange: (Int) -> Unit
): Modifier {
    val current by rememberUpdatedState(columns)
    val callback by rememberUpdatedState(onChange)
    return this.pointerInput(Unit) {
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val fingers = LinkedHashMap<PointerId, Offset>()   // every finger that is down, and where
            fingers[first.id] = first.position
            val tracker = PinchTracker(zoomInThreshold, zoomOutThreshold, maxStepsPerPinch)
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                for (change in event.changes) {
                    if (change.pressed) fingers[change.id] = change.position else fingers.remove(change.id)
                }
                if (fingers.size >= 2) {
                    val points = fingers.values.toList()
                    val step = tracker.update((points[0] - points[1]).getDistance())
                    if (step != 0) {
                        val next = (current + step).coerceIn(min, max)
                        if (next != current) callback(next)
                    }
                    event.changes.forEach { it.consume() }   // two fingers down: not a scroll
                } else {
                    tracker.update(0f)
                }
            } while (fingers.isNotEmpty())
        }
    }
}