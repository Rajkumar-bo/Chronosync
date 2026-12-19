package com.example.viewmodel

import com.example.alarm.AlarmScheduler
import com.example.data.AlarmItem
import com.example.data.BuiltInTags
import com.example.data.ChronoDataSource
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.TimerItem
import com.example.ui.theme.AppTypographyTheme

/**
 * Executes reversible rollback or redo transitions across every app domain:
 * Schedules, Alarms, Timers, Custom Tags, Section Colors, Typography Themes, Dark Mode, & Settings.
 */
object GlobalUndoExecutor {

    data class ExecutionResult(
        val appliedMutationsCount: Int,
        val revertedEntryForRedo: GlobalUndoEntry
    )

    suspend fun executeRollback(
        entry: GlobalUndoEntry,
        repository: ChronoDataSource,
        alarmScheduler: AlarmScheduler,
        currentSchedules: List<ScheduleItem>,
        currentAlarms: List<AlarmItem>,
        currentTimers: List<TimerItem>,
        currentTags: List<CustomTag>,
        onClearScheduleTimers: (Set<String>) -> Unit,
        onClearTimerRuns: (Set<String>) -> Unit,
        onScheduleAlarm: (AlarmItem) -> Unit,
        onApplyTypographyTheme: (AppTypographyTheme) -> Unit
    ): ExecutionResult {
        var mutationCount = 0

        // 1. Custom Tags (restore before schedules referencing them if needed)
        val beforeTagIds = entry.beforeTags.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet()
        val updatedAfterTags = mutableListOf<TagSnapshotRecord>()
        entry.afterTags.forEach { afterTag ->
            if (afterTag.id.isNotBlank() && afterTag.id in beforeTagIds) {
                updatedAfterTags.add(afterTag)
            } else {
                val match = currentTags.firstOrNull {
                    (afterTag.id.isNotBlank() && it.id == afterTag.id) ||
                        it.name.equals(afterTag.name, ignoreCase = true)
                }
                if (match != null) {
                    if (repository.deleteCustomTag(match.id).isSuccess) {
                        mutationCount++
                    }
                }
            }
        }
        val currentTagIds = currentTags.map { it.id }.toSet()
        val currentTagNames = currentTags.map { it.name.lowercase() }.toSet()
        val restoredBeforeTags = mutableListOf<TagSnapshotRecord>()
        entry.beforeTags.forEach { beforeTag ->
            val exists = (beforeTag.id.isNotBlank() && beforeTag.id in currentTagIds) ||
                beforeTag.name.lowercase() in currentTagNames
            if (exists) {
                restoredBeforeTags.add(beforeTag)
            } else {
                val res = repository.addCustomTag(
                    name = beforeTag.name,
                    colorName = beforeTag.colorName,
                    permanent = beforeTag.permanent,
                    durationHours = beforeTag.durationHours,
                    sortOrder = beforeTag.sortOrder
                )
                res.onSuccess { newId ->
                    mutationCount++
                    restoredBeforeTags.add(beforeTag.copy(id = newId))
                }
            }
        }

        // 2. Schedules
        val beforeScheduleIds = entry.beforeSchedules.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet()
        val currentSchedulesById = currentSchedules.associateBy { it.id }
        val consumedScheduleIds = mutableSetOf<String>()

        // Delete newly added schedules / extra split parts
        entry.afterSchedules.forEach { afterSnap ->
            val isNewlyAdded = afterSnap.id.isBlank() || afterSnap.id !in beforeScheduleIds
            if (isNewlyAdded) {
                val match = if (afterSnap.id.isNotBlank()) {
                    currentSchedulesById[afterSnap.id]
                } else {
                    currentSchedules.firstOrNull {
                        it.id !in consumedScheduleIds &&
                            it.title == afterSnap.title &&
                            it.tagId == afterSnap.tagId &&
                            it.timeMinutes == afterSnap.timeMinutes &&
                            it.durationMinutes == afterSnap.durationMinutes
                    }
                }
                if (match != null) {
                    consumedScheduleIds.add(match.id)
                    onClearScheduleTimers(setOf(match.id))
                    if (repository.deleteScheduleItem(match.id).isSuccess) {
                        mutationCount++
                    }
                }
            }
        }

        // Restore edited / deleted schedules
        var nextSortOrder = (currentSchedules.maxOfOrNull { it.sortOrder } ?: -1L) + 1L
        val restoredBeforeSchedules = mutableListOf<ScheduleSnapshotRecord>()
        val recreatedOldToNewScheduleIds = mutableMapOf<String, String>()
        entry.beforeSchedules.forEach { beforeSnap ->
            if (beforeSnap.id.isNotBlank() && currentSchedulesById.containsKey(beforeSnap.id)) {
                onClearScheduleTimers(setOf(beforeSnap.id))
                val res = repository.updateScheduleItem(
                    scheduleId = beforeSnap.id,
                    title = beforeSnap.title,
                    notes = beforeSnap.notes,
                    tagId = beforeSnap.tagId,
                    timeMinutes = beforeSnap.timeMinutes,
                    durationMinutes = beforeSnap.durationMinutes,
                    enabled = beforeSnap.enabled,
                    autoAlarm = beforeSnap.autoAlarm,
                    autoTimer = beforeSnap.autoTimer,
                    sortOrder = beforeSnap.sortOrder.takeIf { it >= 0L },
                    completedDate = beforeSnap.completedDate,
                    permanent = beforeSnap.permanent,
                    tempDurationHours = if (beforeSnap.durationHours > 0L) beforeSnap.durationHours else 24L,
                    repeatDays = beforeSnap.repeatDays
                )
                if (res.isSuccess) {
                    mutationCount++
                    restoredBeforeSchedules.add(beforeSnap)
                }
            } else {
                val targetOrder = if (beforeSnap.sortOrder >= 0L) beforeSnap.sortOrder else nextSortOrder++
                val res = repository.addScheduleItem(beforeSnap.toDraft(), targetOrder)
                res.onSuccess { newId ->
                    mutationCount++
                    if (beforeSnap.id.isNotBlank()) {
                        recreatedOldToNewScheduleIds[beforeSnap.id] = newId
                    }
                    restoredBeforeSchedules.add(beforeSnap.copy(id = newId, sortOrder = targetOrder))
                }
            }
        }

        // 3. Alarms
        val beforeAlarmIds = entry.beforeAlarms.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet()
        val currentAlarmsById = currentAlarms.associateBy { it.id }
        val consumedAlarmIds = mutableSetOf<String>()

        entry.afterAlarms.forEach { afterAlarm ->
            val isNewlyAdded = afterAlarm.id.isBlank() || afterAlarm.id !in beforeAlarmIds
            if (isNewlyAdded) {
                val match = if (afterAlarm.id.isNotBlank()) {
                    currentAlarmsById[afterAlarm.id]
                } else {
                    currentAlarms.firstOrNull {
                        it.id !in consumedAlarmIds &&
                            it.label == afterAlarm.label &&
                            it.timeMinutes == afterAlarm.timeMinutes &&
                            it.scheduleId == afterAlarm.scheduleId
                    }
                }
                if (match != null) {
                    consumedAlarmIds.add(match.id)
                    alarmScheduler.cancelAlarm(match.id)
                    if (repository.deleteAlarm(match.id).isSuccess) {
                        mutationCount++
                    }
                }
            }
        }

        val restoredBeforeAlarms = mutableListOf<AlarmSnapshotRecord>()
        entry.beforeAlarms.forEach { beforeAlarm ->
            val resolvedScheduleId = recreatedOldToNewScheduleIds[beforeAlarm.scheduleId] ?: beforeAlarm.scheduleId
            if (beforeAlarm.id.isNotBlank() && currentAlarmsById.containsKey(beforeAlarm.id)) {
                val res = repository.updateAlarm(
                    alarmId = beforeAlarm.id,
                    enabled = beforeAlarm.enabled,
                    repeatDaily = beforeAlarm.repeatDaily,
                    timeMinutes = beforeAlarm.timeMinutes,
                    label = beforeAlarm.label
                )
                if (res.isSuccess) {
                    mutationCount++
                    val updated = AlarmItem(
                        id = beforeAlarm.id,
                        label = beforeAlarm.label,
                        timeMinutes = beforeAlarm.timeMinutes,
                        enabled = beforeAlarm.enabled,
                        fromSchedule = beforeAlarm.fromSchedule,
                        scheduleId = resolvedScheduleId,
                        tagId = beforeAlarm.tagId,
                        repeatDaily = beforeAlarm.repeatDaily
                    )
                    if (updated.enabled) onScheduleAlarm(updated) else alarmScheduler.cancelAlarm(updated.id)
                    restoredBeforeAlarms.add(beforeAlarm)
                }
            } else {
                val res = repository.addAlarm(
                    label = beforeAlarm.label,
                    timeMinutes = beforeAlarm.timeMinutes,
                    enabled = beforeAlarm.enabled,
                    fromSchedule = beforeAlarm.fromSchedule,
                    scheduleId = resolvedScheduleId,
                    tagId = beforeAlarm.tagId,
                    repeatDaily = beforeAlarm.repeatDaily
                )
                res.onSuccess { created ->
                    mutationCount++
                    if (created.enabled) onScheduleAlarm(created) else alarmScheduler.cancelAlarm(created.id)
                    restoredBeforeAlarms.add(beforeAlarm.copy(id = created.id, scheduleId = resolvedScheduleId))
                }
            }
        }

        // 4. Timers
        val beforeTimerIds = entry.beforeTimers.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet()
        val currentTimersById = currentTimers.associateBy { it.id }
        val consumedTimerIds = mutableSetOf<String>()

        entry.afterTimers.forEach { afterTimer ->
            val isNewlyAdded = afterTimer.id.isBlank() || afterTimer.id !in beforeTimerIds
            if (isNewlyAdded) {
                val match = if (afterTimer.id.isNotBlank()) {
                    currentTimersById[afterTimer.id]
                } else {
                    currentTimers.firstOrNull {
                        it.id !in consumedTimerIds &&
                            it.label == afterTimer.label &&
                            it.durationSeconds == afterTimer.durationSeconds &&
                            it.groupName == afterTimer.groupName
                    }
                }
                if (match != null) {
                    consumedTimerIds.add(match.id)
                    onClearTimerRuns(setOf(match.id))
                    if (repository.deleteTimer(match.id).isSuccess) {
                        mutationCount++
                    }
                }
            }
        }

        val restoredBeforeTimers = mutableListOf<TimerSnapshotRecord>()
        entry.beforeTimers.forEach { beforeTimer ->
            val resolvedScheduleId = recreatedOldToNewScheduleIds[beforeTimer.scheduleId] ?: beforeTimer.scheduleId
            if (beforeTimer.id.isNotBlank() && currentTimersById.containsKey(beforeTimer.id)) {
                repository.updateTimerSelection(beforeTimer.id, beforeTimer.selectedForBatch)
                val res = repository.updateTimerDuration(beforeTimer.id, beforeTimer.durationSeconds)
                if (res.isSuccess) {
                    mutationCount++
                    restoredBeforeTimers.add(beforeTimer)
                }
            } else {
                val res = repository.addTimer(
                    label = beforeTimer.label,
                    durationSeconds = beforeTimer.durationSeconds,
                    selectedForBatch = beforeTimer.selectedForBatch,
                    fromSchedule = beforeTimer.fromSchedule,
                    scheduleId = resolvedScheduleId,
                    groupName = beforeTimer.groupName.ifBlank { BuiltInTags.displayName(BuiltInTags.COLLEGE, currentTags) }
                )
                res.onSuccess { newId ->
                    mutationCount++
                    restoredBeforeTimers.add(beforeTimer.copy(id = newId, scheduleId = resolvedScheduleId))
                }
            }
        }

        // 5. Preferences, Colors, Dark Theme, & Typography
        val bp = entry.beforePrefs
        if (bp != null) {
            val fieldMap = bp.toPreferenceFieldsMap()
            if (fieldMap.isNotEmpty()) {
                if (repository.updatePreferencesFields(fieldMap).isSuccess) {
                    mutationCount++
                }
            }
            if (!bp.typographyThemeId.isNullOrBlank()) {
                onApplyTypographyTheme(AppTypographyTheme.fromId(bp.typographyThemeId))
                mutationCount++
            }
        }

        val invertedForRedo = entry.invertedForRedo().copy(
            afterSchedules = restoredBeforeSchedules.ifEmpty { entry.beforeSchedules },
            afterAlarms = restoredBeforeAlarms.ifEmpty { entry.beforeAlarms },
            afterTimers = restoredBeforeTimers.ifEmpty { entry.beforeTimers },
            afterTags = restoredBeforeTags.ifEmpty { entry.beforeTags }
        )

        return ExecutionResult(
            appliedMutationsCount = mutationCount,
            revertedEntryForRedo = invertedForRedo
        )
    }
}
