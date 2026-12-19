package com.example.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin 3D floating particle state and physics engine.
 * Zero Android runtime dependencies so all parallax, drift, swirl, and ripple math is unit-testable.
 */
object ThreeDParticlePhysics {

    @Immutable
    data class TiltVector(
        val x: Float = 0f,
        val y: Float = 0f
    )

    @Immutable
    data class TouchImpulse(
        val xNorm: Float = 0.5f,
        val yNorm: Float = 0.5f,
        val active: Boolean = false,
        val strength: Float = 0f
    )

    data class Particle3D(
        val id: Int,
        var xNorm: Float,
        var yNorm: Float,
        val zDepth: Float,
        var vxNorm: Float,
        var vyNorm: Float,
        val baseRadiusDp: Float,
        val shapeType: Int, // 0 = orb bokeh, 1 = 3D diamond facet, 2 = hollow glass ring
        val colorSlot: Int, // 0 = primary, 1 = secondary, 2 = specular highlight
        val phase: Float,
        val spinSpeed: Float
    )

    data class RippleWave(
        val xNorm: Float,
        val yNorm: Float,
        var ageSec: Float = 0f,
        val maxAgeSec: Float = 0.95f
    ) {
        val progress: Float
            get() = (ageSec / maxAgeSec).coerceIn(0f, 1f)
    }

    /**
     * Generates a balanced, depth-layered distribution of floating 3D particles.
     */
    fun createInitialParticles(
        count: Int = 34,
        seed: Long = 20261218L
    ): List<Particle3D> {
        val rng = Random(seed)
        return List(count) { idx ->
            val depth = (0.20f + (idx.toFloat() / max(1, count - 1)) * 0.80f)
                .coerceIn(0.18f, 1.0f)
            val shapeType = when {
                idx % 5 == 0 -> 1 // spinning 3D diamond crystal facet
                idx % 7 == 0 -> 2 // delicate glass ring halo
                else -> 0 // glowing bokeh orb
            }
            val colorSlot = when {
                idx % 4 == 0 -> 2 // highlight sparkle
                idx % 3 == 0 -> 1 // secondary accent
                else -> 0 // primary accent
            }
            Particle3D(
                id = idx,
                xNorm = rng.nextFloat(),
                yNorm = rng.nextFloat(),
                zDepth = depth,
                vxNorm = (rng.nextFloat() - 0.5f) * 0.018f * (0.4f + depth * 0.6f),
                vyNorm = -(0.008f + rng.nextFloat() * 0.018f) * (0.35f + depth * 0.65f),
                baseRadiusDp = when (shapeType) {
                    1 -> 4.2f + depth * 6.8f
                    2 -> 6.0f + depth * 10.5f
                    else -> 2.8f + depth * 7.2f
                },
                shapeType = shapeType,
                colorSlot = colorSlot,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                spinSpeed = (0.35f + rng.nextFloat() * 0.85f) * if (idx % 2 == 0) 1f else -1f
            )
        }
    }

    /**
     * Converts raw gravity/accelerometer readings (m/s^2) into a normalized tilt vector in [-1, 1].
     * Positive X tilts right (particles drift right); positive Y tilts down (particles drift down).
     */
    fun normalizeSensorTilt(ax: Float, ay: Float, sensitivity: Float = 6.2f): TiltVector {
        if (sensitivity <= 0f) return TiltVector()
        return TiltVector(
            x = (-ax / sensitivity).coerceIn(-1f, 1f),
            y = (ay / sensitivity).coerceIn(-1f, 1f)
        )
    }

    /**
     * Low-pass filters raw sensor tilt readings for buttery-smooth 3D motion without jitter.
     */
    fun smoothTilt(current: TiltVector, target: TiltVector, alpha: Float = 0.14f): TiltVector {
        val a = alpha.coerceIn(0.01f, 1f)
        return TiltVector(
            x = current.x + (target.x - current.x) * a,
            y = current.y + (target.y - current.y) * a
        )
    }

    /**
     * Computes depth-weighted 3D camera parallax offset in pixels for a particle at [zDepth].
     */
    fun computeParallaxOffsetNorm(zDepth: Float, tilt: TiltVector, maxShiftNorm: Float = 0.055f): Pair<Float, Float> {
        val depthFactor = (zDepth - 0.35f).coerceIn(-0.4f, 0.85f)
        return Pair(
            tilt.x * maxShiftNorm * depthFactor,
            tilt.y * maxShiftNorm * depthFactor
        )
    }

    /**
     * Advances all particles and ripples by [rawDtSec] using ambient drift, tilt gravity,
     * gentle drag damping, and interactive radial repel + swirl touch forces.
     */
    fun stepSimulation(
        particles: List<Particle3D>,
        ripples: MutableList<RippleWave>,
        rawDtSec: Float,
        tilt: TiltVector,
        touch: TouchImpulse,
        aspectRatio: Float = 0.5f
    ) {
        val dt = rawDtSec.coerceIn(0.001f, 0.05f)
        val safeAspect = aspectRatio.coerceIn(0.35f, 2.8f)

        // Update expanding touch ripple waves
        val rippleIter = ripples.iterator()
        while (rippleIter.hasNext()) {
            val r = rippleIter.next()
            r.ageSec += dt
            if (r.ageSec >= r.maxAgeSec) {
                rippleIter.remove()
            }
        }

        val interactionRadius = 0.28f
        val maxSpeed = 0.42f
        val damping = (1f - 1.35f * dt).coerceIn(0.85f, 1f)

        for (p in particles) {
            val depthScale = 0.38f + p.zDepth * 0.62f

            // Gentle baseline upward float + tilt-driven gravity force
            val targetBaseVy = -0.015f * depthScale
            p.vxNorm += tilt.x * 0.085f * depthScale * dt
            p.vyNorm += (tilt.y * 0.085f * depthScale + (targetBaseVy - p.vyNorm) * 0.45f) * dt

            // Subtle organic sinusoidal lateral breeze
            val breeze = sin(p.phase + p.yNorm * 6.2f) * 0.008f * depthScale
            p.vxNorm += breeze * dt

            // Interactive touch repel + gentle vortex swirl
            if (touch.strength > 0.02f) {
                val dx = (p.xNorm - touch.xNorm) * safeAspect
                val dy = p.yNorm - touch.yNorm
                val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                if (dist in 0.0005f..interactionRadius) {
                    val falloff = 1f - (dist / interactionRadius)
                    val push = falloff * falloff * 0.85f * touch.strength * depthScale * dt
                    val nx = dx / dist
                    val ny = dy / dist
                    // Radial push outward
                    p.vxNorm += (nx / safeAspect) * push
                    p.vyNorm += ny * push
                    // Gentle perpendicular swirl so drag feels fluid and 3D
                    val swirl = falloff * 0.32f * touch.strength * depthScale * dt
                    p.vxNorm += (-ny / safeAspect) * swirl
                    p.vyNorm += nx * swirl
                }
            }

            // Velocity damping & safe clamping
            p.vxNorm = (p.vxNorm * damping).coerceIn(-maxSpeed, maxSpeed)
            p.vyNorm = (p.vyNorm * damping).coerceIn(-maxSpeed, maxSpeed)

            // Integrate position with seamless toroidal wrap-around
            p.xNorm += p.vxNorm * dt
            p.yNorm += p.vyNorm * dt

            val margin = 0.08f
            if (p.xNorm < -margin) p.xNorm = 1f + margin
            else if (p.xNorm > 1f + margin) p.xNorm = -margin
            if (p.yNorm < -margin) p.yNorm = 1f + margin
            else if (p.yNorm > 1f + margin) p.yNorm = -margin
        }
    }
}

/**
 * Shared non-consuming touch controller wired at the root layout so every tap, swipe, and drag
 * across all schedules and tabs feeds the floating 3D particle background without blocking UI input.
 */
@Stable
class ParticleInteractionController {
    var touchXNorm: Float = 0.5f
    var touchYNorm: Float = 0.5f
    var isTouching: Boolean = false
    var touchStrength: Float = 0f
    var containerSize: IntSize = IntSize.Zero

    private var lastRippleTimeNs: Long = 0L
    internal val pendingRipples: MutableList<ThreeDParticlePhysics.RippleWave> = mutableListOf()

    fun onPointerDown(pos: Offset) {
        updateNorm(pos)
        isTouching = true
        touchStrength = 1.0f
        enqueueRipple(force = true)
    }

    fun onPointerMove(pos: Offset) {
        updateNorm(pos)
        isTouching = true
        touchStrength = 0.92f
        enqueueRipple(force = false)
    }

    fun onPointerUp() {
        isTouching = false
    }

    fun currentTouchImpulse(dtSec: Float): ThreeDParticlePhysics.TouchImpulse {
        if (!isTouching) {
            touchStrength = (touchStrength - dtSec * 2.4f).coerceAtLeast(0f)
        }
        return ThreeDParticlePhysics.TouchImpulse(
            xNorm = touchXNorm,
            yNorm = touchYNorm,
            active = isTouching,
            strength = touchStrength
        )
    }

    private fun updateNorm(pos: Offset) {
        val w = containerSize.width.toFloat()
        val h = containerSize.height.toFloat()
        if (w <= 0f || h <= 0f) return
        touchXNorm = (pos.x / w).coerceIn(0f, 1f)
        touchYNorm = (pos.y / h).coerceIn(0f, 1f)
    }

    private fun enqueueRipple(force: Boolean) {
        val now = System.nanoTime()
        val elapsedMs = (now - lastRippleTimeNs) / 1_000_000L
        if (force || elapsedMs > 180L) {
            lastRippleTimeNs = now
            synchronized(pendingRipples) {
                if (pendingRipples.size < 8) {
                    pendingRipples.add(
                        ThreeDParticlePhysics.RippleWave(
                            xNorm = touchXNorm,
                            yNorm = touchYNorm
                        )
                    )
                }
            }
        }
    }

    fun drainPendingRipples(into: MutableList<ThreeDParticlePhysics.RippleWave>) {
        synchronized(pendingRipples) {
            if (pendingRipples.isNotEmpty()) {
                for (wave in pendingRipples) {
                    if (into.size >= 10) into.removeAt(0)
                    into.add(wave)
                }
                pendingRipples.clear()
            }
        }
    }
}

@Composable
fun rememberParticleInteractionController(): ParticleInteractionController =
    remember { ParticleInteractionController() }

/**
 * Observes pointer down/move/up events on [PointerEventPass.Initial] without consuming them so
 * scrolling, clicking schedule cards, dragging sliders, and tapping buttons remain 100% responsive.
 */
fun Modifier.observeNonConsumingParticleTouch(
    controller: ParticleInteractionController
): Modifier = this
    .onSizeChanged { controller.containerSize = it }
    .pointerInput(controller) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val activeChange = event.changes.firstOrNull { it.pressed }
                if (activeChange != null) {
                    if (!controller.isTouching) {
                        controller.onPointerDown(activeChange.position)
                    } else {
                        controller.onPointerMove(activeChange.position)
                    }
                } else if (controller.isTouching) {
                    controller.onPointerUp()
                }
            }
        }
    }

/**
 * Tracks real hardware device tilt using Android's Gravity sensor (with Accelerometer fallback),
 * smoothed with a low-pass filter and paused automatically when the lifecycle leaves RESUMED.
 */
@Composable
fun rememberDeviceTiltState(enabled: Boolean): State<ThreeDParticlePhysics.TiltVector> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tiltState = remember { mutableStateOf(ThreeDParticlePhysics.TiltVector()) }

    DisposableEffect(context, lifecycleOwner, enabled) {
        if (!enabled) {
            tiltState.value = ThreeDParticlePhysics.TiltVector()
            return@DisposableEffect onDispose { }
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val tiltSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        if (sensorManager == null || tiltSensor == null) {
            tiltState.value = ThreeDParticlePhysics.TiltVector()
            return@DisposableEffect onDispose { }
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size < 2) return
                val rawTarget = ThreeDParticlePhysics.normalizeSensorTilt(
                    ax = event.values[0],
                    ay = event.values[1]
                )
                tiltState.value = ThreeDParticlePhysics.smoothTilt(
                    current = tiltState.value,
                    target = rawTarget,
                    alpha = 0.14f
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        var registered = false
        fun register() {
            if (!registered) {
                registered = sensorManager.registerListener(
                    listener,
                    tiltSensor,
                    SensorManager.SENSOR_DELAY_GAME
                )
            }
        }

        fun unregister() {
            if (registered) {
                sensorManager.unregisterListener(listener)
                registered = false
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> unregister()
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    return tiltState
}

/**
 * Living interactive floating 3D particle background Canvas responding smoothly to both
 * hardware tilt gestures (depth parallax + gravity drift) and touch/drag gestures
 * (repel swirl physics, expanding ripple rings, touch aura, and 3D constellation filaments).
 */
@Composable
fun ThreeDInteractiveParticleLayer(
    primaryColor: Color,
    secondaryColor: Color,
    highlightColor: Color,
    darkTheme: Boolean,
    controller: ParticleInteractionController?,
    tilt: ThreeDParticlePhysics.TiltVector,
    modifier: Modifier = Modifier,
    particleCount: Int = 34
) {
    val particles = remember(particleCount) {
        ThreeDParticlePhysics.createInitialParticles(count = particleCount)
    }
    val ripples = remember { mutableListOf<ThreeDParticlePhysics.RippleWave>() }
    val frameTickNs = remember { mutableLongStateOf(0L) }
    val lastFrameRef = remember { longArrayOf(0L) }
    val elapsedSecRef = remember { floatArrayOf(0f) }

    LaunchedEffect(particles) {
        lastFrameRef[0] = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val prev = lastFrameRef[0]
                val dt = if (prev == 0L) 0.016f else ((frameNanos - prev) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastFrameRef[0] = frameNanos
                elapsedSecRef[0] += dt

                controller?.drainPendingRipples(ripples)
                val size = controller?.containerSize
                val aspect = if (size != null && size.height > 0) {
                    size.width.toFloat() / size.height.toFloat()
                } else {
                    0.5f
                }
                val touch = controller?.currentTouchImpulse(dt) ?: ThreeDParticlePhysics.TouchImpulse()
                ThreeDParticlePhysics.stepSimulation(
                    particles = particles,
                    ripples = ripples,
                    rawDtSec = dt,
                    tilt = tilt,
                    touch = touch,
                    aspectRatio = aspect
                )
                frameTickNs.longValue = frameNanos
            }
        }
    }

    Canvas(modifier = modifier) {
        // Read frame tick so only onDraw invalidates at 60/120fps without recomposing the screen
        frameTickNs.longValue
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val elapsed = elapsedSecRef[0]
        val touchStrength = controller?.touchStrength ?: 0f
        val touchPos = if (controller != null) {
            Offset(controller.touchXNorm * w, controller.touchYNorm * h)
        } else {
            Offset.Zero
        }

        // 1. Soft trailing key-light aura under active touch
        if (touchStrength > 0.02f) {
            val auraR = size.minDimension * (0.28f + touchStrength * 0.14f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        highlightColor.copy(alpha = (if (darkTheme) 0.22f else 0.16f) * touchStrength),
                        primaryColor.copy(alpha = (if (darkTheme) 0.14f else 0.10f) * touchStrength),
                        Color.Transparent
                    ),
                    center = touchPos,
                    radius = auraR
                ),
                radius = auraR,
                center = touchPos
            )
        }

        // 2. Expanding 3D glass ripple shockwaves on taps/drags
        for (wave in ripples) {
            val p = wave.progress
            val eased = 1f - (1f - p) * (1f - p)
            val center = Offset(wave.xNorm * w, wave.yNorm * h)
            val radius = (22.dp.toPx() + eased * size.minDimension * 0.32f)
            val fade = (1f - p) * (if (darkTheme) 0.42f else 0.34f)
            drawCircle(
                color = primaryColor.copy(alpha = fade),
                radius = radius,
                center = center,
                style = Stroke(width = (2.2f * (1f - p * 0.65f)).dp.toPx(), cap = StrokeCap.Round)
            )
            if (p > 0.08f) {
                drawCircle(
                    color = highlightColor.copy(alpha = fade * 0.65f),
                    radius = (radius - 7.dp.toPx()).coerceAtLeast(2f),
                    center = center,
                    style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        // Compute screen-space projected positions with 3D tilt parallax
        val screenCoords = Array(particles.size) { idx ->
            val part = particles[idx]
            val (pxOff, pyOff) = ThreeDParticlePhysics.computeParallaxOffsetNorm(
                zDepth = part.zDepth,
                tilt = tilt
            )
            Offset(
                x = (part.xNorm + pxOff) * w,
                y = (part.yNorm + pyOff) * h
            )
        }

        // 3. Delicate 3D constellation filaments connecting nearby foreground particles
        val maxLinkDistPx = 108.dp.toPx()
        val lineBaseAlpha = if (darkTheme) 0.16f else 0.12f
        for (i in particles.indices) {
            val pi = particles[i]
            if (pi.zDepth < 0.42f) continue
            val ci = screenCoords[i]
            for (j in i + 1 until particles.size) {
                val pj = particles[j]
                if (pj.zDepth < 0.42f) continue
                val cj = screenCoords[j]
                val dist = hypot((cj.x - ci.x).toDouble(), (cj.y - ci.y).toDouble()).toFloat()
                if (dist < maxLinkDistPx) {
                    val proximity = 1f - (dist / maxLinkDistPx)
                    val touchBoost = if (touchStrength > 0.05f) {
                        val mid = Offset((ci.x + cj.x) * 0.5f, (ci.y + cj.y) * 0.5f)
                        val td = hypot((mid.x - touchPos.x).toDouble(), (mid.y - touchPos.y).toDouble()).toFloat()
                        if (td < maxLinkDistPx * 1.6f) 1f + touchStrength * 1.15f else 1f
                    } else {
                        1f
                    }
                    drawLine(
                        color = primaryColor.copy(alpha = (lineBaseAlpha * proximity * pi.zDepth * touchBoost).coerceIn(0f, 0.42f)),
                        start = ci,
                        end = cj,
                        strokeWidth = (0.85f + proximity * 0.55f).dp.toPx()
                    )
                }
            }
        }

        // 4. Depth-ordered 3D particles (far bokeh dust -> foreground spinning facets & glass rings)
        for (i in particles.indices) {
            val part = particles[i]
            val center = screenCoords[i]
            val baseColor = when (part.colorSlot) {
                1 -> secondaryColor
                2 -> highlightColor
                else -> primaryColor
            }
            val twinkle = 0.78f + 0.22f * sin(elapsed * 2.1f + part.phase)
            val radiusPx = part.baseRadiusDp.dp.toPx() * (0.94f + 0.12f * sin(elapsed * 1.4f + part.phase))
            val alpha = (if (darkTheme) {
                0.22f + part.zDepth * 0.46f
            } else {
                0.18f + part.zDepth * 0.36f
            }) * twinkle

            when (part.shapeType) {
                1 -> drawDiamondFacet3D(
                    center = center,
                    radius = radiusPx,
                    spinAngleRad = elapsed * part.spinSpeed + part.phase,
                    color = baseColor,
                    highlight = highlightColor,
                    alpha = alpha,
                    tilt = tilt
                )
                2 -> drawGlassRing3D(
                    center = center,
                    radius = radiusPx,
                    spinAngleRad = elapsed * part.spinSpeed * 0.8f + part.phase,
                    color = baseColor,
                    highlight = highlightColor,
                    alpha = alpha
                )
                else -> drawBokehOrb3D(
                    center = center,
                    radius = radiusPx,
                    color = baseColor,
                    highlight = highlightColor,
                    alpha = alpha
                )
            }
        }
    }
}

private fun DrawScope.drawBokehOrb3D(
    center: Offset,
    radius: Float,
    color: Color,
    highlight: Color,
    alpha: Float
) {
    // Soft outer volumetric glow halo
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                highlight.copy(alpha = (alpha * 0.95f).coerceIn(0f, 1f)),
                color.copy(alpha = (alpha * 0.58f).coerceIn(0f, 1f)),
                Color.Transparent
            ),
            center = Offset(center.x - radius * 0.24f, center.y - radius * 0.28f),
            radius = radius * 1.85f
        ),
        radius = radius * 1.85f,
        center = center
    )
    // Specular glint dot on upper-left dome
    drawCircle(
        color = Color.White.copy(alpha = (alpha * 0.72f).coerceIn(0f, 1f)),
        radius = (radius * 0.28f).coerceAtLeast(1.2f),
        center = Offset(center.x - radius * 0.30f, center.y - radius * 0.30f)
    )
}

private fun DrawScope.drawDiamondFacet3D(
    center: Offset,
    radius: Float,
    spinAngleRad: Float,
    color: Color,
    highlight: Color,
    alpha: Float,
    tilt: ThreeDParticlePhysics.TiltVector
) {
    // Simulated 3D Y-axis spin squash gives genuine rotating crystal facet illusion
    val widthScale = (0.36f + 0.64f * abs(cos(spinAngleRad))).coerceIn(0.32f, 1f)
    val rotDeg = (spinAngleRad * 24f) + (tilt.x * 16f)
    val rx = radius * widthScale
    val ry = radius * 1.18f

    rotate(degrees = rotDeg, pivot = center) {
        val path = Path().apply {
            moveTo(center.x, center.y - ry)
            lineTo(center.x + rx, center.y)
            lineTo(center.x, center.y + ry)
            lineTo(center.x - rx, center.y)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    highlight.copy(alpha = (alpha * 0.85f).coerceIn(0f, 1f)),
                    color.copy(alpha = (alpha * 0.55f).coerceIn(0f, 1f)),
                    color.copy(alpha = (alpha * 0.20f).coerceIn(0f, 1f))
                ),
                startY = center.y - ry,
                endY = center.y + ry
            )
        )
        drawPath(
            path = path,
            color = highlight.copy(alpha = (alpha * 0.75f).coerceIn(0f, 1f)),
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

private fun DrawScope.drawGlassRing3D(
    center: Offset,
    radius: Float,
    spinAngleRad: Float,
    color: Color,
    highlight: Color,
    alpha: Float
) {
    val strokeW = (1.1f + radius * 0.08f).dp.toPx().coerceAtMost(3.2.dp.toPx())
    drawCircle(
        brush = Brush.sweepGradient(
            colors = listOf(
                highlight.copy(alpha = (alpha * 0.85f).coerceIn(0f, 1f)),
                color.copy(alpha = (alpha * 0.20f).coerceIn(0f, 1f)),
                color.copy(alpha = (alpha * 0.68f).coerceIn(0f, 1f)),
                highlight.copy(alpha = (alpha * 0.85f).coerceIn(0f, 1f))
            ),
            center = center
        ),
        radius = radius,
        center = center,
        style = Stroke(width = strokeW)
    )
    // Tiny orbiting sparkle along the glass ring perimeter
    val ox = center.x + cos(spinAngleRad) * radius
    val oy = center.y + sin(spinAngleRad) * radius
    drawCircle(
        color = Color.White.copy(alpha = (alpha * 0.90f).coerceIn(0f, 1f)),
        radius = 1.8.dp.toPx(),
        center = Offset(ox, oy)
    )
}
