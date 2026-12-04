package com.astrix.gallerix.ui.background

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.astrix.gallerix.ui.theme.gallerix
import kotlin.math.abs

/**
 * Drag the handle to change the picture's shape: tall on the left, wide on the right.
 * Small marks show the common shapes (1:1, 4:5, 16:9 ...) and the photo's own shape.
 * The handle snaps to a mark when it gets close, with a small tick you can feel.
 */
@Composable
fun RatioBar(
    ratio: Float,
    originalRatio: Float,
    onRatioChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val x = MaterialTheme.gallerix
    val track = MaterialTheme.colorScheme.surfaceVariant
    val haptic = LocalHapticFeedback.current
    val latestChange by rememberUpdatedState(onRatioChange)
    val stops = remember(originalRatio) { RatioMath.presets.map { it.value } + originalRatio }
    var lastStop by remember { mutableStateOf<Float?>(null) }

    fun apply(px: Float, widthPx: Float, padPx: Float) {
        val position = ((px - padPx) / (widthPx - 2 * padPx)).coerceIn(0f, 1f)
        val stop = RatioMath.snapToStop(position, stops, 0.03f)
        if (stop != lastStop) {
            if (stop != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            lastStop = stop
        }
        latestChange(stop ?: RatioMath.fromPosition(position))
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(Unit) {
                val pad = 16.dp.toPx()
                detectTapGestures { p ->
                    apply(p.x, size.width.toFloat(), pad)
                    lastStop = null
                }
            }
            .pointerInput(Unit) {
                val pad = 16.dp.toPx()
                detectDragGestures(
                    onDragStart = { p -> apply(p.x, size.width.toFloat(), pad) },
                    onDrag = { change, _ ->
                        change.consume()
                        apply(change.position.x, size.width.toFloat(), pad)
                    },
                    onDragEnd = { lastStop = null },
                    onDragCancel = { lastStop = null }
                )
            }
    ) {
        val pad = 16.dp.toPx()
        val usable = size.width - 2 * pad
        val cy = size.height / 2f

        // The bar
        drawRoundRect(
            track,
            Offset(pad, cy - 2.dp.toPx()), Size(usable, 4.dp.toPx()),
            CornerRadius(2.dp.toPx())
        )

        // Marks for the common shapes. The photo's own shape and 1:1 are taller.
        for (stop in stops) {
            val sx = pad + usable * RatioMath.toPosition(stop)
            val special = abs(stop - originalRatio) < 0.003f || abs(stop - 1f) < 0.003f
            val half = if (special) 9.dp.toPx() else 5.dp.toPx()
            val active = abs(stop - ratio) < 0.003f
            drawLine(
                if (active) x.ocean else x.textTertiary.copy(alpha = if (special) 0.9f else 0.6f),
                Offset(sx, cy - half), Offset(sx, cy + half),
                strokeWidth = if (special) 2.dp.toPx() else 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // The handle
        val hx = pad + usable * RatioMath.toPosition(ratio)
        drawCircle(x.ocean, 11.dp.toPx(), Offset(hx, cy))
        drawCircle(Color.White, 12.dp.toPx(), Offset(hx, cy), style = Stroke(3.dp.toPx()))
    }
}
