package com.astrix.gallerix.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.ui.theme.gallerix

/**
 * Pieces every editor screen shares, so Image, Video, GIF, Collage and Join Videos all look the same:
 *
 *   Save    Edit Image                 (Undo) (X)      <- EditorTopBar
 *   +-------------------------------------+
 *   |   the picture, in a sunken frame    |             <- EditorFrame
 *   +-------------------------------------+
 *   | options for the chosen tool         |             <- EditorPanel
 *   +-------------------------------------+
 *   ( Crop   Rotate   Flip   Tilt )                     <- FloatingTabBar (the same dock as the main tabs)
 */
@Composable
fun EditorTopBar(
    title: String,
    saveLabel: String,
    onSave: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    saveEnabled: Boolean = true,
    onUndo: (() -> Unit)? = null,
    undoEnabled: Boolean = true,
    onRedo: (() -> Unit)? = null,
    redoEnabled: Boolean = true
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GradientButton(saveLabel, onClick = onSave, enabled = saveEnabled)
        Spacer(Modifier.width(14.dp))
        Text(
            title, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        if (onUndo != null) {
            RoundIconButton(Icons.AutoMirrored.Filled.Undo, "Undo", onUndo, modifier = Modifier.dimmed(undoEnabled).padding(end = 10.dp))
        }
        if (onRedo != null) {
            RoundIconButton(Icons.AutoMirrored.Filled.Redo, "Redo", onRedo, modifier = Modifier.dimmed(redoEnabled).padding(end = 10.dp))
        }
        RoundIconButton(Icons.Filled.Close, "Close", onClose)
    }
}

/** Fades a button when it cannot be used, one shadow at a time, so the bevel is not cut at its edge. */
private fun Modifier.dimmed(enabled: Boolean) = graphicsLayer {
    alpha = if (enabled) 1f else 0.4f
    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
}

/** The picture area: a sunken frame. Content is centred inside it. */
@Composable
fun EditorFrame(modifier: Modifier = Modifier, radius: Dp = 26.dp, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .neuInset(radius)
            .padding(10.dp),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** A raised card for the options of the chosen tool. */
@Composable
fun EditorPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        NeuCard(radius = 26.dp, padding = PaddingValues(16.dp), content = content)
    }
}

/** Padding that lifts the bottom tool bar above the phone's navigation bar. */
@Composable
fun EditorToolBar(tabs: List<TabSpec>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    FloatingTabBar(
        tabs, selectedIndex, { if (it != selectedIndex) onSelect(it) },
        Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 14.dp)
    )
}

/** A small caps heading inside a panel, with an optional value on the right ("Speed ... 1.5x"). */
@Composable
fun PanelTitle(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke()
    }
}

/** A sunken value tag, for example "1.5x" or "12 px". */
@Composable
fun ValueTag(text: String, modifier: Modifier = Modifier) {
    Box(modifier.neuInset(999.dp).padding(horizontal = 12.dp, vertical = 5.dp)) {
        Text(
            text, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.gallerix.accent
        )
    }
}

/**
 * A square-ish option button (an aspect ratio, a direction, a colour...). Raised when it is off,
 * sunken with a light outline when it is the chosen one. Give it text, an icon, or both.
 */
@Composable
fun OptionButton(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    icon: ImageVector? = null,
    height: Dp = 38.dp,
    radius: Dp = 14.dp
) {
    val x = MaterialTheme.gallerix
    val shape = RoundedCornerShape(radius)
    Row(
        modifier
            .height(height)
            .then(
                if (selected) Modifier.neuInset(radius).border(1.5.dp, x.accent.copy(alpha = 0.7f), shape)
                else Modifier.neuRaised(radius, NeuDepth.Button)
            )
            .clip(shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, text, tint = if (selected) x.accent else x.textTertiary, modifier = Modifier.size(18.dp))
            if (text != null) Spacer(Modifier.width(6.dp))
        }
        if (text != null) {
            Text(
                text, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center, maxLines = 1,
                color = if (selected) x.accent else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Lays option buttons out in rows of [perRow], each button the same width. */
@Composable
fun <T> OptionGrid(
    items: List<T>,
    perRow: Int,
    modifier: Modifier = Modifier,
    cell: @Composable (T, Modifier) -> Unit
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { cell(it, Modifier.weight(1f)) }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A sunken strip that explains a gesture or a hint, with an icon on the left. */
@Composable
fun HintStrip(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier) {
    val x = MaterialTheme.gallerix
    Row(
        modifier.fillMaxWidth().neuInset(18.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = x.textTertiary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(text, fontSize = 11.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}