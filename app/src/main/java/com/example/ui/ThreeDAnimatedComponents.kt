package com.example.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BuiltInTags
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Maps built-in and custom sections to expressive emojis rendered inside 3D glass medallions.
 */
fun sectionEmojiForTag(tagId: String, isHistory: Boolean = false): String = when {
    isHistory || tagId == SCHEDULE_HISTORY_SECTION_ID -> "📜"
    tagId == BuiltInTags.COLLEGE -> "🎓"
    tagId == BuiltInTags.VACATION -> "🏖️"
    tagId == BuiltInTags.CALL_LIST -> "📞"
    else -> "🏷️"
}

/**
 * Subtle expressive emoji paired with each day of the week.
 */
fun weekdayEmojiForIso(isoDay: Int?): String = when (isoDay) {
    null -> "🗓️"
    1 -> "🚀"
    2 -> "⚡"
    3 -> "🌟"
    4 -> "🎯"
    5 -> "🔥"
    6 -> "🎉"
    7 -> "☀️"
    else -> "📅"
}

/**
 * Extruded, animated 3D heading/counter text with layered depth shadow, subtle perspective
 * float, and a sweeping specular light reflection across the foreground text.
 */
@Composable
fun ThreeDAnimatedText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    depthColor: Color = Color.Black.copy(alpha = 0.36f),
    highlightColor: Color = Color.White,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    fontSize: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign? = null,
    extrusionDepthDp: Float = 1.6f,
    enableShimmer: Boolean = true,
    enablePerspectiveFloat: Boolean = false,
    phaseOffset: Float = 0f
) {
    val threeDEnabled = LocalThreeDEnabled.current
    val density = LocalDensity.current.density

    val infinite = if (threeDEnabled && (enableShimmer || enablePerspectiveFloat)) {
        rememberInfiniteTransition(label = "three_d_text_anim")
    } else {
        null
    }

    val shimmerPhase by (infinite?.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "three_d_text_shimmer"
    ) ?: remember { mutableFloatStateOf(-0.35f) })

    val floatPhase by (infinite?.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "three_d_text_float"
    ) ?: remember { mutableFloatStateOf(0f) })

    val resolvedStyle = style.merge(
        TextStyle(
            fontWeight = fontWeight,
            fontFamily = fontFamily,
            fontSize = fontSize,
            textAlign = textAlign ?: style.textAlign
        )
    )

    if (!threeDEnabled) {
        Text(
            text = text,
            modifier = modifier,
            style = resolvedStyle,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            softWrap = maxLines > 1
        )
        return
    }

    val wave = sin(floatPhase + phaseOffset)
    val depthFar = (extrusionDepthDp * 1.15f).dp
    val depthMid = (extrusionDepthDp * 0.58f).dp

    Box(
        modifier = modifier.graphicsLayer {
            if (enablePerspectiveFloat) {
                cameraDistance = 12f * density
                rotationX = wave * 4.5f
                rotationY = cos(floatPhase + phaseOffset) * 5.2f
                translationY = wave * 1.5f * density
            }
        }
    ) {
        // Far extruded 3D shadow face (purely decorative for TalkBack)
        Text(
            text = text,
            style = resolvedStyle,
            color = depthColor.copy(alpha = (depthColor.alpha * 0.55f).coerceIn(0f, 1f)),
            maxLines = maxLines,
            overflow = overflow,
            softWrap = maxLines > 1,
            modifier = Modifier
                .offset(x = depthFar * 0.65f, y = depthFar)
                .clearAndSetSemantics {}
        )
        // Mid extruded bevel face
        Text(
            text = text,
            style = resolvedStyle,
            color = depthColor,
            maxLines = maxLines,
            overflow = overflow,
            softWrap = maxLines > 1,
            modifier = Modifier
                .offset(x = depthMid * 0.55f, y = depthMid)
                .clearAndSetSemantics {}
        )
        // Primary front face with optional sweeping specular glint
        Text(
            text = text,
            style = resolvedStyle,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            softWrap = maxLines > 1,
            modifier = Modifier.drawWithContent {
                drawContent()
                if (enableShimmer) {
                    val beamX = size.width * shimmerPhase
                    val beamWidth = (size.width * 0.34f).coerceAtLeast(36f)
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                highlightColor.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            start = Offset(beamX - beamWidth, 0f),
                            end = Offset(beamX + beamWidth, size.height)
                        )
                    )
                }
            }
        )
    }
}

/**
 * Sculpted, glossy 3D glass medallion wrapping an animated emoji with overhead specular
 * dome highlight, pulsing colored aura, gentle vertical levitation, and subtle 3D wobble.
 */
@Composable
fun ThreeDAnimatedEmoji(
    emoji: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    emojiFontSize: TextUnit = 21.sp,
    contentDescription: String? = null,
    shape: Shape = RoundedCornerShape(size * 0.34f),
    phaseOffset: Float = 0f,
    enableOrbitRing: Boolean = false
) {
    val threeDEnabled = LocalThreeDEnabled.current
    val density = LocalDensity.current.density

    val infinite = if (threeDEnabled) {
        rememberInfiniteTransition(label = "three_d_emoji_anim")
    } else {
        null
    }
    val phase by (infinite?.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "three_d_emoji_phase"
    ) ?: remember { mutableFloatStateOf(0f) })

    val bob = sin(phase + phaseOffset)
    val sway = cos(phase * 0.9f + phaseOffset)
    val glowPulse = 0.5f + 0.5f * sin(phase * 1.4f + phaseOffset)

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                if (threeDEnabled) {
                    cameraDistance = 10f * density
                    translationY = bob * 2.2f * density
                    rotationZ = sway * 6.5f
                    rotationY = bob * 10f
                    rotationX = -sway * 7f
                    val s = 1f + 0.04f * glowPulse
                    scaleX = s
                    scaleY = s
                }
            }
            .shadow(
                elevation = if (threeDEnabled) (6 + 4 * glowPulse).dp else 4.dp,
                shape = shape,
                ambientColor = accentColor.copy(alpha = 0.55f),
                spotColor = accentColor.copy(alpha = 0.72f)
            )
            .clip(shape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.42f),
                        accentColor.copy(alpha = 0.36f),
                        accentColor.copy(alpha = 0.80f),
                        Color.Black.copy(alpha = 0.25f)
                    ),
                    center = Offset(size.value * density * 0.30f, size.value * density * 0.24f),
                    radius = size.value * density * 1.1f
                )
            )
            .border(
                width = 1.25.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.78f),
                        accentColor.copy(alpha = 0.55f),
                        Color.Black.copy(alpha = 0.25f)
                    )
                ),
                shape = shape
            )
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        // Inner specular glass dome shine + optional orbiting 3D spark ring
        Canvas(modifier = Modifier.matchParentSize()) {
            val cr = CornerRadius(this.size.minDimension * 0.34f, this.size.minDimension * 0.34f)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.46f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = this.size.height * 0.48f
                ),
                size = this.size.copy(height = this.size.height * 0.50f),
                cornerRadius = cr
            )
            if (enableOrbitRing && threeDEnabled) {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val ringR = this.size.minDimension * 0.44f
                val angle = phase + phaseOffset
                drawCircle(
                    color = Color.White.copy(alpha = 0.24f),
                    radius = ringR,
                    center = center,
                    style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.88f),
                    radius = 2.2.dp.toPx(),
                    center = Offset(
                        center.x + cos(angle) * ringR,
                        center.y + sin(angle) * ringR
                    )
                )
            }
        }
        Text(
            text = emoji,
            fontSize = emojiFontSize,
            textAlign = TextAlign.Center,
            modifier = Modifier.graphicsLayer {
                if (threeDEnabled) {
                    translationY = -bob * 0.8f * density
                }
            }
        )
    }
}

/**
 * Lightweight animated inline 3D emoji for compact pills, chips, and titles.
 */
@Composable
fun ThreeDInlineEmoji(
    emoji: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 15.sp,
    phaseOffset: Float = 0f
) {
    val threeDEnabled = LocalThreeDEnabled.current
    val density = LocalDensity.current.density
    val phase = if (threeDEnabled) {
        val infinite = rememberInfiniteTransition(label = "inline_3d_emoji")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3_200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "inline_3d_emoji_phase"
        )
        p
    } else {
        0f
    }

    Text(
        text = emoji,
        fontSize = fontSize,
        modifier = modifier.graphicsLayer {
            if (threeDEnabled) {
                translationY = sin(phase + phaseOffset) * 1.4f * density
                rotationZ = cos(phase + phaseOffset) * 6f
                cameraDistance = 8f * density
                rotationY = sin(phase + phaseOffset) * 8f
            }
        }
    )
}

/**
 * Floating 3D extruded Material icon with depth shadow copy and animated perspective bob.
 */
@Composable
fun ThreeDAnimatedIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    depthColor: Color = Color.Black.copy(alpha = 0.34f),
    phaseOffset: Float = 0f,
    spinGentle: Boolean = false
) {
    val threeDEnabled = LocalThreeDEnabled.current
    val density = LocalDensity.current.density

    val infinite = if (threeDEnabled) {
        rememberInfiniteTransition(label = "three_d_icon_anim")
    } else {
        null
    }
    val phase by (infinite?.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "three_d_icon_phase"
    ) ?: remember { mutableFloatStateOf(0f) })

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                if (threeDEnabled) {
                    cameraDistance = 9f * density
                    translationY = sin(phase + phaseOffset) * 1.6f * density
                    rotationY = if (spinGentle) sin(phase + phaseOffset) * 20f else sin(phase + phaseOffset) * 10f
                    rotationX = cos(phase + phaseOffset) * 7f
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (threeDEnabled) {
            Icon(
                imageVector = imageVector,
                contentDescription = null,
                tint = depthColor,
                modifier = Modifier
                    .size(size)
                    .offset(x = 1.dp, y = 1.6.dp)
                    .clearAndSetSemantics {}
            )
        }
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}

/**
 * Living 3D hologram/video-style media frame wrapping a generated 3D artwork drawable with
 * continuous smooth Ken Burns zoom/pan, gentle 3D perspective orbit tilt, moving diagonal
 * glass sheen, and floating glowing particles.
 */
@Composable
fun ThreeDAnimatedMediaStage(
    @DrawableRes drawableRes: Int,
    contentDescription: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    scrimColor: Color = Color(0xCC060B18),
    tintOverlayAlpha: Float = 0.52f,
    enableTilt: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val threeDEnabled = LocalThreeDEnabled.current
    val density = LocalDensity.current.density
    val shape = RoundedCornerShape(cornerRadius)

    val infinite = if (threeDEnabled) {
        rememberInfiniteTransition(label = "three_d_media_stage")
    } else {
        null
    }
    val kenBurns by (infinite?.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "media_ken_burns"
    ) ?: remember { mutableFloatStateOf(0.5f) })

    val orbitPhase by (infinite?.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "media_orbit"
    ) ?: remember { mutableFloatStateOf(0f) })

    val sheenPos by (infinite?.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "media_sheen"
    ) ?: remember { mutableFloatStateOf(-0.5f) })

    Box(
        modifier = modifier
            .graphicsLayer {
                if (threeDEnabled && enableTilt) {
                    cameraDistance = 16f * density
                    rotationX = sin(orbitPhase) * 2.4f
                    rotationY = cos(orbitPhase) * 3.0f
                }
            }
            .threeDHeroSlab(accentColor = accentColor, cornerRadius = cornerRadius)
            .clip(shape)
            .border(
                width = 1.3.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.52f),
                        accentColor.copy(alpha = 0.48f),
                        Color.Black.copy(alpha = 0.32f)
                    )
                ),
                shape = shape
            )
    ) {
        // Animated 3D artwork layer (Ken Burns zoom + gentle parallax pan)
        Image(
            painter = painterResource(id = drawableRes),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    if (threeDEnabled) {
                        val s = 1.06f + kenBurns * 0.08f
                        scaleX = s
                        scaleY = s
                        translationX = (kenBurns - 0.5f) * -18f * density
                        translationY = sin(orbitPhase) * 5f * density
                    }
                }
        )

        // Theme-blended readability scrim
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            scrimColor,
                            accentColor.copy(alpha = tintOverlayAlpha * 0.72f),
                            accentColor.copy(alpha = 0.14f)
                        )
                    )
                )
        )

        // Moving 3D hologram specular light beam + ambient floating depth orbs
        if (threeDEnabled) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val beamX = size.width * sheenPos
                val beamW = size.width * 0.28f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.14f),
                            accentColor.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        start = Offset(beamX - beamW, 0f),
                        end = Offset(beamX + beamW, size.height)
                    )
                )
                // Floating translucent bokeh sparks giving depth over the 3D render
                for (i in 0..4) {
                    val p = orbitPhase + i * 1.25f
                    val ox = size.width * (0.18f + i * 0.19f) + cos(p) * 14.dp.toPx()
                    val oy = size.height * (0.28f + (i % 3) * 0.24f) + sin(p * 1.2f) * 10.dp.toPx()
                    val r = (3.5f + (i % 3) * 2.2f).dp.toPx()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.52f),
                                accentColor.copy(alpha = 0.20f),
                                Color.Transparent
                            ),
                            center = Offset(ox, oy),
                            radius = r * 2.6f
                        ),
                        radius = r * 2.6f,
                        center = Offset(ox, oy)
                    )
                }
            }
        }

        content()
    }
}
