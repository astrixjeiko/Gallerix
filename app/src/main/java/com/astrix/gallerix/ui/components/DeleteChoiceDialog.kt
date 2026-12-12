package com.astrix.gallerix.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.ui.theme.Danger

/**
 * Asks what to do with files being deleted:
 * first choice moves them to the Trash, second choice deletes them permanently.
 */
@Composable
fun DeleteChoiceDialog(
    count: Int,
    onTrash: () -> Unit,
    onPermanent: () -> Unit,
    onDismiss: () -> Unit
) {
    NeuDialogFrame(onDismiss) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            NeuIconWell(Icons.Outlined.Delete, size = 64.dp, tint = Danger)
            Spacer(Modifier.height(16.dp))
            Text(
                if (count == 1) "Delete this item?" else "Delete $count items?",
                fontSize = 20.sp, lineHeight = 26.sp,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
            )
            Text(
                "Move to Trash keeps ${if (count == 1) "it" else "them"} for about 30 days. " +
                        "Deleting permanently cannot be undone.",
                fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Spacer(Modifier.height(22.dp))
        DialogButton(onClick = onTrash, modifier = Modifier.fillMaxWidth()) { Text("Move to Trash") }
        Spacer(Modifier.height(12.dp))
        DialogButton(onClick = onPermanent, danger = true, modifier = Modifier.fillMaxWidth()) {
            Text("Delete permanently")
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
            DialogTextButton(onClick = onDismiss) { Text("Cancel") }
        }
    }
}
