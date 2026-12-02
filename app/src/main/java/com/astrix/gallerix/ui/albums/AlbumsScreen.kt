package com.astrix.gallerix.ui.albums

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.astrix.gallerix.data.Album
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.ScreenHeader
import com.astrix.gallerix.ui.components.itemsLabel
import com.astrix.gallerix.ui.theme.PillCyan
import com.astrix.gallerix.ui.theme.PillOrchid
import com.astrix.gallerix.ui.theme.PillViolet
import com.astrix.gallerix.ui.theme.gallerix

/**
 * grouped = true: top-level folders, and folders that hold other albums show up as stacked collections.
 * grouped = false: one flat list of every album.
 */
@Composable
fun AlbumsScreen(vm: MediaViewModel, grouped: Boolean = true, onOpenAlbum: (Album) -> Unit) {
    val top by vm.albums.collectAsStateWithLifecycle()
    val flat by vm.flatAlbums.collectAsStateWithLifecycle()
    val albums = if (grouped) top else flat
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Albums")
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
            items(albums, key = { it.id }) { album ->
                AlbumCard(
                    album, onOpenAlbum,
                    // In the flat list, say which folder an album lives in
                    hint = if (grouped) null
                    else album.path.removeSuffix("/").substringBeforeLast('/', "").ifEmpty { null }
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
@Composable
internal fun AlbumCard(
    album: Album,
    onClick: (Album) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null
) {
    val context = LocalContext.current
    val request = remember(album.cover.uri) {
        ImageRequest.Builder(context).data(album.cover.uri).size(400).build()
    }
    val isCollection = album.subfolders > 0
    val x = MaterialTheme.gallerix
    val cardShape = RoundedCornerShape(20.dp)

    Box(modifier.clickable { onClick(album) }) {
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
            )
        }
        Column(
            Modifier
                .padding(top = 4.dp)   // room for the tilted card behind a collection; also sets the gap under the header
                .fillMaxWidth()
                .shadow(6.dp, cardShape, ambientColor = x.shadow, spotColor = x.shadow)
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, x.border, cardShape)
                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = request,
                    contentDescription = album.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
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
                isCollection -> "${albumsLabel(album.subfolders)} • ${itemsLabel(album.count)}"
                hint != null -> "$hint • ${itemsLabel(album.count)}"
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