package com.astrix.gallerix.ui.components

import android.content.Context
import android.media.MediaMetadataRetriever
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.decode.BitmapFactoryDecoder
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
import coil3.video.videoFrameMillis
import coil3.video.videoFrameOption
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.VideoThumbnails

/**
 * The request for a grid thumbnail. The grid and [PrefetchThumbs] both use it, so a thumbnail loaded in advance is
 * exactly the one the grid asks for later and is found in the memory cache. (The crop and the "about this size is
 * enough" are what the grid's picture would set by itself; they are named here so both agree.)
 */
internal fun thumbRequest(context: Context, item: GalleryItem, frame: Long?, fast: Boolean, size: Int = 256): ImageRequest =
    ImageRequest.Builder(context)
        .data(if (fast && frame == null) FastThumb(item.uri, size) else item.uri)
        .size(size)
        .scale(Scale.FILL)
        .precision(Precision.INEXACT)
        .apply { if (item.isGif) decoderFactory(BitmapFactoryDecoder.Factory()) }
        .apply {
            if (frame != null) {
                videoFrameMillis(frame)
                // the exact frame, not the nearest key frame (which is often the very first picture)
                videoFrameOption(MediaMetadataRetriever.OPTION_CLOSEST)
                memoryCacheKey("${item.uri}|f$frame|$size")
            }
        }
        .build()

/**
 * The ids (as text) of the pictures marked as favorites. The app provides it once at the top, so every grid can show
 * a small heart on a liked picture without being handed the list.
 */
val LocalFavoriteIds = compositionLocalOf<Set<String>> { emptySet() }

/**
 * One square photo or video in a grid.
 * badge replaces the automatic corner label (for example "28d" in the Trash).
 * A liked picture gets a small heart in the top corner: top left, or top right while selecting (the selection
 * circle takes the left corner). [showFavorite] is false on the Favorites screen, where every picture is liked.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Thumb(
    item: GalleryItem,
    onOpen: (GalleryItem) -> Unit,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onLongClick: () -> Unit = {},
    badge: String? = null,
    showFavorite: Boolean = true,
    shape: Float? = null,     // null gives the usual square; otherwise width divided by height
    thumbSize: Int = 256,
    onShape: ((Float) -> Unit)? = null   // told the picture's real width divided by height once it has loaded
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    // Small 256 px version only. GIFs are decoded as a still frame here,
    // so dozens of animated GIFs do not slow the grid down.
    // A video can show a frame you picked ("Set as thumbnail" in the viewer) instead of its first one
    val frame = if (item.isVideo) VideoThumbnails.frameFor(context, item.id) else null
    // Android's own saved thumbnail is much quicker than opening the photo or video. If it cannot make one,
    // the normal way (below) takes over by itself.
    var fast by remember(item.uri) { mutableStateOf(fastThumbEligible(item.uri)) }
    val request = remember(item.uri, frame, fast, thumbSize) { thumbRequest(context, item, frame, fast, thumbSize) }
    // A selected photo shrinks a little, like in most gallery apps
    val inset by animateDpAsState(if (selected) 10.dp else 0.dp, label = "thumbInset")

    Box(
        Modifier
            .aspectRatio(shape ?: 1f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(
                onClick = { onOpen(item) },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            // the cell has the picture's own shape in that view, so this cuts nothing off there
            contentScale = ContentScale.Crop,
            onSuccess = {
                val picture = it.result.image
                if (picture.width > 0 && picture.height > 0) onShape?.invoke(picture.width.toFloat() / picture.height)
            },
            onError = { if (fast) fast = false },
            modifier = Modifier
                .fillMaxSize()
                .padding(inset)
                .clip(RoundedCornerShape(12.dp - inset / 3))
        )
        if (selected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
            )
        }

        // Small dark pill in the bottom corner: duration, GIF, or a custom badge
        val label = badge ?: when {
            item.isVideo && item.durationMs > 0 -> formatDuration(item.durationMs)
            item.isGif -> "GIF"
            else -> null
        }
        if (label != null) {
            Text(
                label, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.BottomStart).padding(5.dp)
                    .background(Color(0xC7111317), CircleShape)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        } else if (item.isVideo) {
            Icon(
                Icons.Filled.PlayArrow, contentDescription = "Video",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart).padding(5.dp)
                    .background(Color(0xC7111317), CircleShape)
                    .padding(2.dp)
                    .size(12.dp)
            )
        }
        // A liked picture: the same small dark disc with a light heart as the Favorites card on the Albums tab
        if (showFavorite && item.id.toString() in LocalFavoriteIds.current) {
            Box(
                Modifier
                    .align(if (selectionMode) Alignment.TopEnd else Alignment.TopStart)
                    .padding(6.dp)
                    .size(18.dp)
                    .background(Color(0xE6111317), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Favorite, contentDescription = "Favorite", tint = Color(0xFFF3F4F6), modifier = Modifier.size(10.dp))
            }
        }
        if (selectionMode) {
            Icon(
                if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (selected) "Selected" else "Not selected",
                tint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(22.dp)
            )
        }
    }
}