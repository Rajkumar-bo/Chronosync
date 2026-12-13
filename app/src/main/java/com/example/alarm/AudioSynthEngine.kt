package com.example.alarm

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

enum class SynthWaveform(val displayName: String, val tagline: String) {
    SINE("Pure Sine", "Warm crystal tone"),
    TRIANGLE("Triangle", "Soft mellow bell"),
    SAWTOOTH("Bright Saw", "Crisp synth lead"),
    SQUARE("Retro Square", "Punchy arcade beep"),
    CHORD_BELL("Harmonic Bell", "Rich overtone chime")
}

enum class SynthMelodyMode(val displayName: String, val noteRatios: List<Double>) {
    STEADY_PULSE("Pulse", listOf(1.0, 1.0)),
    RISING_CHIME("Rising Chime", listOf(1.0, 1.25, 1.5, 2.0)),
    ZEN_BELL("Zen Bell", listOf(1.0, 1.5)),
    URGENT_SIREN("Urgent Beep", listOf(1.0, 1.333, 1.0, 1.333))
}

/**
 * Finite (repeat = -1) haptic vibration patterns for multi-timer alarms & timers.
 * Every pattern has matching timings & base amplitudes (0..255) plus a loop interval so
 * TimerAlertController can play them cleanly inside its cancellable coroutine loop without
 * ever leaking a hardware infinite repeat.
 */
enum class HapticVibrationPattern(
    val displayName: String,
    val description: String,
    val timingsMs: LongArray,
    val baseAmplitudes: IntArray,
    val loopIntervalMs: Long
) {
    STANDARD_DOUBLE(
        displayName = "Double Pulse",
        description = "Balanced two-beat alarm vibration",
        timingsMs = longArrayOf(0L, 480L, 220L, 480L),
        baseAmplitudes = intArrayOf(0, 240, 0, 240),
        loopIntervalMs = 1_750L
    ),
    HEARTBEAT(
        displayName = "Heartbeat",
        description = "Organic lub-dub tactile cadence",
        timingsMs = longArrayOf(0L, 140L, 110L, 240L, 460L, 140L, 110L, 240L),
        baseAmplitudes = intArrayOf(0, 190, 0, 255, 0, 190, 0, 255),
        loopIntervalMs = 2_050L
    ),
    STACCATO_TRIPLE(
        displayName = "Triple Tap",
        description = "Three sharp rhythmic attention taps",
        timingsMs = longArrayOf(0L, 160L, 110L, 160L, 110L, 220L),
        baseAmplitudes = intArrayOf(0, 230, 0, 230, 0, 255),
        loopIntervalMs = 1_450L
    ),
    SOS_MORSE(
        displayName = "SOS Morse",
        description = "Classic ··· — — — ··· rhythm",
        timingsMs = longArrayOf(0L, 120L, 90L, 120L, 90L, 120L, 200L, 340L, 120L, 340L, 120L, 340L),
        baseAmplitudes = intArrayOf(0, 220, 0, 220, 0, 220, 0, 255, 0, 255, 0, 255),
        loopIntervalMs = 2_550L
    ),
    GENTLE_WAVE(
        displayName = "Gentle Wave",
        description = "Soft crescendo swell for calm wake-ups",
        timingsMs = longArrayOf(0L, 180L, 60L, 220L, 60L, 280L, 60L, 180L),
        baseAmplitudes = intArrayOf(0, 95, 0, 160, 0, 230, 0, 115),
        loopIntervalMs = 1_900L
    ),
    RAPID_URGENT(
        displayName = "Rapid Urgent",
        description = "High-energy rapid pulses for deep focus",
        timingsMs = longArrayOf(0L, 120L, 80L, 120L, 80L, 120L, 80L, 120L, 80L, 240L),
        baseAmplitudes = intArrayOf(0, 255, 0, 255, 0, 255, 0, 255, 0, 255),
        loopIntervalMs = 1_400L
    )
}

data class CustomSynthAlertConfig(
    val useCustomSynthAudio: Boolean = false,
    val waveform: SynthWaveform = SynthWaveform.CHORD_BELL,
    val melodyMode: SynthMelodyMode = SynthMelodyMode.RISING_CHIME,
    val baseFrequencyHz: Int = 528,
    val tempoBpm: Int = 120,
    val volumePercent: Int = 85,
    val fadeInEnabled: Boolean = true,
    val hapticEnabled: Boolean = true,
    val hapticPattern: HapticVibrationPattern = HapticVibrationPattern.STANDARD_DOUBLE,
    val hapticIntensityPercent: Int = 90
) {
    fun normalized(): CustomSynthAlertConfig = copy(
        baseFrequencyHz = baseFrequencyHz.coerceIn(MIN_FREQ_HZ, MAX_FREQ_HZ),
        tempoBpm = tempoBpm.coerceIn(MIN_BPM, MAX_BPM),
        volumePercent = volumePercent.coerceIn(MIN_VOLUME, MAX_VOLUME),
        hapticIntensityPercent = hapticIntensityPercent.coerceIn(MIN_HAPTIC_INTENSITY, MAX_HAPTIC_INTENSITY)
    )

    fun summaryLabel(): String {
        val audioPart = if (useCustomSynthAudio) {
            "${waveform.displayName} • ${baseFrequencyHz}Hz"
        } else {
            "System Alarm Tone"
        }
        val hapticPart = if (hapticEnabled) {
            hapticPattern.displayName
        } else {
            "Vibration Off"
        }
        return "$audioPart • $hapticPart"
    }

    companion object {
        const val MIN_FREQ_HZ = 220
        const val MAX_FREQ_HZ = 1200
        const val MIN_BPM = 60
        const val MAX_BPM = 200
        const val MIN_VOLUME = 15
        const val MAX_VOLUME = 100
        const val MIN_HAPTIC_INTENSITY = 20
        const val MAX_HAPTIC_INTENSITY = 100
        val QUICK_FREQ_PRESETS = listOf(440, 528, 660, 880)
    }
}

/**
 * Pure Kotlin 16-bit PCM synthesizer and haptic amplitude scaler.
 * Zero Android runtime dependencies so all waveform synthesis and scaling math is 100% unit-testable.
 */
object AudioSynthPcmGenerator {
    const val SAMPLE_RATE_HZ = 22_050

    fun evaluateWaveform(waveform: SynthWaveform, phaseCycles: Double): Double {
        val frac = phaseCycles - floor(phaseCycles)
        val angle = 2.0 * PI * frac
        return when (waveform) {
            SynthWaveform.SINE -> sin(angle)
            SynthWaveform.TRIANGLE -> 1.0 - 4.0 * abs(frac - 0.5)
            SynthWaveform.SAWTOOTH -> 2.0 * frac - 1.0
            SynthWaveform.SQUARE -> if (frac < 0.5) 0.85 else -0.85
            SynthWaveform.CHORD_BELL -> {
                // Fundamental + warm 2nd harmonic + shimmering 3rd/5th bell overtones
                0.56 * sin(angle) +
                    0.26 * sin(angle * 2.0) +
                    0.12 * sin(angle * 3.0) +
                    0.06 * sin(angle * 4.0)
            }
        }
    }

    /**
     * Generates a smooth, click-free 16-bit mono PCM phrase for one musical cycle of the configured alarm.
     */
    fun generatePhraseSamples(
        config: CustomSynthAlertConfig,
        cycleIndex: Int = 0
    ): ShortArray {
        val safe = config.normalized()
        val notes = safe.melodyMode.noteRatios
        val beatSeconds = 60.0 / safe.tempoBpm.toDouble()
        val noteSeconds = when (safe.melodyMode) {
            SynthMelodyMode.ZEN_BELL -> (beatSeconds * 1.45).coerceIn(0.35, 1.35)
            SynthMelodyMode.URGENT_SIREN -> (beatSeconds * 0.42).coerceIn(0.14, 0.36)
            SynthMelodyMode.RISING_CHIME -> (beatSeconds * 0.58).coerceIn(0.18, 0.55)
            SynthMelodyMode.STEADY_PULSE -> (beatSeconds * 0.65).coerceIn(0.20, 0.60)
        }
        val gapSeconds = when (safe.melodyMode) {
            SynthMelodyMode.ZEN_BELL -> 0.28
            SynthMelodyMode.URGENT_SIREN -> 0.08
            SynthMelodyMode.RISING_CHIME -> 0.09
            SynthMelodyMode.STEADY_PULSE -> 0.24
        }
        val tailRestSeconds = when (safe.melodyMode) {
            SynthMelodyMode.ZEN_BELL -> 0.42
            SynthMelodyMode.URGENT_SIREN -> 0.26
            SynthMelodyMode.RISING_CHIME -> 0.34
            SynthMelodyMode.STEADY_PULSE -> 0.32
        }

        val noteSampleCount = (noteSeconds * SAMPLE_RATE_HZ).roundToInt().coerceAtLeast(1)
        val gapSampleCount = (gapSeconds * SAMPLE_RATE_HZ).roundToInt().coerceAtLeast(0)
        val tailRestSamples = (tailRestSeconds * SAMPLE_RATE_HZ).roundToInt().coerceAtLeast(0)
        val totalSamples = notes.size * (noteSampleCount + gapSampleCount) + tailRestSamples
        val output = ShortArray(totalSamples)

        val masterGain = (safe.volumePercent / 100.0).coerceIn(0.05, 1.0)
        val attackSamples = (0.015 * SAMPLE_RATE_HZ).roundToInt().coerceAtLeast(1)
        val releaseSamples = (0.045 * SAMPLE_RATE_HZ).roundToInt().coerceAtLeast(1)

        var cursor = 0
        for (ratio in notes) {
            val freq = (safe.baseFrequencyHz * ratio).coerceIn(110.0, 3600.0)
            for (i in 0 until noteSampleCount) {
                val t = i.toDouble() / SAMPLE_RATE_HZ.toDouble()
                val rawWave = evaluateWaveform(safe.waveform, freq * t)

                // Envelope shaping to prevent clicks and give Zen Bell / Chime a pleasing decay
                val attackEnv = if (i < attackSamples) i.toDouble() / attackSamples.toDouble() else 1.0
                val releaseStart = (noteSampleCount - releaseSamples).coerceAtLeast(attackSamples)
                val releaseEnv = if (i >= releaseStart) {
                    ((noteSampleCount - i).toDouble() / releaseSamples.toDouble()).coerceIn(0.0, 1.0)
                } else 1.0
                val decayEnv = when (safe.melodyMode) {
                    SynthMelodyMode.ZEN_BELL -> kotlin.math.exp(-2.8 * (i.toDouble() / noteSampleCount.toDouble()))
                    SynthMelodyMode.RISING_CHIME -> kotlin.math.exp(-1.1 * (i.toDouble() / noteSampleCount.toDouble()))
                    else -> 1.0
                }

                // Gentle fade-in across the first cycle when enabled
                val fadeMultiplier = if (safe.fadeInEnabled && cycleIndex == 0) {
                    val globalFrac = cursor.toDouble() / totalSamples.toDouble().coerceAtLeast(1.0)
                    (0.28 + 0.72 * globalFrac).coerceIn(0.28, 1.0)
                } else 1.0

                val sampleDouble = rawWave * attackEnv * releaseEnv * decayEnv * masterGain * fadeMultiplier
                val clamped = (sampleDouble * 28_500.0).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                output[cursor++] = clamped.toShort()
            }
            cursor += gapSampleCount
        }
        return output
    }

    /**
     * Generates normalized [-1f, 1f] points for the live 3D oscilloscope waveform visualizer.
     */
    fun sampleWaveformPreviewPoints(
        waveform: SynthWaveform,
        pointCount: Int = 96,
        cycles: Float = 2.5f,
        phaseOffsetCycles: Float = 0f
    ): List<Float> {
        val safeCount = pointCount.coerceAtLeast(8)
        return List(safeCount) { idx ->
            val u = idx.toDouble() / (safeCount - 1).toDouble()
            evaluateWaveform(waveform, u * cycles + phaseOffsetCycles).toFloat().coerceIn(-1f, 1f)
        }
    }

    /**
     * Scales a haptic pattern's amplitude envelope by [intensityPercent] while keeping pause 0s intact
     * and clamping active pulses to valid Android VibrationEffect amplitude range [1, 255].
     */
    fun buildScaledAmplitudes(
        pattern: HapticVibrationPattern,
        intensityPercent: Int
    ): IntArray {
        val scale = intensityPercent.coerceIn(
            CustomSynthAlertConfig.MIN_HAPTIC_INTENSITY,
            CustomSynthAlertConfig.MAX_HAPTIC_INTENSITY
        ) / 100.0
        return IntArray(pattern.baseAmplitudes.size) { idx ->
            val base = pattern.baseAmplitudes[idx]
            if (base <= 0) 0 else (base * scale).roundToInt().coerceIn(1, 255)
        }
    }
}

/**
 * Local SharedPreferences store + reactive StateFlow for custom audio synthesizer and haptic settings.
 */
object AudioSynthPreferences {
    private const val PREFS_NAME = "chronosync_audio_synth_prefs"
    private const val KEY_USE_CUSTOM_SYNTH = "use_custom_synth_audio"
    private const val KEY_WAVEFORM = "synth_waveform"
    private const val KEY_MELODY = "synth_melody_mode"
    private const val KEY_FREQ_HZ = "synth_base_freq_hz"
    private const val KEY_TEMPO_BPM = "synth_tempo_bpm"
    private const val KEY_VOLUME_PCT = "synth_volume_pct"
    private const val KEY_FADE_IN = "synth_fade_in"
    private const val KEY_HAPTIC_ENABLED = "haptic_enabled"
    private const val KEY_HAPTIC_PATTERN = "haptic_pattern"
    private const val KEY_HAPTIC_INTENSITY = "haptic_intensity_pct"

    @Volatile
    private var initialized = false
    private val _config = MutableStateFlow(CustomSynthAlertConfig())
    val config: StateFlow<CustomSynthAlertConfig> = _config.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val waveform = runCatching {
                SynthWaveform.valueOf(prefs.getString(KEY_WAVEFORM, SynthWaveform.CHORD_BELL.name) ?: "")
            }.getOrDefault(SynthWaveform.CHORD_BELL)
            val melody = runCatching {
                SynthMelodyMode.valueOf(prefs.getString(KEY_MELODY, SynthMelodyMode.RISING_CHIME.name) ?: "")
            }.getOrDefault(SynthMelodyMode.RISING_CHIME)
            val pattern = runCatching {
                HapticVibrationPattern.valueOf(
                    prefs.getString(KEY_HAPTIC_PATTERN, HapticVibrationPattern.STANDARD_DOUBLE.name) ?: ""
                )
            }.getOrDefault(HapticVibrationPattern.STANDARD_DOUBLE)

            _config.value = CustomSynthAlertConfig(
                useCustomSynthAudio = prefs.getBoolean(KEY_USE_CUSTOM_SYNTH, false),
                waveform = waveform,
                melodyMode = melody,
                baseFrequencyHz = prefs.getInt(KEY_FREQ_HZ, 528),
                tempoBpm = prefs.getInt(KEY_TEMPO_BPM, 120),
                volumePercent = prefs.getInt(KEY_VOLUME_PCT, 85),
                fadeInEnabled = prefs.getBoolean(KEY_FADE_IN, true),
                hapticEnabled = prefs.getBoolean(KEY_HAPTIC_ENABLED, true),
                hapticPattern = pattern,
                hapticIntensityPercent = prefs.getInt(KEY_HAPTIC_INTENSITY, 90)
            ).normalized()
            initialized = true
        }
    }

    fun update(context: Context, transform: (CustomSynthAlertConfig) -> CustomSynthAlertConfig) {
        init(context)
        val next = transform(_config.value).normalized()
        _config.value = next
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_USE_CUSTOM_SYNTH, next.useCustomSynthAudio)
            .putString(KEY_WAVEFORM, next.waveform.name)
            .putString(KEY_MELODY, next.melodyMode.name)
            .putInt(KEY_FREQ_HZ, next.baseFrequencyHz)
            .putInt(KEY_TEMPO_BPM, next.tempoBpm)
            .putInt(KEY_VOLUME_PCT, next.volumePercent)
            .putBoolean(KEY_FADE_IN, next.fadeInEnabled)
            .putBoolean(KEY_HAPTIC_ENABLED, next.hapticEnabled)
            .putString(KEY_HAPTIC_PATTERN, next.hapticPattern.name)
            .putInt(KEY_HAPTIC_INTENSITY, next.hapticIntensityPercent)
            .apply()
    }
}
