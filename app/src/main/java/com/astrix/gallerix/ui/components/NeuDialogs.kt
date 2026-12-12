@file:Suppress("DEPRECATION")

package com.astrix.gallerix.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.astrix.gallerix.ui.theme.Danger
import com.astrix.gallerix.ui.theme.gallerix

/*
 * The dialog kit in the new look. The names mirror Material's, so a screen only has to change the names:
 *   AlertDialog -> NeuAlertDialog,  TextButton -> DialogTextButton,  Button -> DialogButton.
 * OutlinedTextField -> NeuTextField, FilterChip -> OptionButton.
 */

/** A raised card in its own window, with a title, a body and buttons on the right. */
@Composable
fun NeuAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null
) {
    NeuDialogFrame(onDismissRequest, modifier) {
        if (title != null) {
            ProvideTextStyle(TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)) { title() }
        }
        if (text != null) {
            Box(Modifier.weight(1f, fill = false).padding(top = if (title != null) 12.dp else 0.dp)) {
                ProvideTextStyle(TextStyle(fontSize = 14.sp, lineHeight = 20.sp)) { text() }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (dismissButton != null) dismissButton()
            confirmButton()
        }
    }
}

/** Just the card. Content goes into a Column; use Modifier.weight(1f, fill = false) for a scrolling part. */
@Composable
fun NeuDialogFrame(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // 18 dp of room outside the card so its raised shadows are not cut off by the window
        Box(modifier.padding(horizontal = 26.dp, vertical = 24.dp)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .neuRaised(28.dp, NeuDepth.Dock)
                    .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 20.dp)
            ) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    content()
                }
            }
        }
    }
}

/** A raised capsule button for dialogs. [danger] turns the text red (delete, discard). */
@Composable
fun DialogButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    // Disabled: the button sinks in and its text fades (fading the whole button would cut its bevel off)
    CompositionLocalProvider(
        LocalContentColor provides when {
            !enabled -> MaterialTheme.gallerix.textTertiary.copy(alpha = 0.6f)
            danger -> Danger
            else -> MaterialTheme.colorScheme.onSurface
        }
    ) {
        ProvideTextStyle(TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)) {
            Row(
                modifier
                    .then(if (enabled) Modifier.neuRaised(999.dp, NeuDepth.Button) else Modifier.neuInset(999.dp))
                    .clip(CircleShape)
                    .clickable(
                        enabled = enabled,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick
                    )
                    .padding(horizontal = 22.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

/** A flat text button (Cancel, Close). */
@Composable
fun DialogTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    CompositionLocalProvider(
        LocalContentColor provides MaterialTheme.gallerix.textTertiary.copy(alpha = if (enabled) 1f else 0.5f)
    ) {
        ProvideTextStyle(TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)) {
            Row(
                modifier
                    .clip(CircleShape)
                    .clickable(
                        enabled = enabled,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick
                    )
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

/** A text field in a sunken well, with a small label above it. */
@Composable
fun NeuTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    prefix: String? = null,
    suffix: String? = null,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    val x = MaterialTheme.gallerix
    Column(modifier) {
        if (label != null) {
            Text(
                label, fontSize = 12.sp, lineHeight = 16.sp, color = x.textTertiary,
                modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
            )
        }
        Row(
            Modifier.fillMaxWidth().neuInset(16.dp).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (prefix != null) Text(prefix, fontSize = 15.sp, color = x.textTertiary, modifier = Modifier.padding(end = 2.dp))
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                keyboardOptions = keyboardOptions,
                textStyle = TextStyle(
                    fontSize = 15.sp, lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(x.accent),
                modifier = Modifier.weight(1f)
            )
            if (suffix != null) Text(suffix, fontSize = 15.sp, color = x.textTertiary, modifier = Modifier.padding(start = 2.dp))
        }
    }
}
