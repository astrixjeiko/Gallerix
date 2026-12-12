package com.astrix.gallerix.ui.viewer

import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.astrix.gallerix.data.DownloadsOps
import com.astrix.gallerix.data.FileOps
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.ui.components.NeuAlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class PendingDownloadsMove(val moved: Int, val of: Int, val copies: List<Uri>)

/**
 * Moving into the Download folder: copy each file there, then ask Android's "Allow to delete?" question for the
 * originals that were copied completely. If the answer is no, the new copies are removed again, so nothing is
 * duplicated. Returns a function: call it with the items and the folder ("Download/" or "Download/Sub/").
 * [onFinished] runs after a successful move.
 */
@Composable
internal fun rememberDownloadsMover(onFinished: () -> Unit): (List<GalleryItem>, String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var pending by remember { mutableStateOf<PendingDownloadsMove?>(null) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    val deleteOriginals = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val job = pending
        pending = null
        if (result.resultCode == Activity.RESULT_OK && job != null) {
            toast(if (job.moved == job.of) "Moved to Download" else "Moved ${job.moved} of ${job.of} to Download")
            onFinished()
        } else {
            // The answer was no: take the new copies away again
            val copies = job?.copies.orEmpty()
            scope.launch {
                withContext(Dispatchers.IO) {
                    copies.forEach { uri ->
                        try {
                            context.contentResolver.delete(uri, null, null)
                        } catch (_: Exception) {
                        }
                    }
                }
                toast("Cancelled. Nothing was moved.")
            }
        }
    }

    progress?.let { (done, total) ->
        NeuAlertDialog(
            onDismissRequest = {},
            title = { Text("Moving to Download...") },
            text = {
                Column {
                    LinearProgressIndicator(progress = { done.toFloat() / total.coerceAtLeast(1) })
                    Text("$done / $total")
                }
            },
            confirmButton = {}
        )
    }

    return { items, path ->
        scope.launch {
            progress = 0 to items.size
            val moved = ArrayList<GalleryItem>()
            val copies = ArrayList<Uri>()
            for ((index, item) in items.withIndex()) {
                val copy = DownloadsOps.copyInto(context, item, path)
                if (copy != null) {
                    moved.add(item)
                    copies.add(copy)
                }
                progress = (index + 1) to items.size
            }
            progress = null
            if (moved.isEmpty()) {
                toast("Could not move")
            } else {
                pending = PendingDownloadsMove(moved.size, items.size, copies)
                deleteOriginals.launch(
                    IntentSenderRequest.Builder(FileOps.deleteRequest(context, moved.map { it.uri })).build()
                )
            }
        }
    }
}