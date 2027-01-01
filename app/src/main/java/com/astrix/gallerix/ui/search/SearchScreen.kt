@file:Suppress("DEPRECATION")

package com.astrix.gallerix.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.Album
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.ChoiceRow
import com.astrix.gallerix.ui.components.FastScrollbar
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.PullRefresh
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.components.SafeThumbnail
import com.astrix.gallerix.ui.components.Thumb
import com.astrix.gallerix.ui.components.itemsLabel
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.theme.gallerix

private const val MAX_ITEM_RESULTS = 600

/**
 * Search from the Albums tab. Type part of a name: albums whose name or folder matches, and photos, videos
 * and GIFs whose file name or folder matches, are listed as you type. Several words must all match.
 * The words "video", "gif" and "photo" also match the kind of file, so "gif cat" finds GIFs named cat.
 */
@Composable
fun SearchScreen(
    vm: MediaViewModel,
    onBack: () -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenItem: (List<GalleryItem>, Int) -> Unit
) {
    val allItems by vm.items.collectAsStateWithLifecycle()
    val allAlbums by vm.albumFlat.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var scope by rememberSaveable { mutableStateOf("all") }          // all | albums | items
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LaunchedEffect(Unit) { focus.requestFocus() }

    val words = remember(query) { query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() } }

    val albums = remember(words, allAlbums) {
        if (words.isEmpty()) emptyList()
        else allAlbums.filter { a ->
            val hay = (a.name + " " + a.path).lowercase()
            words.all { it in hay }
        }
    }
    val items = remember(words, allItems) {
        if (words.isEmpty()) emptyList()
        else {
            val out = ArrayList<GalleryItem>()
            for (item in allItems) {
                val hay = (item.displayName + " " + item.folderPath).lowercase()
                val ok = words.all { w ->
                    w in hay || when (w) {
                        "video", "videos" -> item.isVideo
                        "gif", "gifs" -> item.isGif
                        "photo", "photos", "image", "images" -> !item.isVideo && !item.isGif
                        else -> false
                    }
                }
                if (ok) { out.add(item); if (out.size >= MAX_ITEM_RESULTS) break }
            }
            out
        }
    }
    val showAlbums = scope != "items" && albums.isNotEmpty()
    val showItems = scope != "albums" && items.isNotEmpty()

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
            Spacer(Modifier.width(12.dp))
            Row(
                Modifier.weight(1f).height(44.dp).neuInset(999.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Search, null, tint = MaterialTheme.gallerix.textTertiary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("Search items or albums", fontSize = 14.sp, color = MaterialTheme.gallerix.textTertiary)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
                        cursorBrush = SolidColor(MaterialTheme.gallerix.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus)
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Filled.Close, "Clear",
                        tint = MaterialTheme.gallerix.textTertiary,
                        modifier = Modifier.size(18.dp).clickable(
                            interactionSource = remember { MutableInteractionSource() }, indication = null
                        ) { query = "" }
                    )
                }
            }
        }

        Box(Modifier.padding(horizontal = 20.dp)) {
            ChoiceRow(
                listOf("all" to "All", "albums" to "Albums", "items" to "Items"),
                selected = scope, onSelect = { scope = it }
            )
        }
        Spacer(Modifier.height(8.dp))

        when {
            words.isEmpty() -> Hint("Type a name to find albums, photos, videos and GIFs.")
            !showAlbums && !showItems -> Hint("Nothing found for \u201C${query.trim()}\u201D.")
            else -> PullRefresh(vm, Modifier.fillMaxSize()) {
                val gridState = rememberLazyGridState()
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp + navBottom),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (showAlbums) {
                        item(key = "h_albums", span = { GridItemSpan(maxLineSpan) }) {
                            ResultsTitle("Albums", "${albums.size}")
                        }
                        itemsIndexed(albums, key = { _, a -> "a${a.id}" }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { _, album ->
                            AlbumResult(album) { onOpenAlbum(album) }
                        }
                    }
                    if (showItems) {
                        item(key = "h_items", span = { GridItemSpan(maxLineSpan) }) {
                            ResultsTitle("Items", if (items.size >= MAX_ITEM_RESULTS) "$MAX_ITEM_RESULTS+" else "${items.size}")
                        }
                        itemsIndexed(items, key = { _, it -> "i${it.id}" }) { index, item ->
                            Thumb(item = item, onOpen = { onOpenItem(items, index) })
                        }
                    }
                }
                FastScrollbar(state = gridState, modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, bottom = 24.dp + navBottom))
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Box(Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.TopCenter) {
        Text(
            text, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 60.dp)
        )
    }
}

@Composable
private fun ResultsTitle(title: String, count: String) {
    val x = MaterialTheme.gallerix
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp, top = 10.dp, bottom = 4.dp)) {
        Text(
            title.uppercase(), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp, color = x.textTertiary, modifier = Modifier.weight(1f)
        )
        Text(count, fontSize = 11.sp, lineHeight = 14.sp, color = x.textTertiary)
    }
}

/** One album in the results: a raised row with its picture, name and how many items it holds. */
@Composable
private fun AlbumResult(album: Album, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .padding(vertical = 4.dp)
            .fillMaxWidth()
            .height(60.dp)
            .neuRaised(20.dp, NeuDepth.Button)
            .clip(shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SafeThumbnail(
            item = album.cover, size = 120, contentDescription = album.name,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(album.name, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                itemsLabel(album.count), fontSize = 11.sp, lineHeight = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}