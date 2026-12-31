package com.astrix.gallerix.ui.tools

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoFilter
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.ui.components.NeuChip
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.NeuIconWell
import com.astrix.gallerix.ui.components.ScreenHeader
import com.astrix.gallerix.ui.components.SegmentedControl
import com.astrix.gallerix.ui.components.neuInset
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.theme.PillCyan
import com.astrix.gallerix.ui.theme.PillOcean
import com.astrix.gallerix.ui.theme.PillOrchid
import com.astrix.gallerix.ui.theme.PillViolet
import com.astrix.gallerix.ui.theme.gallerix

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
    SCAN(
        "Scan Document", "Straighten pages, fix the lighting, save as PDF",
        Icons.Outlined.DocumentScanner, PillCyan, setOf(FileKind.PHOTO), 1, 30, "Choose pages", "Add pages"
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
    REVERSE(
        "Reverse Video", "Play a video backwards, or forwards and back",
        Icons.Outlined.Restore, PillCyan, setOf(FileKind.VIDEO), 1, 1, "Choose a video", ""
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
    val allTools = remember { ToolKind.entries.sortedBy { it.title.lowercase() } }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("tools_view", Context.MODE_PRIVATE) }
    var grid by remember { mutableStateOf(prefs.getBoolean("grid", true)) }
    // which kind of file you want to work on: "ALL" or the name of a FileKind. Remembered like the grid choice
    var wanted by remember { mutableStateOf(prefs.getString("kind", "ALL") ?: "ALL") }
    val tools = allTools.filter { tool -> wanted == "ALL" || tool.accepts.any { it.name == wanted } }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val gap = if (grid) 20.dp else 14.dp
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Tools") {
            ViewToggle(grid) { grid = it; prefs.edit { putBoolean("grid", it) } }
        }
        SegmentedControl(
            listOf("ALL" to "All") + FileKind.entries.map { it.name to it.label }, wanted,
            { wanted = it; prefs.edit { putString("kind", it) } },
            // 8 dp plus the header's own 10 dp: the same 18 dp as between "Albums" and Favorites
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp)
        )
        // At rest the first tool sits one "gap" below the filter. Once you scroll, a strip of that height
        // stays clear, so tools are cut off a gap away from the filter instead of right against it.
        val scroll = rememberScrollState()
        val background = MaterialTheme.colorScheme.background
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(start = 20.dp, end = 20.dp, top = gap,
                        // the tab bar is 84 dp tall above the phone's nav bar; one more gap = the space between the items
                        bottom = 84.dp + gap + navBottom
                    ),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                if (!grid) tools.forEach { tool -> ToolRow(tool) { onOpenTool(tool) } }
                else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.Top) {
                    // two columns, and each card is only as tall as its own content. A to Z still reads left, right, left, right
                    for (side in 0..1) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                            tools.filterIndexed { i, _ -> i % 2 == side }.forEach { tool ->
                                ToolCard(tool, Modifier.fillMaxWidth()) { onOpenTool(tool) }
                            }
                        }
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(gap)
                    // fades in over the first few pixels of scrolling, so the shadows are whole at rest
                    .graphicsLayer { alpha = (scroll.value / gap.toPx()).coerceIn(0f, 1f) }
                    .background(background)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolCard(tool: ToolKind, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .neuRaised(26.dp, NeuDepth.Card)
            .clip(RoundedCornerShape(26.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(16.dp)
    ) {
        NeuIconWell(tool.icon, size = 48.dp)
        Spacer(Modifier.height(20.dp))   // air between the icon and the name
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
/** Grid or list as a sliding switch: the round knob glides to the layout you pick. */
@SuppressLint("UseOfNonLambdaOffsetOverload")
@Composable
private fun ViewToggle(grid: Boolean, onChange: (Boolean) -> Unit) {
    val slot = 42.dp
    val slide by animateDpAsState(if (grid) 0.dp else slot, spring(dampingRatio = 0.8f, stiffness = 380f), label = "viewSlide")
    Box(Modifier.width(slot * 2).height(38.dp).neuInset(999.dp)) {
        Box(Modifier.offset(x = slide).size(slot, 38.dp).neuRaised(999.dp, NeuDepth.Button))
        Row {
            listOf(true to Icons.Outlined.GridView, false to Icons.AutoMirrored.Outlined.ViewList).forEach { (isGrid, icon) ->
                Box(
                    Modifier.size(slot, 38.dp).clip(CircleShape).clickable { onChange(isGrid) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        icon, if (isGrid) "Grid view" else "List view", Modifier.size(18.dp),
                        tint = if (grid == isGrid) MaterialTheme.gallerix.accent else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/** A tool as one wide row: icon, name, what it does and the files it takes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolRow(tool: ToolKind, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .neuRaised(24.dp, NeuDepth.Card)
            .clip(RoundedCornerShape(24.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NeuIconWell(tool.icon, size = 48.dp)
        Column(Modifier.weight(1f)) {
            Text(tool.title, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(
                tool.blurb, fontSize = 12.sp, lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp)
            )
            FlowRow(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FileKind.entries.filter { it in tool.accepts }.forEach { kind -> NeuChip(kind.label) }
            }
        }
    }
}