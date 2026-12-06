package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.ActiveTimerRun
import com.example.data.formatDurationSeconds
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Circular progress gauge wrapping the active timer countdown readout so users can see
 * remaining time at a glance without reading exact digits.
 */
@Composable
fun ActiveTimerCircularDisplay(
    run: ActiveTimerRun,
    accentColor: Color,
    isRinging: Boolean,
    modifier: Modifier = Modifier,
    diameter: Dp = 152.dp
) {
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

    val completedColor = Color(0xFF10B981)
    val lowTimeColor = Color(0xFFF59E0B)
    val errorColor = MaterialTheme.colorScheme.error
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)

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
            .testTag("active_timer_circular_progress_${run.runId}")
            .semantics(mergeDescendants = true) {
                contentDescription = "${run.label}, $formattedTime remaining, $percentLeft percent left"
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasSize = size.minDimension
            val strokeWidthPx = (canvasSize * 0.072f).coerceIn(8.dp.toPx(), 12.dp.toPx())
            val inset = strokeWidthPx / 2f + 4.dp.toPx()
            val arcDiameter = (canvasSize - inset * 2f).coerceAtLeast(1f)
            val arcTopLeft = Offset(
                x = (size.width - arcDiameter) / 2f,
                y = (size.height - arcDiameter) / 2f
            )
            val arcSize = Size(arcDiameter, arcDiameter)
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = arcDiameter / 2f

            // Soft radial atmosphere behind the timer readout
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ringColor.copy(alpha = if (isRinging) 0.22f else 0.12f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )

            // 12 subtle clock-face tick marks along the inner edge for instant fraction reading
            val innerTickOuter = radius - strokeWidthPx * 0.72f
            val innerTickInner = innerTickOuter - 4.dp.toPx()
            for (i in 0 until 12) {
                val angleRad = ((i * 30.0) - 90.0) * PI / 180.0
                val isQuarter = i % 3 == 0
                val startR = if (isQuarter) innerTickInner - 2.dp.toPx() else innerTickInner
                val cosA = cos(angleRad).toFloat()
                val sinA = sin(angleRad).toFloat()
                drawLine(
                    color = if (isQuarter) tickColor.copy(alpha = 0.42f) else tickColor,
                    start = Offset(center.x + cosA * startR, center.y + sinA * startR),
                    end = Offset(center.x + cosA * innerTickOuter, center.y + sinA * innerTickOuter),
                    strokeWidth = if (isQuarter) 2.dp.toPx() else 1.25.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Full 360-degree background track
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
            )

            // Active remaining-time progress arc
            val sweepAngle = (360f * animatedProgress).coerceIn(0f, 360f)
            if (sweepAngle > 0.5f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
                )

                // Leading indicator dot at the tip of the remaining arc
                if (!run.finished && sweepAngle < 359.5f) {
                    val tipAngleRad = (sweepAngle - 90f) * PI / 180.0
                    val tipOffset = Offset(
                        x = center.x + (radius * cos(tipAngleRad)).toFloat(),
                        y = center.y + (radius * sin(tipAngleRad)).toFloat()
                    )
                    drawCircle(
                        color = ringColor.copy(alpha = 0.30f),
                        radius = strokeWidthPx * 0.85f,
                        center = tipOffset
                    )
                    drawCircle(
                        color = Color.White,
                        radius = strokeWidthPx * 0.30f,
                        center = tipOffset
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = formattedTime,
                fontFamily = JetBrainsMonoFontFamily,
                style = if (formattedTime.length > 5) {
                    MaterialTheme.typography.titleLarge
                } else {
                    MaterialTheme.typography.headlineMedium
                },
                fontWeight = FontWeight.Bold,
                color = ringColor,
                maxLines = 1,
                softWrap = false,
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
