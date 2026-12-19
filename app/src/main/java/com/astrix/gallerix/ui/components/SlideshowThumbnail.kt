package com.astrix.gallerix.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.SlideshowEffect
import com.astrix.gallerix.data.SlideshowSettings
import kotlinx.coroutines.delay
import kotlin.math.absoluteValue
import kotlin.time.Duration.Companion.milliseconds

/**
 * An album picture that takes turns showing pictures from inside the album (Settings > Album slideshow).
 * [pool] is what to cycle through. With the slideshow off, or fewer than two pictures, it just shows [cover].
 * [seed] differs per album, so the albums do not all change at the same moment and shuffle differently.
 * It stops while the app is in the background, and only runs for albums that are on screen.
 */
@Composable
fun AlbumThumbnail(
    cover: GalleryItem,
    pool: List<GalleryItem>,
    config: SlideshowSettings,
    seed: Int,
    size: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    if (!config.enabled || pool.size < 2) {
        SafeThumbnail(item = cover, size = size, contentDescription = contentDescription, modifier = modifier)
        return
    }
    // The cover first, then the others in order (or shuffled once for this album)
    val order = remember(pool, config.random, seed) {
        val rest = pool.filter { it.id != cover.id }
        listOf(cover) + if (config.random) rest.shuffled(kotlin.random.Random(seed)) else rest
    }
    var index by remember(order) { mutableIntStateOf(0) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(order, config.seconds, config.stagger, config.random) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // every album starts a little later than the last one, so they change one after another
            if (config.stagger) delay((seed.absoluteValue % (config.seconds * 1000)).toLong().milliseconds)
            while (true) {
                delay((config.seconds * 1000L).milliseconds)
                index = if (config.random && order.size > 2) {
                    // a random picture, never the one already showing
                    (index + 1 + kotlin.random.Random.nextInt(order.size - 1)) % order.size
                } else {
                    (index + 1) % order.size
                }
            }
        }
    }
    val current = order[index.coerceIn(0, order.lastIndex)]
    val next = order[(index + 1) % order.size]

    Box(modifier.clipToBounds()) {
        AnimatedContent(
            targetState = current,
            transitionSpec = { slideshowTransition(config.effect) },
            label = "albumSlideshow"
        ) { item ->
            SafeThumbnail(
                item = item, size = size, contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize()
            )
        }
        // Load the next picture ahead of time (invisible), so it does not flash empty when it fades in
        SafeThumbnail(
            item = next, size = size, contentDescription = null,
            modifier = Modifier.size(1.dp).alpha(0f)
        )
    }
}

private fun slideshowTransition(effect: String): ContentTransform = when (effect) {
    SlideshowEffect.SLIDE ->
        slideInHorizontally(tween(650)) { it } togetherWith slideOutHorizontally(tween(650)) { -it }
    SlideshowEffect.ZOOM ->
        (fadeIn(tween(900)) + scaleIn(tween(1400), initialScale = 1.18f)) togetherWith fadeOut(tween(900))
    else ->
        fadeIn(tween(800)) togetherWith fadeOut(tween(800))
}

/**
 * The pictures an album takes turns showing: everything inside it (sub-albums included) that the Albums filter and
 * the slideshow settings allow, [SlideshowSettings.count] of them spread evenly, newest first.
 * [items] is the whole library, in the order Settings > Sorting gives.
 */
fun slideshowPool(
    items: List<GalleryItem>,
    albumPath: String,
    filter: com.astrix.gallerix.data.MediaFilter,
    config: SlideshowSettings,
    date: com.astrix.gallerix.data.DateFilter = com.astrix.gallerix.data.DateFilter.ANY
): List<GalleryItem> {
    if (!config.enabled) return emptyList()
    val prefix = albumPath.lowercase()
    val matches = items.filter {
        filter.accepts(it) && date.accepts(it) && (config.videos || !it.isVideo) && (config.gifs || !it.isGif) &&
                it.folderPath.lowercase().startsWith(prefix)
    }
    val n = config.count
    return if (matches.size <= n) matches else List(n) { matches[(it * matches.size.toLong() / n).toInt()] }
}