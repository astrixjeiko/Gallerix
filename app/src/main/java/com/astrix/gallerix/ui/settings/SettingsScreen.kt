package com.astrix.gallerix.ui.settings

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.R
import com.astrix.gallerix.data.GroupBy
import com.astrix.gallerix.data.SettingsViewModel
import com.astrix.gallerix.data.SortBy
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.components.BrandFooter
import com.astrix.gallerix.ui.components.ChoiceRow
import com.astrix.gallerix.ui.components.ScreenHeader
import com.astrix.gallerix.ui.components.SegmentedControl
import com.astrix.gallerix.ui.components.SettingDivider
import com.astrix.gallerix.ui.components.SettingHint
import com.astrix.gallerix.ui.components.SettingLabel
import com.astrix.gallerix.ui.components.SettingToggleRow
import com.astrix.gallerix.ui.components.SettingsGroup
import com.astrix.gallerix.ui.theme.gallerix
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(settingsVm: SettingsViewModel, vault: VaultViewModel) {
    val s by settingsVm.settings.collectAsStateWithLifecycle()
    val unlocked by vault.unlocked.collectAsStateWithLifecycle()
    var lockMode by remember { mutableStateOf(vault.lock.mode) }
    val context = LocalContext.current
    val versionName = remember { appVersionName(context) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Sliders keep a local value while dragging and save only when released
    var quality by remember(s.saveQuality) { mutableFloatStateOf(s.saveQuality.toFloat()) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Settings")
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                // 16 dp margin + 66 dp tab bar + the phone's nav bar, then 14 dp more.
                // With the footer's own 6 dp that is a 20 dp gap, like the one above the pills.
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp + navBottom),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsGroup("Appearance") {
                SegmentedControl(
                    listOf("system" to "System", "light" to "Light", "dark" to "Dark"),
                    selected = s.theme, onSelect = settingsVm::setTheme
                )
            }

            SettingsGroup("Layout") {
                SettingLabel("Photos per row")
                ChoiceRow(
                    listOf("2" to "2", "3" to "3", "4" to "4", "5" to "5", "6" to "6"),
                    selected = s.gridColumns.toString(),
                    onSelect = { settingsVm.setGrid(it.toInt()) }
                )
                SettingHint("You can also pinch the photo grid.", Modifier.padding(top = 6.dp))
                SettingDivider()
                SettingLabel("Group photos by")
                ChoiceRow(
                    listOf(GroupBy.DAY to "Day", GroupBy.MONTH to "Month"),
                    selected = s.groupBy, onSelect = settingsVm::setGroupBy
                )
                SettingHint("Used when sorting by date.", Modifier.padding(top = 6.dp))
                SettingDivider()
                SettingToggleRow(
                    title = "Group albums into collections",
                    subtitle = "A folder that holds other albums shows as one stacked collection. Turn off for one flat list.",
                    checked = s.groupAlbums,
                    onChange = settingsVm::setGroupAlbums
                )
            }

            SettingsGroup("Sorting") {
                SettingLabel("Sort photos and videos by")
                ChoiceRow(
                    listOf(SortBy.CREATED to "Date created", SortBy.MODIFIED to "Date modified"),
                    selected = s.sortBy, onSelect = settingsVm::setSortBy
                )
                ChoiceRow(
                    listOf(SortBy.NAME to "Name", SortBy.SIZE to "Size"),
                    selected = s.sortBy, onSelect = settingsVm::setSortBy
                )
                val orderOptions = when (s.sortBy) {
                    SortBy.NAME -> listOf("asc" to "A to Z", "desc" to "Z to A")
                    SortBy.SIZE -> listOf("desc" to "Largest first", "asc" to "Smallest first")
                    else -> listOf("desc" to "Newest first", "asc" to "Oldest first")
                }
                ChoiceRow(
                    orderOptions,
                    selected = if (s.sortDescending) "desc" else "asc",
                    onSelect = { settingsVm.setSortDescending(it == "desc") }
                )
                SettingHint(
                    "Date created uses the time a photo or video was taken, or the time it was added when that " +
                            "is unknown. Within the same day, items are ordered by the exact time.",
                    Modifier.padding(top = 8.dp)
                )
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
            }

            SettingsGroup("Editing & export") {
                SettingLabel("Save edited images as")
                ChoiceRow(
                    listOf("JPEG" to "JPG", "PNG" to "PNG", "WEBP" to "WEBP"),
                    selected = s.saveFormat, onSelect = settingsVm::setFormat
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SettingLabel("Export quality")
                    Text(
                        "${quality.roundToInt()}%",
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.gallerix.ocean
                    )
                }
                Slider(state = rememberSliderState(value = quality, steps = 0, trackRange = 50f..100f), onValueChange = { quality = it }, modifier = Modifier, enabled = true, onValueChangeFinished = { settingsVm.setQuality(quality.roundToInt()) }, colors = SliderDefaults.colors(thumbColor = MaterialTheme.gallerix.ocean, activeTrackColor = MaterialTheme.gallerix.ocean), interactionSource = remember { MutableInteractionSource() })
                SettingDivider()
                SettingToggleRow(
                    title = "Keep photo details",
                    subtitle = "Copy camera details and the original date into edited JPG photos",
                    checked = s.preserveExif,
                    onChange = settingsVm::setPreserveExif
                )
            }

            SettingsGroup("Vault lock") {
                if (!unlocked) {
                    Text(
                        "Unlock the Vault first to change how it unlocks.",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    SettingLabel("Unlock with")
                    ChoiceRow(
                        listOf("device" to "Phone lock", "pin" to "Gallerix PIN"),
                        selected = lockMode ?: "device",
                        onSelect = { vault.lock.mode = it; lockMode = it }
                    )
                    SettingHint(
                        "If you pick Gallerix PIN and have not made one yet, you will create it the next time the Vault locks.",
                        Modifier.padding(top = 8.dp)
                    )
                }
            }

            SettingsGroup("About") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Image(
                        painterResource(R.drawable.gallerix_logo), contentDescription = "Gallerix",
                        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(18.dp))
                    )
                    Column {
                        Text("Gallerix", fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
                        Text("Version $versionName", fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("© 2026 Astrix", fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            BrandFooter()
        }
    }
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