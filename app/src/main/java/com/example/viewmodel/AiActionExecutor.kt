package com.example.viewmodel

import android.util.Log
import com.example.data.AiActionInstruction
import com.example.data.AlarmItem
import com.example.data.AppPreferences
import com.example.data.BuiltInTags
import com.example.data.ChronoDataSource
import com.example.data.CustomTag
import com.example.data.ScheduleDraft
import com.example.data.ScheduleItem
import com.example.data.SectionKey
import com.example.data.TimerItem
import com.example.data.formatDurationCompact
import com.example.data.formatTime12h
import com.example.data.todayDateKey
import com.example.ui.theme.NamedColorPalette
import java.util.Locale

import com.example.data.normalizeRepeatDays
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

private const val EXEC_TAG = "AiActionExecutor"

data class AiExecutionReport(
    val appliedNotes: List<String>,
    val failedNotes: List<String>,
    val focusTagId: String?,
    val focusTagName: String?,
    val undoEntry: GlobalUndoEntry? = null,
    val scheduleChangeBefore: List<ScheduleSnapshotRecord> = emptyList(),
    val scheduleChangeAfter: List<ScheduleSnapshotRecord> = emptyList(),
    val primaryScheduleTagId: String? = null
)

/**
 * Executes structured AI customization actions cleanly against [ChronoDataSource].
 * Handles CREATE_TAG-first ordering, tag deduplication, fuzzy/alias tag matching,
 * auto-creation of referenced custom tags (e.g. "DSTLPUT"), and explicit failure reporting.
 */
object AiActionExecutor {

    fun normalizeTagKey(raw: String): String =
        raw.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

    suspend fun execute(
        actions: List<AiActionInstruction>,
        repository: ChronoDataSource,
        initialSchedules: List<ScheduleItem>,
        initialTags: List<CustomTag>,
        initialAlarms: List<AlarmItem>,
        initialTimers: List<TimerItem>,
        preferences: AppPreferences,
        onScheduleAlarm: (AlarmItem) -> Unit,
        onCancelAlarm: (String) -> Unit
    ): AiExecutionReport = repository.withBatchedWrites {
        val summary = mutableListOf<String>()
        val failures = mutableListOf<String>()
        val initialScheduleMap = initialSchedules.associateBy { it.id }
        val initialTagMap = initialTags.associateBy { it.id }
        val initialAlarmMap = initialAlarms.associateBy { it.id }
        val initialTimerMap = initialTimers.associateBy { it.id }

        val schedules = initialSchedules.toMutableList()
        val tags = initialTags.toMutableList()
        val alarms = initialAlarms.toMutableList()
        val timers = initialTimers.toMutableList()
        var currentPrefs = preferences
        val modifiedPrefKeys = mutableSetOf<String>()
        val pendingPrefUpdates = mutableMapOf<String, Any>()
        val pendingPrefSummary = mutableListOf<String>()
        var nextOrder = (schedules.maxOfOrNull { it.sortOrder } ?: -1L) + 1L

        val tagAliasToRealId = mutableMapOf<String, String>()
        tags.forEach { existing ->
            registerTagAliases(tagAliasToRealId, existing.id, existing.name)
        }

        var lastCreatedCustomTagId: String? = null
        var tagOnlyFocusId: String? = null
        var scheduleFocusTagId: String? = null

        // Execute CREATE_TAG actions before schedule actions so ADD_SCHEDULE / UPDATE_SCHEDULE
        // always resolve to the created custom tag, while preserving any DELETE_TAG that comes first.
        val hasDeleteTag = actions.any { it.type == "DELETE_TAG" }
        val orderedActions = if (hasDeleteTag) {
            actions
        } else {
            actions.filter { it.type == "CREATE_TAG" } + actions.filter { it.type != "CREATE_TAG" }
        }

        // Fast-path: execute independent ADD_SCHEDULE batches concurrently after pre-resolving tags
        val hasScheduleMutationHazard = orderedActions.any {
            it.type == "UPDATE_SCHEDULE" || it.type == "DELETE_SCHEDULE" || it.type == "DELETE_ALL_SCHEDULES_IN_TAG" || it.type == "DELETE_TAG"
        }
        val addScheduleActions = orderedActions.filter { it.type == "ADD_SCHEDULE" }
        val useParallelAddSchedules = !hasScheduleMutationHazard && addScheduleActions.size >= 2

        val actionsToLoop = if (useParallelAddSchedules) {
            orderedActions.filter { it.type != "ADD_SCHEDULE" }
        } else {
            orderedActions
        }

        for (action in actionsToLoop) {
            when (action.type) {
                "CREATE_TAG" -> {
                    val tagName = action.title.ifBlank { action.tagId }.trim().take(50)
                    if (tagName.isNotEmpty()) {
                        val existing = findMatchingCustomTag(tagName, tags)
                        if (existing != null) {
                            registerTagAliases(tagAliasToRealId, existing.id, existing.name, tagName, action.tagId)
                            lastCreatedCustomTagId = existing.id
                            if (tagOnlyFocusId == null) tagOnlyFocusId = existing.id
                            summary.add("Using tag ${existing.name}")
                        } else {
                            val resolved = NamedColorPalette.resolve(action.colorName.ifBlank { "Magenta" })
                            val order = (tags.maxOfOrNull { it.sortOrder } ?: 2L) + 1L
                            val isPerm = action.permanent ?: true
                            val durHours = if (action.durationHours in 1L..87600L) action.durationHours else 24L
                            repository.addCustomTag(
                                name = tagName,
                                colorName = resolved.canonicalName,
                                permanent = isPerm,
                                durationHours = durHours,
                                sortOrder = order
                            ).onSuccess { newId ->
                                tags.add(
                                    CustomTag(
                                        id = newId,
                                        name = tagName,
                                        colorName = resolved.canonicalName,
                                        permanent = isPerm,
                                        durationHours = durHours,
                                        sortOrder = order
                                    )
                                )
                                registerTagAliases(tagAliasToRealId, newId, tagName, action.tagId)
                                lastCreatedCustomTagId = newId
                                if (tagOnlyFocusId == null) tagOnlyFocusId = newId
                                val type = if (isPerm) "Permanent" else "${durHours}h"
                                summary.add("Created $type tag $tagName")
                            }.onFailure { err ->
                                runCatching { Log.w(EXEC_TAG, "CREATE_TAG failed for $tagName", err) }
                                failures.add("Tag \"$tagName\": ${err.localizedMessage ?: "save failed"}")
                            }
                        }
                    }
                }

                "ADD_SCHEDULE" -> {
                    val title = action.title.trim()
                    if (title.isEmpty()) {
                        failures.add("Skipped a schedule item with an empty title")
                    } else {
                        val resolvedTagId = resolveOrCreateTagId(
                            raw = action.tagId,
                            tags = tags,
                            tagAliasToRealId = tagAliasToRealId,
                            defaultCustomTagId = lastCreatedCustomTagId,
                            repository = repository,
                            summary = summary,
                            failures = failures
                        )
                        val timeMin = if (action.timeMinutes in 0L..1439L) action.timeMinutes else 540L
                        val durMin = if (action.durationMinutes in 1L..1440L) action.durationMinutes else 45L
                        val isPerm = action.permanent ?: true
                        val tempHours = if (action.durationHours in 1L..87600L) action.durationHours else 24L
                        val repeatDaysClean = normalizeRepeatDays(action.repeatDays.orEmpty())
                        val draft = ScheduleDraft(
                            title = title,
                            notes = action.notes,
                            tagId = resolvedTagId,
                            timeMinutes = timeMin,
                            durationMinutes = durMin,
                            enabled = action.enabled ?: true,
                            autoAlarm = true,
                            autoTimer = false,
                            permanent = isPerm,
                            tempDurationHours = tempHours,
                            repeatDays = repeatDaysClean
                        )
                        repository.addScheduleItem(draft, nextOrder++).onSuccess { newId ->
                            schedules.add(
                                ScheduleItem(
                                    id = newId,
                                    title = title,
                                    notes = action.notes,
                                    tagId = resolvedTagId,
                                    timeMinutes = timeMin,
                                    durationMinutes = durMin,
                                    enabled = draft.enabled,
                                    permanent = isPerm,
                                    durationHours = if (isPerm) 0L else tempHours,
                                    repeatDays = repeatDaysClean
                                )
                            )
                            scheduleFocusTagId = resolvedTagId
                            val tempNote = if (isPerm) "" else " (${tempHours}h temp)"
                            val dayNote = if (repeatDaysClean.isNotEmpty()) ", ${com.example.data.formatRepeatDaysLabel(repeatDaysClean)}" else ""
                            val tagLabel = BuiltInTags.displayName(resolvedTagId, tags)
                            summary.add("Added $title ($tagLabel, ${formatTime12h(timeMin)}$dayNote)$tempNote")
                        }.onFailure { err ->
                            runCatching { Log.w(EXEC_TAG, "ADD_SCHEDULE failed for $title", err) }
                            failures.add("Schedule \"$title\": ${err.localizedMessage ?: "save failed"}")
                        }
                    }
                }

                "UPDATE_SCHEDULE" -> {
                    val query = action.matchTitle.ifBlank { action.title }.trim()
                    val resolvedQueryTag = action.tagId.takeIf { it.isNotBlank() }?.let {
                        resolveExistingTagId(it, tags, tagAliasToRealId)
                    }
                    val target = schedules.firstOrNull {
                        query.isNotEmpty() && it.title.contains(query, ignoreCase = true)
                    } ?: schedules.firstOrNull {
                        resolvedQueryTag != null && it.tagId.equals(resolvedQueryTag, ignoreCase = true)
                    }
                    if (target != null) {
                        val completedDateUpdate = action.completedToday?.let { done ->
                            if (done) todayDateKey() else ""
                        }
                        val tempHoursUpdate = action.durationHours.takeIf { it in 1L..87600L }
                        val nextTagId = action.tagId.takeIf { it.isNotBlank() }?.let {
                            resolveOrCreateTagId(it, tags, tagAliasToRealId, lastCreatedCustomTagId, repository, summary, failures)
                        }
                        val titleUpdate = action.title.takeIf { it.isNotBlank() && it != action.matchTitle }
                        val notesUpdate = action.notes.takeIf { it.isNotBlank() }
                        val timeUpdate = action.timeMinutes.takeIf { it in 0L..1439L }
                        val durationUpdate = action.durationMinutes.takeIf { it in 1L..1440L }
                        val repeatDaysUpdate = action.repeatDays?.let(::normalizeRepeatDays)
                        repository.updateScheduleItem(
                            scheduleId = target.id,
                            title = titleUpdate,
                            notes = notesUpdate,
                            tagId = nextTagId,
                            timeMinutes = timeUpdate,
                            durationMinutes = durationUpdate,
                            enabled = action.enabled,
                            completedDate = completedDateUpdate,
                            permanent = action.permanent,
                            tempDurationHours = tempHoursUpdate,
                            repeatDays = repeatDaysUpdate
                        ).onSuccess {
                            val nextPerm = action.permanent ?: target.permanent
                            val nextDurHours = when {
                                action.permanent == true -> 0L
                                action.permanent == false -> tempHoursUpdate ?: target.durationHours.takeIf { it > 0L } ?: 24L
                                else -> tempHoursUpdate ?: target.durationHours
                            }
                            val updatedItem = target.copy(
                                title = titleUpdate ?: target.title,
                                notes = notesUpdate ?: target.notes,
                                tagId = nextTagId ?: target.tagId,
                                timeMinutes = timeUpdate ?: target.timeMinutes,
                                durationMinutes = durationUpdate ?: target.durationMinutes,
                                enabled = action.enabled ?: target.enabled,
                                completedDate = completedDateUpdate ?: target.completedDate,
                                permanent = nextPerm,
                                durationHours = nextDurHours,
                                repeatDays = repeatDaysUpdate ?: target.repeatDays
                            )
                            val idx = schedules.indexOfFirst { it.id == target.id }
                            if (idx >= 0) schedules[idx] = updatedItem
                            scheduleFocusTagId = updatedItem.tagId
                            val timeNote = if (timeUpdate != null) " -> ${formatTime12h(timeUpdate)}" else ""
                            summary.add("Updated ${target.title}$timeNote")
                        }.onFailure { err ->
                            runCatching { Log.w(EXEC_TAG, "UPDATE_SCHEDULE failed for ${target.title}", err) }
                            failures.add("Update \"${target.title}\": ${err.localizedMessage ?: "failed"}")
                        }
                    } else if (action.title.isNotBlank()) {
                        // AI tried to update a schedule that doesn't exist yet -> add it seamlessly
                        val resolvedTagId = resolveOrCreateTagId(
                            raw = action.tagId,
                            tags = tags,
                            tagAliasToRealId = tagAliasToRealId,
                            defaultCustomTagId = lastCreatedCustomTagId,
                            repository = repository,
                            summary = summary,
                            failures = failures
                        )
                        val timeMin = if (action.timeMinutes in 0L..1439L) action.timeMinutes else 540L
                        val durMin = if (action.durationMinutes in 1L..1440L) action.durationMinutes else 45L
                        val isPerm = action.permanent ?: true
                        val tempHours = if (action.durationHours in 1L..87600L) action.durationHours else 24L
                        val repeatDaysClean = normalizeRepeatDays(action.repeatDays.orEmpty())
                        val draft = ScheduleDraft(
                            title = action.title.trim(),
                            notes = action.notes,
                            tagId = resolvedTagId,
                            timeMinutes = timeMin,
                            durationMinutes = durMin,
                            enabled = action.enabled ?: true,
                            permanent = isPerm,
                            tempDurationHours = tempHours,
                            repeatDays = repeatDaysClean
                        )
                        repository.addScheduleItem(draft, nextOrder++).onSuccess { newId ->
                            schedules.add(
                                ScheduleItem(
                                    id = newId,
                                    title = draft.title,
                                    notes = draft.notes,
                                    tagId = resolvedTagId,
                                    timeMinutes = timeMin,
                                    durationMinutes = durMin,
                                    enabled = draft.enabled,
                                    permanent = isPerm,
                                    durationHours = if (isPerm) 0L else tempHours,
                                    repeatDays = repeatDaysClean
                                )
                            )
                            scheduleFocusTagId = resolvedTagId
                            val tagLabel = BuiltInTags.displayName(resolvedTagId, tags)
                            summary.add("Added ${draft.title} ($tagLabel, ${formatTime12h(timeMin)})")
                        }.onFailure { err ->
                            failures.add("Schedule \"${draft.title}\": ${err.localizedMessage ?: "save failed"}")
                        }
                    }
                }

                "DELETE_SCHEDULE" -> {
                    val query = action.matchTitle.ifBlank { action.title }.trim()
                    val target = schedules.firstOrNull {
                        query.isNotEmpty() && it.title.contains(query, ignoreCase = true)
                    }
                    if (target != null && repository.deleteScheduleItem(target.id).isSuccess) {
                        schedules.removeAll { it.id == target.id }
                        summary.add("Deleted ${target.title}")
                    }
                }

                "DELETE_ALL_SCHEDULES_IN_TAG" -> {
                    val resolvedTagId = resolveExistingTagId(
                        action.tagId.ifBlank { action.matchTitle },
                        tags,
                        tagAliasToRealId
                    )
                    if (resolvedTagId != null) {
                        val matching = schedules.filter { it.tagId == resolvedTagId }
                        val tagName = BuiltInTags.displayName(resolvedTagId, tags)
                        if (matching.isEmpty()) {
                            summary.add("$tagName is already empty")
                        } else {
                            repository.deleteAllSchedulesInTag(matching).onSuccess {
                                schedules.removeAll { it.tagId == resolvedTagId }
                                summary.add("Cleared ${matching.size} item(s) in $tagName")
                            }.onFailure { err ->
                                failures.add("Clear $tagName: ${err.localizedMessage ?: "failed"}")
                            }
                        }
                    }
                }

                "SET_SECTION_COLOR" -> {
                    val sec = SectionKey.entries.firstOrNull { it.name.equals(action.sectionKey, ignoreCase = true) }
                    if (sec != null && action.colorName.isNotBlank()) {
                        val resolved = NamedColorPalette.resolve(action.colorName)
                        val field = when (sec) {
                            SectionKey.COLLEGE -> "collegeColorName"
                            SectionKey.VACATION -> "vacationColorName"
                            SectionKey.ADD_ITEM -> "addItemColorName"
                            SectionKey.ALARMS -> "alarmsColorName"
                            SectionKey.TIMERS -> "timersColorName"
                            SectionKey.AI -> "aiColorName"
                            SectionKey.TAGS -> "tagsColorName"
                            SectionKey.SETTINGS -> "settingsColorName"
                        }
                        pendingPrefUpdates[field] = resolved.canonicalName
                        pendingPrefSummary.add("${sec.label} color -> ${resolved.canonicalName}")
                        currentPrefs = when (sec) {
                            SectionKey.COLLEGE -> currentPrefs.copy(collegeColorName = resolved.canonicalName)
                            SectionKey.VACATION -> currentPrefs.copy(vacationColorName = resolved.canonicalName)
                            SectionKey.ADD_ITEM -> currentPrefs.copy(addItemColorName = resolved.canonicalName)
                            SectionKey.ALARMS -> currentPrefs.copy(alarmsColorName = resolved.canonicalName)
                            SectionKey.TIMERS -> currentPrefs.copy(timersColorName = resolved.canonicalName)
                            SectionKey.AI -> currentPrefs.copy(aiColorName = resolved.canonicalName)
                            SectionKey.TAGS -> currentPrefs.copy(tagsColorName = resolved.canonicalName)
                            SectionKey.SETTINGS -> currentPrefs.copy(settingsColorName = resolved.canonicalName)
                        }
                    }
                }

                "SET_THEME" -> {
                    val dark = action.darkTheme
                    if (dark != null) {
                        pendingPrefUpdates["darkTheme"] = dark
                        pendingPrefSummary.add(if (dark) "Switched to Dark Mode" else "Switched to Light Mode")
                        currentPrefs = currentPrefs.copy(darkTheme = dark)
                    }
                }

                "ADD_ALARM" -> {
                    val label = action.title.ifBlank { "AI Alarm" }
                    val timeMin = if (action.timeMinutes in 0L..1439L) action.timeMinutes else 480L
                    val enabled = action.enabled ?: true
                    val repeatDaily = action.repeatDaily ?: true
                    repository.addAlarm(
                        label = label,
                        timeMinutes = timeMin,
                        enabled = enabled,
                        repeatDaily = repeatDaily
                    ).onSuccess { alarm ->
                        alarms.add(alarm)
                        if (enabled) onScheduleAlarm(alarm)
                        summary.add("Alarm $label at ${formatTime12h(timeMin)}")
                    }.onFailure { err ->
                        failures.add("Alarm \"$label\": ${err.localizedMessage ?: "save failed"}")
                    }
                }

                "UPDATE_ALARM" -> {
                    val query = action.matchTitle.ifBlank { action.title }.trim()
                    val target = alarms.firstOrNull {
                        query.isNotEmpty() && it.label.contains(query, ignoreCase = true)
                    }
                    if (target != null) {
                        val newEnabled = action.enabled ?: target.enabled
                        val newTime = action.timeMinutes.takeIf { it in 0L..1439L } ?: target.timeMinutes
                        val newRepeat = action.repeatDaily ?: target.repeatDaily
                        val newLabel = action.title.takeIf { it.isNotBlank() && it != action.matchTitle } ?: target.label
                        val res = repository.updateAlarm(
                            alarmId = target.id,
                            enabled = action.enabled,
                            repeatDaily = action.repeatDaily,
                            timeMinutes = action.timeMinutes.takeIf { it in 0L..1439L },
                            label = action.title.takeIf { it.isNotBlank() && it != action.matchTitle }
                        )
                        if (res.isSuccess) {
                            val updatedAlarm = target.copy(
                                label = newLabel,
                                timeMinutes = newTime,
                                enabled = newEnabled,
                                repeatDaily = newRepeat
                            )
                            val alarmIdx = alarms.indexOfFirst { it.id == target.id }
                            if (alarmIdx >= 0) alarms[alarmIdx] = updatedAlarm
                            if (newEnabled) onScheduleAlarm(updatedAlarm) else onCancelAlarm(target.id)
                            summary.add("Updated alarm $newLabel")
                        }
                    }
                }

                "DELETE_ALARM" -> {
                    val query = action.matchTitle.ifBlank { action.title }.trim()
                    if (query.equals("ALL", ignoreCase = true)) {
                        if (alarms.isNotEmpty()) {
                            alarms.forEach { onCancelAlarm(it.id) }
                            if (repository.deleteAllAlarms(alarms.toList()).isSuccess) {
                                summary.add("Deleted all ${alarms.size} alarm(s)")
                                alarms.clear()
                            }
                        }
                    } else {
                        val target = alarms.firstOrNull {
                            query.isNotEmpty() && it.label.contains(query, ignoreCase = true)
                        }
                        if (target != null) {
                            onCancelAlarm(target.id)
                            if (repository.deleteAlarm(target.id).isSuccess) {
                                alarms.removeAll { it.id == target.id }
                                summary.add("Deleted alarm ${target.label}")
                            }
                        }
                    }
                }

                "ADD_TIMER" -> {
                    val label = action.title.ifBlank { "AI Timer" }
                    val secs = when {
                        action.durationSeconds in 1L..86400L -> action.durationSeconds
                        action.durationMinutes in 1L..1440L -> action.durationMinutes * 60L
                        else -> 1500L
                    }
                    repository.addTimer(
                        label = label,
                        durationSeconds = secs,
                        selectedForBatch = true,
                        groupName = action.groupName
                    ).onSuccess { newId ->
                        timers.add(TimerItem(id = newId, label = label, durationSeconds = secs, groupName = action.groupName))
                        summary.add("Timer $label (${formatDurationCompact(secs)})")
                    }.onFailure { err ->
                        failures.add("Timer \"$label\": ${err.localizedMessage ?: "save failed"}")
                    }
                }

                "DELETE_TIMER" -> {
                    val query = action.matchTitle.ifBlank { action.title }.trim()
                    val target = timers.firstOrNull {
                        query.isNotEmpty() && it.label.contains(query, ignoreCase = true)
                    }
                    if (target != null && repository.deleteTimer(target.id).isSuccess) {
                        timers.removeAll { it.id == target.id }
                        summary.add("Deleted timer ${target.label}")
                    }
                }

                "DELETE_TAG" -> {
                    val query = action.matchTitle.ifBlank { action.title }.trim()
                    val target = tags.firstOrNull {
                        query.isNotEmpty() && (it.name.contains(query, ignoreCase = true) || it.id.equals(query, ignoreCase = true))
                    }
                    if (target != null && repository.deleteCustomTag(target.id).isSuccess) {
                        tags.removeAll { it.id == target.id }
                        summary.add("Deleted tag ${target.name}")
                    }
                }

                "UPDATE_AUTO_SETTINGS" -> {
                    val updates = mutableMapOf<String, Any>()
                    action.autoAlarmEnabled?.let { updates["autoAlarmEnabled"] = it }
                    if (action.autoAlarmLeadMinutes in 0L..120L) {
                        updates["autoAlarmLeadMinutes"] = action.autoAlarmLeadMinutes
                    }
                    action.autoTimerEnabled?.let { updates["autoTimerEnabled"] = it }
                    action.earlyAlertEnabled?.let { updates["earlyAlertEnabled"] = it }
                    action.darkTheme?.let { updates["darkTheme"] = it }
                    if (updates.isNotEmpty()) {
                        pendingPrefUpdates.putAll(updates)
                        pendingPrefSummary.add("Updated app automation settings")
                        currentPrefs = currentPrefs.copy(
                            autoAlarmEnabled = action.autoAlarmEnabled ?: currentPrefs.autoAlarmEnabled,
                            autoAlarmLeadMinutes = if (action.autoAlarmLeadMinutes in 0L..120L) action.autoAlarmLeadMinutes else currentPrefs.autoAlarmLeadMinutes,
                            autoTimerEnabled = action.autoTimerEnabled ?: currentPrefs.autoTimerEnabled,
                            earlyAlertEnabled = action.earlyAlertEnabled ?: currentPrefs.earlyAlertEnabled,
                            darkTheme = action.darkTheme ?: currentPrefs.darkTheme
                        )
                    }
                }

                "SYNC_ALARMS_FROM_SCHEDULES" -> {
                    val existingScheduleIds = alarms.mapNotNull { it.scheduleId.takeIf(String::isNotBlank) }.toSet()
                    val candidates = schedules.filter { it.enabled && it.id !in existingScheduleIds }
                    var createdCount = 0
                    candidates.forEach { item ->
                        val triggerMin = (item.timeMinutes - preferences.autoAlarmLeadMinutes).coerceIn(0L, 1439L)
                        repository.addAlarm(
                            label = item.title,
                            timeMinutes = triggerMin,
                            enabled = true,
                            fromSchedule = true,
                            scheduleId = item.id,
                            tagId = item.tagId,
                            repeatDaily = item.permanent || item.durationHours >= 24L
                        ).onSuccess { alarm ->
                            alarms.add(alarm)
                            onScheduleAlarm(alarm)
                            createdCount++
                        }
                    }
                    if (createdCount > 0) {
                        summary.add("Synced $createdCount schedule alarm(s)")
                    } else {
                        summary.add("Schedule alarms already up to date")
                    }
                }

                "SYNC_TIMERS_FROM_SCHEDULES" -> {
                    val existingScheduleIds = timers.mapNotNull { it.scheduleId.takeIf(String::isNotBlank) }.toSet()
                    val candidates = schedules.filter { it.enabled && it.id !in existingScheduleIds }
                    var createdCount = 0
                    candidates.forEach { item ->
                        val secs = (item.durationMinutes * 60L).coerceIn(1L, 86400L)
                        repository.addTimer(
                            label = item.title,
                            durationSeconds = secs,
                            selectedForBatch = true,
                            fromSchedule = true,
                            scheduleId = item.id,
                            groupName = BuiltInTags.displayName(item.tagId, tags)
                        ).onSuccess { newId ->
                            timers.add(TimerItem(id = newId, label = item.title, durationSeconds = secs, scheduleId = item.id))
                            createdCount++
                        }
                    }
                    if (createdCount > 0) {
                        summary.add("Synced $createdCount schedule timer(s)")
                    } else {
                        summary.add("Schedule timers already up to date")
                    }
                }
            }
        }

        // Flush all coalesced preference updates in a single repository write
        if (pendingPrefUpdates.isNotEmpty()) {
            if (repository.updatePreferencesFields(pendingPrefUpdates).isSuccess) {
                modifiedPrefKeys.addAll(pendingPrefUpdates.keys)
                summary.addAll(pendingPrefSummary)
            } else {
                failures.add("Could not update app preferences")
                currentPrefs = preferences
            }
        }

        // Execute parallel ADD_SCHEDULE batch after tags are resolved/created
        if (useParallelAddSchedules) {
            data class PreparedAdd(
                val action: AiActionInstruction,
                val draft: ScheduleDraft,
                val sortOrder: Long
            )
            val prepared = mutableListOf<PreparedAdd>()
            for (action in addScheduleActions) {
                val title = action.title.trim()
                if (title.isEmpty()) {
                    failures.add("Skipped a schedule item with an empty title")
                    continue
                }
                val resolvedTagId = resolveOrCreateTagId(
                    raw = action.tagId,
                    tags = tags,
                    tagAliasToRealId = tagAliasToRealId,
                    defaultCustomTagId = lastCreatedCustomTagId,
                    repository = repository,
                    summary = summary,
                    failures = failures
                )
                val timeMin = if (action.timeMinutes in 0L..1439L) action.timeMinutes else 540L
                val durMin = if (action.durationMinutes in 1L..1440L) action.durationMinutes else 45L
                val isPerm = action.permanent ?: true
                val tempHours = if (action.durationHours in 1L..87600L) action.durationHours else 24L
                val repeatDaysClean = normalizeRepeatDays(action.repeatDays.orEmpty())
                val draft = ScheduleDraft(
                    title = title,
                    notes = action.notes,
                    tagId = resolvedTagId,
                    timeMinutes = timeMin,
                    durationMinutes = durMin,
                    enabled = action.enabled ?: true,
                    autoAlarm = true,
                    autoTimer = false,
                    permanent = isPerm,
                    tempDurationHours = tempHours,
                    repeatDays = repeatDaysClean
                )
                prepared.add(PreparedAdd(action = action, draft = draft, sortOrder = nextOrder++))
            }

            val results = coroutineScope {
                prepared.map { item ->
                    async {
                        item to repository.addScheduleItem(item.draft, item.sortOrder)
                    }
                }.awaitAll()
            }

            for ((item, res) in results) {
                val draft = item.draft
                res.onSuccess { newId ->
                    schedules.add(
                        ScheduleItem(
                            id = newId,
                            title = draft.title,
                            notes = draft.notes,
                            tagId = draft.tagId,
                            timeMinutes = draft.timeMinutes,
                            durationMinutes = draft.durationMinutes,
                            enabled = draft.enabled,
                            sortOrder = item.sortOrder,
                            permanent = draft.permanent,
                            durationHours = if (draft.permanent) 0L else draft.tempDurationHours,
                            repeatDays = draft.repeatDays
                        )
                    )
                    scheduleFocusTagId = draft.tagId
                    val tempNote = if (draft.permanent) "" else " (${draft.tempDurationHours}h temp)"
                    val dayNote = if (draft.repeatDays.isNotEmpty()) ", ${com.example.data.formatRepeatDaysLabel(draft.repeatDays)}" else ""
                    val tagLabel = BuiltInTags.displayName(draft.tagId, tags)
                    summary.add("Added ${draft.title} ($tagLabel, ${formatTime12h(draft.timeMinutes)}$dayNote)$tempNote")
                }.onFailure { err ->
                    runCatching { Log.w(EXEC_TAG, "ADD_SCHEDULE failed for ${draft.title}", err) }
                    failures.add("Schedule \"${draft.title}\": ${err.localizedMessage ?: "save failed"}")
                }
            }
        }

        val finalFocusId = scheduleFocusTagId ?: tagOnlyFocusId
        val finalFocusName = finalFocusId?.let { BuiltInTags.displayName(it, tags) }

        val finalScheduleMap = schedules.associateBy { it.id }
        val finalTagMap = tags.associateBy { it.id }
        val finalAlarmMap = alarms.associateBy { it.id }
        val finalTimerMap = timers.associateBy { it.id }

        val beforeScheduleSnaps = mutableListOf<ScheduleSnapshotRecord>()
        val afterScheduleSnaps = mutableListOf<ScheduleSnapshotRecord>()
        initialScheduleMap.forEach { (id, beforeItem) ->
            val afterItem = finalScheduleMap[id]
            if (afterItem == null) {
                beforeScheduleSnaps.add(ScheduleSnapshotRecord.fromScheduleItem(beforeItem))
            } else if (afterItem != beforeItem) {
                beforeScheduleSnaps.add(ScheduleSnapshotRecord.fromScheduleItem(beforeItem))
                afterScheduleSnaps.add(ScheduleSnapshotRecord.fromScheduleItem(afterItem))
            }
        }
        finalScheduleMap.forEach { (id, afterItem) ->
            if (id !in initialScheduleMap) {
                afterScheduleSnaps.add(ScheduleSnapshotRecord.fromScheduleItem(afterItem))
            }
        }

        val beforeTagSnaps = mutableListOf<TagSnapshotRecord>()
        val afterTagSnaps = mutableListOf<TagSnapshotRecord>()
        initialTagMap.forEach { (id, beforeTag) ->
            val afterTag = finalTagMap[id]
            if (afterTag == null) {
                beforeTagSnaps.add(TagSnapshotRecord.fromCustomTag(beforeTag))
            } else if (afterTag != beforeTag) {
                beforeTagSnaps.add(TagSnapshotRecord.fromCustomTag(beforeTag))
                afterTagSnaps.add(TagSnapshotRecord.fromCustomTag(afterTag))
            }
        }
        finalTagMap.forEach { (id, afterTag) ->
            if (id !in initialTagMap) {
                afterTagSnaps.add(TagSnapshotRecord.fromCustomTag(afterTag))
            }
        }

        val beforeAlarmSnaps = mutableListOf<AlarmSnapshotRecord>()
        val afterAlarmSnaps = mutableListOf<AlarmSnapshotRecord>()
        initialAlarmMap.forEach { (id, beforeAlarm) ->
            val afterAlarm = finalAlarmMap[id]
            if (afterAlarm == null) {
                beforeAlarmSnaps.add(AlarmSnapshotRecord.fromAlarmItem(beforeAlarm))
            } else if (afterAlarm != beforeAlarm) {
                beforeAlarmSnaps.add(AlarmSnapshotRecord.fromAlarmItem(beforeAlarm))
                afterAlarmSnaps.add(AlarmSnapshotRecord.fromAlarmItem(afterAlarm))
            }
        }
        finalAlarmMap.forEach { (id, afterAlarm) ->
            if (id !in initialAlarmMap) {
                afterAlarmSnaps.add(AlarmSnapshotRecord.fromAlarmItem(afterAlarm))
            }
        }

        val beforeTimerSnaps = mutableListOf<TimerSnapshotRecord>()
        val afterTimerSnaps = mutableListOf<TimerSnapshotRecord>()
        initialTimerMap.forEach { (id, beforeTimer) ->
            val afterTimer = finalTimerMap[id]
            if (afterTimer == null) {
                beforeTimerSnaps.add(TimerSnapshotRecord.fromTimerItem(beforeTimer))
            } else if (afterTimer != beforeTimer) {
                beforeTimerSnaps.add(TimerSnapshotRecord.fromTimerItem(beforeTimer))
                afterTimerSnaps.add(TimerSnapshotRecord.fromTimerItem(afterTimer))
            }
        }
        finalTimerMap.forEach { (id, afterTimer) ->
            if (id !in initialTimerMap) {
                afterTimerSnaps.add(TimerSnapshotRecord.fromTimerItem(afterTimer))
            }
        }

        val beforePrefsSnap = if (modifiedPrefKeys.isNotEmpty()) {
            buildPartialPrefsSnapshot(preferences, modifiedPrefKeys)
        } else null
        val afterPrefsSnap = if (modifiedPrefKeys.isNotEmpty()) {
            buildPartialPrefsSnapshot(currentPrefs, modifiedPrefKeys)
        } else null

        val hasUndoableChanges = beforeScheduleSnaps.isNotEmpty() || afterScheduleSnaps.isNotEmpty() ||
            beforeTagSnaps.isNotEmpty() || afterTagSnaps.isNotEmpty() ||
            beforeAlarmSnaps.isNotEmpty() || afterAlarmSnaps.isNotEmpty() ||
            beforeTimerSnaps.isNotEmpty() || afterTimerSnaps.isNotEmpty() ||
            beforePrefsSnap != null

        val undoEntry = if (hasUndoableChanges) {
            val primaryDomain = when {
                beforeScheduleSnaps.isNotEmpty() || afterScheduleSnaps.isNotEmpty() -> UndoDomain.SCHEDULES
                beforeAlarmSnaps.isNotEmpty() || afterAlarmSnaps.isNotEmpty() -> UndoDomain.ALARMS
                beforeTimerSnaps.isNotEmpty() || afterTimerSnaps.isNotEmpty() -> UndoDomain.TIMERS
                modifiedPrefKeys.any { it == "darkTheme" || it.endsWith("ColorName") } -> UndoDomain.THEME
                beforePrefsSnap != null -> UndoDomain.SETTINGS
                else -> UndoDomain.TAGS
            }
            val titleNote = summary.firstOrNull() ?: "Applied ${summary.size} AI change(s)"
            val detailNote = summary.drop(1).take(3).joinToString(" • ").ifBlank {
                finalFocusName?.let { "Section: $it" }.orEmpty()
            }
            GlobalUndoEntry(
                domain = primaryDomain,
                title = "AI: $titleNote",
                detail = detailNote,
                beforeSchedules = beforeScheduleSnaps,
                afterSchedules = afterScheduleSnaps,
                beforeAlarms = beforeAlarmSnaps,
                afterAlarms = afterAlarmSnaps,
                beforeTimers = beforeTimerSnaps,
                afterTimers = afterTimerSnaps,
                beforeTags = beforeTagSnaps,
                afterTags = afterTagSnaps,
                beforePrefs = beforePrefsSnap,
                afterPrefs = afterPrefsSnap
            )
        } else null

        AiExecutionReport(
            appliedNotes = summary,
            failedNotes = failures,
            focusTagId = finalFocusId,
            focusTagName = finalFocusName,
            undoEntry = undoEntry,
            scheduleChangeBefore = beforeScheduleSnaps,
            scheduleChangeAfter = afterScheduleSnaps,
            primaryScheduleTagId = scheduleFocusTagId
                ?: beforeScheduleSnaps.firstOrNull()?.tagId
                ?: afterScheduleSnaps.firstOrNull()?.tagId
        )
    }

    private fun buildPartialPrefsSnapshot(
        prefs: AppPreferences,
        keys: Set<String>
    ): PreferencesSnapshotRecord = PreferencesSnapshotRecord(
        collegeColorName = if ("collegeColorName" in keys) prefs.collegeColorName else null,
        vacationColorName = if ("vacationColorName" in keys) prefs.vacationColorName else null,
        addItemColorName = if ("addItemColorName" in keys) prefs.addItemColorName else null,
        alarmsColorName = if ("alarmsColorName" in keys) prefs.alarmsColorName else null,
        timersColorName = if ("timersColorName" in keys) prefs.timersColorName else null,
        aiColorName = if ("aiColorName" in keys) prefs.aiColorName else null,
        tagsColorName = if ("tagsColorName" in keys) prefs.tagsColorName else null,
        settingsColorName = if ("settingsColorName" in keys) prefs.settingsColorName else null,
        darkTheme = if ("darkTheme" in keys) prefs.darkTheme else null,
        autoAlarmEnabled = if ("autoAlarmEnabled" in keys) prefs.autoAlarmEnabled else null,
        autoAlarmLeadMinutes = if ("autoAlarmLeadMinutes" in keys) prefs.autoAlarmLeadMinutes else null,
        autoTimerEnabled = if ("autoTimerEnabled" in keys) prefs.autoTimerEnabled else null,
        earlyAlertEnabled = if ("earlyAlertEnabled" in keys) prefs.earlyAlertEnabled else null
    )

    private fun registerTagAliases(map: MutableMap<String, String>, realId: String, vararg aliases: String) {
        map[realId.lowercase(Locale.US)] = realId
        for (alias in aliases) {
            val trimmed = alias.trim()
            if (trimmed.isNotEmpty()) {
                map[trimmed.lowercase(Locale.US)] = realId
                val norm = normalizeTagKey(trimmed)
                if (norm.isNotEmpty()) map[norm] = realId
            }
        }
    }

    private fun findMatchingCustomTag(raw: String, customTags: List<CustomTag>): CustomTag? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val norm = normalizeTagKey(trimmed)
        customTags.firstOrNull {
            it.id.equals(trimmed, ignoreCase = true) || it.name.trim().equals(trimmed, ignoreCase = true)
        }?.let { return it }
        if (norm.isNotEmpty()) {
            customTags.firstOrNull { normalizeTagKey(it.name) == norm }?.let { return it }
            val candidates = customTags.filter { tag ->
                val tagNorm = normalizeTagKey(tag.name)
                tagNorm.length >= 3 && (norm.startsWith(tagNorm) || norm.endsWith(tagNorm) || norm.contains(tagNorm))
            }
            if (candidates.size == 1) return candidates.first()
        }
        return null
    }

    private fun resolveExistingTagId(
        raw: String,
        customTags: List<CustomTag>,
        tagAliasToRealId: Map<String, String>
    ): String? {
        val cleaned = raw.trim().lowercase(Locale.US)
        if (cleaned.isEmpty()) return null
        when (cleaned) {
            "college", "school", "classes" -> return BuiltInTags.COLLEGE
            "vacation", "holiday", "trip" -> return BuiltInTags.VACATION
            "call_list", "call list", "calls", "calllist" -> return BuiltInTags.CALL_LIST
        }
        tagAliasToRealId[cleaned]?.let { return it }
        val norm = normalizeTagKey(cleaned)
        if (norm.isNotEmpty()) {
            tagAliasToRealId[norm]?.let { return it }
        }
        findMatchingCustomTag(raw, customTags)?.let { return it.id }
        return null
    }

    private suspend fun resolveOrCreateTagId(
        raw: String,
        tags: MutableList<CustomTag>,
        tagAliasToRealId: MutableMap<String, String>,
        defaultCustomTagId: String?,
        repository: ChronoDataSource,
        summary: MutableList<String>,
        failures: MutableList<String>
    ): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return defaultCustomTagId ?: BuiltInTags.COLLEGE
        }
        resolveExistingTagId(trimmed, tags, tagAliasToRealId)?.let { return it }

        // Auto-create referenced custom tag (e.g. "DSTLPUT") instead of silently dumping into College
        val cleanName = trimmed.take(50)
        val order = (tags.maxOfOrNull { it.sortOrder } ?: 2L) + 1L
        return repository.addCustomTag(
            name = cleanName,
            colorName = "Magenta",
            permanent = true,
            durationHours = 0L,
            sortOrder = order
        ).fold(
            onSuccess = { newId ->
                tags.add(
                    CustomTag(
                        id = newId,
                        name = cleanName,
                        colorName = "Magenta",
                        permanent = true,
                        durationHours = 0L,
                        sortOrder = order
                    )
                )
                registerTagAliases(tagAliasToRealId, newId, cleanName, trimmed)
                summary.add("Created tag $cleanName")
                newId
            },
            onFailure = { err ->
                runCatching { Log.w(EXEC_TAG, "Auto-creating tag $cleanName failed", err) }
                failures.add("Could not create tag \"$cleanName\": ${err.localizedMessage ?: "failed"}")
                defaultCustomTagId ?: BuiltInTags.COLLEGE
            }
        )
    }
}
