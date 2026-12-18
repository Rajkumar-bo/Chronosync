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
import java.util.Locale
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
    val armedUpcomingRuns: List<ActiveTimerRun>,
    val skippedPastCount: Int = 0,
    val skippedScheduleIds: List<String> = emptyList()
)

data class DisplayTimelinePartition(
    val upcomingOrActive: List<ScheduledTimerEntry>,
    val skippedEarlierToday: List<ScheduledTimerEntry>
)

/**
 * Pure-Kotlin planner that synchronizes Multi-Timer execution with schedule start times.
 *
 * Key behavior:
 * - Strictly isolates schedules and timers per Tag (using canonical tag resolution matching SchedulesScreen).
 * - Schedule-linked timers are always ordered chronologically by schedule start time
 *   (e.g., 07:00 AM first, 07:30 AM second).
 * - When auto-start is enabled late in the day (e.g. at 09:15 AM with 08:00, 09:00, and 10:00 schedules),
 *   minStartSecondsOfDay skips already-late/past slots (08:00, 09:00) and starts from the next upcoming slot (10:00).
 * - When the clock reaches an armed schedule's exact start time, its timer automatically starts
 *   in Multi-Timer with wall-clock-accurate remaining duration.
 * - Each daily schedule slot auto-triggers at most once per day and respects manual dismissal.
 */
object ScheduledMultiTimerPlanner {

    const val AUTO_START_GRACE_SECONDS = 60L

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

    private fun normalizeTagKey(raw: String): String =
        raw.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

    /**
     * Resolves any tag ID, tag display name, or AI-imported tag alias (e.g. "dstl put", "College")
     * to its canonical tag ID so Multi-Timer tag scoping matches SchedulesScreen 100%.
     */
    fun canonicalTagId(
        rawTagIdOrName: String?,
        customTags: List<CustomTag> = emptyList()
    ): String? {
        val trimmed = rawTagIdOrName?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase(Locale.US)
        val norm = normalizeTagKey(trimmed)
        return when {
            lower == BuiltInTags.COLLEGE || norm == "college" -> BuiltInTags.COLLEGE
            lower == BuiltInTags.VACATION || norm == "vacation" -> BuiltInTags.VACATION
            lower == BuiltInTags.CALL_LIST || norm == "calllist" -> BuiltInTags.CALL_LIST
            else -> {
                val matchedCustom = customTags.firstOrNull { tag ->
                    tag.id.equals(trimmed, ignoreCase = true) ||
                        tag.name.trim().equals(trimmed, ignoreCase = true) ||
                        (norm.isNotEmpty() && (
                            normalizeTagKey(tag.id) == norm ||
                                normalizeTagKey(tag.name) == norm
                            ))
                }
                matchedCustom?.id ?: trimmed
            }
        }
    }

    /**
     * Strict canonical tag comparison (handles Firestore ID vs AI-pasted tag name aliases cleanly).
     * When targetTagId is null/blank, returns true (All Tags overview).
     */
    fun matchesTag(
        rawTagIdOrName: String?,
        targetTagId: String?,
        customTags: List<CustomTag> = emptyList()
    ): Boolean {
        val target = targetTagId?.trim().orEmpty()
        if (target.isEmpty()) return true
        val canonicalTarget = canonicalTagId(target, customTags) ?: return false
        val canonicalCandidate = canonicalTagId(rawTagIdOrName, customTags) ?: return false
        return canonicalCandidate.equals(canonicalTarget, ignoreCase = true)
    }

    /**
     * Resolves the linked ScheduleItem for a saved TimerItem using STRICT scheduleId lookup first.
     * Never falls back to cross-tag title matching when scheduleId is present (preventing a timer
     * from another tag from hijacking an identically titled schedule in the current tag).
     */
    fun resolveLinkedSchedule(
        timer: TimerItem,
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag> = emptyList()
    ): ScheduleItem? {
        if (timer.scheduleId.isNotBlank()) {
            return schedules.firstOrNull { it.id == timer.scheduleId }
        }
        if (timer.fromSchedule && timer.label.isNotBlank()) {
            val timerGroupTag = canonicalTagId(timer.groupName, customTags)
            return schedules
                .filter { item ->
                    item.enabled &&
                        item.title.equals(timer.label, ignoreCase = true) &&
                        (timerGroupTag == null || matchesTag(item.tagId, timerGroupTag, customTags))
                }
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
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag> = emptyList()
    ): List<TimerItem> {
        val indexed = timers.withIndex().toList()
        return indexed.sortedWith(
            compareBy<IndexedValue<TimerItem>>(
                { item -> if (resolveLinkedSchedule(item.value, schedules, customTags) != null) 0 else 1 },
                { item -> resolveLinkedSchedule(item.value, schedules, customTags)?.timeMinutes ?: Long.MAX_VALUE },
                { item -> resolveLinkedSchedule(item.value, schedules, customTags)?.sortOrder ?: Long.MAX_VALUE },
                { item -> item.index }
            )
        ).map { it.value }
    }

    /**
     * Resolves which canonical schedule Tag a TimerItem belongs to — via its linked ScheduleItem first,
     * falling back to matching its groupName against built-in or custom tags.
     */
    fun resolveTimerTagId(
        timer: TimerItem,
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag> = emptyList()
    ): String? {
        val linked = resolveLinkedSchedule(timer, schedules, customTags)
        if (linked != null && linked.tagId.isNotBlank()) {
            return canonicalTagId(linked.tagId, customTags)
        }
        return canonicalTagId(timer.groupName, customTags)
    }

    /**
     * Filters timers strictly for a specific Tag (or returns all timers when tagFilter is null/blank),
     * always sorted chronologically by scheduled start time.
     */
    fun filterTimersByTag(
        timers: List<TimerItem>,
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag>,
        tagFilter: String?
    ): List<TimerItem> {
        val normalizedTarget = tagFilter?.takeIf { it.isNotBlank() }
        val scoped = if (normalizedTarget == null) {
            timers
        } else {
            timers.filter { timer ->
                val resolvedTag = resolveTimerTagId(timer, schedules, customTags)
                resolvedTag != null && matchesTag(resolvedTag, normalizedTarget, customTags)
            }
        }
        return sortTimersChronologically(scoped, schedules, customTags)
    }

    /**
     * Builds the ordered daily auto-start timeline strictly for the specified tagFilter
     * (or all tags when tagFilter is null/blank).
     * Uses canonical tag matching so custom tags and built-in tags never leak into each other.
     */
    fun buildScheduledTimeline(
        timers: List<TimerItem>,
        schedules: List<ScheduleItem>,
        includeUnlinkedSchedules: Boolean,
        nowEpochMillis: Long,
        todayKey: String,
        tagFilter: String? = null,
        customTags: List<CustomTag> = emptyList(),
        todayWeekdayIso: Int = com.example.data.todayWeekdayIso(nowEpochMillis)
    ): List<ScheduledTimerEntry> {
        val normalizedTag = tagFilter?.takeIf { it.isNotBlank() }
        val eligibleSchedules = schedules.filter { item ->
            item.enabled &&
                item.id.isNotBlank() &&
                item.runsOnDay(todayWeekdayIso) &&
                !item.isExpired(nowEpochMillis) &&
                !item.isCompletedToday(todayKey) &&
                (normalizedTag == null || matchesTag(item.tagId, normalizedTag, customTags))
        }
        if (eligibleSchedules.isEmpty()) return emptyList()

        val eligibleById = eligibleSchedules.associateBy { it.id }
        val entriesByScheduleId = linkedMapOf<String, ScheduledTimerEntry>()

        // 1. Saved timers strictly linked to an eligible schedule in this tag
        timers.forEach { timer ->
            val linked = resolveLinkedSchedule(timer, eligibleSchedules, customTags) ?: return@forEach
            val schedule = eligibleById[linked.id] ?: return@forEach
            if (schedule.id !in entriesByScheduleId) {
                val resolvedTag = canonicalTagId(schedule.tagId, customTags) ?: schedule.tagId
                entriesByScheduleId[schedule.id] = ScheduledTimerEntry(
                    scheduleId = schedule.id,
                    timerId = timer.id.ifBlank { "schedule_${schedule.id}" },
                    label = schedule.title.ifBlank { timer.label },
                    timeMinutes = schedule.timeMinutes.coerceIn(0L, 1439L),
                    durationSeconds = (schedule.durationMinutes * 60L).coerceIn(1L, 86400L),
                    sortOrder = schedule.sortOrder,
                    fromSavedTimer = true,
                    tagId = resolvedTag
                )
            }
        }

        // 2. Direct enabled schedules in this tag (even before tapping Sync)
        if (includeUnlinkedSchedules) {
            eligibleSchedules.forEach { schedule ->
                if (schedule.id !in entriesByScheduleId) {
                    val resolvedTag = canonicalTagId(schedule.tagId, customTags) ?: schedule.tagId
                    entriesByScheduleId[schedule.id] = ScheduledTimerEntry(
                        scheduleId = schedule.id,
                        timerId = "schedule_${schedule.id}",
                        label = schedule.title.ifBlank { "Scheduled Timer" },
                        timeMinutes = schedule.timeMinutes.coerceIn(0L, 1439L),
                        durationSeconds = (schedule.durationMinutes * 60L).coerceIn(1L, 86400L),
                        sortOrder = schedule.sortOrder,
                        fromSavedTimer = false,
                        tagId = resolvedTag
                    )
                }
            }
        }

        return entriesByScheduleId.values.sortedWith(
            compareBy<ScheduledTimerEntry>(
                { it.timeMinutes },
                { it.sortOrder },
                { it.label.lowercase(Locale.US) }
            )
        )
    }

    /**
     * Partitions a tag's timeline for display so upcoming schedules starting from now (e.g. 10:00 AM)
     * appear FIRST as #1, while earlier passed/late schedules (e.g. 8:00 AM, 9:00 AM) are separated cleanly.
     */
    fun partitionTimelineForDisplay(
        timeline: List<ScheduledTimerEntry>,
        activeTimers: List<ActiveTimerRun>,
        nowSecondsOfDay: Long,
        minStartSecondsOfDay: Long? = null
    ): DisplayTimelinePartition {
        val cutoff = minStartSecondsOfDay ?: (nowSecondsOfDay - AUTO_START_GRACE_SECONDS).coerceAtLeast(0L)
        val runningScheduleIds = activeTimers
            .filter { !it.finished && (it.running || it.waitingForSchedule) && it.scheduleId.isNotBlank() }
            .map { it.scheduleId }
            .toSet()

        val upcomingOrActive = mutableListOf<ScheduledTimerEntry>()
        val skippedEarlier = mutableListOf<ScheduledTimerEntry>()
        timeline.forEach { entry ->
            if (entry.scheduleId in runningScheduleIds || entry.startSecondsOfDay >= cutoff) {
                upcomingOrActive.add(entry)
            } else {
                skippedEarlier.add(entry)
            }
        }
        return DisplayTimelinePartition(
            upcomingOrActive = upcomingOrActive,
            skippedEarlierToday = skippedEarlier
        )
    }

    /**
     * Evaluates whether any waiting or scheduled timer should start automatically at the
     * current wall-clock time.
     *
     * When [minStartSecondsOfDay] is provided (set when the user turns on Auto-Start at a given time,
     * e.g. 09:15 AM), any schedule whose start time is earlier than [minStartSecondsOfDay] (e.g. 08:00
     * and 09:00) is skipped so auto-start begins cleanly from the next upcoming schedule (e.g. 10:00).
     */
    fun isScheduledTimerRun(run: ActiveTimerRun): Boolean =
        run.scheduleId.isNotBlank() || run.waitingForSchedule || run.autoStarted

    /**
     * Separates [activeTimers] into (kept, removed) by removing every scheduled timer run
     * (running, paused, waiting, or finished) belonging to any tag OTHER than [keepTagId].
     */
    fun stripOtherTagsScheduledRuns(
        activeTimers: List<ActiveTimerRun>,
        keepTagId: String,
        customTags: List<CustomTag> = emptyList()
    ): Pair<List<ActiveTimerRun>, List<ActiveTimerRun>> {
        val kept = mutableListOf<ActiveTimerRun>()
        val removed = mutableListOf<ActiveTimerRun>()
        activeTimers.forEach { run ->
            val belongsToKeepTag = run.tagId.isNotBlank() && matchesTag(run.tagId, keepTagId, customTags)
            if (isScheduledTimerRun(run) && !belongsToKeepTag) {
                removed.add(run)
            } else {
                kept.add(run)
            }
        }
        return kept to removed
    }

    /**
     * Separates [activeTimers] into (kept, removed) by stopping & clearing all scheduled/waiting/auto-started
     * runs for [targetTagId] (or all scheduled runs when [targetTagId] is null/blank).
     */
    fun stripTagScheduledRuns(
        activeTimers: List<ActiveTimerRun>,
        targetTagId: String?,
        customTags: List<CustomTag> = emptyList()
    ): Pair<List<ActiveTimerRun>, List<ActiveTimerRun>> {
        val kept = mutableListOf<ActiveTimerRun>()
        val removed = mutableListOf<ActiveTimerRun>()
        activeTimers.forEach { run ->
            val matchesTarget = targetTagId.isNullOrBlank() ||
                (run.tagId.isNotBlank() && matchesTag(run.tagId, targetTagId, customTags))
            if (isScheduledTimerRun(run) && matchesTarget) {
                removed.add(run)
            } else {
                kept.add(run)
            }
        }
        return kept to removed
    }

    fun evaluateAutoTriggers(
        timeline: List<ScheduledTimerEntry>,
        activeTimers: List<ActiveTimerRun>,
        triggeredSlotKeys: Set<String>,
        dismissedSlotKeys: Set<String>,
        autoStartUnqueuedEntries: Boolean,
        nowSecondsOfDay: Long,
        nowEpochMillis: Long,
        todayKey: String,
        minStartSecondsOfDay: Long? = null,
        isolatedTagId: String? = null,
        customTags: List<CustomTag> = emptyList(),
        runIdGenerator: () -> String = { UUID.randomUUID().toString() }
    ): AutoTriggerPlan {
        val timelineByScheduleId = timeline.associateBy { it.scheduleId }
        val newlyStarted = mutableListOf<ActiveTimerRun>()
        val newlyTriggered = mutableSetOf<String>()

        // Step 1: Sync and promote any waitingForSchedule runs whose start time has arrived
        // (strictly respecting isolatedTagId so other tags NEVER promote while focused on one tag).
        val updatedExisting = activeTimers.map { run ->
            if (!run.waitingForSchedule || run.finished) {
                run
            } else if (!isolatedTagId.isNullOrBlank() &&
                !(run.tagId.isNotBlank() && matchesTag(run.tagId, isolatedTagId, customTags))
            ) {
                run
            } else {
                val syncedEntry = run.scheduleId.takeIf { it.isNotBlank() }?.let { timelineByScheduleId[it] }
                val effectiveTimeMinutes = syncedEntry?.timeMinutes ?: run.scheduledTimeMinutes
                val effectiveTotalSeconds = syncedEntry?.durationSeconds ?: run.totalSeconds
                val effectiveLabel = syncedEntry?.label ?: run.label
                val effectiveTagId = syncedEntry?.tagId?.takeIf { it.isNotBlank() } ?: run.tagId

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
                            tagId = effectiveTagId,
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
                            tagId = effectiveTagId,
                            scheduledTimeMinutes = effectiveTimeMinutes,
                            slotKey = key
                        )
                    }
                }
            }
        }

        // Step 2: Auto-start any timeline entry whose window [startSec, endSec) is active right now
        // AND whose start time is >= minStartSecondsOfDay (so late/past schedules are skipped).
        val additionalRuns = mutableListOf<ActiveTimerRun>()
        if (autoStartUnqueuedEntries) {
            for (entry in timeline) {
                val startSec = entry.startSecondsOfDay
                val endSec = entry.endSecondsOfDay
                if (minStartSecondsOfDay != null && startSec < minStartSecondsOfDay) {
                    continue
                }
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
     * - Upcoming schedule-linked timers (e.g. 10:00 AM) are queued in chronological order and
     *   automatically start when their exact schedule time arrives.
     * - Schedule-linked timers starting right now (within AUTO_START_GRACE_SECONDS) start immediately.
     * - Already-late / already-passed schedule-linked timers (e.g. 8:00 AM, 9:00 AM when it is 9:15+ AM)
     *   are SKIPPED instead of firing late; users can still start any single timer manually via its Play button.
     * - Manual timers (not linked to a schedule) start immediately.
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
        val sortedTimers = sortTimersChronologically(timersToLaunch, schedules, customTags)
        val newlyCreated = mutableListOf<ActiveTimerRun>()
        val newlyTriggered = mutableSetOf<String>()
        val armedUpcoming = mutableListOf<ActiveTimerRun>()
        val skippedScheduleIds = mutableListOf<String>()
        var startedNowCount = 0
        var skippedPastCount = 0
        val lateCutoffSec = (nowSecondsOfDay - AUTO_START_GRACE_SECONDS).coerceAtLeast(0L)

        for (timer in sortedTimers) {
            val linked = resolveLinkedSchedule(timer, schedules, customTags)
                ?.takeIf { it.enabled && !it.isExpired(nowEpochMillis) }
            val resolvedTag = linked?.let { canonicalTagId(it.tagId, customTags) ?: it.tagId }
                ?: resolveTimerTagId(timer, schedules, customTags).orEmpty()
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
                            label = linked.title.ifBlank { timer.label },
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

                    startSec >= lateCutoffSec && nowSecondsOfDay in startSec until endSec -> {
                        val remaining = (endSec - nowSecondsOfDay).coerceIn(1L, duration)
                        val active = ActiveTimerRun(
                            runId = runIdGenerator(),
                            timerId = timer.id,
                            label = linked.title.ifBlank { timer.label },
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
                        // Already late / past schedule time today (e.g. 8:00 & 9:00 when tapping at 9:15/9:40) -> skip
                        skippedPastCount++
                        if (linked.id.isNotBlank()) skippedScheduleIds.add(linked.id)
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
            armedUpcomingRuns = armedUpcoming,
            skippedPastCount = skippedPastCount,
            skippedScheduleIds = skippedScheduleIds
        )
    }

    /**
     * Finds enabled, non-expired schedules whose daily time slot [startSec, endSec) has already ended
     * (nowSecondsOfDay >= endSec) so their circle check icon can be ticked automatically.
     * Excludes schedules with a currently active (running or paused) timer card and respects
     * any schedule the user manually unchecked today.
     */
    fun findElapsedSchedulesToAutoTick(
        schedules: List<ScheduleItem>,
        activeTimers: List<ActiveTimerRun>,
        nowSecondsOfDay: Long,
        nowEpochMillis: Long,
        todayKey: String,
        alreadyAutoCompletedKeys: Set<String> = emptySet(),
        manuallyUncheckedKeys: Set<String> = emptySet(),
        todayWeekdayIso: Int = com.example.data.todayWeekdayIso(nowEpochMillis)
    ): List<ScheduleItem> {
        val activeLiveScheduleIds = activeTimers
            .filter { !it.finished && !it.waitingForSchedule && it.scheduleId.isNotBlank() }
            .map { it.scheduleId }
            .toSet()

        return schedules.filter { item ->
            if (item.id.isBlank() || !item.enabled) return@filter false
            if (!item.runsOnDay(todayWeekdayIso)) return@filter false
            if (item.isExpired(nowEpochMillis)) return@filter false
            if (item.isCompletedToday(todayKey)) return@filter false
            if (item.id in activeLiveScheduleIds) return@filter false

            val key = slotKey(todayKey, item.id, item.timeMinutes)
            if (key in alreadyAutoCompletedKeys || key in manuallyUncheckedKeys) return@filter false

            val startSec = item.timeMinutes.coerceIn(0L, 1439L) * 60L
            val durationSec = item.durationMinutes.coerceAtLeast(1L) * 60L
            val endSec = startSec + durationSec
            nowSecondsOfDay >= endSec
        }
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
     * 2. Waiting-for-schedule timers in chronological order (e.g. 10:00 first, 11:00 second)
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
                    hours > 0L -> "Starts in ${hours}h ${mins}m ${secs}s"
                    mins > 0L -> "Starts in ${mins}m ${secs}s"
                    else -> "Starts in ${secs}s"
                }
            }

            nowSecondsOfDay in startSec until endSec -> "Active slot now"
            else -> "Next ${formatTime12h(timeMinutes)} tomorrow"
        }
    }

    /**
     * Returns live countdown status ONLY when the schedule's tag is the active auto-start tag
     * (or explicitly running / armed). Every inactive or other-tag schedule returns "Stopped"
     * so non-selected tags NEVER appear to be starting or counting down.
     */
    fun scheduleDisplayStatus(
        entryTagId: String,
        timeMinutes: Long,
        durationSeconds: Long,
        nowSecondsOfDay: Long,
        isRunningNow: Boolean,
        isWaitingCardArmed: Boolean,
        activeAutoStartTagId: String?,
        customTags: List<CustomTag> = emptyList()
    ): String {
        if (isRunningNow) return "Running now"
        val isTagAllowedToRun = isWaitingCardArmed || (
            !activeAutoStartTagId.isNullOrBlank() &&
                entryTagId.isNotBlank() &&
                matchesTag(entryTagId, activeAutoStartTagId, customTags)
            )
        if (!isTagAllowedToRun) {
            return "Stopped"
        }
        return scheduleStatusLabel(
            timeMinutes = timeMinutes,
            durationSeconds = durationSeconds,
            nowSecondsOfDay = nowSecondsOfDay
        )
    }

    /**
     * Exact hour/minute/second countdown until an enabled alarm's next daily trigger.
     */
    fun alarmCountdownLabel(
        alarmTimeMinutes: Long,
        nowSecondsOfDay: Long
    ): String {
        val targetSec = alarmTimeMinutes.coerceIn(0L, 1439L) * 60L
        val safeNow = nowSecondsOfDay.coerceIn(0L, 86399L)
        val diff = ((targetSec - safeNow) + 86400L) % 86400L
        if (diff == 0L) return "Ringing now"
        val hours = diff / 3600L
        val mins = (diff % 3600L) / 60L
        val secs = diff % 60L
        return when {
            hours > 0L -> "Upcoming in ${hours}h ${mins}m ${secs}s"
            mins > 0L -> "Upcoming in ${mins}m ${secs}s"
            else -> "Upcoming in ${secs}s"
        }
    }

    /**
     * Checks whether an alarm is allowed to stay active under single-tag isolation.
     * Manual alarms (blank tagId) stay allowed; schedule-tagged alarms are allowed ONLY if they match [isolatedTagId].
     */
    fun isAlarmAllowedInSingleTagMode(
        alarm: AlarmItem,
        isolatedTagId: String?,
        customTags: List<CustomTag> = emptyList()
    ): Boolean {
        if (isolatedTagId.isNullOrBlank()) return true
        if (alarm.tagId.isBlank()) return true
        return matchesTag(alarm.tagId, isolatedTagId, customTags)
    }

    /**
     * Stable alert ID used to deduplicate foreground ticker ringing and background AlarmManager broadcasts.
     */
    fun alertIdFor(run: ActiveTimerRun): String =
        run.scheduleId.ifBlank { run.runId }

    fun startAlertIdFor(baseAlertId: String): String =
        if (baseAlertId.startsWith("start_")) baseAlertId else "start_$baseAlertId"

    data class PlannedOsTimerAlarm(
        val alertId: String,
        val label: String,
        val triggerAtMillis: Long,
        val tagId: String = "",
        val isStartAlert: Boolean = false,
        val scheduledTimeText: String = ""
    )

    /**
     * Computes exact wall-clock OS AlarmManager triggers for:
     * 1. Every currently running timer's finish time (manual or allowed schedule-linked), and
     * 2. Today's upcoming schedule-linked timers for the single active auto-start tag — BOTH
     *    their exact START time (so the device rings & vibrates when the phase begins) and their
     *    FINISH time (skipping any slots earlier than minStartSecondsOfDay, paused, or dismissed),
     *    so timers ring and vibrate reliably even if the screen is off or the app is in the background.
     */
    fun computeOsTimerAlarms(
        activeTimers: List<ActiveTimerRun>,
        timeline: List<ScheduledTimerEntry>,
        autoStartEnabled: Boolean,
        dismissedSlotKeys: Set<String>,
        nowSecondsOfDay: Long,
        nowEpochMillis: Long,
        todayKey: String,
        minStartSecondsOfDay: Long? = null,
        isolatedTagId: String? = null,
        customTags: List<CustomTag> = emptyList()
    ): List<PlannedOsTimerAlarm> {
        val plannedById = linkedMapOf<String, PlannedOsTimerAlarm>()

        // 1. All currently running timers' completion endpoints (respecting isolatedTagId for scheduled runs)
        activeTimers.forEach { run ->
            if (run.running && !run.finished && !run.waitingForSchedule) {
                val blockedByIsolation = !isolatedTagId.isNullOrBlank() &&
                    isScheduledTimerRun(run) &&
                    !(run.tagId.isNotBlank() && matchesTag(run.tagId, isolatedTagId, customTags))
                if (blockedByIsolation) return@forEach

                val endMillis = run.targetEndEpochMillis
                    ?: (nowEpochMillis + run.remainingSeconds.coerceAtLeast(1L) * 1000L)
                if (endMillis > nowEpochMillis) {
                    val id = alertIdFor(run)
                    plannedById[id] = PlannedOsTimerAlarm(
                        alertId = id,
                        label = run.label,
                        triggerAtMillis = endMillis,
                        tagId = if (isScheduledTimerRun(run)) run.tagId else "",
                        isStartAlert = false
                    )
                }
            }
        }

        // 2. Upcoming/waiting schedule-linked timers today for the active auto-start tag ONLY
        if (autoStartEnabled) {
            timeline.forEach { entry ->
                if (!isolatedTagId.isNullOrBlank() && !matchesTag(entry.tagId, isolatedTagId, customTags)) {
                    return@forEach
                }
                if (minStartSecondsOfDay != null && entry.startSecondsOfDay < minStartSecondsOfDay) {
                    return@forEach
                }
                val key = slotKey(todayKey, entry.scheduleId, entry.timeMinutes)
                if (key in dismissedSlotKeys) return@forEach

                // If user has an in-app card for this schedule that is paused or finished, do not re-arm OS alarm
                val existingCard = activeTimers.firstOrNull { it.scheduleId == entry.scheduleId }
                if (existingCard != null && !existingCard.waitingForSchedule) {
                    return@forEach
                }

                // Arm START ringtone & vibration right at the schedule's start second
                val secondsUntilStart = entry.startSecondsOfDay - nowSecondsOfDay
                if (secondsUntilStart > 0L) {
                    val startId = startAlertIdFor(entry.scheduleId)
                    plannedById.putIfAbsent(
                        startId,
                        PlannedOsTimerAlarm(
                            alertId = startId,
                            label = entry.label,
                            triggerAtMillis = nowEpochMillis + secondsUntilStart * 1000L,
                            tagId = entry.tagId,
                            isStartAlert = true,
                            scheduledTimeText = formatTime12h(entry.timeMinutes)
                        )
                    )
                }

                // Arm FINISH ringtone & vibration at the schedule's end second
                val secondsUntilEnd = entry.endSecondsOfDay - nowSecondsOfDay
                if (secondsUntilEnd > 0L) {
                    val endMillis = nowEpochMillis + secondsUntilEnd * 1000L
                    plannedById.putIfAbsent(
                        entry.scheduleId,
                        PlannedOsTimerAlarm(
                            alertId = entry.scheduleId,
                            label = entry.label,
                            triggerAtMillis = endMillis,
                            tagId = entry.tagId,
                            isStartAlert = false
                        )
                    )
                }
            }
        }

        // 3. Also cover explicitly armed waitingForSchedule cards (respecting isolatedTagId)
        activeTimers.forEach { run ->
            if (run.waitingForSchedule && !run.finished && run.scheduledTimeMinutes != null) {
                val blockedByIsolation = !isolatedTagId.isNullOrBlank() &&
                    !(run.tagId.isNotBlank() && matchesTag(run.tagId, isolatedTagId, customTags))
                if (blockedByIsolation) return@forEach

                val id = alertIdFor(run)
                val startSec = run.scheduledTimeMinutes.coerceIn(0L, 1439L) * 60L
                val secondsUntilStart = startSec - nowSecondsOfDay
                if (secondsUntilStart > 0L) {
                    val startId = startAlertIdFor(id)
                    plannedById.putIfAbsent(
                        startId,
                        PlannedOsTimerAlarm(
                            alertId = startId,
                            label = run.label,
                            triggerAtMillis = nowEpochMillis + secondsUntilStart * 1000L,
                            tagId = run.tagId,
                            isStartAlert = true,
                            scheduledTimeText = formatTime12h(run.scheduledTimeMinutes)
                        )
                    )
                }

                val endSec = startSec + run.totalSeconds.coerceAtLeast(1L)
                val secondsUntilEnd = endSec - nowSecondsOfDay
                if (secondsUntilEnd > 0L) {
                    plannedById.putIfAbsent(
                        id,
                        PlannedOsTimerAlarm(
                            alertId = id,
                            label = run.label,
                            triggerAtMillis = nowEpochMillis + secondsUntilEnd * 1000L,
                            tagId = run.tagId,
                            isStartAlert = false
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
        val countdownEndEpochMillis: Long?,
        val statusChipText: String = "",
        val remainingSeconds: Long? = null,
        val isActivelyRunning: Boolean = false
    )

    /**
     * Formats remaining duration as an ultra-compact token (<= 4 chars) for the status bar icon/chip.
     * Examples: 45s -> "45s", 1200s -> "20m", 3600s -> "1h", 5400s -> "1h30".
     */
    fun formatStatusBarDurationChip(remainingSeconds: Long): String {
        val safe = remainingSeconds.coerceAtLeast(1L)
        if (safe < 60L) return "${safe}s"
        val totalMinutes = (safe + 59L) / 60L
        if (totalMinutes < 60L) return "${totalMinutes}m"
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        if (mins == 0L) return "${hours}h"
        val compact = "${hours}h${mins}"
        return if (compact.length <= 4) compact else "${hours}h"
    }

    /**
     * Formats remaining duration concisely for notification titles so the time always appears first.
     */
    fun formatCompactRemainingTitle(remainingSeconds: Long): String {
        val safe = remainingSeconds.coerceAtLeast(1L)
        if (safe < 60L) return "${safe}s"
        val totalMinutes = (safe + 59L) / 60L
        if (totalMinutes < 60L) return "${totalMinutes}m"
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return if (mins == 0L) "${hours}h" else "${hours}h ${mins}m"
    }

    /**
     * Formats scheduled minute-of-day as a compact 12-hour clock token without AM/PM (e.g. "4:39", "12:05")
     * so it fits crisply inside a status bar time badge or chip.
     */
    fun formatCompactClockChip(timeMinutes: Long): String {
        val normalized = ((timeMinutes % 1440L) + 1440L) % 1440L
        val hour24 = (normalized / 60L).toInt()
        val minute = (normalized % 60L).toInt()
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return "%d:%02d".format(hour12, minute)
    }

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
     * Builds the concise, time-first status bar notification summary for active, paused, or upcoming
     * scheduled timers. Returns null when there are no active or upcoming timers to show.
     */
    fun summarizeTimerStatusNotification(
        activeTimers: List<ActiveTimerRun>,
        timeline: List<ScheduledTimerEntry>,
        autoStartEnabled: Boolean,
        nowSecondsOfDay: Long,
        nowEpochMillis: Long,
        minStartSecondsOfDay: Long? = null
    ): TimerStatusNotificationSummary? {
        val running = activeTimers.filter { it.running && !it.finished && !it.waitingForSchedule }
        if (running.isNotEmpty()) {
            val soonest = running.minByOrNull { run ->
                run.targetEndEpochMillis ?: (nowEpochMillis + run.remainingSeconds.coerceAtLeast(1L) * 1000L)
            } ?: running.first()
            val endMillis = soonest.targetEndEpochMillis
                ?: (nowEpochMillis + soonest.remainingSeconds.coerceAtLeast(1L) * 1000L)
            val remainingSec = ((endMillis - nowEpochMillis + 999L) / 1000L)
                .coerceAtLeast(1L)
            val waitingCount = activeTimers.count { it.waitingForSchedule && !it.finished }
            val body = when {
                running.size > 1 -> "${running.size} timers running in Multi-Timer"
                waitingCount > 0 -> "Counting down • $waitingCount scheduled next"
                else -> "Counting down in Multi-Timer"
            }
            val timeLead = formatCompactRemainingTitle(remainingSec)
            return TimerStatusNotificationSummary(
                title = "$timeLead • ${soonest.label}",
                body = body,
                countdownEndEpochMillis = endMillis,
                statusChipText = formatStatusBarDurationChip(remainingSec),
                remainingSeconds = remainingSec,
                isActivelyRunning = true
            )
        }

        val waitingRuns = activeTimers
            .filter { it.waitingForSchedule && !it.finished && it.scheduledTimeMinutes != null }
            .sortedBy { it.scheduledTimeMinutes }
        if (waitingRuns.isNotEmpty()) {
            val next = waitingRuns.first()
            val schedMin = next.scheduledTimeMinutes ?: 0L
            val timeText = formatTime12h(schedMin)
            val extra = if (waitingRuns.size > 1) " (+${waitingRuns.size - 1} more)" else ""
            return TimerStatusNotificationSummary(
                title = "$timeText • Next: ${next.label}",
                body = "Auto-starts on schedule$extra",
                countdownEndEpochMillis = null,
                statusChipText = formatCompactClockChip(schedMin),
                remainingSeconds = null,
                isActivelyRunning = false
            )
        }

        val paused = activeTimers.filter { !it.running && !it.finished && !it.waitingForSchedule }
        if (paused.isNotEmpty()) {
            val first = paused.first()
            val extra = if (paused.size > 1) " (+${paused.size - 1} more)" else ""
            val rem = first.remainingSeconds.coerceAtLeast(1L)
            val timeLead = formatCompactRemainingTitle(rem)
            return TimerStatusNotificationSummary(
                title = "$timeLead paused • ${first.label}",
                body = "${formatDurationSeconds(rem)} remaining$extra",
                countdownEndEpochMillis = null,
                statusChipText = formatStatusBarDurationChip(rem),
                remainingSeconds = rem,
                isActivelyRunning = false
            )
        }

        if (autoStartEnabled) {
            val effectiveCutoff = maxOf(nowSecondsOfDay, minStartSecondsOfDay ?: 0L)
            val upcoming = timeline.filter { it.startSecondsOfDay > effectiveCutoff }
            if (upcoming.isNotEmpty()) {
                val next = upcoming.first()
                val timeText = formatTime12h(next.timeMinutes)
                val extra = if (upcoming.size > 1) " (+${upcoming.size - 1} more)" else ""
                return TimerStatusNotificationSummary(
                    title = "$timeText • Next: ${next.label}",
                    body = "Auto-starts on schedule$extra",
                    countdownEndEpochMillis = null,
                    statusChipText = formatCompactClockChip(next.timeMinutes),
                    remainingSeconds = null,
                    isActivelyRunning = false
                )
            }
        }

        return null
    }
}
