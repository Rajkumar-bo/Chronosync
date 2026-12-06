package com.example.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Short-lived Foreground Service (foregroundServiceType="mediaPlayback") that keeps the CPU awake
 * and places the process in foreground state while a timer start/finish or alarm alert is ringing
 * and vibrating. Uses a monotonic session token so a delayed onStartCommand can never restart
 * ringing or vibration after the user has already tapped Stop or clicked the notification.
 */
class TimerRingService : Service() {

    private var activeSessionToken: Long = -1L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                activeSessionToken = -1L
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
                    ongoing = true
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
                        titleOverride = notificationTitle
                    )
                }

                val stillActive = TimerAlertController.ensureRingingFromForeground(
                    context = this,
                    alertId = alertId,
                    sessionToken = sessionToken
                )
                if (!stillActive) {
                    stopForegroundCompat()
                    try {
                        NotificationManagerCompat.from(this).cancel(notificationId)
                    } catch (_: Exception) {
                        // Ignore
                    }
                    stopSelf(startId)
                    return START_NOT_STICKY
                }

                activeSessionToken = sessionToken
                return START_NOT_STICKY
            }

            else -> {
                stopForegroundCompat()
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        stopForegroundCompat()
        TimerAlertController.stopIfSessionMatches(
            context = this,
            sessionToken = activeSessionToken,
            cancelNotification = false,
            stopService = false
        )
        activeSessionToken = -1L
        super.onDestroy()
    }

    private fun stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Exception) {
            // Ignore
        }
    }

    companion object {
        private const val TAG = "TimerRingService"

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
                autoSilenceMs = autoSilenceMs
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
                    titleOverride = notificationTitle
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
