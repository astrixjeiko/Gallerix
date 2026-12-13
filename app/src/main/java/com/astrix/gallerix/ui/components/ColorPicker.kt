package com.astrix.gallerix.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.astrix.gallerix.ui.theme.gallerix
import kotlin.math.ceil

/*
 * Gallerix color picker.
 *
 * Colors are plain ARGB Ints everywhere (0xAARRGGBB). Alpha 0 means "transparent",
 * the same convention the collage maker already uses for its background.
 *
 * Three pieces, from small to big:
 *   ColorPicker        the full-spectrum picker (square + hue bar + hex field)
 *   ColorSelector      a row of swatches that opens a ColorPicker, the one to drop into screens
 *   ColorPickerDialog  a ColorSelector inside a dialog with OK / Cancel
 */

private const val WHITE = -1 // 0xFFFFFFFF

/** Colors shown in the swatch row. */
val DefaultColorSwatches: List<Int> = listOf(
    0xFFFFFFFFL, 0xFF000000L, 0xFF9CA3AFL, 0xFFF43F5EL, 0xFFFB923CL, 0xFFFACC15L,
    0xFF22C55EL, 0xFF14B8A6L, 0xFF0FB5FFL, 0xFF3B82F6L, 0xFFA846F7L, 0xFFEC4899L
).map { it.toInt() }

private val HueColors = listOf(
    Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00), Color(0xFF00FFFF),
    Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000)
)

/** The grey-and-white squares that mean "see-through". */
@Composable
fun Checkerboard(modifier: Modifier = Modifier, cell: Dp = 8.dp) {
    Canvas(modifier.clipToBounds()) {
        val c = cell.toPx()
        drawRect(Color(0xFFFFFFFF))
        val dark = Color(0xFFD0D0D0)
        val cols = ceil(size.width / c).toInt()
        val rows = ceil(size.height / c).toInt()
        for (y in 0 until rows) {
            for (x in 0 until cols) {
                if ((x + y) % 2 == 1) drawRect(dark, Offset(x * c, y * c), Size(c, c))
            }
        }
    }
}

/**
 * Swatches plus a "custom" button that opens the full picker below them.
 *
 * @param allowTransparent adds a "transparent" swatch (color alpha 0)
 * @param allowAlpha lets the full picker also set how see-through the color is
 * @param startExpanded opens the full picker straight away
 */
@Composable
fun ColorSelector(
    color: Int,
    onColorChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    allowTransparent: Boolean = false,
    allowAlpha: Boolean = false,
    swatches: List<Int> = DefaultColorSwatches,
    startExpanded: Boolean = false
) {
    var expanded by remember { mutableStateOf(startExpanded) }
    val isTransparent = ColorMath.alphaOf(color) == 0

    // The picker cannot show "transparent", so it shows the last real color instead
    var lastOpaque by remember { mutableIntStateOf(if (isTransparent) WHITE else color) }
    LaunchedEffect(color) { if (!isTransparent) lastOpaque = color }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (allowTransparent) {
                ColorDot(TRANSPARENT_ARGB, selected = isTransparent) { onColorChange(TRANSPARENT_ARGB) }
            }
            swatches.forEach { swatch ->
                ColorDot(swatch, selected = !isTransparent && swatch == color) { onColorChange(swatch) }
            }
            CustomColorDot(selected = expanded || (!isTransparent && color !in swatches)) {
                expanded = !expanded
            }
        }
        AnimatedVisibility(expanded) {
            ColorPicker(
                color = if (isTransparent) lastOpaque else color,
                onColorChange = onColorChange,
                allowAlpha = allowAlpha
            )
        }
    }
}

/** A color picker in a dialog. Calls [onConfirm] with the chosen ARGB color when OK is pressed. */
@Composable
fun ColorPickerDialog(
    title: String,
    initial: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
    allowTransparent: Boolean = false,
    allowAlpha: Boolean = false
) {
    var color by remember { mutableIntStateOf(initial) }
    NeuAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ColorSelector(
                    color = color,
                    onColorChange = { color = it },
                    allowTransparent = allowTransparent,
                    allowAlpha = allowAlpha,
                    startExpanded = true
                )
            }
        },
        confirmButton = { DialogButton(onClick = { onConfirm(color) }) { Text("OK") } },
        dismissButton = { DialogTextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * The full picker: a square for saturation and brightness, a bar for the hue,
 * an optional bar for see-through, and a field where you can type a hex code.
 * Every color of the screen can be reached.
 */
@Composable
fun ColorPicker(
    color: Int,
    onColorChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    allowAlpha: Boolean = false
) {
    // Hue, saturation and brightness are kept here, not read back from the ARGB color.
    // Otherwise the hue would jump to red every time you drag the square into black or grey.
    val start = remember { ColorMath.argbToHsv(color) }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var sat by remember { mutableFloatStateOf(start[1]) }
    var value by remember { mutableFloatStateOf(start[2]) }
    var alpha by remember {
        mutableIntStateOf(if (allowAlpha && ColorMath.alphaOf(color) != 0) ColorMath.alphaOf(color) else 255)
    }
    var lastEmitted by remember { mutableIntStateOf(color) }
    val latestOnChange by rememberUpdatedState(onColorChange)

    fun currentColor(): Int = ColorMath.hsvToArgb(hue, sat, value, if (allowAlpha) alpha else 255)

    fun emit() {
        val c = currentColor()
        lastEmitted = c
        latestOnChange(c)
    }

    fun adopt(argb: Int) {
        val hsv = ColorMath.argbToHsv(argb)
        if (hsv[1] > 0f && hsv[2] > 0f) hue = hsv[0] // grey and black keep the old hue
        sat = hsv[1]
        value = hsv[2]
        if (allowAlpha) alpha = ColorMath.alphaOf(argb)
    }

    // A swatch was tapped somewhere else: follow it
    LaunchedEffect(color) {
        if (color != lastEmitted) {
            adopt(color)
            lastEmitted = color
        }
    }

    val shown = currentColor()
    val opaqueShown = Color(ColorMath.hsvToArgb(hue, sat, value))
    val hueOnly = Color(ColorMath.hsvToArgb(hue, 1f, 1f))

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {

        // Saturation (left to right) and brightness (bottom to top)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(178.dp)
                .neuInset(18.dp)
                .padding(4.dp)
                .clip(RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    detectTapGestures { p ->
                        sat = (p.x / size.width).coerceIn(0f, 1f)
                        value = 1f - (p.y / size.height).coerceIn(0f, 1f)
                        emit()
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { p ->
                            sat = (p.x / size.width).coerceIn(0f, 1f)
                            value = 1f - (p.y / size.height).coerceIn(0f, 1f)
                            emit()
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            sat = (change.position.x / size.width).coerceIn(0f, 1f)
                            value = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                            emit()
                        }
                    )
                }
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, hueOnly)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val center = Offset(sat * size.width, (1f - value) * size.height)
            drawCircle(opaqueShown, 10.dp.toPx(), center)
            drawCircle(Color.White, 11.dp.toPx(), center, style = Stroke(3.dp.toPx()))
            drawCircle(Color(0x66000000), 13.dp.toPx(), center, style = Stroke(1.dp.toPx()))
        }

        // Hue
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(38.dp)
                .neuInset(999.dp)
                .padding(4.dp)
                .clip(CircleShape)
                .pointerInput(Unit) {
                    val pad = 15.dp.toPx()
                    detectTapGestures { p ->
                        hue = ((p.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f) * 360f
                        emit()
                    }
                }
                .pointerInput(Unit) {
                    val pad = 15.dp.toPx()
                    detectDragGestures(
                        onDragStart = { p ->
                            hue = ((p.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f) * 360f
                            emit()
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            hue = ((change.position.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f) * 360f
                            emit()
                        }
                    )
                }
        ) {
            val pad = 15.dp.toPx()
            drawRect(Brush.horizontalGradient(HueColors, startX = pad, endX = size.width - pad))
            val x = pad + (size.width - 2 * pad) * (hue / 360f)
            val c = Offset(x, size.height / 2f)
            drawCircle(hueOnly, 10.dp.toPx(), c)
            drawCircle(Color.White, 11.dp.toPx(), c, style = Stroke(3.dp.toPx()))
        }

        // See-through (only when asked for)
        if (allowAlpha) {
            Box(Modifier.fillMaxWidth().height(38.dp).neuInset(999.dp).padding(4.dp).clip(CircleShape)) {
                Checkerboard(Modifier.fillMaxSize(), 6.dp)
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            val pad = 15.dp.toPx()
                            detectTapGestures { p ->
                                alpha = (((p.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f) * 255f).toInt()
                                emit()
                            }
                        }
                        .pointerInput(Unit) {
                            val pad = 15.dp.toPx()
                            detectDragGestures(
                                onDragStart = { p ->
                                    alpha = (((p.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f) * 255f).toInt()
                                    emit()
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    alpha = (((change.position.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f) * 255f).toInt()
                                    emit()
                                }
                            )
                        }
                ) {
                    val pad = 15.dp.toPx()
                    drawRect(
                        Brush.horizontalGradient(
                            listOf(opaqueShown.copy(alpha = 0f), opaqueShown),
                            startX = pad,
                            endX = size.width - pad
                        )
                    )
                    val x = pad + (size.width - 2 * pad) * (alpha / 255f)
                    val c = Offset(x, size.height / 2f)
                    drawCircle(Color.White, 11.dp.toPx(), c, style = Stroke(3.dp.toPx()))
                }
            }
        }

        // Preview and hex code
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .size(48.dp)
                    .neuRaised(999.dp, NeuDepth.Button)
                    .padding(4.dp)
                    .clip(CircleShape)
            ) {
                if (allowAlpha) Checkerboard(Modifier.fillMaxSize(), 6.dp)
                Box(Modifier.fillMaxSize().background(Color(shown)))
            }
            var hex by remember(color) { mutableStateOf(ColorMath.toHex(color, allowAlpha)) }
            NeuTextField(
                value = hex,
                onValueChange = { typed ->
                    val clean = typed
                        .filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
                        .take(if (allowAlpha) 8 else 6)
                        .uppercase()
                    hex = clean
                    val complete = clean.length == 6 || (allowAlpha && clean.length == 8)
                    val parsed = if (complete) ColorMath.parseHex(clean) else null
                    if (parsed != null) {
                        adopt(parsed)
                        emit()
                    }
                },
                prefix = "#",
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    keyboardType = KeyboardType.Ascii
                ),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** One round swatch. A transparent swatch shows the checkerboard with a red slash. */
/** The frame all swatches share: a raised round button, sunken when chosen, with the color inside a thin ring. */
@Composable
private fun SwatchFrame(selected: Boolean, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val x = MaterialTheme.gallerix
    val ring by animateColorAsState(if (selected) x.accent else x.border, tween(250), label = "swatchRing")
    Box(
        Modifier
            .size(42.dp)
            .then(if (selected) Modifier.neuInset(999.dp) else Modifier.neuRaised(999.dp, NeuDepth.Button))
            .clip(CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .border(if (selected) 2.dp else 1.dp, ring, CircleShape),
            content = content
        )
    }
}

@Composable
private fun ColorDot(argb: Int, selected: Boolean, onClick: () -> Unit) {
    val transparent = ColorMath.alphaOf(argb) == 0
    SwatchFrame(selected, onClick) {
        if (transparent) {
            Checkerboard(Modifier.fillMaxSize(), 6.dp)
            Canvas(Modifier.fillMaxSize()) {
                drawLine(
                    Color(0xFFF43F5E),
                    Offset(size.width * 0.2f, size.height * 0.8f),
                    Offset(size.width * 0.8f, size.height * 0.2f),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        } else {
            Box(Modifier.fillMaxSize().background(Color(argb)))
        }
    }
}

/** The rainbow swatch with a plus: opens or closes the full picker. */
@Composable
private fun CustomColorDot(selected: Boolean, onClick: () -> Unit) {
    SwatchFrame(selected, onClick) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Brush.sweepGradient(HueColors))
        }
        Canvas(Modifier.size(14.dp).align(Alignment.Center)) {
            val s = 2.dp.toPx()
            drawLine(Color.White, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), s, StrokeCap.Round)
            drawLine(Color.White, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), s, StrokeCap.Round)
        }
    }
}