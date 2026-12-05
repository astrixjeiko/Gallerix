package com.astrix.gallerix.ui.components

import androidx.compose.animation.animateColorAsState
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import kotlin.math.sqrt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.R
import com.astrix.gallerix.ui.theme.BrandGradient
import com.astrix.gallerix.ui.theme.Danger
import com.astrix.gallerix.ui.theme.PillCyan
import com.astrix.gallerix.ui.theme.PillOrchid
import com.astrix.gallerix.ui.theme.PillOcean
import com.astrix.gallerix.ui.theme.PillViolet
import com.astrix.gallerix.ui.theme.gallerix
import java.text.NumberFormat
import kotlin.time.Duration.Companion.milliseconds

/** Empty space left at the bottom of scrolling screens so the floating bars never cover content. */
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

/** The top of every main screen: app icon, big title, and room for one round button. */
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
        Image(
            painterResource(R.drawable.gallerix_logo), contentDescription = null,
            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(10.dp))
        )
        Spacer(Modifier.width(10.dp))
        Text(
            title,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        action()
    }
}

/** Small round button with a thin border. badge > 0 shows a red counter on its corner. */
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
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.gallerix.border, CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, description, tint = tint, modifier = Modifier.size(18.dp))
        }
        if (badge > 0) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 3.dp, y = (-3).dp)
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

/**
 * "Today ......... 8 items (o)" above a group of photos.
 * first = true for the section right under the header, which sits closer to it.
 * onSelect adds a round button that selects the whole section; selected shows it ticked.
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
    Row(
        modifier.fillMaxWidth().padding(
            start = 2.dp, end = 2.dp,
            top = if (first) 3.dp else 14.dp,
            bottom = 8.dp
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            itemsLabel(count), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (onSelect != null) {
            Icon(
                if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (selected) "Unselect all in $label" else "Select all in $label",
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.gallerix.textTertiary,
                modifier = Modifier
                    .padding(start = 6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onSelect)
            )
        }
    }
}

// ---------------------------------------------------------------- floating tab bar

class TabSpec(val label: String, val icon: ImageVector, val accent: Color)

// Sizes of the floating-circle tab bar
private val TabBarTop = 36.dp        // empty room above the bar where the circle floats
private val TabBarHeight = 64.dp
private val TabBarInset = 22.dp      // keeps the cut-out away from the rounded ends of the bar
private val CircleRadius = 25.dp
private val NotchGap = 5.dp          // see-through ring between the circle and the bar
private val NotchFillet = 9.dp       // rounding of the bar where it meets the cut-out
private val IconRestY = 24.dp        // where an icon sits in the bar, measured from the bar's top edge

/**
 * The floating glass tab bar. The bar stays detached from the screen edges and every tab keeps its
 * label. Only the active tab's icon rises out of the bar into a circle, sitting in a round cut-out.
 *
 * When you pick another tab the circle sinks into the bar, glides across, and pops up again with a
 * little bounce, while the cut-out in the bar follows it. Made for up to 5 tabs.
 */
@Composable
fun FloatingTabBar(
    tabs: List<TabSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    CircleTabs(tabs, selectedIndex, onSelect, modifier)
}

@Composable
private fun CircleTabs(
    tabs: List<TabSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier
) {
    val x = MaterialTheme.gallerix
    val haptic = LocalHapticFeedback.current
    val count = tabs.size
    val selected = selectedIndex.coerceIn(0, count - 1)

    val pos = remember { Animatable(selected.toFloat()) }   // where the circle is, in tab slots
    val lift = remember { Animatable(1f) }                  // 0 = sunk into the bar, 1 = floating out
    var lifted by remember { mutableIntStateOf(selected) }  // whose icon is in the circle

    // The move: sink, glide across, pop up with a bounce
    LaunchedEffect(selected) {
        if (lifted == selected && pos.value == selected.toFloat()) return@LaunchedEffect
        lift.animateTo(0f, tween(130, easing = FastOutSlowInEasing))
        lifted = selected
        pos.animateTo(selected.toFloat(), tween(320, easing = FastOutSlowInEasing))
        lift.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 380f))
    }
    val accent by animateColorAsState(tabs[selected].accent, tween(450), label = "circleColor")

    Box(modifier.fillMaxWidth().height(TabBarTop + TabBarHeight)) {

        // The bar with its cut-out, and the circle
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val top = TabBarTop.toPx()
            val barH = TabBarHeight.toPx()
            val inset = TabBarInset.toPx()
            val slotW = (w - 2 * inset) / count
            val cx = inset + slotW * (pos.value + 0.5f)
            val l = lift.value.coerceAtLeast(0f)

            val path = barPath(
                w, top, barH, cx,
                notch = (CircleRadius + NotchGap).toPx() * l,
                fillet = NotchFillet.toPx() * minOf(1f, l)
            )

            // Soft shadow, drawn only outside the bar so it does not darken the glass
            clipPath(path, clipOp = ClipOp.Difference) {
                translate(top = 6.dp.toPx()) {
                    for (i in 1..6) {
                        drawPath(path, x.shadow.copy(alpha = 0.05f), style = Stroke(width = i * 4.dp.toPx()))
                    }
                }
            }
            // Glass body in the original flat color, and the thin edge (it follows the cut-out too)
            drawPath(path, x.glass)
            drawPath(path, x.border, style = Stroke(1.dp.toPx()))

            // The circle. Sunk in the bar it is a small disc behind the icon; floating it is the full circle.
            val radius = 15.dp.toPx() + (CircleRadius.toPx() - 15.dp.toPx()) * l
            val center = Offset(cx, top + IconRestY.toPx() * (1f - l))
            val glow = minOf(1f, l)
            for (i in 1..4) {
                drawCircle(accent.copy(alpha = 0.08f * glow), radius + i * 3.dp.toPx(), center)
            }
            drawCircle(
                Brush.linearGradient(
                    listOf(accent, lerp(accent, Color.White, 0.30f)),
                    start = Offset(center.x - radius, center.y - radius),
                    end = Offset(center.x + radius, center.y + radius)
                ),
                radius, center
            )
            drawCircle(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                    startY = center.y - radius, endY = center.y
                ),
                radius, center
            )
        }

        // Icons and labels. Every tab keeps its label; the lifted tab's icon rides up into the circle.
        Row(
            Modifier
                .fillMaxSize()
                .padding(start = TabBarInset, end = TabBarInset, top = TabBarTop)
        ) {
            tabs.forEachIndexed { index, tab ->
                val l = if (index == lifted) lift.value.coerceAtLeast(0f) else 0f
                val amount = minOf(1f, l)
                val source = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(interactionSource = source, indication = null) {
                            if (index != selected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(index)
                            }
                        }
                ) {
                    Icon(
                        tab.icon, tab.label,
                        tint = lerp(x.textTertiary, Color.White, amount),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset { IntOffset(0, (IconRestY * (1f - l) - 11.dp).roundToPx()) }
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = 1f + 0.1f * amount
                                scaleY = 1f + 0.1f * amount
                            }
                    )
                    Text(
                        tab.label,
                        color = lerp(x.textTertiary, tab.accent, amount),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp)
                    )
                }
            }
        }
    }
}

/**
 * The bar as a shape: a capsule with a round cut-out of radius [notch] centered on its top edge at [cx],
 * and rounded shoulders ([fillet]) where the cut-out meets the top edge.
 * Near the rounded ends of the bar the shoulder shrinks so no thin spike is left behind.
 */
private fun barPath(w: Float, top: Float, h: Float, cx: Float, notch: Float, fillet: Float): Path {
    val bar = Path().apply { addRoundRect(RoundRect(0f, top, w, top + h, CornerRadius(h / 2f))) }
    if (notch <= 0.5f) return bar

    var hole = Path().apply { addOval(Rect(Offset(cx, top), notch)) }
    val capR = h / 2f
    for (side in intArrayOf(-1, 1)) {
        val room = if (side < 0) cx - capR else w - capR - cx   // flat top edge left on this side
        val fMax = if (room > notch) maxOf(0f, (room * room - notch * notch) / (2f * notch)) else 0f
        val f = minOf(fillet, notch * 0.5f, fMax)
        if (f > 0.5f) {
            val dx = sqrt(notch * notch + 2f * notch * f)
            val x0 = if (side < 0) cx - dx else cx
            val x1 = if (side < 0) cx else cx + dx
            val corner = Path().apply { addRect(Rect(x0, top, x1, top + f)) }
            val disc = Path().apply { addOval(Rect(Offset(cx + side * dx, top + f), f)) }
            val shoulder = Path.combine(PathOperation.Difference, corner, disc)
            hole = Path.combine(PathOperation.Union, hole, shoulder)
        }
    }
    return Path.combine(PathOperation.Difference, bar, hole)
}

// ---------------------------------------------------------------- cards and settings pieces

@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    padding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val x = MaterialTheme.gallerix
    Column(
        modifier
            .fillMaxWidth()
            .shadow(6.dp, shape, ambientColor = x.shadow, spotColor = x.shadow)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, x.border, shape)
            .padding(padding),
        content = content
    )
}

/** A settings card with a small uppercase title. */
@Composable
fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    SoftCard {
        Text(
            title.uppercase(),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.gallerix.textTertiary,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        content()
    }
}

@Composable
fun SettingLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, modifier = modifier)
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
        modifier = Modifier.padding(vertical = 8.dp)
    )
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
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = PillViolet,
                checkedThumbColor = Color.White,
                checkedBorderColor = Color.Transparent,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                uncheckedThumbColor = Color.White,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

/** System / Light / Dark style switcher. options = value to label. */
@Composable
fun SegmentedControl(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(if (active) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (active) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** One row of small choice pills. Keep it to about three or four short options. */
@Composable
fun ChoiceRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (active) MaterialTheme.gallerix.ocean else MaterialTheme.colorScheme.surfaceVariant)
                    .border(
                        1.dp,
                        if (active) Color.Transparent else MaterialTheme.gallerix.border,
                        CircleShape
                    )
                    .clickable { onSelect(value) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.5f)
            .shadow(6.dp, CircleShape, ambientColor = PillCyan.copy(alpha = 0.3f), spotColor = PillCyan.copy(alpha = 0.3f))
            .clip(CircleShape)
            .background(BrandGradient)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.gallerix.border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

/** Big rounded card with a glowing icon, a title and a line of text. Used by the lock screen. */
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
        shape = RoundedCornerShape(28.dp),
        padding = PaddingValues(horizontal = 20.dp, vertical = 28.dp)
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.18f), PillViolet.copy(alpha = 0.22f))))
                    .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (subtitle != null) {
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            content()
        }
    }
}

/** The four small pills from the app icon. */
/**
 * The four color bars at the bottom of a screen.
 * With [onSecret] set, holding them lights the bars up one after another; if you keep holding until
 * the last one glows, [onSecret] is called. Let go early and everything fades back.
 */
@Composable
fun BrandFooter(modifier: Modifier = Modifier, onSecret: (() -> Unit)? = null) {
    val colors = listOf(PillViolet, PillOrchid, PillCyan, PillOcean)
    val lit = remember { List(colors.size) { Animatable(0f) } }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val latestSecret by rememberUpdatedState(onSecret)

    val holdModifier = if (onSecret == null) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var done = false
            val sequence = scope.launch {
                delay(350.milliseconds)
                for (i in colors.indices) {
                    launch { lit[i].animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 400f)) }
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    delay(380.milliseconds)
                }
                delay(250.milliseconds)
                done = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                latestSecret?.invoke()
                // reset quietly once the new screen is covering this one
                delay(700.milliseconds)
                lit.forEach { it.snapTo(0f) }
            }
            waitForUpOrCancellation()
            if (!done) {
                sequence.cancel()
                scope.launch { lit.forEach { launch { it.animateTo(0f, tween(250)) } } }
            }
        }
    }

    // The full-width box only centers the bars. The hold is detected on the bars themselves (the inner Row),
    // so pressing the empty space on either side does nothing.
    Box(
        modifier.fillMaxWidth().height(18.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .height(18.dp)
                .then(holdModifier),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            colors.forEachIndexed { i, base ->
                val a = lit[i].value
                val glow = minOf(1f, a)
                Box(
                    Modifier
                        .drawBehind {
                            for (k in 1..3) {
                                val g = k * 2.5.dp.toPx()
                                drawRoundRect(
                                    base.copy(alpha = 0.10f * glow),
                                    Offset(-g, -g), Size(size.width + 2 * g, size.height + 2 * g),
                                    CornerRadius(size.height / 2f + g)
                                )
                            }
                        }
                        .width(20.dp + 6.dp * a)
                        .height(6.dp + 4.dp * a)
                        .background(lerp(base, Color.White, 0.30f * glow), CircleShape)
                )
            }
        }
    }
}

/**
 * A smooth 0 to 1 slider. The handle is drawn from `value`, so it always moves with it.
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
    val track = MaterialTheme.colorScheme.surfaceVariant
    val active = MaterialTheme.gallerix.ocean
    val latestChange by rememberUpdatedState(onValueChange)
    val latestFinished by rememberUpdatedState(onValueChangeFinished)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val pad = 14.dp.toPx()
                detectTapGestures { p ->
                    latestChange(((p.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f))
                    latestFinished()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val pad = 14.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { p ->
                        latestChange(((p.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f))
                    },
                    onDragEnd = { latestFinished() },
                    onDragCancel = { latestFinished() },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        latestChange(((change.position.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f))
                    }
                )
            }
    ) {
        val pad = 14.dp.toPx()
        val usable = size.width - 2 * pad
        val cy = size.height / 2f
        val x = pad + usable * value.coerceIn(0f, 1f)
        drawLine(track, Offset(pad, cy), Offset(pad + usable, cy), strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
        drawLine(active, Offset(pad, cy), Offset(x, cy), strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(active, 11.dp.toPx(), Offset(x, cy))
    }
}