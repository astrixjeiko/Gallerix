package com.astrix.gallerix.ui.background

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.Checkerboard
import com.astrix.gallerix.ui.components.ColorMath
import com.astrix.gallerix.ui.components.ColorSelector
import com.astrix.gallerix.ui.components.SaveImageDialog
import com.astrix.gallerix.ui.components.TRANSPARENT_ARGB
import com.astrix.gallerix.ui.editor.BitmapOps
import com.astrix.gallerix.ui.editor.ImageFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tools > Remove background.
 * Finds the subject of the photo chosen in the picker, shows it on a transparent background or a color
 * you pick, and saves the result as a new copy. The photo comes from [MediaViewModel.editorItem].
 */
@Composable
fun BackgroundRemoverScreen(
    vm: MediaViewModel,
    onClose: () -> Unit,
    defaultFormat: ImageFormat = ImageFormat.JPEG,
    defaultQuality: Int = 92
) {
    val item = vm.editorItem
    if (item == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var cutout by remember { mutableStateOf<Bitmap?>(null) }          // the subject, background transparent
    var bgColor by remember { mutableIntStateOf(TRANSPARENT_ARGB) }   // what goes behind it
    var notice by remember { mutableStateOf<String?>(null) }
    var showSave by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(item.uri) {
        val source = BitmapOps.load(context, item.uri)
        if (source == null) {
            Toast.makeText(context, "Could not open this photo", Toast.LENGTH_LONG).show()
            onClose()
            return@LaunchedEffect
        }
        try {
            cutout = BackgroundRemover.cutout(source) {
                notice = "Getting the cutout model ready. This only happens the first time, please wait..."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: BackgroundRemover.RemovalException) {
            val message = when (e.reason) {
                BackgroundRemover.Reason.NO_SUBJECT -> "No subject found in this photo"
                BackgroundRemover.Reason.MODEL_UNAVAILABLE ->
                    "Background removal is not available right now. Check your internet and Google Play services, then try again."
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            onClose()
        } catch (e: OutOfMemoryError) {
            Toast.makeText(context, "Not enough memory for this photo", Toast.LENGTH_LONG).show()
            onClose()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onClose) { Text("Cancel") }
            Spacer(Modifier.weight(1f))
            Button(onClick = { showSave = true }, enabled = cutout != null && !saving) { Text("Save") }
        }

        // Preview: the subject over a checkerboard (transparent) or the chosen color
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val cut = cutout
            if (cut != null) {
                val picture = remember(cut) { cut.asImageBitmap() }
                Box(Modifier.aspectRatio(cut.width.toFloat() / cut.height).clipToBounds()) {
                    if (ColorMath.alphaOf(bgColor) == 0) {
                        Checkerboard(Modifier.fillMaxSize())
                    } else {
                        Box(Modifier.fillMaxSize().background(Color(bgColor)))
                    }
                    Image(
                        bitmap = picture,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            if (cut == null || saving) CircularProgressIndicator()
        }

        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .heightIn(max = 380.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (cutout == null) {
                Text(notice ?: "Finding the subject...", style = MaterialTheme.typography.bodySmall)
            } else {
                Text("Background", style = MaterialTheme.typography.labelLarge)
                ColorSelector(
                    color = bgColor,
                    onColorChange = { bgColor = it },
                    allowTransparent = true
                )
                if (ColorMath.alphaOf(bgColor) == 0) {
                    Text(
                        "Transparent is kept in PNG and WEBP. JPG fills it with white.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }

    val subject = cutout
    if (showSave && subject != null) {
        SaveImageDialog(
            defaultFormat = defaultFormat,
            defaultQuality = defaultQuality,
            hasTransparency = ColorMath.alphaOf(bgColor) == 0,
            onDismiss = { showSave = false },
            onSave = { format, quality ->
                showSave = false
                val color = bgColor
                scope.launch {
                    saving = true
                    val uri = try {
                        val result = withContext(Dispatchers.Default) { BackgroundRemover.composite(subject, color) }
                        BitmapOps.save(context, result, format, quality)
                    } catch (e: OutOfMemoryError) {
                        null
                    }
                    saving = false
                    if (uri != null) {
                        Toast.makeText(context, "Saved to Pictures/Gallerix", Toast.LENGTH_SHORT).show()
                        vm.refresh()
                        onClose()
                    } else {
                        Toast.makeText(context, "Could not save", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}
