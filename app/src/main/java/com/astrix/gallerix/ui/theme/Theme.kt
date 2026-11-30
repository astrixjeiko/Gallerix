package com.astrix.gallerix.ui.theme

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Extra colors from the design that Material does not have a slot for. */
@Immutable
data class GallerixExtras(
    val glass: Color,          // floating bars (see-through)
    val border: Color,         // thin outline around cards
    val textTertiary: Color,   // the faintest text
    val shadow: Color,         // soft card shadow
    val ocean: Color           // the dark blue pill, a bit lighter in dark mode so it stays readable
)

private val LightExtras = GallerixExtras(
    glass = Color(0xC7FFFFFF),
    border = Color(0x24826ED2),
    textTertiary = Color(0xFF9B97B5),
    shadow = Color(0x244A3591),
    ocean = PillOcean
)

private val DarkExtras = GallerixExtras(
    glass = Color(0xCC171C30),
    border = Color(0x17FFFFFF),
    textTertiary = Color(0xFF6C7196),
    shadow = Color(0x8C000000),
    ocean = Color(0xFF2AA3DB)
)

val LocalGallerixExtras = staticCompositionLocalOf { LightExtras }

/** Use it like MaterialTheme.gallerix.border */
val MaterialTheme.gallerix: GallerixExtras
    @Composable @ReadOnlyComposable get() = LocalGallerixExtras.current

private val LightColors = lightColorScheme(
    primary = PillViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF1E0FF),
    onPrimaryContainer = Color(0xFF3B0A66),
    secondary = PillCyan,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9F1FF),
    onSecondaryContainer = Color(0xFF00334D),
    tertiary = PillOcean,
    onTertiary = Color.White,
    background = Color(0xFFF4F3FB),
    onBackground = Color(0xFF17152B),
    surface = Color.White,
    onSurface = Color(0xFF17152B),
    surfaceVariant = Color(0xFFECEAF7),
    onSurfaceVariant = Color(0xFF686485),
    outline = Color(0xFF9B97B5),
    outlineVariant = Color(0x24826ED2),
    error = Danger,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9F8FD),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFECEAF7)
)

private val DarkColors = darkColorScheme(
    primary = PillViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF4B2A8C),
    onPrimaryContainer = Color(0xFFF1E0FF),
    secondary = PillCyan,
    onSecondary = Color(0xFF00212E),
    secondaryContainer = Color(0xFF00405C),
    onSecondaryContainer = Color(0xFFD9F1FF),
    tertiary = Color(0xFF2AA3DB),
    onTertiary = Color.White,
    background = Color(0xFF0D101D),
    onBackground = Color(0xFFF7F7FF),
    surface = Color(0xFF171C30),
    onSurface = Color(0xFFF7F7FF),
    surfaceVariant = Color(0xFF222944),
    onSurfaceVariant = Color(0xFFA2A6C7),
    outline = Color(0xFF6C7196),
    outlineVariant = Color(0x17FFFFFF),
    error = Danger,
    surfaceContainerLowest = Color(0xFF0D101D),
    surfaceContainerLow = Color(0xFF131828),
    surfaceContainer = Color(0xFF171C30),
    surfaceContainerHigh = Color(0xFF1D2238),
    surfaceContainerHighest = Color(0xFF222944)
)

val GallerixShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

// Violet-to-sky gradient from the icon, for hero areas and buttons
val BrandGradient = Brush.linearGradient(
    listOf(Color(0xFF9B5CFF), Color(0xFF38BDF8))
)

@Composable
fun GallerixTheme(forceDark: Boolean? = null, content: @Composable () -> Unit) {
    val dark = forceDark ?: isSystemInDarkTheme()   // null = follow the device
    CompositionLocalProvider(LocalGallerixExtras provides if (dark) DarkExtras else LightExtras) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            shapes = GallerixShapes,
            content = content
        )
    }
}
