package com.example.alarm

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class ChronoAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_EARLY_ALERT -> {
                val scheduleId = intent.getStringExtra(EXTRA_ALARM_ID) ?: "early_default"
                val label = intent.getStringExtra(EXTRA_LABEL) ?: "Scheduled Event"
                val eventTimeText = intent.getStringExtra(EXTRA_EVENT_TIME) ?: ""
                val isSnoozed = intent.getBooleanExtra(EXTRA_IS_SNOOZED, false)
                postEarlyAlertNotification(
                    context = context,
                    scheduleId = scheduleId,
                    label = label,
                    eventTimeText = eventTimeText,
                    isSnoozed = isSnoozed
                )
                triggerGentleVibration(context)
            }

            ACTION_SNOOZE_EARLY_ALERT -> {
                val scheduleId = intent.getStringExtra(EXTRA_ALARM_ID) ?: "early_default"
                val label = intent.getStringExtra(EXTRA_LABEL) ?: "Scheduled Event"
                val eventTimeText = intent.getStringExtra(EXTRA_EVENT_TIME) ?: ""
                val notificationId = intent.getIntExtra(
                    EXTRA_NOTIFICATION_ID,
                    earlyAlertNotificationId(scheduleId)
                )
                NotificationManagerCompat.from(context).cancel(notificationId)
                AlarmScheduler(context.applicationContext).scheduleSnoozedEarlyAlert(
                    scheduleId = scheduleId,
                    label = label,
                    eventTimeText = eventTimeText,
                    snoozeMinutes = DEFAULT_SNOOZE_MINUTES
                )
            }

            ACTION_DISMISS_EARLY_ALERT -> {
                val scheduleId = intent.getStringExtra(EXTRA_ALARM_ID) ?: "early_default"
                val notificationId = intent.getIntExtra(
                    EXTRA_NOTIFICATION_ID,
                    earlyAlertNotificationId(scheduleId)
                )
                NotificationManagerCompat.from(context).cancel(notificationId)
            }

            else -> {
                val label = intent.getStringExtra(EXTRA_LABEL) ?: "Scheduled Alarm"
                val alarmId = intent.getStringExtra(EXTRA_ALARM_ID) ?: "default"
                val isTimer = intent.getBooleanExtra(EXTRA_IS_TIMER, false)
                postAlertNotification(context, alarmId.hashCode(), label, isTimer)
                triggerShortVibration(context)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "chronosync_alerts"
        const val CHANNEL_EARLY_ALERT_ID = "chronosync_early_alerts"

        const val ACTION_EARLY_ALERT = "com.example.alarm.ACTION_EARLY_ALERT"
        const val ACTION_SNOOZE_EARLY_ALERT = "com.example.alarm.ACTION_SNOOZE_EARLY_ALERT"
        const val ACTION_DISMISS_EARLY_ALERT = "com.example.alarm.ACTION_DISMISS_EARLY_ALERT"

        const val EXTRA_LABEL = "extra_alarm_label"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_IS_TIMER = "extra_is_timer"
        const val EXTRA_EVENT_TIME = "extra_event_time"
        const val EXTRA_IS_SNOOZED = "extra_is_snoozed"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

        const val DEFAULT_SNOOZE_MINUTES = 5

        fun earlyAlertNotificationId(scheduleId: String): Int =
            ("early_alert_$scheduleId").hashCode()

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "ChronoSync Alarms & Timers",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Alerts for scheduled alarms and completed multi-timers"
                        enableVibration(true)
                        setSound(
                            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                            null
                        )
                    }
                    manager.createNotificationChannel(channel)
                }

                if (manager.getNotificationChannel(CHANNEL_EARLY_ALERT_ID) == null) {
                    val earlyChannel = NotificationChannel(
                        CHANNEL_EARLY_ALERT_ID,
                        "Gentle Early Alerts (10m before)",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Gentle 10-minute heads-up notifications before scheduled events with Snooze and Dismiss actions"
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0L, 140L, 110L, 140L)
                        setSound(
                            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                            null
                        )
                    }
                    manager.createNotificationChannel(earlyChannel)
                }
            }
        }

        fun postEarlyAlertNotification(
            context: Context,
            scheduleId: String,
            label: String,
            eventTimeText: String,
            isSnoozed: Boolean = false
        ) {
            ensureChannel(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }

            val notificationId = earlyAlertNotificationId(scheduleId)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // Interactive Snooze action button (snoozes 5 minutes directly from notification)
            val snoozeIntent = Intent(context, ChronoAlarmReceiver::class.java).apply {
                action = ACTION_SNOOZE_EARLY_ALERT
                putExtra(EXTRA_ALARM_ID, scheduleId)
                putExtra(EXTRA_LABEL, label)
                putExtra(EXTRA_EVENT_TIME, eventTimeText)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            val snoozePendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId + 101,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // Interactive Dismiss action button (dismisses directly from notification)
            val dismissIntent = Intent(context, ChronoAlarmReceiver::class.java).apply {
                action = ACTION_DISMISS_EARLY_ALERT
                putExtra(EXTRA_ALARM_ID, scheduleId)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            val dismissPendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId + 202,
                dismissIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val title = if (isSnoozed) {
                "Gentle Reminder • Starting Soon"
            } else {
                "Upcoming in 10 min"
            }
            val body = if (eventTimeText.isNotBlank()) {
                "$label starts at $eventTimeText"
            } else {
                label
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_EARLY_ALERT_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setAutoCancel(true)
                .setOnlyAlertOnce(false)
                .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
                .setVibrate(longArrayOf(0L, 140L, 110L, 140L))
                .setContentIntent(openPendingIntent)
                .addAction(
                    android.R.drawable.ic_lock_idle_alarm,
                    "Snooze (${DEFAULT_SNOOZE_MINUTES}m)",
                    snoozePendingIntent
                )
                .addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Dismiss",
                    dismissPendingIntent
                )

            try {
                NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            } catch (_: SecurityException) {
                // Gracefully skip if notification permission revoked
            }
        }

        fun postAlertNotification(
            context: Context,
            notificationId: Int,
            label: String,
            isTimer: Boolean
        ) {
            ensureChannel(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val title = if (isTimer) "Timer Finished" else "ChronoSync Alarm"
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(label)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(if (isTimer) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(pendingIntent)

            try {
                NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            } catch (_: SecurityException) {
                // Gracefully skip if notification permission revoked
            }
        }

        fun triggerGentleVibration(context: Context) {
            try {
                val pattern = longArrayOf(0L, 140L, 110L, 140L)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    manager?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator?.vibrate(pattern, -1)
                    }
                }
            } catch (_: Exception) {
                // Ignore on devices without vibrator hardware
            }
        }

        fun triggerShortVibration(context: Context) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    manager?.defaultVibrator?.vibrate(
                        VibrationEffect.createOneShot(450L, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator?.vibrate(
                            VibrationEffect.createOneShot(450L, VibrationEffect.DEFAULT_AMPLITUDE)
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator?.vibrate(450L)
                    }
                }
            } catch (_: Exception) {
                // Ignore on devices without vibrator hardware
            }
        }
    }
}
