package com.astrix.gallerix.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.ui.theme.gallerix

/*
 * Pickers (the tool pickers and Hide media) show the library sorted into albums, so a picture is easy to find:
 * a row of album chips at the top ("All" plus one chip per album), and under "All" the pictures grouped under a
 * name for each album. What you have picked stays picked while you switch albums.
 */

/** One album in a picker: its folder, its name and the pictures in it (newest first). */
class PickerAlbum(val key: String, val name: String, val items: List<GalleryItem>)

/** Sorts pictures into albums by folder. The album with the newest picture comes first. */
fun groupIntoAlbums(items: List<GalleryItem>): List<PickerAlbum> {
    val groups = LinkedHashMap<String, MutableList<GalleryItem>>()
    for (item in items) groups.getOrPut(item.folderPath) { ArrayList() }.add(item)
    return groups.map { (folder, list) ->
        val name = folder.trimEnd('/').substringAfterLast('/').ifBlank { "Other" }
        PickerAlbum(folder, name, list)
    }
}

/**
 * The row of chips. [selectedKey] null means "All". [badge] says how many pictures of that album are picked, so you
 * can see where your picks are while you look at another album.
 */
@Composable
fun AlbumChipRow(
    albums: List<PickerAlbum>,
    selectedKey: String?,
    total: Int,
    totalPicked: Int,
    badge: (PickerAlbum) -> Int,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    if (albums.size < 2) return          // one album only: nothing to choose between
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            // room around the chips so their shadows are not cut off
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumChip("All", total, totalPicked, selectedKey == null) { onSelect(null) }
        albums.forEach { album ->
            AlbumChip(album.name, album.items.size, badge(album), selectedKey == album.key) { onSelect(album.key) }
        }
    }
}

@Composable
private fun AlbumChip(label: String, count: Int, picked: Int, selected: Boolean, onClick: () -> Unit) {
    val x = MaterialTheme.gallerix
    val tint by animateColorAsState(if (selected) x.accent else MaterialTheme.colorScheme.onSurface, tween(250), label = "chipTint")
    Row(
        Modifier
            .then(if (selected) Modifier.neuInset(999.dp) else Modifier.neuRaised(999.dp, NeuDepth.Button))
            .clip(CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            label, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = tint,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp)
        )
        Text(count.toString(), fontSize = 11.sp, lineHeight = 14.sp, color = x.textTertiary)
        if (picked > 0) {
            Text(
                picked.toString(),
                fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .background(x.accent, CircleShape)
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
    }
}

/**
 * Fills a LazyVerticalGrid. With [selectedKey] null every album gets a name above its pictures; with an album chosen
 * only its pictures are listed. [cell] draws one picture.
 */
fun LazyGridScope.albumSections(
    albums: List<PickerAlbum>,
    selectedKey: String?,
    cell: @Composable (GalleryItem) -> Unit
) {
    if (selectedKey != null) {
        val album = albums.firstOrNull { it.key == selectedKey }
        if (album != null) items(album.items, key = { it.id }) { cell(it) }
        return
    }
    val showHeaders = albums.size > 1
    albums.forEachIndexed { index, album ->
        if (showHeaders) {
            item(key = "album_header_${album.key}", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                AlbumHeader(album.name, album.items.size, first = index == 0)
            }
        }
        items(album.items, key = { it.id }) { cell(it) }
    }
}

@Composable
private fun AlbumHeader(name: String, count: Int, first: Boolean) {
    val x = MaterialTheme.gallerix
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = if (first) 2.dp else 14.dp, bottom = 2.dp, start = 4.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            name, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
        )
        Text(count.toString(), fontSize = 12.sp, lineHeight = 18.sp, color = x.textTertiary)
    }
}