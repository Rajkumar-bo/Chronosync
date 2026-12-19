package com.example

import com.example.ui.ThreeDParticlePhysics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ThreeDParticlePhysicsTest {

    @Test
    fun `initial particles span depth layers and valid normalized coordinates`() {
        val particles = ThreeDParticlePhysics.createInitialParticles(count = 34)
        assertEquals(34, particles.size)
        assertTrue(particles.all { it.xNorm in 0f..1f && it.yNorm in 0f..1f })
        assertTrue(particles.any { it.zDepth < 0.35f })
        assertTrue(particles.any { it.zDepth > 0.85f })
        assertTrue(particles.any { it.shapeType == 0 })
        assertTrue(particles.any { it.shapeType == 1 })
        assertTrue(particles.any { it.shapeType == 2 })
    }

    @Test
    fun `tilt normalization clamps values and smoothTilt interpolates steadily`() {
        val rightTilt = ThreeDParticlePhysics.normalizeSensorTilt(ax = -12f, ay = 0f)
        assertEquals(1f, rightTilt.x, 0.001f)
        assertEquals(0f, rightTilt.y, 0.001f)

        val smoothed = ThreeDParticlePhysics.smoothTilt(
            current = ThreeDParticlePhysics.TiltVector(0f, 0f),
            target = ThreeDParticlePhysics.TiltVector(1f, -1f),
            alpha = 0.25f
        )
        assertEquals(0.25f, smoothed.x, 0.001f)
        assertEquals(-0.25f, smoothed.y, 0.001f)

        val (nearDx, _) = ThreeDParticlePhysics.computeParallaxOffsetNorm(zDepth = 1.0f, tilt = rightTilt)
        val (farDx, _) = ThreeDParticlePhysics.computeParallaxOffsetNorm(zDepth = 0.2f, tilt = rightTilt)
        assertTrue(abs(nearDx) > abs(farDx))
    }

    @Test
    fun `touch impulse pushes nearby particles outward and expires finished ripples`() {
        val particles = listOf(
            ThreeDParticlePhysics.Particle3D(
                id = 0,
                xNorm = 0.54f,
                yNorm = 0.50f,
                zDepth = 0.9f,
                vxNorm = 0f,
                vyNorm = 0f,
                baseRadiusDp = 6f,
                shapeType = 0,
                colorSlot = 0,
                phase = 0f,
                spinSpeed = 1f
            )
        )
        val ripples = mutableListOf(
            ThreeDParticlePhysics.RippleWave(xNorm = 0.5f, yNorm = 0.5f, ageSec = 0.94f, maxAgeSec = 0.95f)
        )

        ThreeDParticlePhysics.stepSimulation(
            particles = particles,
            ripples = ripples,
            rawDtSec = 0.032f,
            tilt = ThreeDParticlePhysics.TiltVector(),
            touch = ThreeDParticlePhysics.TouchImpulse(xNorm = 0.5f, yNorm = 0.5f, active = true, strength = 1f),
            aspectRatio = 0.5f
        )

        // Particle slightly to the right of touch center should gain positive outward velocity
        assertTrue(particles[0].vxNorm > 0f)
        // Nearly expired ripple should be cleaned up automatically
        assertTrue(ripples.isEmpty())
    }
}
