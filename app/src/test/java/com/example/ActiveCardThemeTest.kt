package com.example

import com.example.ui.theme.ActiveCardThemeFamily
import com.example.ui.theme.ActiveCardThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveCardThemeTest {

    @Test
    fun `preset lookup resolves glass and metallic ids and falls back to classic`() {
        assertEquals(ActiveCardThemePreset.FROSTED_AURORA, ActiveCardThemePreset.fromId("aurora_glass"))
        assertEquals(ActiveCardThemePreset.LIQUID_GOLD, ActiveCardThemePreset.fromId("LIQUID_GOLD"))
        assertEquals(ActiveCardThemePreset.DEFAULT_VOLUMETRIC, ActiveCardThemePreset.fromId(null))
        assertEquals(ActiveCardThemePreset.DEFAULT_VOLUMETRIC, ActiveCardThemePreset.fromId("unknown_theme"))
    }

    @Test
    fun `family filters return distinct glassmorphism and metallic presets`() {
        val glass = ActiveCardThemePreset.presetsFor(ActiveCardThemeFamily.GLASSMORPHISM)
        val metallic = ActiveCardThemePreset.presetsFor(ActiveCardThemeFamily.METALLIC)
        val classic = ActiveCardThemePreset.presetsFor(ActiveCardThemeFamily.STANDARD)

        assertTrue(glass.size >= 4)
        assertTrue(metallic.size >= 4)
        assertEquals(1, classic.size)
        assertEquals(ActiveCardThemePreset.entries.size, glass.size + metallic.size + classic.size)
        assertFalse(ActiveCardThemePreset.DEFAULT_VOLUMETRIC.isCustomMaterial)
        assertTrue(glass.all { it.isCustomMaterial })
        assertTrue(metallic.all { it.isCustomMaterial })
    }
}
