package com.astrix.gallerix.ui.albums

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.Album
import com.astrix.gallerix.data.AppSettings
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.PinnedAlbums
import com.astrix.gallerix.ui.components.RoundIconButton
import com.astrix.gallerix.ui.selection.ActionButton
import com.astrix.gallerix.ui.components.SafeThumbnail
import com.astrix.gallerix.ui.components.ScreenHeader
import com.astrix.gallerix.ui.components.itemsLabel
import com.astrix.gallerix.ui.theme.PillCyan
import com.astrix.gallerix.ui.theme.PillOrchid
import com.astrix.gallerix.ui.theme.PillViolet
import com.astrix.gallerix.ui.theme.gallerix

/**
 * grouped = true: top-level folders, and folders that hold other albums show up as stacked collections.
 * grouped = false: one flat list of every album.
 *
 * At the top, a row of Pinned albums (Camera, Screenshots and other important folders are pinned by default,
 * and you can unpin them). Long press an album to select several and pin or unpin them together.
 */
@Composable
fun AlbumsScreen(
    vm: MediaViewModel,
    settings: AppSettings,
    onSetPinned: (Collection<String>, Boolean) -> Unit,
    grouped: Boolean = true,
    onOpenAlbum: (Album) -> Unit
) {
    val context = LocalContext.current
    val top by vm.albums.collectAsStateWithLifecycle()
    val flat by vm.flatAlbums.collectAsStateWithLifecycle()
    val tree by vm.tree.collectAsStateWithLifecycle()
    val selection by vm.albumSelection.collectAsStateWithLifecycle()
    val selecting = selection.isNotEmpty()
    val albums = if (grouped) top else flat
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Pinned albums, ordered like the photos (Settings > Sorting)
    val pinned = remember(tree, settings.pinnedAlbums, settings.unpinnedAlbums, settings.sortBy, settings.sortDescending, grouped) {
        PinnedAlbums.resolve(
            tree, settings.pinnedAlbums, settings.unpinnedAlbums,
            settings.sortBy, settings.sortDescending, flatten = !grouped
        )
    }
    // Two pinned folders with the same name (for example two "Screenshots"): say where each one is
    val sameName = remember(pinned) {
        pinned.groupBy { it.name.lowercase() }.filter { it.value.size > 1 }.keys
    }
    fun isPinned(album: Album) = PinnedAlbums.isPinned(album, settings.pinnedAlbums, settings.unpinnedAlbums)
    fun parentOf(album: Album): String? =
        album.path.removeSuffix("/").substringBeforeLast('/', "").substringAfterLast('/').ifEmpty { null }

    BackHandler(enabled = selecting) { vm.clearAlbumSelection() }
    DisposableEffect(Unit) { onDispose { vm.clearAlbumSelection() } }   // leaving the tab ends selecting

    val open: (Album) -> Unit = { album ->
        if (selecting) vm.toggleAlbumSelect(album.path.lowercase()) else onOpenAlbum(album)
    }
    val startSelecting: (Album) -> Unit = { album -> vm.toggleAlbumSelect(album.path.lowercase()) }

    // "Unpin" when everything selected is already pinned, otherwise "Pin"
    val selectedAlbums = remember(selection, tree) { tree.byId.values.filter { it.path.lowercase() in selection } }
    val allPinned = selectedAlbums.isNotEmpty() && selectedAlbums.all { isPinned(it) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (selecting) {
                ScreenHeader("${selection.size} selected") {
                    RoundIconButton(
                        icon = Icons.Outlined.Close,
                        description = "Cancel selecting",
                        onClick = { vm.clearAlbumSelection() }
                    )
                }
            } else {
                ScreenHeader("Albums")
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                // Bottom: tab bar (66 dp + 16 dp margin + the phone's nav bar) + 20 dp, the same gap as between
                // two rows of cards (16 dp spacing + 4 dp card top padding). The grid sits 10 dp higher, hence 92.
                // The grid starts 10 dp higher (over the empty space under the header) so the tilted card
                // behind a collection is not cut off, and 10 dp of padding puts the cards back where they were.
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 92.dp + navBottom),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize().offset(y = (-10).dp)
            ) {
                if (pinned.isNotEmpty()) {
                    item(key = "pinned_row", span = { GridItemSpan(maxLineSpan) }) {
                        PinnedRow(
                            pinned = pinned,
                            selection = selection,
                            selecting = selecting,
                            hintFor = { if (it.name.lowercase() in sameName) parentOf(it) else null },
                            onClick = open,
                            onLongClick = startSelecting
                        )
                    }
                    item(key = "all_albums_title", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            "All albums",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
                items(albums, key = { it.id }) { album ->
                    AlbumCard(
                        album, open,
                        // In the flat list, say which folder an album lives in
                        hint = if (grouped) null
                        else album.path.removeSuffix("/").substringBeforeLast('/', "").ifEmpty { null },
                        selectionMode = selecting,
                        selected = album.path.lowercase() in selection,
                        pinned = isPinned(album),
                        onLongClick = startSelecting
                    )
                }
            }
        }

        AlbumPinBar(
            visible = selecting,
            allPinned = allPinned,
            onSelectAll = { vm.setAlbumSelection(albums.map { it.path.lowercase() }.toSet()) },
            onPin = {
                pinSelection(context, selectedAlbums, !allPinned, onSetPinned)
                vm.clearAlbumSelection()
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

/**
 * The floating bar at the bottom while albums are selected: Select all and Pin / Unpin.
 * Used by the Albums tab and by the folder screens (so folders inside folders can be pinned too).
 */
@Composable
internal fun AlbumPinBar(
    visible: Boolean,
    allPinned: Boolean,
    onSelectAll: () -> Unit,
    onPin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        val shape = RoundedCornerShape(28.dp)
        val x = MaterialTheme.gallerix
        Row(
            Modifier
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp + navBottom)
                .fillMaxWidth()
                .shadow(12.dp, shape, ambientColor = x.shadow, spotColor = x.shadow)
                .clip(shape)
                .background(x.glass)
                .border(1.dp, x.border, shape)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            ActionButton(Icons.Outlined.SelectAll, "Select all", onSelectAll, Modifier.weight(1f))
            ActionButton(Icons.Outlined.PushPin, if (allPinned) "Unpin" else "Pin", onPin, Modifier.weight(1f))
        }
    }
}

/** Pins or unpins the selected albums and says so in a small message. */
internal fun pinSelection(
    context: Context,
    albums: List<Album>,
    pin: Boolean,
    onSetPinned: (Collection<String>, Boolean) -> Unit
) {
    val paths = albums.map { it.path }
    onSetPinned(paths, pin)
    Toast.makeText(
        context,
        (if (pin) "Pinned " else "Unpinned ") + (if (paths.size == 1) "1 album" else "${paths.size} albums"),
        Toast.LENGTH_SHORT
    ).show()
}

/** The "Pinned" title and its sideways-scrolling row of albums. */
@Composable
private fun PinnedRow(
    pinned: List<Album>,
    selection: Set<String>,
    selecting: Boolean,
    hintFor: (Album) -> String?,
    onClick: (Album) -> Unit,
    onLongClick: (Album) -> Unit
) {
    Column {
        Row(
            Modifier.padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Outlined.PushPin, contentDescription = null, tint = PillViolet, modifier = Modifier.size(18.dp))
            Text("Pinned", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(
                "${pinned.size}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LazyRow(
            // 6 dp of room on every side so the tilted card behind a collection is not cut off; the row is made
            // 12 dp wider and shifted left, so the first card still lines up with the grid below
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.layout { measurable, constraints ->
                val extra = 12.dp.roundToPx()
                val placeable = measurable.measure(
                    constraints.copy(minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra)
                )
                layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
            }
        ) {
            rowItems(pinned, key = { it.id }) { album ->
                AlbumCard(
                    album, onClick,
                    modifier = Modifier.width(148.dp),
                    hint = hintFor(album),
                    selectionMode = selecting,
                    selected = album.path.lowercase() in selection,
                    pinned = true,
                    onLongClick = onLongClick
                )
            }
        }
    }
}

/** "3 albums" / "1 album" */
private fun albumsLabel(n: Int) = if (n == 1) "1 album" else "$n albums"

/**
 * One album tile. A tile that holds other albums is a collection:
 * a tilted frosted card sits behind it, with a count badge and three colored dashes.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumCard(
    album: Album,
    onClick: (Album) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    pinned: Boolean = false,
    onLongClick: ((Album) -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    // A selected album shrinks a little, like a selected photo
    val scale by animateFloatAsState(if (selected) 0.95f else 1f, label = "albumScale")
    // Touch feedback: no square ripple. The card dips a little and gets a soft tint that is clipped to the
    // card's own rounded shape (and to the tilted card behind a collection).
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, tween(110), label = "albumPress")
    val isCollection = album.subfolders > 0
    val x = MaterialTheme.gallerix
    val cardShape = RoundedCornerShape(20.dp)
    val tint = MaterialTheme.colorScheme.primary

    Box(
        modifier
            .graphicsLayer {
                val s = scale * (1f - 0.025f * press)
                scaleX = s; scaleY = s
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = { onClick(album) },
                onLongClick = onLongClick?.let { callback ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        callback(album)
                    }
                }
            )
    ) {
        if (isCollection) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 6.dp)
                    .fillMaxWidth()
                    .height(120.dp)
                    .graphicsLayer { rotationZ = -4.5f }
                    .clip(cardShape)
                    .background(Brush.linearGradient(listOf(PillViolet.copy(alpha = 0.35f), PillCyan.copy(alpha = 0.35f))))
                    .border(1.dp, Color.White.copy(alpha = 0.45f), cardShape)
                    .drawWithContent {
                        drawContent()
                        if (press > 0f) drawRect(tint.copy(alpha = 0.16f * press))
                    }
            )
        }
        Column(
            Modifier
                .padding(top = 4.dp)   // room for the tilted card behind a collection; also sets the gap under the header
                .fillMaxWidth()
                .shadow(6.dp, cardShape, ambientColor = x.shadow, spotColor = x.shadow)
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else x.border, cardShape)
                .drawWithContent {
                    drawContent()
                    if (press > 0f) drawRect(tint.copy(alpha = 0.12f * press))
                }
                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                SafeThumbnail(
                    item = album.cover,
                    size = 400,
                    contentDescription = album.name,
                    modifier = Modifier.fillMaxSize()
                )
                if (selected) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)))
                }
                // Top left: a tick circle while selecting, otherwise a small pin if the album is pinned
                if (selectionMode) {
                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(22.dp)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary else Color(0x66000000),
                                CircleShape
                            )
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                } else if (pinned) {
                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(22.dp)
                            .background(Color(0xA60F1223), CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.PushPin, contentDescription = "Pinned", tint = Color.White, modifier = Modifier.size(12.dp))
                    }
                }
                if (isCollection) {
                    Text(
                        albumsLabel(album.subfolders),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .background(Color(0xA60F1223), CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                album.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            val meta = when {
                isCollection -> "${albumsLabel(album.subfolders)} \u2022 ${itemsLabel(album.count)}"
                hint != null -> "$hint \u2022 ${itemsLabel(album.count)}"
                else -> itemsLabel(album.count)
            }
            Text(
                meta,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp)
            )
            if (isCollection) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(PillViolet, PillOrchid, PillCyan).forEach {
                        Box(Modifier.weight(1f).height(5.dp).background(it, CircleShape))
                    }
                }
            }
        }
    }
}