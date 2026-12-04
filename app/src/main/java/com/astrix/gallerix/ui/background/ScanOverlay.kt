package com.astrix.gallerix.ui.background

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.astrix.gallerix.ui.theme.PillCyan
import com.astrix.gallerix.ui.theme.PillOrchid
import com.astrix.gallerix.ui.theme.PillViolet
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/*
 * The "finding the subject" animation: a glowing scan line sweeps down the photo again and again,
 * leaving a soft colored trail and little sparkles where it passes, like a scanner reading the picture.
 * When the subject is found, one last sweep (RevealScanLine) uncovers the cutout behind the line.
 */

/** x, y (0 to 1) and a twinkle offset for each sparkle. Fixed, so the pattern does not jump around. */
private val Sparkles: List<Triple<Float, Float, Float>> = run {
    var seed = 12345L
    fun next(): Float {
        seed = (seed * 1103515245L + 12345L) and 0x7fffffffL
        return (seed % 10000L) / 10000f
    }
    List(26) { Triple(next(), next(), next()) }
}

/** The looping scan, shown while the subject is being found. Fill the photo with it. */
@Composable
fun ScanningOverlay(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "scan")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1700, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep"
    )
    val twinkle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "twinkle"
    )
    Canvas(modifier) {
        // A little dimming so the glow stands out on bright photos
        drawRect(Color.Black.copy(alpha = 0.12f))
        drawScan(lineFraction = -0.12f + 1.24f * sweep, alpha = 1f, twinkle = twinkle)
    }
}

/** The final sweep while the cutout is uncovered. [progress] goes from 0 (top) to 1 (bottom). */
@Composable
fun RevealScanLine(progress: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val alpha = ((1f - progress) * 5f).coerceIn(0f, 1f)   // fades out over the last stretch
        if (alpha > 0f) drawScan(lineFraction = progress, alpha = alpha, twinkle = progress * 3f)
    }
}

private fun DrawScope.drawScan(lineFraction: Float, alpha: Float, twinkle: Float) {
    val w = size.width
    val h = size.height
    val y = lineFraction * h
    val trail = h * 0.30f

    // Trail above the line: fades from nothing into violet then cyan right at the line
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Transparent, PillViolet.copy(alpha = 0.28f * alpha), PillCyan.copy(alpha = 0.40f * alpha)),
            startY = y - trail,
            endY = y
        ),
        topLeft = Offset(0f, y - trail),
        size = Size(w, trail)
    )
    // A short glow just below it
    drawRect(
        Brush.verticalGradient(
            listOf(PillCyan.copy(alpha = 0.20f * alpha), Color.Transparent),
            startY = y,
            endY = y + trail * 0.25f
        ),
        topLeft = Offset(0f, y),
        size = Size(w, trail * 0.25f)
    )
    // The line: a wide soft glow, then a thin bright core
    val colors = listOf(PillViolet, PillOrchid, PillCyan)
    drawRect(
        Brush.horizontalGradient(colors.map { it.copy(alpha = 0.35f * alpha) }, startX = 0f, endX = w),
        topLeft = Offset(0f, y - 5.dp.toPx()),
        size = Size(w, 10.dp.toPx())
    )
    drawRect(
        Brush.horizontalGradient(colors.map { Color.White.copy(alpha = 0.55f * alpha).compositeOver(it.copy(alpha = alpha)) }, startX = 0f, endX = w),
        topLeft = Offset(0f, y - 1.2.dp.toPx()),
        size = Size(w, 2.4.dp.toPx())
    )

    // Sparkles near the line
    val reach = h * 0.20f
    for ((fx, fy, phase) in Sparkles) {
        val sy = fy * h
        val near = (1f - abs(sy - y) / reach).coerceIn(0f, 1f)
        val blink = 0.55f + 0.45f * sin(((twinkle + phase) * 2f * PI).toFloat())
        val a = near * blink * alpha
        if (a > 0.03f) drawSparkle(Offset(fx * w, sy), 3.5.dp.toPx(), Color.White.copy(alpha = a))
    }
}

private fun DrawScope.drawSparkle(center: Offset, r: Float, color: Color) {
    val stroke = 1.3.dp.toPx()
    drawLine(color, Offset(center.x - r, center.y), Offset(center.x + r, center.y), stroke, StrokeCap.Round)
    drawLine(color, Offset(center.x, center.y - r), Offset(center.x, center.y + r), stroke, StrokeCap.Round)
    drawCircle(color, r * 0.35f, center)
}

private fun Color.compositeOver(background: Color): Color {
    val a = alpha + background.alpha * (1f - alpha)
    if (a <= 0f) return Color.Transparent
    fun mix(fg: Float, bg: Float) = (fg * alpha + bg * background.alpha * (1f - alpha)) / a
    return Color(mix(red, background.red), mix(green, background.green), mix(blue, background.blue), a)
}
