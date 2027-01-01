package com.astrix.gallerix.ui.settings

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.R
import com.astrix.gallerix.data.GroupBy
import com.astrix.gallerix.data.RepairProgress
import com.astrix.gallerix.data.SettingsViewModel
import com.astrix.gallerix.data.SlideshowEffect
import com.astrix.gallerix.data.SortBy
import com.astrix.gallerix.ui.components.BrandFooter
import com.astrix.gallerix.ui.components.ChoiceRow
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.NeuDepth
import com.astrix.gallerix.ui.components.NeuRadio
import com.astrix.gallerix.ui.components.ScreenHeader
import com.astrix.gallerix.ui.components.SegmentIcon
import com.astrix.gallerix.ui.components.SegmentedControl
import com.astrix.gallerix.ui.components.SettingDivider
import com.astrix.gallerix.ui.components.SettingHint
import com.astrix.gallerix.ui.components.SettingLabel
import com.astrix.gallerix.ui.components.SettingToggleRow
import com.astrix.gallerix.ui.components.SettingsGroup
import com.astrix.gallerix.ui.components.SoftSlider
import com.astrix.gallerix.ui.components.neuRaised
import com.astrix.gallerix.ui.theme.gallerix
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settingsVm: SettingsViewModel,
    onOpenVault: () -> Unit,
    repairing: Boolean = false,
    repairProgress: RepairProgress? = null,
    onRepairLibrary: () -> Unit = {},
    onFindDuplicates: () -> Unit = {},
    onOpenStorage: () -> Unit = {},
    library: () -> List<com.astrix.gallerix.data.GalleryItem> = { emptyList() }
) {
    val s by settingsVm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val versionName = remember { appVersionName(context) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Sliders keep a local value while dragging and save only when released
    var quality by remember(s.saveQuality) { mutableFloatStateOf(s.saveQuality.toFloat()) }

    var slideSeconds by remember(s.slideshow.seconds) { mutableFloatStateOf(s.slideshow.seconds.toFloat()) }

    // Date and size sort newest / largest first by nature, names run A to Z. "Reverse sort" flips that.
    val naturalDescending = s.sortBy != SortBy.NAME
    val reversed = s.sortDescending != naturalDescending

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Settings")
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                // room for the dock (68 dp + 16 dp) and the phone's nav bar, plus 22 dp so the gap under the
                // Vault bar equals the gap above it (the bar has 15 dp of empty space around it)
                .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 106.dp + navBottom),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            SettingsGroup("Appearance", card = false) {
                SegmentedControl(
                    listOf("system" to "System", "light" to "Light", "dark" to "Dark"),
                    selected = s.theme, onSelect = settingsVm::setTheme,
                    icons = mapOf(
                        "system" to SegmentIcon(
                            Icons.Outlined.BrightnessAuto, Icons.Filled.BrightnessAuto, Color(0xFF2E9E8F)
                        ),
                        "light" to SegmentIcon(Icons.Outlined.LightMode, Icons.Filled.LightMode, Color(0xFFE59A1F)),
                        "dark" to SegmentIcon(Icons.Outlined.DarkMode, Icons.Filled.DarkMode, Color(0xFF8B7CF6))
                    )
                )
            }

            SettingsGroup("Media viewer") {
                SettingToggleRow(
                    title = "Black background",
                    subtitle = "Black behind photos and videos, with dark controls",
                    checked = s.viewerBlack,
                    onChange = settingsVm::setViewerBlack
                )
                if (s.viewerBlack) {
                    SettingDivider()
                    SettingToggleRow(
                        title = "Only in full screen",
                        subtitle = "Keep the app's color until you tap to hide the controls",
                        checked = s.viewerBlackOnlyHidden,
                        onChange = settingsVm::setViewerBlackOnlyHidden
                    )
                }
            }

            SettingsGroup("Layout") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    SettingLabel("Grid columns", Modifier.weight(1f))
                    // ChoiceRow keeps 8 dp of room above itself; lift it so it lines up with the label
                    Box(Modifier.offset(y = (-4).dp)) {
                        ChoiceRow(
                            listOf("2" to "2", "3" to "3", "4" to "4", "5" to "5", "6" to "6"),
                            selected = s.gridColumns.toString(),
                            onSelect = { settingsVm.setGrid(it.toInt()) }
                        )
                    }
                }
                SettingDivider()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    SettingLabel("Group photos by", Modifier.weight(1f))
                    Box(Modifier.offset(y = (-4).dp)) {
                        ChoiceRow(
                            listOf(GroupBy.DAY to "Day", GroupBy.MONTH to "Month"),
                            selected = s.groupBy, onSelect = settingsVm::setGroupBy
                        )
                    }
                }
                SettingDivider()
                SettingToggleRow(
                    title = "Group albums into collections",
                    subtitle = "A folder that holds other albums shows as one stacked collection. Turn off for one flat list.",
                    checked = s.groupAlbums,
                    onChange = settingsVm::setGroupAlbums
                )
            }

            // ---- Album slideshow: album covers that take turns showing pictures ----
            SettingsGroup("Album slideshow") {
                val show = s.slideshow
                SettingToggleRow(
                    title = "Slideshow covers",
                    subtitle = "Album covers take turns showing pictures from inside the album.",
                    checked = show.enabled,
                    onChange = { settingsVm.setSlideshow(show.copy(enabled = it)) }
                )
                AnimatedVisibility(visible = show.enabled) {
                    Column {
                        SettingDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            SettingLabel("Change every")
                            Text(
                                "${slideSeconds.roundToInt()} s",
                                fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.gallerix.ocean
                            )
                        }
                        SoftSlider(
                            value = (slideSeconds - 2f) / 13f,                 // 2 to 15 seconds
                            onValueChange = { slideSeconds = (2f + it * 13f).roundToInt().toFloat() },
                            onValueChangeFinished = { settingsVm.setSlideshow(show.copy(seconds = slideSeconds.roundToInt())) }
                        )
                        SettingDivider()
                        SettingLabel("Order")
                        SegmentedControl(
                            listOf("order" to "In order", "random" to "Random"),
                            selected = if (show.random) "random" else "order",
                            onSelect = { settingsVm.setSlideshow(show.copy(random = it == "random")) }
                        )
                        SettingDivider()
                        SettingLabel("Animation")
                        SegmentedControl(
                            listOf(
                                SlideshowEffect.FADE to "Fade",
                                SlideshowEffect.SLIDE to "Slide",
                                SlideshowEffect.ZOOM to "Zoom"
                            ),
                            selected = show.effect,
                            onSelect = { settingsVm.setSlideshow(show.copy(effect = it)) }
                        )
                        SettingDivider()
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            SettingLabel("Pictures per album", Modifier.weight(1f))
                            Box(Modifier.offset(y = (-4).dp)) {
                                ChoiceRow(
                                    listOf("3" to "3", "6" to "6", "9" to "9", "12" to "12"),
                                    // older saved values (5, 8) show as the nearest choice
                                    selected = listOf(3, 6, 9, 12).minBy { kotlin.math.abs(it - show.count) }.toString(),
                                    onSelect = { settingsVm.setSlideshow(show.copy(count = it.toInt())) }
                                )
                            }
                        }
                        SettingHint("Spread through the album, newest first. More pictures means more to load.")
                        SettingDivider()
                        SettingToggleRow(
                            title = "Include videos",
                            subtitle = "Show a video's first picture",
                            checked = show.videos,
                            onChange = { settingsVm.setSlideshow(show.copy(videos = it)) }
                        )
                        SettingDivider()
                        SettingToggleRow(
                            title = "Include GIFs",
                            subtitle = "Show a GIF's first picture",
                            checked = show.gifs,
                            onChange = { settingsVm.setSlideshow(show.copy(gifs = it)) }
                        )
                        SettingDivider()
                        SettingToggleRow(
                            title = "One after another",
                            subtitle = "Albums change at different moments, not all at once.",
                            checked = show.stagger,
                            onChange = { settingsVm.setSlideshow(show.copy(stagger = it)) }
                        )
                    }
                }
            }

            // ---- Sorting: one list, one choice, plus a Reverse switch ----
            SettingsGroup("Sorting") {
                val choices = listOf(
                    SortBy.MODIFIED to "Date modified",
                    SortBy.CREATED to "Date created",
                    SortBy.NAME to "Name",
                    SortBy.SIZE to "Size"
                )
                // one pill for the whole list: it slides to whichever line is chosen. These are the lines' places
                val tops = remember { mutableStateMapOf<Int, Int>() }
                val heights = remember { mutableStateMapOf<Int, Int>() }
                Box {
                    Column {
                        choices.forEachIndexed { index, (by, label) ->
                            SortRow(
                                label = label,
                                selected = s.sortBy == by,
                                modifier = Modifier.onPlaced {
                                    tops[index] = it.positionInParent().y.roundToInt()
                                    heights[index] = it.size.height
                                },
                                onClick = {
                                    if (s.sortBy != by) {
                                        // keep the order reversed (or not) when the kind of sort changes
                                        val descending = (by != SortBy.NAME) != reversed
                                        settingsVm.setSort(by, descending)
                                    }
                                }
                            )
                            if (index < choices.lastIndex) SettingDivider()
                        }
                    }
                    val chosen = choices.indexOfFirst { it.first == s.sortBy }
                    val top = tops[chosen]
                    if (top != null) {
                        val pillHeight = with(LocalDensity.current) { 32.dp.roundToPx() }
                        val y by animateIntAsState(
                            top + ((heights[chosen] ?: pillHeight) - pillHeight) / 2,
                            spring(dampingRatio = 0.78f, stiffness = 380f), label = "sortPill"
                        )
                        OrderPill(
                            order = orderText(s.sortBy, s.sortDescending),
                            descending = s.sortDescending,
                            onFlip = { settingsVm.setSortDescending(!s.sortDescending) },
                            // just left of the radio circle
                            modifier = Modifier.align(Alignment.TopEnd).offset { IntOffset(0, y) }.padding(end = 34.dp)
                        )
                    }
                }
            }

            SettingsGroup("Video") {
                SettingToggleRow(
                    title = "Loop videos",
                    subtitle = "Automatically replay videos",
                    checked = s.loopVideo,
                    onChange = settingsVm::setLoop
                )
                SettingDivider()
                SettingToggleRow(
                    title = "Mute by default",
                    subtitle = "Start playback silently",
                    checked = s.muteVideo,
                    onChange = settingsVm::setMute
                )
                SettingDivider()
                SettingToggleRow(
                    title = "Hold sides for 2x speed",
                    subtitle = "Touch and hold the left or right side of a video",
                    checked = s.holdFor2x,
                    onChange = settingsVm::setHoldFor2x
                )
            }

            SettingsGroup("Editing & export") {
                SettingLabel("Save edited images as")
                ChoiceRow(
                    listOf("JPEG" to "JPG", "PNG" to "PNG", "WEBP" to "WEBP"),
                    selected = s.saveFormat, onSelect = settingsVm::setFormat
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SettingLabel("Export quality")
                    Text(
                        "${quality.roundToInt()}%",
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.gallerix.ocean
                    )
                }
                SoftSlider(
                    value = (quality - 50f) / 50f,                  // 50% to 100% shown as 0 to 1
                    onValueChange = { quality = (50f + it * 50f).roundToInt().toFloat() },
                    onValueChangeFinished = { settingsVm.setQuality(quality.roundToInt()) }
                )
                SettingDivider()
                SettingToggleRow(
                    title = "Keep photo details",
                    subtitle = "Copy camera details and the original date into edited JPG photos",
                    checked = s.preserveExif,
                    onChange = settingsVm::setPreserveExif
                )
            }

            SettingsGroup("Library") {
                SettingLabel("Storage overview")
                SettingHint(
                    "See what takes up space, find large files and big folders, and compress them.",
                    Modifier.padding(top = 4.dp, bottom = 12.dp)
                )
                GradientButton(text = "Open storage overview", onClick = onOpenStorage, icon = Icons.Outlined.PieChart)
                SettingDivider()
                SettingLabel("Find duplicates")
                SettingHint(
                    "Finds repeated files and burst shots, so you can free up space. Nothing is removed until you choose it.",
                    Modifier.padding(top = 4.dp, bottom = 12.dp)
                )
                com.astrix.gallerix.ui.duplicates.DuplicateScanControls(library, onShowResults = onFindDuplicates)
                SettingDivider()
                SettingLabel("Fix missing thumbnails")
                SettingHint(
                    "If photos moved by another app show a blank picture, this checks every file, hides leftover " +
                            "entries whose file is gone, and asks Android to re-read your folders.",
                    Modifier.padding(top = 4.dp, bottom = 12.dp)
                )
                GradientButton(
                    text = if (repairing) "Checking..." else "Check and fix now",
                    enabled = !repairing,
                    onClick = onRepairLibrary, icon = Icons.Outlined.Handyman
                )
                if (repairProgress != null) {
                    // what the check is doing and how far it is: "Checking files: 1,200 of 5,000"
                    val count = java.text.NumberFormat.getIntegerInstance()
                    Column(Modifier.padding(top = 14.dp)) {
                        if (repairProgress.total > 0) {
                            LinearProgressIndicator(
                                progress = { repairProgress.done.toFloat() / repairProgress.total },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        Text(
                            if (repairProgress.total > 0)
                                "${repairProgress.step}: ${count.format(repairProgress.done)} of ${count.format(repairProgress.total)}"
                            else repairProgress.step,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }

            // About: what this is, which version, and where the code lives
            SettingsGroup("About") {
                val uriHandler = LocalUriHandler.current
                SettingLabel("Gallerix v$versionName")
                SettingHint(
                    "Fast, modern gallery app for Android with an editor, file manager and an encrypted Vault. " +
                            "Kotlin + Jetpack Compose.\n\u00A9 2026 Astrix",
                    Modifier.padding(top = 4.dp, bottom = 12.dp)
                )
                GradientButton(
                    text = "View on GitHub",
                    onClick = {
                        runCatching { uriHandler.openUri("https://github.com/astrixjeiko/Gallerix") }
                            .onFailure { Toast.makeText(context, "No browser found", Toast.LENGTH_SHORT).show() }
                    },
                    icon = ImageVector.vectorResource(R.drawable.ic_github)
                )
            }

            // A plain bevelled bar. Slide it from left to right to open the Vault.
            BrandFooter(onSecret = onOpenVault)
        }
    }
}

/** One line of the sorting list: the name, and a round radio on the right. */
@Composable
private fun SortRow(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(vertical = 4.dp)
            // tall enough for the order pill that slides over the chosen line
            .heightIn(min = 34.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            fontSize = 14.sp, lineHeight = 20.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.gallerix.textTertiary,
            modifier = Modifier.weight(1f)
        )
        NeuRadio(selected, size = 22.dp)
    }
}

/**
 * Which way round the list is sorted; tapping turns it. The arrow that matches is lit: down for newest,
 * largest and Z to A first, up for oldest, smallest and A to Z first.
 */
@Composable
private fun OrderPill(order: String, descending: Boolean, onFlip: () -> Unit, modifier: Modifier) {
    val x = MaterialTheme.gallerix
    val faint = x.textTertiary.copy(alpha = .35f)
    val up by animateColorAsState(if (descending) faint else x.accent, tween(250), label = "upArrow")
    val down by animateColorAsState(if (descending) x.accent else faint, tween(250), label = "downArrow")
    Row(
        modifier
            .neuRaised(999.dp, NeuDepth.Button)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                onClickLabel = "Reverse the order", onClick = onFlip
            )
            .height(32.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.ArrowUpward, null, Modifier.size(14.dp), tint = up)
        Icon(Icons.Filled.ArrowDownward, null, Modifier.size(14.dp), tint = down)
        Spacer(Modifier.width(6.dp))
        // the words slide the way the arrow points as they change
        AnimatedContent(
            targetState = order to descending,
            transitionSpec = {
                val way = if (targetState.second) -1 else 1
                (slideInVertically(tween(250)) { it * way } + fadeIn(tween(250))) togetherWith
                        (slideOutVertically(tween(250)) { -it * way } + fadeOut(tween(150)))
            },
            label = "orderWords"
        ) { (words, _) ->
            Text(words, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

private fun orderText(by: String, descending: Boolean): String = when (by) {
    SortBy.NAME -> if (descending) "Z to A" else "A to Z"
    SortBy.SIZE -> if (descending) "Largest first" else "Smallest first"
    else -> if (descending) "Newest first" else "Oldest first"
}

/** The version name the app was really built with (from versionName in build.gradle.kts). */
@Suppress("DEPRECATION")
private fun appVersionName(context: Context): String = try {
    val pm = context.packageManager
    val info = if (Build.VERSION.SDK_INT >= 33) {
        pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        pm.getPackageInfo(context.packageName, 0)
    }
    info.versionName ?: "?"
} catch (_: Exception) {
    "?"
}