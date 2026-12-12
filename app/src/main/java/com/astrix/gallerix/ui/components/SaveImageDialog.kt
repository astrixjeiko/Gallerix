package com.astrix.gallerix.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
    NeuAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save as new copy") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Your original photo is never changed.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ImageFormat.entries.forEach { f ->
                        OptionButton(
                            selected = f == format,
                            onClick = { format = f },
                            text = f.label,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (hasTransparency && format == ImageFormat.JPEG) {
                    Text(
                        "JPG cannot be transparent, so the see-through areas become white. Choose PNG or WEBP to keep them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (format != ImageFormat.PNG) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Quality")
                        ValueTag("${quality.roundToInt()}")
                    }
                    SoftSlider(
                        value = (quality - 50f) / 50f,
                        onValueChange = { quality = 50f + it * 50f }
                    )
                }
            }
        },
        confirmButton = { DialogButton(onClick = { onSave(format, quality.roundToInt()) }) { Text("Save") } },
        dismissButton = { DialogTextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
