package com.example.alarm

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Short-lived Foreground Service (foregroundServiceType="mediaPlayback") that keeps the CPU awake
 * and places the process in foreground state while a timer start/finish or alarm alert is ringing
 * and vibrating.
 *
 * Also attaches a MediaSession + guarded volume-change receiver while ringing so hardware
 * Volume Down / Up clicks immediately stop ringing and cancel the alert even in background
 * or while the screen is off.
 */
class TimerRingService : Service() {

    private var activeSessionToken: Long = -1L
    private var mediaSession: MediaSession? = null
    private var volumeChangeReceiver: BroadcastReceiver? = null
    private var listenerStartedElapsedMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        TimerAlertController.initPreferences(this)
        when (intent?.action) {
            ACTION_STOP -> {
                activeSessionToken = -1L
                stopHardwareVolumeListeners()
                TimerAlertController.stopRinging(context = this, cancelNotification = true, stopService = false)
                stopForegroundCompat()
                stopSelf(startId)
                return START_NOT_STICKY
            }

            ACTION_START_RINGING -> {
                val alertId = intent.getStringExtra(EXTRA_ALERT_ID) ?: "alert_default"
                val label = intent.getStringExtra(EXTRA_LABEL) ?: "Timer"
                val notificationTitle = intent.getStringExtra(EXTRA_NOTIFICATION_TITLE) ?: "Timer Alert"
                val notificationBody = intent.getStringExtra(EXTRA_NOTIFICATION_BODY) ?: label
                val isTimer = intent.getBooleanExtra(EXTRA_IS_TIMER, true)
                val notificationId = intent.getIntExtra(
                    EXTRA_NOTIFICATION_ID,
                    ChronoAlarmReceiver.timerNotificationId(alertId)
                )
                val sessionToken = intent.getLongExtra(EXTRA_SESSION_TOKEN, -1L)

                val notification = ChronoAlarmReceiver.buildAlertNotification(
                    context = this,
                    notificationId = notificationId,
                    title = notificationTitle,
                    body = notificationBody,
                    isTimer = isTimer,
                    ongoing = true,
                    alertId = alertId
                )
                // Always satisfy Android's startForeground() contract before checking whether
                // this session was already stopped, avoiding ForegroundServiceDidNotStartInTimeException.
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            notificationId,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                        )
                    } else {
                        startForeground(notificationId, notification)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "startForeground failed; falling back to direct notification", e)
                    ChronoAlarmReceiver.postAlertNotification(
                        context = this,
                        notificationId = notificationId,
                        label = notificationBody,
                        isTimer = isTimer,
                        titleOverride = notificationTitle,
                        alertId = alertId,
                        ongoing = TimerAlertController.isPersistentScreenAlertEnabled(this)
                    )
                }

                val stillActive = TimerAlertController.ensureRingingFromForeground(
                    context = this,
                    alertId = alertId,
                    sessionToken = sessionToken
                )
                if (!stillActive) {
                    stopHardwareVolumeListeners()
                    stopForegroundCompat()
                    if (TimerAlertController.ringingState.value == null) {
                        try {
                            NotificationManagerCompat.from(this).cancel(notificationId)
                        } catch (_: Exception) {
                            // Ignore
                        }
                    }
                    stopSelf(startId)
                    return START_NOT_STICKY
                }

                activeSessionToken = sessionToken
                if (TimerAlertController.isHardwareButtonDismissEnabled(this)) {
                    startHardwareVolumeListeners()
                } else {
                    stopHardwareVolumeListeners()
                }
                return START_NOT_STICKY
            }

            else -> {
                stopHardwareVolumeListeners()
                stopForegroundCompat()
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        stopHardwareVolumeListeners()
        stopForegroundCompat()
        if (TimerAlertController.ringingState.value?.isAudioRinging == true) {
            TimerAlertController.stopIfSessionMatches(
                context = this,
                sessionToken = activeSessionToken,
                cancelNotification = false,
                stopService = false
            )
        }
        activeSessionToken = -1L
        super.onDestroy()
    }

    private fun startHardwareVolumeListeners() {
        stopHardwareVolumeListeners()
        listenerStartedElapsedMs = SystemClock.elapsedRealtime()

        try {
            val session = MediaSession(this, "ChronoSyncAlertSession")
            val playbackState = PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_STOP or PlaybackState.ACTION_PAUSE)
                .setState(PlaybackState.STATE_PLAYING, 0L, 1f)
                .build()
            session.setPlaybackState(playbackState)
            session.setPlaybackToRemote(object : VolumeProvider(VOLUME_CONTROL_RELATIVE, 1, 1) {
                override fun onAdjustVolume(direction: Int) {
                    if (TimerAlertController.isHardwareButtonDismissEnabled(this@TimerRingService)) {
                        TimerAlertController.stopRinging(
                            context = this@TimerRingService,
                            cancelNotification = true,
                            stopService = true
                        )
                    }
                }
            })
            session.isActive = true
            mediaSession = session
        } catch (e: Exception) {
            Log.w(TAG, "Unable to attach MediaSession volume listener", e)
        }

        try {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.action != VOLUME_CHANGED_ACTION) return
                    if (!TimerAlertController.isHardwareButtonDismissEnabled(this@TimerRingService)) return
                    if ((SystemClock.elapsedRealtime() - listenerStartedElapsedMs) < 450L) return
                    val newVol = intent.getIntExtra(EXTRA_VOLUME_STREAM_VALUE, -1)
                    val prevVol = intent.getIntExtra(EXTRA_PREV_VOLUME_STREAM_VALUE, -1)
                    if (newVol >= 0 && prevVol >= 0 && newVol != prevVol) {
                        TimerAlertController.stopRinging(
                            context = this@TimerRingService,
                            cancelNotification = true,
                            stopService = true
                        )
                    }
                }
            }
            ContextCompat.registerReceiver(
                this,
                receiver,
                IntentFilter(VOLUME_CHANGED_ACTION),
                ContextCompat.RECEIVER_EXPORTED
            )
            volumeChangeReceiver = receiver
        } catch (e: Exception) {
            Log.w(TAG, "Unable to register volume change receiver", e)
        }
    }

    private fun stopHardwareVolumeListeners() {
        volumeChangeReceiver?.let { receiver ->
            try {
                unregisterReceiver(receiver)
            } catch (_: Exception) {
                // Ignore
            }
        }
        volumeChangeReceiver = null

        mediaSession?.let { session ->
            try {
                session.isActive = false
                session.release()
            } catch (_: Exception) {
                // Ignore
            }
        }
        mediaSession = null
    }

    private fun stopForegroundCompat() {
        val keepPinnedNotification = TimerAlertController.ringingState.value?.let { !it.isAudioRinging } == true
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(
                    if (keepPinnedNotification) STOP_FOREGROUND_DETACH else STOP_FOREGROUND_REMOVE
                )
            } else {
                @Suppress("DEPRECATION")
                stopForeground(!keepPinnedNotification)
            }
        } catch (_: Exception) {
            // Ignore
        }
    }

    companion object {
        private const val TAG = "TimerRingService"
        private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"
        private const val EXTRA_PREV_VOLUME_STREAM_VALUE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE"

        const val ACTION_START_RINGING = "com.example.alarm.ACTION_START_RINGING_SERVICE"
        const val ACTION_STOP = "com.example.alarm.ACTION_STOP_RINGING_SERVICE"

        const val EXTRA_ALERT_ID = "extra_service_alert_id"
        const val EXTRA_LABEL = "extra_service_label"
        const val EXTRA_NOTIFICATION_TITLE = "extra_service_notif_title"
        const val EXTRA_NOTIFICATION_BODY = "extra_service_notif_body"
        const val EXTRA_IS_TIMER = "extra_service_is_timer"
        const val EXTRA_NOTIFICATION_ID = "extra_service_notif_id"
        const val EXTRA_AUTO_SILENCE_MS = "extra_service_auto_silence_ms"
        const val EXTRA_SESSION_TOKEN = "extra_service_session_token"

        fun startAlert(
            context: Context,
            alertId: String,
            label: String,
            notificationTitle: String,
            notificationBody: String,
            isTimer: Boolean,
            notificationId: Int,
            autoSilenceMs: Long = TimerAlertController.DEFAULT_AUTO_SILENCE_MS
        ) {
            val appContext = context.applicationContext
            // Immediately acquire wake lock & begin audio/vibration so there is zero latency even before service onStartCommand runs
            val sessionToken = TimerAlertController.startRinging(
                context = appContext,
                alertId = alertId,
                label = label,
                isTimer = isTimer,
                notificationId = notificationId,
                autoSilenceMs = autoSilenceMs,
                notificationTitle = notificationTitle,
                notificationBody = notificationBody
            )
            if (sessionToken < 0L) {
                // Deduplicated alert — already ringing
                return
            }

            val serviceIntent = Intent(appContext, TimerRingService::class.java).apply {
                action = ACTION_START_RINGING
                putExtra(EXTRA_ALERT_ID, alertId)
                putExtra(EXTRA_LABEL, label)
                putExtra(EXTRA_NOTIFICATION_TITLE, notificationTitle)
                putExtra(EXTRA_NOTIFICATION_BODY, notificationBody)
                putExtra(EXTRA_IS_TIMER, isTimer)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                putExtra(EXTRA_AUTO_SILENCE_MS, autoSilenceMs)
                putExtra(EXTRA_SESSION_TOKEN, sessionToken)
            }
            try {
                ContextCompat.startForegroundService(appContext, serviceIntent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start TimerRingService in foreground; posting notification directly", e)
                ChronoAlarmReceiver.postAlertNotification(
                    context = appContext,
                    notificationId = notificationId,
                    label = notificationBody,
                    isTimer = isTimer,
                    titleOverride = notificationTitle,
                    alertId = alertId,
                    ongoing = TimerAlertController.isPersistentScreenAlertEnabled(appContext)
                )
            }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            try {
                appContext.stopService(Intent(appContext, TimerRingService::class.java))
            } catch (_: Exception) {
                // Ignore
            }
        }
    }
}
