package com.astrix.gallerix.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.astrix.gallerix.data.MediaFilter
import com.astrix.gallerix.ui.theme.PillViolet

/**
 * The round filter button with its menu (All, Photos, Videos, GIFs). It turns violet while a filter is on.
 * Same look as the one in Recent, used for the Albums tab and the folders inside it.
 */
@Composable
fun MediaFilterButton(filter: MediaFilter, onPick: (MediaFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        RoundIconButton(
            icon = Icons.Outlined.FilterList,
            description = "Filter",
            onClick = { open = true },
            tint = if (filter == MediaFilter.ALL) MaterialTheme.colorScheme.onSurface else PillViolet
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (option in MediaFilter.entries) {
                DropdownMenuItem(
                    text = { Text(option.label) },
                    leadingIcon = { Icon(iconFor(option), null) },
                    trailingIcon = { if (option == filter) Icon(Icons.Filled.Check, "Selected") },
                    onClick = {
                        open = false
                        onPick(option)
                    }
                )
            }
        }
    }
}

private fun iconFor(filter: MediaFilter): ImageVector = when (filter) {
    MediaFilter.ALL -> Icons.Outlined.GridView
    MediaFilter.PHOTOS -> Icons.Outlined.Image
    MediaFilter.VIDEOS -> Icons.Outlined.Videocam
    MediaFilter.GIFS -> Icons.Outlined.Gif
}