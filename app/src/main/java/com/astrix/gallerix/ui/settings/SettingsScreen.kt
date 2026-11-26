package com.astrix.gallerix.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.R
import com.astrix.gallerix.data.SettingsViewModel
import com.astrix.gallerix.data.VaultViewModel
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(settingsVm: SettingsViewModel, vault: VaultViewModel) {
    val s by settingsVm.settings.collectAsStateWithLifecycle()
    val unlocked by vault.unlocked.collectAsStateWithLifecycle()
    var lockMode by remember { mutableStateOf(vault.lock.mode) }

    // Sliders keep a local value while dragging and save only when released
    var columns by remember(s.gridColumns) { mutableFloatStateOf(s.gridColumns.toFloat()) }
    var quality by remember(s.saveQuality) { mutableFloatStateOf(s.saveQuality.toFloat()) }

    Column(
        Modifier.fillMaxSize().statusBarsPadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        Section("Appearance") {
            ChipRow(
                listOf("system" to "System", "light" to "Light", "dark" to "Dark"),
                selected = s.theme, onSelect = settingsVm::setTheme
            )
        }

        Section("Photo grid") {
            Text("Columns: ${columns.roundToInt()}")
            Slider(state = rememberSliderState(value = columns, steps = 3, trackRange = 2f..6f), onValueChange = { columns = it }, modifier = Modifier, enabled = true, onValueChangeFinished = { settingsVm.setGrid(columns.roundToInt()) }, colors = SliderDefaults.colors(), interactionSource = remember { MutableInteractionSource() })
        }

        Section("Video") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Loop videos", Modifier.weight(1f))
                Switch(checked = s.loopVideo, onCheckedChange = settingsVm::setLoop)
            }
        }

        Section("Editing") {
            Text("Default save format")
            ChipRow(
                listOf("JPEG" to "JPG", "PNG" to "PNG", "WEBP" to "WEBP"),
                selected = s.saveFormat, onSelect = settingsVm::setFormat
            )
            Text("Default quality: ${quality.roundToInt()}")
            Slider(state = rememberSliderState(value = quality, steps = 0, trackRange = 50f..100f), onValueChange = { quality = it }, modifier = Modifier, enabled = true, onValueChangeFinished = { settingsVm.setQuality(quality.roundToInt()) }, colors = SliderDefaults.colors(), interactionSource = remember { MutableInteractionSource() })
        }

        Section("Vault lock") {
            if (!unlocked) {
                Text(
                    "Unlock the Vault first to change how it unlocks.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                ChipRow(
                    listOf("device" to "Phone lock", "pin" to "Gallerix PIN"),
                    selected = lockMode ?: "device",
                    onSelect = { vault.lock.mode = it; lockMode = it }
                )
                Text(
                    "If you pick Gallerix PIN and have not made one yet, you will create it the next time the Vault locks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Section("About") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Image(
                    painterResource(R.drawable.gallerix_logo), contentDescription = "Gallerix",
                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(18.dp))
                )
                Column {
                    Text("Gallerix", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Version 1.0", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@Composable
private fun ChipRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
}