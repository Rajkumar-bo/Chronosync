package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private enum class ConfettiShape {
    RIBBON,
    DOT,
    DIAMOND
}

private data class ConfettiParticle(
    val originXFraction: Float,
    val originYFraction: Float,
    val velocityXFraction: Float,
    val velocityYFraction: Float,
    val gravityFraction: Float,
    val swayAmplitudeFraction: Float,
    val swayFrequency: Float,
    val swayPhase: Float,
    val initialRotationDeg: Float,
    val spinSpeedDeg: Float,
    val tumbleSpeed: Float,
    val widthDp: Float,
    val heightDp: Float,
    val delayFraction: Float,
    val colorIndex: Int,
    val shape: ConfettiShape
)

/**
 * Lightweight, non-interactive Canvas confetti overlay that plays a gentle celebratory burst
 * when a scheduled timer completes, then fades out smoothly without obstructing UI touches.
 */
@Composable
fun SubtleConfettiOverlay(
    celebrationId: Long,
    accentColor: Color,
    onAnimationFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = remember(accentColor) {
        listOf(
            accentColor,
            Color(0xFF10B981), // Emerald success
            Color(0xFFFBBF24), // Warm gold
            Color(0xFF38BDF8), // Sky cyan
            Color(0xFFFB7185), // Soft coral
            Color(0xFFA78BFA)  // Soft violet
        )
    }

    val particles = remember(celebrationId) {
        val rng = Random(celebrationId)
        List(38) {
            val angleSpread = rng.nextFloat() * 2f - 1f // -1..1
            val shape = when (rng.nextInt(10)) {
                in 0..5 -> ConfettiShape.RIBBON
                in 6..8 -> ConfettiShape.DOT
                else -> ConfettiShape.DIAMOND
            }
            ConfettiParticle(
                originXFraction = 0.5f + angleSpread * 0.24f,
                originYFraction = 0.10f + rng.nextFloat() * 0.08f,
                velocityXFraction = angleSpread * (0.14f + rng.nextFloat() * 0.16f),
                velocityYFraction = -(0.12f + rng.nextFloat() * 0.14f),
                gravityFraction = 0.42f + rng.nextFloat() * 0.22f,
                swayAmplitudeFraction = 0.012f + rng.nextFloat() * 0.018f,
                swayFrequency = 2.2f + rng.nextFloat() * 2.4f,
                swayPhase = rng.nextFloat() * (2f * PI.toFloat()),
                initialRotationDeg = rng.nextFloat() * 360f,
                spinSpeedDeg = (rng.nextFloat() * 2f - 1f) * 240f,
                tumbleSpeed = 4.5f + rng.nextFloat() * 4.5f,
                widthDp = if (shape == ConfettiShape.RIBBON) 5.5f + rng.nextFloat() * 3.5f else 4.5f + rng.nextFloat() * 2.5f,
                heightDp = if (shape == ConfettiShape.RIBBON) 9f + rng.nextFloat() * 5f else 4.5f + rng.nextFloat() * 2.5f,
                delayFraction = rng.nextFloat() * 0.14f,
                colorIndex = rng.nextInt(6),
                shape = shape
            )
        }
    }

    val progress = remember(celebrationId) { Animatable(0f) }

    LaunchedEffect(celebrationId) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2_600, easing = LinearEasing)
        )
        onAnimationFinished()
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("scheduled_timer_confetti_overlay")
    ) {
        val globalT = progress.value
        if (globalT <= 0f || globalT >= 1f) return@Canvas

        val w = size.width
        val h = size.height
        val densityPx = density

        for (p in particles) {
            val localT = ((globalT - p.delayFraction) / (1f - p.delayFraction)).coerceIn(0f, 1f)
            if (localT <= 0f) continue

            // Gentle ease-in at birth and smooth fade-out over the last 38% of lifetime
            val fadeIn = (localT / 0.08f).coerceIn(0f, 1f)
            val fadeOut = if (localT > 0.62f) {
                (1f - ((localT - 0.62f) / 0.38f)).coerceIn(0f, 1f)
            } else {
                1f
            }
            val alpha = 0.80f * fadeIn * fadeOut
            if (alpha <= 0.01f) continue

            // Mild air-drag curve so ribbons bloom outward then float gently downward
            val dragT = localT * (1f - 0.25f * localT)
            val swayX = sin(localT * p.swayFrequency * (2f * PI.toFloat()) + p.swayPhase) * p.swayAmplitudeFraction
            val x = (p.originXFraction + p.velocityXFraction * dragT + swayX) * w
            val y = (p.originYFraction + p.velocityYFraction * dragT + 0.5f * p.gravityFraction * localT * localT) * h

            if (y < -40f || y > h + 40f || x < -40f || x > w + 40f) continue

            val color = palette[p.colorIndex % palette.size].copy(alpha = alpha)
            val rotation = p.initialRotationDeg + p.spinSpeedDeg * localT
            val flutterScale = (0.35f + 0.65f * abs(cos(localT * p.tumbleSpeed + p.swayPhase)))
            val pw = p.widthDp * densityPx * flutterScale
            val ph = p.heightDp * densityPx

            when (p.shape) {
                ConfettiShape.RIBBON -> {
                    rotate(degrees = rotation, pivot = Offset(x, y)) {
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x - pw / 2f, y - ph / 2f),
                            size = Size(pw, ph),
                            cornerRadius = CornerRadius(pw * 0.45f, pw * 0.45f)
                        )
                    }
                }

                ConfettiShape.DOT -> {
                    drawCircle(
                        color = color,
                        radius = (p.widthDp * densityPx) * 0.45f,
                        center = Offset(x, y)
                    )
                }

                ConfettiShape.DIAMOND -> {
                    rotate(degrees = rotation + 45f, pivot = Offset(x, y)) {
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x - pw / 2f, y - pw / 2f),
                            size = Size(pw, pw),
                            cornerRadius = CornerRadius(1.5f * densityPx, 1.5f * densityPx)
                        )
                    }
                }
            }
        }
    }
}
