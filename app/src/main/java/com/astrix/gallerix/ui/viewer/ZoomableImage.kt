package com.astrix.gallerix.ui.viewer

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import com.astrix.gallerix.data.GalleryItem

@Composable
fun ZoomableImage(
    item: GalleryItem,
    onZoomedChange: (Boolean) -> Unit,
    onTap: () -> Unit,
    cornerRadius: androidx.compose.ui.unit.Dp = 0.dp
) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    // width / height of the picture, known once it has loaded: the corners are cut on the picture itself,
    // not on the empty space around a picture that does not fill the screen
    var shape by remember(item.uri) { mutableFloatStateOf(0f) }

    // Layer 1: the small thumbnail that is probably already in memory
    val thumb = remember(item.uri) {
        ImageRequest.Builder(context).data(item.uri).size(256).build()
    }
    // Layer 2: a sharper version, capped at 2048 px so huge photos do not eat memory
    val full = remember(item.uri) {
        ImageRequest.Builder(context).data(item.uri).size(Size(2048, 2048)).build()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                        onZoomedChange(scale > 1f)
                    }
                )
            }
            .pointerInput(Unit) {
                // Only take over touches for pinching or when already zoomed in,
                // so a one-finger swipe still reaches the pager at normal size.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val multiTouch = event.changes.size > 1
                        if (multiTouch || scale > 1f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            val maxX = box.width * (scale - 1f) / 2f
                            val maxY = box.height * (scale - 1f) / 2f
                            offset = if (scale <= 1f) Offset.Zero else Offset(
                                (offset.x + pan.x).coerceIn(-maxX, maxX),
                                (offset.y + pan.y).coerceIn(-maxY, maxY)
                            )
                            onZoomedChange(scale > 1f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Box(
                (if (shape > 0f) Modifier.aspectRatio(shape) else Modifier.fillMaxSize())
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius))
            ) {
                AsyncImage(
                    model = thumb, contentDescription = null,
                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
                    onSuccess = { state ->
                        val s = state.painter.intrinsicSize
                        if (shape <= 0f && s.width > 0f && s.height > 0f) shape = s.width / s.height
                    }
                )
                AsyncImage(
                    model = full, contentDescription = null,
                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
                    onSuccess = { state ->
                        val s = state.painter.intrinsicSize
                        if (s.width > 0f && s.height > 0f) shape = s.width / s.height
                    }
                )
            }
        }
    }
}