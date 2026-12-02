package com.astrix.gallerix.ui.components

import android.annotation.SuppressLint
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.min

/** The most icons any Gallerix icon row shows at once. */
const val ICON_ROW_MAX_VISIBLE = 5

class IconCarouselScope {
    internal val items = mutableListOf<@Composable () -> Unit>()

    /** Adds one icon (button, tab...) to the row. */
    fun item(content: @Composable () -> Unit) {
        items.add(content)
    }
}

/**
 * The icon row used everywhere in Gallerix.
 *
 * - 5 icons or fewer: they share the full width evenly.
 * - More than 5: exactly 5 are visible and the row becomes a carousel. Swipe sideways,
 *   it snaps in whole icons, and small dots below show where you are.
 *
 * Every icon gets a slot of the same width and sits centered in it.
 * Put a Modifier.fillMaxWidth() on an item if its whole slot should be tappable.
 *
 * Usage:
 *   IconCarousel {
 *       item { ToolButton(...) }
 *       if (somethingIsTrue) item { ToolButton(...) }
 *   }
 */
@SuppressLint("FrequentlyChangingValue")
@Composable
fun IconCarousel(
    modifier: Modifier = Modifier,
    maxVisible: Int = ICON_ROW_MAX_VISIBLE,
    dotColor: Color = LocalContentColor.current,
    content: IconCarouselScope.() -> Unit
) {
    val entries = IconCarouselScope().apply(content).items
    val count = entries.size
    if (count == 0) return

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val slot = maxWidth / min(count, maxVisible)

        if (count <= maxVisible) {
            Row(Modifier.fillMaxWidth()) {
                entries.forEach { entry ->
                    Box(Modifier.width(slot), contentAlignment = Alignment.Center) { entry() }
                }
            }
        } else {
            val state = rememberLazyListState()
            val pages = count - maxVisible + 1
            val page = state.firstVisibleItemIndex.coerceIn(0, pages - 1)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LazyRow(state = state, flingBehavior = rememberSnapFlingBehavior(state)) {
                    items(count) { index ->
                        Box(Modifier.width(slot), contentAlignment = Alignment.Center) { entries[index]() }
                    }
                }
                Row(
                    Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(pages) { i ->
                        val on = i == page
                        Box(
                            Modifier
                                .size(if (on) 6.dp else 4.dp)
                                .clip(CircleShape)
                                .background(dotColor.copy(alpha = if (on) 0.8f else 0.3f))
                        )
                    }
                }
            }
        }
    }
}