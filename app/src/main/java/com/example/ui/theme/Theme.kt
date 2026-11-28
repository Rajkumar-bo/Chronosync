package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class SectionColorScheme(
    val college: Color = NamedColorPalette.resolve("Cobalt").color,
    val vacation: Color = NamedColorPalette.resolve("Coral").color,
    val addItem: Color = NamedColorPalette.resolve("Emerald").color,
    val alarms: Color = NamedColorPalette.resolve("Amber").color,
    val timers: Color = NamedColorPalette.resolve("Cyan").color,
    val ai: Color = NamedColorPalette.resolve("Violet").color,
    val settings: Color = NamedColorPalette.resolve("Slate").color,
    val tags: Color = NamedColorPalette.resolve("Magenta").color
)

val LocalSectionColors = staticCompositionLocalOf { SectionColorScheme() }

private val ChronoDarkColorScheme = darkColorScheme(
    primary = DefaultPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = DefaultSecondary,
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF115E59),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = DefaultTertiary,
    onTertiary = Color(0xFF1C1917),
    background = ObsidianBg,
    onBackground = ObsidianOnSurface,
    surface = ObsidianSurface,
    onSurface = ObsidianOnSurface,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianOnSurfaceMuted,
    outline = ObsidianOutline,
    error = ErrorRed,
    onError = Color.White
)

private val ChronoLightColorScheme = lightColorScheme(
    primary = DefaultPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = DefaultSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    tertiary = DefaultTertiary,
    onTertiary = Color.White,
    background = EditorialLightBg,
    onBackground = EditorialLightOnSurface,
    surface = EditorialLightSurface,
    onSurface = EditorialLightOnSurface,
    surfaceVariant = EditorialLightSurfaceHigh,
    onSurfaceVariant = EditorialLightOnSurfaceMuted,
    outline = EditorialLightOutline,
    error = ErrorRed,
    onError = Color.White
)

val ChronoShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ChronoSyncTheme(
    darkTheme: Boolean = true,
    sectionColors: SectionColorScheme = SectionColorScheme(),
    activeAccent: Color = DefaultPrimary,
    content: @Composable () -> Unit
) {
    val baseScheme = if (darkTheme) ChronoDarkColorScheme else ChronoLightColorScheme
    val dynamicScheme = baseScheme.copy(
        primary = activeAccent,
        onPrimary = NamedColorPalette.onColorFor(activeAccent),
        primaryContainer = activeAccent.copy(alpha = if (darkTheme) 0.24f else 0.16f),
        onPrimaryContainer = if (darkTheme) Color.White else Color(0xFF0F172A)
    )

    CompositionLocalProvider(LocalSectionColors provides sectionColors) {
        MaterialTheme(
            colorScheme = dynamicScheme,
            typography = Typography,
            shapes = ChronoShapes,
            content = content
        )
    }
}
