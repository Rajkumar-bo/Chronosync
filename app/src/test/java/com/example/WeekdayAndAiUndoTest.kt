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
import com.example.data.formatRepeatDaysLabel
import com.example.data.normalizeRepeatDays
import com.example.data.parseRepeatDaysText
import com.example.data.weekdayIsoFromDateKey
import com.example.viewmodel.AiActionExecutor
import com.example.viewmodel.ScheduleConflictDetector
import com.example.viewmodel.ScheduledMultiTimerPlanner
import com.example.viewmodel.SkippedClassHealthyShifter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekdayAndAiUndoTest {

    @Test
    fun `normalizeRepeatDays treats empty and all 7 days as daily and runsOnDay matches accurately`() {
        assertEquals(emptyList<Int>(), normalizeRepeatDays(emptyList()))
        assertEquals(emptyList<Int>(), normalizeRepeatDays(listOf(7, 1, 2, 3, 4, 5, 6, 3)))
        assertEquals(listOf(1, 3, 5), normalizeRepeatDays(listOf(5, 1, 3, 1, 99, 0)))

        val daily = ScheduleItem(id = "d", title = "Daily", repeatDays = emptyList())
        for (iso in 1..7) {
            assertTrue("Daily schedule should run on day $iso", daily.runsOnDay(iso))
        }
        assertEquals("Daily", daily.repeatDaysLabel())

        val mwf = ScheduleItem(id = "mwf", title = "Algo", repeatDays = listOf(5, 1, 3))
        assertTrue(mwf.runsOnDay(1))
        assertFalse(mwf.runsOnDay(2))
        assertTrue(mwf.runsOnDay(3))
        assertFalse(mwf.runsOnDay(4))
        assertTrue(mwf.runsOnDay(5))
        assertEquals("Mon, Wed, Fri", mwf.repeatDaysLabel())

        assertEquals("Weekdays", formatRepeatDaysLabel(listOf(1, 2, 3, 4, 5)))
        assertEquals("Tue, Thu", formatRepeatDaysLabel(listOf(4, 2)))
        assertEquals("Weekend", formatRepeatDaysLabel(listOf(7, 6)))
    }

    @Test
    fun `parseRepeatDaysText and weekdayIsoFromDateKey parse presets and ISO weekdays accurately`() {
        assertEquals(listOf(1, 3, 5), parseRepeatDaysText("MWF"))
        assertEquals(listOf(2, 4), parseRepeatDaysText("Tue, Thu"))
        assertEquals(listOf(1, 2, 3, 4, 5), parseRepeatDaysText("weekdays"))
        assertEquals(emptyList<Int>(), parseRepeatDaysText("daily"))
        assertEquals(listOf(1, 3, 5), parseRepeatDaysText("Mon, Wednesday, 5"))

        // 2026-12-14 = Monday (1), 2026-12-18 = Friday (5), 2026-12-20 = Sunday (7)
        assertEquals(1, weekdayIsoFromDateKey("2026-12-14"))
        assertEquals(5, weekdayIsoFromDateKey("2026-12-18"))
        assertEquals(7, weekdayIsoFromDateKey("2026-12-20"))
    }

    @Test
    fun `ScheduleConflictDetector ignores non-overlapping weekday classes at same time and respects dayOfWeekIso`() {
        val mwfPhysics = ScheduleItem(
            id = "p",
            title = "Physics",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 540L,
            durationMinutes = 60L,
            enabled = true,
            repeatDays = listOf(1, 3, 5)
        )
        val tthChemistry = ScheduleItem(
            id = "c",
            title = "Chemistry",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 540L,
            durationMinutes = 60L,
            enabled = true,
            repeatDays = listOf(2, 4)
        )
        val mondayLab = ScheduleItem(
            id = "l",
            title = "Monday Lab",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 570L,
            durationMinutes = 60L,
            enabled = true,
            repeatDays = listOf(1)
        )

        // All days: MWF and TTh do NOT share a day -> no conflict between them; only Physics vs Monday Lab overlap on Mon
        val allReport = ScheduleConflictDetector.detectConflicts(listOf(mwfPhysics, tthChemistry, mondayLab))
        assertEquals(1, allReport.conflicts.size)
        assertFalse(allReport.overlapMinutesByScheduleId.containsKey("c"))

        // Tuesday filter: only Chemistry runs on Tuesday -> zero overlaps
        val tueReport = ScheduleConflictDetector.detectConflicts(
            schedules = listOf(mwfPhysics, tthChemistry, mondayLab),
            dayOfWeekIso = 2
        )
        assertFalse(tueReport.hasConflicts)

        // Monday filter: Physics + Monday Lab overlap -> 1 overlap
        val monReport = ScheduleConflictDetector.detectConflicts(
            schedules = listOf(mwfPhysics, tthChemistry, mondayLab),
            dayOfWeekIso = 1
        )
        assertEquals(1, monReport.conflicts.size)
    }

    @Test
    fun `ScheduledMultiTimerPlanner filters timeline and auto-tick to todayWeekdayIso`() {
        val monClass = ScheduleItem(
            id = "mon_only",
            title = "Monday Seminar",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 540L, // 9:00 AM
            durationMinutes = 60L,
            enabled = true,
            repeatDays = listOf(1)
        )
        val tueClass = ScheduleItem(
            id = "tue_only",
            title = "Tuesday Studio",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 600L, // 10:00 AM
            durationMinutes = 60L,
            enabled = true,
            repeatDays = listOf(2)
        )

        val tuePlan = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = emptyList(),
            schedules = listOf(monClass, tueClass),
            includeUnlinkedSchedules = true,
            nowEpochMillis = 0L,
            todayKey = "2026-12-15",
            tagFilter = BuiltInTags.COLLEGE,
            customTags = emptyList(),
            todayWeekdayIso = 2
        )
        assertEquals(listOf("tue_only"), tuePlan.map { it.scheduleId })

        val elapsedTue = ScheduledMultiTimerPlanner.findElapsedSchedulesToAutoTick(
            schedules = listOf(monClass, tueClass),
            activeTimers = emptyList(),
            nowSecondsOfDay = 12 * 3600L,
            nowEpochMillis = 0L,
            todayKey = "2026-12-15",
            todayWeekdayIso = 2
        )
        assertEquals(listOf("tue_only"), elapsedTue.map { it.id })
    }

    @Test
    fun `SkippedClassHealthyShifter filters daily sitting load by dayOfWeekIso and keeps repeatDays`() {
        val tuesdayOnlyLong = ScheduleItem(
            id = "tue_fixed",
            title = "Tuesday Long Seminar",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 600L,
            durationMinutes = 90L,
            enabled = true,
            repeatDays = listOf(2)
        )
        val mwfSkipped = ScheduleItem(
            id = "mwf_skipped",
            title = "MWF Lecture",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 540L,
            durationMinutes = 70L,
            enabled = true,
            repeatDays = listOf(1, 3, 5)
        )

        val mondayPlan = SkippedClassHealthyShifter.planHealthyShift(
            allSchedules = listOf(tuesdayOnlyLong, mwfSkipped),
            selectedSkippedIds = setOf("mwf_skipped"),
            anchorStartMinutes = 960L,
            maxContinuousMinutes = 40,
            stretchBreakMinutes = 5,
            dailySittingCapMinutes = 240,
            enforceDailyCap = true,
            dayOfWeekIso = 1
        )
        // Tuesday-only class shouldn't count in Monday's existing seated load
        assertEquals(0, mondayPlan.existingSeatedTodayMinutes)
        assertEquals(2, mondayPlan.slots.size)
        assertTrue(mondayPlan.slots.all { it.sourceItem.repeatDays == listOf(1, 3, 5) })
    }

    @Test
    fun `AiActionExecutor emits complete reversible GlobalUndoEntry for schedule repeatDays tag and color edits`() = runBlocking {
        val repo = InMemoryUndoTestDataSource()
        val actions = listOf(
            AiActionInstruction(type = "CREATE_TAG", title = "Labs", colorName = "Emerald", permanent = true),
            AiActionInstruction(
                type = "ADD_SCHEDULE",
                title = "Circuits Lab",
                tagId = "Labs",
                timeMinutes = 840L,
                durationMinutes = 90L,
                repeatDays = listOf(1, 3, 5)
            ),
            AiActionInstruction(
                type = "SET_SECTION_COLOR",
                sectionKey = "COLLEGE",
                colorName = "Coral"
            )
        )

        val report = AiActionExecutor.execute(
            actions = actions,
            repository = repo,
            initialSchedules = repo.schedules.value,
            initialTags = repo.tags.value,
            initialAlarms = emptyList(),
            initialTimers = emptyList(),
            preferences = AppPreferences(collegeColorName = "Cobalt"),
            onScheduleAlarm = {},
            onCancelAlarm = {}
        )

        assertTrue("Unexpected failures: ${report.failedNotes}", report.failedNotes.isEmpty())
        val undoEntry = report.undoEntry
        assertNotNull("Expected reversible GlobalUndoEntry for AI execution", undoEntry)
        undoEntry!!

        assertEquals(0, undoEntry.beforeTags.size)
        assertEquals(1, undoEntry.afterTags.size)
        assertEquals("Labs", undoEntry.afterTags.first().name)

        assertEquals(0, undoEntry.beforeSchedules.size)
        assertEquals(1, undoEntry.afterSchedules.size)
        assertEquals(listOf(1, 3, 5), undoEntry.afterSchedules.first().repeatDays)

        assertEquals("Cobalt", undoEntry.beforePrefs?.collegeColorName)
        assertEquals("Coral", undoEntry.afterPrefs?.collegeColorName)

        assertEquals(1, report.scheduleChangeAfter.size)
        assertEquals(listOf(1, 3, 5), report.scheduleChangeAfter.first().repeatDays)
    }
}

private class InMemoryUndoTestDataSource : ChronoDataSource {
    val schedules = MutableStateFlow<List<ScheduleItem>>(emptyList())
    val tags = MutableStateFlow<List<CustomTag>>(emptyList())
    val alarms = MutableStateFlow<List<AlarmItem>>(emptyList())
    val timers = MutableStateFlow<List<TimerItem>>(emptyList())
    val prefs = MutableStateFlow(AppPreferences())
    private var seq = 1

    override fun observeSchedules(userId: String): Flow<List<ScheduleItem>> = schedules
    override fun observeCustomTags(userId: String): Flow<List<CustomTag>> = tags
    override fun observeAlarms(userId: String): Flow<List<AlarmItem>> = alarms
    override fun observeTimers(userId: String): Flow<List<TimerItem>> = timers
    override fun observePreferences(userId: String): Flow<AppPreferences> = prefs
    override fun observeAiSessions(userId: String): Flow<List<AiChatSession>> = MutableStateFlow(emptyList())
    override fun observeAiMessages(userId: String, sessionId: String): Flow<List<AiChatMessage>> = MutableStateFlow(emptyList())

    override suspend fun addScheduleItem(draft: ScheduleDraft, sortOrder: Long): Result<String> {
        val id = "u_sched_${seq++}"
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
            durationHours = if (draft.permanent) 0L else draft.tempDurationHours,
            repeatDays = normalizeRepeatDays(draft.repeatDays)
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
        expiresAtMillis: Long?,
        repeatDays: List<Int>?
    ): Result<Unit> {
        schedules.value = schedules.value.map { item ->
            if (item.id != scheduleId) item else item.copy(
                title = title ?: item.title,
                notes = notes ?: item.notes,
                tagId = tagId ?: item.tagId,
                timeMinutes = timeMinutes ?: item.timeMinutes,
                durationMinutes = durationMinutes ?: item.durationMinutes,
                enabled = enabled ?: item.enabled,
                autoAlarm = autoAlarm ?: item.autoAlarm,
                autoTimer = autoTimer ?: item.autoTimer,
                sortOrder = sortOrder ?: item.sortOrder,
                completedDate = completedDate ?: item.completedDate,
                permanent = permanent ?: item.permanent,
                durationHours = tempDurationHours ?: item.durationHours,
                expiresAtMillis = expiresAtMillis ?: item.expiresAtMillis,
                repeatDays = repeatDays?.let { normalizeRepeatDays(it) } ?: item.repeatDays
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
        val id = "u_tag_${seq++}"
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
            id = "u_alarm_${seq++}",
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
        val id = "u_timer_${seq++}"
        timers.value = timers.value + TimerItem(id = id, label = label, durationSeconds = durationSeconds, groupName = groupName)
        return Result.success(id)
    }

    override suspend fun updateTimerSelection(timerId: String, selectedForBatch: Boolean): Result<Unit> = Result.success(Unit)
    override suspend fun updateTimerDuration(timerId: String, durationSeconds: Long): Result<Unit> = Result.success(Unit)
    override suspend fun deleteTimer(timerId: String): Result<Unit> {
        timers.value = timers.value.filterNot { it.id == timerId }
        return Result.success(Unit)
    }

    override suspend fun ensurePreferencesDocument(): Result<Unit> = Result.success(Unit)
    override suspend fun updatePreferencesFields(updates: Map<String, Any>): Result<Unit> = Result.success(Unit)
    override suspend fun triggerCloudBackupSync(): Result<Unit> = Result.success(Unit)
    override suspend fun createAiSession(title: String, firstPreview: String): Result<String> = Result.success("s1")
    override suspend fun appendAiMessage(sessionId: String, role: String, text: String, appliedActions: String, newMessageCount: Long): Result<Unit> = Result.success(Unit)
    override suspend fun deleteAiSession(sessionId: String): Result<Unit> = Result.success(Unit)
}
