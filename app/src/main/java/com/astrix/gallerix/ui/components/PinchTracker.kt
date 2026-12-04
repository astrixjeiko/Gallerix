package com.astrix.gallerix.ui.components

/**
 * Turns "how far apart are two fingers" into "change the grid by one column".
 * Plain maths, no Android in here, so it can be tested.
 *
 * Feed [update] the distance between the first two fingers after every touch event (0 when fewer than two
 * fingers are down). It returns -1 when the fingers spread apart enough (fewer, bigger columns),
 * +1 when they pinch together enough (more, smaller columns), otherwise 0.
 * After each step it starts measuring again, so one long pinch can change the grid several times.
 */
class PinchTracker(
    private val zoomInThreshold: Float = 1.15f,
    private val zoomOutThreshold: Float = 0.87f,
    private val maxSteps: Int = 5
) {
    private var lastDistance = 0f
    private var scale = 1f
    private var steps = 0

    fun update(distance: Float): Int {
        if (distance <= 0f) {            // fewer than two fingers: start over
            lastDistance = 0f
            scale = 1f
            return 0
        }
        if (lastDistance > 0f) scale *= distance / lastDistance
        lastDistance = distance
        if (steps >= maxSteps) return 0
        return when {
            scale > zoomInThreshold -> { steps++; scale = 1f; -1 }
            scale < zoomOutThreshold -> { steps++; scale = 1f; 1 }
            else -> 0
        }
    }
}