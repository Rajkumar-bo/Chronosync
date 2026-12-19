package com.example.data

import kotlinx.coroutines.flow.Flow

/**
 * Unified data source contract implemented by both [ChronoRepository] (Google Cloud Firestore)
 * and [LocalChronoRepository] (on-device local storage for guest / no-Gmail usage).
 */
interface ChronoDataSource {
    fun observeSchedules(userId: String): Flow<List<ScheduleItem>>
    fun observeCustomTags(userId: String): Flow<List<CustomTag>>
    fun observeAlarms(userId: String): Flow<List<AlarmItem>>
    fun observeTimers(userId: String): Flow<List<TimerItem>>
    fun observePreferences(userId: String): Flow<AppPreferences>
    fun observeAiSessions(userId: String): Flow<List<AiChatSession>>
    fun observeAiMessages(userId: String, sessionId: String): Flow<List<AiChatMessage>>

    suspend fun addScheduleItem(draft: ScheduleDraft, sortOrder: Long): Result<String>
    suspend fun addScheduleItemsBulk(drafts: List<ScheduleDraft>, startingOrder: Long): Result<Int>
    suspend fun updateScheduleItem(
        scheduleId: String,
        title: String? = null,
        notes: String? = null,
        tagId: String? = null,
        timeMinutes: Long? = null,
        durationMinutes: Long? = null,
        enabled: Boolean? = null,
        autoAlarm: Boolean? = null,
        autoTimer: Boolean? = null,
        sortOrder: Long? = null,
        completedDate: String? = null,
        permanent: Boolean? = null,
        tempDurationHours: Long? = null,
        expiresAtMillis: Long? = null,
        repeatDays: List<Int>? = null
    ): Result<Unit>
    suspend fun swapScheduleOrder(first: ScheduleItem, second: ScheduleItem): Result<Unit>
    suspend fun deleteScheduleItem(scheduleId: String): Result<Unit>
    suspend fun deleteAllSchedulesInTag(items: List<ScheduleItem>): Result<Int>

    suspend fun addCustomTag(
        name: String,
        colorName: String,
        permanent: Boolean,
        durationHours: Long,
        sortOrder: Long
    ): Result<String>
    suspend fun deleteCustomTag(tagId: String): Result<Unit>

    suspend fun addAlarm(
        label: String,
        timeMinutes: Long,
        enabled: Boolean = true,
        fromSchedule: Boolean = false,
        scheduleId: String = "",
        tagId: String = "",
        repeatDaily: Boolean = true
    ): Result<AlarmItem>
    suspend fun updateAlarm(
        alarmId: String,
        enabled: Boolean? = null,
        repeatDaily: Boolean? = null,
        timeMinutes: Long? = null,
        label: String? = null
    ): Result<Unit>
    suspend fun deleteAlarm(alarmId: String): Result<Unit>
    suspend fun deleteAllAlarms(alarms: List<AlarmItem>): Result<Int>

    suspend fun addTimer(
        label: String,
        durationSeconds: Long,
        selectedForBatch: Boolean = true,
        fromSchedule: Boolean = false,
        scheduleId: String = "",
        groupName: String = ""
    ): Result<String>
    suspend fun updateTimerSelection(timerId: String, selectedForBatch: Boolean): Result<Unit>
    suspend fun updateTimerDuration(timerId: String, durationSeconds: Long): Result<Unit>
    suspend fun deleteTimer(timerId: String): Result<Unit>

    suspend fun ensurePreferencesDocument(): Result<Unit>
    suspend fun updatePreferencesFields(updates: Map<String, Any>): Result<Unit>
    suspend fun triggerCloudBackupSync(): Result<Unit>

    suspend fun createAiSession(title: String, firstPreview: String): Result<String>
    suspend fun appendAiMessage(
        sessionId: String,
        role: String,
        text: String,
        appliedActions: String,
        newMessageCount: Long
    ): Result<Unit>
    suspend fun deleteAiSession(sessionId: String): Result<Unit>

    /**
     * Allows implementations (e.g., local disk store) to coalesce multiple mutations into
     * a single disk flush. Default implementation simply invokes [block].
     */
    suspend fun <T> withBatchedWrites(block: suspend () -> T): T = block()
}
