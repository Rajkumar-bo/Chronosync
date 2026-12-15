package com.example.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.example.data.ActiveTimerRun
import com.example.data.AlarmItem
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.formatTime12h
import com.example.data.todayDateKey
import com.example.viewmodel.PomodoroSessionState
import com.example.viewmodel.ScheduledMultiTimerPlanner
import com.example.widget.ChronoSyncWidgetProvider
import com.example.widget.ChronoWidgetSnapshotBuilder
import com.example.widget.ChronoWidgetStore
import java.util.Calendar

private const val TAG = "AlarmScheduler"
private const val PREFS_EARLY_ALERTS = "chronosync_early_alert_ids"
private const val KEY_TRACKED_IDS = "tracked_schedule_ids"
private const val KEY_TRACKED_TIMER_IDS = "tracked_timer_ids"
private const val KEY_ACTIVE_AUTO_TAG = "active_auto_start_tag_id"
private const val KEY_ACTIVE_AUTO_TAG_ALIASES = "active_auto_start_tag_aliases"
private const val KEY_ISOLATE_OTHER_TAGS = "isolate_other_tags_enabled"
private const val EARLY_ALERT_LEAD_MINUTES = 10L

class AlarmScheduler(private val context: Context) {

    internal val appContext: Context
        get() = context.applicationContext

    init {
        TimerAlertController.initPreferences(context)
    }

    private val alarmManager: AlarmManager? =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    private val notificationManager: NotificationManager? =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    private val trackingPrefs =
        context.getSharedPreferences(PREFS_EARLY_ALERTS, Context.MODE_PRIVATE)

    private var lastAlarmStatusSignature: String? = null
    private var lastTimerStatusSignature: String? = null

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

    fun canUseFullScreenIntent(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            notificationManager?.canUseFullScreenIntent() == true
        } else {
            true
        }
    }

    fun openFullScreenIntentSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to open full-screen intent settings", e)
            }
        }
    }

    fun setHardwareButtonDismissEnabled(enabled: Boolean) {
        TimerAlertController.setHardwareButtonDismissEnabled(context, enabled)
    }

    fun setPersistentScreenAlertEnabled(enabled: Boolean) {
        TimerAlertController.setPersistentScreenAlertEnabled(context, enabled)
    }

    fun scheduleAlarm(alarm: AlarmItem) {
        val manager = alarmManager ?: return
        if (!alarm.enabled || alarm.id.isBlank()) {
            cancelAlarm(alarm.id)
            return
        }

        val triggerAtMillis = nextTriggerMillisForMinutes(alarm.timeMinutes)
        val pendingIntent = buildPendingIntent(alarm.id, alarm.label, alarm.tagId)
        scheduleAlarmClockOrExact(manager, triggerAtMillis, pendingIntent, "alarm ${alarm.id}")
    }

    fun cancelAlarm(alarmId: String) {
        if (alarmId.isBlank()) return
        val manager = alarmManager ?: return
        val pendingIntent = buildPendingIntent(alarmId, "", "")
        manager.cancel(pendingIntent)
        try {
            NotificationManagerCompat.from(context).cancel(alarmId.hashCode())
        } catch (_: Exception) {
            // Ignore
        }
    }

    fun syncAllAlarms(
        alarms: List<AlarmItem>,
        allowedTagId: String? = null,
        matchesTag: (alarmTagId: String, targetTagId: String) -> Boolean = { a, b -> a.equals(b, ignoreCase = true) }
    ) {
        val activeAlarmsForStatus = mutableListOf<AlarmItem>()
        alarms.forEach { alarm ->
            val allowedByTag = allowedTagId.isNullOrBlank() ||
                alarm.tagId.isBlank() ||
                matchesTag(alarm.tagId, allowedTagId)
            if (alarm.enabled && allowedByTag) {
                scheduleAlarm(alarm)
                activeAlarmsForStatus.add(alarm)
            } else {
                cancelAlarm(alarm.id)
            }
        }
        updateActiveAlarmStatusNotification(activeAlarmsForStatus)
    }

    fun getActiveAutoTagPreference(): String? =
        trackingPrefs.getString(KEY_ACTIVE_AUTO_TAG, "")?.takeIf { it.isNotBlank() }

    fun getIsolateOtherTagsPreference(): Boolean =
        trackingPrefs.getBoolean(KEY_ISOLATE_OTHER_TAGS, true)

    fun setTimerIsolationState(
        activeAutoTagId: String?,
        isolateOtherTags: Boolean,
        allowedTagAliases: Set<String> = emptySet()
    ) {
        val normalizedAliases = buildSet {
            activeAutoTagId?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
            allowedTagAliases.forEach { alias ->
                alias.trim().takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
        trackingPrefs.edit()
            .putString(KEY_ACTIVE_AUTO_TAG, activeAutoTagId.orEmpty())
            .putStringSet(KEY_ACTIVE_AUTO_TAG_ALIASES, normalizedAliases)
            .putBoolean(KEY_ISOLATE_OTHER_TAGS, isolateOtherTags)
            .commit()
    }

    fun clearStatusNotificationCache() {
        lastAlarmStatusSignature = null
        lastTimerStatusSignature = null
    }

    fun updateActiveAlarmStatusNotification(alarms: List<AlarmItem>) {
        val enabledAlarms = alarms.filter { it.enabled }
        if (enabledAlarms.isEmpty()) {
            if (lastAlarmStatusSignature != "NONE") {
                ChronoAlarmReceiver.cancelActiveAlarmStatusNotification(context)
                lastAlarmStatusSignature = "NONE"
            }
            return
        }

        val nowMinutes = ScheduledMultiTimerPlanner.currentSecondsOfDay() / 60L
        val nextAlarm = ScheduledMultiTimerPlanner.findNextUpcomingAlarm(enabledAlarms, nowMinutes)
            ?: enabledAlarms.first()
        val timeText = formatTime12h(nextAlarm.timeMinutes)
        val title = "Alarm Active • $timeText"
        val label = nextAlarm.label.ifBlank { "Scheduled Alarm" }
        val body = if (enabledAlarms.size > 1) {
            "$label (+${enabledAlarms.size - 1} more active)"
        } else {
            label
        }

        val signature = "$title|$body|${ChronoAlarmReceiver.hasNotificationPermission(context)}"
        if (signature == lastAlarmStatusSignature) return
        lastAlarmStatusSignature = signature
        ChronoAlarmReceiver.postActiveAlarmStatusNotification(
            context = context,
            title = title,
            body = body
        )
    }

    fun updateActiveTimerStatusNotification(
        summary: ScheduledMultiTimerPlanner.TimerStatusNotificationSummary?
    ) {
        if (summary == null) {
            if (lastTimerStatusSignature != "NONE") {
                ChronoAlarmReceiver.cancelActiveTimerStatusNotification(context)
                lastTimerStatusSignature = "NONE"
            }
            return
        }

        // Bucket countdown end timestamp to 2-second granularity so minor jitter never re-posts,
        // while statusChipText naturally updates once/min (>=60s) and once/sec (<60s).
        val endBucket = summary.countdownEndEpochMillis?.div(2000L) ?: -1L
        val signature = "${summary.title}|${summary.body}|${summary.statusChipText}|${summary.isActivelyRunning}|$endBucket|${ChronoAlarmReceiver.hasNotificationPermission(context)}"
        if (signature == lastTimerStatusSignature) return
        lastTimerStatusSignature = signature
        ChronoAlarmReceiver.postActiveTimerStatusNotification(
            context = context,
            title = summary.title,
            body = summary.body,
            countdownEndEpochMillis = summary.countdownEndEpochMillis,
            statusChipText = summary.statusChipText,
            isActivelyRunning = summary.isActivelyRunning
        )
    }

    fun updateHomeScreenWidget(
        schedules: List<ScheduleItem>,
        activeTimers: List<ActiveTimerRun>,
        customTags: List<CustomTag>,
        nowEpochMillis: Long = System.currentTimeMillis(),
        force: Boolean = false,
        pomodoroState: PomodoroSessionState? = null
    ) {
        val nowMinutes = ScheduledMultiTimerPlanner.currentSecondsOfDay(nowEpochMillis) / 60L
        val snapshot = ChronoWidgetSnapshotBuilder.buildSnapshot(
            schedules = schedules,
            activeTimers = activeTimers,
            customTags = customTags,
            nowEpochMillis = nowEpochMillis,
            nowMinutesOfDay = nowMinutes,
            todayKey = todayDateKey(nowEpochMillis),
            pomodoroState = pomodoroState
        )
        val changed = ChronoWidgetStore.saveSnapshotIfChanged(
            context = context,
            snapshot = snapshot,
            force = force
        )
        if (changed || force) {
            ChronoSyncWidgetProvider.updateAllWidgets(context)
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
                    isSnoozed = false,
                    tagId = item.tagId
                )
                scheduleTrigger(manager, triggerAtMillis, pendingIntent, "earlyAlert ${item.id}")
            } else {
                cancelEarlyAlert(manager, item.id)
            }
        }

        // Cancel any previously tracked schedule IDs that were deleted or muted
        (previousIds - activeIds).forEach { staleId ->
            cancelEarlyAlert(manager, staleId)
        }
        trackingPrefs.edit().putStringSet(KEY_TRACKED_IDS, activeIds).commit()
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

    fun scheduleTimerStart(
        timerAlertId: String,
        label: String,
        scheduledTimeText: String,
        triggerAtMillis: Long,
        tagId: String = ""
    ) {
        if (timerAlertId.isBlank() || triggerAtMillis <= System.currentTimeMillis()) return
        val manager = alarmManager ?: return
        val pendingIntent = buildTimerStartedPendingIntent(
            timerAlertId = timerAlertId,
            label = label,
            scheduledTimeText = scheduledTimeText,
            tagId = tagId
        )
        scheduleAlarmClockOrExact(manager, triggerAtMillis, pendingIntent, "timerStart $timerAlertId")
        val updated = trackingPrefs.getStringSet(KEY_TRACKED_TIMER_IDS, emptySet()).orEmpty().toMutableSet()
        if (updated.add(timerAlertId)) {
            trackingPrefs.edit().putStringSet(KEY_TRACKED_TIMER_IDS, updated).commit()
        }
    }

    fun scheduleTimerCompletion(
        timerRunId: String,
        label: String,
        triggerAtMillis: Long,
        tagId: String = ""
    ) {
        if (timerRunId.isBlank() || triggerAtMillis <= System.currentTimeMillis()) return
        val manager = alarmManager ?: return
        val pendingIntent = buildTimerFinishedPendingIntent(timerRunId, label, tagId)
        scheduleAlarmClockOrExact(manager, triggerAtMillis, pendingIntent, "timer $timerRunId")
        val updated = trackingPrefs.getStringSet(KEY_TRACKED_TIMER_IDS, emptySet()).orEmpty().toMutableSet()
        if (updated.add(timerRunId)) {
            trackingPrefs.edit().putStringSet(KEY_TRACKED_TIMER_IDS, updated).commit()
        }
    }

    fun cancelTimerCompletion(timerRunId: String) {
        if (timerRunId.isBlank()) return
        val manager = alarmManager ?: return
        manager.cancel(buildTimerFinishedPendingIntent(timerRunId, "", ""))
        manager.cancel(buildTimerStartedPendingIntent(timerRunId, "", "", ""))
        val updated = trackingPrefs.getStringSet(KEY_TRACKED_TIMER_IDS, emptySet()).orEmpty().toMutableSet()
        if (updated.remove(timerRunId)) {
            trackingPrefs.edit().putStringSet(KEY_TRACKED_TIMER_IDS, updated).commit()
        }
    }

    /**
     * Cancels every persisted OS timer alarm AND any schedule-ID timer start/finish alarm that is NOT
     * in [activeTimerAlertIds], preventing leftover background alarms from earlier sessions
     * or other tags from ever ringing.
     */
    fun cancelStaleTimerCompletions(
        activeTimerAlertIds: Set<String>,
        allKnownScheduleIds: Collection<String>
    ) {
        val manager = alarmManager ?: return
        val persisted = trackingPrefs.getStringSet(KEY_TRACKED_TIMER_IDS, emptySet()).orEmpty()
        val expandedKnown = buildSet {
            allKnownScheduleIds.forEach { id ->
                if (id.isNotBlank()) {
                    add(id)
                    add(ScheduledMultiTimerPlanner.startAlertIdFor(id))
                }
            }
        }
        val activeRingingId = TimerAlertController.ringingState.value?.alertId
        val toCancel = (persisted + expandedKnown) - activeTimerAlertIds
        toCancel.forEach { staleId ->
            if (staleId.isNotBlank()) {
                manager.cancel(buildTimerFinishedPendingIntent(staleId, "", ""))
                manager.cancel(buildTimerStartedPendingIntent(staleId, "", "", ""))
                if (staleId != activeRingingId) {
                    try {
                        NotificationManagerCompat.from(context)
                            .cancel(ChronoAlarmReceiver.timerNotificationId(staleId))
                    } catch (_: Exception) {
                        // Ignore
                    }
                }
            }
        }
        val nextTracked = activeTimerAlertIds.filter { it.isNotBlank() }.toSet()
        if (nextTracked != persisted) {
            trackingPrefs.edit().putStringSet(KEY_TRACKED_TIMER_IDS, nextTracked).commit()
        }
    }

    fun notifyTimerStarted(
        timerAlertId: String,
        label: String,
        scheduledTimeText: String = ""
    ) {
        cancelTimerCompletion(timerAlertId)
        val notificationId = ChronoAlarmReceiver.timerNotificationId(timerAlertId)
        val title = if (scheduledTimeText.isNotBlank()) {
            "Timer Started • $scheduledTimeText"
        } else {
            "Timer Started"
        }
        TimerRingService.startAlert(
            context = context,
            alertId = timerAlertId,
            label = label,
            notificationTitle = title,
            notificationBody = "$label started now",
            isTimer = true,
            notificationId = notificationId,
            autoSilenceMs = TimerAlertController.TIMER_START_AUTO_SILENCE_MS
        )
    }

    fun notifyTimerCompleted(timerId: String, label: String) {
        cancelTimerCompletion(timerId)
        val notificationId = ChronoAlarmReceiver.timerNotificationId(timerId)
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

    fun testTimerRing(label: String = "Multi-Timer Sound & Vibration Test") {
        val testId = "test_ring_${System.currentTimeMillis()}"
        val notificationId = ChronoAlarmReceiver.timerNotificationId(testId)
        TimerRingService.startAlert(
            context = context,
            alertId = testId,
            label = label,
            notificationTitle = "Timer Ring & Vibration Test",
            notificationBody = "Ringing & vibrating! Tap Stop Ringing to silence.",
            isTimer = true,
            notificationId = notificationId,
            autoSilenceMs = TimerAlertController.DEFAULT_AUTO_SILENCE_MS
        )
    }

    fun stopRinging() {
        TimerAlertController.stopRinging(
            context = context,
            cancelNotification = true,
            stopService = true
        )
    }

    fun stopRingingForTimer(timerRunId: String) {
        TimerAlertController.stopIfAlertMatches(context = context, alertId = timerRunId)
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

    private fun scheduleAlarmClockOrExact(
        manager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent,
        debugLabel: String
    ) {
        try {
            if (canScheduleExactAlarms()) {
                val showIntent = Intent(context, com.example.MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val showPendingIntent = PendingIntent.getActivity(
                    context,
                    debugLabel.hashCode(),
                    showIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showPendingIntent)
                manager.setAlarmClock(info, pendingIntent)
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

    private fun buildPendingIntent(
        alarmId: String,
        label: String,
        tagId: String = ""
    ): PendingIntent {
        val intent = Intent(context, ChronoAlarmReceiver::class.java).apply {
            putExtra(ChronoAlarmReceiver.EXTRA_ALARM_ID, alarmId)
            putExtra(ChronoAlarmReceiver.EXTRA_LABEL, label)
            putExtra(ChronoAlarmReceiver.EXTRA_IS_TIMER, false)
            putExtra(ChronoAlarmReceiver.EXTRA_TAG_ID, tagId)
        }
        return PendingIntent.getBroadcast(
            context,
            alarmId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildTimerStartedPendingIntent(
        timerAlertId: String,
        label: String,
        scheduledTimeText: String,
        tagId: String = ""
    ): PendingIntent {
        val intent = Intent(context, ChronoAlarmReceiver::class.java).apply {
            action = ChronoAlarmReceiver.ACTION_TIMER_STARTED
            putExtra(ChronoAlarmReceiver.EXTRA_ALARM_ID, timerAlertId)
            putExtra(ChronoAlarmReceiver.EXTRA_LABEL, label)
            putExtra(ChronoAlarmReceiver.EXTRA_EVENT_TIME, scheduledTimeText)
            putExtra(ChronoAlarmReceiver.EXTRA_IS_TIMER, true)
            putExtra(ChronoAlarmReceiver.EXTRA_TAG_ID, tagId)
        }
        return PendingIntent.getBroadcast(
            context,
            ChronoAlarmReceiver.timerNotificationId(timerAlertId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildTimerFinishedPendingIntent(
        timerRunId: String,
        label: String,
        tagId: String = ""
    ): PendingIntent {
        val intent = Intent(context, ChronoAlarmReceiver::class.java).apply {
            action = ChronoAlarmReceiver.ACTION_TIMER_FINISHED
            putExtra(ChronoAlarmReceiver.EXTRA_ALARM_ID, timerRunId)
            putExtra(ChronoAlarmReceiver.EXTRA_LABEL, label)
            putExtra(ChronoAlarmReceiver.EXTRA_IS_TIMER, true)
            putExtra(ChronoAlarmReceiver.EXTRA_TAG_ID, tagId)
        }
        return PendingIntent.getBroadcast(
            context,
            ChronoAlarmReceiver.timerNotificationId(timerRunId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildEarlyAlertPendingIntent(
        scheduleId: String,
        label: String,
        eventTimeText: String,
        isSnoozed: Boolean,
        tagId: String = ""
    ): PendingIntent {
        val intent = Intent(context, ChronoAlarmReceiver::class.java).apply {
            action = ChronoAlarmReceiver.ACTION_EARLY_ALERT
            putExtra(ChronoAlarmReceiver.EXTRA_ALARM_ID, scheduleId)
            putExtra(ChronoAlarmReceiver.EXTRA_LABEL, label)
            putExtra(ChronoAlarmReceiver.EXTRA_EVENT_TIME, eventTimeText)
            putExtra(ChronoAlarmReceiver.EXTRA_IS_SNOOZED, isSnoozed)
            putExtra(ChronoAlarmReceiver.EXTRA_TAG_ID, tagId)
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
