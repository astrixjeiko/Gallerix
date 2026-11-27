package com.astrix.gallerix.ui.collage

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.*
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.editor.BitmapOps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

private val BACKGROUNDS = listOf(
    0xFFFFFFFF.toInt(),   // white
    0xFF000000.toInt(),   // black
    0xFF9E47FF.toInt(),   // purple
    0xFF14B8FF.toInt(),   // cyan
    0xFFFF8AD4.toInt(),   // pink
    0x00000000            // transparent (PNG and WEBP only)
)

@Composable
fun CollageScreen(vm: MediaViewModel, onClose: () -> Unit) {
    val photos = vm.collageItems
    if (photos.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val context = LocalContext.current
    val templates = remember(photos) { CollageTemplates.forCount(photos.size) }
    if (templates.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    var ratio by remember { mutableStateOf(CollageRatio.SQUARE) }
    var templateIndex by remember { mutableIntStateOf(0) }
    var spacing by remember { mutableFloatStateOf(0.3f) }
    var corner by remember { mutableFloatStateOf(0.2f) }
    var background by remember { mutableIntStateOf(BACKGROUNDS[0]) }
    var loaded by remember { mutableStateOf<List<Bitmap?>>(emptyList()) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }

    // Small versions of the photos, loaded once, for the preview
    LaunchedEffect(photos) {
        loaded = coroutineScope {
            photos.map { item ->
                async(Dispatchers.IO) { BitmapOps.load(context, item.uri, 1024) }
            }.awaitAll()
        }
    }

    val template = templates[templateIndex.coerceIn(0, templates.lastIndex)]
    val style = CollageStyle(ratio, template, spacing, corner, background)

    // Redraw the preview whenever anything changes (an older redraw is cancelled)
    LaunchedEffect(style, loaded) {
        if (loaded.isEmpty()) return@LaunchedEffect
        val (pw, ph) = CollageRenderer.outputSize(style.ratio, 1000)
        preview = withContext(Dispatchers.Default) {
            CollageRenderer.render(pw, ph, style, loaded, emptyList())
        }
    }

    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding().navigationBarsPadding()
    ) {
        // Top bar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onClose) { Text("Cancel") }
            Text(
                "Collage",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp)
            )
            Spacer(Modifier.weight(1f))
            Button(onClick = {}, enabled = false) { Text("Save") }   // step 4
        }

        // Preview
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp = preview
            if (bmp == null) {
                CircularProgressIndicator()
            } else {
                Image(
                    bitmap = remember(bmp) { bmp.asImageBitmap() },
                    contentDescription = "Collage preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .aspectRatio(ratio.aspect)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
            }
        }

        // Controls
        Column(
            Modifier.fillMaxWidth().heightIn(max = 300.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CollageRatio.entries.forEach { r ->
                    FilterChip(selected = r == ratio, onClick = { ratio = r }, label = { Text(r.label) })
                }
            }

            if (templates.size > 1) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    templates.forEachIndexed { i, t ->
                        LayoutThumb(t, ratio, selected = t == template) { templateIndex = i }
                    }
                }
            }

            Text("Spacing", style = MaterialTheme.typography.labelLarge)
            Slider(state = rememberSliderState(value = spacing, steps = 0, trackRange = 0f..1f), onValueChange = { spacing = it }, modifier = Modifier, enabled = true, onValueChangeFinished = null, colors = SliderDefaults.colors(), interactionSource = remember { MutableInteractionSource() })

            Text("Corners", style = MaterialTheme.typography.labelLarge)
            Slider(state = rememberSliderState(value = corner, steps = 0, trackRange = 0f..1f), onValueChange = { corner = it }, modifier = Modifier, enabled = true, onValueChangeFinished = null, colors = SliderDefaults.colors(), interactionSource = remember { MutableInteractionSource() })

            Text("Background", style = MaterialTheme.typography.labelLarge)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BACKGROUNDS.forEach { color ->
                    Swatch(color, selected = color == background) { background = color }
                }
            }
            if (Color(background).alpha == 0f) {
                Text(
                    "Transparent is kept in PNG and WEBP. JPG fills it with white.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** A tiny drawing of a layout, in the shape of the chosen ratio. */
@Composable
private fun LayoutThumb(
    template: CollageTemplate,
    ratio: CollageRatio,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cellColor = MaterialTheme.colorScheme.onSurfaceVariant
    val border = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    Canvas(
        Modifier
            .height(52.dp)
            .aspectRatio(ratio.aspect)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(2.dp, border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        val gap = 3.dp.toPx()
        CollageRenderer.cellRects(template.cells, size.width, size.height, gap).forEach { r ->
            drawRoundRect(
                cellColor,
                Offset(r.left, r.top),
                Size(r.width(), r.height()),
                CornerRadius(2.dp.toPx())
            )
        }
    }
}

@Composable
private fun Swatch(argb: Int, selected: Boolean, onClick: () -> Unit) {
    val transparent = Color(argb).alpha == 0f
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (transparent) MaterialTheme.colorScheme.surfaceVariant else Color(argb))
            .border(
                if (selected) 3.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (transparent) Icon(Icons.Outlined.Block, "Transparent", Modifier.size(18.dp))
    }
}