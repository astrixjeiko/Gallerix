package com.astrix.gallerix.ui.components

import android.annotation.SuppressLint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.ui.theme.gallerix

/**
 * Switches between the parts of one tool, and sits between the picture and the options.
 * It is a sunken strip with a raised capsule that slides to the chosen tab, the reverse of the floating dock, so it
 * reads as part of the editor and not as the app's bottom navigation turning into something else.
 */
@SuppressLint("UseOfNonLambdaOffsetOverload")
@Composable
fun EditorTabStrip(tabs: List<TabSpec>, selectedIndex: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val x = MaterialTheme.gallerix
    val haptic = LocalHapticFeedback.current
    val selected = selectedIndex.coerceIn(0, tabs.size - 1)
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).neuInset(22.dp).padding(4.dp)) {
        val slot = maxWidth / tabs.size
        val slide by animateDpAsState(slot * selected, spring(dampingRatio = 0.8f, stiffness = 380f), label = "stripSlide")
        Box(Modifier.offset(x = slide).width(slot).height(52.dp).neuRaised(18.dp, NeuDepth.Button))
        Row {
            tabs.forEachIndexed { index, tab ->
                val active = index == selected
                val tint by animateColorAsState(if (active) x.accent else x.textTertiary, label = "stripTint")
                Column(
                    Modifier.weight(1f).height(52.dp).clickable(remember { MutableInteractionSource() }, null) {
                        if (!active) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(index)
                        }
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(tab.icon, tab.label, Modifier.size(20.dp), tint = tint)
                    Text(tab.label, color = tint, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}