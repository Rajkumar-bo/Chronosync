package com.example.ui

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NamedColorPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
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

val LocalThreeDEnabled = staticCompositionLocalOf { true }

/**
 * Full-screen volumetric 3D animated stage placed behind ChronoSync content:
 * orbiting ambient depth orbs + subtle 3D perspective horizon lines reacting to the active section color.
 */
@Composable
fun ThreeDAmbientStage(
    accentColor: Color,
    darkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val enabled = LocalThreeDEnabled.current
    val baseBg = MaterialTheme.colorScheme.background
    val smoothAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 550),
        label = "ambient_3d_accent"
    )

    if (!enabled) {
        Box(modifier = modifier.background(baseBg))
        return
    }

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

    Canvas(modifier = modifier.background(baseBg)) {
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

        // Floating volumetric 3D orb #1 (upper right)
        val orb1Center = Offset(
            x = w * (0.78f + 0.10f * cos(phase)),
            y = h * (0.16f + 0.05f * sin(phase * 1.2f))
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

        // Floating volumetric 3D orb #2 (lower left)
        val orb2Center = Offset(
            x = w * (0.20f + 0.11f * sin(phase * 0.9f)),
            y = h * (0.76f + 0.06f * cos(phase))
        )
        val orb2Radius = w * 0.62f
        val secondaryTint = if (darkTheme) Color(0xFF06B6D4) else smoothAccent
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondaryTint.copy(alpha = if (darkTheme) 0.15f else 0.10f),
                    Color.Transparent
                ),
                center = orb2Center,
                radius = orb2Radius
            ),
            radius = orb2Radius,
            center = orb2Center
        )

        // Subtle 3D perspective floor plane near bottom edge for spatial depth
        val horizonY = h * 0.72f
        val vanishX = w * 0.5f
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
}

/**
 * Gives any Card or container sculpted 3D volumetric thickness:
 * - Colored ambient/spot shadow glow
 * - Subtle top specular light bevel & darker extruded bottom 3D pedestal rim
 * - Optional continuous subtle 3D hover motion and sweeping glass light sheen
 */
fun Modifier.threeDDepthCard(
    accentColor: Color,
    cornerRadius: Dp = 20.dp,
    elevation: Dp = 10.dp,
    floating: Boolean = false,
    specularSweep: Boolean = false
): Modifier = composed {
    val enabled = LocalThreeDEnabled.current
    if (!enabled) return@composed this

    val shape = RoundedCornerShape(cornerRadius)
    val density = LocalDensity.current.density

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

    val tiltX = if (floating) sin(floatPhase) * 1.15f else 0f
    val tiltY = if (floating) cos(floatPhase) * 1.15f else 0f
    val hoverY = if (floating) sin(floatPhase) * 2.4f else 0f

    this
        .graphicsLayer {
            cameraDistance = 14f * density
            rotationX = tiltX
            rotationY = tiltY
            translationY = hoverY
        }
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = accentColor.copy(alpha = 0.55f),
            spotColor = accentColor.copy(alpha = 0.65f)
        )
        .drawWithContent {
            drawContent()
            val radiusPx = cornerRadius.toPx()
            val corner = CornerRadius(radiusPx, radiusPx)

            // Subtle glossy top-to-bottom lighting gradient for 3D curvature
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.11f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.16f)
                    )
                ),
                cornerRadius = corner
            )

            // Optional animated diagonal specular light sheen
            if (specularSweep && sweepProgress > -0.45f) {
                val bandX = size.width * sweepProgress
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.11f),
                            Color.Transparent
                        ),
                        start = Offset(bandX - size.width * 0.25f, 0f),
                        end = Offset(bandX + size.width * 0.25f, size.height)
                    ),
                    cornerRadius = corner
                )
            }

            // Crisp 3D rim bevel (bright top catch-light fading into tinted shadow bottom)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.34f),
                        accentColor.copy(alpha = 0.26f),
                        Color.Black.copy(alpha = 0.30f)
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
            rotationX = sin(wave) * 1.8f
            rotationY = cos(wave) * 1.9f
            translationY = sin(wave) * 2.5f
        }
        .shadow(
            elevation = 16.dp,
            shape = shape,
            ambientColor = accentColor.copy(alpha = 0.75f),
            spotColor = accentColor.copy(alpha = 0.85f)
        )
        .drawWithContent {
            drawContent()
            val radiusPx = cornerRadius.toPx()
            val corner = CornerRadius(radiusPx, radiusPx)

            // Volumetric highlight dome on top-left corner
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.24f),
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
                        Color.White.copy(alpha = 0.45f),
                        Color.White.copy(alpha = 0.10f),
                        Color.Black.copy(alpha = 0.35f)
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
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "three_d_press_scale"
    )
    val rotX by animateFloatAsState(
        targetValue = if (pressed) 7f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "three_d_press_tilt"
    )
    val pressY by animateFloatAsState(
        targetValue = if (pressed) 4f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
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
 * Two-tier 3D Bottom Navigation Assembly:
 * 1. Upper tier (positioned directly ABOVE the up-bar): Floating 3D Navigation Bar with all tabs
 *    and glowing auto-hide countdown hairline.
 * 2. Bottom tier (anchored at the very bottom): Compact 3D "Up Bar" handle pill displaying the
 *    active section and an animated up/down chevron. Clicking the up-bar raises the 3D Navigation
 *    Bar right above it; after the auto-hide timeout (or on second click / tab pick), the
 *    navigation bar smoothly folds back down into the bottom section.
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

    val progressVisibility by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (visible) {
            spring(
                dampingRatio = 0.74f,
                stiffness = Spring.StiffnessMediumLow
            )
        } else {
            tween(durationMillis = 300, easing = FastOutSlowInEasing)
        },
        label = "three_d_dock_visibility"
    )

    val chevronRotation by animateFloatAsState(
        targetValue = if (visible) 180f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "up_bar_chevron_rotation"
    )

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

    val dockShape = RoundedCornerShape(26.dp)
    val upBarShape = RoundedCornerShape(999.dp)
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val activeItem = items.firstOrNull { it.id == selectedId } ?: items.firstOrNull()

    val infiniteTransition = rememberInfiniteTransition(label = "dock_active_bob")
    val activeFloatPx by infiniteTransition.animateFloat(
        initialValue = -1.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_800, easing = FastOutSlowInEasing),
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
                        cameraDistance = 14f * density
                        val hiddenOffsetPx = 76.dp.toPx()
                        translationY = (1f - progressVisibility) * hiddenOffsetPx
                        rotationX = if (threeDEnabled) (1f - progressVisibility) * -36f else 0f
                        val s = 0.86f + 0.14f * progressVisibility
                        scaleX = s
                        scaleY = s
                        alpha = progressVisibility.coerceIn(0f, 1f)
                    }
                    .shadow(
                        elevation = 18.dp,
                        shape = dockShape,
                        ambientColor = accentColor.copy(alpha = 0.65f),
                        spotColor = accentColor.copy(alpha = 0.80f)
                    )
                    .clip(dockShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                surfaceColor.copy(alpha = 0.97f),
                                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.98f)
                            )
                        )
                    )
                    .drawWithContent {
                        drawContent()
                        val r = 26.dp.toPx()
                        val cr = CornerRadius(r, r)

                        // Top specular glass highlight & bottom 3D extrusion bevel
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.38f),
                                    accentColor.copy(alpha = 0.28f),
                                    Color.Black.copy(alpha = 0.34f)
                                )
                            ),
                            cornerRadius = cr,
                            style = Stroke(width = 1.5.dp.toPx())
                        )

                        // Subtle glowing auto-hide countdown hairline along bottom edge
                        if (autoHideSeconds > 0 && countdownFraction > 0.01f) {
                            val barWidth = (size.width - 44.dp.toPx()).coerceAtLeast(0f) * countdownFraction
                            val startX = (size.width - barWidth) / 2f
                            val y = size.height - 3.dp.toPx()
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        accentColor.copy(alpha = 0.25f),
                                        accentColor,
                                        accentColor.copy(alpha = 0.25f)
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { item ->
                        val isSelected = item.id == selectedId
                        val interactionSource = remember { MutableInteractionSource() }
                        val isPressed by interactionSource.collectIsPressedAsState()
                        val liftDp by animateDpAsState(
                            targetValue = if (isSelected) 3.dp else 0.dp,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "dock_item_lift"
                        )
                        val itemBg by animateColorAsState(
                            targetValue = if (isSelected) accentColor.copy(alpha = 0.22f) else Color.Transparent,
                            animationSpec = tween(220),
                            label = "dock_item_bg"
                        )
                        val contentTint by animateColorAsState(
                            targetValue = if (isSelected) accentColor else onSurfaceMuted,
                            animationSpec = tween(220),
                            label = "dock_item_tint"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .padding(horizontal = 2.dp)
                                .threeDPressTilt(isPressed)
                                .graphicsLayer {
                                    translationY = -liftDp.toPx() +
                                        if (threeDEnabled && isSelected) activeFloatPx else 0f
                                }
                                .then(
                                    if (isSelected) {
                                        Modifier
                                            .shadow(
                                                elevation = 8.dp,
                                                shape = RoundedCornerShape(18.dp),
                                                ambientColor = accentColor.copy(alpha = 0.55f),
                                                spotColor = accentColor.copy(alpha = 0.70f)
                                            )
                                            .border(
                                                width = 1.dp,
                                                brush = Brush.verticalGradient(
                                                    colors = listOf(
                                                        Color.White.copy(alpha = 0.45f),
                                                        accentColor.copy(alpha = 0.45f)
                                                    )
                                                ),
                                                shape = RoundedCornerShape(18.dp)
                                            )
                                    } else {
                                        Modifier
                                    }
                                )
                                .clip(RoundedCornerShape(18.dp))
                                .background(itemBg)
                                .clickable(
                                    enabled = visible,
                                    interactionSource = interactionSource,
                                    indication = null,
                                    onClick = { onSelect(item.id) }
                                )
                                .padding(vertical = 6.dp, horizontal = 2.dp)
                                .testTag(item.testTag),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label,
                                    tint = contentTint,
                                    modifier = Modifier.size(if (isSelected) 22.dp else 20.dp)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) onSurface else onSurfaceMuted,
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

        // 2. Bottom "Up Bar" trigger anchored at the very bottom — click to pop dock UP or tuck it DOWN
        val upBarInteraction = remember { MutableInteractionSource() }
        val upBarPressed by upBarInteraction.collectIsPressedAsState()
        Box(
            modifier = Modifier
                .widthIn(min = 168.dp, max = 260.dp)
                .heightIn(min = 48.dp)
                .threeDPressTilt(upBarPressed)
                .shadow(
                    elevation = if (visible) 14.dp else 10.dp,
                    shape = upBarShape,
                    ambientColor = accentColor.copy(alpha = 0.60f),
                    spotColor = accentColor.copy(alpha = 0.78f)
                )
                .clip(upBarShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            surfaceColor.copy(alpha = 0.96f),
                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.98f)
                        )
                    )
                )
                .border(
                    width = 1.25.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.42f),
                            accentColor.copy(alpha = 0.45f),
                            Color.Black.copy(alpha = 0.25f)
                        )
                    ),
                    shape = upBarShape
                )
                .clickable(
                    interactionSource = upBarInteraction,
                    indication = null,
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
                // Sleek glowing grip pill on top of the up-bar
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(accentColor.copy(alpha = if (visible) 0.95f else 0.72f))
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeItem != null) {
                        Icon(
                            imageVector = activeItem.selectedIcon,
                            contentDescription = activeItem.label,
                            tint = accentColor,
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
                        imageVector = androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp,
                        contentDescription = if (visible) "Collapse navigation bar" else "Expand navigation bar",
                        tint = accentColor,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer { rotationZ = chevronRotation }
                    )
                }
            }
        }
    }
}

