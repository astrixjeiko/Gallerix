package com.astrix.gallerix.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.dp

/**
 * Everything the neumorphic look needs that Material has no slot for.
 * Light comes from the top left: raised things have a bright edge on the top left and a dark one on the
 * bottom right, sunken things (wells) are the other way round.
 */
@Immutable
data class GallerixExtras(
    val isDark: Boolean,
    val glass: Color,          // see-through bars (kept for older code)
    val border: Color,         // thin outline / dividers
    val textTertiary: Color,   // the faintest text and inactive icons
    val shadow: Color,         // soft shadow (kept for older code)
    val ocean: Color,          // value text such as "92%": the accent
    val accent: Color,         // the one bright color: selected things, active icons
    val onAccent: Color,       // text on top of an accent-colored fill
    val cardTop: Color,        // raised surface, light end of its gradient
    val cardBottom: Color,     // raised surface, dark end
    val wellTop: Color,        // sunken surface, dark end (the shadowed side)
    val wellBottom: Color,     // sunken surface, light end
    val lightEdge: Color,      // the bright shadow on the top left
    val darkEdge: Color,       // the dark shadow on the bottom right
    val rimLight: Color,       // thin highlight along the top left of raised things
    val rimDark: Color         // thin shade along the bottom right
)

private val DarkExtras = GallerixExtras(
    isDark = true,
    glass = Color(0xCC1B1E24),
    border = Color(0x0FFFFFFF),
    textTertiary = Color(0xFF7B818C),
    shadow = Color(0x8C000000),
    ocean = Color(0xFFE5E7EB),
    accent = Color(0xFFF3F4F6),
    onAccent = Color(0xFF14161A),
    cardTop = Color(0xFF272A31),
    cardBottom = Color(0xFF1B1E24),
    wellTop = Color(0xFF14161A),
    wellBottom = Color(0xFF21242B),
    lightEdge = Color(0xA6323640),
    darkEdge = Color(0xD907080A),
    rimLight = Color(0x1FFFFFFF),
    rimDark = Color(0x59000000)
)

private val LightExtras = GallerixExtras(
    isDark = false,
    glass = Color(0xCCE9ECF1),
    border = Color(0x14000000),
    textTertiary = Color(0xFF8A919E),
    shadow = Color(0x334A5568),
    ocean = Color(0xFF2B303A),
    accent = Color(0xFF22262E),
    onAccent = Color(0xFFF4F5F8),
    cardTop = Color(0xFFEEF0F5),
    cardBottom = Color(0xFFDFE3EA),
    wellTop = Color(0xFFD3D8E0),
    wellBottom = Color(0xFFE9ECF2),
    lightEdge = Color(0xF2FFFFFF),
    darkEdge = Color(0xB3A3ABB9),
    rimLight = Color(0xCCFFFFFF),
    rimDark = Color(0x26A3ABB9)
)

val LocalGallerixExtras = staticCompositionLocalOf { DarkExtras }

/** Use it like MaterialTheme.gallerix.border */
val MaterialTheme.gallerix: GallerixExtras
    @Composable @ReadOnlyComposable get() = LocalGallerixExtras.current

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF3F4F6),
    onPrimary = Color(0xFF14161A),
    primaryContainer = Color(0xFF2E323A),
    onPrimaryContainer = Color(0xFFF3F4F6),
    secondary = Color(0xFF9CA3AF),
    onSecondary = Color(0xFF14161A),
    secondaryContainer = Color(0xFF2A2D34),
    onSecondaryContainer = Color(0xFFE5E7EB),
    tertiary = Color(0xFFD1D5DB),
    onTertiary = Color(0xFF14161A),
    background = Color(0xFF1D1F25),
    onBackground = Color(0xFFF3F4F6),
    surface = Color(0xFF22252B),
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF181A1F),
    onSurfaceVariant = Color(0xFF9CA3AF),
    outline = Color(0xFF6B7280),
    outlineVariant = Color(0x0FFFFFFF),
    error = Danger,
    surfaceContainerLowest = Color(0xFF14161A),
    surfaceContainerLow = Color(0xFF1B1E24),
    surfaceContainer = Color(0xFF22252B),
    surfaceContainerHigh = Color(0xFF272A31),
    surfaceContainerHighest = Color(0xFF2E323A)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF22262E),
    onPrimary = Color(0xFFF4F5F8),
    primaryContainer = Color(0xFFD3D8E0),
    onPrimaryContainer = Color(0xFF22262E),
    secondary = Color(0xFF5B6370),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDFE3EA),
    onSecondaryContainer = Color(0xFF22262E),
    tertiary = Color(0xFF3B424E),
    onTertiary = Color.White,
    background = Color(0xFFE4E7EC),
    onBackground = Color(0xFF1F2329),
    surface = Color(0xFFE9ECF1),
    onSurface = Color(0xFF1F2329),
    surfaceVariant = Color(0xFFD5DAE2),
    onSurfaceVariant = Color(0xFF5B6370),
    outline = Color(0xFF8A919E),
    outlineVariant = Color(0x14000000),
    error = Danger,
    surfaceContainerLowest = Color(0xFFF1F3F7),
    surfaceContainerLow = Color(0xFFEBEEF3),
    surfaceContainer = Color(0xFFE9ECF1),
    surfaceContainerHigh = Color(0xFFEEF0F5),
    surfaceContainerHighest = Color(0xFFDFE3EA)
)

val GallerixShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

// Older code still asks for the brand gradient (filled buttons with white text): a calm dark grey now
val BrandGradient = Brush.linearGradient(listOf(Color(0xFF5A6270), Color(0xFF3B414C)))

/** An indication that draws nothing, so pressing a button leaves no ripple behind. */
private object NoPressHighlight : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node() {}
    override fun hashCode(): Int = -1
    override fun equals(other: Any?): Boolean = other === this
}

/** forceDark: true = dark, false = light, null = follow the phone. */
@Composable
fun GallerixTheme(forceDark: Boolean? = null, content: @Composable () -> Unit) {
    val dark = forceDark ?: isSystemInDarkTheme()
    CompositionLocalProvider(LocalGallerixExtras provides if (dark) DarkExtras else LightExtras) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            shapes = GallerixShapes,
            // every button in the app is pressed without the grey ripple
            content = { CompositionLocalProvider(LocalIndication provides NoPressHighlight) { content() } }
        )
    }
}