package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.AlarmScheduler
import com.example.alarm.RingingAlertState
import com.example.alarm.TimerAlertController
import com.example.data.ActiveTimerRun
import com.example.data.AiActionInstruction
import com.example.data.AiChatMessage
import com.example.data.AiChatSession
import com.example.data.AiCustomizerService
import com.example.data.AiProviderConfig
import com.example.data.AiProviderStore
import com.example.data.AiTagSuggestion
import com.example.data.AlarmItem
import com.example.data.AppPreferences
import com.example.data.AiGeneratedThemeBundle
import com.example.data.BuiltInTags
import com.example.data.ChronoDataSource
import com.example.data.CustomTag
import com.example.data.ScheduleDraft
import com.example.data.ScheduleItem
import com.example.data.ScheduleConflictAiService
import com.example.data.SectionKey
import com.example.data.TimerItem
import com.example.data.UiState
import com.example.data.formatDurationCompact
import com.example.data.formatTime12h
import com.example.data.todayDateKey
import com.example.export.ImportedScheduleBundle
import com.example.ui.HealthLimitPreferences
import com.example.ui.theme.AppTypographyTheme
import com.example.ui.theme.NamedColorPalette
import com.example.ui.theme.ThemePreferenceCache
import com.example.updater.AutoSyncAndUpdatePreferences
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val VM_TAG = "ChronoViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface TagSuggestionUiState {
    data object Idle : TagSuggestionUiState
    data object Loading : TagSuggestionUiState
    data class Ready(val suggestion: AiTagSuggestion) : TagSuggestionUiState
    data class Error(val message: String) : TagSuggestionUiState
}

sealed interface ConflictResolutionUiState {
    data object Idle : ConflictResolutionUiState
    data object Loading : ConflictResolutionUiState
    data class Success(val response: AiConflictResolutionResponse) : ConflictResolutionUiState
    data class Error(val message: String) : ConflictResolutionUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChronoViewModel(
    private val repository: ChronoDataSource,
    private val aiService: AiCustomizerService,
    private val aiProviderStore: AiProviderStore,
    private val alarmScheduler: AlarmScheduler,
    private val currentUserId: String,
    private val isCloudMode: Boolean = true
) : ViewModel() {

    val aiProviderConfig: StateFlow<AiProviderConfig> = aiProviderStore.config

    private val _aiConnectionTestStatus = MutableStateFlow<Pair<Boolean, String>?>(null)
    val aiConnectionTestStatus: StateFlow<Pair<Boolean, String>?> = _aiConnectionTestStatus.asStateFlow()

    private val _isTestingAiConnection = MutableStateFlow(false)
    val isTestingAiConnection: StateFlow<Boolean> = _isTestingAiConnection.asStateFlow()

    private val _pendingFocusTagId = MutableStateFlow<String?>(null)
    val pendingFocusTagId: StateFlow<String?> = _pendingFocusTagId.asStateFlow()

    private val conflictAiService = ScheduleConflictAiService()
    private val _conflictResolutionState = MutableStateFlow<ConflictResolutionUiState>(ConflictResolutionUiState.Idle)
    val conflictResolutionState: StateFlow<ConflictResolutionUiState> = _conflictResolutionState.asStateFlow()
    private var conflictAnalysisJob: Job? = null

    fun consumePendingFocusTagId() {
        _pendingFocusTagId.value = null
    }

    fun clearConflictResolutionState() {
        conflictAnalysisJob?.cancel()
        conflictAnalysisJob = null
        _conflictResolutionState.value = ConflictResolutionUiState.Idle
    }

    fun analyzeScheduleConflictsWithAi(
        scopeSchedules: List<ScheduleItem>,
        report: ScheduleConflictReport,
        maxStudyMinutes: Int,
        stretchBreakMinutes: Int
    ) {
        if (!report.hasConflicts) {
            _conflictResolutionState.value = ConflictResolutionUiState.Idle
            return
        }
        conflictAnalysisJob?.cancel()
        val customTags = currentCustomTags()
        conflictAnalysisJob = viewModelScope.launch {
            _conflictResolutionState.value = ConflictResolutionUiState.Loading
            try {
                val result = conflictAiService.suggestConflictResolutions(
                    schedules = scopeSchedules,
                    conflicts = report.conflicts,
                    freeGaps = report.freeGaps,
                    customTags = customTags,
                    maxStudyMinutes = maxStudyMinutes,
                    stretchBreakMinutes = stretchBreakMinutes
                )
                result.fold(
                    onSuccess = { response ->
                        _conflictResolutionState.value = ConflictResolutionUiState.Success(response)
                    },
                    onFailure = { error ->
                        _conflictResolutionState.value = ConflictResolutionUiState.Error(
                            error.localizedMessage ?: "Failed to analyze conflicts with Gemini AI."
                        )
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Conflict analysis coroutine failed", e)
                _conflictResolutionState.value = ConflictResolutionUiState.Error(
                    e.localizedMessage ?: "Unexpected error analyzing schedule conflicts."
                )
            }
        }
    }

    fun applyAiConflictResolutionOption(
        option: AiConflictResolutionOption,
        syncPhoneAlarms: Boolean = true
    ) {
        if (option.moves.isEmpty()) return
        val schedulesById = currentSchedules().associateBy { it.id }
        val affectedItems = option.moves.mapNotNull { schedulesById[it.scheduleId] }
        if (affectedItems.isEmpty()) return

        val movedIds = affectedItems.map { it.id }.toSet()
        val today = todayDateKey()

        option.moves.forEach { move ->
            val oldKey = ScheduledMultiTimerPlanner.slotKey(today, move.scheduleId, move.originalTimeMinutes)
            val newKey = ScheduledMultiTimerPlanner.slotKey(today, move.scheduleId, move.suggestedTimeMinutes)
            autoCompletedScheduleKeys.remove(oldKey)
            autoTriggeredSlotKeys.remove(oldKey)
            dismissedSlotKeys.remove(oldKey)
            autoCompletedScheduleKeys.remove(newKey)
            autoTriggeredSlotKeys.remove(newKey)
            dismissedSlotKeys.remove(newKey)
        }

        val staleRuns = _activeTimers.value.filter { it.scheduleId in movedIds }
        if (staleRuns.isNotEmpty()) {
            stopAndCancelTimerRuns(staleRuns)
            _activeTimers.value = _activeTimers.value.filterNot { it.scheduleId in movedIds }
        }
        lastStaleTimerSweepSignature = null

        viewModelScope.launch {
            val prefs = preferencesState.value
            val alarmsBySchedule = currentAlarms().groupBy { it.scheduleId }
            var movedCount = 0
            val movedBefore = mutableListOf<ScheduleSnapshotRecord>()
            val movedAfter = mutableListOf<ScheduleSnapshotRecord>()
            val alarmsBeforeUndo = mutableListOf<AlarmSnapshotRecord>()
            val alarmsAfterUndo = mutableListOf<AlarmSnapshotRecord>()
            option.moves.forEach { move ->
                val item = schedulesById[move.scheduleId] ?: return@forEach
                val res = repository.updateScheduleItem(
                    scheduleId = item.id,
                    timeMinutes = move.suggestedTimeMinutes
                )
                if (res.isSuccess) {
                    movedCount++
                    movedBefore.add(ScheduleSnapshotRecord.fromScheduleItem(item))
                    movedAfter.add(
                        ScheduleSnapshotRecord.fromScheduleItem(
                            item.copy(timeMinutes = move.suggestedTimeMinutes)
                        )
                    )
                    if (syncPhoneAlarms) {
                        val triggerMin = (move.suggestedTimeMinutes - prefs.autoAlarmLeadMinutes).coerceIn(0L, 1439L)
                        alarmsBySchedule[item.id].orEmpty().forEach { alarm ->
                            alarmsBeforeUndo.add(AlarmSnapshotRecord.fromAlarmItem(alarm))
                            repository.updateAlarm(
                                alarmId = alarm.id,
                                enabled = true,
                                timeMinutes = triggerMin,
                                label = item.title
                            ).onSuccess {
                                val updatedAlarm = alarm.copy(
                                    enabled = true,
                                    timeMinutes = triggerMin,
                                    label = item.title
                                )
                                scheduleAlarmIfAllowed(updatedAlarm)
                                alarmsAfterUndo.add(AlarmSnapshotRecord.fromAlarmItem(updatedAlarm))
                            }
                        }
                    }
                }
            }
            if (movedBefore.isNotEmpty()) {
                recordScheduleHistory(
                    changeType = ScheduleChangeType.AI_CONFLICT_FIX,
                    summary = "AI resolved conflict: ${option.optionTitle} ($movedCount event${if (movedCount == 1) "" else "s"})",
                    affectedTagId = movedBefore.first().tagId,
                    beforeSnapshots = movedBefore,
                    afterSnapshots = movedAfter
                )
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.SCHEDULES,
                        title = "AI Conflict Fix: ${option.optionTitle}",
                        detail = "Rescheduled $movedCount event(s)",
                        beforeSchedules = movedBefore,
                        afterSchedules = movedAfter,
                        beforeAlarms = alarmsBeforeUndo,
                        afterAlarms = alarmsAfterUndo
                    )
                )
            }
            _conflictResolutionState.value = ConflictResolutionUiState.Idle
            syncScheduledTimersWithClock()
            if (movedCount > 0) {
                postNotice("AI resolved conflicts: rescheduled $movedCount event${if (movedCount > 1) "s" else ""}")
            } else {
                postNotice("Could not apply conflict reschedule")
            }
        }
    }

    fun applySkippedClassHealthyShift(plan: SkippedClassShiftPlan) {
        if (plan.slots.isEmpty()) return
        val existingSchedules = currentSchedules()
        val movedIds = plan.slots.map { it.sourceItem.id }.toSet()
        val today = todayDateKey()

        plan.slots.forEach { slot ->
            val oldKey = ScheduledMultiTimerPlanner.slotKey(today, slot.sourceItem.id, slot.originalTimeMinutes)
            val newKey = ScheduledMultiTimerPlanner.slotKey(today, slot.sourceItem.id, slot.shiftedStartMinutes)
            autoCompletedScheduleKeys.remove(oldKey)
            autoTriggeredSlotKeys.remove(oldKey)
            dismissedSlotKeys.remove(oldKey)
            autoCompletedScheduleKeys.remove(newKey)
            autoTriggeredSlotKeys.remove(newKey)
            dismissedSlotKeys.remove(newKey)
        }

        val staleRuns = _activeTimers.value.filter { it.scheduleId in movedIds }
        if (staleRuns.isNotEmpty()) {
            stopAndCancelTimerRuns(staleRuns)
            _activeTimers.value = _activeTimers.value.filterNot { it.scheduleId in movedIds }
        }
        lastStaleTimerSweepSignature = null

        viewModelScope.launch {
            val prefs = preferencesState.value
            val alarmsBySchedule = currentAlarms().groupBy { it.scheduleId }
            val timersBySchedule = currentTimers().groupBy { it.scheduleId }
            var nextSortOrder = (existingSchedules.maxOfOrNull { it.sortOrder } ?: -1L) + 1L
            val beforeSnapshots = plan.slots
                .distinctBy { it.sourceItem.id }
                .map { ScheduleSnapshotRecord.fromScheduleItem(it.sourceItem) }
            val afterSnapshots = mutableListOf<ScheduleSnapshotRecord>()
            val beforeAlarmsUndo = mutableListOf<AlarmSnapshotRecord>()
            val afterAlarmsUndo = mutableListOf<AlarmSnapshotRecord>()
            val beforeTimersUndo = mutableListOf<TimerSnapshotRecord>()
            val afterTimersUndo = mutableListOf<TimerSnapshotRecord>()
            var appliedCount = 0
            var deferredAppliedCount = 0

            plan.slots.forEach { slot ->
                val src = slot.sourceItem
                val targetEnabled = !slot.deferredOverDailyCap
                val updatedNote = if (slot.deferredOverDailyCap && !src.notes.contains("Daily cap", ignoreCase = true)) {
                    val base = src.notes.trim()
                    if (base.isEmpty()) slot.deferralReason else "$base • ${slot.deferralReason}"
                } else {
                    src.notes
                }

                if (slot.isPrimaryReplacement) {
                    val res = repository.updateScheduleItem(
                        scheduleId = src.id,
                        title = slot.resultingTitle,
                        notes = updatedNote,
                        timeMinutes = slot.shiftedStartMinutes,
                        durationMinutes = slot.shiftedDurationMinutes,
                        enabled = targetEnabled
                    )
                    if (res.isSuccess) {
                        appliedCount++
                        if (!targetEnabled) deferredAppliedCount++
                        afterSnapshots.add(
                            ScheduleSnapshotRecord.fromScheduleItem(
                                src.copy(
                                    title = slot.resultingTitle,
                                    notes = updatedNote,
                                    timeMinutes = slot.shiftedStartMinutes,
                                    durationMinutes = slot.shiftedDurationMinutes,
                                    enabled = targetEnabled
                                )
                            )
                        )
                        val triggerMin = (slot.shiftedStartMinutes - prefs.autoAlarmLeadMinutes).coerceIn(0L, 1439L)
                        alarmsBySchedule[src.id].orEmpty().forEach { alarm ->
                            beforeAlarmsUndo.add(AlarmSnapshotRecord.fromAlarmItem(alarm))
                            repository.updateAlarm(
                                alarmId = alarm.id,
                                enabled = targetEnabled,
                                timeMinutes = triggerMin,
                                label = slot.resultingTitle
                            ).onSuccess {
                                val updatedAlarm = alarm.copy(
                                    enabled = targetEnabled,
                                    timeMinutes = triggerMin,
                                    label = slot.resultingTitle
                                )
                                if (updatedAlarm.enabled) scheduleAlarmIfAllowed(updatedAlarm)
                                else alarmScheduler.cancelAlarm(updatedAlarm.id)
                                afterAlarmsUndo.add(AlarmSnapshotRecord.fromAlarmItem(updatedAlarm))
                            }
                        }
                        val nextTimerSec = (slot.shiftedDurationMinutes * 60L).coerceIn(1L, 86400L)
                        timersBySchedule[src.id].orEmpty().forEach { timer ->
                            beforeTimersUndo.add(TimerSnapshotRecord.fromTimerItem(timer))
                            if (repository.updateTimerDuration(timer.id, nextTimerSec).isSuccess) {
                                afterTimersUndo.add(TimerSnapshotRecord.fromTimerItem(timer.copy(durationSeconds = nextTimerSec)))
                            }
                        }
                    }
                } else {
                    val tempHours = if (src.durationHours > 0L) src.durationHours else 24L
                    val splitDraft = ScheduleDraft(
                        title = slot.resultingTitle,
                        notes = updatedNote,
                        tagId = src.tagId,
                        timeMinutes = slot.shiftedStartMinutes,
                        durationMinutes = slot.shiftedDurationMinutes,
                        enabled = targetEnabled,
                        autoAlarm = src.autoAlarm,
                        autoTimer = src.autoTimer,
                        permanent = src.permanent,
                        tempDurationHours = tempHours,
                        repeatDays = src.repeatDays
                    )
                    repository.addScheduleItem(splitDraft, nextSortOrder++).onSuccess { newId ->
                        appliedCount++
                        if (!targetEnabled) deferredAppliedCount++
                        afterSnapshots.add(ScheduleSnapshotRecord.fromDraft(splitDraft, id = newId))
                        if (targetEnabled && prefs.autoAlarmEnabled && splitDraft.autoAlarm) {
                            val triggerMin = (splitDraft.timeMinutes - prefs.autoAlarmLeadMinutes).coerceIn(0L, 1439L)
                            repository.addAlarm(
                                label = splitDraft.title,
                                timeMinutes = triggerMin,
                                enabled = true,
                                fromSchedule = true,
                                scheduleId = newId,
                                tagId = splitDraft.tagId,
                                repeatDaily = splitDraft.permanent || splitDraft.tempDurationHours >= 24L
                            ).onSuccess { createdAlarm ->
                                scheduleAlarmIfAllowed(createdAlarm)
                                afterAlarmsUndo.add(AlarmSnapshotRecord.fromAlarmItem(createdAlarm))
                            }
                        }
                        if (targetEnabled && prefs.autoTimerEnabled && splitDraft.autoTimer) {
                            val durSec = (splitDraft.durationMinutes * 60L).coerceIn(1L, 86400L)
                            val grp = BuiltInTags.displayName(splitDraft.tagId, currentCustomTags())
                            repository.addTimer(
                                label = splitDraft.title,
                                durationSeconds = durSec,
                                selectedForBatch = true,
                                fromSchedule = true,
                                scheduleId = newId,
                                groupName = grp
                            ).onSuccess { tId ->
                                afterTimersUndo.add(
                                    TimerSnapshotRecord(
                                        id = tId,
                                        label = splitDraft.title,
                                        durationSeconds = durSec,
                                        selectedForBatch = true,
                                        fromSchedule = true,
                                        scheduleId = newId,
                                        groupName = grp
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (afterSnapshots.isNotEmpty()) {
                val activeCount = appliedCount - deferredAppliedCount
                recordScheduleHistory(
                    changeType = ScheduleChangeType.HEALTHY_SHIFT,
                    summary = "Healthy shift: ${plan.selectedSourceClassCount} skipped class(es) -> $activeCount active block(s), ${plan.stretchBreakCount} stretch break(s)",
                    affectedTagId = beforeSnapshots.firstOrNull()?.tagId ?: BuiltInTags.COLLEGE,
                    beforeSnapshots = beforeSnapshots,
                    afterSnapshots = afterSnapshots
                )
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.SCHEDULES,
                        title = "Healthy Shift (${plan.selectedSourceClassCount} skipped)",
                        detail = "$activeCount block(s) shifted starting ${formatTime12h(plan.anchorStartMinutes)}",
                        beforeSchedules = beforeSnapshots,
                        afterSchedules = afterSnapshots,
                        beforeAlarms = beforeAlarmsUndo,
                        afterAlarms = afterAlarmsUndo,
                        beforeTimers = beforeTimersUndo,
                        afterTimers = afterTimersUndo
                    )
                )
            }
            syncScheduledTimersWithClock()
            refreshStatusNotifications()
            if (appliedCount > 0) {
                val deferNote = if (deferredAppliedCount > 0) " ($deferredAppliedCount paused at ${plan.dailySittingCapMinutes}m daily cap)" else ""
                postNotice("Shifted ${plan.selectedSourceClassCount} class(es) into healthy blocks$deferNote")
            } else {
                postNotice("Could not apply skipped class healthy shift")
            }
        }
    }

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(VM_TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val schedulesState: StateFlow<UiState<List<ScheduleItem>>> =
        repository.observeSchedules(currentUserId).toUiState("schedules")

    val customTagsState: StateFlow<UiState<List<CustomTag>>> =
        repository.observeCustomTags(currentUserId).toUiState("tags")

    val alarmsState: StateFlow<UiState<List<AlarmItem>>> =
        repository.observeAlarms(currentUserId).toUiState("alarms")

    val timersState: StateFlow<UiState<List<TimerItem>>> =
        repository.observeTimers(currentUserId).toUiState("timers")

    val preferencesState: StateFlow<AppPreferences> =
        repository.observePreferences(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(VM_TAG, "Error observing preferences", firestoreError ?: error)
                emit(AppPreferences())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = AppPreferences()
            )

    val aiSessionsState: StateFlow<UiState<List<AiChatSession>>> =
        repository.observeAiSessions(currentUserId).toUiState("AI sessions")

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    val activeMessagesState: StateFlow<List<AiChatMessage>> = _activeSessionId
        .flatMapLatest { sessionId ->
            if (sessionId.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                repository.observeAiMessages(currentUserId, sessionId)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(VM_TAG, "Error observing AI messages", firestoreError ?: error)
                        emit(emptyList())
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    private val _aiLoading = MutableStateFlow(false)
    val aiLoading: StateFlow<Boolean> = _aiLoading.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _lastFailedAiPrompt = MutableStateFlow<Pair<String, String>?>(null)
    val canRetryAiPrompt: StateFlow<Boolean> = _lastFailedAiPrompt
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    private val _tagSuggestionState = MutableStateFlow<TagSuggestionUiState>(TagSuggestionUiState.Idle)
    val tagSuggestionState: StateFlow<TagSuggestionUiState> = _tagSuggestionState.asStateFlow()

    private val _activeTimers = MutableStateFlow<List<ActiveTimerRun>>(emptyList())
    val activeTimers: StateFlow<List<ActiveTimerRun>> = _activeTimers.asStateFlow()

    private val restoredAutoTagId: String? = alarmScheduler.getActiveAutoTagPreference()

    private val _autoStartTagId = MutableStateFlow<String?>(restoredAutoTagId)
    val autoStartTagId: StateFlow<String?> = _autoStartTagId.asStateFlow()

    private val _isolateOtherTags = MutableStateFlow(alarmScheduler.getIsolateOtherTagsPreference())
    val isolateOtherTags: StateFlow<Boolean> = _isolateOtherTags.asStateFlow()

    private val _autoStartMinStartSeconds = MutableStateFlow<Long?>(
        if (restoredAutoTagId != null) {
            (ScheduledMultiTimerPlanner.currentSecondsOfDay() - ScheduledMultiTimerPlanner.AUTO_START_GRACE_SECONDS).coerceAtLeast(0L)
        } else null
    )
    val autoStartMinStartSeconds: StateFlow<Long?> = _autoStartMinStartSeconds.asStateFlow()

    private val _selectedTimerTagId = MutableStateFlow<String?>(restoredAutoTagId ?: BuiltInTags.COLLEGE)
    val selectedTimerTagId: StateFlow<String?> = _selectedTimerTagId.asStateFlow()

    private val _clockSecondsOfDay = MutableStateFlow(ScheduledMultiTimerPlanner.currentSecondsOfDay())
    val clockSecondsOfDay: StateFlow<Long> = _clockSecondsOfDay.asStateFlow()

    val ringingAlert: StateFlow<RingingAlertState?> = TimerAlertController.ringingState
    val hardwareButtonDismissEnabled: StateFlow<Boolean> = TimerAlertController.hardwareButtonDismissEnabled
    val persistentScreenAlertEnabled: StateFlow<Boolean> = TimerAlertController.persistentScreenAlertEnabled

    data class TimerCompletionCelebration(
        val id: Long,
        val label: String
    )

    private val _timerCompletionCelebration = MutableStateFlow<TimerCompletionCelebration?>(null)
    val timerCompletionCelebration: StateFlow<TimerCompletionCelebration?> =
        _timerCompletionCelebration.asStateFlow()

    fun clearTimerCompletionCelebration(celebrationId: Long) {
        if (_timerCompletionCelebration.value?.id == celebrationId) {
            _timerCompletionCelebration.value = null
        }
    }

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _lastSyncStatus = MutableStateFlow(
        if (isCloudMode) "Google Cloud Auto-Sync active" else "Local device storage active (no Gmail)"
    )
    val lastSyncStatus: StateFlow<String> = _lastSyncStatus.asStateFlow()

    private val _isAutoSyncing = MutableStateFlow(false)
    val isAutoSyncing: StateFlow<Boolean> = _isAutoSyncing.asStateFlow()

    private val _cloudSyncIntervalMinutes = MutableStateFlow(
        AutoSyncAndUpdatePreferences.DEFAULT_CLOUD_SYNC_INTERVAL_MINUTES
    )
    val cloudSyncIntervalMinutes: StateFlow<Int> = _cloudSyncIntervalMinutes.asStateFlow()

    private var lastSyncedContentSignature: Int? = null
    private var lastCloudSyncMillis: Long = 0L
    private var autoSyncDebounceJob: Job? = null

    private val pomodoroStatsPrefs = alarmScheduler.appContext.getSharedPreferences(
        "chronosync_pomodoro_stats_v1",
        android.content.Context.MODE_PRIVATE
    )

    private val _pomodoroState = MutableStateFlow(loadInitialPomodoroState())
    val pomodoroState: StateFlow<PomodoroSessionState> = _pomodoroState.asStateFlow()

    private val _scheduleChangeHistory = MutableStateFlow(
        ScheduleChangeHistoryStore.load(alarmScheduler.appContext, currentUserId)
    )
    val scheduleChangeHistory: StateFlow<List<ScheduleChangeHistoryEntry>> =
        _scheduleChangeHistory.asStateFlow()

    private val _typographyThemeState = MutableStateFlow(
        ThemePreferenceCache.loadTypographyTheme(alarmScheduler.appContext)
    )
    val typographyThemeState: StateFlow<AppTypographyTheme> =
        _typographyThemeState.asStateFlow()

    private val _globalUndoStack = MutableStateFlow(
        GlobalUndoStore.loadUndoStack(alarmScheduler.appContext, currentUserId)
    )
    val globalUndoStack: StateFlow<List<GlobalUndoEntry>> = _globalUndoStack.asStateFlow()

    private val _globalRedoStack = MutableStateFlow(
        GlobalUndoStore.loadRedoStack(alarmScheduler.appContext, currentUserId)
    )
    val globalRedoStack: StateFlow<List<GlobalUndoEntry>> = _globalRedoStack.asStateFlow()

    @Volatile
    private var isApplyingUndoRedo = false

    private val autoTriggeredSlotKeys = mutableSetOf<String>()
    private val dismissedSlotKeys = mutableSetOf<String>()
    private val autoCompletedScheduleKeys = mutableSetOf<String>()
    private val manuallyUncheckedScheduleKeys = mutableSetOf<String>()
    private val scheduledOsTimerEndpoints = mutableMapOf<String, Long>()
    private var lastStaleTimerSweepSignature: String? = null
    private var lastEvaluatedDateKey: String = todayDateKey()

    private var timerTickerJob: Job? = null
    private var tagSuggestionJob: Job? = null

    private fun loadInitialPomodoroState(): PomodoroSessionState {
        val today = todayDateKey()
        val savedDate = pomodoroStatsPrefs.getString("stats_date_$currentUserId", "")
        val sessions = if (savedDate == today) pomodoroStatsPrefs.getInt("sessions_$currentUserId", 0) else 0
        val minutes = if (savedDate == today) pomodoroStatsPrefs.getInt("minutes_$currentUserId", 0) else 0
        val maxStudy = HealthLimitPreferences.loadMaxStudyMinutes(alarmScheduler.appContext)
        val stretchBreak = HealthLimitPreferences.loadStretchBreakMinutes(alarmScheduler.appContext)
        val spec = PomodoroPlanner.computeClassFitSpec(25L, maxStudy, stretchBreak)
        return PomodoroSessionState(
            preset = PomodoroPreset.CLASS_FIT,
            focusMinutes = spec.focusMinutes,
            shortBreakMinutes = spec.shortBreakMinutes,
            longBreakMinutes = spec.longBreakMinutes,
            totalCyclesInSet = spec.cyclesInSet,
            totalSeconds = spec.focusMinutes * 60L,
            remainingSeconds = spec.focusMinutes * 60L,
            completedFocusSessionsToday = sessions,
            completedFocusMinutesToday = minutes
        )
    }

    private fun persistPomodoroStats(state: PomodoroSessionState, todayKey: String = todayDateKey()) {
        pomodoroStatsPrefs.edit()
            .putString("stats_date_$currentUserId", todayKey)
            .putInt("sessions_$currentUserId", state.completedFocusSessionsToday)
            .putInt("minutes_$currentUserId", state.completedFocusMinutesToday)
            .apply()
    }

    private fun recordGlobalUndo(entry: GlobalUndoEntry) {
        if (isApplyingUndoRedo) return
        val nextUndo = GlobalUndoPlanner.pushEntry(_globalUndoStack.value, entry)
        _globalUndoStack.value = nextUndo
        _globalRedoStack.value = emptyList()
        GlobalUndoStore.saveUndoStack(alarmScheduler.appContext, currentUserId, nextUndo)
        GlobalUndoStore.saveRedoStack(alarmScheduler.appContext, currentUserId, emptyList())
    }

    private fun applyTypographyLocally(theme: AppTypographyTheme) {
        _typographyThemeState.value = theme
        ThemePreferenceCache.saveTypographyTheme(alarmScheduler.appContext, theme)
    }

    fun setTypographyTheme(theme: AppTypographyTheme) {
        val prev = _typographyThemeState.value
        if (prev == theme) return
        applyTypographyLocally(theme)
        recordGlobalUndo(
            GlobalUndoEntry(
                domain = UndoDomain.THEME,
                title = "Font Theme: ${theme.displayName}",
                detail = "${prev.displayName} -> ${theme.displayName}",
                beforePrefs = PreferencesSnapshotRecord(typographyThemeId = prev.id),
                afterPrefs = PreferencesSnapshotRecord(typographyThemeId = theme.id)
            )
        )
        postNotice("Typography switched to ${theme.displayName}")
    }

    fun applyAiThemeBundle(bundle: AiGeneratedThemeBundle) {
        val currentPrefs = preferencesState.value
        val prevTypo = _typographyThemeState.value
        val hexMap = bundle.palette.toSectionHexMap()
        val hasPaletteColors = listOf(
            bundle.palette.college,
            bundle.palette.vacation,
            bundle.palette.addItem,
            bundle.palette.alarms,
            bundle.palette.timers,
            bundle.palette.ai,
            bundle.palette.tags,
            bundle.palette.settings
        ).any { it.isNotBlank() }

        val updates = mutableMapOf<String, Any>(
            "darkTheme" to bundle.darkModeRecommended
        )
        if (hasPaletteColors) {
            updates["collegeColorName"] = NamedColorPalette.resolve(hexMap["college"].orEmpty()).canonicalName
            updates["vacationColorName"] = NamedColorPalette.resolve(hexMap["vacation"].orEmpty()).canonicalName
            updates["addItemColorName"] = NamedColorPalette.resolve(hexMap["addItem"].orEmpty()).canonicalName
            updates["alarmsColorName"] = NamedColorPalette.resolve(hexMap["alarms"].orEmpty()).canonicalName
            updates["timersColorName"] = NamedColorPalette.resolve(hexMap["timers"].orEmpty()).canonicalName
            updates["aiColorName"] = NamedColorPalette.resolve(hexMap["ai"].orEmpty()).canonicalName
            updates["tagsColorName"] = NamedColorPalette.resolve(hexMap["tags"].orEmpty()).canonicalName
            updates["settingsColorName"] = NamedColorPalette.resolve(hexMap["settings"].orEmpty()).canonicalName
        }

        val beforePrefs = PreferencesSnapshotRecord(
            collegeColorName = if (hasPaletteColors) currentPrefs.collegeColorName else null,
            vacationColorName = if (hasPaletteColors) currentPrefs.vacationColorName else null,
            addItemColorName = if (hasPaletteColors) currentPrefs.addItemColorName else null,
            alarmsColorName = if (hasPaletteColors) currentPrefs.alarmsColorName else null,
            timersColorName = if (hasPaletteColors) currentPrefs.timersColorName else null,
            aiColorName = if (hasPaletteColors) currentPrefs.aiColorName else null,
            tagsColorName = if (hasPaletteColors) currentPrefs.tagsColorName else null,
            settingsColorName = if (hasPaletteColors) currentPrefs.settingsColorName else null,
            darkTheme = currentPrefs.darkTheme,
            typographyThemeId = prevTypo.id
        )
        val afterPrefs = PreferencesSnapshotRecord(
            collegeColorName = updates["collegeColorName"] as? String,
            vacationColorName = updates["vacationColorName"] as? String,
            addItemColorName = updates["addItemColorName"] as? String,
            alarmsColorName = updates["alarmsColorName"] as? String,
            timersColorName = updates["timersColorName"] as? String,
            aiColorName = updates["aiColorName"] as? String,
            tagsColorName = updates["tagsColorName"] as? String,
            settingsColorName = updates["settingsColorName"] as? String,
            darkTheme = bundle.darkModeRecommended,
            typographyThemeId = bundle.typographyTheme.id
        )

        applyTypographyLocally(bundle.typographyTheme)
        ThemePreferenceCache.saveDarkTheme(alarmScheduler.appContext, bundle.darkModeRecommended)
        viewModelScope.launch {
            repository.updatePreferencesFields(updates)
                .onSuccess {
                    recordGlobalUndo(
                        GlobalUndoEntry(
                            domain = UndoDomain.THEME,
                            title = "AI Theme: ${bundle.themeName}",
                            detail = "${bundle.typographyTheme.displayName} • ${if (bundle.darkModeRecommended) "Dark" else "Light"}",
                            beforePrefs = beforePrefs,
                            afterPrefs = afterPrefs
                        )
                    )
                    postNotice("Applied \"${bundle.themeName}\" (${bundle.typographyTheme.displayName})")
                }
                .onFailure {
                    postNotice("Applied typography; could not sync section colors")
                }
        }
    }

    fun undoLatestGlobalChange() {
        val (target, remainingUndo) = GlobalUndoPlanner.popLatest(_globalUndoStack.value)
        if (target == null) {
            postNotice("Nothing left to undo")
            return
        }
        viewModelScope.launch {
            isApplyingUndoRedo = true
            try {
                val res = executeSingleUndoEntry(target)
                _globalUndoStack.value = remainingUndo
                val nextRedo = GlobalUndoPlanner.pushEntry(_globalRedoStack.value, res.revertedEntryForRedo)
                _globalRedoStack.value = nextRedo
                GlobalUndoStore.saveUndoStack(alarmScheduler.appContext, currentUserId, remainingUndo)
                GlobalUndoStore.saveRedoStack(alarmScheduler.appContext, currentUserId, nextRedo)
                lastStaleTimerSweepSignature = null
                syncScheduledTimersWithClock()
                refreshStatusNotifications()
                postNotice("Undid: ${target.title}")
            } finally {
                isApplyingUndoRedo = false
            }
        }
    }

    fun undoSpecificGlobalChange(entryId: String) {
        val (target, remainingUndo) = GlobalUndoPlanner.removeSpecific(_globalUndoStack.value, entryId)
        if (target == null) {
            postNotice("Selected change is no longer in undo history")
            return
        }
        viewModelScope.launch {
            isApplyingUndoRedo = true
            try {
                val res = executeSingleUndoEntry(target)
                _globalUndoStack.value = remainingUndo
                val nextRedo = GlobalUndoPlanner.pushEntry(_globalRedoStack.value, res.revertedEntryForRedo)
                _globalRedoStack.value = nextRedo
                GlobalUndoStore.saveUndoStack(alarmScheduler.appContext, currentUserId, remainingUndo)
                GlobalUndoStore.saveRedoStack(alarmScheduler.appContext, currentUserId, nextRedo)
                lastStaleTimerSweepSignature = null
                syncScheduledTimersWithClock()
                refreshStatusNotifications()
                postNotice("Undid: ${target.title}")
            } finally {
                isApplyingUndoRedo = false
            }
        }
    }

    fun undoEverything() {
        val entriesToUndo = GlobalUndoPlanner.popAllForRollback(_globalUndoStack.value)
        if (entriesToUndo.isEmpty()) {
            postNotice("Nothing to undo")
            return
        }
        viewModelScope.launch {
            isApplyingUndoRedo = true
            try {
                var nextRedo = _globalRedoStack.value
                var count = 0
                entriesToUndo.forEach { target ->
                    val res = executeSingleUndoEntry(target)
                    nextRedo = GlobalUndoPlanner.pushEntry(nextRedo, res.revertedEntryForRedo)
                    count++
                }
                _globalUndoStack.value = emptyList()
                _globalRedoStack.value = nextRedo
                GlobalUndoStore.saveUndoStack(alarmScheduler.appContext, currentUserId, emptyList())
                GlobalUndoStore.saveRedoStack(alarmScheduler.appContext, currentUserId, nextRedo)
                lastStaleTimerSweepSignature = null
                syncScheduledTimersWithClock()
                refreshStatusNotifications()
                postNotice("Undid all $count recent change(s)")
            } finally {
                isApplyingUndoRedo = false
            }
        }
    }

    fun redoLatestGlobalChange() {
        val (target, remainingRedo) = GlobalUndoPlanner.popLatest(_globalRedoStack.value)
        if (target == null) {
            postNotice("Nothing to redo")
            return
        }
        viewModelScope.launch {
            isApplyingUndoRedo = true
            try {
                val res = executeSingleUndoEntry(target)
                _globalRedoStack.value = remainingRedo
                val nextUndo = GlobalUndoPlanner.pushEntry(_globalUndoStack.value, res.revertedEntryForRedo)
                _globalUndoStack.value = nextUndo
                GlobalUndoStore.saveRedoStack(alarmScheduler.appContext, currentUserId, remainingRedo)
                GlobalUndoStore.saveUndoStack(alarmScheduler.appContext, currentUserId, nextUndo)
                lastStaleTimerSweepSignature = null
                syncScheduledTimersWithClock()
                refreshStatusNotifications()
                postNotice("Redid: ${target.title}")
            } finally {
                isApplyingUndoRedo = false
            }
        }
    }

    fun clearGlobalUndoHistory() {
        _globalUndoStack.value = emptyList()
        _globalRedoStack.value = emptyList()
        GlobalUndoStore.saveUndoStack(alarmScheduler.appContext, currentUserId, emptyList())
        GlobalUndoStore.saveRedoStack(alarmScheduler.appContext, currentUserId, emptyList())
        postNotice("Cleared global undo & redo history")
    }

    private suspend fun executeSingleUndoEntry(entry: GlobalUndoEntry): GlobalUndoExecutor.ExecutionResult {
        return GlobalUndoExecutor.executeRollback(
            entry = entry,
            repository = repository,
            alarmScheduler = alarmScheduler,
            currentSchedules = currentSchedules(),
            currentAlarms = currentAlarms(),
            currentTimers = currentTimers(),
            currentTags = currentCustomTags(),
            onClearScheduleTimers = { scheduleIds ->
                val stale = _activeTimers.value.filter { it.scheduleId in scheduleIds }
                if (stale.isNotEmpty()) {
                    stopAndCancelTimerRuns(stale)
                    _activeTimers.value = _activeTimers.value.filterNot { it.scheduleId in scheduleIds }
                }
            },
            onClearTimerRuns = { timerIds ->
                val stale = _activeTimers.value.filter { it.timerId in timerIds }
                if (stale.isNotEmpty()) {
                    stopAndCancelTimerRuns(stale)
                    _activeTimers.value = _activeTimers.value.filterNot { it.timerId in timerIds }
                }
            },
            onScheduleAlarm = { alarm -> scheduleAlarmIfAllowed(alarm) },
            onApplyTypographyTheme = { typo -> applyTypographyLocally(typo) }
        )
    }

    private fun recordScheduleHistory(
        changeType: ScheduleChangeType,
        summary: String,
        affectedTagId: String,
        beforeSnapshots: List<ScheduleSnapshotRecord>,
        afterSnapshots: List<ScheduleSnapshotRecord>
    ) {
        val newEntry = ScheduleChangeHistoryEntry(
            changeType = changeType,
            timestampMillis = System.currentTimeMillis(),
            summary = summary,
            affectedTagId = affectedTagId,
            beforeSnapshots = beforeSnapshots,
            afterSnapshots = afterSnapshots
        )
        val next = ScheduleChangeHistoryPlanner.appendEntry(_scheduleChangeHistory.value, newEntry)
        _scheduleChangeHistory.value = next
        ScheduleChangeHistoryStore.save(alarmScheduler.appContext, currentUserId, next)
    }

    private fun currentIsolatedTagId(): String? =
        if (_isolateOtherTags.value) _autoStartTagId.value?.takeIf { it.isNotBlank() } else null

    private fun aliasesForTag(tagId: String?, customTags: List<CustomTag>): Set<String> {
        val canonical = tagId?.let { ScheduledMultiTimerPlanner.canonicalTagId(it, customTags) }
            ?.takeIf { it.isNotBlank() }
            ?: return emptySet()
        return buildSet {
            add(canonical)
            add(BuiltInTags.displayName(canonical, customTags))
            customTags.firstOrNull { it.id.equals(canonical, ignoreCase = true) }?.let {
                add(it.id)
                add(it.name)
            }
        }
    }

    private fun scheduleAlarmIfAllowed(alarm: AlarmItem) {
        val isolatedTag = currentIsolatedTagId()
        val customTags = currentCustomTags()
        if (ScheduledMultiTimerPlanner.isAlarmAllowedInSingleTagMode(alarm, isolatedTag, customTags)) {
            alarmScheduler.scheduleAlarm(alarm)
        } else {
            alarmScheduler.cancelAlarm(alarm.id)
        }
    }

    private fun stopAndCancelTimerRuns(runs: List<ActiveTimerRun>) {
        runs.forEach { run ->
            val alertId = ScheduledMultiTimerPlanner.alertIdFor(run)
            val startAlertId = ScheduledMultiTimerPlanner.startAlertIdFor(alertId)
            alarmScheduler.stopRingingForTimer(alertId)
            alarmScheduler.stopRingingForTimer(startAlertId)
            alarmScheduler.cancelTimerCompletion(alertId)
            alarmScheduler.cancelTimerCompletion(startAlertId)
            scheduledOsTimerEndpoints.remove(alertId)
            scheduledOsTimerEndpoints.remove(startAlertId)
        }
    }

    init {
        alarmScheduler.setTimerIsolationState(
            activeAutoTagId = _autoStartTagId.value,
            isolateOtherTags = _isolateOtherTags.value,
            allowedTagAliases = aliasesForTag(_autoStartTagId.value, currentCustomTags())
        )
        viewModelScope.launch {
            repository.ensurePreferencesDocument()
        }
        viewModelScope.launch {
            combine(
                customTagsState,
                _autoStartTagId,
                _isolateOtherTags
            ) { tagsUi, autoTag, isolate ->
                val tags = (tagsUi as? UiState.Success)?.data.orEmpty()
                Triple(tags, autoTag, isolate)
            }.collect { (tags, autoTag, isolate) ->
                alarmScheduler.setTimerIsolationState(
                    activeAutoTagId = autoTag,
                    isolateOtherTags = isolate,
                    allowedTagAliases = aliasesForTag(autoTag, tags)
                )
            }
        }
        viewModelScope.launch {
            combine(
                alarmsState,
                customTagsState,
                _autoStartTagId,
                _isolateOtherTags
            ) { alarmsUi, tagsUi, autoTag, isolate ->
                val tags = (tagsUi as? UiState.Success)?.data.orEmpty()
                val allowedTag = if (isolate) autoTag?.takeIf { it.isNotBlank() } else null
                Triple(alarmsUi, tags, allowedTag)
            }.collect { (alarmsUi, tags, allowedTag) ->
                if (alarmsUi is UiState.Success) {
                    alarmScheduler.syncAllAlarms(
                        alarms = alarmsUi.data,
                        allowedTagId = allowedTag,
                        matchesTag = { a, b -> ScheduledMultiTimerPlanner.matchesTag(a, b, tags) }
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(
                schedulesState,
                preferencesState,
                customTagsState,
                _autoStartTagId,
                _isolateOtherTags
            ) { schedulesUi, prefs, tagsUi, autoTag, isolate ->
                val tags = (tagsUi as? UiState.Success)?.data.orEmpty()
                val allowedTag = if (isolate) autoTag?.takeIf { it.isNotBlank() } else null
                Triple(schedulesUi, prefs.earlyAlertEnabled, tags to allowedTag)
            }.collect { (schedulesUi, earlyAlertEnabled, scopeInfo) ->
                if (schedulesUi is UiState.Success) {
                    val (tags, allowedTag) = scopeInfo
                    val scopedSchedules = if (allowedTag != null) {
                        schedulesUi.data.map { item ->
                            if (ScheduledMultiTimerPlanner.matchesTag(item.tagId, allowedTag, tags)) {
                                item
                            } else {
                                item.copy(enabled = false)
                            }
                        }
                    } else {
                        schedulesUi.data
                    }
                    alarmScheduler.syncEarlyAlerts(scopedSchedules, earlyAlertEnabled)
                }
            }
        }
        viewModelScope.launch {
            combine(
                schedulesState,
                timersState,
                customTagsState,
                _autoStartTagId,
                _isolateOtherTags
            ) { schedulesUi, timersUi, _, _, _ ->
                schedulesUi is UiState.Success || timersUi is UiState.Success
            }.collect { ready ->
                if (ready) {
                    syncScheduledTimersWithClock()
                }
            }
        }
        viewModelScope.launch {
            schedulesState.collect { uiState ->
                val schedules = (uiState as? UiState.Success)?.data ?: return@collect
                autoBindPomodoroIfIdle(schedules)
            }
        }
        ensureTickerRunning()
        startContinuousCloudAutoSyncWatchers()
    }

    private fun startContinuousCloudAutoSyncWatchers() {
        if (!isCloudMode) return

        // 1. Real-time change watcher: whenever any schedule, tag, alarm, timer, or preference changes,
        // automatically syncs to Google Cloud (excluding timestamp fields so there is never a loop).
        viewModelScope.launch {
            combine(
                schedulesState,
                customTagsState,
                alarmsState,
                timersState,
                preferencesState
            ) { schedulesUi, tagsUi, alarmsUi, timersUi, prefs ->
                val allLoaded = schedulesUi is UiState.Success &&
                    tagsUi is UiState.Success &&
                    alarmsUi is UiState.Success &&
                    timersUi is UiState.Success
                if (!allLoaded) {
                    null
                } else {
                    val signature = computeCloudContentSignature(
                        schedules = (schedulesUi as UiState.Success).data,
                        tags = (tagsUi as UiState.Success).data,
                        alarms = (alarmsUi as UiState.Success).data,
                        timers = (timersUi as UiState.Success).data,
                        prefs = prefs
                    )
                    signature to prefs.autoSyncEnabled
                }
            }.collect { state ->
                if (state == null) return@collect
                val (signature, autoEnabled) = state
                if (!autoEnabled) {
                    lastSyncedContentSignature = signature
                    _lastSyncStatus.value = "Auto-sync paused (tap Sync Now to back up manually)"
                    return@collect
                }
                val previous = lastSyncedContentSignature
                lastSyncedContentSignature = signature
                if (previous == null) {
                    // Initial verification sync right after loading account data
                    performCloudSync(reason = "Auto-synced", showSnackbar = false)
                } else if (previous != signature) {
                    autoSyncDebounceJob?.cancel()
                    autoSyncDebounceJob = viewModelScope.launch {
                        delay(1_200L)
                        if (preferencesState.value.autoSyncEnabled) {
                            performCloudSync(reason = "Auto-synced changes", showSnackbar = false)
                        }
                    }
                }
            }
        }

        // 2. Always-on periodic heartbeat check while app is active
        viewModelScope.launch {
            combine(
                preferencesState.map { it.autoSyncEnabled },
                _cloudSyncIntervalMinutes
            ) { autoEnabled, intervalMinutes ->
                autoEnabled to intervalMinutes
            }.flatMapLatest { (autoEnabled, intervalMinutes) ->
                kotlinx.coroutines.flow.flow {
                    if (!autoEnabled) return@flow
                    val intervalMs = AutoSyncAndUpdatePreferences
                        .normalizeCloudSyncInterval(intervalMinutes) * 60_000L
                    while (true) {
                        delay(intervalMs)
                        emit(Unit)
                    }
                }
            }.collect {
                if (preferencesState.value.autoSyncEnabled) {
                    performCloudSync(reason = "Auto-checked & synced", showSnackbar = false)
                }
            }
        }
    }

    private fun computeCloudContentSignature(
        schedules: List<ScheduleItem>,
        tags: List<CustomTag>,
        alarms: List<AlarmItem>,
        timers: List<TimerItem>,
        prefs: AppPreferences
    ): Int {
        var result = 17
        result = 31 * result + schedules.map {
            listOf(
                it.id, it.title, it.notes, it.tagId, it.timeMinutes,
                it.durationMinutes, it.enabled, it.autoAlarm, it.autoTimer,
                it.sortOrder, it.completedDate, it.permanent, it.repeatDays
            )
        }.hashCode()
        result = 31 * result + tags.map { listOf(it.id, it.name, it.colorName) }.hashCode()
        result = 31 * result + alarms.map {
            listOf(it.id, it.label, it.timeMinutes, it.enabled, it.scheduleId, it.tagId)
        }.hashCode()
        result = 31 * result + timers.map {
            listOf(it.id, it.label, it.durationSeconds, it.groupName, it.scheduleId, it.selectedForBatch)
        }.hashCode()
        result = 31 * result + listOf(
            prefs.collegeColorName, prefs.vacationColorName, prefs.addItemColorName,
            prefs.alarmsColorName, prefs.timersColorName, prefs.aiColorName,
            prefs.settingsColorName, prefs.tagsColorName, prefs.autoAlarmEnabled,
            prefs.autoAlarmLeadMinutes, prefs.autoTimerEnabled, prefs.earlyAlertEnabled,
            prefs.darkTheme
        ).hashCode()
        return result
    }

    fun setCloudSyncIntervalMinutes(minutes: Int) {
        val normalized = AutoSyncAndUpdatePreferences.normalizeCloudSyncInterval(minutes)
        _cloudSyncIntervalMinutes.value = normalized
    }

    fun checkCloudSyncOnAppActive() {
        if (!isCloudMode || !preferencesState.value.autoSyncEnabled) return
        val now = System.currentTimeMillis()
        if (now - lastCloudSyncMillis < 15_000L) return
        viewModelScope.launch {
            performCloudSync(reason = "Auto-synced on resume", showSnackbar = false)
        }
    }

    private suspend fun performCloudSync(reason: String, showSnackbar: Boolean) {
        if (!isCloudMode || _isAutoSyncing.value) return
        _isAutoSyncing.value = true
        _lastSyncStatus.value = "Syncing to Google Cloud..."
        try {
            repository.triggerCloudBackupSync()
                .onSuccess {
                    lastCloudSyncMillis = System.currentTimeMillis()
                    val time = SimpleDateFormat("hh:mm:ss a", Locale.US).format(Date())
                    _lastSyncStatus.value = "$reason • $time"
                    if (showSnackbar) {
                        postNotice("All schedules, timers, colors & AI history synced to Google Cloud")
                    }
                }
                .onFailure {
                    _lastSyncStatus.value = "Sync paused (offline cache active — will retry)"
                    if (showSnackbar) {
                        postNotice("Saved locally — will auto-sync to Google Cloud when online")
                    }
                }
        } finally {
            _isAutoSyncing.value = false
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showNotice(msg: String) {
        _snackbarMessage.value = msg
    }

    private fun postNotice(msg: String) {
        _snackbarMessage.value = msg
    }

    private fun currentSchedules(): List<ScheduleItem> =
        (schedulesState.value as? UiState.Success)?.data.orEmpty()

    private fun currentCustomTags(): List<CustomTag> =
        (customTagsState.value as? UiState.Success)?.data.orEmpty()

    private fun currentAlarms(): List<AlarmItem> =
        (alarmsState.value as? UiState.Success)?.data.orEmpty()

    private fun currentTimers(): List<TimerItem> =
        (timersState.value as? UiState.Success)?.data.orEmpty()

    // --- SCHEDULE ACTIONS ---

    fun addScheduleItem(draft: ScheduleDraft) {
        viewModelScope.launch {
            val nextOrder = (currentSchedules().maxOfOrNull { it.sortOrder } ?: -1L) + 1L
            val result = repository.addScheduleItem(draft, nextOrder)
            result.onSuccess { newId ->
                val prefs = preferencesState.value
                var createdAutoAlarm: AlarmSnapshotRecord? = null
                var createdAutoTimer: TimerSnapshotRecord? = null
                if (draft.enabled && prefs.autoAlarmEnabled && draft.autoAlarm) {
                    val triggerMin = (draft.timeMinutes - prefs.autoAlarmLeadMinutes).coerceIn(0L, 1439L)
                    repository.addAlarm(
                        label = draft.title,
                        timeMinutes = triggerMin,
                        enabled = true,
                        fromSchedule = true,
                        scheduleId = newId,
                        tagId = draft.tagId,
                        repeatDaily = draft.permanent || draft.tempDurationHours >= 24L
                    ).onSuccess { alarm ->
                        scheduleAlarmIfAllowed(alarm)
                        createdAutoAlarm = AlarmSnapshotRecord.fromAlarmItem(alarm)
                    }
                }
                if (draft.enabled && prefs.autoTimerEnabled && draft.autoTimer) {
                    val groupLabel = BuiltInTags.displayName(draft.tagId, currentCustomTags())
                    val seconds = (draft.durationMinutes * 60L).coerceIn(1L, 86400L)
                    repository.addTimer(
                        label = draft.title,
                        durationSeconds = seconds,
                        selectedForBatch = true,
                        fromSchedule = true,
                        scheduleId = newId,
                        groupName = groupLabel
                    ).onSuccess { timerId ->
                        createdAutoTimer = TimerSnapshotRecord(
                            id = timerId,
                            label = draft.title,
                            durationSeconds = seconds,
                            selectedForBatch = true,
                            fromSchedule = true,
                            scheduleId = newId,
                            groupName = groupLabel
                        )
                    }
                }
                val createdSnap = ScheduleSnapshotRecord.fromDraft(draft, id = newId)
                recordScheduleHistory(
                    changeType = ScheduleChangeType.ADDED,
                    summary = "Added \"${draft.title}\" at ${formatTime12h(draft.timeMinutes)}",
                    affectedTagId = draft.tagId,
                    beforeSnapshots = emptyList(),
                    afterSnapshots = listOf(createdSnap)
                )
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.SCHEDULES,
                        title = "Added Schedule: ${draft.title}",
                        detail = "${formatTime12h(draft.timeMinutes)} • ${draft.durationMinutes}m",
                        afterSchedules = listOf(createdSnap),
                        afterAlarms = listOfNotNull(createdAutoAlarm),
                        afterTimers = listOfNotNull(createdAutoTimer)
                    )
                )
                val suffix = if (draft.permanent) "" else " (${draft.tempDurationHours}h temporary)"
                postNotice("Added \"${draft.title}\"$suffix")
            }.onFailure {
                postNotice(it.localizedMessage ?: "Failed to add schedule item")
            }
        }
    }

    fun addScheduleItemsBulk(drafts: List<ScheduleDraft>) {
        viewModelScope.launch {
            val nextOrder = (currentSchedules().maxOfOrNull { it.sortOrder } ?: -1L) + 1L
            repository.addScheduleItemsBulk(drafts, nextOrder)
                .onSuccess { count ->
                    if (drafts.isNotEmpty()) {
                        val afterSnaps = drafts.map { ScheduleSnapshotRecord.fromDraft(it) }
                        recordScheduleHistory(
                            changeType = ScheduleChangeType.BULK_ADDED,
                            summary = "Multi-added $count schedule item(s)",
                            affectedTagId = drafts.first().tagId,
                            beforeSnapshots = emptyList(),
                            afterSnapshots = afterSnaps
                        )
                        recordGlobalUndo(
                            GlobalUndoEntry(
                                domain = UndoDomain.SCHEDULES,
                                title = "Multi-added $count Schedule(s)",
                                detail = drafts.take(2).joinToString(", ") { it.title },
                                afterSchedules = afterSnaps
                            )
                        )
                    }
                    postNotice("Added $count schedule items")
                }
                .onFailure { postNotice(it.localizedMessage ?: "Bulk add failed") }
        }
    }

    fun updateScheduleItem(
        scheduleId: String,
        title: String,
        notes: String,
        tagId: String,
        timeMinutes: Long,
        durationMinutes: Long,
        enabled: Boolean,
        autoAlarm: Boolean,
        autoTimer: Boolean,
        permanent: Boolean = true,
        tempDurationHours: Long = 24L,
        repeatDays: List<Int>? = null
    ) {
        val beforeItem = currentSchedules().firstOrNull { it.id == scheduleId }
        val normalizedDays = repeatDays?.let { com.example.data.normalizeRepeatDays(it) }
        viewModelScope.launch {
            repository.updateScheduleItem(
                scheduleId = scheduleId,
                title = title,
                notes = notes,
                tagId = tagId,
                timeMinutes = timeMinutes,
                durationMinutes = durationMinutes,
                enabled = enabled,
                autoAlarm = autoAlarm,
                autoTimer = autoTimer,
                permanent = permanent,
                tempDurationHours = tempDurationHours,
                repeatDays = normalizedDays
            ).onSuccess {
                if (beforeItem != null) {
                    val beforeRecord = ScheduleSnapshotRecord.fromScheduleItem(beforeItem)
                    val afterRecord = ScheduleSnapshotRecord(
                        id = scheduleId,
                        title = title,
                        notes = notes,
                        tagId = tagId,
                        timeMinutes = timeMinutes,
                        durationMinutes = durationMinutes,
                        enabled = enabled,
                        autoAlarm = autoAlarm,
                        autoTimer = autoTimer,
                        completedDate = beforeItem.completedDate,
                        permanent = permanent,
                        durationHours = if (permanent) 0L else tempDurationHours,
                        repeatDays = normalizedDays ?: beforeItem.repeatDays
                    )
                    recordScheduleHistory(
                        changeType = ScheduleChangeType.EDITED,
                        summary = "Edited \"$title\" (${formatTime12h(timeMinutes)})",
                        affectedTagId = tagId,
                        beforeSnapshots = listOf(beforeRecord),
                        afterSnapshots = listOf(afterRecord)
                    )
                    recordGlobalUndo(
                        GlobalUndoEntry(
                            domain = UndoDomain.SCHEDULES,
                            title = "Edited Schedule: $title",
                            detail = "${formatTime12h(beforeItem.timeMinutes)} -> ${formatTime12h(timeMinutes)}",
                            beforeSchedules = listOf(beforeRecord),
                            afterSchedules = listOf(afterRecord)
                        )
                    )
                }
                postNotice("Updated \"$title\"")
            }.onFailure { postNotice(it.localizedMessage ?: "Update failed") }
        }
    }

    fun toggleScheduleEnabled(item: ScheduleItem) {
        val nextEnabled = !item.enabled
        viewModelScope.launch {
            repository.updateScheduleItem(
                scheduleId = item.id,
                enabled = nextEnabled
            ).onSuccess {
                val beforeSnap = ScheduleSnapshotRecord.fromScheduleItem(item)
                val afterSnap = ScheduleSnapshotRecord.fromScheduleItem(item.copy(enabled = nextEnabled))
                recordScheduleHistory(
                    changeType = ScheduleChangeType.TOGGLED,
                    summary = "${if (nextEnabled) "Enabled" else "Paused"} \"${item.title}\"",
                    affectedTagId = item.tagId,
                    beforeSnapshots = listOf(beforeSnap),
                    afterSnapshots = listOf(afterSnap)
                )
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.SCHEDULES,
                        title = "${if (nextEnabled) "Enabled" else "Paused"} ${item.title}",
                        detail = formatTime12h(item.timeMinutes),
                        beforeSchedules = listOf(beforeSnap),
                        afterSchedules = listOf(afterSnap)
                    )
                )
            }.onFailure { postNotice("Failed to toggle schedule item") }
        }
    }

    fun toggleScheduleCompletedToday(item: ScheduleItem) {
        viewModelScope.launch {
            val today = todayDateKey()
            val key = ScheduledMultiTimerPlanner.slotKey(today, item.id, item.timeMinutes)
            val nextCompletedDate = if (item.isCompletedToday(today)) "" else today
            if (nextCompletedDate.isEmpty()) {
                // Respect manual uncheck so elapsed auto-tick doesn't re-tick this item today
                manuallyUncheckedScheduleKeys.add(key)
                autoCompletedScheduleKeys.remove(key)
            } else {
                manuallyUncheckedScheduleKeys.remove(key)
                autoCompletedScheduleKeys.add(key)
            }
            repository.updateScheduleItem(
                scheduleId = item.id,
                completedDate = nextCompletedDate
            ).onSuccess {
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.SCHEDULES,
                        title = if (nextCompletedDate.isNotBlank()) "Marked Done: ${item.title}" else "Unmarked Done: ${item.title}",
                        detail = formatTime12h(item.timeMinutes),
                        beforeSchedules = listOf(ScheduleSnapshotRecord.fromScheduleItem(item)),
                        afterSchedules = listOf(ScheduleSnapshotRecord.fromScheduleItem(item.copy(completedDate = nextCompletedDate)))
                    )
                )
            }.onFailure { postNotice("Failed to update completion status") }
        }
    }

    fun moveScheduleUp(item: ScheduleItem, tagItems: List<ScheduleItem>) {
        val index = tagItems.indexOfFirst { it.id == item.id }
        if (index <= 0) return
        val previous = tagItems[index - 1]
        viewModelScope.launch {
            repository.swapScheduleOrder(item, previous)
                .onFailure { postNotice("Could not reorder item") }
        }
    }

    fun moveScheduleDown(item: ScheduleItem, tagItems: List<ScheduleItem>) {
        val index = tagItems.indexOfFirst { it.id == item.id }
        if (index < 0 || index >= tagItems.lastIndex) return
        val next = tagItems[index + 1]
        viewModelScope.launch {
            repository.swapScheduleOrder(item, next)
                .onFailure { postNotice("Could not reorder item") }
        }
    }

    fun deleteScheduleItem(item: ScheduleItem) {
        val beforeSnap = ScheduleSnapshotRecord.fromScheduleItem(item)
        viewModelScope.launch {
            repository.deleteScheduleItem(item.id)
                .onSuccess {
                    recordScheduleHistory(
                        changeType = ScheduleChangeType.DELETED,
                        summary = "Deleted \"${item.title}\"",
                        affectedTagId = item.tagId,
                        beforeSnapshots = listOf(beforeSnap),
                        afterSnapshots = emptyList()
                    )
                    recordGlobalUndo(
                        GlobalUndoEntry(
                            domain = UndoDomain.SCHEDULES,
                            title = "Deleted Schedule: ${item.title}",
                            detail = formatTime12h(item.timeMinutes),
                            beforeSchedules = listOf(beforeSnap)
                        )
                    )
                    postNotice("Deleted \"${item.title}\"")
                }
                .onFailure { postNotice("Failed to delete item") }
        }
    }

    fun deleteSelectedScheduleItems(items: List<ScheduleItem>) {
        if (items.isEmpty()) return
        val ids = items.map { it.id }.toSet()
        val matchingActive = _activeTimers.value.filter { it.scheduleId in ids }
        if (matchingActive.isNotEmpty()) {
            stopAndCancelTimerRuns(matchingActive)
            _activeTimers.value = _activeTimers.value.filterNot { it.scheduleId in ids }
        }
        val beforeSnaps = items.map(ScheduleSnapshotRecord::fromScheduleItem)
        viewModelScope.launch {
            repository.deleteAllSchedulesInTag(items)
                .onSuccess { count ->
                    recordScheduleHistory(
                        changeType = ScheduleChangeType.DELETED,
                        summary = "Deleted $count selected schedule item(s)",
                        affectedTagId = items.first().tagId,
                        beforeSnapshots = beforeSnaps,
                        afterSnapshots = emptyList()
                    )
                    recordGlobalUndo(
                        GlobalUndoEntry(
                            domain = UndoDomain.SCHEDULES,
                            title = "Deleted $count Selected Schedule(s)",
                            detail = items.take(2).joinToString(", ") { it.title },
                            beforeSchedules = beforeSnaps
                        )
                    )
                    postNotice("Deleted $count selected schedule item(s)")
                }
                .onFailure { postNotice("Failed to delete selected items") }
        }
    }

    fun deleteAllSchedulesForTag(tagId: String, tagName: String) {
        val tags = currentCustomTags()
        val items = currentSchedules().filter {
            it.tagId == tagId || ScheduledMultiTimerPlanner.matchesTag(it.tagId, tagId, tags)
        }
        if (items.isEmpty()) {
            postNotice("No items in $tagName to delete")
            return
        }
        val ids = items.map { it.id }.toSet()
        val matchingActive = _activeTimers.value.filter { it.scheduleId in ids }
        if (matchingActive.isNotEmpty()) {
            stopAndCancelTimerRuns(matchingActive)
            _activeTimers.value = _activeTimers.value.filterNot { it.scheduleId in ids }
        }
        val beforeSnaps = items.map(ScheduleSnapshotRecord::fromScheduleItem)
        viewModelScope.launch {
            repository.deleteAllSchedulesInTag(items)
                .onSuccess { count ->
                    recordScheduleHistory(
                        changeType = ScheduleChangeType.DELETED,
                        summary = "Cleared all $count item(s) in $tagName",
                        affectedTagId = tagId,
                        beforeSnapshots = beforeSnaps,
                        afterSnapshots = emptyList()
                    )
                    recordGlobalUndo(
                        GlobalUndoEntry(
                            domain = UndoDomain.SCHEDULES,
                            title = "Cleared $tagName ($count item(s))",
                            detail = "All items deleted from $tagName",
                            beforeSchedules = beforeSnaps
                        )
                    )
                    postNotice("Deleted all $count items from $tagName")
                }
                .onFailure { postNotice("Failed to delete all items") }
        }
    }

    fun deleteAllSchedulesAcrossAllTags() {
        val items = currentSchedules()
        if (items.isEmpty()) {
            postNotice("No schedule items to delete")
            return
        }
        val matchingActive = _activeTimers.value.filter { it.scheduleId.isNotBlank() }
        if (matchingActive.isNotEmpty()) {
            stopAndCancelTimerRuns(matchingActive)
            _activeTimers.value = _activeTimers.value.filterNot { it.scheduleId.isNotBlank() }
        }
        val beforeSnaps = items.map(ScheduleSnapshotRecord::fromScheduleItem)
        viewModelScope.launch {
            repository.deleteAllSchedulesInTag(items)
                .onSuccess { count ->
                    recordScheduleHistory(
                        changeType = ScheduleChangeType.DELETED,
                        summary = "Cleared all $count schedule(s) across all sections",
                        affectedTagId = items.first().tagId,
                        beforeSnapshots = beforeSnaps,
                        afterSnapshots = emptyList()
                    )
                    recordGlobalUndo(
                        GlobalUndoEntry(
                            domain = UndoDomain.SCHEDULES,
                            title = "Cleared All $count Schedules",
                            detail = "Deleted all schedules across every section",
                            beforeSchedules = beforeSnaps
                        )
                    )
                    postNotice("Deleted all $count schedules across all tags")
                }
                .onFailure { postNotice("Failed to delete all schedules") }
        }
    }

    fun restoreScheduleHistoryEntry(entry: ScheduleChangeHistoryEntry) {
        val current = currentSchedules()
        val plan = ScheduleChangeHistoryPlanner.buildRestorePlan(entry, current)
        if (!plan.hasAnyAction) {
            postNotice("Those schedule items are already in that state")
            return
        }
        viewModelScope.launch {
            val prefs = preferencesState.value
            val currentById = current.associateBy { it.id }
            val alarmsBySchedule = currentAlarms().groupBy { it.scheduleId }
            val timersBySchedule = currentTimers().groupBy { it.scheduleId }
            var affectedCount = 0
            val beforeUndoSnaps = mutableListOf<ScheduleSnapshotRecord>()
            val restoredSnapshots = mutableListOf<ScheduleSnapshotRecord>()

            plan.itemsToUpdate.forEach { snap ->
                currentById[snap.id]?.let { beforeUndoSnaps.add(ScheduleSnapshotRecord.fromScheduleItem(it)) }
                val res = repository.updateScheduleItem(
                    scheduleId = snap.id,
                    title = snap.title,
                    notes = snap.notes,
                    tagId = snap.tagId,
                    timeMinutes = snap.timeMinutes,
                    durationMinutes = snap.durationMinutes,
                    enabled = snap.enabled,
                    autoAlarm = snap.autoAlarm,
                    autoTimer = snap.autoTimer,
                    sortOrder = snap.sortOrder.takeIf { it >= 0L },
                    completedDate = snap.completedDate,
                    permanent = snap.permanent,
                    tempDurationHours = if (snap.durationHours > 0L) snap.durationHours else 24L,
                    repeatDays = snap.repeatDays
                )
                if (res.isSuccess) {
                    affectedCount++
                    restoredSnapshots.add(snap)
                    val triggerMin = (snap.timeMinutes - prefs.autoAlarmLeadMinutes).coerceIn(0L, 1439L)
                    alarmsBySchedule[snap.id].orEmpty().forEach { alarm ->
                        repository.updateAlarm(alarm.id, timeMinutes = triggerMin, enabled = snap.enabled, label = snap.title)
                            .onSuccess {
                                val updated = alarm.copy(timeMinutes = triggerMin, enabled = snap.enabled, label = snap.title)
                                if (updated.enabled) scheduleAlarmIfAllowed(updated)
                                else alarmScheduler.cancelAlarm(updated.id)
                            }
                    }
                    val origSec = (snap.durationMinutes * 60L).coerceIn(1L, 86400L)
                    timersBySchedule[snap.id].orEmpty().forEach { timer ->
                        repository.updateTimerDuration(timer.id, origSec)
                    }
                }
            }

            var nextOrder = (current.maxOfOrNull { it.sortOrder } ?: -1L) + 1L
            plan.itemsToRecreate.forEach { snap ->
                val targetOrder = if (snap.sortOrder >= 0L) snap.sortOrder else nextOrder++
                val res = repository.addScheduleItem(snap.toDraft(), targetOrder)
                res.onSuccess { newId ->
                    affectedCount++
                    restoredSnapshots.add(snap.copy(id = newId, sortOrder = targetOrder))
                }
            }

            plan.addedIdsToDelete.forEach { addedId ->
                currentById[addedId]?.let { beforeUndoSnaps.add(ScheduleSnapshotRecord.fromScheduleItem(it)) }
                val res = repository.deleteScheduleItem(addedId)
                if (res.isSuccess) {
                    affectedCount++
                }
            }

            if (affectedCount > 0) {
                val beforeFallback = beforeUndoSnaps.ifEmpty {
                    entry.afterSnapshots.ifEmpty {
                        plan.addedIdsToDelete.mapNotNull { id -> currentById[id]?.let(ScheduleSnapshotRecord::fromScheduleItem) }
                    }
                }
                recordScheduleHistory(
                    changeType = ScheduleChangeType.RESTORED,
                    summary = "Restored snapshot: ${entry.summary}",
                    affectedTagId = entry.affectedTagId,
                    beforeSnapshots = beforeFallback,
                    afterSnapshots = restoredSnapshots
                )
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.SCHEDULES,
                        title = "Restored History Snapshot",
                        detail = entry.summary,
                        beforeSchedules = beforeFallback,
                        afterSchedules = restoredSnapshots
                    )
                )
                lastStaleTimerSweepSignature = null
                syncScheduledTimersWithClock()
                refreshStatusNotifications()
                postNotice("Restored $affectedCount schedule item(s) from Macro History")
            } else {
                postNotice("Could not restore selected history entry")
            }
        }
    }

    fun clearScheduleChangeHistory() {
        _scheduleChangeHistory.value = emptyList()
        ScheduleChangeHistoryStore.save(alarmScheduler.appContext, currentUserId, emptyList())
        postNotice("Cleared Macro Schedule History")
    }

    // --- CUSTOM TAG ACTIONS ---

    fun createCustomTag(
        name: String,
        colorName: String,
        permanent: Boolean,
        durationHours: Long
    ) {
        viewModelScope.launch {
            val nextOrder = (currentCustomTags().maxOfOrNull { it.sortOrder } ?: 2L) + 1L
            val resolved = NamedColorPalette.resolve(colorName)
            repository.addCustomTag(
                name = name,
                colorName = resolved.canonicalName,
                permanent = permanent,
                durationHours = durationHours,
                sortOrder = nextOrder
            ).onSuccess { newId ->
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.TAGS,
                        title = "Created Tag: $name",
                        detail = resolved.canonicalName,
                        afterTags = listOf(
                            TagSnapshotRecord(
                                id = newId,
                                name = name,
                                colorName = resolved.canonicalName,
                                permanent = permanent,
                                durationHours = durationHours,
                                sortOrder = nextOrder
                            )
                        )
                    )
                )
                val modeText = if (permanent) "Permanent" else "${durationHours}h temporary"
                postNotice("Created $modeText tag \"$name\"")
            }.onFailure {
                postNotice(it.localizedMessage ?: "Failed to create tag")
            }
        }
    }

    fun deleteCustomTag(tag: CustomTag) {
        val beforeTag = TagSnapshotRecord.fromCustomTag(tag)
        viewModelScope.launch {
            repository.deleteCustomTag(tag.id)
                .onSuccess {
                    recordGlobalUndo(
                        GlobalUndoEntry(
                            domain = UndoDomain.TAGS,
                            title = "Deleted Tag: ${tag.name}",
                            detail = tag.colorName,
                            beforeTags = listOf(beforeTag)
                        )
                    )
                    postNotice("Removed tag \"${tag.name}\"")
                }
                .onFailure { postNotice("Failed to delete tag") }
        }
    }

    fun requestAiTagSuggestion(title: String, notes: String) {
        val cleanTitle = title.trim()
        val cleanNotes = notes.trim()
        if (cleanTitle.isEmpty() && cleanNotes.isEmpty()) {
            _tagSuggestionState.value = TagSuggestionUiState.Idle
            return
        }
        tagSuggestionJob?.cancel()
        tagSuggestionJob = viewModelScope.launch {
            _tagSuggestionState.value = TagSuggestionUiState.Loading
            aiService.suggestTagForSchedule(
                title = cleanTitle,
                notes = cleanNotes,
                customTags = currentCustomTags()
            ).onSuccess { suggestion ->
                _tagSuggestionState.value = TagSuggestionUiState.Ready(suggestion)
            }.onFailure { err ->
                _tagSuggestionState.value = TagSuggestionUiState.Error(
                    err.localizedMessage ?: "Could not suggest a tag"
                )
            }
        }
    }

    fun clearAiTagSuggestion() {
        tagSuggestionJob?.cancel()
        _tagSuggestionState.value = TagSuggestionUiState.Idle
    }

    fun createSuggestedCustomTag(
        name: String,
        colorName: String,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val cleanName = name.trim().take(50)
            if (cleanName.isEmpty()) return@launch
            val existing = currentCustomTags().firstOrNull {
                it.name.equals(cleanName, ignoreCase = true)
            }
            if (existing != null) {
                onCreated(existing.id)
                return@launch
            }
            val nextOrder = (currentCustomTags().maxOfOrNull { it.sortOrder } ?: 2L) + 1L
            val resolved = NamedColorPalette.resolve(colorName)
            repository.addCustomTag(
                name = cleanName,
                colorName = resolved.canonicalName,
                permanent = true,
                durationHours = 0L,
                sortOrder = nextOrder
            ).onSuccess { newTagId ->
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.TAGS,
                        title = "Created Tag: $cleanName",
                        detail = resolved.canonicalName,
                        afterTags = listOf(
                            TagSnapshotRecord(
                                id = newTagId,
                                name = cleanName,
                                colorName = resolved.canonicalName,
                                permanent = true,
                                durationHours = 0L,
                                sortOrder = nextOrder
                            )
                        )
                    )
                )
                onCreated(newTagId)
                postNotice("Created & applied custom tag \"$cleanName\"")
            }.onFailure {
                postNotice(it.localizedMessage ?: "Failed to create custom tag")
            }
        }
    }

    // --- ALARM & AUTO-ALARM ACTIONS ---

    fun setAlarmFromSchedule(item: ScheduleItem) {
        viewModelScope.launch {
            val lead = preferencesState.value.autoAlarmLeadMinutes
            val triggerMin = (item.timeMinutes - lead).coerceIn(0L, 1439L)
            repository.addAlarm(
                label = item.title,
                timeMinutes = triggerMin,
                enabled = true,
                fromSchedule = true,
                scheduleId = item.id,
                tagId = item.tagId,
                repeatDaily = true
            ).onSuccess { alarm ->
                scheduleAlarmIfAllowed(alarm)
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.ALARMS,
                        title = "Added Alarm: ${alarm.label}",
                        detail = formatTime12h(alarm.timeMinutes),
                        afterAlarms = listOf(AlarmSnapshotRecord.fromAlarmItem(alarm))
                    )
                )
                postNotice("Alarm set for ${formatTime12h(alarm.timeMinutes)} (${alarm.label})")
            }.onFailure {
                postNotice("Failed to create alarm")
            }
        }
    }

    fun addManualAlarm(label: String, timeMinutes: Long, repeatDaily: Boolean) {
        viewModelScope.launch {
            repository.addAlarm(
                label = label,
                timeMinutes = timeMinutes,
                enabled = true,
                fromSchedule = false,
                scheduleId = "",
                tagId = "",
                repeatDaily = repeatDaily
            ).onSuccess { alarm ->
                alarmScheduler.scheduleAlarm(alarm)
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.ALARMS,
                        title = "Added Alarm: ${alarm.label}",
                        detail = formatTime12h(alarm.timeMinutes),
                        afterAlarms = listOf(AlarmSnapshotRecord.fromAlarmItem(alarm))
                    )
                )
                postNotice("Alarm armed for ${formatTime12h(alarm.timeMinutes)}")
            }.onFailure {
                postNotice("Failed to add alarm")
            }
        }
    }

    fun toggleAlarmEnabled(alarm: AlarmItem) {
        viewModelScope.launch {
            val nextEnabled = !alarm.enabled
            repository.updateAlarm(alarm.id, enabled = nextEnabled)
                .onSuccess {
                    if (nextEnabled) {
                        scheduleAlarmIfAllowed(alarm.copy(enabled = true))
                    } else {
                        alarmScheduler.cancelAlarm(alarm.id)
                    }
                    recordGlobalUndo(
                        GlobalUndoEntry(
                            domain = UndoDomain.ALARMS,
                            title = "${if (nextEnabled) "Enabled" else "Paused"} Alarm: ${alarm.label}",
                            detail = formatTime12h(alarm.timeMinutes),
                            beforeAlarms = listOf(AlarmSnapshotRecord.fromAlarmItem(alarm)),
                            afterAlarms = listOf(AlarmSnapshotRecord.fromAlarmItem(alarm.copy(enabled = nextEnabled)))
                        )
                    )
                }
        }
    }

    fun deleteAlarm(alarm: AlarmItem) {
        val beforeSnap = AlarmSnapshotRecord.fromAlarmItem(alarm)
        viewModelScope.launch {
            alarmScheduler.cancelAlarm(alarm.id)
            repository.deleteAlarm(alarm.id)
                .onSuccess {
                    recordGlobalUndo(
                        GlobalUndoEntry(
                            domain = UndoDomain.ALARMS,
                            title = "Deleted Alarm: ${alarm.label}",
                            detail = formatTime12h(alarm.timeMinutes),
                            beforeAlarms = listOf(beforeSnap)
                        )
                    )
                    postNotice("Deleted alarm \"${alarm.label}\"")
                }
        }
    }

    fun deleteSelectedAlarms(alarms: List<AlarmItem>) {
        if (alarms.isEmpty()) return
        val beforeSnaps = alarms.map(AlarmSnapshotRecord::fromAlarmItem)
        viewModelScope.launch {
            alarms.forEach { alarmScheduler.cancelAlarm(it.id) }
            repository.deleteAllAlarms(alarms)
                .onSuccess { count ->
                    recordGlobalUndo(
                        GlobalUndoEntry(
                            domain = UndoDomain.ALARMS,
                            title = "Deleted $count Selected Alarm(s)",
                            detail = alarms.take(2).joinToString(", ") { it.label },
                            beforeAlarms = beforeSnaps
                        )
                    )
                    postNotice("Deleted $count selected alarm(s)")
                }
                .onFailure { postNotice("Failed to delete selected alarms") }
        }
    }

    fun deleteAllAlarms() {
        val list = currentAlarms()
        if (list.isEmpty()) return
        val beforeSnaps = list.map(AlarmSnapshotRecord::fromAlarmItem)
        viewModelScope.launch {
            list.forEach { alarmScheduler.cancelAlarm(it.id) }
            repository.deleteAllAlarms(list)
                .onSuccess {
                    recordGlobalUndo(
                        GlobalUndoEntry(
                            domain = UndoDomain.ALARMS,
                            title = "Cleared All $it Alarm(s)",
                            detail = "Removed all active and paused alarms",
                            beforeAlarms = beforeSnaps
                        )
                    )
                    postNotice("Cleared all $it alarms")
                }
        }
    }

    fun autoSetAlarmsFromSchedule(tagFilter: String? = null) {
        viewModelScope.launch {
            val prefs = preferencesState.value
            val customTags = currentCustomTags()
            val effectiveTagFilter = tagFilter ?: currentIsolatedTagId()
            val existingScheduleIds = currentAlarms().mapNotNull { it.scheduleId.takeIf(String::isNotBlank) }.toSet()
            val candidates = currentSchedules().filter { item ->
                item.enabled &&
                    (effectiveTagFilter == null || ScheduledMultiTimerPlanner.matchesTag(item.tagId, effectiveTagFilter, customTags)) &&
                    item.id !in existingScheduleIds
            }
            val scopeLabel = effectiveTagFilter?.let { BuiltInTags.displayName(it, customTags) }
            if (candidates.isEmpty()) {
                postNotice(
                    if (scopeLabel != null) "All enabled $scopeLabel alarms are already set"
                    else "All enabled schedule alarms are already set"
                )
                return@launch
            }
            val createdAlarms = mutableListOf<AlarmSnapshotRecord>()
            candidates.forEach { item ->
                val triggerMin = (item.timeMinutes - prefs.autoAlarmLeadMinutes).coerceIn(0L, 1439L)
                val res = repository.addAlarm(
                    label = item.title,
                    timeMinutes = triggerMin,
                    enabled = true,
                    fromSchedule = true,
                    scheduleId = item.id,
                    tagId = item.tagId,
                    repeatDaily = true
                )
                res.onSuccess { alarm ->
                    scheduleAlarmIfAllowed(alarm)
                    createdAlarms.add(AlarmSnapshotRecord.fromAlarmItem(alarm))
                }
            }
            if (createdAlarms.isNotEmpty()) {
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.ALARMS,
                        title = "Auto-Set ${createdAlarms.size} Alarm(s)",
                        detail = scopeLabel ?: "All schedules (${prefs.autoAlarmLeadMinutes}m lead)",
                        afterAlarms = createdAlarms
                    )
                )
            }
            val tagSuffix = if (scopeLabel != null) " for $scopeLabel" else ""
            postNotice("Auto-set ${createdAlarms.size} schedule alarms$tagSuffix (${prefs.autoAlarmLeadMinutes}m lead)")
        }
    }

    fun canScheduleExactAlarms(): Boolean = alarmScheduler.canScheduleExactAlarms()
    fun openExactAlarmSettings() = alarmScheduler.openExactAlarmSettings()
    fun canUseFullScreenIntent(): Boolean = alarmScheduler.canUseFullScreenIntent()
    fun openFullScreenIntentSettings() = alarmScheduler.openFullScreenIntentSettings()

    fun setHardwareButtonDismissEnabled(enabled: Boolean) {
        alarmScheduler.setHardwareButtonDismissEnabled(enabled)
        postNotice(
            if (enabled) "Volume Down/Up will now stop ringing and clear alerts"
            else "Hardware volume buttons won't dismiss alerts"
        )
    }

    fun setPersistentScreenAlertEnabled(enabled: Boolean) {
        alarmScheduler.setPersistentScreenAlertEnabled(enabled)
        postNotice(
            if (enabled) "Alerts will pop on screen and stay pinned until dismissed"
            else "Persistent on-screen alert popup disabled"
        )
    }

    fun testGentleEarlyAlert() {
        val nextEvent = currentSchedules().firstOrNull { it.enabled }
        val label = nextEvent?.title ?: "Upcoming Scheduled Event"
        val timeText = nextEvent?.let { formatTime12h(it.timeMinutes) } ?: "in 10 min"
        alarmScheduler.sendPreviewEarlyAlert(label = label, eventTimeText = timeText)
        postNotice("Sent gentle early alert for \"$label\" — try Snooze or Dismiss")
    }

    // --- TIMER, AUTO-TIMER & 1-CLICK MULTI-TIMER ENGINE ---

    /**
     * Master Single-Tag Mode selector: activates ONLY [tagId] for scheduled timers, schedule alarms,
     * and 10-min early alerts, immediately stopping & silencing every other tag.
     * Passing null/blank stops ALL tags' scheduled timers.
     */
    fun selectExclusiveActiveTag(tagId: String?) {
        val customTags = currentCustomTags()
        val canonical = tagId?.let { ScheduledMultiTimerPlanner.canonicalTagId(it, customTags) }
        if (canonical.isNullOrBlank()) {
            setAutoStartForTag(null, false)
            return
        }
        _isolateOtherTags.value = true
        _selectedTimerTagId.value = canonical
        setAutoStartForTag(canonical, true)
    }

    fun setIsolateOtherTags(enabled: Boolean) {
        val nowMillis = System.currentTimeMillis()
        val customTags = currentCustomTags()
        val activeAutoTag = _autoStartTagId.value?.takeIf { it.isNotBlank() }
        _isolateOtherTags.value = enabled
        alarmScheduler.setTimerIsolationState(
            activeAutoTagId = activeAutoTag,
            isolateOtherTags = enabled,
            allowedTagAliases = aliasesForTag(activeAutoTag, customTags)
        )
        lastStaleTimerSweepSignature = null

        if (enabled && activeAutoTag != null) {
            val (kept, removed) = ScheduledMultiTimerPlanner.stripOtherTagsScheduledRuns(
                activeTimers = _activeTimers.value,
                keepTagId = activeAutoTag,
                customTags = customTags
            )
            if (removed.isNotEmpty()) {
                stopAndCancelTimerRuns(removed)
                _activeTimers.value = kept
            }
            alarmScheduler.clearStatusNotificationCache()
            syncOsTimerCompletionAlarms(nowMillis)
            val activeTagName = BuiltInTags.displayName(activeAutoTag, customTags)
            val stoppedNote = if (removed.isNotEmpty()) " (stopped ${removed.size} running/waiting)" else ""
            postNotice("Single-tag lock ON — only $activeTagName runs$stoppedNote")
        } else {
            alarmScheduler.clearStatusNotificationCache()
            syncOsTimerCompletionAlarms(nowMillis)
            postNotice(
                if (enabled) "Single-tag lock ON — other tags' timers & alerts blocked"
                else "Single-tag lock OFF — other tags can also run"
            )
        }
    }

    fun turnOffOtherTagsScheduledTimers(keepTagId: String? = _autoStartTagId.value) {
        val nowMillis = System.currentTimeMillis()
        val customTags = currentCustomTags()
        val canonicalKeep = keepTagId?.let { ScheduledMultiTimerPlanner.canonicalTagId(it, customTags) }
        lastStaleTimerSweepSignature = null

        if (canonicalKeep.isNullOrBlank()) {
            val (kept, removed) = ScheduledMultiTimerPlanner.stripTagScheduledRuns(
                activeTimers = _activeTimers.value,
                targetTagId = null,
                customTags = customTags
            )
            if (removed.isNotEmpty()) {
                stopAndCancelTimerRuns(removed)
                _activeTimers.value = kept
            }
            _autoStartTagId.value = null
            _autoStartMinStartSeconds.value = null
            _isolateOtherTags.value = true
            alarmScheduler.setTimerIsolationState(
                activeAutoTagId = null,
                isolateOtherTags = true,
                allowedTagAliases = emptySet()
            )
            alarmScheduler.stopRinging()
            currentAlarms()
                .filter { it.fromSchedule || it.tagId.isNotBlank() }
                .forEach { alarmScheduler.cancelAlarm(it.id) }
            alarmScheduler.syncEarlyAlerts(emptyList(), false)
            val allScheduleIds = currentSchedules().mapNotNull { it.id.takeIf(String::isNotBlank) }
            alarmScheduler.cancelStaleTimerCompletions(emptySet(), allScheduleIds)
            scheduledOsTimerEndpoints.clear()
            alarmScheduler.clearStatusNotificationCache()
            syncOsTimerCompletionAlarms(nowMillis)
            postNotice("Stopped ALL scheduled timers, alarms & background alerts")
            return
        }

        _isolateOtherTags.value = true
        if (_autoStartTagId.value == null ||
            !ScheduledMultiTimerPlanner.matchesTag(_autoStartTagId.value.orEmpty(), canonicalKeep, customTags)
        ) {
            val nowSeconds = ScheduledMultiTimerPlanner.currentSecondsOfDay(nowMillis)
            _autoStartTagId.value = canonicalKeep
            _autoStartMinStartSeconds.value =
                (nowSeconds - ScheduledMultiTimerPlanner.AUTO_START_GRACE_SECONDS).coerceAtLeast(0L)
        }
        alarmScheduler.setTimerIsolationState(
            activeAutoTagId = canonicalKeep,
            isolateOtherTags = true,
            allowedTagAliases = aliasesForTag(canonicalKeep, customTags)
        )

        val (kept, removed) = ScheduledMultiTimerPlanner.stripOtherTagsScheduledRuns(
            activeTimers = _activeTimers.value,
            keepTagId = canonicalKeep,
            customTags = customTags
        )
        if (removed.isNotEmpty()) {
            stopAndCancelTimerRuns(removed)
            _activeTimers.value = kept
        }
        val activeRinging = ringingAlert.value
        if (activeRinging != null && kept.none {
                val alertId = ScheduledMultiTimerPlanner.alertIdFor(it)
                alertId == activeRinging.alertId ||
                    ScheduledMultiTimerPlanner.startAlertIdFor(alertId) == activeRinging.alertId
            }
        ) {
            alarmScheduler.stopRinging()
        }

        // Cancel schedule-linked alarms, early alerts & stale OS timers from all other tags immediately
        alarmScheduler.syncAllAlarms(
            alarms = currentAlarms(),
            allowedTagId = canonicalKeep,
            matchesTag = { a, b -> ScheduledMultiTimerPlanner.matchesTag(a, b, customTags) }
        )
        val scopedEarlySchedules = currentSchedules().map { item ->
            if (ScheduledMultiTimerPlanner.matchesTag(item.tagId, canonicalKeep, customTags)) {
                item
            } else {
                item.copy(enabled = false)
            }
        }
        alarmScheduler.syncEarlyAlerts(scopedEarlySchedules, preferencesState.value.earlyAlertEnabled)
        alarmScheduler.clearStatusNotificationCache()
        syncOsTimerCompletionAlarms(nowMillis)

        val keepName = BuiltInTags.displayName(canonicalKeep, customTags)
        val notice = if (removed.isNotEmpty()) {
            "Stopped ${removed.size} other-tag timer(s) & all background alerts — ONLY $keepName is active"
        } else {
            "Stopped all other tags (timers, alarms & background alerts) — ONLY $keepName is active"
        }
        postNotice(notice)
    }

    fun setAutoStartForTag(tagId: String?, enabled: Boolean) {
        val customTags = currentCustomTags()
        val canonicalTarget = tagId?.let { ScheduledMultiTimerPlanner.canonicalTagId(it, customTags) }
        val nowMillis = System.currentTimeMillis()
        val nowSeconds = ScheduledMultiTimerPlanner.currentSecondsOfDay(nowMillis)
        val today = todayDateKey(nowMillis)
        resetDailySlotKeysIfNeeded(today)
        lastStaleTimerSweepSignature = null

        if (enabled) {
            if (canonicalTarget.isNullOrBlank()) {
                postNotice("Select a specific tag (like College or a custom tag) to enable Auto-Start")
                return
            }
            val minStart = (nowSeconds - ScheduledMultiTimerPlanner.AUTO_START_GRACE_SECONDS).coerceAtLeast(0L)
            _autoStartTagId.value = canonicalTarget
            _autoStartMinStartSeconds.value = minStart
            alarmScheduler.setTimerIsolationState(
                activeAutoTagId = canonicalTarget,
                isolateOtherTags = _isolateOtherTags.value,
                allowedTagAliases = aliasesForTag(canonicalTarget, customTags)
            )

            // Stop & cancel scheduled timers from OTHER tags so nothing interferes with this tag
            var stoppedOtherCount = 0
            if (_isolateOtherTags.value) {
                val (kept, removed) = ScheduledMultiTimerPlanner.stripOtherTagsScheduledRuns(
                    activeTimers = _activeTimers.value,
                    keepTagId = canonicalTarget,
                    customTags = customTags
                )
                if (removed.isNotEmpty()) {
                    stopAndCancelTimerRuns(removed)
                    _activeTimers.value = kept
                    stoppedOtherCount = removed.size
                }
            } else {
                val removed = _activeTimers.value.filter { run ->
                    run.waitingForSchedule && !ScheduledMultiTimerPlanner.matchesTag(run.tagId, canonicalTarget, customTags)
                }
                if (removed.isNotEmpty()) {
                    stopAndCancelTimerRuns(removed)
                    _activeTimers.update { list -> list - removed.toSet() }
                    stoppedOtherCount = removed.size
                }
            }

            alarmScheduler.clearStatusNotificationCache()
            syncScheduledTimersWithClock(nowMillis)

            val tagName = BuiltInTags.displayName(canonicalTarget, customTags)
            val timeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
                timers = currentTimers(),
                schedules = currentSchedules(),
                includeUnlinkedSchedules = true,
                nowEpochMillis = nowMillis,
                todayKey = today,
                tagFilter = canonicalTarget,
                customTags = customTags
            )
            val partition = ScheduledMultiTimerPlanner.partitionTimelineForDisplay(
                timeline = timeline,
                activeTimers = _activeTimers.value,
                nowSecondsOfDay = nowSeconds,
                minStartSecondsOfDay = minStart
            )
            val skippedIds = partition.skippedEarlierToday.map { it.scheduleId }
            if (skippedIds.isNotEmpty()) {
                markSchedulesAutoCompletedToday(
                    scheduleIds = skippedIds,
                    todayKey = today,
                    respectManualUncheck = true
                )
            }
            val skipped = partition.skippedEarlierToday.size
            val nextUpcoming = partition.upcomingOrActive.firstOrNull()
            val otherNote = if (stoppedOtherCount > 0) " • turned off $stoppedOtherCount other-tag timer(s)" else ""
            val notice = when {
                nextUpcoming != null -> {
                    val skippedNote = if (skipped > 0) " (skipped & ticked $skipped earlier)" else ""
                    "Auto-start ON for $tagName only — next: ${formatTime12h(nextUpcoming.timeMinutes)} ${nextUpcoming.label}$skippedNote$otherNote"
                }
                skipped > 0 ->
                    "Auto-start ON for $tagName only — $skipped earlier schedules passed & ticked; ready for tomorrow$otherNote"
                else ->
                    "Auto-start ON for $tagName only$otherNote"
            }
            postNotice(notice)
        } else {
            val currentActive = _autoStartTagId.value
            val shouldDisable = canonicalTarget.isNullOrBlank() ||
                (currentActive != null && ScheduledMultiTimerPlanner.matchesTag(currentActive, canonicalTarget, customTags))
            val stoppedTag = canonicalTarget ?: currentActive
            if (shouldDisable) {
                _autoStartTagId.value = null
                _autoStartMinStartSeconds.value = null
                alarmScheduler.setTimerIsolationState(
                    activeAutoTagId = null,
                    isolateOtherTags = _isolateOtherTags.value,
                    allowedTagAliases = emptySet()
                )
            }
            // Stop and clear ALL scheduled/auto-started/waiting timers for the disabled tag so it truly turns OFF
            val (kept, removed) = ScheduledMultiTimerPlanner.stripTagScheduledRuns(
                activeTimers = _activeTimers.value,
                targetTagId = stoppedTag,
                customTags = customTags
            )
            if (removed.isNotEmpty()) {
                stopAndCancelTimerRuns(removed)
                _activeTimers.value = kept
            }
            alarmScheduler.clearStatusNotificationCache()
            syncOsTimerCompletionAlarms(nowMillis)
            if (shouldDisable || removed.isNotEmpty()) {
                val tagName = stoppedTag?.let { BuiltInTags.displayName(it, customTags) } ?: "schedules"
                val stoppedNote = if (removed.isNotEmpty()) " (stopped ${removed.size} scheduled timer(s))" else ""
                postNotice("Auto-start OFF for $tagName$stoppedNote")
            }
        }
    }

    fun selectTimerTag(tagId: String?) {
        val normalized = tagId?.let { ScheduledMultiTimerPlanner.canonicalTagId(it, currentCustomTags()) }
        if (_selectedTimerTagId.value == normalized) return
        // Switching which tag you are viewing must NEVER trigger auto-start for other tags
        _selectedTimerTagId.value = normalized
    }

    fun stopRingingAlert() {
        alarmScheduler.stopRinging()
    }

    fun testTimerRing() {
        alarmScheduler.testTimerRing()
        postNotice("Testing timer ring & vibration — tap Stop Ringing to silence")
    }

    fun refreshStatusNotifications() {
        alarmScheduler.clearStatusNotificationCache()
        val isolatedTag = currentIsolatedTagId()
        val customTags = currentCustomTags()
        val visibleAlarms = if (isolatedTag != null) {
            currentAlarms().filter {
                it.tagId.isBlank() || ScheduledMultiTimerPlanner.matchesTag(it.tagId, isolatedTag, customTags)
            }
        } else {
            currentAlarms()
        }
        alarmScheduler.updateActiveAlarmStatusNotification(visibleAlarms)
        syncOsTimerCompletionAlarms()
    }

    fun setTimerFromSchedule(item: ScheduleItem) {
        viewModelScope.launch {
            val customTags = currentCustomTags()
            val canonicalTag = ScheduledMultiTimerPlanner.canonicalTagId(item.tagId, customTags) ?: item.tagId
            val groupLabel = BuiltInTags.displayName(canonicalTag, customTags)
            val seconds = (item.durationMinutes * 60L).coerceIn(1L, 86400L)
            repository.addTimer(
                label = item.title,
                durationSeconds = seconds,
                selectedForBatch = true,
                fromSchedule = true,
                scheduleId = item.id,
                groupName = groupLabel
            ).onSuccess { newId ->
                val createdTimer = TimerItem(
                    id = newId,
                    label = item.title,
                    durationSeconds = seconds,
                    selectedForBatch = true,
                    fromSchedule = true,
                    scheduleId = item.id,
                    groupName = groupLabel
                )
                startSingleTimer(createdTimer)
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.TIMERS,
                        title = "Added Timer: ${item.title}",
                        detail = "${formatDurationCompact(seconds)} ($groupLabel)",
                        afterTimers = listOf(TimerSnapshotRecord.fromTimerItem(createdTimer))
                    )
                )
                postNotice("Started ${formatDurationCompact(seconds)} timer for ${item.title}")
            }.onFailure {
                postNotice("Failed to create timer")
            }
        }
    }

    fun addManualTimer(
        label: String,
        durationSeconds: Long,
        selectedForBatch: Boolean,
        groupName: String
    ) {
        viewModelScope.launch {
            repository.addTimer(
                label = label,
                durationSeconds = durationSeconds,
                selectedForBatch = selectedForBatch,
                fromSchedule = false,
                scheduleId = "",
                groupName = groupName
            ).onSuccess { newId ->
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.TIMERS,
                        title = "Added Timer: $label",
                        detail = formatDurationCompact(durationSeconds),
                        afterTimers = listOf(
                            TimerSnapshotRecord(
                                id = newId,
                                label = label,
                                durationSeconds = durationSeconds,
                                selectedForBatch = selectedForBatch,
                                fromSchedule = false,
                                scheduleId = "",
                                groupName = groupName
                            )
                        )
                    )
                )
                postNotice("Saved timer \"$label\" (${formatDurationCompact(durationSeconds)})")
            }.onFailure {
                postNotice("Failed to add timer")
            }
        }
    }

    fun toggleTimerBatchSelection(timer: TimerItem) {
        val nextSelected = !timer.selectedForBatch
        viewModelScope.launch {
            repository.updateTimerSelection(timer.id, nextSelected)
                .onSuccess {
                    recordGlobalUndo(
                        GlobalUndoEntry(
                            domain = UndoDomain.TIMERS,
                            title = "${if (nextSelected) "Selected" else "Deselected"} Timer: ${timer.label}",
                            detail = formatDurationCompact(timer.durationSeconds),
                            beforeTimers = listOf(TimerSnapshotRecord.fromTimerItem(timer)),
                            afterTimers = listOf(TimerSnapshotRecord.fromTimerItem(timer.copy(selectedForBatch = nextSelected)))
                        )
                    )
                }
        }
    }

    fun setTimersBatchSelection(timers: List<TimerItem>, selected: Boolean) {
        val toUpdate = timers.filter { it.selectedForBatch != selected }
        if (toUpdate.isEmpty()) return
        val beforeSnaps = mutableListOf<TimerSnapshotRecord>()
        val afterSnaps = mutableListOf<TimerSnapshotRecord>()
        viewModelScope.launch {
            toUpdate.forEach { timer ->
                if (repository.updateTimerSelection(timer.id, selected).isSuccess) {
                    beforeSnaps.add(TimerSnapshotRecord.fromTimerItem(timer))
                    afterSnaps.add(TimerSnapshotRecord.fromTimerItem(timer.copy(selectedForBatch = selected)))
                }
            }
            if (afterSnaps.isNotEmpty()) {
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.TIMERS,
                        title = "${if (selected) "Selected" else "Deselected"} ${afterSnaps.size} Timer(s)",
                        detail = toUpdate.firstOrNull()?.groupName ?: "Batch timers",
                        beforeTimers = beforeSnaps,
                        afterTimers = afterSnaps
                    )
                )
            }
        }
    }

    fun deleteTimer(timer: TimerItem) {
        val matchingActive = _activeTimers.value.filter { it.timerId == timer.id }
        if (matchingActive.isNotEmpty()) {
            stopAndCancelTimerRuns(matchingActive)
            _activeTimers.value = _activeTimers.value.filterNot { it.timerId == timer.id }
        }
        val beforeSnap = TimerSnapshotRecord.fromTimerItem(timer)
        viewModelScope.launch {
            repository.deleteTimer(timer.id)
                .onSuccess {
                    recordGlobalUndo(
                        GlobalUndoEntry(
                            domain = UndoDomain.TIMERS,
                            title = "Deleted Timer: ${timer.label}",
                            detail = formatDurationCompact(timer.durationSeconds),
                            beforeTimers = listOf(beforeSnap)
                        )
                    )
                    postNotice("Deleted timer \"${timer.label}\"")
                }
        }
    }

    fun deleteSelectedTimers(timers: List<TimerItem>) {
        if (timers.isEmpty()) return
        val ids = timers.map { it.id }.toSet()
        val matchingActive = _activeTimers.value.filter { it.timerId in ids }
        if (matchingActive.isNotEmpty()) {
            stopAndCancelTimerRuns(matchingActive)
            _activeTimers.value = _activeTimers.value.filterNot { it.timerId in ids }
        }
        viewModelScope.launch {
            val deletedSnaps = mutableListOf<TimerSnapshotRecord>()
            timers.forEach { timer ->
                if (repository.deleteTimer(timer.id).isSuccess) {
                    deletedSnaps.add(TimerSnapshotRecord.fromTimerItem(timer))
                }
            }
            if (deletedSnaps.isNotEmpty()) {
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.TIMERS,
                        title = "Deleted ${deletedSnaps.size} Selected Timer(s)",
                        detail = deletedSnaps.take(2).joinToString(", ") { it.label },
                        beforeTimers = deletedSnaps
                    )
                )
                postNotice("Deleted ${deletedSnaps.size} selected timer(s)")
            } else {
                postNotice("Failed to delete selected timers")
            }
        }
    }

    fun deleteAllTimers(timers: List<TimerItem>, scopeLabel: String) {
        if (timers.isEmpty()) {
            postNotice("No timers in $scopeLabel to delete")
            return
        }
        val ids = timers.map { it.id }.toSet()
        val matchingActive = _activeTimers.value.filter { it.timerId in ids }
        if (matchingActive.isNotEmpty()) {
            stopAndCancelTimerRuns(matchingActive)
            _activeTimers.value = _activeTimers.value.filterNot { it.timerId in ids }
        }
        viewModelScope.launch {
            val deletedSnaps = mutableListOf<TimerSnapshotRecord>()
            timers.forEach { timer ->
                if (repository.deleteTimer(timer.id).isSuccess) {
                    deletedSnaps.add(TimerSnapshotRecord.fromTimerItem(timer))
                }
            }
            if (deletedSnaps.isNotEmpty()) {
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.TIMERS,
                        title = "Cleared $scopeLabel Timers (${deletedSnaps.size})",
                        detail = "Removed all timers in $scopeLabel",
                        beforeTimers = deletedSnaps
                    )
                )
                postNotice("Deleted all ${deletedSnaps.size} timer(s) from $scopeLabel")
            } else {
                postNotice("Failed to delete timers")
            }
        }
    }

    fun dismissAllActiveTimers() {
        val current = _activeTimers.value
        if (current.isEmpty()) return
        stopAndCancelTimerRuns(current)
        _activeTimers.value = emptyList()
        syncOsTimerCompletionAlarms()
        postNotice("Stopped and cleared all ${current.size} active timer(s)")
    }

    fun autoSetTimersFromSchedule(tagFilter: String? = _selectedTimerTagId.value) {
        viewModelScope.launch {
            val tags = currentCustomTags()
            val nowMillis = System.currentTimeMillis()
            val normalizedFilter = tagFilter?.let { ScheduledMultiTimerPlanner.canonicalTagId(it, tags) }
            val existingScheduleIds = currentTimers().mapNotNull { it.scheduleId.takeIf(String::isNotBlank) }.toSet()
            val candidates = currentSchedules()
                .filter { item ->
                    item.enabled &&
                        !item.isExpired(nowMillis) &&
                        (normalizedFilter == null || ScheduledMultiTimerPlanner.matchesTag(item.tagId, normalizedFilter, tags)) &&
                        item.id !in existingScheduleIds
                }
                .sortedWith(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }, { it.title.lowercase() }))

            val scopeLabel = normalizedFilter?.let { BuiltInTags.displayName(it, tags) }
            if (candidates.isEmpty()) {
                val msg = if (scopeLabel != null) {
                    "All enabled $scopeLabel schedule timers are already synced"
                } else {
                    "All enabled schedule timers are already synced in time order"
                }
                postNotice(msg)
                return@launch
            }
            val createdTimers = mutableListOf<TimerSnapshotRecord>()
            candidates.forEach { item ->
                val canonicalItemTag = ScheduledMultiTimerPlanner.canonicalTagId(item.tagId, tags) ?: item.tagId
                val seconds = (item.durationMinutes * 60L).coerceIn(1L, 86400L)
                val groupLabel = BuiltInTags.displayName(canonicalItemTag, tags)
                val res = repository.addTimer(
                    label = item.title,
                    durationSeconds = seconds,
                    selectedForBatch = true,
                    fromSchedule = true,
                    scheduleId = item.id,
                    groupName = groupLabel
                )
                res.onSuccess { newId ->
                    createdTimers.add(
                        TimerSnapshotRecord(
                            id = newId,
                            label = item.title,
                            durationSeconds = seconds,
                            selectedForBatch = true,
                            fromSchedule = true,
                            scheduleId = item.id,
                            groupName = groupLabel
                        )
                    )
                }
            }
            if (createdTimers.isNotEmpty()) {
                recordGlobalUndo(
                    GlobalUndoEntry(
                        domain = UndoDomain.TIMERS,
                        title = "Synced ${createdTimers.size} Schedule Timer(s)",
                        detail = scopeLabel ?: "All enabled schedule timers",
                        afterTimers = createdTimers
                    )
                )
            }
            val suffix = if (scopeLabel != null) " for $scopeLabel" else ""
            postNotice("Synced ${createdTimers.size} schedule timers$suffix in time order")
        }
    }

    fun startSingleTimer(timer: TimerItem) {
        val nowMillis = System.currentTimeMillis()
        val nowSeconds = ScheduledMultiTimerPlanner.currentSecondsOfDay(nowMillis)
        val today = todayDateKey()
        val schedules = currentSchedules()
        val customTags = currentCustomTags()
        val linked = ScheduledMultiTimerPlanner.resolveLinkedSchedule(timer, schedules, customTags)
        val resolvedTag = linked?.let { ScheduledMultiTimerPlanner.canonicalTagId(it.tagId, customTags) ?: it.tagId }
            ?: ScheduledMultiTimerPlanner.resolveTimerTagId(timer, schedules, customTags).orEmpty()
        val duration = timer.durationSeconds.coerceAtLeast(1L)
        val slotKey = if (linked != null) {
            ScheduledMultiTimerPlanner.slotKey(today, linked.id, linked.timeMinutes)
        } else ""

        if (linked != null) {
            val startSec = linked.timeMinutes.coerceIn(0L, 1439L) * 60L
            val endSec = startSec + duration
            if (nowSeconds in startSec until endSec && slotKey.isNotBlank()) {
                autoTriggeredSlotKeys.add(slotKey)
                dismissedSlotKeys.remove(slotKey)
            }
        }

        val newRun = ActiveTimerRun(
            runId = UUID.randomUUID().toString(),
            timerId = timer.id,
            label = timer.label,
            totalSeconds = duration,
            remainingSeconds = duration,
            running = true,
            finished = false,
            scheduleId = linked?.id ?: timer.scheduleId,
            tagId = resolvedTag,
            scheduledTimeMinutes = linked?.timeMinutes?.coerceIn(0L, 1439L),
            waitingForSchedule = false,
            autoStarted = false,
            targetEndEpochMillis = nowMillis + duration * 1000L,
            slotKey = slotKey
        )
        _activeTimers.update { existing ->
            ScheduledMultiTimerPlanner.sortActiveRuns(existing + newRun)
        }
        syncOsTimerCompletionAlarms(nowMillis)
        ensureTickerRunning()
    }

    fun launchSelectedTimersOneClick(tagFilter: String? = _selectedTimerTagId.value) {
        val scoped = ScheduledMultiTimerPlanner.filterTimersByTag(
            timers = currentTimers(),
            schedules = currentSchedules(),
            customTags = currentCustomTags(),
            tagFilter = tagFilter
        )
        val selected = scoped.filter { it.selectedForBatch }
        if (selected.isEmpty()) {
            val scopeLabel = tagFilter?.let { BuiltInTags.displayName(it, currentCustomTags()) }
            postNotice(
                if (scopeLabel != null) "Select at least one $scopeLabel timer first"
                else "Select at least one timer for 1-click multi-run"
            )
            return
        }
        val plan = launchTimersBatch(selected)
        postNotice(formatBatchLaunchNotice(plan))
    }

    fun launchAllTimersOneClick(tagFilter: String? = _selectedTimerTagId.value) {
        val all = ScheduledMultiTimerPlanner.filterTimersByTag(
            timers = currentTimers(),
            schedules = currentSchedules(),
            customTags = currentCustomTags(),
            tagFilter = tagFilter
        )
        if (all.isEmpty()) {
            val scopeLabel = tagFilter?.let { BuiltInTags.displayName(it, currentCustomTags()) }
            postNotice(
                if (scopeLabel != null) "Sync or add $scopeLabel timers first"
                else "Add timers first to run them"
            )
            return
        }
        val plan = launchTimersBatch(all)
        postNotice(formatBatchLaunchNotice(plan))
    }

    private fun launchTimersBatch(timersToLaunch: List<TimerItem>): BatchLaunchPlan {
        val nowMillis = System.currentTimeMillis()
        val nowSeconds = ScheduledMultiTimerPlanner.currentSecondsOfDay(nowMillis)
        val today = todayDateKey()
        resetDailySlotKeysIfNeeded(today)

        val plan = ScheduledMultiTimerPlanner.planBatchLaunch(
            timersToLaunch = timersToLaunch,
            schedules = currentSchedules(),
            existingActiveTimers = _activeTimers.value,
            nowSecondsOfDay = nowSeconds,
            nowEpochMillis = nowMillis,
            todayKey = today,
            customTags = currentCustomTags()
        )
        autoTriggeredSlotKeys.addAll(plan.newlyTriggeredSlotKeys)
        plan.armedUpcomingRuns.forEach { armed ->
            if (armed.slotKey.isNotBlank()) dismissedSlotKeys.remove(armed.slotKey)
        }
        if (plan.skippedScheduleIds.isNotEmpty()) {
            markSchedulesAutoCompletedToday(
                scheduleIds = plan.skippedScheduleIds,
                todayKey = today,
                respectManualUncheck = true
            )
        }
        _activeTimers.value = plan.updatedActiveTimers
        syncOsTimerCompletionAlarms(nowMillis)
        ensureTickerRunning()
        return plan
    }

    private fun formatBatchLaunchNotice(plan: BatchLaunchPlan): String {
        val armed = plan.armedUpcomingRuns
        val started = plan.startedNowCount
        val skipped = plan.skippedPastCount
        val skippedNote = if (skipped > 0) " (skipped $skipped earlier)" else ""
        return when {
            armed.isNotEmpty() && started == 0 -> {
                val firstTime = armed.first().scheduledTimeMinutes?.let { formatTime12h(it) } ?: "schedule time"
                if (armed.size >= 2) {
                    val secondTime = armed[1].scheduledTimeMinutes?.let { formatTime12h(it) }
                    if (secondTime != null) {
                        "Armed ${armed.size} timers starting $firstTime, then $secondTime$skippedNote"
                    } else {
                        "Armed ${armed.size} timers starting $firstTime$skippedNote"
                    }
                } else {
                    "Armed \"${armed.first().label}\" to auto-start at $firstTime$skippedNote"
                }
            }

            armed.isNotEmpty() && started > 0 -> {
                val nextTime = armed.first().scheduledTimeMinutes?.let { formatTime12h(it) } ?: "schedule time"
                "Started $started active & armed ${armed.size} upcoming (next $nextTime)$skippedNote"
            }

            started > 0 -> "Launched $started ${if (started == 1) "timer" else "timers"}$skippedNote"
            skipped > 0 -> "Skipped $skipped earlier schedule timers — tap ▶ on any timer to start manually"
            else -> "Selected schedule timers are already active or armed"
        }
    }

    fun toggleActiveTimerPause(runId: String) {
        val nowMillis = System.currentTimeMillis()
        _activeTimers.update { list ->
            val updated = list.map { run ->
                if (run.runId == runId && !run.finished) {
                    if (run.waitingForSchedule) {
                        if (run.slotKey.isNotBlank()) {
                            autoTriggeredSlotKeys.add(run.slotKey)
                            dismissedSlotKeys.remove(run.slotKey)
                        }
                        run.copy(
                            waitingForSchedule = false,
                            running = true,
                            targetEndEpochMillis = nowMillis + run.remainingSeconds.coerceAtLeast(1L) * 1000L
                        )
                    } else if (run.running) {
                        run.copy(running = false, targetEndEpochMillis = null)
                    } else {
                        run.copy(
                            running = true,
                            targetEndEpochMillis = nowMillis + run.remainingSeconds.coerceAtLeast(1L) * 1000L
                        )
                    }
                } else run
            }
            ScheduledMultiTimerPlanner.sortActiveRuns(updated)
        }
        syncOsTimerCompletionAlarms(nowMillis)
        ensureTickerRunning()
    }

    fun addMinuteToActiveTimer(runId: String) {
        val nowMillis = System.currentTimeMillis()
        _activeTimers.value.firstOrNull { it.runId == runId }?.let { target ->
            alarmScheduler.stopRingingForTimer(ScheduledMultiTimerPlanner.alertIdFor(target))
        }
        _activeTimers.update { list ->
            list.map { run ->
                if (run.runId == runId) {
                    val nextTotal = run.totalSeconds + 60L
                    val nextRemaining = run.remainingSeconds + 60L
                    val shouldRun = !run.waitingForSchedule
                    run.copy(
                        totalSeconds = nextTotal,
                        remainingSeconds = nextRemaining,
                        finished = false,
                        running = shouldRun,
                        targetEndEpochMillis = if (shouldRun) nowMillis + nextRemaining * 1000L else null
                    )
                } else run
            }
        }
        syncOsTimerCompletionAlarms(nowMillis)
        ensureTickerRunning()
    }

    fun resetActiveTimer(runId: String) {
        val nowMillis = System.currentTimeMillis()
        _activeTimers.value.firstOrNull { it.runId == runId }?.let { target ->
            alarmScheduler.stopRingingForTimer(ScheduledMultiTimerPlanner.alertIdFor(target))
        }
        _activeTimers.update { list ->
            val updated = list.map { run ->
                if (run.runId == runId) {
                    run.copy(
                        remainingSeconds = run.totalSeconds,
                        running = true,
                        waitingForSchedule = false,
                        finished = false,
                        targetEndEpochMillis = nowMillis + run.totalSeconds.coerceAtLeast(1L) * 1000L
                    )
                } else run
            }
            ScheduledMultiTimerPlanner.sortActiveRuns(updated)
        }
        syncOsTimerCompletionAlarms(nowMillis)
        ensureTickerRunning()
    }

    fun dismissActiveTimer(runId: String) {
        val target = _activeTimers.value.firstOrNull { it.runId == runId }
        if (target != null) {
            val alertId = ScheduledMultiTimerPlanner.alertIdFor(target)
            val startAlertId = ScheduledMultiTimerPlanner.startAlertIdFor(alertId)
            alarmScheduler.stopRingingForTimer(alertId)
            alarmScheduler.stopRingingForTimer(startAlertId)
            alarmScheduler.cancelTimerCompletion(alertId)
            alarmScheduler.cancelTimerCompletion(startAlertId)
            scheduledOsTimerEndpoints.remove(alertId)
            scheduledOsTimerEndpoints.remove(startAlertId)
            if (target.slotKey.isNotBlank()) {
                dismissedSlotKeys.add(target.slotKey)
            }
            if (target.scheduleId.isNotBlank()) {
                markSchedulesAutoCompletedToday(
                    scheduleIds = listOf(target.scheduleId),
                    respectManualUncheck = false
                )
            }
        }
        _activeTimers.update { list -> list.filterNot { it.runId == runId } }
        syncOsTimerCompletionAlarms()
    }

    private fun markSchedulesAutoCompletedToday(
        scheduleIds: Collection<String>,
        todayKey: String = todayDateKey(),
        respectManualUncheck: Boolean = false
    ) {
        if (scheduleIds.isEmpty()) return
        val idSet = scheduleIds.filter { it.isNotBlank() }.toSet()
        if (idSet.isEmpty()) return
        val targets = currentSchedules().filter { item ->
            if (item.id !in idSet) return@filter false
            if (item.isCompletedToday(todayKey)) return@filter false
            val key = ScheduledMultiTimerPlanner.slotKey(todayKey, item.id, item.timeMinutes)
            if (key in autoCompletedScheduleKeys) return@filter false
            if (respectManualUncheck && key in manuallyUncheckedScheduleKeys) return@filter false
            true
        }
        if (targets.isEmpty()) return

        targets.forEach { item ->
            val key = ScheduledMultiTimerPlanner.slotKey(todayKey, item.id, item.timeMinutes)
            autoCompletedScheduleKeys.add(key)
            if (!respectManualUncheck) {
                manuallyUncheckedScheduleKeys.remove(key)
            }
        }

        viewModelScope.launch {
            targets.forEach { item ->
                repository.updateScheduleItem(
                    scheduleId = item.id,
                    completedDate = todayKey
                ).onFailure { err ->
                    Log.w(VM_TAG, "Auto-tick schedule ${item.id} failed", err)
                }
            }
        }
    }

    private fun resetDailySlotKeysIfNeeded(todayKey: String) {
        if (todayKey != lastEvaluatedDateKey) {
            autoTriggeredSlotKeys.clear()
            dismissedSlotKeys.clear()
            autoCompletedScheduleKeys.clear()
            manuallyUncheckedScheduleKeys.clear()
            _autoStartMinStartSeconds.value = null
            lastEvaluatedDateKey = todayKey
        }
    }

    private fun syncOsTimerCompletionAlarms(nowEpochMillis: Long = System.currentTimeMillis()) {
        val today = todayDateKey(nowEpochMillis)
        val nowSeconds = ScheduledMultiTimerPlanner.currentSecondsOfDay(nowEpochMillis)
        val activeAutoTag = _autoStartTagId.value?.takeIf { it.isNotBlank() }
        val autoStartEnabled = activeAutoTag != null
        val isolatedTag = currentIsolatedTagId()
        val minStart = if (autoStartEnabled) _autoStartMinStartSeconds.value else null
        val customTags = currentCustomTags()
        val schedules = currentSchedules()
        val timeline = if (autoStartEnabled) {
            ScheduledMultiTimerPlanner.buildScheduledTimeline(
                timers = currentTimers(),
                schedules = schedules,
                includeUnlinkedSchedules = true,
                nowEpochMillis = nowEpochMillis,
                todayKey = today,
                tagFilter = activeAutoTag,
                customTags = customTags
            )
        } else {
            emptyList()
        }
        val planned = ScheduledMultiTimerPlanner.computeOsTimerAlarms(
            activeTimers = _activeTimers.value,
            timeline = timeline,
            autoStartEnabled = autoStartEnabled,
            dismissedSlotKeys = dismissedSlotKeys,
            nowSecondsOfDay = nowSeconds,
            nowEpochMillis = nowEpochMillis,
            todayKey = today,
            minStartSecondsOfDay = minStart,
            isolatedTagId = isolatedTag,
            customTags = customTags
        )
        val plannedMap = planned.associateBy { it.alertId }
        val activePomodoro = _pomodoroState.value
        val activePomodoroEnd = activePomodoro.targetEndEpochMillis
        val pomodoroAlertIds = if (activePomodoro.running && activePomodoroEnd != null && activePomodoroEnd > nowEpochMillis) {
            setOf("pomodoro_active")
        } else {
            emptySet()
        }

        // Cancel stale in-memory OS timer triggers that were paused, dismissed, or from other tags
        val staleIds = scheduledOsTimerEndpoints.keys.filter { it !in plannedMap && it !in pomodoroAlertIds }
        staleIds.forEach { staleId ->
            alarmScheduler.cancelTimerCompletion(staleId)
            scheduledOsTimerEndpoints.remove(staleId)
        }

        // Sweep persisted & schedule-ID OS timer alarms whenever active set or schedules change
        val knownScheduleIds = schedules.mapNotNull { it.id.takeIf(String::isNotBlank) }
        val sweepSignature = "${plannedMap.keys.sorted()}|${pomodoroAlertIds}|${knownScheduleIds.sorted()}|$isolatedTag"
        if (sweepSignature != lastStaleTimerSweepSignature) {
            alarmScheduler.cancelStaleTimerCompletions(
                activeTimerAlertIds = plannedMap.keys + pomodoroAlertIds,
                allKnownScheduleIds = knownScheduleIds
            )
            lastStaleTimerSweepSignature = sweepSignature
        }

        // Schedule or update changed OS timer start & completion triggers (tolerance 1500ms)
        planned.forEach { item ->
            val previousTrigger = scheduledOsTimerEndpoints[item.alertId]
            if (previousTrigger == null || kotlin.math.abs(previousTrigger - item.triggerAtMillis) > 1500L) {
                if (item.isStartAlert) {
                    alarmScheduler.scheduleTimerStart(
                        timerAlertId = item.alertId,
                        label = item.label,
                        scheduledTimeText = item.scheduledTimeText,
                        triggerAtMillis = item.triggerAtMillis,
                        tagId = item.tagId
                    )
                } else {
                    alarmScheduler.scheduleTimerCompletion(
                        timerRunId = item.alertId,
                        label = item.label,
                        triggerAtMillis = item.triggerAtMillis,
                        tagId = item.tagId
                    )
                }
                scheduledOsTimerEndpoints[item.alertId] = item.triggerAtMillis
            }
        }

        // Keep live Timer & Alarm status bar icons synced (respecting tag isolation)
        val activeTimersForSummary = if (isolatedTag != null) {
            _activeTimers.value.filter { run ->
                !ScheduledMultiTimerPlanner.isScheduledTimerRun(run) ||
                    (run.tagId.isNotBlank() && ScheduledMultiTimerPlanner.matchesTag(run.tagId, isolatedTag, customTags))
            }
        } else {
            _activeTimers.value
        }
        val timerSummary = ScheduledMultiTimerPlanner.summarizeTimerStatusNotification(
            activeTimers = activeTimersForSummary,
            timeline = timeline,
            autoStartEnabled = autoStartEnabled,
            nowSecondsOfDay = nowSeconds,
            nowEpochMillis = nowEpochMillis,
            minStartSecondsOfDay = minStart
        )
        alarmScheduler.updateActiveTimerStatusNotification(timerSummary)
        val visibleAlarms = currentAlarms().filter {
            ScheduledMultiTimerPlanner.isAlarmAllowedInSingleTagMode(it, isolatedTag, customTags)
        }
        alarmScheduler.updateActiveAlarmStatusNotification(visibleAlarms)
        alarmScheduler.updateHomeScreenWidget(
            schedules = schedules,
            activeTimers = activeTimersForSummary,
            customTags = customTags,
            nowEpochMillis = nowEpochMillis,
            pomodoroState = _pomodoroState.value
        )
    }

    fun refreshHomeScreenWidget() {
        val nowMillis = System.currentTimeMillis()
        val schedules = currentSchedules()
        val customTags = currentCustomTags()
        val isolatedTag = currentIsolatedTagId()
        val activeTimersForWidget = if (isolatedTag != null) {
            _activeTimers.value.filter { run ->
                !ScheduledMultiTimerPlanner.isScheduledTimerRun(run) ||
                    (run.tagId.isNotBlank() && ScheduledMultiTimerPlanner.matchesTag(run.tagId, isolatedTag, customTags))
            }
        } else {
            _activeTimers.value
        }
        alarmScheduler.updateHomeScreenWidget(
            schedules = schedules,
            activeTimers = activeTimersForWidget,
            customTags = customTags,
            nowEpochMillis = nowMillis,
            force = true,
            pomodoroState = _pomodoroState.value
        )
        postNotice("Home screen widget refreshed")
    }

    // --- POMODORO STUDY TIMER INTEGRATED WITH CLASSES ---

    private fun autoBindPomodoroIfIdle(schedules: List<ScheduleItem>) {
        val current = _pomodoroState.value
        if (current.isActivelyStarted) return
        val linkedStillExists = current.linkedScheduleId.isNotBlank() &&
            schedules.any { it.id == current.linkedScheduleId && it.enabled && !it.isExpired() }
        if (linkedStillExists) return

        val nowMin = ScheduledMultiTimerPlanner.currentSecondsOfDay() / 60L
        val recommended = PomodoroPlanner.pickRecommendedClass(
            schedules = schedules,
            selectedTagId = _selectedTimerTagId.value ?: currentIsolatedTagId(),
            customTags = currentCustomTags(),
            nowMinutesOfDay = nowMin,
            todayKey = todayDateKey()
        )
        val maxStudy = HealthLimitPreferences.loadMaxStudyMinutes(alarmScheduler.appContext)
        val stretchBreak = HealthLimitPreferences.loadStretchBreakMinutes(alarmScheduler.appContext)
        _pomodoroState.value = PomodoroPlanner.bindToClass(
            current = current,
            classItem = recommended,
            preset = current.preset,
            maxContinuousStudyMinutes = maxStudy,
            stretchBreakMinutes = stretchBreak,
            autoStart = false
        )
    }

    fun selectClassForPomodoro(item: ScheduleItem, autoStart: Boolean = false) {
        val nowMillis = System.currentTimeMillis()
        val maxStudy = HealthLimitPreferences.loadMaxStudyMinutes(alarmScheduler.appContext)
        val stretchBreak = HealthLimitPreferences.loadStretchBreakMinutes(alarmScheduler.appContext)
        alarmScheduler.stopRingingForTimer("pomodoro_active")
        _pomodoroState.value = PomodoroPlanner.bindToClass(
            current = _pomodoroState.value,
            classItem = item,
            preset = _pomodoroState.value.preset,
            maxContinuousStudyMinutes = maxStudy,
            stretchBreakMinutes = stretchBreak,
            autoStart = autoStart,
            nowEpochMillis = nowMillis
        )
        syncPomodoroOsAlarmAndWidget(nowMillis)
        ensureTickerRunning()
        postNotice(
            if (autoStart) "Started Pomodoro for ${item.title} (${_pomodoroState.value.focusMinutes}m focus)"
            else "Linked Pomodoro to ${item.title}"
        )
    }

    fun selectPomodoroPreset(preset: PomodoroPreset) {
        val current = _pomodoroState.value
        val linkedClass = currentSchedules().firstOrNull { it.id == current.linkedScheduleId }
        val maxStudy = HealthLimitPreferences.loadMaxStudyMinutes(alarmScheduler.appContext)
        val stretchBreak = HealthLimitPreferences.loadStretchBreakMinutes(alarmScheduler.appContext)
        alarmScheduler.stopRingingForTimer("pomodoro_active")
        _pomodoroState.value = PomodoroPlanner.applyPreset(
            current = current,
            preset = preset,
            classItem = linkedClass,
            maxContinuousStudyMinutes = maxStudy,
            stretchBreakMinutes = stretchBreak
        )
        syncPomodoroOsAlarmAndWidget()
        postNotice("Pomodoro preset: ${preset.label} (${_pomodoroState.value.focusMinutes}m / ${_pomodoroState.value.shortBreakMinutes}m break)")
    }

    fun togglePomodoroStartPause() {
        val nowMillis = System.currentTimeMillis()
        alarmScheduler.stopRingingForTimer("pomodoro_active")
        val next = PomodoroPlanner.toggleStartPause(_pomodoroState.value, nowMillis)
        _pomodoroState.value = next
        syncPomodoroOsAlarmAndWidget(nowMillis)
        ensureTickerRunning()
    }

    fun resetPomodoroPhase() {
        alarmScheduler.stopRingingForTimer("pomodoro_active")
        _pomodoroState.value = PomodoroPlanner.resetPhase(_pomodoroState.value)
        syncPomodoroOsAlarmAndWidget()
    }

    fun skipPomodoroPhase() {
        val current = _pomodoroState.value
        alarmScheduler.stopRingingForTimer("pomodoro_active")
        val next = PomodoroPlanner.advancePhase(
            current = current,
            countFocusCompletion = false,
            autoStartNext = false
        )
        _pomodoroState.value = next
        syncPomodoroOsAlarmAndWidget()
        postNotice("Switched Pomodoro to ${next.phase.label}")
    }

    fun addMinutesToPomodoro(extraMinutes: Int = 5) {
        val nowMillis = System.currentTimeMillis()
        _pomodoroState.value = PomodoroPlanner.addMinutes(_pomodoroState.value, extraMinutes, nowMillis)
        syncPomodoroOsAlarmAndWidget(nowMillis)
    }

    fun markPomodoroClassDone() {
        val current = _pomodoroState.value
        val scheduleId = current.linkedScheduleId
        if (scheduleId.isBlank()) return
        val item = currentSchedules().firstOrNull { it.id == scheduleId } ?: return
        val today = todayDateKey()
        if (!item.isCompletedToday(today)) {
            toggleScheduleCompletedToday(item)
        }
        val nextRecommended = PomodoroPlanner.pickRecommendedClass(
            schedules = currentSchedules().filterNot { it.id == scheduleId },
            selectedTagId = item.tagId,
            customTags = currentCustomTags(),
            nowMinutesOfDay = ScheduledMultiTimerPlanner.currentSecondsOfDay() / 60L,
            todayKey = today
        )
        val maxStudy = HealthLimitPreferences.loadMaxStudyMinutes(alarmScheduler.appContext)
        val stretchBreak = HealthLimitPreferences.loadStretchBreakMinutes(alarmScheduler.appContext)
        alarmScheduler.stopRingingForTimer("pomodoro_active")
        _pomodoroState.value = PomodoroPlanner.bindToClass(
            current = current.copy(running = false, targetEndEpochMillis = null),
            classItem = nextRecommended,
            preset = current.preset,
            maxContinuousStudyMinutes = maxStudy,
            stretchBreakMinutes = stretchBreak,
            autoStart = false
        )
        syncPomodoroOsAlarmAndWidget()
        postNotice("Marked \"${item.title}\" done for today!")
    }

    private fun syncPomodoroOsAlarmAndWidget(nowMillis: Long = System.currentTimeMillis()) {
        val pom = _pomodoroState.value
        val targetEnd = pom.targetEndEpochMillis
        val alertId = if (pom.phase == PomodoroPhase.FOCUS) "pomodoro_active" else "stretch_pomodoro_active"
        if (pom.running && targetEnd != null && targetEnd > nowMillis) {
            val label = pom.linkedScheduleTitle.ifBlank { pom.phase.label }
            alarmScheduler.scheduleTimerCompletion(
                timerRunId = alertId,
                label = "Pomodoro: $label (${pom.phase.label})",
                triggerAtMillis = targetEnd,
                tagId = pom.linkedTagId
            )
            scheduledOsTimerEndpoints[alertId] = targetEnd
        } else {
            alarmScheduler.cancelTimerCompletion("pomodoro_active")
            alarmScheduler.cancelTimerCompletion("stretch_pomodoro_active")
            scheduledOsTimerEndpoints.remove("pomodoro_active")
            scheduledOsTimerEndpoints.remove("stretch_pomodoro_active")
        }

        val schedules = currentSchedules()
        val customTags = currentCustomTags()
        val isolatedTag = currentIsolatedTagId()
        val activeTimersForWidget = if (isolatedTag != null) {
            _activeTimers.value.filter { run ->
                !ScheduledMultiTimerPlanner.isScheduledTimerRun(run) ||
                    (run.tagId.isNotBlank() && ScheduledMultiTimerPlanner.matchesTag(run.tagId, isolatedTag, customTags))
            }
        } else {
            _activeTimers.value
        }
        alarmScheduler.updateHomeScreenWidget(
            schedules = schedules,
            activeTimers = activeTimersForWidget,
            customTags = customTags,
            nowEpochMillis = nowMillis,
            pomodoroState = pom
        )
    }

    private fun syncScheduledTimersWithClock(
        nowEpochMillis: Long = System.currentTimeMillis()
    ) {
        val schedules = currentSchedules()
        val timers = currentTimers()
        val customTags = currentCustomTags()
        val isolatedTag = currentIsolatedTagId()

        // Enforce isolation: strip & silence any other-tag scheduled timer that might exist
        if (isolatedTag != null) {
            val (kept, removed) = ScheduledMultiTimerPlanner.stripOtherTagsScheduledRuns(
                activeTimers = _activeTimers.value,
                keepTagId = isolatedTag,
                customTags = customTags
            )
            if (removed.isNotEmpty()) {
                stopAndCancelTimerRuns(removed)
                _activeTimers.value = kept
            }
        }

        if (schedules.isEmpty() && _activeTimers.value.none { it.waitingForSchedule }) {
            syncOsTimerCompletionAlarms(nowEpochMillis)
            return
        }

        val today = todayDateKey(nowEpochMillis)
        resetDailySlotKeysIfNeeded(today)
        val nowSeconds = ScheduledMultiTimerPlanner.currentSecondsOfDay(nowEpochMillis)
        _clockSecondsOfDay.value = nowSeconds

        val activeAutoTag = _autoStartTagId.value?.takeIf { it.isNotBlank() }
        val autoStartEnabled = activeAutoTag != null
        val minStart = if (autoStartEnabled) _autoStartMinStartSeconds.value else null

        // Strictly build the auto-start timeline ONLY for the single enabled auto-start tag (never other tags)
        val timeline = if (autoStartEnabled) {
            ScheduledMultiTimerPlanner.buildScheduledTimeline(
                timers = timers,
                schedules = schedules,
                includeUnlinkedSchedules = true,
                nowEpochMillis = nowEpochMillis,
                todayKey = today,
                tagFilter = activeAutoTag,
                customTags = customTags
            )
        } else {
            emptyList()
        }

        val plan = ScheduledMultiTimerPlanner.evaluateAutoTriggers(
            timeline = timeline,
            activeTimers = _activeTimers.value,
            triggeredSlotKeys = autoTriggeredSlotKeys,
            dismissedSlotKeys = dismissedSlotKeys,
            autoStartUnqueuedEntries = autoStartEnabled,
            nowSecondsOfDay = nowSeconds,
            nowEpochMillis = nowEpochMillis,
            todayKey = today,
            minStartSecondsOfDay = minStart,
            isolatedTagId = isolatedTag,
            customTags = customTags
        )

        if (plan.newlyTriggeredSlotKeys.isNotEmpty()) {
            autoTriggeredSlotKeys.addAll(plan.newlyTriggeredSlotKeys)
        }
        if (plan.updatedActiveTimers != _activeTimers.value) {
            _activeTimers.value = plan.updatedActiveTimers
        }

        // Automatically tick circle icons for schedules whose daily time window has passed
        val elapsedToTick = ScheduledMultiTimerPlanner.findElapsedSchedulesToAutoTick(
            schedules = schedules,
            activeTimers = _activeTimers.value,
            nowSecondsOfDay = nowSeconds,
            nowEpochMillis = nowEpochMillis,
            todayKey = today,
            alreadyAutoCompletedKeys = autoCompletedScheduleKeys,
            manuallyUncheckedKeys = manuallyUncheckedScheduleKeys
        )
        if (elapsedToTick.isNotEmpty()) {
            markSchedulesAutoCompletedToday(
                scheduleIds = elapsedToTick.map { it.id },
                todayKey = today,
                respectManualUncheck = true
            )
        }

        syncOsTimerCompletionAlarms(nowEpochMillis)
        if (plan.newlyStartedRuns.isNotEmpty()) {
            val primary = plan.newlyStartedRuns.first()
            val startSec = primary.scheduledTimeMinutes?.coerceIn(0L, 1439L)?.times(60L)
            val withinStartGrace = startSec == null ||
                (nowSeconds - startSec) in 0L..ScheduledMultiTimerPlanner.AUTO_START_GRACE_SECONDS
            if (withinStartGrace) {
                val baseAlertId = ScheduledMultiTimerPlanner.alertIdFor(primary)
                val startAlertId = ScheduledMultiTimerPlanner.startAlertIdFor(baseAlertId)
                val timeText = primary.scheduledTimeMinutes?.let { formatTime12h(it) }.orEmpty()
                scheduledOsTimerEndpoints.remove(startAlertId)
                alarmScheduler.notifyTimerStarted(
                    timerAlertId = startAlertId,
                    label = primary.label,
                    scheduledTimeText = timeText
                )
            }
            val summary = if (plan.newlyStartedRuns.size == 1) {
                val timeLabel = primary.scheduledTimeMinutes?.let { " (${formatTime12h(it)})" }.orEmpty()
                "Auto-started scheduled timer: ${primary.label}$timeLabel"
            } else {
                val firstTime = primary.scheduledTimeMinutes?.let { formatTime12h(it) }
                "Auto-started ${plan.newlyStartedRuns.size} scheduled timers${firstTime?.let { " from $it" }.orEmpty()}"
            }
            postNotice(summary)
        }
    }

    private fun ensureTickerRunning() {
        if (timerTickerJob?.isActive == true) return
        timerTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val nowMillis = System.currentTimeMillis()
                _clockSecondsOfDay.value = ScheduledMultiTimerPlanner.currentSecondsOfDay(nowMillis)

                val current = _activeTimers.value
                if (current.any { it.running && !it.finished && !it.waitingForSchedule }) {
                    val (ticked, justFinished) = ScheduledMultiTimerPlanner.tickRunningTimers(current, nowMillis)
                    _activeTimers.value = ScheduledMultiTimerPlanner.sortActiveRuns(ticked)
                    val finishedScheduleIds = justFinished.mapNotNull { it.scheduleId.takeIf(String::isNotBlank) }
                    if (finishedScheduleIds.isNotEmpty()) {
                        markSchedulesAutoCompletedToday(
                            scheduleIds = finishedScheduleIds,
                            todayKey = todayDateKey(nowMillis),
                            respectManualUncheck = false
                        )
                    }
                    val isolatedTag = currentIsolatedTagId()
                    val customTags = currentCustomTags()
                    justFinished.forEach { done ->
                        val alertId = ScheduledMultiTimerPlanner.alertIdFor(done)
                        scheduledOsTimerEndpoints.remove(alertId)
                        val isScheduledRun = ScheduledMultiTimerPlanner.isScheduledTimerRun(done)
                        val suppressedByIsolation = isolatedTag != null &&
                            isScheduledRun &&
                            !(done.tagId.isNotBlank() && ScheduledMultiTimerPlanner.matchesTag(done.tagId, isolatedTag, customTags))
                        if (!suppressedByIsolation) {
                            alarmScheduler.notifyTimerCompleted(alertId, done.label)
                            if (isScheduledRun) {
                                _timerCompletionCelebration.value = TimerCompletionCelebration(
                                    id = nowMillis + done.runId.hashCode(),
                                    label = done.label
                                )
                            }
                            postNotice("Timer completed: ${done.label} — ticked off & ringing now!")
                        }
                    }
                }

                val pomCurrent = _pomodoroState.value
                if (pomCurrent.running) {
                    val (nextPom, finishedPhase) = PomodoroPlanner.tick(pomCurrent, nowMillis)
                    _pomodoroState.value = nextPom
                    if (finishedPhase != null) {
                        val today = todayDateKey(nowMillis)
                        persistPomodoroStats(nextPom, today)
                        val title = nextPom.linkedScheduleTitle.ifBlank { "Study Session" }
                        if (finishedPhase == PomodoroPhase.FOCUS) {
                            scheduledOsTimerEndpoints.remove("pomodoro_active")
                            alarmScheduler.notifyTimerCompleted(
                                timerId = "pomodoro_focus_$nowMillis",
                                label = "$title • Focus Complete (${nextPom.shortBreakMinutes}m Stretch Break)"
                            )
                            _timerCompletionCelebration.value = TimerCompletionCelebration(
                                id = nowMillis + title.hashCode(),
                                label = "$title Focus"
                            )
                            postNotice("Focus done for $title — take a ${nextPom.shortBreakMinutes}m stretch break!")
                        } else {
                            scheduledOsTimerEndpoints.remove("stretch_pomodoro_active")
                            alarmScheduler.notifyTimerCompleted(
                                timerId = "stretch_pomodoro_$nowMillis",
                                label = "$title • Stretch Break Finished"
                            )
                            postNotice("Stretch break complete — tap Start when ready for cycle ${nextPom.cycleIndex}!")
                        }
                        syncPomodoroOsAlarmAndWidget(nowMillis)
                    }
                }

                syncScheduledTimersWithClock(nowMillis)
            }
        }
    }

    // --- SETTINGS & NAMED SECTION COLORS ---

    fun updateSectionColorByName(section: SectionKey, colorNameInput: String) {
        val trimmed = colorNameInput.trim()
        if (trimmed.isEmpty()) return
        val resolved = NamedColorPalette.resolve(trimmed)
        val currentPrefs = preferencesState.value
        val previousColor = currentPrefs.colorNameFor(section)
        val fieldName = when (section) {
            SectionKey.COLLEGE -> "collegeColorName"
            SectionKey.VACATION -> "vacationColorName"
            SectionKey.ADD_ITEM -> "addItemColorName"
            SectionKey.ALARMS -> "alarmsColorName"
            SectionKey.TIMERS -> "timersColorName"
            SectionKey.AI -> "aiColorName"
            SectionKey.TAGS -> "tagsColorName"
            SectionKey.SETTINGS -> "settingsColorName"
        }
        val beforePrefs = when (section) {
            SectionKey.COLLEGE -> PreferencesSnapshotRecord(collegeColorName = previousColor)
            SectionKey.VACATION -> PreferencesSnapshotRecord(vacationColorName = previousColor)
            SectionKey.ADD_ITEM -> PreferencesSnapshotRecord(addItemColorName = previousColor)
            SectionKey.ALARMS -> PreferencesSnapshotRecord(alarmsColorName = previousColor)
            SectionKey.TIMERS -> PreferencesSnapshotRecord(timersColorName = previousColor)
            SectionKey.AI -> PreferencesSnapshotRecord(aiColorName = previousColor)
            SectionKey.TAGS -> PreferencesSnapshotRecord(tagsColorName = previousColor)
            SectionKey.SETTINGS -> PreferencesSnapshotRecord(settingsColorName = previousColor)
        }
        val afterPrefs = when (section) {
            SectionKey.COLLEGE -> PreferencesSnapshotRecord(collegeColorName = resolved.canonicalName)
            SectionKey.VACATION -> PreferencesSnapshotRecord(vacationColorName = resolved.canonicalName)
            SectionKey.ADD_ITEM -> PreferencesSnapshotRecord(addItemColorName = resolved.canonicalName)
            SectionKey.ALARMS -> PreferencesSnapshotRecord(alarmsColorName = resolved.canonicalName)
            SectionKey.TIMERS -> PreferencesSnapshotRecord(timersColorName = resolved.canonicalName)
            SectionKey.AI -> PreferencesSnapshotRecord(aiColorName = resolved.canonicalName)
            SectionKey.TAGS -> PreferencesSnapshotRecord(tagsColorName = resolved.canonicalName)
            SectionKey.SETTINGS -> PreferencesSnapshotRecord(settingsColorName = resolved.canonicalName)
        }
        viewModelScope.launch {
            repository.updatePreferencesFields(mapOf(fieldName to resolved.canonicalName))
                .onSuccess {
                    if (previousColor != resolved.canonicalName) {
                        recordGlobalUndo(
                            GlobalUndoEntry(
                                domain = UndoDomain.THEME,
                                title = "Color ${section.label}: ${resolved.canonicalName}",
                                detail = "$previousColor -> ${resolved.canonicalName}",
                                beforePrefs = beforePrefs,
                                afterPrefs = afterPrefs
                            )
                        )
                    }
                    val matchHint = if (resolved.exactMatch) "" else " (closest match)"
                    postNotice("${section.label} color set to ${resolved.canonicalName}$matchHint")
                }
                .onFailure { postNotice("Failed to save color") }
        }
    }

    fun resetAllSectionColors() {
        val currentPrefs = preferencesState.value
        val defaults = AppPreferences()
        val beforePrefs = PreferencesSnapshotRecord(
            collegeColorName = currentPrefs.collegeColorName,
            vacationColorName = currentPrefs.vacationColorName,
            addItemColorName = currentPrefs.addItemColorName,
            alarmsColorName = currentPrefs.alarmsColorName,
            timersColorName = currentPrefs.timersColorName,
            aiColorName = currentPrefs.aiColorName,
            tagsColorName = currentPrefs.tagsColorName,
            settingsColorName = currentPrefs.settingsColorName
        )
        val afterPrefs = PreferencesSnapshotRecord(
            collegeColorName = defaults.collegeColorName,
            vacationColorName = defaults.vacationColorName,
            addItemColorName = defaults.addItemColorName,
            alarmsColorName = defaults.alarmsColorName,
            timersColorName = defaults.timersColorName,
            aiColorName = defaults.aiColorName,
            tagsColorName = defaults.tagsColorName,
            settingsColorName = defaults.settingsColorName
        )
        viewModelScope.launch {
            repository.updatePreferencesFields(afterPrefs.toPreferenceFieldsMap())
                .onSuccess {
                    recordGlobalUndo(
                        GlobalUndoEntry(
                            domain = UndoDomain.THEME,
                            title = "Reset All Section Colors",
                            detail = "Restored 8 default section accents",
                            beforePrefs = beforePrefs,
                            afterPrefs = afterPrefs
                        )
                    )
                    postNotice("Reset all section colors to defaults")
                }
        }
    }

    fun updateAutomationSettings(
        autoAlarmEnabled: Boolean? = null,
        autoAlarmLeadMinutes: Long? = null,
        autoTimerEnabled: Boolean? = null,
        earlyAlertEnabled: Boolean? = null,
        autoSyncEnabled: Boolean? = null,
        darkTheme: Boolean? = null
    ) {
        val currentPrefs = preferencesState.value
        val updates = mutableMapOf<String, Any>()
        val normalizedLead = autoAlarmLeadMinutes?.coerceIn(0L, 120L)
        autoAlarmEnabled?.let { updates["autoAlarmEnabled"] = it }
        normalizedLead?.let { updates["autoAlarmLeadMinutes"] = it }
        autoTimerEnabled?.let { updates["autoTimerEnabled"] = it }
        earlyAlertEnabled?.let { updates["earlyAlertEnabled"] = it }
        autoSyncEnabled?.let { updates["autoSyncEnabled"] = it }
        darkTheme?.let { updates["darkTheme"] = it }
        if (updates.isEmpty()) return

        val beforePrefs = PreferencesSnapshotRecord(
            autoAlarmEnabled = autoAlarmEnabled?.let { currentPrefs.autoAlarmEnabled },
            autoAlarmLeadMinutes = normalizedLead?.let { currentPrefs.autoAlarmLeadMinutes },
            autoTimerEnabled = autoTimerEnabled?.let { currentPrefs.autoTimerEnabled },
            earlyAlertEnabled = earlyAlertEnabled?.let { currentPrefs.earlyAlertEnabled },
            autoSyncEnabled = autoSyncEnabled?.let { currentPrefs.autoSyncEnabled },
            darkTheme = darkTheme?.let { currentPrefs.darkTheme }
        )
        val afterPrefs = PreferencesSnapshotRecord(
            autoAlarmEnabled = autoAlarmEnabled,
            autoAlarmLeadMinutes = normalizedLead,
            autoTimerEnabled = autoTimerEnabled,
            earlyAlertEnabled = earlyAlertEnabled,
            autoSyncEnabled = autoSyncEnabled,
            darkTheme = darkTheme
        )
        val changedDomain = if (darkTheme != null && updates.size == 1) UndoDomain.THEME else UndoDomain.SETTINGS
        val summaryTitle = when {
            darkTheme != null && updates.size == 1 -> if (darkTheme) "Switched to Dark Theme" else "Switched to Light Theme"
            normalizedLead != null && updates.size == 1 -> "Alarm Lead Time: ${normalizedLead}m"
            autoAlarmEnabled != null -> if (autoAlarmEnabled) "Enabled Auto-Alarms" else "Paused Auto-Alarms"
            autoTimerEnabled != null -> if (autoTimerEnabled) "Enabled Auto-Timers" else "Paused Auto-Timers"
            earlyAlertEnabled != null -> if (earlyAlertEnabled) "Enabled Gentle Early Alerts" else "Paused Gentle Early Alerts"
            autoSyncEnabled != null -> if (autoSyncEnabled) "Enabled Cloud Auto-Sync" else "Paused Cloud Auto-Sync"
            else -> "Updated Automation Preferences"
        }

        viewModelScope.launch {
            repository.updatePreferencesFields(updates)
                .onSuccess {
                    if (beforePrefs != afterPrefs) {
                        recordGlobalUndo(
                            GlobalUndoEntry(
                                domain = changedDomain,
                                title = summaryTitle,
                                detail = "${updates.size} preference(s) updated",
                                beforePrefs = beforePrefs,
                                afterPrefs = afterPrefs
                            )
                        )
                    }
                    if (autoSyncEnabled == true && isCloudMode) {
                        performCloudSync(reason = "Auto-sync enabled", showSnackbar = true)
                    } else if (autoSyncEnabled == false && isCloudMode) {
                        _lastSyncStatus.value = "Auto-sync paused (tap Sync Now to back up manually)"
                        postNotice("Google Cloud auto-sync paused")
                    }
                }
                .onFailure { postNotice("Failed to save preference") }
        }
    }

    fun syncCloudBackupNow() {
        if (!isCloudMode) {
            postNotice("Saved locally on this device — sign in with Google to enable cloud sync")
            return
        }
        viewModelScope.launch {
            performCloudSync(reason = "Backed up & synced", showSnackbar = true)
        }
    }

    // --- AI PROVIDER CONFIGURATION & EXTERNAL AI BRIDGE ---

    fun saveAiProviderConfig(config: AiProviderConfig) {
        aiProviderStore.saveConfig(config)
        _aiError.value = null
        _aiConnectionTestStatus.value = null
        postNotice("AI switched to ${config.activeDisplaySummary()}")
    }

    fun testAiProviderConnection(config: AiProviderConfig) {
        if (_isTestingAiConnection.value) return
        viewModelScope.launch {
            _isTestingAiConnection.value = true
            _aiConnectionTestStatus.value = null
            try {
                aiService.testConnection(config)
                    .onSuccess { msg ->
                        _aiConnectionTestStatus.value = true to msg
                    }
                    .onFailure { err ->
                        _aiConnectionTestStatus.value = false to (err.localizedMessage ?: "Connection test failed.")
                    }
            } finally {
                _isTestingAiConnection.value = false
            }
        }
    }

    fun clearAiConnectionTest() {
        _aiConnectionTestStatus.value = null
    }

    fun buildExternalAiBridgePrompt(userRequest: String): String {
        return aiService.buildExternalAiBridgePrompt(
            userRequest = userRequest,
            schedules = currentSchedules(),
            customTags = currentCustomTags(),
            alarms = currentAlarms(),
            timers = currentTimers(),
            preferences = preferencesState.value
        )
    }

    fun applyExternalAiJson(rawInput: String, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _aiLoading.value = true
            _aiError.value = null
            try {
                val parsedRes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    aiService.parseExternalAiResponse(rawInput)
                }
                val parsed = parsedRes.getOrElse { err ->
                    val msg = err.localizedMessage ?: "Could not parse AI JSON response."
                    onDone(false, msg)
                    return@launch
                }
                if (parsed.actions.isEmpty()) {
                    val hint = if (parsed.reply.isNotBlank() && parsed.reply != "Done! Your request has been processed.") {
                        "AI replied \"${parsed.reply.take(80)}\" with no actions. Ask your AI to include an \"actions\" array with ADD_SCHEDULE / CREATE_TAG items."
                    } else {
                        "No executable actions found in the pasted JSON. Make sure your AI returned an \"actions\" array with ADD_SCHEDULE / UPDATE_SCHEDULE / CREATE_TAG items."
                    }
                    onDone(false, hint)
                    return@launch
                }

                val report = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    executeAiActions(parsed.actions)
                }
                report.undoEntry?.let { recordGlobalUndo(it) }
                if (report.scheduleChangeBefore.isNotEmpty() || report.scheduleChangeAfter.isNotEmpty()) {
                    val histType = when {
                        report.scheduleChangeBefore.isEmpty() -> ScheduleChangeType.ADDED
                        report.scheduleChangeAfter.isEmpty() -> ScheduleChangeType.DELETED
                        else -> ScheduleChangeType.EDITED
                    }
                    recordScheduleHistory(
                        changeType = histType,
                        summary = "External AI: ${report.appliedNotes.take(2).joinToString(", ").ifBlank { "Updated schedule" }}",
                        affectedTagId = report.primaryScheduleTagId ?: BuiltInTags.COLLEGE,
                        beforeSnapshots = report.scheduleChangeBefore,
                        afterSnapshots = report.scheduleChangeAfter
                    )
                }
                val summary = report.appliedNotes.joinToString(" • ")

                if (report.focusTagId != null) {
                    _pendingFocusTagId.value = report.focusTagId
                }
                if (report.appliedNotes.isEmpty()) {
                    val errDetail = report.failedNotes.firstOrNull()
                        ?: "Parsed ${parsed.actions.size} action(s), but none could be saved. Check titles and tag names."
                    postNotice(errDetail)
                    onDone(false, errDetail)
                    return@launch
                }
                val message = buildString {
                    append("Applied ${report.appliedNotes.size} change(s)")
                    if (!report.focusTagName.isNullOrBlank()) append(" in ${report.focusTagName}")
                    if (report.failedNotes.isNotEmpty()) {
                        append(" (${report.failedNotes.size} skipped: ${report.failedNotes.first()})")
                    }
                }
                postNotice(message)
                onDone(true, message)

                // Best-effort chat history logging in background so the sheet closes instantaneously
                viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        var sessionId = _activeSessionId.value
                        var currentCount = activeMessagesState.value.size.toLong()
                        if (sessionId.isNullOrBlank()) {
                            val createRes = repository.createAiSession(
                                title = "External AI Customizer",
                                firstPreview = parsed.reply.take(80)
                            )
                            sessionId = createRes.getOrNull()
                            if (!sessionId.isNullOrBlank()) {
                                _activeSessionId.value = sessionId
                                currentCount = 0L
                            }
                        }
                        if (!sessionId.isNullOrBlank()) {
                            repository.appendAiMessage(
                                sessionId = sessionId,
                                role = "model",
                                text = parsed.reply,
                                appliedActions = summary,
                                newMessageCount = currentCount + 1L
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Failed to apply External AI changes."
                onDone(false, msg)
            } finally {
                _aiLoading.value = false
            }
        }
    }

    // --- AI CUSTOMIZER & CHAT HISTORY ---

    fun startNewAiChat() {
        _activeSessionId.value = null
        _aiError.value = null
        _lastFailedAiPrompt.value = null
    }

    fun selectAiSession(sessionId: String) {
        _activeSessionId.value = sessionId
        _aiError.value = null
        _lastFailedAiPrompt.value = null
    }

    fun deleteAiSession(sessionId: String) {
        viewModelScope.launch {
            if (_activeSessionId.value == sessionId) {
                _activeSessionId.value = null
                _lastFailedAiPrompt.value = null
            }
            repository.deleteAiSession(sessionId)
                .onSuccess { postNotice("Deleted chat from history") }
        }
    }

    fun retryLastAiPrompt() {
        val pending = _lastFailedAiPrompt.value ?: return
        if (_aiLoading.value) return
        val (sessionId, promptText) = pending
        viewModelScope.launch {
            _aiLoading.value = true
            _aiError.value = null
            try {
                val currentCount = activeMessagesState.value.size.toLong().coerceAtLeast(1L)
                runAiCustomizationRequest(
                    sessionId = sessionId,
                    promptText = promptText,
                    currentMessageCount = currentCount
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Unexpected error retrying AI prompt", e)
                _aiError.value = e.localizedMessage ?: "AI request failed."
            } finally {
                _aiLoading.value = false
            }
        }
    }

    fun sendAiPrompt(promptText: String) {
        val trimmed = promptText.trim()
        if (trimmed.isEmpty() || _aiLoading.value) return

        viewModelScope.launch {
            _aiLoading.value = true
            _aiError.value = null
            _lastFailedAiPrompt.value = null
            try {
                // Ensure session exists before writing messages (satisfies Firestore Parent Gate)
                var sessionId = _activeSessionId.value
                var currentCount = activeMessagesState.value.size.toLong()
                if (sessionId.isNullOrBlank()) {
                    val title = trimmed.take(48).ifEmpty { "AI Customization" }
                    val createRes = repository.createAiSession(title, trimmed)
                    sessionId = createRes.getOrElse { err ->
                        _aiError.value = err.localizedMessage ?: "Could not start AI chat session."
                        return@launch
                    }
                    _activeSessionId.value = sessionId
                    currentCount = 0L
                }

                // Persist user message immediately
                currentCount += 1L
                repository.appendAiMessage(
                    sessionId = sessionId,
                    role = "user",
                    text = trimmed,
                    appliedActions = "",
                    newMessageCount = currentCount
                )

                runAiCustomizationRequest(
                    sessionId = sessionId,
                    promptText = trimmed,
                    currentMessageCount = currentCount
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Unexpected error sending AI prompt", e)
                _aiError.value = e.localizedMessage ?: "AI request failed."
            } finally {
                _aiLoading.value = false
            }
        }
    }

    private suspend fun runAiCustomizationRequest(
        sessionId: String,
        promptText: String,
        currentMessageCount: Long
    ) {
        val aiResult = aiService.sendCustomizationPrompt(
            userPrompt = promptText,
            recentHistory = activeMessagesState.value,
            schedules = currentSchedules(),
            customTags = currentCustomTags(),
            alarms = currentAlarms(),
            timers = currentTimers(),
            preferences = preferencesState.value
        )

        aiResult.onSuccess { parsed ->
            _lastFailedAiPrompt.value = null
            val report = executeAiActions(parsed.actions)
            report.undoEntry?.let { recordGlobalUndo(it) }
            if (report.scheduleChangeBefore.isNotEmpty() || report.scheduleChangeAfter.isNotEmpty()) {
                val histType = when {
                    report.scheduleChangeBefore.isEmpty() -> ScheduleChangeType.ADDED
                    report.scheduleChangeAfter.isEmpty() -> ScheduleChangeType.DELETED
                    else -> ScheduleChangeType.EDITED
                }
                recordScheduleHistory(
                    changeType = histType,
                    summary = "AI (${parsed.providerUsed}): ${report.appliedNotes.take(2).joinToString(", ").ifBlank { "Updated schedule" }}",
                    affectedTagId = report.primaryScheduleTagId ?: BuiltInTags.COLLEGE,
                    beforeSnapshots = report.scheduleChangeBefore,
                    afterSnapshots = report.scheduleChangeAfter
                )
            }
            val summary = report.appliedNotes.joinToString(" • ")
            repository.appendAiMessage(
                sessionId = sessionId,
                role = "model",
                text = parsed.reply,
                appliedActions = summary,
                newMessageCount = currentMessageCount + 1L
            )
            if (report.focusTagId != null) {
                _pendingFocusTagId.value = report.focusTagId
            }
            if (report.appliedNotes.isNotEmpty()) {
                val tagSuffix = report.focusTagName?.let { " ($it)" }.orEmpty()
                postNotice("${parsed.providerUsed} applied ${report.appliedNotes.size} app change(s)$tagSuffix")
            } else if (report.failedNotes.isNotEmpty()) {
                _aiError.value = report.failedNotes.first()
            }
        }.onFailure { err ->
            _lastFailedAiPrompt.value = sessionId to promptText
            _aiError.value = err.localizedMessage ?: "AI request failed."
        }
    }

    private suspend fun executeAiActions(actions: List<AiActionInstruction>): AiExecutionReport {
        return AiActionExecutor.execute(
            actions = actions,
            repository = repository,
            initialSchedules = currentSchedules(),
            initialTags = currentCustomTags(),
            initialAlarms = currentAlarms(),
            initialTimers = currentTimers(),
            preferences = preferencesState.value,
            onScheduleAlarm = alarmScheduler::scheduleAlarm,
            onCancelAlarm = alarmScheduler::cancelAlarm
        )
    }

    // --- PORTABLE LOCAL IMPORT (JSON / CSV) ---

    fun importScheduleBundle(
        bundle: ImportedScheduleBundle,
        replaceExistingSchedules: Boolean,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val existingTags = currentCustomTags().toMutableList()
                val sourceIdToActualId = mutableMapOf<String, String>()
                var createdTagsCount = 0

                // 1. Ensure custom tags from JSON exist
                for (spec in bundle.customTags) {
                    val existing = existingTags.firstOrNull {
                        it.name.equals(spec.name, ignoreCase = true) ||
                            (spec.sourceId.isNotBlank() && it.id == spec.sourceId)
                    }
                    if (existing != null) {
                        if (spec.sourceId.isNotBlank()) sourceIdToActualId[spec.sourceId] = existing.id
                    } else {
                        val nextOrder = (existingTags.maxOfOrNull { it.sortOrder } ?: 2L) + 1L
                        val resolved = NamedColorPalette.resolve(spec.colorName)
                        repository.addCustomTag(
                            name = spec.name,
                            colorName = resolved.canonicalName,
                            permanent = spec.permanent,
                            durationHours = spec.durationHours,
                            sortOrder = nextOrder
                        ).onSuccess { newId ->
                            createdTagsCount++
                            if (spec.sourceId.isNotBlank()) sourceIdToActualId[spec.sourceId] = newId
                            existingTags.add(
                                CustomTag(
                                    id = newId,
                                    name = spec.name,
                                    colorName = resolved.canonicalName,
                                    permanent = spec.permanent,
                                    durationHours = spec.durationHours,
                                    sortOrder = nextOrder
                                )
                            )
                        }
                    }
                }

                // Helper to resolve or create a tag referenced by name/id in schedules
                suspend fun resolveOrCreateTagId(rawRef: String): String {
                    val trimmed = rawRef.trim()
                    val lower = trimmed.lowercase(Locale.US)
                    if (lower.isEmpty() || lower == "college") return BuiltInTags.COLLEGE
                    if (lower == "vacation" || lower == "holiday") return BuiltInTags.VACATION
                    if (lower == "call_list" || lower == "call list" || lower == "calls") return BuiltInTags.CALL_LIST

                    sourceIdToActualId[trimmed]?.let { return it }

                    existingTags.firstOrNull {
                        it.id.equals(trimmed, ignoreCase = true) || it.name.equals(trimmed, ignoreCase = true)
                    }?.let { return it.id }

                    // Create a clean custom tag on-the-fly for unknown CSV/JSON tag names
                    val cleanName = trimmed.take(50)
                    val nextOrder = (existingTags.maxOfOrNull { it.sortOrder } ?: 2L) + 1L
                    val createdId = repository.addCustomTag(
                        name = cleanName,
                        colorName = "Magenta",
                        permanent = true,
                        durationHours = 0L,
                        sortOrder = nextOrder
                    ).getOrNull()

                    return if (createdId != null) {
                        createdTagsCount++
                        existingTags.add(
                            CustomTag(
                                id = createdId,
                                name = cleanName,
                                colorName = "Magenta",
                                permanent = true,
                                sortOrder = nextOrder
                            )
                        )
                        createdId
                    } else {
                        BuiltInTags.COLLEGE
                    }
                }

                // 2. Optionally clear existing schedules before importing
                val existingSchedules = currentSchedules()
                if (replaceExistingSchedules && existingSchedules.isNotEmpty()) {
                    repository.deleteAllSchedulesInTag(existingSchedules)
                }

                val existingScheduleKeys = if (replaceExistingSchedules) {
                    mutableSetOf()
                } else {
                    existingSchedules.map {
                        "${it.title.trim().lowercase(Locale.US)}|${it.tagId}|${it.timeMinutes}"
                    }.toMutableSet()
                }

                // 3. Build schedule drafts (skipping exact duplicates when merging)
                val draftsToImport = mutableListOf<ScheduleDraft>()
                for (spec in bundle.schedules) {
                    val resolvedTagId = resolveOrCreateTagId(spec.tagIdOrName)
                    val key = "${spec.title.trim().lowercase(Locale.US)}|$resolvedTagId|${spec.timeMinutes}"
                    if (key in existingScheduleKeys) continue
                    existingScheduleKeys.add(key)
                    draftsToImport.add(
                        ScheduleDraft(
                            title = spec.title,
                            notes = spec.notes,
                            tagId = resolvedTagId,
                            timeMinutes = spec.timeMinutes,
                            durationMinutes = spec.durationMinutes,
                            enabled = spec.enabled,
                            autoAlarm = spec.autoAlarm,
                            autoTimer = spec.autoTimer
                        )
                    )
                }

                var importedSchedulesCount = 0
                if (draftsToImport.isNotEmpty()) {
                    val startOrder = if (replaceExistingSchedules) 0L
                    else (existingSchedules.maxOfOrNull { it.sortOrder } ?: -1L) + 1L
                    repository.addScheduleItemsBulk(draftsToImport, startOrder)
                        .onSuccess { count -> importedSchedulesCount = count }
                }

                // 4. Import alarms (skipping exact duplicates)
                val existingAlarmKeys = currentAlarms().map {
                    "${it.label.trim().lowercase(Locale.US)}|${it.timeMinutes}"
                }.toMutableSet()
                var importedAlarmsCount = 0
                for (alarmSpec in bundle.alarms) {
                    val key = "${alarmSpec.label.trim().lowercase(Locale.US)}|${alarmSpec.timeMinutes}"
                    if (key in existingAlarmKeys) continue
                    existingAlarmKeys.add(key)
                    repository.addAlarm(
                        label = alarmSpec.label,
                        timeMinutes = alarmSpec.timeMinutes,
                        enabled = alarmSpec.enabled,
                        fromSchedule = false,
                        scheduleId = "",
                        tagId = "",
                        repeatDaily = alarmSpec.repeatDaily
                    ).onSuccess { alarm ->
                        alarmScheduler.scheduleAlarm(alarm)
                        importedAlarmsCount++
                    }
                }

                // 5. Import timers (skipping exact duplicates)
                val existingTimerKeys = currentTimers().map {
                    "${it.label.trim().lowercase(Locale.US)}|${it.durationSeconds}"
                }.toMutableSet()
                var importedTimersCount = 0
                for (timerSpec in bundle.timers) {
                    val key = "${timerSpec.label.trim().lowercase(Locale.US)}|${timerSpec.durationSeconds}"
                    if (key in existingTimerKeys) continue
                    existingTimerKeys.add(key)
                    repository.addTimer(
                        label = timerSpec.label,
                        durationSeconds = timerSpec.durationSeconds,
                        selectedForBatch = timerSpec.selectedForBatch,
                        fromSchedule = false,
                        scheduleId = "",
                        groupName = timerSpec.groupName
                    ).onSuccess { importedTimersCount++ }
                }

                val summaryParts = buildList {
                    if (importedSchedulesCount > 0) add("$importedSchedulesCount schedule(s)")
                    if (createdTagsCount > 0) add("$createdTagsCount tag(s)")
                    if (importedAlarmsCount > 0) add("$importedAlarmsCount alarm(s)")
                    if (importedTimersCount > 0) add("$importedTimersCount timer(s)")
                }
                if (summaryParts.isEmpty()) {
                    postNotice("All items from ${bundle.formatLabel} were already in your schedule")
                } else {
                    postNotice("Imported ${summaryParts.joinToString(", ")} from ${bundle.formatLabel}")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Import failed", e)
                postNotice(e.localizedMessage ?: "Failed to import schedule file")
            } finally {
                onComplete()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerTickerJob?.cancel()
    }
}
