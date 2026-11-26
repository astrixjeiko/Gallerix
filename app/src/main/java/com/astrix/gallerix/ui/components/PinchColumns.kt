package com.astrix.gallerix.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

@Composable
fun Modifier.pinchToChangeColumns(
    columns: Int,
    min: Int = 2,
    max: Int = 6,
    zoomInThreshold: Float = 1.5f,
    zoomOutThreshold: Float = 0.65f,
    maxStepsPerPinch: Int = 1,
    onChange: (Int) -> Unit
): Modifier {
    val current by rememberUpdatedState(columns)
    val callback by rememberUpdatedState(onChange)
    return this.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var scale = 1f
            var steps = 0
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.size > 1) {
                    scale *= event.calculateZoom()
                    if (steps < maxStepsPerPinch) {
                        if (scale > zoomInThreshold) {
                            val next = (current - 1).coerceIn(min, max)
                            if (next != current) callback(next)
                            steps++
                            scale = 1f
                        } else if (scale < zoomOutThreshold) {
                            val next = (current + 1).coerceIn(min, max)
                            if (next != current) callback(next)
                            steps++
                            scale = 1f
                        }
                    }
                    event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }
}