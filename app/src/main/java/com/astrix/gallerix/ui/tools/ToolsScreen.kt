package com.astrix.gallerix.ui.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoFilter
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.ui.components.NeuChip
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.NeuIconWell
import com.astrix.gallerix.ui.components.ScreenHeader
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.theme.PillCyan
import com.astrix.gallerix.ui.theme.PillOcean
import com.astrix.gallerix.ui.theme.PillOrchid
import com.astrix.gallerix.ui.theme.PillViolet

/** The kinds of file a tool can work with. They are shown as tags on the tool and decide what the picker lists. */
enum class FileKind(val label: String, val icon: ImageVector) {
    PHOTO("Images", Icons.Outlined.Image),
    VIDEO("Videos", Icons.Outlined.Videocam),
    GIF("GIFs", Icons.Outlined.Gif);

    /** True when [item] is this kind of file. */
    fun matches(item: GalleryItem): Boolean = when (this) {
        PHOTO -> !item.isVideo && !item.isGif
        VIDEO -> item.isVideo
        GIF -> item.isGif
    }
}

/**
 * Every special editing tool lives in this list. To add a new tool:
 * 1. add an entry here (title, short description, icon, which kinds of file it accepts),
 * 2. handle it in MainActivity, in the picker's onConfirm, to open its screen.
 * The Tools tab and the gallery picker both read from this list.
 * (accent is kept so older code compiles; the monochrome design does not use it.)
 */
enum class ToolKind(
    val title: String,
    val blurb: String,
    val icon: ImageVector,
    val accent: Color,
    val accepts: Set<FileKind>, // the kinds of file it works with: shown as tags, and the only ones the picker lists
    val minItems: Int,
    val maxItems: Int,
    val pickTitle: String,
    val actionLabel: String
) {
    ENHANCE(
        "Enhance", "Light, colour, filters and effects",
        Icons.Outlined.AutoFixHigh, PillOcean, setOf(FileKind.PHOTO, FileKind.VIDEO, FileKind.GIF), 1, 1, "Choose a photo, video or GIF", ""
    ),
    BATCH_LOOK(
        "Apply Look", "Use a saved Enhance look on many photos",
        Icons.Outlined.PhotoFilter, PillOcean, setOf(FileKind.PHOTO), 1, 30, "Choose photos", "Apply look"
    ),
    OVERLAY(
        "Add Overlay", "Put text and pictures on photos, videos and GIFs",
        Icons.Outlined.TextFields, PillOcean, setOf(FileKind.PHOTO, FileKind.VIDEO, FileKind.GIF), 1, 1, "Choose a photo, video or GIF", ""
    ),
    COLLAGE(
        "Collage", "Arrange multi-photo frames & layouts",
        Icons.Outlined.GridView, PillViolet, setOf(FileKind.PHOTO), 2, 9, "Choose photos", "Create collage"
    ),
    COMPRESS(
        "Compress", "Shrink file size, one or many at once",
        Icons.Outlined.Compress, PillViolet, setOf(FileKind.PHOTO, FileKind.VIDEO, FileKind.GIF), 1, 30,
        "Choose photos, videos or GIFs", "Compress"
    ),
    JOIN(
        "Join Videos", "Merge multiple clips into one timeline",
        Icons.Outlined.VideoLibrary, PillCyan, setOf(FileKind.VIDEO), 2, 10, "Choose videos", "Join videos"
    ),
    BACKGROUND(
        "Remove Background", "Clean subject isolation",
        Icons.Outlined.Wallpaper, PillOrchid, setOf(FileKind.PHOTO), 1, 1, "Choose a photo", ""
    ),
    // GIFs resize here too: the GIF editor no longer has its own Size tab
    RESIZE(
        "Upscale and Resize", "Enhance clarity & custom dimensions",
        Icons.Outlined.PhotoSizeSelectLarge, PillOcean, setOf(FileKind.PHOTO, FileKind.VIDEO, FileKind.GIF), 1, 1,
        "Choose a photo, video or GIF", ""
    );

    /** True when the picker is about videos (used for wording such as "Select 2 to 10 videos"). */
    val wantsVideos: Boolean get() = FileKind.VIDEO in accepts

    /** True when this tool can use [item]. */
    fun accepts(item: GalleryItem): Boolean = accepts.any { it.matches(item) }

    /** What the picker lists, in words: "photos", "videos", "photos and videos" ... */
    val noun: String
        get() = when {
            FileKind.GIF in accepts && FileKind.PHOTO in accepts && FileKind.VIDEO in accepts -> "photos, videos and GIFs"
            FileKind.PHOTO in accepts && FileKind.VIDEO in accepts -> "photos and videos"
            FileKind.VIDEO in accepts -> "videos"
            else -> "photos"
        }
}

@Composable
fun ToolsScreen(onOpenTool: (ToolKind) -> Unit) {
    // Always A to Z by name, so a new tool lands in the right place without anyone ordering it by hand
    val rows = remember { ToolKind.entries.sortedBy { it.title.lowercase() }.chunked(2) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Tools")
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 12.dp,
                    // the tab bar is 84 dp tall above the phone's nav bar; 20 dp more = the gap between the cards
                    bottom = 104.dp + navBottom
                ),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    row.forEach { tool -> ToolCard(tool, Modifier.weight(1f)) { onOpenTool(tool) } }
                    // an odd number of tools leaves a gap, not a stretched card
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolCard(tool: ToolKind, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .height(232.dp)
            .neuRaised(26.dp, NeuDepth.Card)
            .clip(RoundedCornerShape(26.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(16.dp)
    ) {
        NeuIconWell(tool.icon, size = 48.dp)
        Spacer(Modifier.weight(1f))
        Text(tool.title, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
        Text(
            tool.blurb,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
        // Only the kinds of file the tool takes
        FlowRow(
            Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FileKind.entries.filter { it in tool.accepts }.forEach { kind -> NeuChip(kind.label) }
        }
    }
}