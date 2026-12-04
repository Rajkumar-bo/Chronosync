package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class RingingAlertState(
    val alertId: String,
    val label: String,
    val isTimer: Boolean,
    val notificationId: Int,
    val startedAtMillis: Long
)

/**
 * Singleton audio + vibration controller for finished timers and alarms.
 *
 * Uses explicit USAGE_ALARM AudioAttributes and VibrationAttributes so timers
 * ring loudly and vibrate reliably even when the phone is on Vibrate/Silent or
 * when notification channels are muted by OEM skins (MIUI/HyperOS/OneUI).
 */
object TimerAlertController {

    private const val TAG = "TimerAlertController"
    private const val AUTO_SILENCE_MS = 60_000L
    private const val DEDUP_WINDOW_MS = 4_000L

    private val ALARM_VIBRATION_PATTERN = longArrayOf(0L, 650L, 350L, 650L, 350L, 900L, 700L)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Any()

    private val _ringingState = MutableStateFlow<RingingAlertState?>(null)
    val ringingState: StateFlow<RingingAlertState?> = _ringingState.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var fallbackRingtone: Ringtone? = null
    private var toneLoopJob: Job? = null
    private var autoStopJob: Job? = null
    private var activeVibrator: Vibrator? = null
    private var activeAudioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private var lastAlertId: String? = null
    private var lastAlertStartedAtMillis: Long = 0L

    fun startRinging(
        context: Context,
        alertId: String,
        label: String,
        isTimer: Boolean,
        notificationId: Int
    ) {
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()

        synchronized(lock) {
            // Deduplicate if both AlarmManager broadcast and in-app ticker fire for the same timer
            if (lastAlertId == alertId && (now - lastAlertStartedAtMillis) < DEDUP_WINDOW_MS) {
                return
            }
            stopHardwareLocked(cancelNotification = false, context = appContext)
            lastAlertId = alertId
            lastAlertStartedAtMillis = now

            _ringingState.value = RingingAlertState(
                alertId = alertId,
                label = label,
                isTimer = isTimer,
                notificationId = notificationId,
                startedAtMillis = now
            )

            val alarmAttributes = buildAlarmAudioAttributes()
            requestAlarmAudioFocusLocked(appContext, alarmAttributes)
            startAlarmAudioLocked(appContext, alarmAttributes)
            startAlarmVibrationLocked(appContext, alarmAttributes)

            autoStopJob = scope.launch {
                delay(AUTO_SILENCE_MS)
                stopRinging(appContext, cancelNotification = false)
            }
        }
    }

    fun stopRinging(
        context: Context? = null,
        cancelNotification: Boolean = true
    ) {
        val appContext = context?.applicationContext
        synchronized(lock) {
            stopHardwareLocked(cancelNotification = cancelNotification, context = appContext)
            _ringingState.value = null
        }
    }

    fun stopIfAlertMatches(context: Context? = null, alertId: String) {
        if (_ringingState.value?.alertId == alertId) {
            stopRinging(context = context, cancelNotification = true)
        }
    }

    private fun stopHardwareLocked(cancelNotification: Boolean, context: Context?) {
        autoStopJob?.cancel()
        autoStopJob = null

        toneLoopJob?.cancel()
        toneLoopJob = null

        try {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                reset()
                release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping MediaPlayer", e)
        } finally {
            mediaPlayer = null
        }

        try {
            fallbackRingtone?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping fallback ringtone", e)
        } finally {
            fallbackRingtone = null
        }

        try {
            activeVibrator?.cancel()
        } catch (e: Exception) {
            Log.w(TAG, "Error cancelling vibration", e)
        } finally {
            activeVibrator = null
        }

        abandonAudioFocusLocked()

        if (cancelNotification && context != null) {
            _ringingState.value?.notificationId?.let { id ->
                try {
                    NotificationManagerCompat.from(context).cancel(id)
                } catch (_: Exception) {
                    // Ignore
                }
            }
        }
    }

    private fun buildAlarmAudioAttributes(): AudioAttributes {
        return AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }

    private fun resolveAlarmUri(): Uri? {
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    }

    private fun requestAlarmAudioFocusLocked(context: Context, attributes: AudioAttributes) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            activeAudioManager = audioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attributes)
                    .setWillPauseWhenDucked(false)
                    .build()
                audioFocusRequest = request
                audioManager.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_ALARM,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not request alarm audio focus", e)
        }
    }

    private fun abandonAudioFocusLocked() {
        try {
            val audioManager = activeAudioManager
            if (audioManager != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.abandonAudioFocus(null)
                }
            }
        } catch (_: Exception) {
            // Ignore
        } finally {
            audioFocusRequest = null
            activeAudioManager = null
        }
    }

    private fun startAlarmAudioLocked(context: Context, attributes: AudioAttributes) {
        val uri = resolveAlarmUri()

        // 1. Primary: MediaPlayer on USAGE_ALARM (loud, looping, ignores ringer silent mode)
        if (uri != null) {
            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(attributes)
                    setDataSource(context, uri)
                    isLooping = true
                    prepare()
                    start()
                }
                mediaPlayer = player
                return
            } catch (e: Exception) {
                Log.w(TAG, "MediaPlayer alarm playback failed, trying Ringtone fallback", e)
            }
        }

        // 2. Fallback: System Ringtone with USAGE_ALARM AudioAttributes
        if (uri != null) {
            try {
                val ringtone = RingtoneManager.getRingtone(context, uri)
                if (ringtone != null) {
                    ringtone.audioAttributes = attributes
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        ringtone.isLooping = true
                    }
                    ringtone.play()
                    fallbackRingtone = ringtone
                    return
                }
            } catch (e: Exception) {
                Log.w(TAG, "Ringtone alarm fallback failed, trying ToneGenerator", e)
            }
        }

        // 3. Last-resort fallback: Synthesized Alarm Beeps on STREAM_ALARM
        toneLoopJob = scope.launch(Dispatchers.Default) {
            var toneGenerator: ToneGenerator? = null
            try {
                toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 100)
                while (isActive) {
                    toneGenerator.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 600)
                    delay(900L)
                }
            } catch (e: Exception) {
                Log.w(TAG, "ToneGenerator fallback failed", e)
            } finally {
                try {
                    toneGenerator?.stopTone()
                    toneGenerator?.release()
                } catch (_: Exception) {
                    // Ignore
                }
            }
        }
    }

    private fun startAlarmVibrationLocked(context: Context, alarmAttributes: AudioAttributes) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (!vibrator.hasVibrator()) return
            activeVibrator = vibrator

            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                VibrationEffect.createWaveform(ALARM_VIBRATION_PATTERN, 0)
            } else {
                null
            }

            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && effect != null -> {
                    val vibAttributes = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_ALARM)
                        .build()
                    vibrator.vibrate(effect, vibAttributes)
                }

                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && effect != null -> {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(effect, alarmAttributes)
                }

                else -> {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(ALARM_VIBRATION_PATTERN, 0, alarmAttributes)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Alarm vibration failed", e)
        }
    }
}
