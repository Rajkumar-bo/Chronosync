package com.example

import com.example.data.AiActionInstruction
import com.example.data.AiChatMessage
import com.example.data.AiChatSession
import com.example.data.AiCustomizerService
import com.example.data.AlarmItem
import com.example.data.AppPreferences
import com.example.data.BuiltInTags
import com.example.data.ChronoDataSource
import com.example.data.CustomTag
import com.example.data.ScheduleDraft
import com.example.data.ScheduleItem
import com.example.data.TimerItem
import com.example.viewmodel.AiActionExecutor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AiScheduleBridgeTest {

    private lateinit var repo: FakeChronoDataSource

    @Before
    fun setup() {
        repo = FakeChronoDataSource()
    }

    @Test
    fun `CREATE_TAG and schedule tag aliases all attach to DSTLPUT real id`() = runBlocking {
        val actions = listOf(
            AiActionInstruction(type = "CREATE_TAG", title = "DSTLPUT", colorName = "Violet", permanent = true),
            AiActionInstruction(type = "ADD_SCHEDULE", title = "DSTL Unit 1", tagId = "DSTLPUT", timeMinutes = 540L, durationMinutes = 60L),
            AiActionInstruction(type = "ADD_SCHEDULE", title = "DSTL Unit 2", tagId = "dstlput_tag", timeMinutes = 660L, durationMinutes = 90L),
            AiActionInstruction(type = "ADD_SCHEDULE", title = "PUT Mock Paper", tagId = "dstl-put", timeMinutes = 870L, durationMinutes = 90L),
            AiActionInstruction(type = "ADD_SCHEDULE", title = "Quick Revision", tagId = "", timeMinutes = 1020L, durationMinutes = 45L)
        )

        val report = AiActionExecutor.execute(
            actions = actions,
            repository = repo,
            initialSchedules = repo.schedules.value,
            initialTags = repo.tags.value,
            initialAlarms = emptyList(),
            initialTimers = emptyList(),
            preferences = AppPreferences(),
            onScheduleAlarm = {},
            onCancelAlarm = {}
        )

        assertTrue("Expected zero failures, got: ${report.failedNotes}", report.failedNotes.isEmpty())
        val tags = repo.tags.value
        val schedules = repo.schedules.value

        assertEquals(1, tags.size)
        val dstlTag = tags.first()
        assertEquals("DSTLPUT", dstlTag.name)
        assertEquals(dstlTag.id, report.focusTagId)
        assertEquals("DSTLPUT", report.focusTagName)

        assertEquals(4, schedules.size)
        assertTrue(
            "Expected all schedules to have tagId=${dstlTag.id}, got ${schedules.map { it.tagId }}",
            schedules.all { it.tagId == dstlTag.id }
        )
    }

    @Test
    fun `existing DSTLPUT tag is reused without creating duplicates when AI emits CREATE_TAG after ADD_SCHEDULE`() = runBlocking {
        val existingId = repo.addCustomTag("DSTLPUT", "Cobalt", true, 0L, 3L).getOrThrow()

        val actions = listOf(
            AiActionInstruction(type = "ADD_SCHEDULE", title = "Graph Theory", tagId = "DSTLPUT", timeMinutes = 540L, durationMinutes = 60L),
            AiActionInstruction(type = "CREATE_TAG", title = "DSTLPUT", colorName = "Cobalt", permanent = true),
            AiActionInstruction(type = "ADD_SCHEDULE", title = "Boolean Algebra", tagId = "", timeMinutes = 660L, durationMinutes = 60L)
        )

        val report = AiActionExecutor.execute(
            actions = actions,
            repository = repo,
            initialSchedules = repo.schedules.value,
            initialTags = repo.tags.value,
            initialAlarms = emptyList(),
            initialTimers = emptyList(),
            preferences = AppPreferences(),
            onScheduleAlarm = {},
            onCancelAlarm = {}
        )

        val tags = repo.tags.value
        val schedules = repo.schedules.value

        assertTrue(report.failedNotes.isEmpty())
        assertEquals(1, tags.size)
        assertEquals(existingId, tags.first().id)
        assertEquals(2, schedules.size)
        assertTrue(schedules.all { it.tagId == existingId })
        assertEquals(existingId, report.focusTagId)
    }

    @Test
    fun `schedule referencing unknown custom tag auto-creates tag instead of dumping into College`() = runBlocking {
        val actions = listOf(
            AiActionInstruction(
                type = "ADD_SCHEDULE",
                title = "Trees & Relations",
                tagId = "DSTLPUT",
                timeMinutes = 840L,
                durationMinutes = 90L
            )
        )

        val report = AiActionExecutor.execute(
            actions = actions,
            repository = repo,
            initialSchedules = repo.schedules.value,
            initialTags = repo.tags.value,
            initialAlarms = emptyList(),
            initialTimers = emptyList(),
            preferences = AppPreferences(),
            onScheduleAlarm = {},
            onCancelAlarm = {}
        )

        val tags = repo.tags.value
        val schedules = repo.schedules.value

        assertTrue(report.failedNotes.isEmpty())
        assertEquals(1, tags.size)
        assertEquals("DSTLPUT", tags.first().name)
        assertEquals(1, schedules.size)
        assertEquals(tags.first().id, schedules.first().tagId)
        assertNotEquals(BuiltInTags.COLLEGE, schedules.first().tagId)
        assertNotNull(report.focusTagId)
        assertEquals(tags.first().id, report.focusTagId)
    }

    @Test
    fun `UPDATE_SCHEDULE on non-existent DSTLPUT item seamlessly adds it to DSTLPUT`() = runBlocking {
        val existingId = repo.addCustomTag("DSTLPUT", "Violet", true, 0L, 3L).getOrThrow()

        val actions = listOf(
            AiActionInstruction(
                type = "UPDATE_SCHEDULE",
                title = "Combinatorics Practice",
                tagId = "DSTLPUT",
                timeMinutes = 960L,
                durationMinutes = 60L
            )
        )

        val report = AiActionExecutor.execute(
            actions = actions,
            repository = repo,
            initialSchedules = repo.schedules.value,
            initialTags = repo.tags.value,
            initialAlarms = emptyList(),
            initialTimers = emptyList(),
            preferences = AppPreferences(),
            onScheduleAlarm = {},
            onCancelAlarm = {}
        )

        assertTrue(report.failedNotes.isEmpty())
        assertEquals(1, repo.schedules.value.size)
        assertEquals(existingId, repo.schedules.value.first().tagId)
        assertEquals("Combinatorics Practice", repo.schedules.value.first().title)
    }

    @Test
    fun `parseTimeStringToMinutes handles 12h, 24h, and numeric minute formats`() {
        val service = AiCustomizerService()
        assertEquals(570L, service.parseTimeStringToMinutes("9:30 AM"))
        assertEquals(840L, service.parseTimeStringToMinutes("2:00 PM"))
        assertEquals(870L, service.parseTimeStringToMinutes("14:30"))
        assertEquals(0L, service.parseTimeStringToMinutes("12:00 AM"))
        assertEquals(720L, service.parseTimeStringToMinutes("12:00 PM"))
        assertEquals(540L, service.parseTimeStringToMinutes("540"))
    }
}

private class FakeChronoDataSource : ChronoDataSource {
    val schedules = MutableStateFlow<List<ScheduleItem>>(emptyList())
    val tags = MutableStateFlow<List<CustomTag>>(emptyList())
    val alarms = MutableStateFlow<List<AlarmItem>>(emptyList())
    val timers = MutableStateFlow<List<TimerItem>>(emptyList())
    val prefs = MutableStateFlow(AppPreferences())
    private var idSeq = 1

    override fun observeSchedules(userId: String): Flow<List<ScheduleItem>> = schedules
    override fun observeCustomTags(userId: String): Flow<List<CustomTag>> = tags
    override fun observeAlarms(userId: String): Flow<List<AlarmItem>> = alarms
    override fun observeTimers(userId: String): Flow<List<TimerItem>> = timers
    override fun observePreferences(userId: String): Flow<AppPreferences> = prefs
    override fun observeAiSessions(userId: String): Flow<List<AiChatSession>> = MutableStateFlow(emptyList())
    override fun observeAiMessages(userId: String, sessionId: String): Flow<List<AiChatMessage>> = MutableStateFlow(emptyList())

    override suspend fun addScheduleItem(draft: ScheduleDraft, sortOrder: Long): Result<String> {
        val id = "sched_${idSeq++}"
        schedules.value = schedules.value + ScheduleItem(
            id = id,
            title = draft.title,
            notes = draft.notes,
            tagId = draft.tagId,
            timeMinutes = draft.timeMinutes,
            durationMinutes = draft.durationMinutes,
            enabled = draft.enabled,
            autoAlarm = draft.autoAlarm,
            autoTimer = draft.autoTimer,
            sortOrder = sortOrder,
            permanent = draft.permanent,
            durationHours = if (draft.permanent) 0L else draft.tempDurationHours
        )
        return Result.success(id)
    }

    override suspend fun addScheduleItemsBulk(drafts: List<ScheduleDraft>, startingOrder: Long): Result<Int> {
        drafts.forEachIndexed { idx, draft -> addScheduleItem(draft, startingOrder + idx) }
        return Result.success(drafts.size)
    }

    override suspend fun updateScheduleItem(
        scheduleId: String,
        title: String?,
        notes: String?,
        tagId: String?,
        timeMinutes: Long?,
        durationMinutes: Long?,
        enabled: Boolean?,
        autoAlarm: Boolean?,
        autoTimer: Boolean?,
        sortOrder: Long?,
        completedDate: String?,
        permanent: Boolean?,
        tempDurationHours: Long?,
        expiresAtMillis: Long?
    ): Result<Unit> {
        schedules.value = schedules.value.map { item ->
            if (item.id != scheduleId) item else item.copy(
                title = title ?: item.title,
                notes = notes ?: item.notes,
                tagId = tagId ?: item.tagId,
                timeMinutes = timeMinutes ?: item.timeMinutes,
                durationMinutes = durationMinutes ?: item.durationMinutes,
                enabled = enabled ?: item.enabled,
                permanent = permanent ?: item.permanent
            )
        }
        return Result.success(Unit)
    }

    override suspend fun swapScheduleOrder(first: ScheduleItem, second: ScheduleItem): Result<Unit> = Result.success(Unit)

    override suspend fun deleteScheduleItem(scheduleId: String): Result<Unit> {
        schedules.value = schedules.value.filterNot { it.id == scheduleId }
        return Result.success(Unit)
    }

    override suspend fun deleteAllSchedulesInTag(items: List<ScheduleItem>): Result<Int> {
        val ids = items.map { it.id }.toSet()
        schedules.value = schedules.value.filterNot { it.id in ids }
        return Result.success(ids.size)
    }

    override suspend fun addCustomTag(
        name: String,
        colorName: String,
        permanent: Boolean,
        durationHours: Long,
        sortOrder: Long
    ): Result<String> {
        val id = "tag_${idSeq++}"
        tags.value = tags.value + CustomTag(
            id = id,
            name = name,
            colorName = colorName,
            permanent = permanent,
            durationHours = durationHours,
            sortOrder = sortOrder
        )
        return Result.success(id)
    }

    override suspend fun deleteCustomTag(tagId: String): Result<Unit> {
        tags.value = tags.value.filterNot { it.id == tagId }
        return Result.success(Unit)
    }

    override suspend fun addAlarm(
        label: String,
        timeMinutes: Long,
        enabled: Boolean,
        fromSchedule: Boolean,
        scheduleId: String,
        tagId: String,
        repeatDaily: Boolean
    ): Result<AlarmItem> {
        val alarm = AlarmItem(
            id = "alarm_${idSeq++}",
            label = label,
            timeMinutes = timeMinutes,
            enabled = enabled,
            fromSchedule = fromSchedule,
            scheduleId = scheduleId,
            tagId = tagId,
            repeatDaily = repeatDaily
        )
        alarms.value = alarms.value + alarm
        return Result.success(alarm)
    }

    override suspend fun updateAlarm(
        alarmId: String,
        enabled: Boolean?,
        repeatDaily: Boolean?,
        timeMinutes: Long?,
        label: String?
    ): Result<Unit> = Result.success(Unit)

    override suspend fun deleteAlarm(alarmId: String): Result<Unit> {
        alarms.value = alarms.value.filterNot { it.id == alarmId }
        return Result.success(Unit)
    }

    override suspend fun deleteAllAlarms(alarms: List<AlarmItem>): Result<Int> {
        this.alarms.value = emptyList()
        return Result.success(alarms.size)
    }

    override suspend fun addTimer(
        label: String,
        durationSeconds: Long,
        selectedForBatch: Boolean,
        fromSchedule: Boolean,
        scheduleId: String,
        groupName: String
    ): Result<String> {
        val id = "timer_${idSeq++}"
        timers.value = timers.value + TimerItem(id = id, label = label, durationSeconds = durationSeconds, groupName = groupName)
        return Result.success(id)
    }

    override suspend fun updateTimerSelection(timerId: String, selectedForBatch: Boolean): Result<Unit> = Result.success(Unit)

    override suspend fun deleteTimer(timerId: String): Result<Unit> {
        timers.value = timers.value.filterNot { it.id == timerId }
        return Result.success(Unit)
    }

    override suspend fun ensurePreferencesDocument(): Result<Unit> = Result.success(Unit)
    override suspend fun updatePreferencesFields(updates: Map<String, Any>): Result<Unit> = Result.success(Unit)
    override suspend fun triggerCloudBackupSync(): Result<Unit> = Result.success(Unit)
    override suspend fun createAiSession(title: String, firstPreview: String): Result<String> = Result.success("session_1")
    override suspend fun appendAiMessage(sessionId: String, role: String, text: String, appliedActions: String, newMessageCount: Long): Result<Unit> = Result.success(Unit)
    override suspend fun deleteAiSession(sessionId: String): Result<Unit> = Result.success(Unit)
}
