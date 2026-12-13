package com.example

import com.example.alarm.AudioSynthPcmGenerator
import com.example.alarm.CustomSynthAlertConfig
import com.example.alarm.HapticVibrationPattern
import com.example.alarm.SynthMelodyMode
import com.example.alarm.SynthWaveform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AudioSynthEngineTest {

    @Test
    fun normalized_clampsAllNumericParametersIntoSafeBounds() {
        val rawLow = CustomSynthAlertConfig(
            baseFrequencyHz = 10,
            tempoBpm = 5,
            volumePercent = 0,
            hapticIntensityPercent = -50
        ).normalized()

        assertEquals(CustomSynthAlertConfig.MIN_FREQ_HZ, rawLow.baseFrequencyHz)
        assertEquals(CustomSynthAlertConfig.MIN_BPM, rawLow.tempoBpm)
        assertEquals(CustomSynthAlertConfig.MIN_VOLUME, rawLow.volumePercent)
        assertEquals(CustomSynthAlertConfig.MIN_HAPTIC_INTENSITY, rawLow.hapticIntensityPercent)

        val rawHigh = CustomSynthAlertConfig(
            baseFrequencyHz = 9999,
            tempoBpm = 999,
            volumePercent = 250,
            hapticIntensityPercent = 300
        ).normalized()

        assertEquals(CustomSynthAlertConfig.MAX_FREQ_HZ, rawHigh.baseFrequencyHz)
        assertEquals(CustomSynthAlertConfig.MAX_BPM, rawHigh.tempoBpm)
        assertEquals(CustomSynthAlertConfig.MAX_VOLUME, rawHigh.volumePercent)
        assertEquals(CustomSynthAlertConfig.MAX_HAPTIC_INTENSITY, rawHigh.hapticIntensityPercent)
    }

    @Test
    fun generatePhraseSamples_producesNonSilentUnclippedPcmAcrossAllWaveformsAndMelodies() {
        for (waveform in SynthWaveform.entries) {
            for (melody in SynthMelodyMode.entries) {
                val config = CustomSynthAlertConfig(
                    useCustomSynthAudio = true,
                    waveform = waveform,
                    melodyMode = melody,
                    baseFrequencyHz = 528,
                    tempoBpm = 128,
                    volumePercent = 90,
                    fadeInEnabled = false
                )
                val samples = AudioSynthPcmGenerator.generatePhraseSamples(config, cycleIndex = 1)
                assertTrue(
                    "Expected substantial PCM samples for $waveform / $melody",
                    samples.size > AudioSynthPcmGenerator.SAMPLE_RATE_HZ / 3
                )
                val peak = samples.maxOf { abs(it.toInt()) }
                assertTrue("Expected audible peak for $waveform / $melody, got $peak", peak > 3_000)
                assertTrue("Expected no hard overflow clipping for $waveform / $melody", peak <= Short.MAX_VALUE.toInt())
            }
        }
    }

    @Test
    fun generatePhraseSamples_fadeInStartsSofterOnFirstCycleThanSecondCycle() {
        val config = CustomSynthAlertConfig(
            useCustomSynthAudio = true,
            waveform = SynthWaveform.SINE,
            melodyMode = SynthMelodyMode.STEADY_PULSE,
            baseFrequencyHz = 528,
            tempoBpm = 120,
            volumePercent = 95,
            fadeInEnabled = true
        )
        val firstCycle = AudioSynthPcmGenerator.generatePhraseSamples(config, cycleIndex = 0)
        val secondCycle = AudioSynthPcmGenerator.generatePhraseSamples(config, cycleIndex = 1)

        // Compare RMS energy over the initial 200ms window
        val windowSize = (AudioSynthPcmGenerator.SAMPLE_RATE_HZ * 0.2).toInt().coerceAtMost(firstCycle.size)
        val firstEnergy = firstCycle.take(windowSize).map { abs(it.toDouble()) }.average()
        val secondEnergy = secondCycle.take(windowSize).map { abs(it.toDouble()) }.average()

        assertTrue(
            "Expected fade-in first cycle energy ($firstEnergy) to be strictly softer than full cycle ($secondEnergy)",
            firstEnergy < secondEnergy * 0.65
        )
    }

    @Test
    fun sampleWaveformPreviewPoints_returnsRequestedCountWithinNormalizedRange() {
        for (waveform in SynthWaveform.entries) {
            val points = AudioSynthPcmGenerator.sampleWaveformPreviewPoints(
                waveform = waveform,
                pointCount = 80,
                cycles = 2.0f,
                phaseOffsetCycles = 0.25f
            )
            assertEquals(80, points.size)
            assertTrue(points.all { it in -1f..1f })
            val span = (points.maxOrNull() ?: 0f) - (points.minOrNull() ?: 0f)
            assertTrue("Expected waveform $waveform preview to oscillate visibly", span > 1.0f)
        }
    }

    @Test
    fun buildScaledAmplitudes_preservesPausesAndValidatesEveryHapticPattern() {
        for (pattern in HapticVibrationPattern.entries) {
            assertEquals(
                "Timings and base amplitudes length mismatch for ${pattern.name}",
                pattern.timingsMs.size,
                pattern.baseAmplitudes.size
            )
            assertTrue("Loop interval should exceed 500ms for ${pattern.name}", pattern.loopIntervalMs >= 500L)

            val soft = AudioSynthPcmGenerator.buildScaledAmplitudes(pattern, intensityPercent = 25)
            val strong = AudioSynthPcmGenerator.buildScaledAmplitudes(pattern, intensityPercent = 100)
            assertEquals(pattern.baseAmplitudes.size, soft.size)
            assertEquals(pattern.baseAmplitudes.size, strong.size)

            for (i in pattern.baseAmplitudes.indices) {
                if (pattern.baseAmplitudes[i] == 0) {
                    assertEquals("Pause index $i must stay 0", 0, soft[i])
                    assertEquals("Pause index $i must stay 0", 0, strong[i])
                } else {
                    assertTrue("Soft pulse amplitude must be in 1..255", soft[i] in 1..255)
                    assertTrue("Strong pulse amplitude must be in 1..255", strong[i] in 1..255)
                    assertTrue("Strong amplitude (${strong[i]}) should be >= soft (${soft[i]})", strong[i] >= soft[i])
                }
            }
        }
    }

    @Test
    fun summaryLabel_reflectsAudioAndHapticToggleStates() {
        val defaultSummary = CustomSynthAlertConfig().summaryLabel()
        assertTrue(defaultSummary.contains("System Alarm Tone"))
        assertTrue(defaultSummary.contains("Double Pulse"))

        val customOffHaptic = CustomSynthAlertConfig(
            useCustomSynthAudio = true,
            waveform = SynthWaveform.SAWTOOTH,
            baseFrequencyHz = 660,
            hapticEnabled = false
        ).summaryLabel()
        assertTrue(customOffHaptic.contains("Bright Saw"))
        assertTrue(customOffHaptic.contains("660Hz"))
        assertTrue(customOffHaptic.contains("Vibration Off"))
    }
}
