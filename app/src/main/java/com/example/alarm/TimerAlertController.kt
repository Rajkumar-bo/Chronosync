package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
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
    val startedAtMillis: Long,
    val isAudioRinging: Boolean = true,
    val notificationTitle: String = "",
    val notificationBody: String = ""
)

/**
 * Singleton audio + vibration controller for started/finished timers and alarms.
 *
 * Hardened for real Android 13–16 devices and OEM skins (MIUI/HyperOS/OneUI):
 * - Holds a bounded PARTIAL_WAKE_LOCK while ringing so Doze/screen-off never suspends playback.
 * - Uses USAGE_ALARM when Alarm volume > 0, and falls back to Ring/Media streams if the user
 *   has muted the Alarm volume to 0 so the ringtone is still audible.
 * - Resolves multiple actual system ringtone URIs and falls back cleanly to Ringtone / ToneGenerator.
 * - Uses finite non-repeating (repeat = -1) max-amplitude vibration pulses driven by a cancellable
 *   session-guarded coroutine loop, and always cancels via both cached handles and fresh
 *   VibratorManager/Vibrator lookups so vibration can NEVER stay stuck after stopping.
 * - Supports instant hardware volume-key cancellation and persistent on-screen alerts that remain
 *   visible until explicitly dismissed.
 */
object TimerAlertController {

    private const val TAG = "TimerAlertController"
    private const val PREFS_ALERT_BEHAVIOR = "chronosync_alert_behavior"
    private const val KEY_HARDWARE_BUTTON_DISMISS = "hardware_button_dismiss_enabled"
    private const val KEY_PERSISTENT_SCREEN_ALERT = "persistent_screen_alert_enabled"

    const val DEFAULT_AUTO_SILENCE_MS = 60_000L
    const val TIMER_START_AUTO_SILENCE_MS = 18_000L
    private const val DEDUP_WINDOW_MS = 4_000L

    // Single finite pulse (550ms on, 250ms off, 550ms on = 1350ms total) with repeat = -1.
    // Never uses hardware repeat = 0 so vibration cannot leak into an uncancelled infinite loop.
    private val VIBRATION_PULSE_TIMINGS = longArrayOf(0L, 550L, 250L, 550L)
    private val VIBRATION_PULSE_AMPLITUDES = intArrayOf(0, 255, 0, 255)
    private const val VIBRATION_PULSE_INTERVAL_MS = 1_850L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Any()

    private val _ringingState = MutableStateFlow<RingingAlertState?>(null)
    val ringingState: StateFlow<RingingAlertState?> = _ringingState.asStateFlow()

    private val _hardwareButtonDismissEnabled = MutableStateFlow(true)
    val hardwareButtonDismissEnabled: StateFlow<Boolean> = _hardwareButtonDismissEnabled.asStateFlow()

    private val _persistentScreenAlertEnabled = MutableStateFlow(true)
    val persistentScreenAlertEnabled: StateFlow<Boolean> = _persistentScreenAlertEnabled.asStateFlow()

    @Volatile
    private var prefsInitialized = false

    private var currentSessionToken: Long = 0L
    private var appContextRef: Context? = null
    private var lastNotificationId: Int? = null

    private var mediaPlayer: MediaPlayer? = null
    private var fallbackRingtone: Ringtone? = null
    private var activeAudioTrack: AudioTrack? = null
    private var synthAudioJob: Job? = null
    private var previewSynthJob: Job? = null
    private var previewAudioTrack: AudioTrack? = null
    private var previewRingtone: Ringtone? = null
    private var previewRingtoneJob: Job? = null
    private var currentAudioRole: AlertAudioRole = AlertAudioRole.AUTO_ALARM
    private var toneLoopJob: Job? = null
    private var vibrationLoopJob: Job? = null
    private var autoStopJob: Job? = null
    private var activeVibrator: Vibrator? = null
    private var activeVibratorManager: VibratorManager? = null
    private var activeAudioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var lastAlertId: String? = null
    private var lastAlertStartedAtMillis: Long = 0L

    fun initPreferences(context: Context) {
        val appContext = context.applicationContext
        AudioSynthPreferences.init(appContext)
        AlertTonePreferences.init(appContext)
        if (prefsInitialized) return
        synchronized(lock) {
            appContextRef = appContext
            if (!prefsInitialized) {
                val prefs = appContext.getSharedPreferences(PREFS_ALERT_BEHAVIOR, Context.MODE_PRIVATE)
                _hardwareButtonDismissEnabled.value =
                    prefs.getBoolean(KEY_HARDWARE_BUTTON_DISMISS, true)
                _persistentScreenAlertEnabled.value =
                    prefs.getBoolean(KEY_PERSISTENT_SCREEN_ALERT, true)
                prefsInitialized = true
            }
        }
    }

    fun isHardwareButtonDismissEnabled(context: Context): Boolean {
        initPreferences(context)
        return _hardwareButtonDismissEnabled.value
    }

    fun isPersistentScreenAlertEnabled(context: Context): Boolean {
        initPreferences(context)
        return _persistentScreenAlertEnabled.value
    }

    fun setHardwareButtonDismissEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        initPreferences(appContext)
        appContext.getSharedPreferences(PREFS_ALERT_BEHAVIOR, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HARDWARE_BUTTON_DISMISS, enabled)
            .apply()
        _hardwareButtonDismissEnabled.value = enabled
    }

    fun setPersistentScreenAlertEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        initPreferences(appContext)
        appContext.getSharedPreferences(PREFS_ALERT_BEHAVIOR, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PERSISTENT_SCREEN_ALERT, enabled)
            .apply()
        _persistentScreenAlertEnabled.value = enabled
    }

    /**
     * Starts ringing + vibrating for an alert and returns the unique session token,
     * or -1L if this alert was suppressed as a duplicate within [DEDUP_WINDOW_MS].
     */
    fun startRinging(
        context: Context,
        alertId: String,
        label: String,
        isTimer: Boolean,
        notificationId: Int,
        autoSilenceMs: Long = DEFAULT_AUTO_SILENCE_MS,
        notificationTitle: String = "",
        notificationBody: String = ""
    ): Long {
        val appContext = context.applicationContext
        initPreferences(appContext)
        val now = System.currentTimeMillis()
        val effectiveSilenceMs = autoSilenceMs.coerceIn(5_000L, 120_000L)

        synchronized(lock) {
            appContextRef = appContext
            // Deduplicate if both AlarmManager broadcast and in-app ticker fire for the same event
            if (lastAlertId == alertId && (now - lastAlertStartedAtMillis) < DEDUP_WINDOW_MS) {
                return -1L
            }
            val token = ++currentSessionToken
            stopHardwareLocked(cancelNotification = false, context = appContext)
            lastAlertId = alertId
            lastAlertStartedAtMillis = now
            lastNotificationId = notificationId

            _ringingState.value = RingingAlertState(
                alertId = alertId,
                label = label,
                isTimer = isTimer,
                notificationId = notificationId,
                startedAtMillis = now,
                isAudioRinging = true,
                notificationTitle = notificationTitle,
                notificationBody = notificationBody.ifBlank { label }
            )

            val audioRole = AlertToneConfig.resolveAudioRole(
                alertId = alertId,
                label = label,
                isTimer = isTimer,
                notificationTitle = notificationTitle,
                notificationBody = notificationBody
            )
            currentAudioRole = audioRole

            acquireWakeLockLocked(appContext, effectiveSilenceMs + 5_000L)
            val (audioAttributes, streamType) = resolveEffectiveAudioConfig(appContext)
            requestAlarmAudioFocusLocked(appContext, audioAttributes, streamType)
            startAlarmAudioLocked(appContext, audioAttributes, streamType, token, audioRole)
            startAlarmVibrationLoopLocked(appContext, audioAttributes, token)

            autoStopJob = scope.launch {
                delay(effectiveSilenceMs)
                handleAutoSilenceTimeout(appContext, token)
            }
            return token
        }
    }

    private fun handleAutoSilenceTimeout(context: Context, sessionToken: Long) {
        if (sessionToken <= 0L) return
        val keepPinned = isPersistentScreenAlertEnabled(context)
        if (!keepPinned) {
            stopIfSessionMatches(
                context = context,
                sessionToken = sessionToken,
                cancelNotification = false,
                stopService = true
            )
            return
        }

        val pinnedState: RingingAlertState? = synchronized(lock) {
            if (sessionToken != currentSessionToken) return
            val current = _ringingState.value ?: return
            currentSessionToken++
            stopHardwareLocked(cancelNotification = false, context = context)
            val updated = current.copy(isAudioRinging = false)
            _ringingState.value = updated
            updated
        }

        if (pinnedState != null) {
            TimerRingService.stop(context)
            ChronoAlarmReceiver.postPinnedPersistentAlertNotification(
                context = context,
                state = pinnedState
            )
        }
    }

    /**
     * Called by [TimerRingService] immediately after calling startForeground().
     * Returns true if [sessionToken] is still the active ringing session, or false if the user
     * has already stopped/dismissed it (in which case the caller MUST stop itself immediately
     * without reviving audio or vibration).
     */
    fun ensureRingingFromForeground(
        context: Context,
        alertId: String,
        sessionToken: Long
    ): Boolean {
        val appContext = context.applicationContext
        synchronized(lock) {
            appContextRef = appContext
            val current = _ringingState.value
            if (sessionToken <= 0L ||
                sessionToken != currentSessionToken ||
                current == null ||
                !current.isAudioRinging ||
                current.alertId != alertId
            ) {
                return false
            }

            val (audioAttributes, streamType) = resolveEffectiveAudioConfig(context)
            val audioActive = try {
                mediaPlayer?.isPlaying == true ||
                    fallbackRingtone?.isPlaying == true ||
                    synthAudioJob?.isActive == true ||
                    toneLoopJob?.isActive == true
            } catch (_: Exception) {
                false
            }
            val shouldStayMuted = currentAudioRole == AlertAudioRole.STRETCH_BREAK &&
                AlertTonePreferences.config.value.isStretchBreakMuted()
            if (!audioActive && !shouldStayMuted) {
                requestAlarmAudioFocusLocked(context, audioAttributes, streamType)
                startAlarmAudioLocked(context, audioAttributes, streamType, sessionToken, currentAudioRole)
            }
            // Re-assert vibration from the live foreground Service context after cleanly cancelling
            // any previous vibration loop/handle so two vibrators can never run concurrently.
            startAlarmVibrationLoopLocked(context, audioAttributes, sessionToken)
            return true
        }
    }

    fun stopRinging(
        context: Context? = null,
        cancelNotification: Boolean = true,
        stopService: Boolean = true
    ) {
        val resolvedContext = context?.applicationContext ?: synchronized(lock) { appContextRef }
        synchronized(lock) {
            if (resolvedContext != null) {
                appContextRef = resolvedContext
            }
            // Advance session token FIRST so any queued foreground promotion or coroutine pulse aborts
            currentSessionToken++
            stopHardwareLocked(cancelNotification = cancelNotification, context = resolvedContext)
            _ringingState.value = null
            if (cancelNotification) {
                lastNotificationId = null
            }
        }
        if (stopService && resolvedContext != null) {
            TimerRingService.stop(resolvedContext)
        }
    }

    fun stopIfSessionMatches(
        context: Context? = null,
        sessionToken: Long,
        cancelNotification: Boolean = true,
        stopService: Boolean = true
    ) {
        if (sessionToken <= 0L) return
        val shouldStop = synchronized(lock) { sessionToken == currentSessionToken }
        if (shouldStop) {
            stopRinging(
                context = context,
                cancelNotification = cancelNotification,
                stopService = stopService
            )
        }
    }

    fun stopIfAlertMatches(context: Context? = null, alertId: String) {
        if (_ringingState.value?.alertId == alertId) {
            stopRinging(context = context, cancelNotification = true, stopService = true)
        }
    }

    private fun isSessionActive(token: Long): Boolean = synchronized(lock) {
        token == currentSessionToken && _ringingState.value?.isAudioRinging == true
    }

    private fun stopHardwareLocked(cancelNotification: Boolean, context: Context?) {
        autoStopJob?.cancel()
        autoStopJob = null

        toneLoopJob?.cancel()
        toneLoopJob = null

        synthAudioJob?.cancel()
        synthAudioJob = null

        stopPreviewLocked()

        try {
            activeAudioTrack?.apply {
                if (playState == AudioTrack.PLAYSTATE_PLAYING) {
                    pause()
                    flush()
                    stop()
                }
                release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping synth AudioTrack", e)
        } finally {
            activeAudioTrack = null
        }

        vibrationLoopJob?.cancel()
        vibrationLoopJob = null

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

        cancelAllVibratorsLocked(context)
        abandonAudioFocusLocked()
        releaseWakeLockLocked()

        if (cancelNotification && context != null) {
            val idsToCancel = buildSet {
                _ringingState.value?.notificationId?.let { add(it) }
                lastNotificationId?.let { add(it) }
            }
            for (id in idsToCancel) {
                try {
                    NotificationManagerCompat.from(context).cancel(id)
                } catch (_: Exception) {
                    // Ignore
                }
            }
        }
    }

    private fun cancelAllVibratorsLocked(context: Context?) {
        try {
            activeVibrator?.cancel()
        } catch (e: Exception) {
            Log.w(TAG, "Error cancelling active vibrator", e)
        } finally {
            activeVibrator = null
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                activeVibratorManager?.cancel()
                activeVibratorManager?.defaultVibrator?.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "Error cancelling active VibratorManager", e)
            } finally {
                activeVibratorManager = null
            }
        }

        // Always perform a fresh system service lookup too so vibration is halted even if
        // activeVibrator was already cleared or started from a different Context wrapper.
        val lookupContext = context ?: appContextRef ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = lookupContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.cancel()
                manager?.defaultVibrator?.cancel()
            } else {
                @Suppress("DEPRECATION")
                val vibrator = lookupContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.cancel()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error cancelling system vibrator", e)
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

    private fun resolveCandidateAlarmUris(
        context: Context,
        audioRole: AlertAudioRole = AlertAudioRole.AUTO_ALARM
    ): List<Uri> {
        val toneConfig = AlertTonePreferences.config.value
        return buildList {
            fun addIfValid(uri: Uri?) {
                if (uri != null && uri != Uri.EMPTY && uri !in this) add(uri)
            }
            fun addParsedUri(raw: String) {
                if (raw.isNotBlank()) {
                    runCatching { addIfValid(Uri.parse(raw)) }
                }
            }
            when (audioRole) {
                AlertAudioRole.STRETCH_BREAK -> {
                    if (toneConfig.stretchBreakTone == StretchBreakTonePreset.DEVICE_NOTIFICATION) {
                        addParsedUri(toneConfig.stretchBreakCustomUri)
                    }
                    runCatching { addIfValid(RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_NOTIFICATION)) }
                    runCatching { addIfValid(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)) }
                    runCatching { addIfValid(RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)) }
                }
                AlertAudioRole.AUTO_ALARM, AlertAudioRole.TIMER -> {
                    if (toneConfig.autoAlarmTone == AutoAlarmTonePreset.DEVICE_RINGTONE) {
                        addParsedUri(toneConfig.autoAlarmCustomUri)
                    }
                    runCatching { addIfValid(RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)) }
                    runCatching { addIfValid(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)) }
                    runCatching { addIfValid(RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE)) }
                    runCatching { addIfValid(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)) }
                    runCatching { addIfValid(RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_NOTIFICATION)) }
                    runCatching { addIfValid(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)) }
                }
            }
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
        streamType: Int,
        sessionToken: Long,
        audioRole: AlertAudioRole = AlertAudioRole.AUTO_ALARM
    ) {
        val synthConfig = AudioSynthPreferences.config.value
        val toneConfig = AlertTonePreferences.config.value

        when (audioRole) {
            AlertAudioRole.STRETCH_BREAK -> {
                if (toneConfig.isStretchBreakMuted()) {
                    return
                }
                val stretchSynth = toneConfig.resolveStretchBreakSynthConfig(synthConfig)
                if (stretchSynth != null) {
                    val started = startCustomSynthAudioLocked(
                        attributes = attributes,
                        sessionToken = sessionToken,
                        config = stretchSynth,
                        useLiveSynthStudioConfig = false
                    )
                    if (started) return
                }
            }
            AlertAudioRole.AUTO_ALARM -> {
                val alarmSynth = toneConfig.resolveAutoAlarmSynthConfig(synthConfig)
                if (alarmSynth != null) {
                    val followLiveStudio = toneConfig.autoAlarmTone == AutoAlarmTonePreset.CUSTOM_SYNTH ||
                        toneConfig.autoAlarmTone == AutoAlarmTonePreset.SYSTEM_DEFAULT
                    val started = startCustomSynthAudioLocked(
                        attributes = attributes,
                        sessionToken = sessionToken,
                        config = alarmSynth,
                        useLiveSynthStudioConfig = followLiveStudio
                    )
                    if (started) return
                }
            }
            AlertAudioRole.TIMER -> {
                if (synthConfig.useCustomSynthAudio) {
                    val started = startCustomSynthAudioLocked(
                        attributes = attributes,
                        sessionToken = sessionToken,
                        config = synthConfig,
                        useLiveSynthStudioConfig = true
                    )
                    if (started) return
                }
            }
        }

        val uris = resolveCandidateAlarmUris(context, audioRole)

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
                            if (mediaPlayer === mp && currentSessionToken == sessionToken) {
                                mediaPlayer = null
                                startToneGeneratorLocked(streamType, sessionToken)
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
        startToneGeneratorLocked(streamType, sessionToken)
    }

    private fun buildPcmAudioTrack(attributes: AudioAttributes): AudioTrack? {
        val sampleRate = AudioSynthPcmGenerator.SAMPLE_RATE_HZ
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        return try {
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to construct AudioTrack for custom synth", e)
            null
        }
    }

    private fun startCustomSynthAudioLocked(
        attributes: AudioAttributes,
        sessionToken: Long,
        config: CustomSynthAlertConfig,
        useLiveSynthStudioConfig: Boolean = true
    ): Boolean {
        val track = buildPcmAudioTrack(attributes) ?: return false
        activeAudioTrack = track
        synthAudioJob?.cancel()
        synthAudioJob = scope.launch(Dispatchers.Default) {
            try {
                track.play()
                var cycle = 0
                while (isActive && isSessionActive(sessionToken)) {
                    val liveConfig = if (useLiveSynthStudioConfig) {
                        AudioSynthPreferences.config.value
                    } else {
                        config
                    }
                    val phrase = AudioSynthPcmGenerator.generatePhraseSamples(liveConfig, cycleIndex = cycle)
                    var offset = 0
                    val chunkSize = 2048
                    while (offset < phrase.size && isActive && isSessionActive(sessionToken)) {
                        val len = (phrase.size - offset).coerceAtMost(chunkSize)
                        val written = track.write(phrase, offset, len)
                        if (written < 0) break
                        offset += len
                    }
                    cycle++
                }
            } catch (e: Exception) {
                Log.w(TAG, "Custom synth playback interrupted", e)
            } finally {
                try {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                        track.flush()
                        track.stop()
                    }
                    track.release()
                } catch (_: Exception) {
                    // Ignore
                }
                synchronized(lock) {
                    if (activeAudioTrack === track) {
                        activeAudioTrack = null
                    }
                }
            }
        }
        return true
    }

    private fun stopPreviewLocked() {
        previewSynthJob?.cancel()
        previewSynthJob = null
        previewRingtoneJob?.cancel()
        previewRingtoneJob = null
        try {
            previewRingtone?.stop()
        } catch (_: Exception) {
            // Ignore
        } finally {
            previewRingtone = null
        }
        try {
            previewAudioTrack?.apply {
                if (playState == AudioTrack.PLAYSTATE_PLAYING) {
                    pause()
                    flush()
                    stop()
                }
                release()
            }
        } catch (_: Exception) {
            // Ignore
        } finally {
            previewAudioTrack = null
        }
    }

    fun stopTonePreview() {
        synchronized(lock) {
            stopPreviewLocked()
        }
    }

    /**
     * Auditions the currently selected Auto Alarm tone (built-in synth preset, Synth Studio profile,
     * custom device ringtone URI, or default system alarm tone).
     */
    fun previewAutoAlarmTone(context: Context, toneConfig: AlertToneConfig) {
        val appContext = context.applicationContext
        initPreferences(appContext)
        val baseSynth = AudioSynthPreferences.config.value
        val synthConfig = toneConfig.resolveAutoAlarmSynthConfig(baseSynth)
        if (synthConfig != null) {
            previewSynthSound(appContext, synthConfig)
            return
        }
        val customUri = if (toneConfig.autoAlarmTone == AutoAlarmTonePreset.DEVICE_RINGTONE) {
            toneConfig.autoAlarmCustomUri
        } else {
            ""
        }
        previewSystemOrCustomRingtone(
            context = appContext,
            uriString = customUri,
            fallbackRingtoneType = RingtoneManager.TYPE_ALARM,
            durationMs = 2_600L
        )
    }

    /**
     * Auditions the currently selected Stretch Break notification tone (gentle synth chime,
     * custom device notification sound, default notification tone, or gentle vibration when muted).
     */
    fun previewStretchBreakTone(context: Context, toneConfig: AlertToneConfig) {
        val appContext = context.applicationContext
        initPreferences(appContext)
        if (toneConfig.isStretchBreakMuted()) {
            stopTonePreview()
            ChronoAlarmReceiver.triggerGentleVibration(appContext)
            return
        }
        val synthConfig = toneConfig.resolveStretchBreakSynthConfig(AudioSynthPreferences.config.value)
        if (synthConfig != null) {
            previewSynthSound(appContext, synthConfig)
            return
        }
        val customUri = if (toneConfig.stretchBreakTone == StretchBreakTonePreset.DEVICE_NOTIFICATION) {
            toneConfig.stretchBreakCustomUri
        } else {
            ""
        }
        previewSystemOrCustomRingtone(
            context = appContext,
            uriString = customUri,
            fallbackRingtoneType = RingtoneManager.TYPE_NOTIFICATION,
            durationMs = 2_000L
        )
    }

    private fun previewSystemOrCustomRingtone(
        context: Context,
        uriString: String,
        fallbackRingtoneType: Int,
        durationMs: Long
    ) {
        synchronized(lock) {
            stopPreviewLocked()
            val candidateUris = buildList {
                if (uriString.isNotBlank()) {
                    runCatching { Uri.parse(uriString) }.getOrNull()?.let { add(it) }
                }
                runCatching { RingtoneManager.getActualDefaultRingtoneUri(context, fallbackRingtoneType) }
                    .getOrNull()?.let { if (it !in this) add(it) }
                runCatching { RingtoneManager.getDefaultUri(fallbackRingtoneType) }
                    .getOrNull()?.let { if (it !in this) add(it) }
            }
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            for (uri in candidateUris) {
                try {
                    val ringtone = RingtoneManager.getRingtone(context, uri)
                    if (ringtone != null) {
                        ringtone.audioAttributes = attrs
                        ringtone.play()
                        previewRingtone = ringtone
                        previewRingtoneJob = scope.launch {
                            delay(durationMs)
                            synchronized(lock) {
                                if (previewRingtone === ringtone) {
                                    try {
                                        ringtone.stop()
                                    } catch (_: Exception) {
                                    }
                                    previewRingtone = null
                                }
                            }
                        }
                        return
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Preview ringtone failed for $uri", e)
                }
            }
        }
    }

    /**
     * Plays a single short synthesized PCM phrase so the user can audition waveform, pitch,
     * melody mode, tempo, and volume directly in the Synthesizer Studio.
     */
    fun previewSynthSound(context: Context, config: CustomSynthAlertConfig) {
        val appContext = context.applicationContext
        initPreferences(appContext)
        synchronized(lock) {
            stopPreviewLocked()
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val track = buildPcmAudioTrack(attrs) ?: return
            previewAudioTrack = track
            previewSynthJob = scope.launch(Dispatchers.Default) {
                try {
                    val samples = AudioSynthPcmGenerator.generatePhraseSamples(config, cycleIndex = 1)
                    track.play()
                    var offset = 0
                    val chunk = 2048
                    while (offset < samples.size && isActive) {
                        val len = (samples.size - offset).coerceAtMost(chunk)
                        val written = track.write(samples, offset, len)
                        if (written < 0) break
                        offset += len
                    }
                    delay(180L)
                } catch (e: Exception) {
                    Log.w(TAG, "Synth preview error", e)
                } finally {
                    try {
                        if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                            track.pause()
                            track.flush()
                            track.stop()
                        }
                        track.release()
                    } catch (_: Exception) {
                        // Ignore
                    }
                    synchronized(lock) {
                        if (previewAudioTrack === track) {
                            previewAudioTrack = null
                        }
                    }
                }
            }
        }
    }

    /**
     * Fires one finite tactile preview pulse of the chosen haptic vibration pattern.
     */
    fun previewHapticPattern(context: Context, config: CustomSynthAlertConfig) {
        val appContext = context.applicationContext
        initPreferences(appContext)
        if (!config.hapticEnabled) return
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        if (!vibrator.hasVibrator()) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        try {
            vibrator.cancel()
        } catch (_: Exception) {
        }
        triggerFiniteVibrationPulse(
            vibrator = vibrator,
            alarmAttributes = attrs,
            timings = config.hapticPattern.timingsMs,
            amplitudes = AudioSynthPcmGenerator.buildScaledAmplitudes(
                config.hapticPattern,
                config.hapticIntensityPercent
            )
        )
    }

    private fun startToneGeneratorLocked(streamType: Int, sessionToken: Long) {
        toneLoopJob?.cancel()
        toneLoopJob = scope.launch(Dispatchers.Default) {
            var toneGenerator: ToneGenerator? = null
            try {
                toneGenerator = ToneGenerator(streamType, 100)
                while (isActive && isSessionActive(sessionToken)) {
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

    private fun startAlarmVibrationLoopLocked(
        context: Context,
        alarmAttributes: AudioAttributes,
        sessionToken: Long
    ) {
        vibrationLoopJob?.cancel()
        vibrationLoopJob = null
        cancelAllVibratorsLocked(context)

        val initialConfig = AudioSynthPreferences.config.value
        if (!initialConfig.hapticEnabled) return

        val vibratorManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        } else {
            null
        }
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            vibratorManager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return

        if (!vibrator.hasVibrator()) return
        activeVibratorManager = vibratorManager
        activeVibrator = vibrator

        vibrationLoopJob = scope.launch(Dispatchers.Default) {
            try {
                while (isActive) {
                    val liveConfig = AudioSynthPreferences.config.value
                    if (!liveConfig.hapticEnabled) break
                    val pattern = liveConfig.hapticPattern
                    val amplitudes = AudioSynthPcmGenerator.buildScaledAmplitudes(
                        pattern = pattern,
                        intensityPercent = liveConfig.hapticIntensityPercent
                    )
                    val fired = synchronized(lock) {
                        if (sessionToken == currentSessionToken && _ringingState.value != null) {
                            triggerFiniteVibrationPulse(
                                vibrator = vibrator,
                                alarmAttributes = alarmAttributes,
                                timings = pattern.timingsMs,
                                amplitudes = amplitudes
                            )
                            true
                        } else {
                            false
                        }
                    }
                    if (!fired) break
                    delay(pattern.loopIntervalMs.coerceAtLeast(800L))
                }
            } catch (e: Exception) {
                Log.w(TAG, "Alarm vibration loop error", e)
            } finally {
                if (!isSessionActive(sessionToken)) {
                    try {
                        vibrator.cancel()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            vibratorManager?.cancel()
                        }
                    } catch (_: Exception) {
                        // Ignore
                    }
                }
            }
        }
    }

    private fun triggerFiniteVibrationPulse(
        vibrator: Vibrator,
        alarmAttributes: AudioAttributes,
        timings: LongArray = VIBRATION_PULSE_TIMINGS,
        amplitudes: IntArray = VIBRATION_PULSE_AMPLITUDES
    ) {
        try {
            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (vibrator.hasAmplitudeControl() && amplitudes.size == timings.size) {
                    VibrationEffect.createWaveform(
                        timings,
                        amplitudes,
                        -1
                    )
                } else {
                    VibrationEffect.createWaveform(timings, -1)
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
                    vibrator.vibrate(timings, -1, alarmAttributes)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Single alarm vibration pulse failed", e)
        }
    }
}
