package com.astrix.gallerix.ui.duplicates

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.theme.gallerix

/** The buttons and progress bar under "Find duplicates" in Settings. */
@Composable
fun DuplicateScanControls(library: () -> List<GalleryItem>, onShowResults: () -> Unit) {
    val context = LocalContext.current
    val state by DuplicateScanner.state.collectAsStateWithLifecycle()
    // neighbouring tabs are built early, so check that this is really on screen
    var onScreen by remember { mutableStateOf(false) }

    // the scan runs whether or not notifications are allowed; they only show its progress
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        DuplicateScanner.start(context, library())
    }
    fun start() {
        if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        else DuplicateScanner.start(context, library())
    }

    LaunchedEffect(state.justFinished, onScreen) {
        if (state.justFinished && onScreen) {
            DuplicateScanner.seen()
            onShowResults()
        }
    }

    Column(
        Modifier.fillMaxWidth().onGloballyPositioned { onScreen = !it.boundsInWindow().isEmpty },
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val progress = state.progress
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress.first.toFloat() / progress.second.coerceAtLeast(1) },
                modifier = Modifier.fillMaxWidth(), color = MaterialTheme.gallerix.accent
            )
            Text(
                "Checked ${progress.first} of ${progress.second}. You can use other apps meanwhile.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SoftButton("Cancel", onClick = { DuplicateScanner.cancel(context) }, icon = Icons.Outlined.Close)
        } else if (state.files != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GradientButton("View results", onClick = onShowResults, icon = Icons.Outlined.Visibility)
            SoftButton("Scan again", onClick = { start() }, icon = Icons.Outlined.Refresh)
        } else GradientButton("Find duplicates", onClick = { start() }, icon = Icons.Outlined.Search)

        if (state.failed) Text("The scan didn't finish. Try again.", fontSize = 12.sp)
    }
}
