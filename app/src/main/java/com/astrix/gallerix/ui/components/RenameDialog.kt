package com.astrix.gallerix.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** Asks for a new name. The file extension (.jpg and so on) stays as it is. */
@Composable
fun RenameDialog(currentName: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val dot = currentName.lastIndexOf('.')
    val extension = if (dot > 0) currentName.substring(dot) else ""
    val baseName = if (dot > 0) currentName.substring(0, dot) else currentName
    var text by remember { mutableStateOf(baseName) }
    // Characters that are not allowed in file names
    val clean = text.trim().replace(Regex("[\\\\/:*?\"<>|]"), "")
    NeuAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename") },
        text = {
            NeuTextField(
                value = text,
                onValueChange = { text = it },
                label = "Name",
                suffix = extension.ifEmpty { null },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            DialogButton(
                enabled = clean.isNotEmpty() && clean != baseName,
                onClick = { onConfirm(clean + extension) }
            ) { Text("Rename") }
        },
        dismissButton = { DialogTextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
