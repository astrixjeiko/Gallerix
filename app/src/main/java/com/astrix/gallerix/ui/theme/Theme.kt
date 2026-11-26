package com.astrix.gallerix.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Color(0xFF9E47FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEBD6FF),
    onPrimaryContainer = Color(0xFF2A0A4D),
    secondary = Color(0xFF14B8FF),
    onSecondary = Color.White,
    tertiary = Color(0xFFFF8AD4),
    background = Color(0xFFF7F3FC),
    onBackground = Color(0xFF1E2430),
    surface = Color.White,
    onSurface = Color(0xFF1E2430),
    surfaceVariant = Color(0xFFEFE8F8),
    onSurfaceVariant = Color(0xFF5B5470)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFC57BFF),
    onPrimary = Color(0xFF2A0A4D),
    primaryContainer = Color(0xFF4B2A8C),
    onPrimaryContainer = Color(0xFFEBD6FF),
    secondary = Color(0xFF5CE1FF),
    onSecondary = Color(0xFF003547),
    tertiary = Color(0xFFFFB694),
    background = Color(0xFF0F0B1A),
    onBackground = Color(0xFFEDE7F6),
    surface = Color(0xFF181226),
    onSurface = Color(0xFFEDE7F6),
    surfaceVariant = Color(0xFF261D3A),
    onSurfaceVariant = Color(0xFFB9B0CF)
)

val GallerixShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp)
)

// Purple-to-cyan gradient from the icon, for hero areas and buttons
val BrandGradient = Brush.linearGradient(
    listOf(Color(0xFF9E47FF), Color(0xFF8C68FF), Color(0xFF14B8FF))
)

@Composable
fun GallerixTheme(forceDark: Boolean? = null, content: @Composable () -> Unit) {
    val dark = forceDark ?: isSystemInDarkTheme()   // null = follow the device
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        shapes = GallerixShapes,
        content = content
    )
}