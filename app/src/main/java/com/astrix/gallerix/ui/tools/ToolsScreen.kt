package com.astrix.gallerix.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.Icon
import com.astrix.gallerix.data.GalleryItem
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.ui.components.ScreenHeader
import com.astrix.gallerix.ui.components.SettingHint
import com.astrix.gallerix.ui.components.TabBarClearance
import com.astrix.gallerix.ui.theme.PillCyan
import com.astrix.gallerix.ui.theme.PillOcean
import com.astrix.gallerix.ui.theme.PillOrchid
import com.astrix.gallerix.ui.theme.PillViolet
import com.astrix.gallerix.ui.theme.gallerix

/** The kinds of file a tool can work with. They are shown as tags on the tool and decide what the picker lists. */
enum class FileKind(val label: String, val icon: ImageVector) {
    PHOTO("Photos", Icons.Outlined.Image),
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
 * 1. add an entry here (title, short description, icon, color, which kinds of file it accepts),
 * 2. handle it in MainActivity, in the picker's onConfirm, to open its screen.
 * The Tools tab and the gallery picker both read from this list.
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
    COLLAGE(
        "Collage", "Combine 2 to 9 photos into one picture.",
        Icons.Outlined.GridView, PillViolet, setOf(FileKind.PHOTO), 2, 9, "Choose photos", "Create collage"
    ),
    JOIN(
        "Join videos", "Put 2 to 10 videos together, in the order you choose.",
        Icons.Outlined.VideoLibrary, PillCyan, setOf(FileKind.VIDEO), 2, 10, "Choose videos", "Join videos"
    ),
    BACKGROUND(
        "Remove background", "Cut out the subject of a photo, then keep it transparent or pick a new color.",
        Icons.Outlined.Wallpaper, PillOrchid, setOf(FileKind.PHOTO), 1, 1, "Choose a photo", ""
    ),
    RESIZE(
        "Upscale & Resize",
        "Change the resolution of a photo or video. Make it bigger and cleaner, or smaller to save space.",
        Icons.Outlined.PhotoSizeSelectLarge, PillOcean, setOf(FileKind.PHOTO, FileKind.VIDEO), 1, 1,
        "Choose a photo or video", ""
    );

    /** True when the picker is about videos (used for wording such as "Select 2 to 10 videos"). */
    val wantsVideos: Boolean get() = FileKind.VIDEO in accepts

    /** True when this tool can use [item]. */
    fun accepts(item: GalleryItem): Boolean = accepts.any { it.matches(item) }

    /** What the picker lists, in words: "photos", "videos" or "photos and videos". */
    val noun: String
        get() = when {
            FileKind.PHOTO in accepts && FileKind.VIDEO in accepts -> "photos and videos"
            FileKind.VIDEO in accepts -> "videos"
            else -> "photos"
        }
}

@Composable
fun ToolsScreen(onOpenTool: (ToolKind) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Tools")
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = TabBarClearance),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingHint("Special editing tools. Pick one, choose your files, and go.")
            ToolKind.entries.forEach { tool -> ToolCard(tool) { onOpenTool(tool) } }
            SettingHint("More tools will arrive here over time.", Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun ToolCard(tool: ToolKind, onClick: () -> Unit) {
    val x = MaterialTheme.gallerix
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(6.dp, shape, ambientColor = x.shadow, spotColor = x.shadow)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, x.border, shape)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(tool.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(tool.icon, contentDescription = null, tint = tool.accent, modifier = Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tool.title, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    tool.blurb,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                tint = x.textTertiary, modifier = Modifier.size(22.dp)
            )
        }
        // Which kinds of file this tool takes: colored = allowed, grey and crossed out = not allowed
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FileKind.entries.forEach { kind -> KindTag(kind, allowed = kind in tool.accepts, accent = tool.accent) }
        }
    }
}

/** One small tag: the kind of file with its icon. */
@Composable
private fun KindTag(kind: FileKind, allowed: Boolean, accent: Color) {
    val x = MaterialTheme.gallerix
    val color = if (allowed) accent else x.textTertiary.copy(alpha = 0.85f)
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (allowed) accent.copy(alpha = 0.14f) else Color.Transparent)
            .border(1.dp, if (allowed) accent.copy(alpha = 0.35f) else x.border, CircleShape)
            .padding(start = 7.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(kind.icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Text(
            kind.label,
            color = color,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textDecoration = if (allowed) null else TextDecoration.LineThrough
        )
    }
}