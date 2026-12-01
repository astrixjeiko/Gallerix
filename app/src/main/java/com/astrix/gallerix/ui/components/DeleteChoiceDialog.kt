package com.astrix.gallerix.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.astrix.gallerix.ui.theme.Danger
import com.astrix.gallerix.ui.theme.gallerix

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
    val shape = RoundedCornerShape(28.dp)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.gallerix.border, shape)
                .padding(24.dp)
        ) {
            Text(
                if (count == 1) "Delete this item?" else "Delete $count items?",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Move to Trash keeps ${if (count == 1) "it" else "them"} for about 30 days. " +
                        "Deleting permanently cannot be undone.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
            Spacer(Modifier.height(20.dp))
            SoftButton("Move to Trash", onClick = onTrash, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Danger)
                    .clickable(onClick = onPermanent)
                    .padding(horizontal = 22.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Delete permanently",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).padding(top = 6.dp)) {
                Text("Cancel")
            }
        }
    }
}
