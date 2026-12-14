package com.example.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R

class ChronoAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_STOP_RINGING -> {
                val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
                TimerAlertController.stopRinging(
                    context = context,
                    cancelNotification = true,
                    stopService = true
                )
                if (notificationId != 0) {
                    try {
                        NotificationManagerCompat.from(context).cancel(notificationId)
                    } catch (_: Exception) {
                        // Ignore
                    }
                }
            }

            ACTION_TIMER_STARTED -> {
                val timerId = intent.getStringExtra(EXTRA_ALARM_ID) ?: "timer_start_default"
                val label = intent.getStringExtra(EXTRA_LABEL) ?: "Scheduled Timer"
                val eventTimeText = intent.getStringExtra(EXTRA_EVENT_TIME).orEmpty()
                val tagId = intent.getStringExtra(EXTRA_TAG_ID).orEmpty()
                if (shouldSuppressTimerBroadcast(context, timerId, tagId)) {
                    return
                }
                val notificationId = timerNotificationId(timerId)
                val title = if (eventTimeText.isNotBlank()) {
                    "Timer Started • $eventTimeText"
                } else {
                    "Timer Started"
                }
                TimerRingService.startAlert(
                    context = context,
                    alertId = timerId,
                    label = label,
                    notificationTitle = title,
                    notificationBody = "$label started now",
                    isTimer = true,
                    notificationId = notificationId,
                    autoSilenceMs = TimerAlertController.TIMER_START_AUTO_SILENCE_MS
                )
            }

            ACTION_TIMER_FINISHED -> {
                val timerId = intent.getStringExtra(EXTRA_ALARM_ID) ?: "timer_default"
                val label = intent.getStringExtra(EXTRA_LABEL) ?: "Timer"
                val tagId = intent.getStringExtra(EXTRA_TAG_ID).orEmpty()
                if (shouldSuppressTimerBroadcast(context, timerId, tagId)) {
                    return
                }
                val notificationId = timerNotificationId(timerId)
                TimerRingService.startAlert(
                    context = context,
                    alertId = timerId,
                    label = label,
                    notificationTitle = "Timer Finished",
                    notificationBody = "$label time is up!",
                    isTimer = true,
                    notificationId = notificationId,
                    autoSilenceMs = TimerAlertController.DEFAULT_AUTO_SILENCE_MS
                )
            }

            ACTION_EARLY_ALERT -> {
                val scheduleId = intent.getStringExtra(EXTRA_ALARM_ID) ?: "early_default"
                val label = intent.getStringExtra(EXTRA_LABEL) ?: "Scheduled Event"
                val eventTimeText = intent.getStringExtra(EXTRA_EVENT_TIME) ?: ""
                val isSnoozed = intent.getBooleanExtra(EXTRA_IS_SNOOZED, false)
                val tagId = intent.getStringExtra(EXTRA_TAG_ID).orEmpty()
                if (!isSnoozed && shouldSuppressEarlyAlertBroadcast(context, scheduleId, tagId)) {
                    return
                }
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
                val tagId = intent.getStringExtra(EXTRA_TAG_ID).orEmpty()
                if (shouldSuppressForOtherTag(context, tagId)) {
                    return
                }
                val notificationId = if (isTimer) timerNotificationId(alarmId) else alarmId.hashCode()
                TimerRingService.startAlert(
                    context = context,
                    alertId = alarmId,
                    label = label,
                    notificationTitle = if (isTimer) "Timer Finished" else "ChronoSync Alarm",
                    notificationBody = label,
                    isTimer = isTimer,
                    notificationId = notificationId,
                    autoSilenceMs = TimerAlertController.DEFAULT_AUTO_SILENCE_MS
                )
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "chronosync_alerts_v2"
        const val CHANNEL_EARLY_ALERT_ID = "chronosync_early_alerts"
        const val CHANNEL_STRETCH_BREAK_ID = "chronosync_stretch_breaks_v1"
        const val CHANNEL_STATUS_ID = "chronosync_active_status_v1"
        const val CHANNEL_LIVE_TIMER_ID = "chronosync_live_timer_v2"

        const val NOTIFICATION_ID_ACTIVE_ALARM = 91001
        const val NOTIFICATION_ID_ACTIVE_TIMER = 91002

        const val COLOR_ALARM_ACCENT = 0xFFF59E0B.toInt()
        const val COLOR_TIMER_ACCENT = 0xFF06B6D4.toInt()

        const val ACTION_TIMER_STARTED = "com.example.alarm.ACTION_TIMER_STARTED"
        const val ACTION_TIMER_FINISHED = "com.example.alarm.ACTION_TIMER_FINISHED"
        const val ACTION_STOP_RINGING = "com.example.alarm.ACTION_STOP_RINGING"
        const val ACTION_EARLY_ALERT = "com.example.alarm.ACTION_EARLY_ALERT"
        const val ACTION_SNOOZE_EARLY_ALERT = "com.example.alarm.ACTION_SNOOZE_EARLY_ALERT"
        const val ACTION_DISMISS_EARLY_ALERT = "com.example.alarm.ACTION_DISMISS_EARLY_ALERT"

        const val EXTRA_LABEL = "extra_alarm_label"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_IS_TIMER = "extra_is_timer"
        const val EXTRA_EVENT_TIME = "extra_event_time"
        const val EXTRA_IS_SNOOZED = "extra_is_snoozed"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_TAG_ID = "extra_tag_id"
        const val EXTRA_STOP_RINGING_ON_OPEN = "extra_stop_ringing_on_open"

        const val DEFAULT_SNOOZE_MINUTES = 5

        private fun normalizeTagAlias(raw: String): String =
            raw.trim().lowercase().replace(Regex("[^a-z0-9]"), "")

        private fun shouldSuppressForOtherTag(context: Context, broadcastTagId: String): Boolean {
            if (broadcastTagId.isBlank()) return false
            val prefs = context.getSharedPreferences("chronosync_early_alert_ids", Context.MODE_PRIVATE)
            val isolate = prefs.getBoolean("isolate_other_tags_enabled", true)
            val activeAutoTag = prefs.getString("active_auto_start_tag_id", "").orEmpty()
            if (!isolate || activeAutoTag.isBlank()) return false
            val normBroadcast = normalizeTagAlias(broadcastTagId)
            if (broadcastTagId.equals(activeAutoTag, ignoreCase = true) ||
                (normBroadcast.isNotEmpty() && normBroadcast == normalizeTagAlias(activeAutoTag))
            ) {
                return false
            }
            val aliases = prefs.getStringSet("active_auto_start_tag_aliases", emptySet()).orEmpty()
            val matchesAlias = aliases.any { alias ->
                broadcastTagId.equals(alias, ignoreCase = true) ||
                    (normBroadcast.isNotEmpty() && normBroadcast == normalizeTagAlias(alias))
            }
            return !matchesAlias
        }

        private fun shouldSuppressTimerBroadcast(
            context: Context,
            timerId: String,
            broadcastTagId: String
        ): Boolean {
            if (shouldSuppressForOtherTag(context, broadcastTagId)) return true
            val prefs = context.getSharedPreferences("chronosync_early_alert_ids", Context.MODE_PRIVATE)
            val trackedTimers = prefs.getStringSet("tracked_timer_ids", emptySet()).orEmpty()
            // Any timer broadcast whose ID is not in the currently active tracked set is a cancelled/stale zombie alarm
            return timerId.isNotBlank() && timerId !in trackedTimers
        }

        private fun shouldSuppressEarlyAlertBroadcast(
            context: Context,
            scheduleId: String,
            broadcastTagId: String
        ): Boolean {
            if (shouldSuppressForOtherTag(context, broadcastTagId)) return true
            val prefs = context.getSharedPreferences("chronosync_early_alert_ids", Context.MODE_PRIVATE)
            val trackedEarlyIds = prefs.getStringSet("tracked_schedule_ids", emptySet()).orEmpty()
            return scheduleId.isNotBlank() && scheduleId !in trackedEarlyIds
        }

        fun earlyAlertNotificationId(scheduleId: String): Int =
            ("early_alert_$scheduleId").hashCode()

        fun timerNotificationId(timerId: String): Int =
            ("timer_done_$timerId").hashCode()

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val alarmAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "ChronoSync Timer & Alarm Alerts",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "High-priority ringing alerts when timers finish or alarms trigger"
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0L, 650L, 350L, 650L)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                        setBypassDnd(true)
                        // Sound is played directly via TimerAlertController on USAGE_ALARM so it never double-plays
                        setSound(null, alarmAttributes)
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
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                    }
                    manager.createNotificationChannel(earlyChannel)
                }

                if (manager.getNotificationChannel(CHANNEL_STRETCH_BREAK_ID) == null) {
                    val stretchChannel = NotificationChannel(
                        CHANNEL_STRETCH_BREAK_ID,
                        "Ergonomic Stretch Break Alerts",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Posture & stretch break notifications using your selected custom stretch break tone"
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0L, 140L, 110L, 140L)
                        // Sound is played directly via TimerAlertController using AlertTonePreferences so custom tones never double-play
                        setSound(null, null)
                    }
                    manager.createNotificationChannel(stretchChannel)
                }

                if (manager.getNotificationChannel(CHANNEL_STATUS_ID) == null) {
                    val statusChannel = NotificationChannel(
                        CHANNEL_STATUS_ID,
                        "Active Alarms Status",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Shows passive active alarm indicator in the status bar"
                        setShowBadge(false)
                        enableVibration(false)
                        setSound(null, null)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    }
                    manager.createNotificationChannel(statusChannel)
                }

                if (manager.getNotificationChannel(CHANNEL_LIVE_TIMER_ID) == null) {
                    val liveTimerChannel = NotificationChannel(
                        CHANNEL_LIVE_TIMER_ID,
                        "Live Running Timer (Status Bar)",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Prioritizes the live timer countdown time first in the status bar beside the clock"
                        setShowBadge(false)
                        enableVibration(false)
                        setSound(null, null)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    }
                    manager.createNotificationChannel(liveTimerChannel)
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

            AlertTonePreferences.init(context.applicationContext)
            val isStretchBreak = AlertToneConfig.isStretchBreakAlert(
                alertId = scheduleId,
                label = label
            )
            val targetChannelId = if (isStretchBreak) CHANNEL_STRETCH_BREAK_ID else CHANNEL_EARLY_ALERT_ID

            val title = when {
                isStretchBreak && isSnoozed -> "Ergonomic Stretch Break • Snoozed"
                isStretchBreak -> "Ergonomic Stretch Break"
                isSnoozed -> "Gentle Reminder • Starting Soon"
                else -> "Upcoming in 10 min"
            }
            val body = if (eventTimeText.isNotBlank()) {
                "$label starts at $eventTimeText"
            } else {
                label
            }

            val builder = NotificationCompat.Builder(context, targetChannelId)
                .setSmallIcon(R.drawable.ic_notif_alarm)
                .setColor(COLOR_ALARM_ACCENT)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(if (isStretchBreak) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setAutoCancel(true)
                .setOnlyAlertOnce(false)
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

            if (!isStretchBreak) {
                builder.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            }

            try {
                NotificationManagerCompat.from(context).notify(notificationId, builder.build())
                if (isStretchBreak) {
                    TimerAlertController.previewStretchBreakTone(
                        context = context,
                        toneConfig = AlertTonePreferences.config.value
                    )
                }
            } catch (_: SecurityException) {
                // Gracefully skip if notification permission revoked
            }
        }

        fun buildAlertNotification(
            context: Context,
            notificationId: Int,
            title: String,
            body: String,
            isTimer: Boolean,
            ongoing: Boolean = false,
            alertId: String = "",
            isAudioRinging: Boolean = true
        ): Notification {
            ensureChannel(context)
            val persistentEnabled = TimerAlertController.isPersistentScreenAlertEnabled(context)

            val fullScreenAlertIntent = Intent(context, AlarmAlertActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(AlarmAlertActivity.EXTRA_ALERT_ID, alertId)
                putExtra(AlarmAlertActivity.EXTRA_TITLE, title)
                putExtra(AlarmAlertActivity.EXTRA_BODY, body)
                putExtra(AlarmAlertActivity.EXTRA_IS_TIMER, isTimer)
                putExtra(AlarmAlertActivity.EXTRA_NOTIFICATION_ID, notificationId)
            }
            val fullScreenPendingIntent = PendingIntent.getActivity(
                context,
                notificationId + 707,
                fullScreenAlertIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val openIntent = if (persistentEnabled) {
                fullScreenAlertIntent
            } else {
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(EXTRA_STOP_RINGING_ON_OPEN, true)
                    putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                }
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val stopIntent = Intent(context, ChronoAlarmReceiver::class.java).apply {
                action = ACTION_STOP_RINGING
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            val stopPendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId + 505,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val smallIcon = if (isTimer) R.drawable.ic_notif_timer else R.drawable.ic_notif_alarm
            val accentColor = if (isTimer) COLOR_TIMER_ACCENT else COLOR_ALARM_ACCENT
            val effectiveOngoing = ongoing || persistentEnabled
            val actionLabel = if (isAudioRinging) "Stop & Dismiss" else "Remove Alert"

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(smallIcon)
                .setColor(accentColor)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(effectiveOngoing)
                .setAutoCancel(!effectiveOngoing)
                .setOnlyAlertOnce(false)
                .setDeleteIntent(stopPendingIntent)
                .setContentIntent(pendingIntent)
                .addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    actionLabel,
                    stopPendingIntent
                )

            if (persistentEnabled && isAudioRinging) {
                builder.setFullScreenIntent(fullScreenPendingIntent, true)
            }

            return builder.build()
        }

        fun postAlertNotification(
            context: Context,
            notificationId: Int,
            label: String,
            isTimer: Boolean,
            titleOverride: String? = null,
            alertId: String = "",
            ongoing: Boolean = false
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

            val title = titleOverride?.takeIf { it.isNotBlank() }
                ?: if (isTimer) "Timer Finished" else "ChronoSync Alarm"
            val notification = buildAlertNotification(
                context = context,
                notificationId = notificationId,
                title = title,
                body = label,
                isTimer = isTimer,
                ongoing = ongoing,
                alertId = alertId,
                isAudioRinging = true
            )

            try {
                NotificationManagerCompat.from(context).notify(notificationId, notification)
            } catch (_: SecurityException) {
                // Gracefully skip if notification permission revoked
            }
        }

        fun postPinnedPersistentAlertNotification(
            context: Context,
            state: RingingAlertState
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

            val title = state.notificationTitle.takeIf { it.isNotBlank() }
                ?: when {
                    state.isTimer && state.alertId.startsWith("start_") -> "Timer Started (Pinned)"
                    state.isTimer -> "Timer Finished (Pinned)"
                    else -> "ChronoSync Alarm (Pinned)"
                }
            val body = state.notificationBody.takeIf { it.isNotBlank() } ?: state.label

            val notification = buildAlertNotification(
                context = context,
                notificationId = state.notificationId,
                title = title,
                body = "$body • Tap Remove Alert when done",
                isTimer = state.isTimer,
                ongoing = true,
                alertId = state.alertId,
                isAudioRinging = false
            )

            try {
                NotificationManagerCompat.from(context).notify(state.notificationId, notification)
            } catch (_: SecurityException) {
                // Gracefully skip if notification permission revoked
            }
        }

        fun hasNotificationPermission(context: Context): Boolean =
            NotificationPermissionHelper.isNotificationPermissionGranted(context)

        fun postActiveAlarmStatusNotification(
            context: Context,
            title: String,
            body: String
        ) {
            ensureChannel(context)
            if (!hasNotificationPermission(context)) return

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID_ACTIVE_ALARM,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_STATUS_ID)
                .setSmallIcon(R.drawable.ic_notif_alarm)
                .setColor(COLOR_ALARM_ACCENT)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setSortKey("100_active_alarm")
                .setShowWhen(false)
                .setContentIntent(pendingIntent)

            try {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_ACTIVE_ALARM, builder.build())
            } catch (_: SecurityException) {
                // Gracefully skip if notification permission revoked
            }
        }

        fun cancelActiveAlarmStatusNotification(context: Context) {
            try {
                NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_ACTIVE_ALARM)
            } catch (_: Exception) {
                // Ignore
            }
        }

        /**
         * Renders a crisp monochrome time token (e.g. "20m", "45s", "4:39") into a 96x96 alpha mask
         * bitmap so the Android status bar shows the timer's time directly beside the system clock
         * on Android versions without promoted Live Update pills.
         */
        private fun createTimerStatusIcon(chipText: String): IconCompat {
            val size = 96
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
                isSubpixelText = true
            }
            val label = chipText.trim().take(5)
            val bounds = Rect()
            var textSize = 74f
            while (textSize > 26f) {
                paint.textSize = textSize
                paint.getTextBounds(label, 0, label.length, bounds)
                if (bounds.width() <= size - 4 && bounds.height() <= size - 8) {
                    break
                }
                textSize -= 2f
            }
            paint.getTextBounds(label, 0, label.length, bounds)
            val centerX = size / 2f
            val baselineY = size / 2f - bounds.exactCenterY()
            canvas.drawText(label, centerX, baselineY, paint)
            return IconCompat.createWithBitmap(bitmap)
        }

        fun postActiveTimerStatusNotification(
            context: Context,
            title: String,
            body: String,
            countdownEndEpochMillis: Long?,
            statusChipText: String = "",
            isActivelyRunning: Boolean = false
        ) {
            ensureChannel(context)
            if (!hasNotificationPermission(context)) return

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID_ACTIVE_TIMER,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val usePromotedNativeChip = Build.VERSION.SDK_INT >= 36 &&
                (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
                    ?.canPostPromotedNotifications() == true

            val builder = NotificationCompat.Builder(context, CHANNEL_LIVE_TIMER_ID)
                .setColor(COLOR_TIMER_ACCENT)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(
                    if (isActivelyRunning) {
                        NotificationCompat.CATEGORY_STOPWATCH
                    } else {
                        NotificationCompat.CATEGORY_PROGRESS
                    }
                )
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setSortKey("000_active_timer")
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setRequestPromotedOngoing(true)
                .setContentIntent(pendingIntent)

            if (!usePromotedNativeChip && statusChipText.isNotBlank()) {
                builder.setSmallIcon(createTimerStatusIcon(statusChipText))
            } else {
                builder.setSmallIcon(R.drawable.ic_notif_timer)
            }

            if (countdownEndEpochMillis != null && countdownEndEpochMillis > System.currentTimeMillis()) {
                builder
                    .setShowWhen(true)
                    .setWhen(countdownEndEpochMillis)
                    .setUsesChronometer(true)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    builder.setChronometerCountDown(true)
                }
            } else {
                builder.setShowWhen(false)
                if (statusChipText.isNotBlank()) {
                    builder.setShortCriticalText(statusChipText.take(6))
                }
            }

            try {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_ACTIVE_TIMER, builder.build())
            } catch (_: SecurityException) {
                // Gracefully skip if notification permission revoked
            }
        }

        fun cancelActiveTimerStatusNotification(context: Context) {
            try {
                NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_ACTIVE_TIMER)
            } catch (_: Exception) {
                // Ignore
            }
        }

        fun triggerGentleVibration(context: Context) {
            try {
                val pattern = longArrayOf(0L, 140L, 110L, 140L)
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    manager?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                } ?: return

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val attrs = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_NOTIFICATION)
                        .build()
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1), attrs)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, -1)
                }
            } catch (_: Exception) {
                // Ignore on devices without vibrator hardware
            }
        }

        fun triggerShortVibration(context: Context) {
            try {
                val pattern = longArrayOf(0L, 500L, 250L, 500L)
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    manager?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                } ?: return

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val attrs = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_ALARM)
                        .build()
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1), attrs)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val audioAttrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1), audioAttrs)
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, -1)
                }
            } catch (_: Exception) {
                // Ignore on devices without vibrator hardware
            }
        }
    }
}
