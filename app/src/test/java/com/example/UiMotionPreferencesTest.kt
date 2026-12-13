package com.example

import com.example.ui.ThreeDLightingMath
import com.example.ui.UiMotionPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiMotionPreferencesTest {

    @Test
    fun autoHideSecondsNormalizesBoundsAndAlwaysOn() {
        assertEquals(0, UiMotionPreferences.normalizeAutoHideSeconds(0))
        assertEquals(0, UiMotionPreferences.normalizeAutoHideSeconds(-5))
        assertEquals(2, UiMotionPreferences.normalizeAutoHideSeconds(2))
        assertEquals(3, UiMotionPreferences.normalizeAutoHideSeconds(3))
        assertEquals(5, UiMotionPreferences.normalizeAutoHideSeconds(5))
        assertEquals(8, UiMotionPreferences.normalizeAutoHideSeconds(8))
        assertEquals(15, UiMotionPreferences.normalizeAutoHideSeconds(42))
    }

    @Test
    fun autoHideLabelFormatsReadableValues() {
        assertEquals("Always On", UiMotionPreferences.formatAutoHideLabel(0))
        assertEquals("3s", UiMotionPreferences.formatAutoHideLabel(3))
        assertTrue(UiMotionPreferences.DEFAULT_AUTO_HIDE_SECONDS in UiMotionPreferences.AUTO_HIDE_OPTIONS_SECONDS)
    }

    @Test
    fun computeSurfaceTilt_handlesCenterCornersAndZeroDimensions() {
        val zero = ThreeDLightingMath.computeSurfaceTilt(10f, 10f, 0f, 100f)
        assertEquals(ThreeDLightingMath.NeutralSurfaceTilt, zero)

        val center = ThreeDLightingMath.computeSurfaceTilt(100f, 50f, 200f, 100f, maxTiltDeg = 3f)
        assertEquals(0f, center.rotationX, 0.001f)
        assertEquals(0f, center.rotationY, 0.001f)
        assertEquals(0.5f, center.lightNormX, 0.001f)
        assertEquals(0.5f, center.lightNormY, 0.001f)

        // Top-right corner pushes top edge (+rotationX) and right edge (+rotationY) inward
        val topRight = ThreeDLightingMath.computeSurfaceTilt(200f, 0f, 200f, 100f, maxTiltDeg = 2.6f)
        assertEquals(2.6f, topRight.rotationX, 0.001f)
        assertEquals(2.6f, topRight.rotationY, 0.001f)
        assertEquals(0.92f, topRight.lightNormX, 0.001f)
        assertEquals(0.08f, topRight.lightNormY, 0.001f)

        // Bottom-left corner pushes bottom edge (-rotationX) and left edge (-rotationY) inward
        val bottomLeft = ThreeDLightingMath.computeSurfaceTilt(0f, 100f, 200f, 100f, maxTiltDeg = 2.6f)
        assertEquals(-2.6f, bottomLeft.rotationX, 0.001f)
        assertEquals(-2.6f, bottomLeft.rotationY, 0.001f)
    }

    @Test
    fun computeDockSpotlightAndPillStretch_remainSmoothAndBounded() {
        assertEquals(0.5f, ThreeDLightingMath.computeDockSpotlightNormX(0f, 0), 0.001f)

        val firstSlot = ThreeDLightingMath.computeDockSpotlightNormX(0f, 5)
        val midSlot = ThreeDLightingMath.computeDockSpotlightNormX(2f, 5)
        val lastSlot = ThreeDLightingMath.computeDockSpotlightNormX(4f, 5)
        assertEquals(0.10f, firstSlot, 0.001f)
        assertEquals(0.50f, midSlot, 0.001f)
        assertEquals(0.90f, lastSlot, 0.001f)

        // At rest, elastic stretch is exactly 1.0f; while traveling, bounded in (1.0f, 1.14f]
        assertEquals(1.0f, ThreeDLightingMath.computePillTravelStretch(2.0f, 2), 0.001f)
        val midTravel = ThreeDLightingMath.computePillTravelStretch(1.2f, 2)
        assertTrue(midTravel > 1.05f && midTravel <= 1.14f)
        val longJump = ThreeDLightingMath.computePillTravelStretch(0f, 4)
        assertEquals(1.14f, longJump, 0.001f)
    }
}
