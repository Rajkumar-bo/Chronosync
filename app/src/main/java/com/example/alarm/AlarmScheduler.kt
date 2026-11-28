package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import android.util.Log
import com.example.data.AlarmItem
import com.example.data.ScheduleItem
import com.example.data.formatTime12h
import java.util.Calendar

private const val TAG = "AlarmScheduler"
private const val PREFS_EARLY_ALERTS = "chronosync_early_alert_ids"
private const val KEY_TRACKED_IDS = "tracked_schedule_ids"
private const val EARLY_ALERT_LEAD_MINUTES = 10L

class AlarmScheduler(private val context: Context) {

    private val alarmManager: AlarmManager? =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    private val trackingPrefs =
        context.getSharedPreferences(PREFS_EARLY_ALERTS, Context.MODE_PRIVATE)

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager?.canScheduleExactAlarms() == true
        } else {
            true
        }
    }

    fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to open exact alarm settings", e)
            }
        }
    }

    fun scheduleAlarm(alarm: AlarmItem) {
        val manager = alarmManager ?: return
        if (!alarm.enabled || alarm.id.isBlank()) {
            cancelAlarm(alarm.id)
            return
        }

        val triggerAtMillis = nextTriggerMillisForMinutes(alarm.timeMinutes)
        val pendingIntent = buildPendingIntent(alarm.id, alarm.label)
        scheduleTrigger(manager, triggerAtMillis, pendingIntent, "alarm ${alarm.id}")
    }

    fun cancelAlarm(alarmId: String) {
        if (alarmId.isBlank()) return
        val manager = alarmManager ?: return
        val pendingIntent = buildPendingIntent(alarmId, "")
        manager.cancel(pendingIntent)
    }

    fun syncAllAlarms(alarms: List<AlarmItem>) {
        alarms.forEach { alarm ->
            if (alarm.enabled) scheduleAlarm(alarm) else cancelAlarm(alarm.id)
        }
    }

    /**
     * Automatically schedules a gentle 'early alert' notification 10 minutes before
     * every enabled scheduled event, and cancels any disabled or removed events.
     */
    fun syncEarlyAlerts(schedules: List<ScheduleItem>, earlyAlertEnabled: Boolean) {
        val manager = alarmManager ?: return
        val previousIds = trackingPrefs.getStringSet(KEY_TRACKED_IDS, emptySet()).orEmpty()

        if (!earlyAlertEnabled) {
            previousIds.forEach { id -> cancelEarlyAlert(manager, id) }
            schedules.forEach { item -> if (item.id.isNotBlank()) cancelEarlyAlert(manager, item.id) }
            trackingPrefs.edit().putStringSet(KEY_TRACKED_IDS, emptySet()).apply()
            return
        }

        val activeIds = mutableSetOf<String>()
        schedules.forEach { item ->
            if (item.id.isBlank()) return@forEach
            if (item.enabled) {
                activeIds.add(item.id)
                val earlyMinutes = ((item.timeMinutes - EARLY_ALERT_LEAD_MINUTES) + 1440L) % 1440L
                val triggerAtMillis = nextTriggerMillisForMinutes(earlyMinutes)
                val pendingIntent = buildEarlyAlertPendingIntent(
                    scheduleId = item.id,
                    label = item.title,
                    eventTimeText = formatTime12h(item.timeMinutes),
                    isSnoozed = false
                )
                scheduleTrigger(manager, triggerAtMillis, pendingIntent, "earlyAlert ${item.id}")
            } else {
                cancelEarlyAlert(manager, item.id)
            }
        }

        // Cancel any previously tracked schedule IDs that were deleted
        (previousIds - activeIds).forEach { staleId ->
            cancelEarlyAlert(manager, staleId)
        }
        trackingPrefs.edit().putStringSet(KEY_TRACKED_IDS, activeIds).apply()
    }

    fun scheduleSnoozedEarlyAlert(
        scheduleId: String,
        label: String,
        eventTimeText: String,
        snoozeMinutes: Int = ChronoAlarmReceiver.DEFAULT_SNOOZE_MINUTES
    ) {
        val manager = alarmManager ?: return
        val triggerAtMillis = System.currentTimeMillis() + (snoozeMinutes.coerceAtLeast(1) * 60_000L)
        val pendingIntent = buildEarlyAlertPendingIntent(
            scheduleId = scheduleId,
            label = label,
            eventTimeText = eventTimeText,
            isSnoozed = true
        )
        scheduleTrigger(manager, triggerAtMillis, pendingIntent, "snoozedEarlyAlert $scheduleId")
    }

    fun sendPreviewEarlyAlert(label: String, eventTimeText: String) {
        ChronoAlarmReceiver.postEarlyAlertNotification(
            context = context,
            scheduleId = "preview_early_alert",
            label = label,
            eventTimeText = eventTimeText,
            isSnoozed = false
        )
        ChronoAlarmReceiver.triggerGentleVibration(context)
    }

    fun openInSystemClockApp(label: String, timeMinutes: Long): Boolean {
        return try {
            val hour = (timeMinutes / 60).toInt().coerceIn(0, 23)
            val minute = (timeMinutes % 60).toInt().coerceIn(0, 59)
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "No system clock handler found", e)
            false
        }
    }

    fun notifyTimerCompleted(timerId: String, label: String) {
        ChronoAlarmReceiver.postAlertNotification(
            context = context,
            notificationId = timerId.hashCode(),
            label = "$label completed!",
            isTimer = true
        )
        ChronoAlarmReceiver.triggerShortVibration(context)
    }

    private fun cancelEarlyAlert(manager: AlarmManager, scheduleId: String) {
        if (scheduleId.isBlank()) return
        val pendingIntent = buildEarlyAlertPendingIntent(scheduleId, "", "", false)
        manager.cancel(pendingIntent)
    }

    private fun nextTriggerMillisForMinutes(timeMinutes: Long): Long {
        val hour = (timeMinutes / 60).toInt().coerceIn(0, 23)
        val minute = (timeMinutes % 60).toInt().coerceIn(0, 59)
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }.timeInMillis
    }

    private fun scheduleTrigger(
        manager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent,
        debugLabel: String
    ) {
        try {
            if (canScheduleExactAlarms()) {
                manager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm permission denied for $debugLabel, using inexact fallback", e)
            manager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule $debugLabel", e)
        }
    }

    private fun buildPendingIntent(alarmId: String, label: String): PendingIntent {
        val intent = Intent(context, ChronoAlarmReceiver::class.java).apply {
            putExtra(ChronoAlarmReceiver.EXTRA_ALARM_ID, alarmId)
            putExtra(ChronoAlarmReceiver.EXTRA_LABEL, label)
            putExtra(ChronoAlarmReceiver.EXTRA_IS_TIMER, false)
        }
        return PendingIntent.getBroadcast(
            context,
            alarmId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildEarlyAlertPendingIntent(
        scheduleId: String,
        label: String,
        eventTimeText: String,
        isSnoozed: Boolean
    ): PendingIntent {
        val intent = Intent(context, ChronoAlarmReceiver::class.java).apply {
            action = ChronoAlarmReceiver.ACTION_EARLY_ALERT
            putExtra(ChronoAlarmReceiver.EXTRA_ALARM_ID, scheduleId)
            putExtra(ChronoAlarmReceiver.EXTRA_LABEL, label)
            putExtra(ChronoAlarmReceiver.EXTRA_EVENT_TIME, eventTimeText)
            putExtra(ChronoAlarmReceiver.EXTRA_IS_SNOOZED, isSnoozed)
        }
        val requestCode = ChronoAlarmReceiver.earlyAlertNotificationId(scheduleId) +
            if (isSnoozed) 303 else 0
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
