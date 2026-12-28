package com.astrix.gallerix.ui.components

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.Disposable
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.VideoThumbnails
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Starts loading the thumbnails just beyond the rows on the screen, in the direction you are scrolling, so they are
 * already in the memory cache when their row scrolls into view.
 *
 * [ahead] is how many pictures to look ahead (a few rows). [itemAt] says which picture a place in the grid holds, or null
 * where there is none (a date label, an album tile). The requests are the same ones the grid makes ([thumbRequest]),
 * so what is loaded here is found again later. Requests that are far behind by now are stopped.
 */
@Composable
fun PrefetchThumbs(state: LazyGridState, ahead: Int, size: Int = 256, itemAt: (Int) -> GalleryItem?) {
    Prefetch(
        state, { state.firstVisibleItemIndex },
        { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }, ahead, size, itemAt
    )
}

/** The same for a masonry (staggered) grid. */
@Composable
fun PrefetchThumbs(state: LazyStaggeredGridState, ahead: Int, size: Int = 256, itemAt: (Int) -> GalleryItem?) {
    Prefetch(
        state, { state.firstVisibleItemIndex },
        { state.layoutInfo.visibleItemsInfo.maxOfOrNull { it.index } ?: -1 }, ahead, size, itemAt
    )
}

@Composable
private fun Prefetch(
    state: Any, firstIndex: () -> Int, lastIndex: () -> Int, ahead: Int, size: Int, itemAt: (Int) -> GalleryItem?
) {
    val context = LocalContext.current
    val latestItemAt by rememberUpdatedState(itemAt)
    val latestAhead by rememberUpdatedState(ahead)
    LaunchedEffect(state, size) {
        val loader = SingletonImageLoader.get(context)
        val started = HashMap<Int, Disposable>()
        var lastFirst = firstIndex()
        snapshotFlow {
            firstIndex() to lastIndex()
        }
            .distinctUntilChanged()
            .collect { (first, last) ->
                if (last < 0) return@collect
                val forward = first >= lastFirst          // scrolling down (or standing still)
                lastFirst = first
                val n = latestAhead.coerceAtLeast(4)
                val wanted = if (forward) (last + 1)..(last + n) else maxOf(0, first - n) until first

                // what is far from here by now does not need to be finished
                val keepFrom = first - 2 * n
                val keepTo = last + 2 * n
                for (i in started.keys.filter { it !in keepFrom..keepTo }) {
                    started.remove(i)?.let { if (!it.job.isCompleted) it.dispose() }
                }
                for (i in wanted) {
                    if (i in started) continue
                    val item = latestItemAt(i) ?: continue
                    val frame = if (item.isVideo) VideoThumbnails.frameFor(context, item.id) else null
                    started[i] = loader.enqueue(thumbRequest(context, item, frame, fastThumbEligible(item.uri), size))
                }
                if (started.size > 400) started.entries.removeAll { it.value.job.isCompleted }
            }
    }
}