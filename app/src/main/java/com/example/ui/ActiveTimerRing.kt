package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ActiveTimerRun
import com.example.data.formatDurationSeconds
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Volumetric 3D animated circular progress gauge wrapping the active timer countdown readout:
 * extruded metallic track bevel, inner frosted specular core, glowing 3D torus arc, orbiting
 * light sphere at the arc head, and subtle live 3D gyroscopic tilt while running.
 */
@Composable
fun ActiveTimerCircularDisplay(
    run: ActiveTimerRun,
    accentColor: Color,
    isRinging: Boolean,
    modifier: Modifier = Modifier,
    diameter: Dp = 158.dp
) {
    val threeDEnabled = LocalThreeDEnabled.current
    val density = LocalDensity.current.density

    val targetProgress = when {
        run.finished -> 0f
        run.waitingForSchedule -> 1f
        else -> run.progress.coerceIn(0f, 1f)
    }

    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "active_timer_ring_progress"
    )

    val isLive = (run.running && !run.finished) || isRinging
    val infiniteTransition = if (threeDEnabled && isLive) {
        rememberInfiniteTransition(label = "timer_3d_gyro")
    } else {
        null
    }

    val gyroPhase by (infiniteTransition?.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isRinging) 1_400 else 5_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "timer_gyro_phase"
    ) ?: remember { mutableFloatStateOf(0f) })

    val pulseAlpha by (infiniteTransition?.animateFloat(
        initialValue = 0.14f,
        targetValue = if (isRinging) 0.42f else 0.26f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isRinging) 550 else 1_600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "timer_pulse_alpha"
    ) ?: remember { mutableFloatStateOf(0.14f) })

    val completedColor = Color(0xFF10B981)
    val lowTimeColor = Color(0xFFF59E0B)
    val errorColor = MaterialTheme.colorScheme.error
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    val coreSurface = MaterialTheme.colorScheme.surfaceContainerHigh
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.26f)

    val targetRingColor = when {
        isRinging -> errorColor
        run.finished -> completedColor
        run.running && targetProgress <= 0.20f -> lowTimeColor
        else -> accentColor
    }
    val ringColor by animateColorAsState(
        targetValue = targetRingColor,
        animationSpec = tween(durationMillis = 300),
        label = "active_timer_ring_color"
    )

    val formattedTime = formatDurationSeconds(run.remainingSeconds)
    val percentLeft = (targetProgress * 100f).roundToInt().coerceIn(0, 100)
    val subLabel = when {
        isRinging -> "TIME UP"
        run.finished -> "DONE"
        run.waitingForSchedule -> "READY"
        !run.running -> "$percentLeft% PAUSED"
        else -> "$percentLeft% LEFT"
    }

    Box(
        modifier = modifier
            .size(diameter)
            .graphicsLayer {
                if (threeDEnabled && isLive) {
                    cameraDistance = 12f * density
                    rotationX = sin(gyroPhase) * (if (isRinging) 8.5f else 5.5f)
                    rotationY = cos(gyroPhase) * (if (isRinging) 8.5f else 5.5f)
                    val s = if (isRinging) 1f + 0.03f * sin(gyroPhase * 2f) else 1f
                    scaleX = s
                    scaleY = s
                }
            }
            .testTag("active_timer_circular_progress_${run.runId}")
            .semantics(mergeDescendants = true) {
                contentDescription = "${run.label}, $formattedTime remaining, $percentLeft percent left"
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasSize = size.minDimension
            val strokeWidthPx = (canvasSize * 0.082f).coerceIn(9.dp.toPx(), 13.dp.toPx())
            val inset = strokeWidthPx / 2f + 6.dp.toPx()
            val arcDiameter = (canvasSize - inset * 2f).coerceAtLeast(1f)
            val arcTopLeft = Offset(
                x = (size.width - arcDiameter) / 2f,
                y = (size.height - arcDiameter) / 2f
            )
            val arcSize = Size(arcDiameter, arcDiameter)
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = arcDiameter / 2f

            // 1. Volumetric 3D ambient bloom behind the torus
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ringColor.copy(alpha = pulseAlpha),
                        ringColor.copy(alpha = pulseAlpha * 0.35f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius + strokeWidthPx * 0.9f
                ),
                radius = radius + strokeWidthPx * 0.9f,
                center = center
            )

            // 2. Sculpted 3D inner frosted dome core
            val coreRadius = (radius - strokeWidthPx * 0.65f).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.16f),
                        coreSurface.copy(alpha = 0.85f),
                        Color.Black.copy(alpha = 0.22f)
                    ),
                    center = Offset(center.x - coreRadius * 0.28f, center.y - coreRadius * 0.32f),
                    radius = coreRadius * 1.45f
                ),
                radius = coreRadius,
                center = center
            )

            // Inner specular glass ring rim
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.35f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.28f)
                    )
                ),
                radius = coreRadius,
                center = center,
                style = Stroke(width = 1.25.dp.toPx())
            )

            // 3. 12 subtle clock-face tick marks along the inner edge
            val innerTickOuter = radius - strokeWidthPx * 0.78f
            val innerTickInner = innerTickOuter - 4.dp.toPx()
            for (i in 0 until 12) {
                val angleRad = ((i * 30.0) - 90.0) * PI / 180.0
                val isQuarter = i % 3 == 0
                val startR = if (isQuarter) innerTickInner - 2.dp.toPx() else innerTickInner
                val cosA = cos(angleRad).toFloat()
                val sinA = sin(angleRad).toFloat()
                drawLine(
                    color = if (isQuarter) ringColor.copy(alpha = 0.55f) else tickColor,
                    start = Offset(center.x + cosA * startR, center.y + sinA * startR),
                    end = Offset(center.x + cosA * innerTickOuter, center.y + sinA * innerTickOuter),
                    strokeWidth = if (isQuarter) 2.2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 4. 3D Extruded track shadow (offset downward for physical thickness)
            val shadowOffset = Offset(0f, 3.dp.toPx())
            drawArc(
                color = Color.Black.copy(alpha = 0.32f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft + shadowOffset,
                size = arcSize,
                style = Stroke(width = strokeWidthPx + 1.dp.toPx(), cap = StrokeCap.Round)
            )

            // Recessed 360-degree metallic track
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
            )

            // 5. Volumetric 3D active torus arc (under-shadow + outer bloom + glossy sweep + specular ridge)
            val sweepAngle = (360f * animatedProgress).coerceIn(0f, 360f)
            if (sweepAngle > 0.5f) {
                // Soft outer neon glow around active arc
                drawArc(
                    color = ringColor.copy(alpha = 0.28f),
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidthPx * 1.55f, cap = StrokeCap.Round)
                )

                // Extruded dark lower thickness under the progress tube
                drawArc(
                    color = Color.Black.copy(alpha = 0.30f),
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = arcTopLeft + Offset(0f, 2.2.dp.toPx()),
                    size = arcSize,
                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
                )

                // Main sculpted progress torus
                drawArc(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            ringColor.copy(alpha = 0.92f),
                            ringColor,
                            ringColor.copy(alpha = 0.78f)
                        ),
                        start = Offset(arcTopLeft.x, arcTopLeft.y),
                        end = Offset(arcTopLeft.x + arcSize.width, arcTopLeft.y + arcSize.height)
                    ),
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
                )

                // Bright 3D specular highlight tube ridge running along the top center of the arc
                drawArc(
                    color = Color.White.copy(alpha = 0.42f),
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = arcTopLeft + Offset(0f, -1.dp.toPx()),
                    size = arcSize,
                    style = Stroke(width = strokeWidthPx * 0.26f, cap = StrokeCap.Round)
                )

                // Glossy 3D orbiting light sphere at the tip of the remaining arc
                if (!run.finished && sweepAngle < 359.5f) {
                    val tipAngleRad = (sweepAngle - 90f) * PI / 180.0
                    val tipOffset = Offset(
                        x = center.x + (radius * cos(tipAngleRad)).toFloat(),
                        y = center.y + (radius * sin(tipAngleRad)).toFloat()
                    )
                    // Sphere shadow
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.35f),
                        radius = strokeWidthPx * 0.62f,
                        center = tipOffset + Offset(0f, 2.dp.toPx())
                    )
                    // Sphere aura
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ringColor.copy(alpha = 0.55f),
                                Color.Transparent
                            ),
                            center = tipOffset,
                            radius = strokeWidthPx * 1.15f
                        ),
                        radius = strokeWidthPx * 1.15f,
                        center = tipOffset
                    )
                    // 3D shaded orb
                    val orbR = strokeWidthPx * 0.56f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White,
                                ringColor,
                                Color.Black.copy(alpha = 0.35f)
                            ),
                            center = tipOffset + Offset(-orbR * 0.32f, -orbR * 0.32f),
                            radius = orbR * 1.35f
                        ),
                        radius = orbR,
                        center = tipOffset
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ThreeDInlineEmoji(
                emoji = when {
                    isRinging -> "🔔"
                    run.finished -> "🎉"
                    run.waitingForSchedule -> "⏳"
                    !run.running -> "⏸️"
                    else -> "⏱️"
                },
                fontSize = 16.sp
            )
            ThreeDAnimatedText(
                text = formattedTime,
                fontFamily = JetBrainsMonoFontFamily,
                style = if (formattedTime.length > 5) {
                    MaterialTheme.typography.titleLarge
                } else {
                    MaterialTheme.typography.headlineMedium
                },
                fontWeight = FontWeight.ExtraBold,
                color = ringColor,
                depthColor = ringColor.copy(alpha = 0.42f),
                extrusionDepthDp = 1.6f,
                enableShimmer = isLive,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
            Text(
                text = subLabel,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center
            )
        }
    }
}
