package com.example.alarm

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Selectable tone presets for scheduled Auto Alarms.
 */
enum class AutoAlarmTonePreset(
    val displayName: String,
    val subtitle: String,
    val isBuiltInSynth: Boolean
) {
    SYSTEM_DEFAULT(
        displayName = "System Alarm",
        subtitle = "Device default alarm ringtone",
        isBuiltInSynth = false
    ),
    SUNRISE_CHIME(
        displayName = "Sunrise Chime",
        subtitle = "Warm rising harmonic bell • 528Hz",
        isBuiltInSynth = true
    ),
    CRISP_FOCUS_ALARM(
        displayName = "Crisp Focus Bell",
        subtitle = "Clear mellow triangle chime • 660Hz",
        isBuiltInSynth = true
    ),
    ENERGETIC_PULSE(
        displayName = "Energetic Pulse",
        subtitle = "Upbeat rhythmic alarm • 740Hz",
        isBuiltInSynth = true
    ),
    DEEP_ZEN_GONG(
        displayName = "Deep Zen Gong",
        subtitle = "Calm resonant low bell • 396Hz",
        isBuiltInSynth = true
    ),
    CUSTOM_SYNTH(
        displayName = "Synth Studio",
        subtitle = "Uses Audio Synth Studio settings",
        isBuiltInSynth = true
    ),
    DEVICE_RINGTONE(
        displayName = "Device Tone",
        subtitle = "Pick any alarm tone on your phone",
        isBuiltInSynth = false
    )
}

/**
 * Selectable notification tone presets for ergonomic Stretch Breaks.
 */
enum class StretchBreakTonePreset(
    val displayName: String,
    val subtitle: String,
    val isBuiltInSynth: Boolean
) {
    GENTLE_CHIME(
        displayName = "Gentle Breeze",
        subtitle = "Soft 2-note crystalline bell • 528Hz",
        isBuiltInSynth = true
    ),
    ERGONOMIC_BELL(
        displayName = "Posture Zen Bell",
        subtitle = "Calm stand & stretch gong • 432Hz",
        isBuiltInSynth = true
    ),
    SOFT_WATERDROP(
        displayName = "Soft Drop",
        subtitle = "Light airy sine chime • 660Hz",
        isBuiltInSynth = true
    ),
    ENERGIZING_STRETCH(
        displayName = "Refresh Chime",
        subtitle = "Uplifting stretch melody • 588Hz",
        isBuiltInSynth = true
    ),
    SYSTEM_NOTIFICATION(
        displayName = "System Alert",
        subtitle = "Device default notification sound",
        isBuiltInSynth = false
    ),
    SILENT_VIBRATE(
        displayName = "Vibrate Only",
        subtitle = "Silent gentle haptic reminder",
        isBuiltInSynth = false
    ),
    DEVICE_NOTIFICATION(
        displayName = "Device Tone",
        subtitle = "Pick any notification sound on phone",
        isBuiltInSynth = false
    )
}

enum class AlertAudioRole {
    AUTO_ALARM,
    TIMER,
    STRETCH_BREAK
}

/**
 * Persisted configuration for custom Auto Alarm and Stretch Break notification tones.
 * Pure Kotlin helpers so tone resolution and stretch-break detection are 100% unit-testable.
 */
data class AlertToneConfig(
    val autoAlarmTone: AutoAlarmTonePreset = AutoAlarmTonePreset.SYSTEM_DEFAULT,
    val autoAlarmCustomUri: String = "",
    val autoAlarmCustomTitle: String = "",
    val stretchBreakTone: StretchBreakTonePreset = StretchBreakTonePreset.GENTLE_CHIME,
    val stretchBreakCustomUri: String = "",
    val stretchBreakCustomTitle: String = "",
    val stretchBreakSoundEnabled: Boolean = true
) {
    fun activeAutoAlarmLabel(): String {
        return when (autoAlarmTone) {
            AutoAlarmTonePreset.DEVICE_RINGTONE ->
                autoAlarmCustomTitle.trim().takeIf { it.isNotBlank() } ?: "Device Ringtone"
            else -> autoAlarmTone.displayName
        }
    }

    fun activeStretchBreakLabel(): String {
        if (!stretchBreakSoundEnabled) return "Muted (Vibrate Only)"
        return when (stretchBreakTone) {
            StretchBreakTonePreset.DEVICE_NOTIFICATION ->
                stretchBreakCustomTitle.trim().takeIf { it.isNotBlank() } ?: "Device Notification"
            else -> stretchBreakTone.displayName
        }
    }

    fun summaryLabel(): String =
        "Alarm: ${activeAutoAlarmLabel()} • Stretch: ${activeStretchBreakLabel()}"

    /**
     * Resolves a synthesized PCM configuration for an Auto Alarm, or null when a system/device URI should play.
     */
    fun resolveAutoAlarmSynthConfig(baseSynth: CustomSynthAlertConfig): CustomSynthAlertConfig? {
        val safeBase = baseSynth.normalized()
        return when (autoAlarmTone) {
            AutoAlarmTonePreset.SYSTEM_DEFAULT ->
                if (safeBase.useCustomSynthAudio) safeBase else null
            AutoAlarmTonePreset.DEVICE_RINGTONE -> null
            AutoAlarmTonePreset.CUSTOM_SYNTH ->
                safeBase.copy(useCustomSynthAudio = true)
            AutoAlarmTonePreset.SUNRISE_CHIME -> CustomSynthAlertConfig(
                useCustomSynthAudio = true,
                waveform = SynthWaveform.CHORD_BELL,
                melodyMode = SynthMelodyMode.RISING_CHIME,
                baseFrequencyHz = 528,
                tempoBpm = 112,
                volumePercent = safeBase.volumePercent,
                fadeInEnabled = true,
                hapticEnabled = safeBase.hapticEnabled,
                hapticPattern = safeBase.hapticPattern,
                hapticIntensityPercent = safeBase.hapticIntensityPercent
            ).normalized()
            AutoAlarmTonePreset.CRISP_FOCUS_ALARM -> CustomSynthAlertConfig(
                useCustomSynthAudio = true,
                waveform = SynthWaveform.TRIANGLE,
                melodyMode = SynthMelodyMode.RISING_CHIME,
                baseFrequencyHz = 660,
                tempoBpm = 132,
                volumePercent = safeBase.volumePercent,
                fadeInEnabled = safeBase.fadeInEnabled,
                hapticEnabled = safeBase.hapticEnabled,
                hapticPattern = safeBase.hapticPattern,
                hapticIntensityPercent = safeBase.hapticIntensityPercent
            ).normalized()
            AutoAlarmTonePreset.ENERGETIC_PULSE -> CustomSynthAlertConfig(
                useCustomSynthAudio = true,
                waveform = SynthWaveform.SAWTOOTH,
                melodyMode = SynthMelodyMode.URGENT_SIREN,
                baseFrequencyHz = 740,
                tempoBpm = 148,
                volumePercent = safeBase.volumePercent,
                fadeInEnabled = false,
                hapticEnabled = safeBase.hapticEnabled,
                hapticPattern = safeBase.hapticPattern,
                hapticIntensityPercent = safeBase.hapticIntensityPercent
            ).normalized()
            AutoAlarmTonePreset.DEEP_ZEN_GONG -> CustomSynthAlertConfig(
                useCustomSynthAudio = true,
                waveform = SynthWaveform.SINE,
                melodyMode = SynthMelodyMode.ZEN_BELL,
                baseFrequencyHz = 396,
                tempoBpm = 84,
                volumePercent = safeBase.volumePercent,
                fadeInEnabled = true,
                hapticEnabled = safeBase.hapticEnabled,
                hapticPattern = safeBase.hapticPattern,
                hapticIntensityPercent = safeBase.hapticIntensityPercent
            ).normalized()
        }
    }

    /**
     * Resolves a gentle synthesized PCM configuration for a Stretch Break notification,
     * or null when silent or using a system/device notification ringtone URI.
     */
    fun resolveStretchBreakSynthConfig(baseSynth: CustomSynthAlertConfig = CustomSynthAlertConfig()): CustomSynthAlertConfig? {
        if (!stretchBreakSoundEnabled) return null
        val gentleVolume = (baseSynth.normalized().volumePercent).coerceIn(35, 85)
        return when (stretchBreakTone) {
            StretchBreakTonePreset.GENTLE_CHIME -> CustomSynthAlertConfig(
                useCustomSynthAudio = true,
                waveform = SynthWaveform.CHORD_BELL,
                melodyMode = SynthMelodyMode.ZEN_BELL,
                baseFrequencyHz = 528,
                tempoBpm = 92,
                volumePercent = gentleVolume,
                fadeInEnabled = true,
                hapticEnabled = true,
                hapticPattern = HapticVibrationPattern.GENTLE_WAVE,
                hapticIntensityPercent = 65
            ).normalized()
            StretchBreakTonePreset.ERGONOMIC_BELL -> CustomSynthAlertConfig(
                useCustomSynthAudio = true,
                waveform = SynthWaveform.SINE,
                melodyMode = SynthMelodyMode.ZEN_BELL,
                baseFrequencyHz = 432,
                tempoBpm = 80,
                volumePercent = gentleVolume,
                fadeInEnabled = true,
                hapticEnabled = true,
                hapticPattern = HapticVibrationPattern.GENTLE_WAVE,
                hapticIntensityPercent = 60
            ).normalized()
            StretchBreakTonePreset.SOFT_WATERDROP -> CustomSynthAlertConfig(
                useCustomSynthAudio = true,
                waveform = SynthWaveform.TRIANGLE,
                melodyMode = SynthMelodyMode.STEADY_PULSE,
                baseFrequencyHz = 660,
                tempoBpm = 104,
                volumePercent = gentleVolume,
                fadeInEnabled = false,
                hapticEnabled = true,
                hapticPattern = HapticVibrationPattern.HEARTBEAT,
                hapticIntensityPercent = 60
            ).normalized()
            StretchBreakTonePreset.ENERGIZING_STRETCH -> CustomSynthAlertConfig(
                useCustomSynthAudio = true,
                waveform = SynthWaveform.CHORD_BELL,
                melodyMode = SynthMelodyMode.RISING_CHIME,
                baseFrequencyHz = 588,
                tempoBpm = 118,
                volumePercent = gentleVolume,
                fadeInEnabled = false,
                hapticEnabled = true,
                hapticPattern = HapticVibrationPattern.STACCATO_TRIPLE,
                hapticIntensityPercent = 70
            ).normalized()
            StretchBreakTonePreset.SYSTEM_NOTIFICATION,
            StretchBreakTonePreset.SILENT_VIBRATE,
            StretchBreakTonePreset.DEVICE_NOTIFICATION -> null
        }
    }

    fun isStretchBreakMuted(): Boolean =
        !stretchBreakSoundEnabled || stretchBreakTone == StretchBreakTonePreset.SILENT_VIBRATE

    companion object {
        private val STRETCH_KEYWORDS = listOf(
            "stretch",
            "stand break",
            "ergonomic",
            "posture break",
            "posture check",
            "breathing gap",
            "stand & stretch",
            "stand and stretch",
            "mobility break"
        )

        fun isStretchBreakAlert(
            alertId: String = "",
            label: String = "",
            title: String = "",
            body: String = ""
        ): Boolean {
            val idNorm = alertId.trim().lowercase(Locale.US)
            if (idNorm.startsWith("stretch_") || idNorm.contains("ergonomic_break")) {
                return true
            }
            val combined = "$label $title $body".lowercase(Locale.US)
            return STRETCH_KEYWORDS.any { keyword -> combined.contains(keyword) }
        }

        fun resolveAudioRole(
            alertId: String,
            label: String,
            isTimer: Boolean,
            notificationTitle: String = "",
            notificationBody: String = ""
        ): AlertAudioRole {
            if (isStretchBreakAlert(alertId, label, notificationTitle, notificationBody)) {
                return AlertAudioRole.STRETCH_BREAK
            }
            return if (isTimer) AlertAudioRole.TIMER else AlertAudioRole.AUTO_ALARM
        }
    }
}

/**
 * Local SharedPreferences store + reactive StateFlow for custom Auto Alarm and Stretch Break tones.
 */
object AlertTonePreferences {
    private const val PREFS_NAME = "chronosync_alert_tone_prefs"
    private const val KEY_AUTO_ALARM_TONE = "auto_alarm_tone_preset"
    private const val KEY_AUTO_ALARM_URI = "auto_alarm_custom_uri"
    private const val KEY_AUTO_ALARM_TITLE = "auto_alarm_custom_title"
    private const val KEY_STRETCH_BREAK_TONE = "stretch_break_tone_preset"
    private const val KEY_STRETCH_BREAK_URI = "stretch_break_custom_uri"
    private const val KEY_STRETCH_BREAK_TITLE = "stretch_break_custom_title"
    private const val KEY_STRETCH_BREAK_SOUND_ENABLED = "stretch_break_sound_enabled"

    @Volatile
    private var initialized = false
    private val _config = MutableStateFlow(AlertToneConfig())
    val config: StateFlow<AlertToneConfig> = _config.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val autoAlarmPreset = runCatching {
                AutoAlarmTonePreset.valueOf(
                    prefs.getString(KEY_AUTO_ALARM_TONE, AutoAlarmTonePreset.SYSTEM_DEFAULT.name).orEmpty()
                )
            }.getOrDefault(AutoAlarmTonePreset.SYSTEM_DEFAULT)

            val stretchPreset = runCatching {
                StretchBreakTonePreset.valueOf(
                    prefs.getString(KEY_STRETCH_BREAK_TONE, StretchBreakTonePreset.GENTLE_CHIME.name).orEmpty()
                )
            }.getOrDefault(StretchBreakTonePreset.GENTLE_CHIME)

            _config.value = AlertToneConfig(
                autoAlarmTone = autoAlarmPreset,
                autoAlarmCustomUri = prefs.getString(KEY_AUTO_ALARM_URI, "").orEmpty(),
                autoAlarmCustomTitle = prefs.getString(KEY_AUTO_ALARM_TITLE, "").orEmpty(),
                stretchBreakTone = stretchPreset,
                stretchBreakCustomUri = prefs.getString(KEY_STRETCH_BREAK_URI, "").orEmpty(),
                stretchBreakCustomTitle = prefs.getString(KEY_STRETCH_BREAK_TITLE, "").orEmpty(),
                stretchBreakSoundEnabled = prefs.getBoolean(KEY_STRETCH_BREAK_SOUND_ENABLED, true)
            )
            initialized = true
        }
    }

    fun update(context: Context, transform: (AlertToneConfig) -> AlertToneConfig) {
        init(context)
        val next = transform(_config.value)
        _config.value = next
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_AUTO_ALARM_TONE, next.autoAlarmTone.name)
            .putString(KEY_AUTO_ALARM_URI, next.autoAlarmCustomUri)
            .putString(KEY_AUTO_ALARM_TITLE, next.autoAlarmCustomTitle)
            .putString(KEY_STRETCH_BREAK_TONE, next.stretchBreakTone.name)
            .putString(KEY_STRETCH_BREAK_URI, next.stretchBreakCustomUri)
            .putString(KEY_STRETCH_BREAK_TITLE, next.stretchBreakCustomTitle)
            .putBoolean(KEY_STRETCH_BREAK_SOUND_ENABLED, next.stretchBreakSoundEnabled)
            .apply()
    }
}
