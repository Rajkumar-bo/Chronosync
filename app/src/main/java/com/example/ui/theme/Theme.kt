package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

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
val LocalTypographyTheme = staticCompositionLocalOf { AppTypographyTheme.CHRONO_TECH }

object ThemePreferenceCache {
    private const val PREFS_NAME = "chronosync_theme_prefs"
    private const val KEY_DARK_THEME = "dark_theme"
    private const val KEY_TYPOGRAPHY_THEME = "typography_theme_id"
    private const val KEY_ACTIVE_CARD_THEME = "active_card_theme_id"

    fun loadDarkTheme(context: Context, fallback: Boolean = true): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.contains(KEY_DARK_THEME)) {
            prefs.getBoolean(KEY_DARK_THEME, fallback)
        } else {
            fallback
        }
    }

    fun saveDarkTheme(context: Context, darkTheme: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DARK_THEME, darkTheme)
            .apply()
    }

    fun loadTypographyTheme(context: Context): AppTypographyTheme {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppTypographyTheme.fromId(prefs.getString(KEY_TYPOGRAPHY_THEME, null))
    }

    fun saveTypographyTheme(context: Context, theme: AppTypographyTheme) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TYPOGRAPHY_THEME, theme.id)
            .apply()
    }

    fun loadActiveCardTheme(context: Context): ActiveCardThemePreset {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ActiveCardThemePreset.fromId(prefs.getString(KEY_ACTIVE_CARD_THEME, null))
    }

    fun saveActiveCardTheme(context: Context, preset: ActiveCardThemePreset) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_CARD_THEME, preset.id)
            .apply()
    }
}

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
    surfaceContainerLowest = Color(0xFF070B16),
    surfaceContainerLow = Color(0xFF0E1425),
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = Color(0xFF222E4B),
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1E293B),
    error = ErrorRed,
    onError = Color.White,
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2)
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
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFF1F5F9),
    surfaceContainerHigh = EditorialLightSurfaceHigh,
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = EditorialLightOutline,
    outlineVariant = Color(0xFFE2E8F0),
    error = ErrorRed,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B)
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
    typographyTheme: AppTypographyTheme = AppTypographyTheme.CHRONO_TECH,
    activeAccent: Color = DefaultPrimary,
    activeCardTheme: ActiveCardThemePreset = ActiveCardThemePreset.DEFAULT_VOLUMETRIC,
    content: @Composable () -> Unit
) {
    val baseScheme = if (darkTheme) ChronoDarkColorScheme else ChronoLightColorScheme
    val dynamicScheme = baseScheme.copy(
        primary = activeAccent,
        onPrimary = NamedColorPalette.onColorFor(activeAccent),
        primaryContainer = activeAccent.copy(alpha = if (darkTheme) 0.24f else 0.16f),
        onPrimaryContainer = if (darkTheme) Color.White else Color(0xFF0F172A)
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context.findActivity()
            val window = activity?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalSectionColors provides sectionColors,
        LocalTypographyTheme provides typographyTheme,
        LocalActiveCardTheme provides activeCardTheme
    ) {
        MaterialTheme(
            colorScheme = dynamicScheme,
            typography = typographyFor(typographyTheme),
            shapes = ChronoShapes,
            content = content
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
