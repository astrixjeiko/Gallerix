package com.astrix.gallerix.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withClip
import com.astrix.gallerix.ui.theme.GallerixExtras
import com.astrix.gallerix.ui.theme.gallerix
import kotlin.math.min
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath

/**
 * The neumorphic look, in two pieces:
 *  - neuRaised: pushed out of the screen (cards, buttons, the tab bar). A bright shadow on the top left and
 *    a dark one on the bottom right, a soft gradient and a hairline rim.
 *  - neuInset: pressed into the screen (wells, tracks, the active tab). The same two shadows, drawn inside.
 *
 * The shadows are drawn outside the element's own box, so leave a few dp of room around raised things
 * (the screens already do). A scrolling list cuts them off at its own edge.
 */
enum class NeuDepth(val blur: Dp, val distance: Dp) {
    Button(4.dp, 3.dp),
    Card(7.dp, 5.dp),
    Dock(9.dp, 6.dp)
}

/** Pass a very big radius (999.dp) for a circle or a capsule. */
fun Modifier.neuRaised(radius: Dp = 22.dp, depth: NeuDepth = NeuDepth.Card): Modifier = composed {
    val x0 = MaterialTheme.gallerix
    // The big Dock shadow (tab bar, dialogs) is white-on-light in light mode and reads as a glow, especially over
    // photos. So in light mode its bright shadow is much softer. 0.35 = how much of the white is kept.
    val x = if (depth == NeuDepth.Dock && !x0.isDark) x0.copy(lightEdge = x0.lightEdge.copy(alpha = x0.lightEdge.alpha * 0.35f)) else x0
    drawBehind { drawRaised(x, radius.toPx(), depth.blur.toPx(), depth.distance.toPx()) }
}

fun Modifier.neuInset(radius: Dp = 18.dp, depth: NeuDepth = NeuDepth.Button): Modifier = composed {
    val x = MaterialTheme.gallerix
    drawBehind { drawInset(x, radius.toPx(), depth.blur.toPx(), depth.distance.toPx()) }
}

private fun DrawScope.drawRaised(x: GallerixExtras, radius: Float, blur: Float, dist: Float) {
    val w = size.width
    val h = size.height
    val r = min(radius, min(w, h) / 2f)
    drawIntoCanvas { canvas ->
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
        paint.color = x.cardBottom.copy(alpha = 1f).toArgb()
        // dark shadow, down and to the right
        paint.setShadowLayer(blur, dist, dist * 1.15f, x.darkEdge.toArgb())
        canvas.nativeCanvas.drawRoundRect(0f, 0f, w, h, r, r, paint)
        // bright shadow, up and to the left
        paint.setShadowLayer(blur, -dist, -dist, x.lightEdge.toArgb())
        canvas.nativeCanvas.drawRoundRect(0f, 0f, w, h, r, r, paint)
    }
    // the surface itself covers the middle of both shadows
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(x.cardTop, x.cardBottom),
            start = Offset.Zero, end = Offset(w, h)
        ),
        cornerRadius = CornerRadius(r)
    )
    // hairline rim: bright at the top left, dark at the bottom right
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(x.rimLight, Color.Transparent, x.rimDark),
            start = Offset.Zero, end = Offset(w, h)
        ),
        cornerRadius = CornerRadius(r),
        style = Stroke(1.dp.toPx())
    )
}

private fun DrawScope.drawInset(x: GallerixExtras, radius: Float, blur: Float, dist: Float) {
    val w = size.width
    val h = size.height
    val r = min(radius, min(w, h) / 2f)
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(x.wellTop, x.wellBottom),
            start = Offset.Zero, end = Offset(w, h)
        ),
        cornerRadius = CornerRadius(r)
    )
    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        val pad = (blur + dist) * 4f
        val inside = AndroidPath().apply { addRoundRect(0f, 0f, w, h, r, r, AndroidPath.Direction.CW) }
        // a frame around the well: everything outside the rounded rectangle
        val frame = AndroidPath().apply {
            fillType = AndroidPath.FillType.EVEN_ODD
            addRect(-pad, -pad, w + pad, h + pad, AndroidPath.Direction.CW)
            addRoundRect(0f, 0f, w, h, r, r, AndroidPath.Direction.CW)
        }
        nc.withClip(inside) {
            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
            // The frame sits outside the well and is never seen, only its shadow is. Its colour must match the well,
            // not be black: the clip has soft corner pixels and a black frame shows through them as a thin dark outline
            // (invisible on dark, obvious on light).
            paint.color = lerp(x.wellTop, x.wellBottom, 0.5f).copy(alpha = 1f).toArgb()
            // the frame casts a dark shadow inwards from the top left ...
            paint.setShadowLayer(blur, dist, dist, x.darkEdge.toArgb())
            drawPath(frame, paint)
            // ... and a bright one from the bottom right
            paint.setShadowLayer(blur, -dist, -dist, x.lightEdge.toArgb())
            drawPath(frame, paint)
        }
    }
}

/** A raised card. */
@Composable
fun NeuCard(
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    depth: NeuDepth = NeuDepth.Card,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .fillMaxWidth()
            .neuRaised(radius, depth)
            .padding(padding),
        content = content
    )
}

/** A sunken area. */
@Composable
fun NeuWell(
    modifier: Modifier = Modifier,
    radius: Dp = 18.dp,
    padding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit
) {
    Box(modifier.neuInset(radius).padding(padding)) { content() }
}