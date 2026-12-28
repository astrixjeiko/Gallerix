package com.astrix.gallerix.ui.components

import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.Icons
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.astrix.gallerix.data.FileOps
import com.astrix.gallerix.ui.editor.ImageFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** COPY saves a new file. REPLACE writes the result over the original file. */
enum class SaveMode { COPY, REPLACE }

/** True when both files are the same kind (for example both image/jpeg), so one can safely overwrite the other. */
fun sameFileType(context: Context, a: Uri, b: Uri): Boolean {
    val type = context.contentResolver.getType(a)
    return ((type != null) && (type == context.contentResolver.getType(b)))
}

/** The original photo's own format, or null when it is not JPG, PNG or WebP (then Replace is not offered). */
fun originalImageFormat(context: Context, uri: Uri): ImageFormat? {
    val type = context.contentResolver.getType(uri)
    return ImageFormat.entries.firstOrNull { it.mime == type }
}

/**
 * For Replace: the tool first saves its result as a new file, then this copies it over the original and deletes the new file.
 * Android asks the person once to allow changing the original. Call the returned function with (original, newCopy, onDone);
 * onDone(true) means the work is saved (replaced, or kept as a copy if replacing failed), so the screen can close.
 */
@Composable
fun rememberOriginalReplacer(): (Uri, Uri, (Boolean) -> Unit) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Triple<Uri, Uri, (Boolean) -> Unit>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val job = pending
        pending = null
        if (job != null) scope.launch {
            val (original, copy, done) = job
            if (result.resultCode != Activity.RESULT_OK) {
                withContext(Dispatchers.IO) { context.contentResolver.delete(copy, null, null) }
                Toast.makeText(context, "Cancelled. Nothing was changed.", Toast.LENGTH_SHORT).show()
                done(false)
            } else {
                val ok = withContext(Dispatchers.IO) { overwrite(context, original, copy) }
                Toast.makeText(
                    context,
                    if (ok) "Original replaced" else "Could not replace the original, so it was saved as a new copy",
                    Toast.LENGTH_LONG,
                ).show()
                done(true)
            }
        }
    }
    return { original, copy, done ->
        pending = Triple(original, copy, done)
        launcher.launch(IntentSenderRequest.Builder(FileOps.writeRequest(context, listOf(original))).build())
    }
}

/** Overwrites [original] with [copy]'s bytes, keeping a backup so a failed write puts the original back. */
private fun overwrite(context: Context, original: Uri, copy: Uri): Boolean {
    val resolver = context.contentResolver
    val backup = File(context.cacheDir, "replace_backup_${System.currentTimeMillis()}")
    fun restore() {
        try {
            resolver.openOutputStream(original, "wt")?.use { out -> backup.inputStream().use { it.copyTo(out) } }
        } catch (_: Exception) {
        }
    }
    return try {
        val saved = resolver.openInputStream(original)?.use { input -> backup.outputStream().use { input.copyTo(it) } }
        if (saved == null) return false
        val wrote = try {
            resolver.openOutputStream(original, "wt")?.use { out ->
                resolver.openInputStream(copy)?.use { it.copyTo(out) }
            } != null
        } catch (_: Exception) {
            false
        }
        if (!wrote) { restore(); return false }
        resolver.update(
            original,
            ContentValues().apply {
                put(MediaStore.MediaColumns.DATE_MODIFIED, System.currentTimeMillis() / 1000)
            },
            null,
            null,
        )
        resolver.delete(copy, null, null)
        true
    } catch (_: Exception) {
        restore()
        false
    } finally {
        backup.delete()
    }
}

/**
 * Like [rememberOriginalReplacer] for many files with one Android prompt. onDone gets how many originals were replaced,
 * or null if the person cancelled (then the new copies are deleted). A file that could not be written keeps its copy.
 */
@Composable
fun rememberBatchReplacer(): (List<Pair<Uri, Uri>>, (Int?) -> Unit) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pair<List<Pair<Uri, Uri>>, (Int?) -> Unit>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val job = pending
        pending = null
        if (job != null) scope.launch {
            val (pairs, done) = job
            if (result.resultCode != Activity.RESULT_OK) {
                withContext(Dispatchers.IO) { pairs.forEach { context.contentResolver.delete(it.second, null, null) } }
                Toast.makeText(context, "Cancelled. Nothing was changed.", Toast.LENGTH_SHORT).show()
                done(null)
            } else {
                val replaced = withContext(Dispatchers.IO) { pairs.count { overwrite(context, it.first, it.second) } }
                val note = if (replaced < pairs.size) ", the rest were kept as copies" else ""
                Toast.makeText(context, "Replaced $replaced of ${pairs.size} originals$note", Toast.LENGTH_LONG).show()
                done(replaced)
            }
        }
    }
    return { pairs, done ->
        pending = pairs to done
        launcher.launch(IntentSenderRequest.Builder(FileOps.writeRequest(context, pairs.map { it.first })).build())
    }
}

/**
 * The bottom sheet every tool uses to export. [replaceUnavailable] is the reason Replace cannot be used (null when it can).
 * [extra] adds tool-specific options (format, quality) under the two choices.
 */
@Composable
fun SaveModeSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    replaceUnavailable: String?,
    extra: @Composable ColumnScope.(SaveMode) -> Unit = {},
    onConfirm: (SaveMode) -> Unit,
) {
    if (!visible) return
    var mode by remember { mutableStateOf(SaveMode.COPY) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().clickable { onDismiss() }) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .clickable(enabled = false) { }
                    .navigationBarsPadding().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Export", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OptionButton(
                        selected = mode == SaveMode.COPY,
                        onClick = { mode = SaveMode.COPY },
                        text = "Save as copy",
                        modifier = Modifier.weight(1f),
                    )
                    OptionButton(
                        selected = mode == SaveMode.REPLACE,
                        onClick = { if (replaceUnavailable == null) mode = SaveMode.REPLACE },
                        text = "Replace original",
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    when {
                        mode == SaveMode.REPLACE -> "The original file is overwritten with the edited version. This cannot be undone."
                        replaceUnavailable != null -> "Replace is not available here: $replaceUnavailable"
                        else -> "Saved as a new file. Your original is not changed."
                    },
                    fontSize = 12.sp,
                    color = if (mode == SaveMode.REPLACE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                extra(mode)
                GradientButton(
                    if (mode == SaveMode.REPLACE) "Replace original" else "Save a copy",
                    { onConfirm(mode) }, Modifier.fillMaxWidth(), icon = if (mode == SaveMode.REPLACE) Icons.Outlined.SwapHoriz else Icons.Outlined.ContentCopy
                )
            }
        }
    }
}