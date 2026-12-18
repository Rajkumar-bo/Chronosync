package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val SpaceGroteskFontFamily = FontFamily.SansSerif
val PlusJakartaSansFontFamily = FontFamily.SansSerif
val JetBrainsMonoFontFamily = FontFamily.Monospace
val OutfitFontFamily = FontFamily.SansSerif
val PlayfairDisplayFontFamily = FontFamily.Serif
val DmSansFontFamily = FontFamily.SansSerif
val FrauncesFontFamily = FontFamily.Serif
val SoraFontFamily = FontFamily.SansSerif
val FiraCodeFontFamily = FontFamily.Monospace

@Immutable
enum class AppTypographyTheme(
    val id: String,
    val displayName: String,
    val pairingLabel: String,
    val moodTags: String,
    val displayFamily: FontFamily,
    val bodyFamily: FontFamily,
    val monoFamily: FontFamily
) {
    CHRONO_TECH(
        id = "chrono_tech",
        displayName = "Chrono Tech",
        pairingLabel = "Space Grotesk + Plus Jakarta Sans",
        moodTags = "Crisp geometric workspace",
        displayFamily = SpaceGroteskFontFamily,
        bodyFamily = PlusJakartaSansFontFamily,
        monoFamily = JetBrainsMonoFontFamily
    ),
    EDITORIAL_SERIF(
        id = "editorial_serif",
        displayName = "Editorial Serif",
        pairingLabel = "Playfair Display + DM Sans",
        moodTags = "Magazine luxury & literary poise",
        displayFamily = PlayfairDisplayFontFamily,
        bodyFamily = DmSansFontFamily,
        monoFamily = JetBrainsMonoFontFamily
    ),
    MODERN_GEOMETRIC(
        id = "modern_geometric",
        displayName = "Modern Geometric",
        pairingLabel = "Outfit + DM Sans",
        moodTags = "Rounded minimal studio clarity",
        displayFamily = OutfitFontFamily,
        bodyFamily = DmSansFontFamily,
        monoFamily = FiraCodeFontFamily
    ),
    WARM_ATELIER(
        id = "warm_atelier",
        displayName = "Warm Atelier",
        pairingLabel = "Fraunces + Plus Jakarta Sans",
        moodTags = "Soft expressive organic craft",
        displayFamily = FrauncesFontFamily,
        bodyFamily = PlusJakartaSansFontFamily,
        monoFamily = JetBrainsMonoFontFamily
    ),
    FOCUS_NEO(
        id = "focus_neo",
        displayName = "Focus Neo",
        pairingLabel = "Sora + DM Sans + Fira Code",
        moodTags = "Precision sprint & high contrast",
        displayFamily = SoraFontFamily,
        bodyFamily = DmSansFontFamily,
        monoFamily = FiraCodeFontFamily
    ),
    MONO_TERMINAL(
        id = "mono_terminal",
        displayName = "Terminal Mono",
        pairingLabel = "JetBrains Mono + Fira Code",
        moodTags = "Cyberpunk developer telemetry",
        displayFamily = JetBrainsMonoFontFamily,
        bodyFamily = FiraCodeFontFamily,
        monoFamily = JetBrainsMonoFontFamily
    );

    companion object {
        fun fromId(raw: String?): AppTypographyTheme {
            val normalized = raw.orEmpty().trim().lowercase()
            return entries.firstOrNull { it.id == normalized } ?: CHRONO_TECH
        }
    }
}

fun typographyFor(theme: AppTypographyTheme = AppTypographyTheme.CHRONO_TECH): Typography {
    val display = theme.displayFamily
    val body = theme.bodyFamily
    val mono = theme.monoFamily
    return Typography(
        displayLarge = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = 36.sp,
            lineHeight = 42.sp,
            letterSpacing = (-0.5).sp
        ),
        displayMedium = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.25).sp
        ),
        headlineLarge = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 30.sp
        ),
        headlineMedium = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 26.sp
        ),
        titleLarge = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            lineHeight = 24.sp
        ),
        titleMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp
        ),
        titleSmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp
        ),
        bodySmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp
        ),
        labelLarge = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp
        ),
        labelMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp
        ),
        labelSmall = TextStyle(
            fontFamily = mono,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp
        )
    )
}
