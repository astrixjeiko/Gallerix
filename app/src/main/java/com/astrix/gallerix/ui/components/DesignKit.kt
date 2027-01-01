package com.astrix.gallerix.ui.components

import android.annotation.SuppressLint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.ui.theme.Danger
import com.astrix.gallerix.ui.theme.PillCyan
import com.astrix.gallerix.ui.theme.gallerix
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/** Empty space left at the bottom of scrolling screens so the floating dock never covers content. */
val TabBarClearance = 120.dp

/** "1,248 items" / "1 item" */
fun itemsLabel(n: Int): String =
    "${NumberFormat.getInstance().format(n)} ${if (n == 1) "item" else "items"}"

/** 74_000 ms -> "1:14" */
fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

// ---------------------------------------------------------------- header

/** The top of every main screen: the big title on the left, round buttons on the right. */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp)
            .heightIn(min = 38.dp),   // as tall as the round button, so every tab's header lines up
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.sp,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        action()
    }
}

/** Round raised button. badge > 0 shows a red counter on its corner. */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Int = 0,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    Box(modifier) {
        Box(
            Modifier
                .size(38.dp)
                .neuRaised(999.dp, NeuDepth.Button)
                .clip(CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, description, tint = tint, modifier = Modifier.size(18.dp))
        }
        if (badge > 0) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                    .background(Danger, CircleShape)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("$badge", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** A small round radio dot: sunken when empty, a bright dot when chosen. */
@Composable
fun NeuRadio(selected: Boolean, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    val x = MaterialTheme.gallerix
    Box(modifier.size(size).neuInset(999.dp), contentAlignment = Alignment.Center) {
        if (selected) {
            Box(Modifier.size(size * 0.4f).background(x.accent, CircleShape))
        }
    }
}

/**
 * "Today ................ (o)" above a group of photos.
 * first = true for the section right under the header, which sits closer to it.
 * onSelect adds a round button that selects the whole section; selected shows it ticked.
 * (count is kept so older callers still compile; the new design does not show it.)
 */
@Composable
fun DateLabel(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
    first: Boolean = false,
    selected: Boolean = false,
    onSelect: (() -> Unit)? = null
) {
    val x = MaterialTheme.gallerix
    Row(
        modifier.fillMaxWidth().padding(
            start = 2.dp, end = 2.dp,
            top = if (first) 3.dp else 14.dp,
            bottom = 8.dp
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (onSelect != null) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onSelect),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Box(
                        Modifier.size(18.dp).neuRaised(999.dp, NeuDepth.Button).padding(2.dp)
                            .background(x.accent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Check, "Unselect all in $label", tint = x.onAccent, modifier = Modifier.size(11.dp))
                    }
                } else {
                    Box(Modifier.size(18.dp).neuInset(999.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(6.dp).background(x.textTertiary, CircleShape))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- the dock (tab bar)

/** accent is kept so older callers compile; the monochrome design does not use it. */
class TabSpec(val label: String, val icon: ImageVector, val accent: Color = Color.Unspecified)

private val DockHeight = 68.dp

/**
 * The raised dock at the bottom. The active tab sits in a sunken pill that glides to the tab you pick.
 * Made for up to 5 tabs.
 */
@Composable
fun FloatingTabBar(
    tabs: List<TabSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val x = MaterialTheme.gallerix
    val haptic = LocalHapticFeedback.current
    val count = tabs.size
    val selected = selectedIndex.coerceIn(0, count - 1)
    val pos = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected) {
        pos.animateTo(selected.toFloat(), spring(dampingRatio = 0.78f, stiffness = 380f))
    }

    Box(modifier.fillMaxWidth().height(DockHeight)) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .neuRaised(34.dp, NeuDepth.Dock)
                .padding(horizontal = 8.dp)
        ) {
            val slotPx = constraints.maxWidth.toFloat() / count
            val slotDp = maxWidth / count
            // the sunken pill under the active tab
            Box(
                Modifier
                    .offset { IntOffset((slotPx * pos.value).roundToInt(), 0) }
                    .width(slotDp)
                    .fillMaxHeight()
                    .padding(horizontal = 2.dp, vertical = 8.dp)
                    .neuInset(26.dp)
            )
            Row(Modifier.fillMaxSize()) {
                tabs.forEachIndexed { index, tab ->
                    val active = index == selected
                    val tint by animateColorAsState(if (active) x.accent else x.textTertiary, label = "tabTint")
                    val source = remember { MutableInteractionSource() }
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(interactionSource = source, indication = null) {
                                // the tab you are on still reports a tap: inside an album,
                                // tapping Albums goes back to the start of that tab
                                if (!active) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(index)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(tab.icon, tab.label, tint = tint, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            tab.label, color = tint, fontSize = 10.sp, lineHeight = 12.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- cards and settings pieces

@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    padding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    val radius = remember(shape, density) {
        val px = (shape as? CornerBasedShape)?.topStart?.toPx(Size(1000f, 1000f), density) ?: (24f * density.density)
        (px / density.density).dp
    }
    Column(
        modifier.fillMaxWidth().neuRaised(radius, NeuDepth.Card).padding(padding),
        content = content
    )
}

/** A small uppercase title, then the settings on a raised card (card = false: no card, the content stands alone). */
@Composable
fun SettingsGroup(title: String, card: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            title.uppercase(),
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            color = MaterialTheme.gallerix.textTertiary,
            modifier = Modifier.padding(start = 6.dp, bottom = 10.dp)
        )
        if (card) SoftCard(content = content) else Column(content = content)
    }
}

@Composable
fun SettingLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, modifier = modifier)
}

@Composable
fun SettingHint(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

@Composable
fun SettingDivider() {
    HorizontalDivider(
        color = MaterialTheme.gallerix.border,
        modifier = Modifier.padding(vertical = 10.dp)
    )
}

/**
 * The switch: a sunken track with a round raised knob. The knob glides across (a soft spring with no bounce)
 * and the track fills with a little of the accent colour as it turns on.
 */
@SuppressLint("UseOfNonLambdaOffsetOverload")
@Composable
fun NeuSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val x = MaterialTheme.gallerix
    val pos by animateFloatAsState(
        if (checked) 1f else 0f,
        spring(dampingRatio = 0.9f, stiffness = 260f),
        label = "switch"
    )
    val knob by animateColorAsState(if (checked) x.accent else x.textTertiary, tween(300), label = "switchKnob")
    Box(
        modifier
            .size(width = 54.dp, height = 30.dp)
            .neuInset(15.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onChange(!checked) }
    ) {
        // the track warms up behind the knob, from the left edge to the knob
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(3.dp)
                .width(24.dp + 24.dp * pos)
                .height(24.dp)
                .background(x.accent.copy(alpha = 0.16f * pos), CircleShape)
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset(x = 3.dp + 24.dp * pos)
                .size(24.dp)
                .neuRaised(999.dp, NeuDepth.Button)
                .padding(3.dp)
                .background(knob, CircleShape)
        )
    }
}

@Composable
fun SettingToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            SettingLabel(title)
            if (subtitle != null) SettingHint(subtitle, Modifier.padding(top = 2.dp))
        }
        NeuSwitch(checked, onChange)
    }
}

/**
 * System / Light / Dark style switcher: a sunken track, and a raised capsule that slides under the chosen option.
 * options = value to label.
 */
@Composable
fun SegmentedControl(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    icons: Map<String, SegmentIcon> = emptyMap()   // drawn left of the word, by option value
) {
    val x = MaterialTheme.gallerix
    val density = LocalDensity.current
    val count = options.size.coerceAtLeast(1)
    val index = options.indexOfFirst { it.first == selected }
    val pos = remember { Animatable(index.coerceAtLeast(0).toFloat()) }
    LaunchedEffect(index) {
        if (index >= 0) pos.animateTo(index.toFloat(), spring(dampingRatio = 0.85f, stiffness = 340f))
    }
    var rowHeightPx by remember { mutableIntStateOf(0) }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .neuInset(999.dp)
            .padding(4.dp)
    ) {
        val gap = 4.dp
        val slot = (maxWidth - gap * (count - 1)) / count
        // the raised capsule: one slot wide, it slides to the chosen option
        if (index >= 0 && rowHeightPx > 0) {
            Box(
                Modifier
                    .offset { IntOffset(((slot + gap).toPx() * pos.value).roundToInt(), 0) }
                    .width(slot)
                    .height(with(density) { rowHeightPx.toDp() })
                    .neuRaised(999.dp, NeuDepth.Button)
            )
        }
        Row(
            Modifier.fillMaxWidth().onSizeChanged { rowHeightPx = it.height },
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            options.forEachIndexed { i, (value, label) ->
                val tint by animateColorAsState(
                    if (i == index) x.accent else x.textTertiary, tween(250), label = "segTint"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(value) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val icon = icons[value]
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (icon != null) {
                            // the chosen one fills in, takes its colour and grows a little
                            val on = i == index
                            val colour by animateColorAsState(
                                if (on) icon.colour else x.textTertiary, tween(250), label = "segIcon"
                            )
                            val scale by animateFloatAsState(
                                if (on) 1.15f else 1f, spring(dampingRatio = 0.6f), label = "segIconSize"
                            )
                            Icon(
                                if (on) icon.active else icon.idle, null,
                                Modifier.size(16.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                                tint = colour
                            )
                        }
                        Text(label, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = tint)
                    }
                }
            }
        }
    }
}

/** The picture beside one choice of a [SegmentedControl]: [idle] when not chosen, [active] and coloured when it is. */
class SegmentIcon(val idle: ImageVector, val active: ImageVector, val colour: Color)

/**
 * A sunken capsule with [count] equal slots and a raised capsule that slides under the chosen one. [content] draws
 * what is inside a slot (an icon, a number). Give it a width (Modifier.width / weight), the slots share it equally.
 * [selectedIndex] -1 shows no capsule.
 */
@Composable
fun SlidingPicker(
    count: Int,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    slotHeight: Dp = 36.dp,
    content: @Composable BoxScope.(index: Int, active: Boolean) -> Unit
) {
    val pos = remember { Animatable(selectedIndex.coerceAtLeast(0).toFloat()) }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex >= 0) pos.animateTo(selectedIndex.toFloat(), spring(dampingRatio = 0.85f, stiffness = 340f))
    }
    BoxWithConstraints(modifier.neuInset(999.dp).padding(4.dp)) {
        val n = count.coerceAtLeast(1)
        val gap = 4.dp
        val slot = (maxWidth - gap * (n - 1)) / n
        if (selectedIndex >= 0) {
            Box(
                Modifier
                    .offset { IntOffset(((slot + gap).toPx() * pos.value).roundToInt(), 0) }
                    .width(slot)
                    .height(slotHeight)
                    .neuRaised(999.dp, NeuDepth.Button)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            repeat(n) { i ->
                Box(
                    Modifier
                        .width(slot)
                        .height(slotHeight)
                        .clip(CircleShape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) { content(i, i == selectedIndex) }
            }
        }
    }
}

/** A round radio button: a sunken ring, and a raised accent dot that grows in when chosen. */
@Composable
fun NeuRadio(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val x = MaterialTheme.gallerix
    val dot by animateFloatAsState(
        if (selected) 1f else 0f, spring(dampingRatio = 0.75f, stiffness = 380f), label = "radioDot"
    )
    Box(
        modifier
            .size(26.dp)
            .neuInset(999.dp)
            .clip(CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (dot > 0.01f) {
            Box(
                Modifier
                    .size(14.dp * dot)
                    .neuRaised(999.dp, NeuDepth.Button)
                    .padding(2.dp)
                    .background(x.accent, CircleShape)
            )
        }
    }
}

/**
 * A short row of choices in a sunken capsule (2 to 5 short options). A raised capsule slides, and stretches or
 * shrinks to fit, under the chosen one. When nothing is chosen the capsule is not shown.
 */
@Composable
fun ChoiceRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val x = MaterialTheme.gallerix
    val density = LocalDensity.current
    val index = options.indexOfFirst { it.first == selected }
    // where each option sits in the row (measured), so the capsule knows where to go
    val starts = remember { mutableStateMapOf<Int, Float>() }
    val widths = remember { mutableStateMapOf<Int, Float>() }
    var rowHeightPx by remember { mutableIntStateOf(0) }
    val capsuleX = remember { Animatable(0f) }
    val capsuleW = remember { Animatable(0f) }
    var placed by remember { mutableStateOf(false) }
    val targetX = starts[index]
    val targetW = widths[index]
    LaunchedEffect(index, targetX, targetW) {
        if (index < 0 || targetX == null || targetW == null) {
            placed = false
            return@LaunchedEffect
        }
        if (!placed) {
            // the first time there is nothing to slide from
            capsuleX.snapTo(targetX)
            capsuleW.snapTo(targetW)
            placed = true
        } else {
            launch { capsuleX.animateTo(targetX, spring(dampingRatio = 0.85f, stiffness = 340f)) }
            launch { capsuleW.animateTo(targetW, spring(dampingRatio = 0.85f, stiffness = 340f)) }
        }
    }
    Box(
        modifier
            .padding(top = 8.dp)
            .neuInset(999.dp)
            .padding(3.dp)
    ) {
        if (placed && index >= 0 && rowHeightPx > 0) {
            Box(
                Modifier
                    .offset { IntOffset(capsuleX.value.roundToInt(), 0) }
                    .width(with(density) { capsuleW.value.toDp() })
                    .height(with(density) { rowHeightPx.toDp() })
                    .neuRaised(999.dp, NeuDepth.Button)
            )
        }
        Row(
            Modifier.onSizeChanged { rowHeightPx = it.height },
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            options.forEachIndexed { i, (value, label) ->
                val tint by animateColorAsState(
                    if (i == index) x.accent else x.textTertiary, tween(250), label = "choiceTint"
                )
                Box(
                    Modifier
                        .defaultMinSize(minWidth = 34.dp)
                        .onGloballyPositioned { c ->
                            starts[i] = c.positionInParent().x
                            widths[i] = c.size.width.toFloat()
                        }
                        .clip(CircleShape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(value) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = tint)
                }
            }
        }
    }
}

/** The main button ("Save", "Export"): a raised capsule with bold text. */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    Box(
        modifier
            .graphicsLayer {
                alpha = if (enabled) 1f else 0.45f
                // fades each shadow on its own, so the bevel is not cut at the button's edge
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
            }
            .neuRaised(999.dp, NeuDepth.Button)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        ButtonLabel(text, icon, MaterialTheme.gallerix.accent, FontWeight.Bold)
    }
}

@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Box(
        modifier
            .neuRaised(999.dp, NeuDepth.Button)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        ButtonLabel(text, icon, androidx.compose.material3.LocalContentColor.current, FontWeight.SemiBold)
    }
}

/** The words on a pill button, with its icon to the left when it has one. */
@Composable
private fun ButtonLabel(text: String, icon: ImageVector?, color: Color, weight: FontWeight) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // the words say what it does, so the icon needs no description
        if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = color)
        Text(
            text, color = color, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = weight,
            textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false)
        )
    }
}

/** A small sunken square with an icon in it: the icon plate on tool cards and cards like the lock screen. */
@Composable
fun NeuIconWell(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 52.dp, tint: Color = MaterialTheme.gallerix.accent) {
    Box(modifier.size(size).neuInset(size * 0.32f), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.46f))
    }
}

/** A small label chip ("Images", "GIF"): sunken, with an optional icon. */
@Composable
fun NeuChip(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val x = MaterialTheme.gallerix
    Row(
        modifier.neuInset(999.dp).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) Icon(icon, null, tint = x.textTertiary, modifier = Modifier.size(12.dp))
        Text(text, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Big raised card with an icon plate, a title and a line of text. Used by the lock screen. */
@Composable
fun EmblemCard(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    accent: Color = PillCyan,
    content: @Composable ColumnScope.() -> Unit
) {
    SoftCard(
        modifier,
        shape = RoundedCornerShape(30.dp),
        padding = PaddingValues(horizontal = 20.dp, vertical = 28.dp)
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            NeuIconWell(icon, size = 72.dp)
            Spacer(Modifier.height(16.dp))
            Text(title, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (subtitle != null) {
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            content()
        }
    }
}

// ---------------------------------------------------------------- the hidden Vault bar

/**
 * The way into the Vault. It looks like a plain bevelled bar at the bottom of Settings, nothing more.
 * Really it is a slider: put a finger on it and slide from left to right, and the Vault opens.
 * Let go early and the knob springs back. With [onSecret] = null it is only decoration.
 * (The name BrandFooter is kept so Settings does not need a new import.)
 */
@Composable
fun BrandFooter(modifier: Modifier = Modifier, onSecret: (() -> Unit)? = null) {
    val x = MaterialTheme.gallerix
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val latestSecret by rememberUpdatedState(onSecret)
    val progress = remember { Animatable(0f) }          // 0 = left end, 1 = right end
    val knobWidth = 54.dp
    val barWidth = 176.dp

    Box(
        modifier.fillMaxWidth().height(44.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .width(barWidth)
                .height(44.dp)
                .then(
                    if (onSecret == null) Modifier else Modifier.pointerInput(Unit) {
                        var done = false
                        detectHorizontalDragGestures(
                            onDragStart = { done = false },
                            onHorizontalDrag = { change, delta ->
                                change.consume()
                                val travel = (size.width - knobWidth.toPx()).coerceAtLeast(1f)
                                val next = (progress.value + delta / travel).coerceIn(0f, 1f)
                                scope.launch { progress.snapTo(next) }
                                if (!done && next >= 0.97f) {
                                    done = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    latestSecret?.invoke()
                                    // spring back quietly once the Vault is covering this screen
                                    scope.launch {
                                        delay(700.milliseconds)
                                        progress.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 300f))
                                    }
                                }
                            },
                            onDragEnd = { if (!done) scope.launch { progress.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = 420f)) } },
                            onDragCancel = { if (!done) scope.launch { progress.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = 420f)) } }
                        )
                    }
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            // the bar: a plain raised, bevelled strip
            Box(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height(14.dp)
                    .neuRaised(999.dp, NeuDepth.Button)
            )
            // the knob: the same material, only a little brighter once it moves
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(((barWidth - knobWidth).toPx() * progress.value).roundToInt(), 0) }
                    .width(knobWidth)
                    .height(14.dp)
                    .neuRaised(999.dp, NeuDepth.Button)
                    .padding(2.dp)
                    .background(
                        lerp(Color.Transparent, x.accent.copy(alpha = 0.22f), progress.value),
                        CircleShape
                    )
            )
        }
    }
}

// ---------------------------------------------------------------- slider

/**
 * A smooth 0 to 1 slider: a sunken groove, a bright filled part and a round raised knob.
 * The handle is drawn from `value`, so it always moves with it.
 * onValueChangeFinished is called when the finger lifts (or after a tap), a good moment to save.
 */
@Composable
fun SoftSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: () -> Unit = {}
) {
    val x = MaterialTheme.gallerix
    val latestChange by rememberUpdatedState(onValueChange)
    val latestFinished by rememberUpdatedState(onValueChangeFinished)
    val v = value.coerceIn(0f, 1f)
    val pad = 14.dp
    val knob = 26.dp
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val p = 14.dp.toPx()
                detectTapGestures { pos ->
                    latestChange(((pos.x - p) / (size.width - 2 * p)).coerceIn(0f, 1f))
                    latestFinished()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val p = 14.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { pos -> latestChange(((pos.x - p) / (size.width - 2 * p)).coerceIn(0f, 1f)) },
                    onDragEnd = { latestFinished() },
                    onDragCancel = { latestFinished() },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        latestChange(((change.position.x - p) / (size.width - 2 * p)).coerceIn(0f, 1f))
                    }
                )
            }
    ) {
        val usable = maxWidth - pad * 2
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = pad)
                .fillMaxWidth()
                .height(8.dp)
                .neuInset(999.dp)
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = pad)
                .width(usable * v)
                .height(8.dp)
                .background(x.accent.copy(alpha = 0.85f), CircleShape)
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset(x = pad + usable * v - knob / 2)
                .size(knob)
                .neuRaised(999.dp, NeuDepth.Button)
                .padding(7.dp)
                .background(x.accent, CircleShape)
        )
    }
}