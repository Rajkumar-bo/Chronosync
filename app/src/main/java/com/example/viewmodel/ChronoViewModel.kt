package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.AlarmScheduler
import com.example.data.ActiveTimerRun
import com.example.data.AiActionInstruction
import com.example.data.AiChatMessage
import com.example.data.AiChatSession
import com.example.data.AiCustomizerService
import com.example.data.AiTagSuggestion
import com.example.data.AlarmItem
import com.example.data.AppPreferences
import com.example.data.BuiltInTags
import com.example.data.ChronoDataSource
import com.example.data.CustomTag
import com.example.data.ScheduleDraft
import com.example.data.ScheduleItem
import com.example.data.SectionKey
import com.example.data.TimerItem
import com.example.data.UiState
import com.example.data.formatDurationCompact
import com.example.data.formatTime12h
import com.example.data.todayDateKey
import com.example.export.ImportedScheduleBundle
import com.example.ui.theme.NamedColorPalette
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

@OptIn(ExperimentalCoroutinesApi::class)
class ChronoViewModel(
    private val repository: ChronoDataSource,
    private val aiService: AiCustomizerService,
    private val alarmScheduler: AlarmScheduler,
    private val currentUserId: String,
    private val isCloudMode: Boolean = true
) : ViewModel() {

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

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _lastSyncStatus = MutableStateFlow(
        if (isCloudMode) "Cloud sync active" else "Local device storage active (no Gmail)"
    )
    val lastSyncStatus: StateFlow<String> = _lastSyncStatus.asStateFlow()

    private var timerTickerJob: Job? = null
    private var tagSuggestionJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensurePreferencesDocument()
        }
        viewModelScope.launch {
            alarmsState.collect { state ->
                if (state is UiState.Success) {
                    alarmScheduler.syncAllAlarms(state.data)
                }
            }
        }
        viewModelScope.launch {
            combine(schedulesState, preferencesState) { state, prefs ->
                state to prefs.earlyAlertEnabled
            }.collect { (state, earlyAlertEnabled) ->
                if (state is UiState.Success) {
                    alarmScheduler.syncEarlyAlerts(state.data, earlyAlertEnabled)
                }
            }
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
                if (draft.enabled && prefs.autoAlarmEnabled && draft.autoAlarm) {
                    val triggerMin = (draft.timeMinutes - prefs.autoAlarmLeadMinutes).coerceIn(0L, 1439L)
                    repository.addAlarm(
                        label = draft.title,
                        timeMinutes = triggerMin,
                        enabled = true,
                        fromSchedule = true,
                        scheduleId = newId,
                        tagId = draft.tagId,
                        repeatDaily = true
                    ).onSuccess { alarmScheduler.scheduleAlarm(it) }
                }
                if (draft.enabled && prefs.autoTimerEnabled && draft.autoTimer) {
                    repository.addTimer(
                        label = draft.title,
                        durationSeconds = (draft.durationMinutes * 60L).coerceIn(1L, 86400L),
                        selectedForBatch = true,
                        fromSchedule = true,
                        scheduleId = newId,
                        groupName = BuiltInTags.displayName(draft.tagId, currentCustomTags())
                    )
                }
                postNotice("Added \"${draft.title}\"")
            }.onFailure {
                postNotice(it.localizedMessage ?: "Failed to add schedule item")
            }
        }
    }

    fun addScheduleItemsBulk(drafts: List<ScheduleDraft>) {
        viewModelScope.launch {
            val nextOrder = (currentSchedules().maxOfOrNull { it.sortOrder } ?: -1L) + 1L
            repository.addScheduleItemsBulk(drafts, nextOrder)
                .onSuccess { count -> postNotice("Added $count schedule items") }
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
        autoTimer: Boolean
    ) {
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
                autoTimer = autoTimer
            ).onSuccess { postNotice("Updated \"$title\"") }
                .onFailure { postNotice(it.localizedMessage ?: "Update failed") }
        }
    }

    fun toggleScheduleEnabled(item: ScheduleItem) {
        viewModelScope.launch {
            repository.updateScheduleItem(
                scheduleId = item.id,
                enabled = !item.enabled
            ).onFailure { postNotice("Failed to toggle schedule item") }
        }
    }

    fun toggleScheduleCompletedToday(item: ScheduleItem) {
        viewModelScope.launch {
            val today = todayDateKey()
            val nextCompletedDate = if (item.isCompletedToday(today)) "" else today
            repository.updateScheduleItem(
                scheduleId = item.id,
                completedDate = nextCompletedDate
            ).onFailure { postNotice("Failed to update completion status") }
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
        viewModelScope.launch {
            repository.deleteScheduleItem(item.id)
                .onSuccess { postNotice("Deleted \"${item.title}\"") }
                .onFailure { postNotice("Failed to delete item") }
        }
    }

    fun deleteAllSchedulesForTag(tagId: String, tagName: String) {
        val items = currentSchedules().filter { it.tagId == tagId }
        if (items.isEmpty()) {
            postNotice("No items in $tagName to delete")
            return
        }
        viewModelScope.launch {
            repository.deleteAllSchedulesInTag(items)
                .onSuccess { count -> postNotice("Deleted all $count items from $tagName") }
                .onFailure { postNotice("Failed to delete all items") }
        }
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
            ).onSuccess {
                val modeText = if (permanent) "Permanent" else "${durationHours}h temporary"
                postNotice("Created $modeText tag \"$name\"")
            }.onFailure {
                postNotice(it.localizedMessage ?: "Failed to create tag")
            }
        }
    }

    fun deleteCustomTag(tag: CustomTag) {
        viewModelScope.launch {
            repository.deleteCustomTag(tag.id)
                .onSuccess { postNotice("Removed tag \"${tag.name}\"") }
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
                alarmScheduler.scheduleAlarm(alarm)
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
                        alarmScheduler.scheduleAlarm(alarm.copy(enabled = true))
                    } else {
                        alarmScheduler.cancelAlarm(alarm.id)
                    }
                }
        }
    }

    fun deleteAlarm(alarm: AlarmItem) {
        viewModelScope.launch {
            alarmScheduler.cancelAlarm(alarm.id)
            repository.deleteAlarm(alarm.id)
                .onSuccess { postNotice("Deleted alarm \"${alarm.label}\"") }
        }
    }

    fun deleteAllAlarms() {
        val list = currentAlarms()
        if (list.isEmpty()) return
        viewModelScope.launch {
            list.forEach { alarmScheduler.cancelAlarm(it.id) }
            repository.deleteAllAlarms(list)
                .onSuccess { postNotice("Cleared all $it alarms") }
        }
    }

    fun autoSetAlarmsFromSchedule(tagFilter: String? = null) {
        viewModelScope.launch {
            val prefs = preferencesState.value
            val existingScheduleIds = currentAlarms().mapNotNull { it.scheduleId.takeIf(String::isNotBlank) }.toSet()
            val candidates = currentSchedules().filter { item ->
                item.enabled &&
                    (tagFilter == null || item.tagId == tagFilter) &&
                    item.id !in existingScheduleIds
            }
            if (candidates.isEmpty()) {
                postNotice("All enabled schedule alarms are already set")
                return@launch
            }
            var createdCount = 0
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
                    alarmScheduler.scheduleAlarm(alarm)
                    createdCount++
                }
            }
            postNotice("Auto-set $createdCount schedule alarms (${prefs.autoAlarmLeadMinutes}m lead)")
        }
    }

    fun canScheduleExactAlarms(): Boolean = alarmScheduler.canScheduleExactAlarms()
    fun openExactAlarmSettings() = alarmScheduler.openExactAlarmSettings()

    fun testGentleEarlyAlert() {
        val nextEvent = currentSchedules().firstOrNull { it.enabled }
        val label = nextEvent?.title ?: "Upcoming Scheduled Event"
        val timeText = nextEvent?.let { formatTime12h(it.timeMinutes) } ?: "in 10 min"
        alarmScheduler.sendPreviewEarlyAlert(label = label, eventTimeText = timeText)
        postNotice("Sent gentle early alert for \"$label\" — try Snooze or Dismiss")
    }

    // --- TIMER, AUTO-TIMER & 1-CLICK MULTI-TIMER ENGINE ---

    fun setTimerFromSchedule(item: ScheduleItem) {
        viewModelScope.launch {
            val seconds = (item.durationMinutes * 60L).coerceIn(1L, 86400L)
            repository.addTimer(
                label = item.title,
                durationSeconds = seconds,
                selectedForBatch = true,
                fromSchedule = true,
                scheduleId = item.id,
                groupName = BuiltInTags.displayName(item.tagId, currentCustomTags())
            ).onSuccess { newId ->
                startSingleTimer(
                    TimerItem(
                        id = newId,
                        label = item.title,
                        durationSeconds = seconds,
                        selectedForBatch = true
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
            ).onSuccess {
                postNotice("Saved timer \"$label\" (${formatDurationCompact(durationSeconds)})")
            }.onFailure {
                postNotice("Failed to add timer")
            }
        }
    }

    fun toggleTimerBatchSelection(timer: TimerItem) {
        viewModelScope.launch {
            repository.updateTimerSelection(timer.id, !timer.selectedForBatch)
        }
    }

    fun deleteTimer(timer: TimerItem) {
        viewModelScope.launch {
            repository.deleteTimer(timer.id)
                .onSuccess { postNotice("Deleted timer \"${timer.label}\"") }
        }
    }

    fun autoSetTimersFromSchedule(tagFilter: String? = null) {
        viewModelScope.launch {
            val existingScheduleIds = currentTimers().mapNotNull { it.scheduleId.takeIf(String::isNotBlank) }.toSet()
            val candidates = currentSchedules().filter { item ->
                item.enabled &&
                    (tagFilter == null || item.tagId == tagFilter) &&
                    item.id !in existingScheduleIds
            }
            if (candidates.isEmpty()) {
                postNotice("All enabled schedule timers are already prepared")
                return@launch
            }
            var created = 0
            val tags = currentCustomTags()
            candidates.forEach { item ->
                val res = repository.addTimer(
                    label = item.title,
                    durationSeconds = (item.durationMinutes * 60L).coerceIn(1L, 86400L),
                    selectedForBatch = true,
                    fromSchedule = true,
                    scheduleId = item.id,
                    groupName = BuiltInTags.displayName(item.tagId, tags)
                )
                if (res.isSuccess) created++
            }
            postNotice("Auto-created $created schedule timers (ready for 1-click run)")
        }
    }

    fun startSingleTimer(timer: TimerItem) {
        launchTimersBatch(listOf(timer))
    }

    fun launchSelectedTimersOneClick() {
        val selected = currentTimers().filter { it.selectedForBatch }
        if (selected.isEmpty()) {
            postNotice("Select at least one timer for 1-click multi-run")
            return
        }
        launchTimersBatch(selected)
        postNotice("Launched ${selected.size} timers simultaneously!")
    }

    fun launchAllTimersOneClick() {
        val all = currentTimers()
        if (all.isEmpty()) {
            postNotice("Add timers first to run them")
            return
        }
        launchTimersBatch(all)
        postNotice("Launched all ${all.size} timers at once!")
    }

    private fun launchTimersBatch(timersToLaunch: List<TimerItem>) {
        val newRuns = timersToLaunch.map { timer ->
            ActiveTimerRun(
                runId = UUID.randomUUID().toString(),
                timerId = timer.id,
                label = timer.label,
                totalSeconds = timer.durationSeconds.coerceAtLeast(1L),
                remainingSeconds = timer.durationSeconds.coerceAtLeast(1L),
                running = true,
                finished = false
            )
        }
        _activeTimers.update { existing -> newRuns + existing }
        ensureTickerRunning()
    }

    fun toggleActiveTimerPause(runId: String) {
        _activeTimers.update { list ->
            list.map { run ->
                if (run.runId == runId && !run.finished) run.copy(running = !run.running) else run
            }
        }
        ensureTickerRunning()
    }

    fun addMinuteToActiveTimer(runId: String) {
        _activeTimers.update { list ->
            list.map { run ->
                if (run.runId == runId) {
                    run.copy(
                        totalSeconds = run.totalSeconds + 60L,
                        remainingSeconds = run.remainingSeconds + 60L,
                        finished = false,
                        running = true
                    )
                } else run
            }
        }
        ensureTickerRunning()
    }

    fun resetActiveTimer(runId: String) {
        _activeTimers.update { list ->
            list.map { run ->
                if (run.runId == runId) {
                    run.copy(remainingSeconds = run.totalSeconds, running = true, finished = false)
                } else run
            }
        }
        ensureTickerRunning()
    }

    fun dismissActiveTimer(runId: String) {
        _activeTimers.update { list -> list.filterNot { it.runId == runId } }
    }

    private fun ensureTickerRunning() {
        if (timerTickerJob?.isActive == true) return
        timerTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val current = _activeTimers.value
                if (current.none { it.running && !it.finished }) {
                    break
                }
                val justFinished = mutableListOf<ActiveTimerRun>()
                _activeTimers.update { list ->
                    list.map { run ->
                        if (run.running && !run.finished) {
                            val nextSec = (run.remainingSeconds - 1L).coerceAtLeast(0L)
                            if (nextSec == 0L) {
                                val done = run.copy(remainingSeconds = 0L, running = false, finished = true)
                                justFinished.add(done)
                                done
                            } else {
                                run.copy(remainingSeconds = nextSec)
                            }
                        } else run
                    }
                }
                justFinished.forEach { done ->
                    alarmScheduler.notifyTimerCompleted(done.runId, done.label)
                    postNotice("Timer completed: ${done.label}")
                }
            }
        }
    }

    // --- SETTINGS & NAMED SECTION COLORS ---

    fun updateSectionColorByName(section: SectionKey, colorNameInput: String) {
        val trimmed = colorNameInput.trim()
        if (trimmed.isEmpty()) return
        val resolved = NamedColorPalette.resolve(trimmed)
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
        viewModelScope.launch {
            repository.updatePreferencesFields(mapOf(fieldName to resolved.canonicalName))
                .onSuccess {
                    val matchHint = if (resolved.exactMatch) "" else " (closest match)"
                    postNotice("${section.label} color set to ${resolved.canonicalName}$matchHint")
                }
                .onFailure { postNotice("Failed to save color") }
        }
    }

    fun resetAllSectionColors() {
        val defaults = AppPreferences()
        viewModelScope.launch {
            repository.updatePreferencesFields(
                mapOf(
                    "collegeColorName" to defaults.collegeColorName,
                    "vacationColorName" to defaults.vacationColorName,
                    "addItemColorName" to defaults.addItemColorName,
                    "alarmsColorName" to defaults.alarmsColorName,
                    "timersColorName" to defaults.timersColorName,
                    "aiColorName" to defaults.aiColorName,
                    "tagsColorName" to defaults.tagsColorName,
                    "settingsColorName" to defaults.settingsColorName
                )
            ).onSuccess { postNotice("Reset all section colors to defaults") }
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
        val updates = mutableMapOf<String, Any>()
        autoAlarmEnabled?.let { updates["autoAlarmEnabled"] = it }
        autoAlarmLeadMinutes?.let { updates["autoAlarmLeadMinutes"] = it.coerceIn(0L, 120L) }
        autoTimerEnabled?.let { updates["autoTimerEnabled"] = it }
        earlyAlertEnabled?.let { updates["earlyAlertEnabled"] = it }
        autoSyncEnabled?.let { updates["autoSyncEnabled"] = it }
        darkTheme?.let { updates["darkTheme"] = it }
        if (updates.isEmpty()) return
        viewModelScope.launch {
            repository.updatePreferencesFields(updates)
                .onFailure { postNotice("Failed to save preference") }
        }
    }

    fun syncCloudBackupNow() {
        if (!isCloudMode) {
            postNotice("Saved locally on this device — sign in with Google to enable cloud sync")
            return
        }
        viewModelScope.launch {
            _lastSyncStatus.value = "Syncing to cloud..."
            repository.triggerCloudBackupSync()
                .onSuccess {
                    val time = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
                    _lastSyncStatus.value = "Backed up & synced at $time"
                    postNotice("All schedules, timers, colors & AI history backed up to Google Cloud")
                }
                .onFailure {
                    _lastSyncStatus.value = "Sync paused (offline cache active)"
                    postNotice("Saved locally — will auto-sync when online")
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
            timers = currentTimers(),
            preferences = preferencesState.value
        )

        aiResult.onSuccess { parsed ->
            _lastFailedAiPrompt.value = null
            val appliedNotes = executeAiActions(parsed.actions)
            val summary = appliedNotes.joinToString(" • ")
            repository.appendAiMessage(
                sessionId = sessionId,
                role = "model",
                text = parsed.reply,
                appliedActions = summary,
                newMessageCount = currentMessageCount + 1L
            )
            if (appliedNotes.isNotEmpty()) {
                postNotice("AI applied ${appliedNotes.size} app change(s)")
            }
        }.onFailure { err ->
            _lastFailedAiPrompt.value = sessionId to promptText
            _aiError.value = err.localizedMessage ?: "AI request failed."
        }
    }

    private suspend fun executeAiActions(actions: List<AiActionInstruction>): List<String> {
        val summary = mutableListOf<String>()
        val schedules = currentSchedules()
        val tags = currentCustomTags()
        var nextOrder = (schedules.maxOfOrNull { it.sortOrder } ?: -1L) + 1L

        for (action in actions) {
            when (action.type) {
                "ADD_SCHEDULE" -> {
                    val title = action.title.trim()
                    if (title.isNotEmpty()) {
                        val resolvedTagId = resolveTagIdFromAi(action.tagId, tags)
                        val timeMin = if (action.timeMinutes in 0L..1439L) action.timeMinutes else 540L
                        val durMin = if (action.durationMinutes in 1L..1440L) action.durationMinutes else 45L
                        val res = repository.addScheduleItem(
                            ScheduleDraft(
                                title = title,
                                notes = action.notes,
                                tagId = resolvedTagId,
                                timeMinutes = timeMin,
                                durationMinutes = durMin,
                                enabled = action.enabled ?: true,
                                autoAlarm = true,
                                autoTimer = false
                            ),
                            nextOrder++
                        )
                        if (res.isSuccess) {
                            summary.add("Added $title at ${formatTime12h(timeMin)}")
                        }
                    }
                }

                "UPDATE_SCHEDULE" -> {
                    val query = action.matchTitle.ifBlank { action.title }.trim()
                    val target = schedules.firstOrNull {
                        query.isNotEmpty() && it.title.contains(query, ignoreCase = true)
                    } ?: schedules.firstOrNull {
                        action.tagId.isNotBlank() && it.tagId.equals(resolveTagIdFromAi(action.tagId, tags), ignoreCase = true)
                    }
                    if (target != null) {
                        val res = repository.updateScheduleItem(
                            scheduleId = target.id,
                            title = action.title.takeIf { it.isNotBlank() && it != action.matchTitle },
                            notes = action.notes.takeIf { it.isNotBlank() },
                            tagId = action.tagId.takeIf { it.isNotBlank() }?.let { resolveTagIdFromAi(it, tags) },
                            timeMinutes = action.timeMinutes.takeIf { it in 0L..1439L },
                            durationMinutes = action.durationMinutes.takeIf { it in 1L..1440L },
                            enabled = action.enabled
                        )
                        if (res.isSuccess) {
                            val timeNote = if (action.timeMinutes in 0L..1439L) " -> ${formatTime12h(action.timeMinutes)}" else ""
                            summary.add("Updated ${target.title}$timeNote")
                        }
                    }
                }

                "DELETE_SCHEDULE" -> {
                    val query = action.matchTitle.ifBlank { action.title }.trim()
                    val target = schedules.firstOrNull {
                        query.isNotEmpty() && it.title.contains(query, ignoreCase = true)
                    }
                    if (target != null && repository.deleteScheduleItem(target.id).isSuccess) {
                        summary.add("Deleted ${target.title}")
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
                        if (repository.updatePreferencesFields(mapOf(field to resolved.canonicalName)).isSuccess) {
                            summary.add("${sec.label} color -> ${resolved.canonicalName}")
                        }
                    }
                }

                "ADD_ALARM" -> {
                    val label = action.title.ifBlank { "AI Alarm" }
                    val timeMin = if (action.timeMinutes in 0L..1439L) action.timeMinutes else 480L
                    repository.addAlarm(label = label, timeMinutes = timeMin, enabled = true)
                        .onSuccess { alarm ->
                            alarmScheduler.scheduleAlarm(alarm)
                            summary.add("Alarm $label at ${formatTime12h(timeMin)}")
                        }
                }

                "ADD_TIMER" -> {
                    val label = action.title.ifBlank { "AI Timer" }
                    val secs = when {
                        action.durationSeconds in 1L..86400L -> action.durationSeconds
                        action.durationMinutes in 1L..1440L -> action.durationMinutes * 60L
                        else -> 1500L
                    }
                    if (repository.addTimer(
                            label = label,
                            durationSeconds = secs,
                            selectedForBatch = true,
                            groupName = action.groupName
                        ).isSuccess
                    ) {
                        summary.add("Timer $label (${formatDurationCompact(secs)})")
                    }
                }

                "CREATE_TAG" -> {
                    val tagName = action.title.trim()
                    if (tagName.isNotEmpty()) {
                        val resolved = NamedColorPalette.resolve(action.colorName.ifBlank { "Magenta" })
                        val order = (tags.maxOfOrNull { it.sortOrder } ?: 2L) + 1L
                        if (repository.addCustomTag(
                                name = tagName,
                                colorName = resolved.canonicalName,
                                permanent = action.permanent,
                                durationHours = action.durationHours.coerceIn(1L, 87600L),
                                sortOrder = order
                            ).isSuccess
                        ) {
                            val type = if (action.permanent) "Permanent" else "${action.durationHours}h"
                            summary.add("Created $type tag $tagName")
                        }
                    }
                }

                "UPDATE_AUTO_SETTINGS" -> {
                    val updates = mutableMapOf<String, Any>()
                    action.autoAlarmEnabled?.let { updates["autoAlarmEnabled"] = it }
                    if (action.autoAlarmLeadMinutes in 0L..120L) {
                        updates["autoAlarmLeadMinutes"] = action.autoAlarmLeadMinutes
                    }
                    action.autoTimerEnabled?.let { updates["autoTimerEnabled"] = it }
                    if (updates.isNotEmpty() && repository.updatePreferencesFields(updates).isSuccess) {
                        summary.add("Updated automation settings")
                    }
                }
            }
        }
        return summary
    }

    private fun resolveTagIdFromAi(raw: String, customTags: List<CustomTag>): String {
        val cleaned = raw.trim().lowercase()
        return when {
            cleaned.isEmpty() || cleaned == "college" -> BuiltInTags.COLLEGE
            cleaned == "vacation" || cleaned == "holiday" -> BuiltInTags.VACATION
            cleaned == "call_list" || cleaned == "call list" || cleaned == "calls" -> BuiltInTags.CALL_LIST
            else -> customTags.firstOrNull {
                it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
            }?.id ?: BuiltInTags.COLLEGE
        }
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
