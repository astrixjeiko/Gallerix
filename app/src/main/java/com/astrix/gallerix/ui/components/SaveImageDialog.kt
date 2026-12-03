package com.astrix.gallerix.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.astrix.gallerix.ui.editor.ImageFormat
import kotlin.math.roundToInt

/**
 * "Save as new copy": pick the format and quality.
 * With [hasTransparency] it starts on PNG and warns that JPG would turn see-through areas white.
 */
@Composable
fun SaveImageDialog(
    defaultFormat: ImageFormat,
    defaultQuality: Int,
    onDismiss: () -> Unit,
    onSave: (ImageFormat, Int) -> Unit,
    hasTransparency: Boolean = false
) {
    var format by remember {
        mutableStateOf(
            if (hasTransparency && defaultFormat == ImageFormat.JPEG) ImageFormat.PNG else defaultFormat
        )
    }
    var quality by remember { mutableFloatStateOf(defaultQuality.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save as new copy") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Your original photo is never changed.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ImageFormat.entries.forEach { f ->
                        FilterChip(
                            selected = f == format,
                            onClick = { format = f },
                            label = { Text(f.label) }
                        )
                    }
                }
                if (hasTransparency && format == ImageFormat.JPEG) {
                    Text(
                        "JPG cannot be transparent, so the see-through areas become white. Choose PNG or WEBP to keep them.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (format != ImageFormat.PNG) {
                    Text("Quality: ${quality.roundToInt()}")
                    SoftSlider(
                        value = (quality - 50f) / 50f,
                        onValueChange = { quality = 50f + it * 50f }
                    )
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(format, quality.roundToInt()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
