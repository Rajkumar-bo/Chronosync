package com.example.ui

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NamedColorPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Local device preferences for 3D animated depth and automatic bottom-bar hide timeout.
 * Stored in SharedPreferences so Firestore AppPreferences schema stays untouched.
 */
object UiMotionPreferences {
    private const val PREFS_NAME = "chronosync_ui_motion_prefs"
    private const val KEY_AUTO_HIDE_SECONDS = "bottom_bar_auto_hide_seconds"
    private const val KEY_THREE_D_ENABLED = "three_d_animations_enabled"

    const val DEFAULT_AUTO_HIDE_SECONDS = 3
    val AUTO_HIDE_OPTIONS_SECONDS = listOf(2, 3, 5, 8, 0) // 0 = Always Visible

    fun normalizeAutoHideSeconds(raw: Int): Int = when {
        raw <= 0 -> 0
        raw in AUTO_HIDE_OPTIONS_SECONDS -> raw
        else -> raw.coerceIn(1, 15)
    }

    fun formatAutoHideLabel(seconds: Int): String =
        if (seconds <= 0) "Always On" else "${seconds}s"

    fun loadAutoHideSeconds(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return normalizeAutoHideSeconds(prefs.getInt(KEY_AUTO_HIDE_SECONDS, DEFAULT_AUTO_HIDE_SECONDS))
    }

    fun saveAutoHideSeconds(context: Context, seconds: Int) {
        val normalized = normalizeAutoHideSeconds(seconds)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_AUTO_HIDE_SECONDS, normalized)
            .apply()
    }

    fun loadThreeDEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_THREE_D_ENABLED, true)
    }

    fun saveThreeDEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_THREE_D_ENABLED, enabled)
            .apply()
    }
}

/**
 * Local device preferences for evening study session health limits & mandatory ergonomic stretch breaks.
 * Stored in SharedPreferences so Firestore AppPreferences schema stays untouched.
 */
object HealthLimitPreferences {
    private const val PREFS_NAME = "chronosync_health_limit_prefs"
    private const val KEY_MAX_STUDY_MINUTES = "max_study_minutes"
    private const val KEY_STRETCH_BREAK_MINUTES = "stretch_break_minutes"
    private const val KEY_DAILY_SITTING_LIMIT_MINUTES = "daily_sitting_limit_minutes"

    const val DEFAULT_MAX_STUDY_MINUTES = 30
    const val DEFAULT_STRETCH_BREAK_MINUTES = 5
    const val DEFAULT_DAILY_SITTING_LIMIT_MINUTES = 240

    fun normalizeMaxStudy(raw: Int): Int = raw.coerceIn(15, 60)
    fun normalizeStretchBreak(raw: Int): Int = raw.coerceIn(3, 15)
    fun normalizeDailySittingLimit(raw: Int): Int = raw.coerceIn(60, 480)

    fun loadMaxStudyMinutes(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return normalizeMaxStudy(prefs.getInt(KEY_MAX_STUDY_MINUTES, DEFAULT_MAX_STUDY_MINUTES))
    }

    fun saveMaxStudyMinutes(context: Context, minutes: Int) {
        val normalized = normalizeMaxStudy(minutes)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_MAX_STUDY_MINUTES, normalized)
            .apply()
    }

    fun loadStretchBreakMinutes(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return normalizeStretchBreak(prefs.getInt(KEY_STRETCH_BREAK_MINUTES, DEFAULT_STRETCH_BREAK_MINUTES))
    }

    fun saveStretchBreakMinutes(context: Context, minutes: Int) {
        val normalized = normalizeStretchBreak(minutes)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_STRETCH_BREAK_MINUTES, normalized)
            .apply()
    }

    fun loadDailySittingLimitMinutes(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return normalizeDailySittingLimit(prefs.getInt(KEY_DAILY_SITTING_LIMIT_MINUTES, DEFAULT_DAILY_SITTING_LIMIT_MINUTES))
    }

    fun saveDailySittingLimitMinutes(context: Context, minutes: Int) {
        val normalized = normalizeDailySittingLimit(minutes)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_DAILY_SITTING_LIMIT_MINUTES, normalized)
            .apply()
    }
}

val LocalThreeDEnabled = staticCompositionLocalOf { true }

/**
 * Pure-Kotlin 3D surface lighting & spring dynamics math helpers.
 * Zero Android runtime dependencies so all tilt, spotlight, and elastic stretch math is 100% unit-testable.
 */
object ThreeDLightingMath {
    const val DEFAULT_LIGHT_NORM_X = 0.22f
    const val DEFAULT_LIGHT_NORM_Y = 0.14f

    data class SurfaceTilt(
        val rotationX: Float,
        val rotationY: Float,
        val lightNormX: Float,
        val lightNormY: Float
    )

    val NeutralSurfaceTilt = SurfaceTilt(
        rotationX = 0f,
        rotationY = 0f,
        lightNormX = DEFAULT_LIGHT_NORM_X,
        lightNormY = DEFAULT_LIGHT_NORM_Y
    )

    /**
     * Computes physically plausible subtle 3D surface tilt and specular key-light position
     * from a pointer coordinate inside a card of size [width] x [height].
     */
    fun computeSurfaceTilt(
        touchX: Float,
        touchY: Float,
        width: Float,
        height: Float,
        maxTiltDeg: Float = 2.6f
    ): SurfaceTilt {
        if (width <= 0f || height <= 0f || maxTiltDeg <= 0f) return NeutralSurfaceTilt
        val normX = (touchX / width).coerceIn(0f, 1f)
        val normY = (touchY / height).coerceIn(0f, 1f)
        val centeredX = (normX * 2f - 1f).coerceIn(-1f, 1f)
        val centeredY = (normY * 2f - 1f).coerceIn(-1f, 1f)
        return SurfaceTilt(
            // Pressing near top edge pushes top away (+rotationX); pressing near bottom pushes bottom away (-rotationX)
            rotationX = (-centeredY * maxTiltDeg).coerceIn(-maxTiltDeg, maxTiltDeg),
            // Pressing near right edge pushes right away (+rotationY); pressing near left pushes left away (-rotationY)
            rotationY = (centeredX * maxTiltDeg).coerceIn(-maxTiltDeg, maxTiltDeg),
            lightNormX = normX.coerceIn(0.08f, 0.92f),
            lightNormY = normY.coerceIn(0.08f, 0.92f)
        )
    }

    /**
     * Maps a spring-animated dock tab slot index (0..itemCount-1) into a normalized horizontal
     * spotlight coordinate so the dock's specular highlight glides smoothly with the active tab.
     */
    fun computeDockSpotlightNormX(activeSlotFraction: Float, itemCount: Int): Float {
        if (itemCount <= 0) return 0.5f
        val clampedSlot = activeSlotFraction.coerceIn(0f, (itemCount - 1).toFloat())
        return ((clampedSlot + 0.5f) / itemCount.toFloat()).coerceIn(0.08f, 0.92f)
    }

    /**
     * Computes subtle elastic stretch (1.0..1.14) for the sliding active dock pill while it travels
     * between tabs under spring physics, returning cleanly to 1.0f at rest.
     */
    fun computePillTravelStretch(currentSlot: Float, targetSlot: Int): Float {
        val distance = abs(targetSlot.toFloat() - currentSlot)
        return (1f + (distance * 0.12f)).coerceIn(1f, 1.14f)
    }
}

/**
 * Calibrated spring physics presets shared across bottom navigation, pills, and 3D depth cards.
 */
object ChronoSpringSpecs {
    val DockReveal: SpringSpec<Float> = spring(
        dampingRatio = 0.70f,
        stiffness = 360f
    )
    val DockTuck: SpringSpec<Float> = spring(
        dampingRatio = 0.88f,
        stiffness = 430f
    )
    val PillGlide: SpringSpec<Float> = spring(
        dampingRatio = 0.74f,
        stiffness = 420f
    )
    val CardTilt: SpringSpec<Float> = spring(
        dampingRatio = 0.64f,
        stiffness = 450f
    )
    val CardEntrance: SpringSpec<Float> = spring(
        dampingRatio = 0.78f,
        stiffness = 310f
    )
    val NavIconFloat: SpringSpec<Float> = spring(
        dampingRatio = 0.58f,
        stiffness = 480f
    )
    val NavIconDp: SpringSpec<Dp> = spring(
        dampingRatio = 0.60f,
        stiffness = 460f
    )
    val ElevationDp: SpringSpec<Dp> = spring(
        dampingRatio = 0.72f,
        stiffness = 400f
    )
}

/**
 * Full-screen volumetric 3D animated stage placed behind ChronoSync content:
 * orbiting ambient depth orbs + subtle 3D perspective horizon lines reacting to the active section color.
 */
@Composable
fun ThreeDAmbientStage(
    accentColor: Color,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
    particleController: ParticleInteractionController? = null,
    secondaryAccentColor: Color? = null,
    highlightColor: Color? = null
) {
    val enabled = LocalThreeDEnabled.current
    val baseBg = MaterialTheme.colorScheme.background
    val smoothAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 550),
        label = "ambient_3d_accent"
    )
    val resolvedSecondary = secondaryAccentColor ?: if (darkTheme) Color(0xFF06B6D4) else smoothAccent
    val smoothSecondary by animateColorAsState(
        targetValue = resolvedSecondary,
        animationSpec = tween(durationMillis = 550),
        label = "ambient_3d_secondary"
    )
    val resolvedHighlight = highlightColor ?: if (darkTheme) Color(0xFFE0F2FE) else Color.White

    if (!enabled) {
        Box(modifier = modifier.background(baseBg))
        return
    }

    val tilt by rememberDeviceTiltState(enabled = enabled)

    val infiniteTransition = rememberInfiniteTransition(label = "three_d_stage")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "stage_orb_phase"
    )
    val gridScroll by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "stage_grid_scroll"
    )

    Box(modifier = modifier.background(baseBg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            // Soft vertical atmospheric backdrop
            drawRect(
                brush = Brush.verticalGradient(
                    colors = if (darkTheme) {
                        listOf(
                            baseBg,
                            smoothAccent.copy(alpha = 0.08f),
                            baseBg
                        )
                    } else {
                        listOf(
                            baseBg,
                            smoothAccent.copy(alpha = 0.06f),
                            baseBg
                        )
                    }
                )
            )

            // Floating volumetric 3D orb #1 (upper right) with subtle tilt parallax
            val orb1Center = Offset(
                x = w * (0.78f + 0.10f * cos(phase) + tilt.x * 0.055f),
                y = h * (0.16f + 0.05f * sin(phase * 1.2f) + tilt.y * 0.045f)
            )
            val orb1Radius = w * 0.56f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        smoothAccent.copy(alpha = if (darkTheme) 0.20f else 0.14f),
                        smoothAccent.copy(alpha = if (darkTheme) 0.06f else 0.04f),
                        Color.Transparent
                    ),
                    center = orb1Center,
                    radius = orb1Radius
                ),
                radius = orb1Radius,
                center = orb1Center
            )

            // Floating volumetric 3D orb #2 (lower left) with opposing parallax
            val orb2Center = Offset(
                x = w * (0.20f + 0.11f * sin(phase * 0.9f) - tilt.x * 0.042f),
                y = h * (0.76f + 0.06f * cos(phase) - tilt.y * 0.036f)
            )
            val orb2Radius = w * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        smoothSecondary.copy(alpha = if (darkTheme) 0.16f else 0.10f),
                        Color.Transparent
                    ),
                    center = orb2Center,
                    radius = orb2Radius
                ),
                radius = orb2Radius,
                center = orb2Center
            )

            // Subtle 3D perspective floor plane near bottom edge reacting smoothly to tilt
            val horizonY = h * (0.72f + tilt.y * 0.035f)
            val vanishX = w * (0.5f + tilt.x * 0.06f)
            val gridAlpha = if (darkTheme) 0.09f else 0.07f
            val lineColor = smoothAccent.copy(alpha = gridAlpha)

            // Perspective radiating rays
            val rayCount = 8
            for (i in -rayCount / 2..rayCount / 2) {
                val spread = (i.toFloat() / (rayCount / 2f)) * w * 1.15f
                drawLine(
                    color = lineColor,
                    start = Offset(vanishX + spread * 0.16f, horizonY),
                    end = Offset(vanishX + spread, h),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Animated horizontal depth parallels receding toward the horizon
            val depthSteps = 6
            for (step in 0 until depthSteps) {
                val t = ((step.toFloat() + gridScroll) / depthSteps.toFloat()).coerceIn(0f, 1f)
                val easedT = t * t
                val y = horizonY + (h - horizonY) * easedT
                drawLine(
                    color = smoothAccent.copy(alpha = gridAlpha * easedT),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = (0.8f + easedT * 0.8f).dp.toPx()
                )
            }
        }

        // Interactive floating 3D particle layer reacting to both touch & hardware tilt gestures
        ThreeDInteractiveParticleLayer(
            primaryColor = smoothAccent,
            secondaryColor = smoothSecondary,
            highlightColor = resolvedHighlight,
            darkTheme = darkTheme,
            controller = particleController,
            tilt = tilt,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Gives any Card or container subtle sculpted 3D depth lighting and responsive spring physics:
 * - Theme-aware directional key-light dome + colored ambient under-rim bounce glow
 * - Crisp top specular catch-light bevel fading into a grounded bottom shadow lip
 * - Non-consuming touch-reactive 3D spring micro-tilt & elevation press response (auto-releases on scroll)
 * - Smooth spring entrance settle when cards mount into view
 * - Optional continuous subtle 3D hover motion and sweeping glass light sheen
 */
fun Modifier.threeDDepthCard(
    accentColor: Color,
    cornerRadius: Dp = 20.dp,
    elevation: Dp = 10.dp,
    floating: Boolean = false,
    specularSweep: Boolean = false,
    interactiveTilt: Boolean = true,
    animateEntrance: Boolean = true
): Modifier = composed {
    val enabled = LocalThreeDEnabled.current
    if (!enabled) return@composed this

    val shape = RoundedCornerShape(cornerRadius)
    val density = LocalDensity.current.density
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f

    var cardSize by remember { mutableStateOf(IntSize.Zero) }
    var isPressed by remember { mutableStateOf(false) }
    var targetTilt by remember { mutableStateOf(ThreeDLightingMath.NeutralSurfaceTilt) }

    // Subtle spring entrance animation when card first composes
    val entranceProgress = remember { Animatable(if (animateEntrance) 0f else 1f) }
    LaunchedEffect(animateEntrance) {
        if (animateEntrance && entranceProgress.value < 1f) {
            entranceProgress.animateTo(
                targetValue = 1f,
                animationSpec = ChronoSpringSpecs.CardEntrance
            )
        }
    }

    val infiniteTransition = if (floating || specularSweep) {
        rememberInfiniteTransition(label = "three_d_card_motion")
    } else {
        null
    }

    val floatPhase by (infiniteTransition?.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "card_float_phase"
    ) ?: remember { mutableFloatStateOf(0f) })

    val sweepProgress by (infiniteTransition?.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "card_specular_sweep"
    ) ?: remember { mutableFloatStateOf(-1f) })

    // Smooth spring physics for touch-reactive micro-tilt, scale, elevation & dynamic specular light
    val springRotX by animateFloatAsState(
        targetValue = if (isPressed) targetTilt.rotationX else 0f,
        animationSpec = ChronoSpringSpecs.CardTilt,
        label = "card_spring_rot_x"
    )
    val springRotY by animateFloatAsState(
        targetValue = if (isPressed) targetTilt.rotationY else 0f,
        animationSpec = ChronoSpringSpecs.CardTilt,
        label = "card_spring_rot_y"
    )
    val springPressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.986f else 1f,
        animationSpec = ChronoSpringSpecs.CardTilt,
        label = "card_spring_press_scale"
    )
    val springLightX by animateFloatAsState(
        targetValue = if (isPressed) targetTilt.lightNormX else ThreeDLightingMath.DEFAULT_LIGHT_NORM_X,
        animationSpec = ChronoSpringSpecs.CardTilt,
        label = "card_spring_light_x"
    )
    val springLightY by animateFloatAsState(
        targetValue = if (isPressed) targetTilt.lightNormY else ThreeDLightingMath.DEFAULT_LIGHT_NORM_Y,
        animationSpec = ChronoSpringSpecs.CardTilt,
        label = "card_spring_light_y"
    )
    val pressGlowBoost by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = ChronoSpringSpecs.CardTilt,
        label = "card_press_glow_boost"
    )
    val animatedElevation by animateDpAsState(
        targetValue = if (isPressed) (elevation * 0.62f).coerceAtLeast(3.dp) else elevation,
        animationSpec = ChronoSpringSpecs.ElevationDp,
        label = "card_spring_elevation"
    )

    val floatTiltX = if (floating) sin(floatPhase) * 1.15f else 0f
    val floatTiltY = if (floating) cos(floatPhase) * 1.15f else 0f
    val hoverY = if (floating) sin(floatPhase) * 2.4f else 0f

    val enterFraction = entranceProgress.value.coerceIn(0f, 1.05f)
    val enterScale = 0.974f + 0.026f * enterFraction
    val enterTranslationPx = (1f - enterFraction) * 10f * density
    val enterRotX = (1f - enterFraction) * 2.4f

    val pointerModifier = if (interactiveTilt) {
        Modifier
            .onSizeChanged { cardSize = it }
            .pointerInput(enabled, interactiveTilt) {
                awaitPointerEventScope {
                    var downPosition: Offset? = null
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val activeChanges = event.changes.filter { it.pressed }
                        val firstChange = activeChanges.firstOrNull()
                        if (firstChange != null) {
                            val pos = firstChange.position
                            if (downPosition == null) {
                                downPosition = pos
                                if (cardSize.width > 0 && cardSize.height > 0) {
                                    targetTilt = ThreeDLightingMath.computeSurfaceTilt(
                                        touchX = pos.x,
                                        touchY = pos.y,
                                        width = cardSize.width.toFloat(),
                                        height = cardSize.height.toFloat(),
                                        maxTiltDeg = 2.4f
                                    )
                                }
                                isPressed = true
                            } else {
                                // Immediately release tilt if the user starts scrolling or dragging
                                val moved = hypot(
                                    (pos.x - downPosition.x).toDouble(),
                                    (pos.y - downPosition.y).toDouble()
                                ).toFloat()
                                if (moved > 18f) {
                                    isPressed = false
                                }
                            }
                        } else {
                            downPosition = null
                            if (isPressed) {
                                isPressed = false
                            }
                        }
                    }
                }
            }
    } else {
        Modifier
    }

    this
        .then(pointerModifier)
        .graphicsLayer {
            cameraDistance = 15f * density
            rotationX = floatTiltX + springRotX + enterRotX
            rotationY = floatTiltY + springRotY
            val combinedScale = springPressScale * enterScale
            scaleX = combinedScale
            scaleY = combinedScale
            translationY = hoverY + enterTranslationPx
            alpha = (0.72f + 0.28f * enterFraction).coerceIn(0f, 1f)
        }
        .shadow(
            elevation = animatedElevation,
            shape = shape,
            ambientColor = accentColor.copy(alpha = if (isLightSurface) 0.34f else 0.52f),
            spotColor = accentColor.copy(alpha = if (isLightSurface) 0.44f else 0.66f)
        )
        .drawWithContent {
            drawContent()
            val radiusPx = cornerRadius.toPx()
            val corner = CornerRadius(radiusPx, radiusPx)
            val keyHighlightAlpha = if (isLightSurface) {
                0.24f + 0.14f * pressGlowBoost
            } else {
                0.13f + 0.10f * pressGlowBoost
            }

            // 1. Subtle directional studio key-light dome (tracks touch press smoothly)
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = keyHighlightAlpha),
                        accentColor.copy(alpha = 0.05f + 0.05f * pressGlowBoost),
                        Color.Transparent
                    ),
                    center = Offset(size.width * springLightX, size.height * springLightY),
                    radius = size.maxDimension * 0.78f
                ),
                cornerRadius = corner
            )

            // 2. Subtle glossy top-to-bottom depth curvature veil
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isLightSurface) 0.16f else 0.09f),
                        Color.Transparent,
                        Color.Black.copy(alpha = if (isLightSurface) 0.06f else 0.18f)
                    )
                ),
                cornerRadius = corner
            )

            // 3. Delicate ambient accent under-rim bounce reflection on lower-right corner
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (isLightSurface) 0.08f else 0.13f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.86f, size.height * 0.94f),
                    radius = size.maxDimension * 0.52f
                ),
                cornerRadius = corner
            )

            // 4. Optional animated diagonal specular light sheen
            if (specularSweep && sweepProgress > -0.45f) {
                val bandX = size.width * sweepProgress
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (isLightSurface) 0.18f else 0.12f),
                            Color.Transparent
                        ),
                        start = Offset(bandX - size.width * 0.25f, 0f),
                        end = Offset(bandX + size.width * 0.25f, size.height)
                    ),
                    cornerRadius = corner
                )
            }

            // 5. Crisp 3D rim bevel (luminous top catch-light fading into tinted side & grounded bottom shadow)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (if (isLightSurface) 0.62f else 0.34f) + 0.12f * pressGlowBoost),
                        accentColor.copy(alpha = 0.22f + 0.14f * pressGlowBoost),
                        Color.Black.copy(alpha = if (isLightSurface) 0.14f else 0.32f)
                    )
                ),
                cornerRadius = corner,
                style = Stroke(width = 1.25.dp.toPx())
            )
        }
}

/**
 * Signature 3D Hero Slab for section headers (Schedules, Clock, AI, Settings):
 * living 3D micro-tilt, metallic specular shimmer sweep, extruded bottom ledge, and glowing bloom.
 */
fun Modifier.threeDHeroSlab(
    accentColor: Color,
    cornerRadius: Dp = 24.dp
): Modifier = composed {
    val enabled = LocalThreeDEnabled.current
    if (!enabled) return@composed this

    val shape = RoundedCornerShape(cornerRadius)
    val density = LocalDensity.current.density
    val infiniteTransition = rememberInfiniteTransition(label = "three_d_hero_slab")

    val wave by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "hero_wave"
    )
    val sheen by infiniteTransition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "hero_sheen"
    )

    this
        .graphicsLayer {
            cameraDistance = 15f * density
            rotationX = sin(wave) * 1.6f
            rotationY = cos(wave) * 1.7f
            translationY = sin(wave) * 2.2f
        }
        .shadow(
            elevation = 16.dp,
            shape = shape,
            ambientColor = accentColor.copy(alpha = 0.72f),
            spotColor = accentColor.copy(alpha = 0.82f)
        )
        .drawWithContent {
            drawContent()
            val radiusPx = cornerRadius.toPx()
            val corner = CornerRadius(radiusPx, radiusPx)

            // Volumetric highlight dome on top-left corner
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.26f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.18f, size.height * 0.12f),
                    radius = size.maxDimension * 0.72f
                ),
                cornerRadius = corner
            )

            // Animated glass light reflection sweep
            val sheenX = size.width * sheen
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    start = Offset(sheenX - size.width * 0.22f, 0f),
                    end = Offset(sheenX + size.width * 0.22f, size.height)
                ),
                cornerRadius = corner
            )

            // Extruded 3D bottom lip & top bright edge
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.48f),
                        Color.White.copy(alpha = 0.12f),
                        Color.Black.copy(alpha = 0.34f)
                    )
                ),
                cornerRadius = corner,
                style = Stroke(width = 1.6.dp.toPx())
            )
        }
}

/**
 * Tactile 3D push-down spring physics for interactive buttons/pills.
 */
fun Modifier.threeDPressTilt(pressed: Boolean): Modifier = composed {
    val enabled = LocalThreeDEnabled.current
    if (!enabled) return@composed this

    val density = LocalDensity.current.density
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = ChronoSpringSpecs.CardTilt,
        label = "three_d_press_scale"
    )
    val rotX by animateFloatAsState(
        targetValue = if (pressed) 6.5f else 0f,
        animationSpec = ChronoSpringSpecs.CardTilt,
        label = "three_d_press_tilt"
    )
    val pressY by animateFloatAsState(
        targetValue = if (pressed) 3.5f else 0f,
        animationSpec = ChronoSpringSpecs.CardTilt,
        label = "three_d_press_y"
    )

    this.graphicsLayer {
        cameraDistance = 12f * density
        scaleX = scale
        scaleY = scale
        rotationX = rotX
        translationY = pressY
    }
}

/**
 * Glossy 3D orb badge with spherical specular highlight and soft colored shadow.
 */
@Composable
fun ThreeDOrbIconBadge(
    icon: ImageVector,
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp
) {
    val onTint = NamedColorPalette.onColorFor(tint)
    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = 8.dp,
                shape = CircleShape,
                ambientColor = tint.copy(alpha = 0.65f),
                spotColor = tint.copy(alpha = 0.8f)
            )
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.42f),
                        tint.copy(alpha = 0.92f),
                        tint.copy(alpha = 0.65f)
                    ),
                    center = Offset(size.value * 0.7f, size.value * 0.5f)
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.65f),
                        tint.copy(alpha = 0.35f)
                    )
                ),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = onTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

data class DockNavItem(
    val id: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Two-tier 3D Bottom Navigation Assembly with subtle 3D depth lighting & smooth spring physics:
 * 1. Upper tier (positioned directly ABOVE the up-bar): Floating 3D Navigation Bar with a
 *    spring-gliding luminous glass active pill, active-tab tracking overhead spotlight,
 *    spring-lifted tab icons, Material ripple feedback, and glowing auto-hide countdown hairline.
 * 2. Bottom tier (anchored at the very bottom): Compact sculpted 3D "Up Bar" handle pill displaying
 *    the active section, dynamic studio depth lighting, spring-breathing grip bar, and animated
 *    up/down chevron. Clicking raises or tucks the 3D Navigation Bar smoothly with spring physics.
 */
@Composable
fun ThreeDAutoHideBottomDock(
    visible: Boolean,
    revealToken: Int,
    autoHideSeconds: Int,
    items: List<DockNavItem>,
    selectedId: String,
    accentColor: Color,
    onSelect: (String) -> Unit,
    onToggleUpBar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val threeDEnabled = LocalThreeDEnabled.current
    val density = LocalDensity.current.density
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f

    val smoothAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 360),
        label = "dock_smooth_accent"
    )

    // Smooth spring physics in BOTH expand and tuck directions
    val progressVisibility by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (visible) ChronoSpringSpecs.DockReveal else ChronoSpringSpecs.DockTuck,
        label = "three_d_dock_visibility"
    )

    val chevronRotation by animateFloatAsState(
        targetValue = if (visible) 180f else 0f,
        animationSpec = ChronoSpringSpecs.NavIconFloat,
        label = "up_bar_chevron_rotation"
    )

    val gripWidth by animateDpAsState(
        targetValue = if (visible) 40.dp else 28.dp,
        animationSpec = ChronoSpringSpecs.NavIconDp,
        label = "up_bar_grip_width"
    )

    val upBarElevation by animateDpAsState(
        targetValue = if (visible) 16.dp else 11.dp,
        animationSpec = ChronoSpringSpecs.ElevationDp,
        label = "up_bar_elevation"
    )

    val selectedIndex = items.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    val animatedSlot by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = ChronoSpringSpecs.PillGlide,
        label = "dock_sliding_pill_slot"
    )
    val spotlightNormX = ThreeDLightingMath.computeDockSpotlightNormX(animatedSlot, items.size)
    val pillTravelStretch = ThreeDLightingMath.computePillTravelStretch(animatedSlot, selectedIndex)

    // Smooth auto-hide countdown progress bar along the dock's bottom rim
    var countdownFraction by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(visible, revealToken, autoHideSeconds) {
        if (!visible) {
            countdownFraction = 0f
            return@LaunchedEffect
        }
        if (autoHideSeconds <= 0) {
            countdownFraction = 1f
            return@LaunchedEffect
        }
        val totalMs = autoHideSeconds * 1000L
        val stepMs = 40L
        var elapsed = 0L
        countdownFraction = 1f
        while (elapsed < totalMs) {
            delay(stepMs)
            elapsed += stepMs
            countdownFraction = (1f - (elapsed.toFloat() / totalMs.toFloat())).coerceIn(0f, 1f)
        }
        countdownFraction = 0f
    }

    val dockShape = RoundedCornerShape(28.dp)
    val upBarShape = RoundedCornerShape(999.dp)
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val surfaceLower = MaterialTheme.colorScheme.surfaceContainer
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val activeItem = items.firstOrNull { it.id == selectedId } ?: items.firstOrNull()

    val infiniteTransition = rememberInfiniteTransition(label = "dock_active_bob")
    val activeFloatPx by infiniteTransition.animateFloat(
        initialValue = -1.2f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dock_icon_bob"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Expandable 3D Navigation Bar positioned ABOVE the Bottom Up-Bar
        if (progressVisibility > 0.01f || visible) {
            Box(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        cameraDistance = 15f * density
                        val hiddenOffsetPx = 74.dp.toPx()
                        translationY = (1f - progressVisibility) * hiddenOffsetPx
                        rotationX = if (threeDEnabled) (1f - progressVisibility) * -32f else 0f
                        val s = 0.88f + 0.12f * progressVisibility
                        scaleX = s
                        scaleY = s
                        alpha = progressVisibility.coerceIn(0f, 1f)
                    }
                    .shadow(
                        elevation = 20.dp,
                        shape = dockShape,
                        ambientColor = smoothAccent.copy(alpha = if (isLightSurface) 0.42f else 0.65f),
                        spotColor = smoothAccent.copy(alpha = if (isLightSurface) 0.56f else 0.82f)
                    )
                    .clip(dockShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                surfaceColor.copy(alpha = 0.96f),
                                surfaceLower.copy(alpha = 0.98f)
                            )
                        )
                    )
                    .drawWithContent {
                        drawContent()
                        val r = 28.dp.toPx()
                        val cr = CornerRadius(r, r)

                        // Dynamic overhead studio spotlight gliding above the active tab
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isLightSurface) 0.28f else 0.14f),
                                    smoothAccent.copy(alpha = if (isLightSurface) 0.08f else 0.12f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * spotlightNormX, size.height * 0.08f),
                                radius = size.width * 0.44f
                            ),
                            cornerRadius = cr
                        )

                        // Subtle colored under-glow reflecting off the dock floor beneath the active pill
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    smoothAccent.copy(alpha = if (isLightSurface) 0.12f else 0.20f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * spotlightNormX, size.height * 0.98f),
                                radius = size.width * 0.34f
                            ),
                            cornerRadius = cr
                        )

                        // Top specular glass highlight & bottom 3D extrusion bevel
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isLightSurface) 0.68f else 0.38f),
                                    smoothAccent.copy(alpha = 0.26f),
                                    Color.Black.copy(alpha = if (isLightSurface) 0.16f else 0.36f)
                                )
                            ),
                            cornerRadius = cr,
                            style = Stroke(width = 1.4.dp.toPx())
                        )

                        // Subtle glowing auto-hide countdown hairline along bottom edge
                        if (autoHideSeconds > 0 && countdownFraction > 0.01f) {
                            val barWidth = (size.width - 44.dp.toPx()).coerceAtLeast(0f) * countdownFraction
                            val startX = (size.width - barWidth) / 2f
                            val y = size.height - 3.dp.toPx()
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        smoothAccent.copy(alpha = 0.25f),
                                        smoothAccent,
                                        smoothAccent.copy(alpha = 0.25f)
                                    ),
                                    startX = startX,
                                    endX = startX + barWidth
                                ),
                                start = Offset(startX, y),
                                end = Offset(startX + barWidth, y),
                                strokeWidth = 2.5.dp.toPx()
                            )
                        }
                    }
                    .testTag("three_d_auto_hide_dock")
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 7.dp)
                ) {
                    val itemCount = items.size.coerceAtLeast(1)
                    val slotWidth = maxWidth / itemCount
                    val slotWidthPx = with(LocalDensity.current) { slotWidth.toPx() }
                    val pillShape = RoundedCornerShape(20.dp)

                    // Spring-gliding 3D luminous active pill behind the tab icons
                    Box(
                        modifier = Modifier
                            .width(slotWidth)
                            .height(52.dp)
                            .padding(horizontal = 3.dp)
                            .graphicsLayer {
                                translationX = animatedSlot * slotWidthPx
                                scaleX = if (threeDEnabled) pillTravelStretch else 1f
                                translationY = if (threeDEnabled) -1.5.dp.toPx() + activeFloatPx * 0.4f else 0f
                            }
                            .shadow(
                                elevation = 10.dp,
                                shape = pillShape,
                                ambientColor = smoothAccent.copy(alpha = 0.55f),
                                spotColor = smoothAccent.copy(alpha = 0.72f)
                            )
                            .clip(pillShape)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        smoothAccent.copy(alpha = if (isLightSurface) 0.26f else 0.30f),
                                        smoothAccent.copy(alpha = if (isLightSurface) 0.14f else 0.18f)
                                    )
                                )
                            )
                            .drawWithContent {
                                drawContent()
                                val cr = CornerRadius(20.dp.toPx(), 20.dp.toPx())
                                // Overhead spherical catch-light on the gliding glass pill
                                drawRoundRect(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = if (isLightSurface) 0.46f else 0.24f),
                                            Color.Transparent
                                        ),
                                        center = Offset(size.width * 0.5f, size.height * 0.10f),
                                        radius = size.maxDimension * 0.72f
                                    ),
                                    cornerRadius = cr
                                )
                                // Crisp luminous rim bevel around the active pill
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = if (isLightSurface) 0.72f else 0.48f),
                                            smoothAccent.copy(alpha = 0.48f),
                                            Color.Black.copy(alpha = if (isLightSurface) 0.08f else 0.22f)
                                        )
                                    ),
                                    cornerRadius = cr,
                                    style = Stroke(width = 1.15.dp.toPx())
                                )
                            }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items.forEach { item ->
                            val isSelected = item.id == selectedId
                            val interactionSource = remember { MutableInteractionSource() }
                            val isPressed by interactionSource.collectIsPressedAsState()
                            val liftDp by animateDpAsState(
                                targetValue = if (isSelected) 2.5.dp else 0.dp,
                                animationSpec = ChronoSpringSpecs.NavIconDp,
                                label = "dock_item_lift"
                            )
                            val iconScale by animateFloatAsState(
                                targetValue = if (isSelected) 1.13f else 1f,
                                animationSpec = ChronoSpringSpecs.NavIconFloat,
                                label = "dock_icon_scale"
                            )
                            val contentTint by animateColorAsState(
                                targetValue = if (isSelected) smoothAccent else onSurfaceMuted,
                                animationSpec = tween(220),
                                label = "dock_item_tint"
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 3.dp)
                                    .threeDPressTilt(isPressed)
                                    .clip(pillShape)
                                    .clickable(
                                        enabled = visible,
                                        interactionSource = interactionSource,
                                        indication = ripple(bounded = true, color = smoothAccent),
                                        onClick = { onSelect(item.id) }
                                    )
                                    .padding(vertical = 6.dp, horizontal = 2.dp)
                                    .testTag(item.testTag),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.graphicsLayer {
                                        translationY = -liftDp.toPx() +
                                            if (threeDEnabled && isSelected) activeFloatPx * 0.65f else 0f
                                    }
                                ) {
                                    ThreeDAnimatedIcon(
                                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                        tint = contentTint,
                                        size = 22.dp,
                                        phaseOffset = items.indexOf(item) * 0.9f,
                                        spinGentle = isSelected,
                                        modifier = Modifier.graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    if (isSelected) {
                                        ThreeDAnimatedText(
                                            text = item.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = onSurface,
                                            depthColor = smoothAccent.copy(alpha = 0.42f),
                                            extrusionDepthDp = 1.0f,
                                            enableShimmer = true,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else {
                                        Text(
                                            text = item.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = onSurfaceMuted,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Bottom "Up Bar" trigger anchored at the very bottom — click to spring dock UP or tuck DOWN
        val upBarInteraction = remember { MutableInteractionSource() }
        val upBarPressed by upBarInteraction.collectIsPressedAsState()
        Box(
            modifier = Modifier
                .widthIn(min = 172.dp, max = 264.dp)
                .heightIn(min = 48.dp)
                .threeDPressTilt(upBarPressed)
                .shadow(
                    elevation = upBarElevation,
                    shape = upBarShape,
                    ambientColor = smoothAccent.copy(alpha = if (isLightSurface) 0.42f else 0.62f),
                    spotColor = smoothAccent.copy(alpha = if (isLightSurface) 0.56f else 0.80f)
                )
                .clip(upBarShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            surfaceColor.copy(alpha = 0.96f),
                            surfaceLower.copy(alpha = 0.98f)
                        )
                    )
                )
                .drawWithContent {
                    drawContent()
                    val cr = CornerRadius(size.height / 2f, size.height / 2f)
                    // Subtle overhead specular dome across the Up-Bar pill
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isLightSurface) 0.34f else 0.16f),
                                smoothAccent.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.10f),
                            radius = size.width * 0.62f
                        ),
                        cornerRadius = cr
                    )
                    // Crisp 3D pill rim bevel
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isLightSurface) 0.72f else 0.44f),
                                smoothAccent.copy(alpha = 0.46f),
                                Color.Black.copy(alpha = if (isLightSurface) 0.14f else 0.28f)
                            )
                        ),
                        cornerRadius = cr,
                        style = Stroke(width = 1.3.dp.toPx())
                    )
                }
                .clickable(
                    interactionSource = upBarInteraction,
                    indication = ripple(bounded = true, color = smoothAccent),
                    onClick = onToggleUpBar
                )
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .testTag("bottom_up_bar_trigger"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // Spring-breathing glowing grip pill on top of the up-bar
                Box(
                    modifier = Modifier
                        .width(gripWidth)
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    smoothAccent.copy(alpha = 0.45f),
                                    smoothAccent.copy(alpha = if (visible) 1f else 0.82f),
                                    smoothAccent.copy(alpha = 0.45f)
                                )
                            )
                        )
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeItem != null) {
                        Icon(
                            imageVector = activeItem.selectedIcon,
                            contentDescription = activeItem.label,
                            tint = smoothAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = activeItem.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = if (visible) "Collapse navigation bar" else "Expand navigation bar",
                        tint = smoothAccent,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer { rotationZ = chevronRotation }
                    )
                }
            }
        }
    }
}
