package com.example.viewmodel

import com.example.data.ActiveTimerRun
import com.example.data.AlarmItem
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.TimerItem
import com.example.data.formatDurationSeconds
import com.example.data.formatTime12h
import java.util.Calendar
import java.util.UUID
import kotlin.math.ceil

/**
 * A chronological entry representing a timer tied to a schedule's exact start time
 * (e.g., 7:00 AM first, 7:30 AM second).
 */
data class ScheduledTimerEntry(
    val scheduleId: String,
    val timerId: String,
    val label: String,
    val timeMinutes: Long,
    val durationSeconds: Long,
    val sortOrder: Long,
    val fromSavedTimer: Boolean,
    val tagId: String = ""
) {
    val startSecondsOfDay: Long
        get() = timeMinutes.coerceIn(0L, 1439L) * 60L

    val endSecondsOfDay: Long
        get() = startSecondsOfDay + durationSeconds.coerceAtLeast(1L)
}

data class AutoTriggerPlan(
    val updatedActiveTimers: List<ActiveTimerRun>,
    val newlyStartedRuns: List<ActiveTimerRun>,
    val newlyTriggeredSlotKeys: Set<String>
)

data class BatchLaunchPlan(
    val updatedActiveTimers: List<ActiveTimerRun>,
    val newlyTriggeredSlotKeys: Set<String>,
    val startedNowCount: Int,
    val armedUpcomingRuns: List<ActiveTimerRun>
)

/**
 * Pure-Kotlin planner that synchronizes Multi-Timer execution with schedule start times.
 *
 * Key behavior:
 * - Schedule-linked timers are always ordered chronologically by schedule start time
 *   (e.g., 07:00 AM first, 07:30 AM second).
 * - When the clock reaches a schedule's exact start time, its timer automatically starts
 *   in Multi-Timer with wall-clock-accurate remaining duration.
 * - If the app is opened partway through an active schedule slot (e.g. 07:05 for a 07:00–07:30 slot),
 *   it starts with the exact remaining seconds (25:00) so it finishes on time at 07:30 AM,
 *   right when the 07:30 AM timer automatically starts second.
 * - Each daily schedule slot auto-triggers at most once per day and respects manual dismissal.
 */
object ScheduledMultiTimerPlanner {

    fun currentSecondsOfDay(nowEpochMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = nowEpochMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY).toLong()
        val minute = cal.get(Calendar.MINUTE).toLong()
        val second = cal.get(Calendar.SECOND).toLong()
        return hour * 3600L + minute * 60L + second
    }

    fun slotKey(todayKey: String, scheduleId: String, timeMinutes: Long): String {
        return "$todayKey|$scheduleId|${timeMinutes.coerceIn(0L, 1439L)}"
    }

    /**
     * Resolves the linked ScheduleItem for a saved TimerItem using scheduleId first,
     * falling back to case-insensitive title match for legacy schedule timers without an ID.
     */
    fun resolveLinkedSchedule(
        timer: TimerItem,
        schedules: List<ScheduleItem>
    ): ScheduleItem? {
        if (timer.scheduleId.isNotBlank()) {
            val byId = schedules.firstOrNull { it.id == timer.scheduleId }
            if (byId != null) return byId
        }
        if (timer.fromSchedule && timer.label.isNotBlank()) {
            return schedules
                .filter { it.enabled && it.title.equals(timer.label, ignoreCase = true) }
                .minByOrNull { it.timeMinutes }
        }
        return null
    }

    /**
     * Orders saved timers so schedule-linked timers appear first in chronological order
     * (e.g., 7:00 AM before 7:30 AM), followed by manual timers in their existing order.
     */
    fun sortTimersChronologically(
        timers: List<TimerItem>,
        schedules: List<ScheduleItem>
    ): List<TimerItem> {
        val indexed = timers.withIndex().toList()
        return indexed.sortedWith(
            compareBy<IndexedValue<TimerItem>>(
                { item -> if (resolveLinkedSchedule(item.value, schedules) != null) 0 else 1 },
                { item -> resolveLinkedSchedule(item.value, schedules)?.timeMinutes ?: Long.MAX_VALUE },
                { item -> resolveLinkedSchedule(item.value, schedules)?.sortOrder ?: Long.MAX_VALUE },
                { item -> item.index }
            )
        ).map { it.value }
    }

    /**
     * Resolves which schedule Tag a TimerItem belongs to — via its linked ScheduleItem first,
     * falling back to matching its groupName against built-in or custom tags.
     */
    fun resolveTimerTagId(
        timer: TimerItem,
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag> = emptyList()
    ): String? {
        val linked = resolveLinkedSchedule(timer, schedules)
        if (linked != null && linked.tagId.isNotBlank()) {
            return linked.tagId
        }
        val group = timer.groupName.trim()
        if (group.isBlank()) return null
        val lower = group.lowercase()
        return when {
            lower == BuiltInTags.COLLEGE || lower == "college" -> BuiltInTags.COLLEGE
            lower == BuiltInTags.VACATION || lower == "vacation" -> BuiltInTags.VACATION
            lower == BuiltInTags.CALL_LIST || lower == "call list" || lower == "calllist" -> BuiltInTags.CALL_LIST
            else -> customTags.firstOrNull { tag ->
                tag.id.equals(group, ignoreCase = true) || tag.name.equals(group, ignoreCase = true)
            }?.id
        }
    }

    /**
     * Filters timers for a specific Tag (or returns all timers when tagFilter is null/blank),
     * always sorted chronologically by scheduled start time.
     */
    fun filterTimersByTag(
        timers: List<TimerItem>,
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag>,
        tagFilter: String?
    ): List<TimerItem> {
        val scoped = if (tagFilter.isNullOrBlank()) {
            timers
        } else {
            timers.filter { timer ->
                resolveTimerTagId(timer, schedules, customTags) == tagFilter
            }
        }
        return sortTimersChronologically(scoped, schedules)
    }

    /**
     * Builds the ordered daily auto-start timeline from saved schedule-linked timers and
     * (when enabled) all active schedules directly so 7:00 AM starts first and 7:30 AM second.
     * Optionally scoped to a single tagFilter (e.g. "college", "vacation", or a custom tag ID).
     */
    fun buildScheduledTimeline(
        timers: List<TimerItem>,
        schedules: List<ScheduleItem>,
        includeUnlinkedSchedules: Boolean,
        nowEpochMillis: Long,
        todayKey: String,
        tagFilter: String? = null
    ): List<ScheduledTimerEntry> {
        val normalizedTag = tagFilter?.takeIf { it.isNotBlank() }
        val eligibleSchedules = schedules.filter { item ->
            item.enabled &&
                item.id.isNotBlank() &&
                !item.isExpired(nowEpochMillis) &&
                !item.isCompletedToday(todayKey) &&
                (normalizedTag == null || item.tagId == normalizedTag)
        }
        if (eligibleSchedules.isEmpty()) return emptyList()

        val eligibleById = eligibleSchedules.associateBy { it.id }
        val entriesByScheduleId = linkedMapOf<String, ScheduledTimerEntry>()

        // 1. Saved timers linked to an eligible schedule
        timers.forEach { timer ->
            val linked = resolveLinkedSchedule(timer, eligibleSchedules) ?: return@forEach
            val schedule = eligibleById[linked.id] ?: return@forEach
            if (schedule.id !in entriesByScheduleId) {
                entriesByScheduleId[schedule.id] = ScheduledTimerEntry(
                    scheduleId = schedule.id,
                    timerId = timer.id.ifBlank { "schedule_${schedule.id}" },
                    label = timer.label.ifBlank { schedule.title },
                    timeMinutes = schedule.timeMinutes.coerceIn(0L, 1439L),
                    durationSeconds = timer.durationSeconds.coerceIn(1L, 86400L),
                    sortOrder = schedule.sortOrder,
                    fromSavedTimer = true,
                    tagId = schedule.tagId
                )
            }
        }

        // 2. Direct enabled schedules (even if the user hasn't tapped "Auto from Schedule" yet)
        if (includeUnlinkedSchedules) {
            eligibleSchedules.forEach { schedule ->
                if (schedule.id !in entriesByScheduleId) {
                    entriesByScheduleId[schedule.id] = ScheduledTimerEntry(
                        scheduleId = schedule.id,
                        timerId = "schedule_${schedule.id}",
                        label = schedule.title.ifBlank { "Scheduled Timer" },
                        timeMinutes = schedule.timeMinutes.coerceIn(0L, 1439L),
                        durationSeconds = (schedule.durationMinutes * 60L).coerceIn(1L, 86400L),
                        sortOrder = schedule.sortOrder,
                        fromSavedTimer = false,
                        tagId = schedule.tagId
                    )
                }
            }
        }

        return entriesByScheduleId.values.sortedWith(
            compareBy<ScheduledTimerEntry>(
                { it.timeMinutes },
                { it.sortOrder },
                { it.label.lowercase() }
            )
        )
    }

    /**
     * Evaluates whether any waiting or scheduled timer should start automatically at the
     * current wall-clock time.
     */
    fun evaluateAutoTriggers(
        timeline: List<ScheduledTimerEntry>,
        activeTimers: List<ActiveTimerRun>,
        triggeredSlotKeys: Set<String>,
        dismissedSlotKeys: Set<String>,
        autoStartUnqueuedEntries: Boolean,
        nowSecondsOfDay: Long,
        nowEpochMillis: Long,
        todayKey: String,
        runIdGenerator: () -> String = { UUID.randomUUID().toString() }
    ): AutoTriggerPlan {
        val timelineByScheduleId = timeline.associateBy { it.scheduleId }
        val newlyStarted = mutableListOf<ActiveTimerRun>()
        val newlyTriggered = mutableSetOf<String>()

        // Step 1: Sync and promote any waitingForSchedule runs whose start time has arrived.
        val updatedExisting = activeTimers.map { run ->
            if (!run.waitingForSchedule || run.finished) {
                run
            } else {
                val syncedEntry = run.scheduleId.takeIf { it.isNotBlank() }?.let { timelineByScheduleId[it] }
                val effectiveTimeMinutes = syncedEntry?.timeMinutes ?: run.scheduledTimeMinutes
                val effectiveTotalSeconds = syncedEntry?.durationSeconds ?: run.totalSeconds
                val effectiveLabel = syncedEntry?.label ?: run.label

                if (effectiveTimeMinutes == null) {
                    run
                } else {
                    val startSec = effectiveTimeMinutes.coerceIn(0L, 1439L) * 60L
                    val endSec = startSec + effectiveTotalSeconds.coerceAtLeast(1L)
                    val key = if (run.scheduleId.isNotBlank()) {
                        slotKey(todayKey, run.scheduleId, effectiveTimeMinutes)
                    } else {
                        run.slotKey
                    }

                    if (nowSecondsOfDay in startSec until endSec) {
                        val remaining = (endSec - nowSecondsOfDay).coerceIn(1L, effectiveTotalSeconds.coerceAtLeast(1L))
                        val promoted = run.copy(
                            label = effectiveLabel,
                            totalSeconds = effectiveTotalSeconds,
                            remainingSeconds = remaining,
                            running = true,
                            finished = false,
                            scheduledTimeMinutes = effectiveTimeMinutes,
                            waitingForSchedule = false,
                            autoStarted = true,
                            targetEndEpochMillis = nowEpochMillis + remaining * 1000L,
                            slotKey = key
                        )
                        newlyStarted.add(promoted)
                        if (key.isNotBlank()) newlyTriggered.add(key)
                        promoted
                    } else {
                        // Keep metadata synchronized if the user edited the schedule while waiting
                        run.copy(
                            label = effectiveLabel,
                            totalSeconds = effectiveTotalSeconds,
                            remainingSeconds = effectiveTotalSeconds,
                            scheduledTimeMinutes = effectiveTimeMinutes,
                            slotKey = key
                        )
                    }
                }
            }
        }

        // Step 2: Auto-start any timeline entry whose window [startSec, endSec) is active right now.
        val additionalRuns = mutableListOf<ActiveTimerRun>()
        if (autoStartUnqueuedEntries) {
            for (entry in timeline) {
                val startSec = entry.startSecondsOfDay
                val endSec = entry.endSecondsOfDay
                if (nowSecondsOfDay !in startSec until endSec) continue

                val key = slotKey(todayKey, entry.scheduleId, entry.timeMinutes)
                if (key in triggeredSlotKeys || key in newlyTriggered || key in dismissedSlotKeys) {
                    continue
                }

                val alreadyPresent = updatedExisting.any { existing ->
                    !existing.finished && (
                        (existing.scheduleId.isNotBlank() && existing.scheduleId == entry.scheduleId) ||
                            (existing.slotKey.isNotBlank() && existing.slotKey == key)
                        )
                }
                if (alreadyPresent) {
                    newlyTriggered.add(key)
                    continue
                }

                val remaining = (endSec - nowSecondsOfDay).coerceIn(1L, entry.durationSeconds)
                val startedRun = ActiveTimerRun(
                    runId = runIdGenerator(),
                    timerId = entry.timerId,
                    label = entry.label,
                    totalSeconds = entry.durationSeconds,
                    remainingSeconds = remaining,
                    running = true,
                    finished = false,
                    scheduleId = entry.scheduleId,
                    tagId = entry.tagId,
                    scheduledTimeMinutes = entry.timeMinutes,
                    waitingForSchedule = false,
                    autoStarted = true,
                    targetEndEpochMillis = nowEpochMillis + remaining * 1000L,
                    slotKey = key
                )
                additionalRuns.add(startedRun)
                newlyStarted.add(startedRun)
                newlyTriggered.add(key)
            }
        }

        val combined = sortActiveRuns(updatedExisting + additionalRuns)
        return AutoTriggerPlan(
            updatedActiveTimers = combined,
            newlyStartedRuns = newlyStarted,
            newlyTriggeredSlotKeys = newlyTriggered
        )
    }

    /**
     * Plans a 1-click batch launch ("Run Selected" / "Run All"):
     * - Upcoming schedule-linked timers are queued in chronological order (7:00 AM first, 7:30 AM second)
     *   and automatically start when their exact schedule time arrives.
     * - Currently active schedule-linked timers start immediately with wall-clock-synced remaining time.
     * - Manual timers or already-passed schedule timers start immediately.
     */
    fun planBatchLaunch(
        timersToLaunch: List<TimerItem>,
        schedules: List<ScheduleItem>,
        existingActiveTimers: List<ActiveTimerRun>,
        nowSecondsOfDay: Long,
        nowEpochMillis: Long,
        todayKey: String,
        customTags: List<CustomTag> = emptyList(),
        runIdGenerator: () -> String = { UUID.randomUUID().toString() }
    ): BatchLaunchPlan {
        val sortedTimers = sortTimersChronologically(timersToLaunch, schedules)
        val newlyCreated = mutableListOf<ActiveTimerRun>()
        val newlyTriggered = mutableSetOf<String>()
        val armedUpcoming = mutableListOf<ActiveTimerRun>()
        var startedNowCount = 0

        for (timer in sortedTimers) {
            val linked = resolveLinkedSchedule(timer, schedules)
                ?.takeIf { it.enabled && !it.isExpired(nowEpochMillis) }
            val resolvedTag = linked?.tagId ?: resolveTimerTagId(timer, schedules, customTags).orEmpty()
            val duration = timer.durationSeconds.coerceAtLeast(1L)

            if (linked != null) {
                val startSec = linked.timeMinutes.coerceIn(0L, 1439L) * 60L
                val endSec = startSec + duration
                val key = slotKey(todayKey, linked.id, linked.timeMinutes)

                // Avoid duplicating an already active or waiting card for the same schedule
                val duplicateExists = (existingActiveTimers + newlyCreated).any { existing ->
                    !existing.finished && (
                        (existing.scheduleId.isNotBlank() && existing.scheduleId == linked.id) ||
                            (timer.id.isNotBlank() && existing.timerId == timer.id)
                        )
                }
                if (duplicateExists) continue

                when {
                    nowSecondsOfDay < startSec -> {
                        val armed = ActiveTimerRun(
                            runId = runIdGenerator(),
                            timerId = timer.id,
                            label = timer.label,
                            totalSeconds = duration,
                            remainingSeconds = duration,
                            running = false,
                            finished = false,
                            scheduleId = linked.id,
                            tagId = resolvedTag,
                            scheduledTimeMinutes = linked.timeMinutes.coerceIn(0L, 1439L),
                            waitingForSchedule = true,
                            autoStarted = false,
                            targetEndEpochMillis = null,
                            slotKey = key
                        )
                        newlyCreated.add(armed)
                        armedUpcoming.add(armed)
                    }

                    nowSecondsOfDay in startSec until endSec -> {
                        val remaining = (endSec - nowSecondsOfDay).coerceIn(1L, duration)
                        val active = ActiveTimerRun(
                            runId = runIdGenerator(),
                            timerId = timer.id,
                            label = timer.label,
                            totalSeconds = duration,
                            remainingSeconds = remaining,
                            running = true,
                            finished = false,
                            scheduleId = linked.id,
                            tagId = resolvedTag,
                            scheduledTimeMinutes = linked.timeMinutes.coerceIn(0L, 1439L),
                            waitingForSchedule = false,
                            autoStarted = false,
                            targetEndEpochMillis = nowEpochMillis + remaining * 1000L,
                            slotKey = key
                        )
                        newlyCreated.add(active)
                        newlyTriggered.add(key)
                        startedNowCount++
                    }

                    else -> {
                        val active = ActiveTimerRun(
                            runId = runIdGenerator(),
                            timerId = timer.id,
                            label = timer.label,
                            totalSeconds = duration,
                            remainingSeconds = duration,
                            running = true,
                            finished = false,
                            scheduleId = linked.id,
                            tagId = resolvedTag,
                            scheduledTimeMinutes = linked.timeMinutes.coerceIn(0L, 1439L),
                            waitingForSchedule = false,
                            autoStarted = false,
                            targetEndEpochMillis = nowEpochMillis + duration * 1000L,
                            slotKey = ""
                        )
                        newlyCreated.add(active)
                        startedNowCount++
                    }
                }
            } else {
                val active = ActiveTimerRun(
                    runId = runIdGenerator(),
                    timerId = timer.id,
                    label = timer.label,
                    totalSeconds = duration,
                    remainingSeconds = duration,
                    running = true,
                    finished = false,
                    tagId = resolvedTag,
                    targetEndEpochMillis = nowEpochMillis + duration * 1000L
                )
                newlyCreated.add(active)
                startedNowCount++
            }
        }

        val combined = sortActiveRuns(existingActiveTimers + newlyCreated)
        return BatchLaunchPlan(
            updatedActiveTimers = combined,
            newlyTriggeredSlotKeys = newlyTriggered,
            startedNowCount = startedNowCount,
            armedUpcomingRuns = armedUpcoming
        )
    }

    /**
     * Advances running timers using wall-clock targetEndEpochMillis (preventing drift if the
     * device sleeps) and returns updated runs plus any runs that just finished.
     */
    fun tickRunningTimers(
        activeTimers: List<ActiveTimerRun>,
        nowEpochMillis: Long
    ): Pair<List<ActiveTimerRun>, List<ActiveTimerRun>> {
        val justFinished = mutableListOf<ActiveTimerRun>()
        val updated = activeTimers.map { run ->
            if (run.running && !run.finished && !run.waitingForSchedule) {
                val nextRemaining = if (run.targetEndEpochMillis != null) {
                    val diffMs = run.targetEndEpochMillis - nowEpochMillis
                    if (diffMs <= 0L) 0L else ceil(diffMs / 1000.0).toLong()
                } else {
                    (run.remainingSeconds - 1L).coerceAtLeast(0L)
                }

                if (nextRemaining <= 0L) {
                    val done = run.copy(
                        remainingSeconds = 0L,
                        running = false,
                        finished = true,
                        targetEndEpochMillis = null
                    )
                    justFinished.add(done)
                    done
                } else {
                    run.copy(
                        remainingSeconds = nextRemaining,
                        targetEndEpochMillis = run.targetEndEpochMillis ?: (nowEpochMillis + nextRemaining * 1000L)
                    )
                }
            } else {
                run
            }
        }
        return updated to justFinished
    }

    /**
     * Keeps active multi-timer cards neatly ordered:
     * 1. Running / Paused timers (scheduled ones in chronological order, e.g. 7:00 before 7:30)
     * 2. Waiting-for-schedule timers in chronological order (e.g. 7:00 first, 7:30 second)
     * 3. Completed timers at the bottom
     */
    fun sortActiveRuns(runs: List<ActiveTimerRun>): List<ActiveTimerRun> {
        return runs.withIndex().sortedWith(
            compareBy<IndexedValue<ActiveTimerRun>>(
                { item ->
                    when {
                        item.value.finished -> 2
                        item.value.waitingForSchedule -> 1
                        else -> 0
                    }
                },
                { item -> item.value.scheduledTimeMinutes ?: Long.MAX_VALUE },
                { item -> item.index }
            )
        ).map { it.value }
    }

    /**
     * Human-readable live status label relative to the schedule's start and end window.
     */
    fun scheduleStatusLabel(
        timeMinutes: Long,
        durationSeconds: Long,
        nowSecondsOfDay: Long
    ): String {
        val startSec = timeMinutes.coerceIn(0L, 1439L) * 60L
        val endSec = startSec + durationSeconds.coerceAtLeast(1L)
        return when {
            nowSecondsOfDay < startSec -> {
                val diff = startSec - nowSecondsOfDay
                val hours = diff / 3600L
                val mins = (diff % 3600L) / 60L
                val secs = diff % 60L
                when {
                    hours > 0L -> "Starts in ${hours}h ${mins}m"
                    mins > 0L -> "Starts in ${mins}m ${secs}s"
                    else -> "Starts in ${secs}s"
                }
            }

            nowSecondsOfDay in startSec until endSec -> "Active slot now"
            else -> "Next ${formatTime12h(timeMinutes)} tomorrow"
        }
    }

    /**
     * Stable alert ID used to deduplicate foreground ticker ringing and background AlarmManager broadcasts.
     */
    fun alertIdFor(run: ActiveTimerRun): String =
        run.scheduleId.ifBlank { run.runId }

    data class PlannedOsTimerAlarm(
        val alertId: String,
        val label: String,
        val triggerAtMillis: Long
    )

    /**
     * Computes exact wall-clock OS AlarmManager triggers for:
     * 1. Every currently running timer (manual or schedule-linked), and
     * 2. Today's upcoming schedule-linked timers (when auto-start is enabled and not paused/dismissed),
     *    so a 30-minute timer still rings and vibrates right on time even if the screen is off.
     */
    fun computeOsTimerAlarms(
        activeTimers: List<ActiveTimerRun>,
        timeline: List<ScheduledTimerEntry>,
        autoStartEnabled: Boolean,
        dismissedSlotKeys: Set<String>,
        nowSecondsOfDay: Long,
        nowEpochMillis: Long,
        todayKey: String
    ): List<PlannedOsTimerAlarm> {
        val plannedById = linkedMapOf<String, PlannedOsTimerAlarm>()
        val controlledScheduleIds = mutableSetOf<String>()

        // 1. All currently running timers
        activeTimers.forEach { run ->
            if (run.scheduleId.isNotBlank()) {
                controlledScheduleIds.add(run.scheduleId)
            }
            if (run.running && !run.finished && !run.waitingForSchedule) {
                val endMillis = run.targetEndEpochMillis
                    ?: (nowEpochMillis + run.remainingSeconds.coerceAtLeast(1L) * 1000L)
                if (endMillis > nowEpochMillis) {
                    val id = alertIdFor(run)
                    plannedById[id] = PlannedOsTimerAlarm(
                        alertId = id,
                        label = run.label,
                        triggerAtMillis = endMillis
                    )
                }
            }
        }

        // 2. Upcoming/waiting schedule-linked timers today (not paused, not dismissed, not finished)
        if (autoStartEnabled) {
            timeline.forEach { entry ->
                val key = slotKey(todayKey, entry.scheduleId, entry.timeMinutes)
                if (key in dismissedSlotKeys) return@forEach

                // If user has an in-app card for this schedule that is paused or finished, do not re-arm OS alarm
                val existingCard = activeTimers.firstOrNull { it.scheduleId == entry.scheduleId }
                if (existingCard != null && (!existingCard.waitingForSchedule)) {
                    return@forEach
                }

                val secondsUntilEnd = entry.endSecondsOfDay - nowSecondsOfDay
                if (secondsUntilEnd > 0L) {
                    val endMillis = nowEpochMillis + secondsUntilEnd * 1000L
                    plannedById.putIfAbsent(
                        entry.scheduleId,
                        PlannedOsTimerAlarm(
                            alertId = entry.scheduleId,
                            label = entry.label,
                            triggerAtMillis = endMillis
                        )
                    )
                }
            }
        }

        // Also cover explicitly armed waitingForSchedule cards even if global auto-start is toggled off
        activeTimers.forEach { run ->
            if (run.waitingForSchedule && !run.finished && run.scheduledTimeMinutes != null) {
                val endSec = run.scheduledTimeMinutes.coerceIn(0L, 1439L) * 60L + run.totalSeconds.coerceAtLeast(1L)
                val secondsUntilEnd = endSec - nowSecondsOfDay
                if (secondsUntilEnd > 0L) {
                    val id = alertIdFor(run)
                    plannedById.putIfAbsent(
                        id,
                        PlannedOsTimerAlarm(
                            alertId = id,
                            label = run.label,
                            triggerAtMillis = nowEpochMillis + secondsUntilEnd * 1000L
                        )
                    )
                }
            }
        }

        return plannedById.values.toList()
    }

    data class TimerStatusNotificationSummary(
        val title: String,
        val body: String,
        val countdownEndEpochMillis: Long?
    )

    /**
     * Finds the soonest enabled alarm from the current minute of day (wrapping past midnight).
     */
    fun findNextUpcomingAlarm(
        alarms: List<AlarmItem>,
        nowMinutesOfDay: Long
    ): AlarmItem? {
        val enabled = alarms.filter { it.enabled }
        if (enabled.isEmpty()) return null
        val safeNow = nowMinutesOfDay.coerceIn(0L, 1439L)
        return enabled.minByOrNull { alarm ->
            val alarmMin = alarm.timeMinutes.coerceIn(0L, 1439L)
            ((alarmMin - safeNow) + 1440L) % 1440L
        }
    }

    /**
     * Builds the concise status bar notification summary for active, paused, or upcoming scheduled timers.
     * Returns null when there are no active or upcoming timers to show.
     */
    fun summarizeTimerStatusNotification(
        activeTimers: List<ActiveTimerRun>,
        timeline: List<ScheduledTimerEntry>,
        autoStartEnabled: Boolean,
        nowSecondsOfDay: Long,
        nowEpochMillis: Long
    ): TimerStatusNotificationSummary? {
        val running = activeTimers.filter { it.running && !it.finished && !it.waitingForSchedule }
        if (running.isNotEmpty()) {
            val soonest = running.minByOrNull { run ->
                run.targetEndEpochMillis ?: (nowEpochMillis + run.remainingSeconds.coerceAtLeast(1L) * 1000L)
            } ?: running.first()
            val endMillis = soonest.targetEndEpochMillis
                ?: (nowEpochMillis + soonest.remainingSeconds.coerceAtLeast(1L) * 1000L)
            val waitingCount = activeTimers.count { it.waitingForSchedule && !it.finished }
            val body = when {
                running.size > 1 -> "${running.size} timers running in Multi-Timer"
                waitingCount > 0 -> "Counting down • $waitingCount scheduled next"
                else -> "Counting down in Multi-Timer"
            }
            return TimerStatusNotificationSummary(
                title = "Timer • ${soonest.label}",
                body = body,
                countdownEndEpochMillis = endMillis
            )
        }

        val waitingRuns = activeTimers
            .filter { it.waitingForSchedule && !it.finished && it.scheduledTimeMinutes != null }
            .sortedBy { it.scheduledTimeMinutes }
        if (waitingRuns.isNotEmpty()) {
            val next = waitingRuns.first()
            val timeText = formatTime12h(next.scheduledTimeMinutes ?: 0L)
            val extra = if (waitingRuns.size > 1) " (+${waitingRuns.size - 1} more)" else ""
            return TimerStatusNotificationSummary(
                title = "Next Timer • $timeText",
                body = "${next.label}$extra • auto-starts on schedule",
                countdownEndEpochMillis = null
            )
        }

        val paused = activeTimers.filter { !it.running && !it.finished && !it.waitingForSchedule }
        if (paused.isNotEmpty()) {
            val first = paused.first()
            val extra = if (paused.size > 1) " (+${paused.size - 1} more)" else ""
            return TimerStatusNotificationSummary(
                title = "Timer Paused • ${first.label}",
                body = "${formatDurationSeconds(first.remainingSeconds)} remaining$extra",
                countdownEndEpochMillis = null
            )
        }

        if (autoStartEnabled) {
            val upcoming = timeline.filter { it.startSecondsOfDay > nowSecondsOfDay }
            if (upcoming.isNotEmpty()) {
                val next = upcoming.first()
                val timeText = formatTime12h(next.timeMinutes)
                val extra = if (upcoming.size > 1) " (+${upcoming.size - 1} more)" else ""
                return TimerStatusNotificationSummary(
                    title = "Next Timer • $timeText",
                    body = "${next.label}$extra • auto-starts on schedule",
                    countdownEndEpochMillis = null
                )
            }
        }

        return null
    }
}
