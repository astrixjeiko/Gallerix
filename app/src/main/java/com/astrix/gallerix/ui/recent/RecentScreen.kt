package com.astrix.gallerix.ui.recent

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.GridEntry
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.pinchToChangeColumns
import com.astrix.gallerix.ui.components.Thumb

@Composable
fun RecentScreen(
    vm: MediaViewModel,
    columns: Int = 4,
    onColumnsChange: (Int) -> Unit = {},
    onOpen: (GalleryItem) -> Unit = {}
) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .pinchToChangeColumns(columns, onChange = onColumnsChange)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "title") {
            Text(
                "Recent",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(16.dp)
            )
        }
        items(
            items = entries,
            key = { it.key },
            span = { e ->
                if (e is GridEntry.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1)
            },
            contentType = { if (it is GridEntry.Header) 0 else 1 }
        ) { entry ->
            when (entry) {
                is GridEntry.Header -> Text(
                    entry.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 14.dp, top = 14.dp, bottom = 6.dp)
                )
                is GridEntry.Media -> Thumb(entry.item, onOpen)
            }
        }
    }
}