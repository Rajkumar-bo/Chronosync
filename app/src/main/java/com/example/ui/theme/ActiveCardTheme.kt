package com.example.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.LocalThreeDEnabled
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class ActiveCardThemeFamily(val label: String) {
    STANDARD("Classic"),
    GLASSMORPHISM("Glassmorphism"),
    METALLIC("Metallic")
}

@Immutable
enum class ActiveCardThemePreset(
    val id: String,
    val displayName: String,
    val tagline: String,
    val emoji: String,
    val family: ActiveCardThemeFamily,
    val accentColor: Color,
    val secondaryColor: Color,
    val highlightColor: Color,
    val darkSurfaceColors: List<Color>,
    val lightSurfaceColors: List<Color>,
    val rimTopColor: Color,
    val rimMidColor: Color,
    val rimBottomColor: Color
) {
    DEFAULT_VOLUMETRIC(
        id = "classic_glow",
        displayName = "Classic Glow",
        tagline = "Clean elevated card with live emerald rim",
        emoji = "✨",
        family = ActiveCardThemeFamily.STANDARD,
        accentColor = Color(0xFF10B981),
        secondaryColor = Color(0xFF34D399),
        highlightColor = Color(0xFFA7F3D0),
        darkSurfaceColors = listOf(Color(0xFF16213A), Color(0xFF121A2E), Color(0xFF0E1526)),
        lightSurfaceColors = listOf(Color(0xFFFFFFFF), Color(0xFFF8FAFC), Color(0xFFF1F5F9)),
        rimTopColor = Color(0xFF6EE7B7),
        rimMidColor = Color(0xFF10B981),
        rimBottomColor = Color(0xFF047857)
    ),

    // --- 3D Glassmorphism Presets ---
    FROSTED_AURORA(
        id = "aurora_glass",
        displayName = "Aurora Glass",
        tagline = "Icy translucent cyan-violet prism frost",
        emoji = "🧊",
        family = ActiveCardThemeFamily.GLASSMORPHISM,
        accentColor = Color(0xFF38BDF8),
        secondaryColor = Color(0xFF818CF8),
        highlightColor = Color(0xFFE0F2FE),
        darkSurfaceColors = listOf(
            Color(0xCC1E3A5F),
            Color(0xB8252458),
            Color(0xCC101B38)
        ),
        lightSurfaceColors = listOf(
            Color(0xE8E0F2FE),
            Color(0xDCE0E7FF),
            Color(0xEBF8FAFC)
        ),
        rimTopColor = Color(0xE6FFFFFF),
        rimMidColor = Color(0xB37DD3FC),
        rimBottomColor = Color(0x99818CF8)
    ),
    AMETHYST_CRYSTAL(
        id = "amethyst_glass",
        displayName = "Amethyst Glass",
        tagline = "Refractive orchid & rose crystal pane",
        emoji = "🔮",
        family = ActiveCardThemeFamily.GLASSMORPHISM,
        accentColor = Color(0xFFC084FC),
        secondaryColor = Color(0xFFF472B6),
        highlightColor = Color(0xFFFAE8FF),
        darkSurfaceColors = listOf(
            Color(0xCC3B1D5E),
            Color(0xB84A1942),
            Color(0xCC1B1033)
        ),
        lightSurfaceColors = listOf(
            Color(0xE8F3E8FF),
            Color(0xDCFCE7F3),
            Color(0xEBFAF5FF)
        ),
        rimTopColor = Color(0xE6FFFFFF),
        rimMidColor = Color(0xB3E879F9),
        rimBottomColor = Color(0x999333EA)
    ),
    EMERALD_ICE(
        id = "emerald_glass",
        displayName = "Emerald Glass",
        tagline = "Translucent mint sea-glass with bright rim",
        emoji = "💎",
        family = ActiveCardThemeFamily.GLASSMORPHISM,
        accentColor = Color(0xFF10B981),
        secondaryColor = Color(0xFF2DD4BF),
        highlightColor = Color(0xFFD1FAE5),
        darkSurfaceColors = listOf(
            Color(0xCC0D4239),
            Color(0xB80E3A47),
            Color(0xCC0A1F26)
        ),
        lightSurfaceColors = listOf(
            Color(0xE8D1FAE5),
            Color(0xDCCCFBF1),
            Color(0xEBF0FDFA)
        ),
        rimTopColor = Color(0xE6FFFFFF),
        rimMidColor = Color(0xB36EE7B7),
        rimBottomColor = Color(0x9914B8A6)
    ),
    SOLAR_GLASS(
        id = "solar_glass",
        displayName = "Solar Glass",
        tagline = "Warm frosted amber-coral sunset glaze",
        emoji = "🌅",
        family = ActiveCardThemeFamily.GLASSMORPHISM,
        accentColor = Color(0xFFFB923C),
        secondaryColor = Color(0xFFF43F5E),
        highlightColor = Color(0xFFFFEDD5),
        darkSurfaceColors = listOf(
            Color(0xCC4C2118),
            Color(0xB84A1731),
            Color(0xCC24101B)
        ),
        lightSurfaceColors = listOf(
            Color(0xE8FFEDD5),
            Color(0xDCFFE4E6),
            Color(0xEBFFF7ED)
        ),
        rimTopColor = Color(0xE6FFFFFF),
        rimMidColor = Color(0xB3FDBA74),
        rimBottomColor = Color(0x99FB7185)
    ),

    // --- 3D Metallic Presets ---
    BRUSHED_TITANIUM(
        id = "brushed_titanium",
        displayName = "Titanium Metal",
        tagline = "Brushed silver alloy with chrome bevel",
        emoji = "🪙",
        family = ActiveCardThemeFamily.METALLIC,
        accentColor = Color(0xFF94A3B8),
        secondaryColor = Color(0xFFE2E8F0),
        highlightColor = Color(0xFFFFFFFF),
        darkSurfaceColors = listOf(
            Color(0xFF475569),
            Color(0xFF283548),
            Color(0xFF151E2C)
        ),
        lightSurfaceColors = listOf(
            Color(0xFFF8FAFC),
            Color(0xFFCBD5E1),
            Color(0xFFE2E8F0)
        ),
        rimTopColor = Color(0xFFF1F5F9),
        rimMidColor = Color(0xFF94A3B8),
        rimBottomColor = Color(0xFF334155)
    ),
    LIQUID_GOLD(
        id = "liquid_gold",
        displayName = "Liquid Gold",
        tagline = "24K champagne gold with specular sweep",
        emoji = "👑",
        family = ActiveCardThemeFamily.METALLIC,
        accentColor = Color(0xFFF59E0B),
        secondaryColor = Color(0xFFFDE68A),
        highlightColor = Color(0xFFFFFBEB),
        darkSurfaceColors = listOf(
            Color(0xFF5C4212),
            Color(0xFF3B280B),
            Color(0xFF1F1608)
        ),
        lightSurfaceColors = listOf(
            Color(0xFFFFFBEB),
            Color(0xFFFDE68A),
            Color(0xFFFCD34D)
        ),
        rimTopColor = Color(0xFFFEF3C7),
        rimMidColor = Color(0xFFF59E0B),
        rimBottomColor = Color(0xFF78350F)
    ),
    ROSE_COPPER(
        id = "rose_copper",
        displayName = "Rose Copper",
        tagline = "Burnished rose-gold & copper sheen",
        emoji = "🌹",
        family = ActiveCardThemeFamily.METALLIC,
        accentColor = Color(0xFFF43F5E),
        secondaryColor = Color(0xFFFDBA74),
        highlightColor = Color(0xFFFFE4E6),
        darkSurfaceColors = listOf(
            Color(0xFF59252E),
            Color(0xFF3A1A23),
            Color(0xFF210E14)
        ),
        lightSurfaceColors = listOf(
            Color(0xFFFFF1F2),
            Color(0xFFFECDD3),
            Color(0xFFFED7AA)
        ),
        rimTopColor = Color(0xFFFFE4E6),
        rimMidColor = Color(0xFFFB7185),
        rimBottomColor = Color(0xFF881337)
    ),
    COBALT_CHROME(
        id = "cobalt_chrome",
        displayName = "Cobalt Chrome",
        tagline = "Anodized electric blue mirror steel",
        emoji = "🔷",
        family = ActiveCardThemeFamily.METALLIC,
        accentColor = Color(0xFF3B82F6),
        secondaryColor = Color(0xFF7DD3FC),
        highlightColor = Color(0xFFDBEAFE),
        darkSurfaceColors = listOf(
            Color(0xFF1E3A8A),
            Color(0xFF172554),
            Color(0xFF0C142B)
        ),
        lightSurfaceColors = listOf(
            Color(0xFFEFF6FF),
            Color(0xFFBFDBFE),
            Color(0xFF93C5FD)
        ),
        rimTopColor = Color(0xFFE0F2FE),
        rimMidColor = Color(0xFF3B82F6),
        rimBottomColor = Color(0xFF1E3A8A)
    ),
    OBSIDIAN_PLATINUM(
        id = "obsidian_steel",
        displayName = "Obsidian Steel",
        tagline = "Dark forged gunmetal with platinum rim",
        emoji = "🛡️",
        family = ActiveCardThemeFamily.METALLIC,
        accentColor = Color(0xFFCBD5E1),
        secondaryColor = Color(0xFF64748B),
        highlightColor = Color(0xFFF8FAFC),
        darkSurfaceColors = listOf(
            Color(0xFF27303F),
            Color(0xFF141A24),
            Color(0xFF090D14)
        ),
        lightSurfaceColors = listOf(
            Color(0xFFE2E8F0),
            Color(0xFFCBD5E1),
            Color(0xFF94A3B8)
        ),
        rimTopColor = Color(0xFFE2E8F0),
        rimMidColor = Color(0xFF64748B),
        rimBottomColor = Color(0xFF0F172A)
    );

    val isCustomMaterial: Boolean
        get() = family != ActiveCardThemeFamily.STANDARD

    fun surfaceGradientColors(darkTheme: Boolean): List<Color> =
        if (darkTheme) darkSurfaceColors else lightSurfaceColors

    fun primaryAccent(darkTheme: Boolean): Color {
        return when {
            this == BRUSHED_TITANIUM && !darkTheme -> Color(0xFF334155)
            this == OBSIDIAN_PLATINUM && !darkTheme -> Color(0xFF1E293B)
            this == LIQUID_GOLD && !darkTheme -> Color(0xFFB45309)
            this == ROSE_COPPER && !darkTheme -> Color(0xFFBE123C)
            this == COBALT_CHROME && !darkTheme -> Color(0xFF1D4ED8)
            else -> accentColor
        }
    }

    fun readableTextColor(darkTheme: Boolean): Color {
        if (!isCustomMaterial) {
            return if (darkTheme) Color(0xFFF8FAFC) else Color(0xFF0F172A)
        }
        val avgLum = surfaceGradientColors(darkTheme).map { it.luminance() }.average()
        return if (avgLum < 0.48) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    }

    fun mutedTextColor(darkTheme: Boolean): Color {
        val base = readableTextColor(darkTheme)
        return base.copy(alpha = if (base.luminance() > 0.5f) 0.78f else 0.72f)
    }

    fun previewSwatchBrush(): Brush = when (family) {
        ActiveCardThemeFamily.STANDARD -> Brush.linearGradient(
            colors = listOf(Color(0xFF10B981), Color(0xFF059669), Color(0xFF047857))
        )
        ActiveCardThemeFamily.GLASSMORPHISM -> Brush.linearGradient(
            colors = listOf(highlightColor.copy(alpha = 0.92f), accentColor, secondaryColor)
        )
        ActiveCardThemeFamily.METALLIC -> Brush.linearGradient(
            colors = listOf(rimBottomColor, accentColor, highlightColor, accentColor, rimBottomColor)
        )
    }

    companion object {
        fun fromId(id: String?): ActiveCardThemePreset {
            if (id.isNullOrBlank()) return DEFAULT_VOLUMETRIC
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DEFAULT_VOLUMETRIC
        }

        fun presetsFor(family: ActiveCardThemeFamily?): List<ActiveCardThemePreset> =
            if (family == null) entries else entries.filter { it.family == family }
    }
}

val LocalActiveCardTheme = staticCompositionLocalOf { ActiveCardThemePreset.DEFAULT_VOLUMETRIC }

/**
 * Applies rich multi-layer 3D Glassmorphism or brushed Metallic material rendering to an active
 * schedule card surface. Falls back cleanly to a transparent no-op when [isActive] is false or
 * [preset] is [ActiveCardThemePreset.DEFAULT_VOLUMETRIC].
 */
fun Modifier.activeScheduleCardMaterial(
    preset: ActiveCardThemePreset,
    isActive: Boolean,
    darkTheme: Boolean,
    cornerRadius: Dp = 20.dp,
    animateSheen: Boolean = true
): Modifier = composed {
    if (!isActive || !preset.isCustomMaterial) return@composed this

    val threeDEnabled = LocalThreeDEnabled.current
    val shape = RoundedCornerShape(cornerRadius)

    val phase = if (threeDEnabled && animateSheen) {
        val infinite = rememberInfiniteTransition(label = "active_card_material_anim")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (preset.family == ActiveCardThemeFamily.METALLIC) 4_800 else 6_200,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "material_phase"
        )
        p
    } else {
        0.6f
    }

    val sheenProgress = if (threeDEnabled && animateSheen) {
        val infinite = rememberInfiniteTransition(label = "active_card_material_sheen")
        val s by infinite.animateFloat(
            initialValue = -0.45f,
            targetValue = 1.55f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (preset.family == ActiveCardThemeFamily.METALLIC) 3_600 else 5_000,
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "material_sheen_pos"
        )
        s
    } else {
        0.35f
    }

    val baseColors = preset.surfaceGradientColors(darkTheme)

    this
        .clip(shape)
        .drawBehind {
            val radiusPx = cornerRadius.toPx()
            val cr = CornerRadius(radiusPx, radiusPx)

            // 1. Base multi-stop surface gradient
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = baseColors,
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                ),
                cornerRadius = cr
            )

            when (preset.family) {
                ActiveCardThemeFamily.GLASSMORPHISM -> {
                    // Drifting translucent aurora caustic orbs behind frosted pane
                    val orb1 = Offset(
                        x = size.width * (0.22f + 0.14f * cos(phase)),
                        y = size.height * (0.28f + 0.16f * sin(phase))
                    )
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                preset.accentColor.copy(alpha = if (darkTheme) 0.44f else 0.36f),
                                Color.Transparent
                            ),
                            center = orb1,
                            radius = size.maxDimension * 0.65f
                        ),
                        cornerRadius = cr
                    )
                    val orb2 = Offset(
                        x = size.width * (0.80f + 0.12f * sin(phase * 0.9f)),
                        y = size.height * (0.76f + 0.12f * cos(phase))
                    )
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                preset.secondaryColor.copy(alpha = if (darkTheme) 0.40f else 0.32f),
                                Color.Transparent
                            ),
                            center = orb2,
                            radius = size.maxDimension * 0.58f
                        ),
                        cornerRadius = cr
                    )
                    // Translucent top frosted glaze
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (darkTheme) 0.24f else 0.56f),
                                Color.White.copy(alpha = if (darkTheme) 0.05f else 0.16f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = size.height * 0.58f
                        ),
                        cornerRadius = cr
                    )
                }

                ActiveCardThemeFamily.METALLIC -> {
                    // Diagonal brushed alloy reflection bands
                    val glintCenter = 0.28f + 0.12f * sin(phase)
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                (glintCenter - 0.16f).coerceIn(0f, 1f) to preset.accentColor.copy(alpha = 0.10f),
                                glintCenter.coerceIn(0f, 1f) to preset.highlightColor.copy(alpha = if (darkTheme) 0.34f else 0.52f),
                                (glintCenter + 0.14f).coerceIn(0f, 1f) to preset.secondaryColor.copy(alpha = 0.14f),
                                1.0f to Color.Black.copy(alpha = if (darkTheme) 0.24f else 0.08f)
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height * 0.9f)
                        ),
                        cornerRadius = cr
                    )
                    // Subtle anisotropic brushed-metal grain lines
                    val grainAlpha = if (darkTheme) 0.055f else 0.08f
                    val stepPx = 3.5.dp.toPx().coerceAtLeast(4f)
                    var y = stepPx
                    var idx = 0
                    while (y < size.height) {
                        val isBright = idx % 2 == 0
                        drawLine(
                            color = if (isBright) Color.White.copy(alpha = grainAlpha) else Color.Black.copy(alpha = grainAlpha * 0.8f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 0.7.dp.toPx()
                        )
                        y += stepPx
                        idx++
                    }
                }

                ActiveCardThemeFamily.STANDARD -> Unit
            }
        }
        .drawWithContent {
            drawContent()
            val radiusPx = cornerRadius.toPx()
            val cr = CornerRadius(radiusPx, radiusPx)

            // Sweeping glass/chrome specular beam
            val beamX = size.width * sheenProgress
            val beamW = size.width * if (preset.family == ActiveCardThemeFamily.METALLIC) 0.26f else 0.34f
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        preset.highlightColor.copy(
                            alpha = when (preset.family) {
                                ActiveCardThemeFamily.METALLIC -> if (darkTheme) 0.24f else 0.36f
                                ActiveCardThemeFamily.GLASSMORPHISM -> if (darkTheme) 0.18f else 0.28f
                                ActiveCardThemeFamily.STANDARD -> 0f
                            }
                        ),
                        Color.Transparent
                    ),
                    start = Offset(beamX - beamW, 0f),
                    end = Offset(beamX + beamW, size.height)
                ),
                cornerRadius = cr
            )

            // Outer sculpted double-bevel rim
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        preset.rimTopColor,
                        preset.rimMidColor,
                        preset.rimBottomColor
                    )
                ),
                cornerRadius = cr,
                style = Stroke(width = if (preset.family == ActiveCardThemeFamily.METALLIC) 1.9.dp.toPx() else 1.6.dp.toPx())
            )
            // Inner delicate specular inset edge
            val inset = 2.dp.toPx()
            val innerSize = Size(
                width = (size.width - inset * 2f).coerceAtLeast(0f),
                height = (size.height - inset * 2f).coerceAtLeast(0f)
            )
            drawRoundRect(
                color = Color.White.copy(alpha = if (darkTheme) 0.22f else 0.48f),
                topLeft = Offset(inset, inset),
                size = innerSize,
                cornerRadius = CornerRadius((radiusPx - inset).coerceAtLeast(0f)),
                style = Stroke(width = 0.8.dp.toPx())
            )
        }
}
