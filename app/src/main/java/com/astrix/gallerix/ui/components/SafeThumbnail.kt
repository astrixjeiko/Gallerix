package com.astrix.gallerix.ui.components

import android.media.MediaMetadataRetriever
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.decode.BitmapFactoryDecoder
import coil3.request.ImageRequest
import coil3.video.videoFrameMillis
import coil3.video.videoFrameOption
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.VideoThumbnails
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/**
 * Where a thumbnail reports that it gave up. MainActivity connects this to the view model, which checks whether the
 * file is really gone (a stale entry in Android's photo database) and, if so, hides it.
 */
val LocalMediaProblemReporter = compositionLocalOf<(GalleryItem) -> Unit> { {} }

/**
 * Goes up each time the app comes back after a while in the background (MainActivity provides it).
 * Thumbnails that had failed or given up start again from scratch when it changes.
 */
val LocalMediaReloadTick = compositionLocalOf { 0 }

/** How long to wait before each automatic retry of a thumbnail that failed to load. */
private val RetryDelaysMs = longArrayOf(500L, 1500L, 4000L)

/**
 * A thumbnail that does not stay blank.
 *
 * Why thumbnails went blank: when a file is moved or renamed, a thumbnail that was loading at that
 * moment fails, and the grid never asked again because the file's address (uri) did not change.
 * This one prevents that in three ways:
 *
 * 1. **A new version means a new load.** The request and its cache entry are tied to the file's folder,
 *    name and last-changed time. When the file is moved, renamed or edited, the thumbnail is loaded
 *    again (and an old picture is never reused from the cache).
 * 2. **It retries by itself.** If loading fails it tries again after half a second, then 1.5 s, then 4 s.
 * 3. **It never shows nothing.** If all retries fail, a small picture icon shows instead of an empty tile,
 *    and the library is told, so an entry whose file is really gone gets hidden.
 */
@Composable
fun SafeThumbnail(
    item: GalleryItem,
    modifier: Modifier = Modifier,
    size: Int = 256,
    contentScale: ContentScale = ContentScale.Crop,
    contentDescription: String? = null
) {
    val context = LocalContext.current
    // A video can show a frame you picked ("Set as thumbnail" in the viewer) instead of its first one
    val frame = if (item.isVideo) VideoThumbnails.frameFor(context, item.id) else null
    val version = "${item.uri}|${item.relativePath}|${item.displayName}|${item.dateModified}|$size|f$frame"

    var attempt by remember(version) { mutableIntStateOf(0) }
    var epoch by remember(version) { mutableIntStateOf(0) }   // goes up to force a completely fresh load
    var failed by remember(version, attempt, epoch) { mutableStateOf(false) }

    // The app came back from the background: a thumbnail that failed (or gave up) starts over
    val reloadTick = LocalMediaReloadTick.current
    var loaded by remember(version) { mutableStateOf(false) }
    val firstTick = remember(version) { reloadTick }
    LaunchedEffect(reloadTick) {
        // also one that is still waiting for its picture, but not one that has only just appeared
        if (failed || (!loaded && reloadTick != firstTick)) {
            attempt = 0
            epoch++
        }
    }

    // After a failure, wait a little and ask again. When every retry failed, tell the library.
    val report = LocalMediaProblemReporter.current
    LaunchedEffect(failed, attempt, epoch) {
        if (!failed) return@LaunchedEffect
        if (attempt < RetryDelaysMs.size) {
            delay(RetryDelaysMs[attempt].milliseconds)
            attempt++
        } else {
            report(item)
        }
    }

    // GIFs are decoded as a still frame, so dozens of animated GIFs do not slow the grid down
    val request = remember(version, attempt, epoch) {
        ImageRequest.Builder(context)
            .data(item.uri)
            .size(size)
            .memoryCacheKey(version)
            .apply { if (item.isGif) decoderFactory(BitmapFactoryDecoder.Factory()) }
            .apply {
                if (frame != null) {
                    videoFrameMillis(frame)
                    // Without this Android hands back the nearest key frame, which for many videos is the very
                    // first picture, so the chosen frame would look unchanged. This asks for the exact frame.
                    videoFrameOption(MediaMetadataRetriever.OPTION_CLOSEST)
                }
            }
            .build()
    }

    Box(modifier) {
        // key(): every retry gets a brand new image view, so it really loads again
        // (an identical request would otherwise be treated as "nothing changed")
        key(attempt, epoch) {
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = contentScale,
                onError = { failed = true },
                onSuccess = { loaded = true },
                modifier = Modifier.fillMaxSize()
            )
        }
        if (failed && attempt >= RetryDelaysMs.size) {
            Icon(
                Icons.Outlined.BrokenImage,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.align(Alignment.Center).size(28.dp)
            )
        }
    }
}