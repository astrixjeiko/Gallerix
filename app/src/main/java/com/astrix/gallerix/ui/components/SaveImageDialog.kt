package com.astrix.gallerix.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.ui.editor.ImageFormat
import kotlin.math.roundToInt

/**
 * The photo version of the export sheet: [SaveModeSheet] plus format and quality.
 * With [hasTransparency] it starts on PNG and warns that JPG would turn see-through areas white.
 * [replaceFormat] is the original's own format when Replace can be used, or null when it cannot.
 */
@Composable
fun SaveImageDialog(
    defaultFormat: ImageFormat,
    defaultQuality: Int,
    onDismiss: () -> Unit,
    onSave: (ImageFormat, Int, SaveMode) -> Unit,
    hasTransparency: Boolean = false,
    replaceFormat: ImageFormat? = null
) {
    var format by remember {
        mutableStateOf(if (hasTransparency && defaultFormat == ImageFormat.JPEG) ImageFormat.PNG else defaultFormat)
    }
    var quality by remember { mutableFloatStateOf(defaultQuality.toFloat()) }
    SaveModeSheet(
        visible = true,
        onDismiss = onDismiss,
        replaceUnavailable = if (replaceFormat == null) "it only works on JPG, PNG and WebP photos." else null,
        extra = { mode ->
            // Replace keeps the original's own format
            val shown = if (mode == SaveMode.REPLACE) replaceFormat ?: format else format
            if (mode == SaveMode.COPY) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ImageFormat.entries.forEach { f ->
                        OptionButton(selected = f == format, onClick = { format = f }, text = f.label, modifier = Modifier.weight(1f))
                    }
                }
            } else {
                Text("Saved in the original's format: ${shown.label}.", fontSize = 12.sp)
            }
            if (hasTransparency && shown == ImageFormat.JPEG) {
                Text(
                    "JPG cannot be transparent, so the see-through areas become white. Choose PNG or WEBP to keep them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (shown != ImageFormat.PNG) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Quality")
                    ValueTag("${quality.roundToInt()}")
                }
                SoftSlider(value = (quality - 50f) / 50f, onValueChange = { quality = 50f + it * 50f })
            }
        },
        onConfirm = { mode -> onSave(if (mode == SaveMode.REPLACE) replaceFormat ?: format else format, quality.roundToInt(), mode) }
    )
}