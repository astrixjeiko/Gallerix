package com.astrix.gallerix.ui.components

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.data.FileOps
import com.astrix.gallerix.ui.components.UndoController.Companion.DurationMs
import com.astrix.gallerix.ui.theme.gallerix

/** One message in the bar at the bottom: what happened, and what Undo does. */
class UndoMessage(val id: Long, val text: String, val onUndo: () -> Unit)

/**
 * The "Moved to Trash / Removed from Favorites / Unpinned ... Undo" bar. Call [show] from anywhere with
 * LocalUndo.current. The bar disappears by itself after [DurationMs]; a newer message replaces an older one.
 */
@Stable
class UndoController {
    var message by mutableStateOf<UndoMessage?>(null)
        private set
    private var counter = 0L

    /** Brings files back out of the Trash. Set up by [rememberUndoController] (it needs Android's approval dialog). */
    internal var restoreTrash: ((List<Uri>) -> Unit)? = null

    fun show(text: String, onUndo: () -> Unit) {
        message = UndoMessage(++counter, text, onUndo)
    }

    /** For files that were just moved to the Trash. Undo asks Android to bring them back. */
    fun showTrashed(uris: List<Uri>) {
        if (uris.isEmpty()) return
        show(if (uris.size == 1) "Moved to Trash" else "Moved ${uris.size} items to Trash") {
            restoreTrash?.invoke(uris)
        }
    }

    fun dismiss() { message = null }

    companion object { const val DurationMs = 5000 }
}

val LocalUndo = staticCompositionLocalOf { UndoController() }

/** Makes the controller and the launcher that brings trashed files back. [onRestored] runs after they are back. */
@Composable
fun rememberUndoController(onRestored: () -> Unit): UndoController {
    val context = LocalContext.current
    val controller = remember { UndoController() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) onRestored()
    }
    controller.restoreTrash = { uris ->
        launcher.launch(IntentSenderRequest.Builder(FileOps.trashRequest(context, uris, false)).build())
    }
    return controller
}

/**
 * Draws the bar. Put it last inside the full-screen Box, aligned to the bottom center.
 * [bottomOffset] is the room to leave under it, for example above the tab bar (the phone's nav bar is added).
 */
@Composable
fun UndoHost(controller: UndoController, bottomOffset: Dp, modifier: Modifier = Modifier) {
    val current = controller.message
    // keep the last message while the bar slides out
    var shown by remember { mutableStateOf<UndoMessage?>(null) }
    if (current != null) shown = current

    val remaining = remember { Animatable(1f) }
    LaunchedEffect(current?.id) {
        if (current != null) {
            remaining.snapTo(1f)
            remaining.animateTo(0f, tween(DurationMs, easing = LinearEasing))
            controller.dismiss()
        }
    }

    Box(
        modifier
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = bottomOffset)
    ) {
        AnimatedVisibility(
            visible = current != null,
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(260)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(220)),
            modifier = Modifier.padding(8.dp)    // room for the shadows
        ) {
            val m = shown
            if (m != null) {
                val x = MaterialTheme.gallerix
                Column(
                    Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .neuRaised(22.dp, NeuDepth.Dock)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            m.text,
                            modifier = Modifier.weight(1f),
                            fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Undo",
                            fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold,
                            color = x.accent,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                    controller.dismiss()
                                    m.onUndo()
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                    // time left: a thin line that runs out
                    Box(
                        Modifier
                            .fillMaxWidth(remaining.value)
                            .height(3.dp)
                            .background(x.accent.copy(alpha = 0.55f))
                    )
                }
            }
        }
    }
}