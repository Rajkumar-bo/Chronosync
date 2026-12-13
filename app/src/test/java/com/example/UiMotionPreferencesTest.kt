package com.example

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
}
