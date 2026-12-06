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
import android.os.PowerManager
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
 * Singleton audio + vibration controller for started/finished timers and alarms.
 *
 * Hardened for real Android 13–16 devices and OEM skins (MIUI/HyperOS/OneUI):
 * - Holds a bounded PARTIAL_WAKE_LOCK while ringing so Doze/screen-off never suspends playback.
 * - Uses USAGE_ALARM when Alarm volume > 0, and falls back to Ring/Media streams if the user
 *   has muted the Alarm volume to 0 so the ringtone is still audible.
 * - Resolves multiple actual system ringtone URIs and falls back cleanly to Ringtone / ToneGenerator.
 * - Uses max-amplitude VibrationEffect with USAGE_ALARM VibrationAttributes and re-asserts
 *   vibration from foreground service context (TimerRingService) so background vibration is never dropped.
 */
object TimerAlertController {

    private const val TAG = "TimerAlertController"
    const val DEFAULT_AUTO_SILENCE_MS = 60_000L
    const val TIMER_START_AUTO_SILENCE_MS = 18_000L
    private const val DEDUP_WINDOW_MS = 4_000L

    private val ALARM_VIBRATION_TIMINGS = longArrayOf(0L, 650L, 300L, 650L, 300L, 900L, 650L)
    private val ALARM_VIBRATION_AMPLITUDES = intArrayOf(0, 255, 0, 255, 0, 255, 0)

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
    private var wakeLock: PowerManager.WakeLock? = null

    private var lastAlertId: String? = null
    private var lastAlertStartedAtMillis: Long = 0L

    fun startRinging(
        context: Context,
        alertId: String,
        label: String,
        isTimer: Boolean,
        notificationId: Int,
        autoSilenceMs: Long = DEFAULT_AUTO_SILENCE_MS
    ) {
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()
        val effectiveSilenceMs = autoSilenceMs.coerceIn(5_000L, 120_000L)

        synchronized(lock) {
            // Deduplicate if both AlarmManager broadcast and in-app ticker fire for the same event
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

            acquireWakeLockLocked(appContext, effectiveSilenceMs + 5_000L)
            val (audioAttributes, streamType) = resolveEffectiveAudioConfig(appContext)
            requestAlarmAudioFocusLocked(appContext, audioAttributes, streamType)
            startAlarmAudioLocked(appContext, audioAttributes, streamType)
            startAlarmVibrationLocked(appContext, audioAttributes)

            autoStopJob = scope.launch {
                delay(effectiveSilenceMs)
                stopRinging(appContext, cancelNotification = false, stopService = true)
            }
        }
    }

    /**
     * Called by [TimerRingService] immediately after calling startForeground().
     * On Android 13+ and MIUI/HyperOS, vibration started from a background BroadcastReceiver
     * before foreground promotion can be silently suppressed; re-asserting vibration (and verifying
     * audio is actively playing) from the foreground service guarantees both ring and vibrate work.
     */
    fun ensureRingingFromForeground(
        context: Context,
        alertId: String,
        label: String,
        isTimer: Boolean,
        notificationId: Int,
        autoSilenceMs: Long = DEFAULT_AUTO_SILENCE_MS
    ) {
        val appContext = context.applicationContext
        synchronized(lock) {
            val current = _ringingState.value
            if (current != null && current.alertId == alertId) {
                val (audioAttributes, streamType) = resolveEffectiveAudioConfig(context)
                val audioActive = try {
                    mediaPlayer?.isPlaying == true ||
                        fallbackRingtone?.isPlaying == true ||
                        toneLoopJob?.isActive == true
                } catch (_: Exception) {
                    false
                }
                if (!audioActive) {
                    requestAlarmAudioFocusLocked(context, audioAttributes, streamType)
                    startAlarmAudioLocked(context, audioAttributes, streamType)
                }
                // Always re-assert vibration from the live foreground Service context
                startAlarmVibrationLocked(context, audioAttributes)
                return
            }
        }
        startRinging(
            context = appContext,
            alertId = alertId,
            label = label,
            isTimer = isTimer,
            notificationId = notificationId,
            autoSilenceMs = autoSilenceMs
        )
    }

    fun stopRinging(
        context: Context? = null,
        cancelNotification: Boolean = true,
        stopService: Boolean = true
    ) {
        val appContext = context?.applicationContext
        synchronized(lock) {
            stopHardwareLocked(cancelNotification = cancelNotification, context = appContext)
            _ringingState.value = null
        }
        if (stopService && appContext != null) {
            TimerRingService.stop(appContext)
        }
    }

    fun stopIfAlertMatches(context: Context? = null, alertId: String) {
        if (_ringingState.value?.alertId == alertId) {
            stopRinging(context = context, cancelNotification = true, stopService = true)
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
        releaseWakeLockLocked()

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

    private fun acquireWakeLockLocked(context: Context, timeoutMs: Long) {
        releaseWakeLockLocked()
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ChronoSync:TimerRingLock").apply {
                setReferenceCounted(false)
                acquire(timeoutMs)
            }
            wakeLock = wl
        } catch (e: Exception) {
            Log.w(TAG, "Could not acquire wake lock", e)
        }
    }

    private fun releaseWakeLockLocked() {
        try {
            wakeLock?.let { wl ->
                if (wl.isHeld) wl.release()
            }
        } catch (_: Exception) {
            // Ignore
        } finally {
            wakeLock = null
        }
    }

    private fun resolveEffectiveAudioConfig(context: Context): Pair<AudioAttributes, Int> {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val alarmVol = audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 1
        val ringVol = audioManager?.getStreamVolume(AudioManager.STREAM_RING) ?: 0
        val musicVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0

        val (usage, streamType) = when {
            alarmVol > 0 -> AudioAttributes.USAGE_ALARM to AudioManager.STREAM_ALARM
            ringVol > 0 -> AudioAttributes.USAGE_NOTIFICATION_RINGTONE to AudioManager.STREAM_RING
            musicVol > 0 -> AudioAttributes.USAGE_MEDIA to AudioManager.STREAM_MUSIC
            else -> AudioAttributes.USAGE_ALARM to AudioManager.STREAM_ALARM
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        return attrs to streamType
    }

    private fun resolveCandidateAlarmUris(context: Context): List<Uri> {
        return buildList {
            fun addIfValid(uri: Uri?) {
                if (uri != null && uri != Uri.EMPTY && uri !in this) add(uri)
            }
            runCatching { addIfValid(RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)) }
            runCatching { addIfValid(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)) }
            runCatching { addIfValid(RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE)) }
            runCatching { addIfValid(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)) }
            runCatching { addIfValid(RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_NOTIFICATION)) }
            runCatching { addIfValid(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)) }
        }
    }

    private fun requestAlarmAudioFocusLocked(
        context: Context,
        attributes: AudioAttributes,
        streamType: Int
    ) {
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
                    streamType,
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

    private fun startAlarmAudioLocked(
        context: Context,
        attributes: AudioAttributes,
        streamType: Int
    ) {
        val uris = resolveCandidateAlarmUris(context)

        // 1. Primary: MediaPlayer trying actual alarm/ringtone/notification URIs
        for (uri in uris) {
            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(attributes)
                    setDataSource(context, uri)
                    isLooping = true
                    setOnErrorListener { mp, _, _ ->
                        try {
                            mp.reset()
                            mp.release()
                        } catch (_: Exception) {
                        }
                        synchronized(lock) {
                            if (mediaPlayer === mp) {
                                mediaPlayer = null
                                startToneGeneratorLocked(streamType)
                            }
                        }
                        true
                    }
                    prepare()
                    start()
                }
                mediaPlayer = player
                return
            } catch (e: Exception) {
                Log.w(TAG, "MediaPlayer playback failed for $uri, trying next URI", e)
            }
        }

        // 2. Fallback: System Ringtone with explicit AudioAttributes
        for (uri in uris) {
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
                Log.w(TAG, "Ringtone fallback failed for $uri, trying next", e)
            }
        }

        // 3. Last-resort fallback: Synthesized Alarm Beeps on the effective stream
        startToneGeneratorLocked(streamType)
    }

    private fun startToneGeneratorLocked(streamType: Int) {
        toneLoopJob?.cancel()
        toneLoopJob = scope.launch(Dispatchers.Default) {
            var toneGenerator: ToneGenerator? = null
            try {
                toneGenerator = ToneGenerator(streamType, 100)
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
            vibrator.cancel()

            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(ALARM_VIBRATION_TIMINGS, ALARM_VIBRATION_AMPLITUDES, 0)
                } else {
                    VibrationEffect.createWaveform(ALARM_VIBRATION_TIMINGS, 0)
                }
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
                    val vibAudioAttrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(effect, vibAudioAttrs)
                }

                else -> {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(ALARM_VIBRATION_TIMINGS, 0, alarmAttributes)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Alarm vibration failed", e)
        }
    }
}
