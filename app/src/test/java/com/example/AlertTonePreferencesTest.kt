package com.example

import com.example.alarm.AlertAudioRole
import com.example.alarm.AlertToneConfig
import com.example.alarm.AudioSynthPcmGenerator
import com.example.alarm.AutoAlarmTonePreset
import com.example.alarm.CustomSynthAlertConfig
import com.example.alarm.StretchBreakTonePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AlertTonePreferencesTest {

    @Test
    fun resolveAutoAlarmSynthConfig_returnsValidAudiblePcmForAllBuiltInSynthPresets() {
        val baseSynth = CustomSynthAlertConfig(useCustomSynthAudio = false, volumePercent = 85)
        for (preset in AutoAlarmTonePreset.entries) {
            val config = AlertToneConfig(autoAlarmTone = preset)
            val resolved = config.resolveAutoAlarmSynthConfig(baseSynth)
            if (preset.isBuiltInSynth) {
                assertNotNull("Expected synth config for $preset", resolved)
                val samples = AudioSynthPcmGenerator.generatePhraseSamples(resolved!!, cycleIndex = 1)
                val peak = samples.maxOf { abs(it.toInt()) }
                assertTrue("Expected audible PCM peak for $preset, got $peak", peak > 2_000)
            } else {
                assertNull("Expected null synth config for non-synth preset $preset when base synth is off", resolved)
            }
        }
    }

    @Test
    fun resolveStretchBreakSynthConfig_returnsGentleAudiblePcmOrNullWhenMutedOrSystem() {
        for (preset in StretchBreakTonePreset.entries) {
            val enabledConfig = AlertToneConfig(
                stretchBreakTone = preset,
                stretchBreakSoundEnabled = true
            )
            val resolved = enabledConfig.resolveStretchBreakSynthConfig()
            if (preset.isBuiltInSynth) {
                assertNotNull("Expected gentle synth config for $preset", resolved)
                val samples = AudioSynthPcmGenerator.generatePhraseSamples(resolved!!, cycleIndex = 1)
                val peak = samples.maxOf { abs(it.toInt()) }
                assertTrue("Expected audible gentle peak for $preset, got $peak", peak > 1_500)
            } else {
                assertNull("Expected null synth config for $preset", resolved)
            }

            val mutedConfig = enabledConfig.copy(stretchBreakSoundEnabled = false)
            assertNull("Expected null synth config when stretch break sound is disabled", mutedConfig.resolveStretchBreakSynthConfig())
            assertTrue(mutedConfig.isStretchBreakMuted())
        }
    }

    @Test
    fun isStretchBreakAlert_andResolveAudioRole_accuratelyClassifyAlerts() {
        assertTrue(AlertToneConfig.isStretchBreakAlert(label = "5m Stand & Stretch Break"))
        assertTrue(AlertToneConfig.isStretchBreakAlert(label = "Ergonomic Posture Check"))
        assertTrue(AlertToneConfig.isStretchBreakAlert(alertId = "stretch_break_1930"))
        assertFalse(AlertToneConfig.isStretchBreakAlert(label = "Algorithms Study Session"))
        assertFalse(AlertToneConfig.isStretchBreakAlert(label = "Morning Wake Up Alarm"))

        assertEquals(
            AlertAudioRole.STRETCH_BREAK,
            AlertToneConfig.resolveAudioRole(
                alertId = "slot_1",
                label = "Stand Break (5m)",
                isTimer = true
            )
        )
        assertEquals(
            AlertAudioRole.AUTO_ALARM,
            AlertToneConfig.resolveAudioRole(
                alertId = "alarm_1",
                label = "Evening Physics Revision",
                isTimer = false
            )
        )
        assertEquals(
            AlertAudioRole.TIMER,
            AlertToneConfig.resolveAudioRole(
                alertId = "timer_1",
                label = "Deep Work Block",
                isTimer = true
            )
        )
    }

    @Test
    fun labels_reflectCustomDeviceToneTitlesAndMuteState() {
        val customConfig = AlertToneConfig(
            autoAlarmTone = AutoAlarmTonePreset.DEVICE_RINGTONE,
            autoAlarmCustomUri = "content://media/internal/audio/media/42",
            autoAlarmCustomTitle = "Argon Bell",
            stretchBreakTone = StretchBreakTonePreset.DEVICE_NOTIFICATION,
            stretchBreakCustomUri = "content://media/internal/audio/media/19",
            stretchBreakCustomTitle = "Soft Ping",
            stretchBreakSoundEnabled = true
        )
        assertEquals("Argon Bell", customConfig.activeAutoAlarmLabel())
        assertEquals("Soft Ping", customConfig.activeStretchBreakLabel())
        assertTrue(customConfig.summaryLabel().contains("Argon Bell"))
        assertTrue(customConfig.summaryLabel().contains("Soft Ping"))

        val muted = customConfig.copy(stretchBreakSoundEnabled = false)
        assertEquals("Muted (Vibrate Only)", muted.activeStretchBreakLabel())
        assertTrue(muted.isStretchBreakMuted())
    }
}
