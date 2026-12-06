package com.example

import com.example.data.ActiveTimerRun
import com.example.data.AlarmItem
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.TimerItem
import com.example.viewmodel.ScheduledMultiTimerPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduledMultiTimerTest {

    private val today = "2026-12-03"
    private val baseEpochMillis = 1_796_284_800_000L

    private fun schedule700() = ScheduleItem(
        id = "sched_700",
        title = "Morning Revision",
        timeMinutes = 7L * 60L, // 07:00 AM (420)
        durationMinutes = 30L,
        enabled = true,
        sortOrder = 2L
    )

    private fun schedule730() = ScheduleItem(
        id = "sched_730",
        title = "Problem Solving",
        timeMinutes = 7L * 60L + 30L, // 07:30 AM (450)
        durationMinutes = 45L,
        enabled = true,
        sortOrder = 1L
    )

    @Test
    fun timelineAndSavedTimersSortChronologically700Before730() {
        val s730 = schedule730()
        val s700 = schedule700()
        val schedules = listOf(s730, s700) // intentionally out of chronological order

        val tManual = TimerItem(id = "t_manual", label = "Quick Tea", durationSeconds = 300L)
        val t730 = TimerItem(
            id = "t_730",
            label = "Problem Solving",
            durationSeconds = 45L * 60L,
            fromSchedule = true,
            scheduleId = s730.id
        )
        val t700 = TimerItem(
            id = "t_700",
            label = "Morning Revision",
            durationSeconds = 30L * 60L,
            fromSchedule = true,
            scheduleId = s700.id
        )

        val sortedTimers = ScheduledMultiTimerPlanner.sortTimersChronologically(
            timers = listOf(tManual, t730, t700),
            schedules = schedules
        )
        assertEquals(listOf("t_700", "t_730", "t_manual"), sortedTimers.map { it.id })

        val timeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = emptyList(),
            schedules = schedules,
            includeUnlinkedSchedules = true,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )
        assertEquals(listOf("sched_700", "sched_730"), timeline.map { it.scheduleId })
        assertEquals(listOf(420L, 450L), timeline.map { it.timeMinutes })
    }

    @Test
    fun autoStarts700FirstAnd730SecondAutomatically() {
        val schedules = listOf(schedule730(), schedule700())
        val timeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = emptyList(),
            schedules = schedules,
            includeUnlinkedSchedules = true,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )

        var active = emptyList<ActiveTimerRun>()
        val triggered = mutableSetOf<String>()
        val dismissed = mutableSetOf<String>()

        // 06:59:59 -> neither timer starts yet
        val at65959 = ScheduledMultiTimerPlanner.evaluateAutoTriggers(
            timeline = timeline,
            activeTimers = active,
            triggeredSlotKeys = triggered,
            dismissedSlotKeys = dismissed,
            autoStartUnqueuedEntries = true,
            nowSecondsOfDay = 6L * 3600L + 59L * 60L + 59L,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )
        assertTrue(at65959.newlyStartedRuns.isEmpty())
        assertTrue(at65959.updatedActiveTimers.isEmpty())

        // 07:00:00 -> ONLY 7:00 AM starts first with full 30m duration
        val epoch700 = baseEpochMillis + 1_000L
        val at700 = ScheduledMultiTimerPlanner.evaluateAutoTriggers(
            timeline = timeline,
            activeTimers = active,
            triggeredSlotKeys = triggered,
            dismissedSlotKeys = dismissed,
            autoStartUnqueuedEntries = true,
            nowSecondsOfDay = 7L * 3600L,
            nowEpochMillis = epoch700,
            todayKey = today
        )
        active = at700.updatedActiveTimers
        triggered.addAll(at700.newlyTriggeredSlotKeys)

        assertEquals(1, at700.newlyStartedRuns.size)
        assertEquals("sched_700", at700.newlyStartedRuns.first().scheduleId)
        assertEquals(1800L, at700.newlyStartedRuns.first().remainingSeconds)
        assertTrue(at700.newlyStartedRuns.first().running)
        assertTrue(at700.newlyStartedRuns.first().autoStarted)

        // 07:10:00 -> 7:00 AM is not duplicated; 7:30 AM has NOT started yet
        val at710 = ScheduledMultiTimerPlanner.evaluateAutoTriggers(
            timeline = timeline,
            activeTimers = active,
            triggeredSlotKeys = triggered,
            dismissedSlotKeys = dismissed,
            autoStartUnqueuedEntries = true,
            nowSecondsOfDay = 7L * 3600L + 10L * 60L,
            nowEpochMillis = epoch700 + 600_000L,
            todayKey = today
        )
        assertTrue(at710.newlyStartedRuns.isEmpty())
        assertEquals(1, at710.updatedActiveTimers.size)

        // 07:30:00 -> 7:00 AM completes via wall-clock tick, and 7:30 AM starts second automatically
        val epoch730 = epoch700 + 1_800_000L
        val (tickedAt730, justFinished) = ScheduledMultiTimerPlanner.tickRunningTimers(active, epoch730)
        assertEquals(1, justFinished.size)
        assertEquals("sched_700", justFinished.first().scheduleId)
        assertTrue(tickedAt730.first().finished)

        val at730 = ScheduledMultiTimerPlanner.evaluateAutoTriggers(
            timeline = timeline,
            activeTimers = tickedAt730,
            triggeredSlotKeys = triggered,
            dismissedSlotKeys = dismissed,
            autoStartUnqueuedEntries = true,
            nowSecondsOfDay = 7L * 3600L + 30L * 60L,
            nowEpochMillis = epoch730,
            todayKey = today
        )
        assertEquals(1, at730.newlyStartedRuns.size)
        assertEquals("sched_730", at730.newlyStartedRuns.first().scheduleId)
        assertEquals(2700L, at730.newlyStartedRuns.first().remainingSeconds)
        assertTrue(at730.newlyStartedRuns.first().running)
        // Running 7:30 AM appears above completed 7:00 AM
        assertEquals("sched_730", at730.updatedActiveTimers.first().scheduleId)
    }

    @Test
    fun openingMidWindowStartsWithExactRemainingTime() {
        val timeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = emptyList(),
            schedules = listOf(schedule700(), schedule730()),
            includeUnlinkedSchedules = true,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )

        // App opened at 07:05:00 -> 7:00 AM (30m) should start with 25:00 (1500s) left
        val plan = ScheduledMultiTimerPlanner.evaluateAutoTriggers(
            timeline = timeline,
            activeTimers = emptyList(),
            triggeredSlotKeys = emptySet(),
            dismissedSlotKeys = emptySet(),
            autoStartUnqueuedEntries = true,
            nowSecondsOfDay = 7L * 3600L + 5L * 60L,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )
        assertEquals(1, plan.newlyStartedRuns.size)
        assertEquals("sched_700", plan.newlyStartedRuns.first().scheduleId)
        assertEquals(1500L, plan.newlyStartedRuns.first().remainingSeconds)
    }

    @Test
    fun batchLaunchBefore700ArmsInChronologicalOrderAndPromotesOnTime() {
        val s700 = schedule700()
        val s730 = schedule730()
        val schedules = listOf(s730, s700)
        val timers = listOf(
            TimerItem(id = "t_730", label = s730.title, durationSeconds = 2700L, fromSchedule = true, scheduleId = s730.id),
            TimerItem(id = "t_700", label = s700.title, durationSeconds = 1800L, fromSchedule = true, scheduleId = s700.id)
        )

        // At 06:45:00, tapping Run Selected / Run All arms 7:00 first and 7:30 second (waitingForSchedule = true)
        val batch = ScheduledMultiTimerPlanner.planBatchLaunch(
            timersToLaunch = timers,
            schedules = schedules,
            existingActiveTimers = emptyList(),
            nowSecondsOfDay = 6L * 3600L + 45L * 60L,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )
        assertEquals(0, batch.startedNowCount)
        assertEquals(2, batch.armedUpcomingRuns.size)
        assertEquals(listOf("sched_700", "sched_730"), batch.armedUpcomingRuns.map { it.scheduleId })
        assertTrue(batch.updatedActiveTimers.all { it.waitingForSchedule && !it.running })

        val timeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = timers,
            schedules = schedules,
            includeUnlinkedSchedules = true,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )

        // At 07:00:00 -> promotes 7:00 card to running while 7:30 remains waiting
        val at700 = ScheduledMultiTimerPlanner.evaluateAutoTriggers(
            timeline = timeline,
            activeTimers = batch.updatedActiveTimers,
            triggeredSlotKeys = emptySet(),
            dismissedSlotKeys = emptySet(),
            autoStartUnqueuedEntries = true,
            nowSecondsOfDay = 7L * 3600L,
            nowEpochMillis = baseEpochMillis + 900_000L,
            todayKey = today
        )
        assertEquals(1, at700.newlyStartedRuns.size)
        assertEquals("sched_700", at700.newlyStartedRuns.first().scheduleId)
        val run700 = at700.updatedActiveTimers.first { it.scheduleId == "sched_700" }
        val run730 = at700.updatedActiveTimers.first { it.scheduleId == "sched_730" }
        assertTrue(run700.running && !run700.waitingForSchedule)
        assertTrue(!run730.running && run730.waitingForSchedule)

        // At 07:30:00 -> promotes 7:30 card to running second!
        val at730 = ScheduledMultiTimerPlanner.evaluateAutoTriggers(
            timeline = timeline,
            activeTimers = at700.updatedActiveTimers,
            triggeredSlotKeys = at700.newlyTriggeredSlotKeys,
            dismissedSlotKeys = emptySet(),
            autoStartUnqueuedEntries = true,
            nowSecondsOfDay = 7L * 3600L + 30L * 60L,
            nowEpochMillis = baseEpochMillis + 2_700_000L,
            todayKey = today
        )
        assertEquals(1, at730.newlyStartedRuns.size)
        assertEquals("sched_730", at730.newlyStartedRuns.first().scheduleId)
        val promoted730 = at730.updatedActiveTimers.first { it.scheduleId == "sched_730" }
        assertTrue(promoted730.running && !promoted730.waitingForSchedule)
    }

    @Test
    fun dismissedSlotDoesNotRespawnUnlessScheduleTimeChanges() {
        val s700 = schedule700()
        val key700 = ScheduledMultiTimerPlanner.slotKey(today, s700.id, s700.timeMinutes)

        val timeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = emptyList(),
            schedules = listOf(s700),
            includeUnlinkedSchedules = true,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )

        // Dismissed at 07:02 -> must not respawn at 07:03
        val suppressed = ScheduledMultiTimerPlanner.evaluateAutoTriggers(
            timeline = timeline,
            activeTimers = emptyList(),
            triggeredSlotKeys = emptySet(),
            dismissedSlotKeys = setOf(key700),
            autoStartUnqueuedEntries = true,
            nowSecondsOfDay = 7L * 3600L + 3L * 60L,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )
        assertTrue(suppressed.newlyStartedRuns.isEmpty())

        // User edits schedule time to 07:15 AM -> fresh slot key triggers at 07:15 AM!
        val edited = s700.copy(timeMinutes = 7L * 60L + 15L)
        val editedTimeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = emptyList(),
            schedules = listOf(edited),
            includeUnlinkedSchedules = true,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )
        val triggeredEdited = ScheduledMultiTimerPlanner.evaluateAutoTriggers(
            timeline = editedTimeline,
            activeTimers = emptyList(),
            triggeredSlotKeys = emptySet(),
            dismissedSlotKeys = setOf(key700),
            autoStartUnqueuedEntries = true,
            nowSecondsOfDay = 7L * 3600L + 15L * 60L,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )
        assertEquals(1, triggeredEdited.newlyStartedRuns.size)
        assertFalse(triggeredEdited.newlyStartedRuns.first().waitingForSchedule)
        assertEquals(7L * 60L + 15L, triggeredEdited.newlyStartedRuns.first().scheduledTimeMinutes)
    }

    @Test
    fun computesExactOsTimerCompletionAlarmsForBackgroundRingingAndCancelsWhenPausedOrDismissed() {
        val s700 = schedule700() // 07:00 AM, 30 min -> ends 07:30 AM
        val s730 = schedule730() // 07:30 AM, 45 min -> ends 08:15 AM
        val timeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = emptyList(),
            schedules = listOf(s700, s730),
            includeUnlinkedSchedules = true,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )

        // At 06:45:00 with no in-app cards yet, BOTH start and finish endpoints for upcoming schedules are armed:
        // 07:00 start (15m), 07:30 finish (45m), 07:30 start (45m), 08:15 finish (90m)
        val at645 = ScheduledMultiTimerPlanner.computeOsTimerAlarms(
            activeTimers = emptyList(),
            timeline = timeline,
            autoStartEnabled = true,
            dismissedSlotKeys = emptySet(),
            nowSecondsOfDay = 6L * 3600L + 45L * 60L,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )
        assertEquals(
            listOf("start_sched_700", "sched_700", "start_sched_730", "sched_730"),
            at645.map { it.alertId }
        )
        assertTrue(at645[0].isStartAlert)
        assertEquals(baseEpochMillis + 15L * 60_000L, at645[0].triggerAtMillis)
        assertFalse(at645[1].isStartAlert)
        assertEquals(baseEpochMillis + 45L * 60_000L, at645[1].triggerAtMillis)
        assertTrue(at645[2].isStartAlert)
        assertEquals(baseEpochMillis + 45L * 60_000L, at645[2].triggerAtMillis)
        assertFalse(at645[3].isStartAlert)
        assertEquals(baseEpochMillis + 90L * 60_000L, at645[3].triggerAtMillis)

        // If user pauses the running 7:00 AM timer in-app, its OS completion alarm is removed
        // while a manual running 30m timer gets its own exact OS completion trigger.
        val paused700 = ActiveTimerRun(
            runId = "run_700",
            timerId = "t_700",
            label = s700.title,
            totalSeconds = 1800L,
            remainingSeconds = 1200L,
            running = false,
            finished = false,
            scheduleId = s700.id,
            scheduledTimeMinutes = s700.timeMinutes
        )
        val runningManual = ActiveTimerRun(
            runId = "run_manual_30m",
            timerId = "t_manual",
            label = "30 Min Focus",
            totalSeconds = 1800L,
            remainingSeconds = 1800L,
            running = true,
            finished = false,
            targetEndEpochMillis = baseEpochMillis + 1_800_000L
        )
        val afterPause = ScheduledMultiTimerPlanner.computeOsTimerAlarms(
            activeTimers = listOf(paused700, runningManual),
            timeline = timeline,
            autoStartEnabled = true,
            dismissedSlotKeys = emptySet(),
            nowSecondsOfDay = 7L * 3600L + 10L * 60L,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )
        assertEquals(
            listOf("run_manual_30m", "start_sched_730", "sched_730"),
            afterPause.map { it.alertId }
        )
        assertEquals(baseEpochMillis + 1_800_000L, afterPause[0].triggerAtMillis)
        assertTrue(afterPause[1].isStartAlert)
        assertEquals(baseEpochMillis + 20L * 60_000L, afterPause[1].triggerAtMillis)
    }

    @Test
    fun statusBarNotificationSummariesCoverActiveAlarmsRunningTimersAndUpcomingSchedules() {
        val alarms = listOf(
            AlarmItem(id = "a1", label = "Morning Lab", timeMinutes = 7L * 60L + 30L, enabled = true),
            AlarmItem(id = "a2", label = "Wake Up", timeMinutes = 7L * 60L, enabled = true),
            AlarmItem(id = "a3", label = "Disabled", timeMinutes = 6L * 60L + 30L, enabled = false)
        )
        // At 06:45 AM -> soonest enabled alarm is 07:00 AM ("Wake Up")
        val nextAt645 = ScheduledMultiTimerPlanner.findNextUpcomingAlarm(alarms, 6L * 60L + 45L)
        assertEquals("a2", nextAt645?.id)

        // At 07:10 AM -> soonest enabled alarm rolls over to 07:30 AM ("Morning Lab")
        val nextAt710 = ScheduledMultiTimerPlanner.findNextUpcomingAlarm(alarms, 7L * 60L + 10L)
        assertEquals("a1", nextAt710?.id)

        // Running timer produces time-first title & compact status bar chip + live chronometer countdown
        val runningRun = ActiveTimerRun(
            runId = "r1",
            timerId = "t1",
            label = "30m Study",
            totalSeconds = 1800L,
            remainingSeconds = 1200L,
            running = true,
            finished = false,
            targetEndEpochMillis = baseEpochMillis + 1_200_000L
        )
        val runningSummary = ScheduledMultiTimerPlanner.summarizeTimerStatusNotification(
            activeTimers = listOf(runningRun),
            timeline = emptyList(),
            autoStartEnabled = true,
            nowSecondsOfDay = 7L * 3600L,
            nowEpochMillis = baseEpochMillis
        )
        assertNotNull(runningSummary)
        assertEquals("20m • 30m Study", runningSummary?.title)
        assertEquals("20m", runningSummary?.statusChipText)
        assertEquals(true, runningSummary?.isActivelyRunning)
        assertEquals(baseEpochMillis + 1_200_000L, runningSummary?.countdownEndEpochMillis)

        // Sub-minute running timer shows exact seconds chip first
        val subMinuteRun = runningRun.copy(
            remainingSeconds = 42L,
            targetEndEpochMillis = baseEpochMillis + 42_000L
        )
        val subMinuteSummary = ScheduledMultiTimerPlanner.summarizeTimerStatusNotification(
            activeTimers = listOf(subMinuteRun),
            timeline = emptyList(),
            autoStartEnabled = true,
            nowSecondsOfDay = 7L * 3600L,
            nowEpochMillis = baseEpochMillis
        )
        assertEquals("42s • 30m Study", subMinuteSummary?.title)
        assertEquals("42s", subMinuteSummary?.statusChipText)

        // No running timer, but upcoming 7:00 & 7:30 schedule -> shows time first (07:00 AM • Next: ...)
        val timeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = emptyList(),
            schedules = listOf(schedule730(), schedule700()),
            includeUnlinkedSchedules = true,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )
        val upcomingSummary = ScheduledMultiTimerPlanner.summarizeTimerStatusNotification(
            activeTimers = emptyList(),
            timeline = timeline,
            autoStartEnabled = true,
            nowSecondsOfDay = 6L * 3600L + 45L * 60L,
            nowEpochMillis = baseEpochMillis
        )
        assertNotNull(upcomingSummary)
        assertEquals("07:00 AM • Next: Morning Revision", upcomingSummary?.title)
        assertEquals("7:00", upcomingSummary?.statusChipText)
        assertEquals(false, upcomingSummary?.isActivelyRunning)
        assertNull(upcomingSummary?.countdownEndEpochMillis)

        // Nothing active and nothing upcoming -> null (cancels notification)
        val emptySummary = ScheduledMultiTimerPlanner.summarizeTimerStatusNotification(
            activeTimers = emptyList(),
            timeline = emptyList(),
            autoStartEnabled = true,
            nowSecondsOfDay = 23L * 3600L,
            nowEpochMillis = baseEpochMillis
        )
        assertNull(emptySummary)
    }

    @Test
    fun perTagMultiTimerScopesTimelineSavedTimersAndAutoStartSeparately() {
        val dstlTag = CustomTag(id = "dstl_put", name = "DSTL PUT")
        val customTags = listOf(dstlTag)

        val college700 = ScheduleItem(
            id = "sched_college_700",
            title = "College DSA Lecture",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 7L * 60L,
            durationMinutes = 30L,
            enabled = true
        )
        val college730 = ScheduleItem(
            id = "sched_college_730",
            title = "College Lab Prep",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 7L * 60L + 30L,
            durationMinutes = 45L,
            enabled = true
        )
        val vacation700 = ScheduleItem(
            id = "sched_vacation_700",
            title = "Vacation Beach Run",
            tagId = BuiltInTags.VACATION,
            timeMinutes = 7L * 60L,
            durationMinutes = 30L,
            enabled = true
        )
        val dstl700 = ScheduleItem(
            id = "sched_dstl_700",
            title = "DSTL Graph Theory",
            tagId = dstlTag.id,
            timeMinutes = 7L * 60L,
            durationMinutes = 40L,
            enabled = true
        )
        val schedules = listOf(college730, vacation700, dstl700, college700)

        val tCollege730 = TimerItem(
            id = "t_college_730",
            label = college730.title,
            durationSeconds = 45L * 60L,
            fromSchedule = true,
            scheduleId = college730.id,
            groupName = "College"
        )
        val tCollege700 = TimerItem(
            id = "t_college_700",
            label = college700.title,
            durationSeconds = 30L * 60L,
            fromSchedule = true,
            scheduleId = college700.id,
            groupName = "College"
        )
        val tCollegeManual = TimerItem(
            id = "t_college_manual",
            label = "College Quick Quiz",
            durationSeconds = 10L * 60L,
            fromSchedule = false,
            groupName = "College"
        )
        val tVacation700 = TimerItem(
            id = "t_vacation_700",
            label = vacation700.title,
            durationSeconds = 30L * 60L,
            fromSchedule = true,
            scheduleId = vacation700.id,
            groupName = "Vacation"
        )
        val tDstlManual = TimerItem(
            id = "t_dstl_manual",
            label = "DSTL Flashcards",
            durationSeconds = 15L * 60L,
            fromSchedule = false,
            groupName = "DSTL PUT"
        )
        val allTimers = listOf(tCollegeManual, tVacation700, tDstlManual, tCollege730, tCollege700)

        // 1. Tag resolution handles both schedule-linked and groupName-tagged manual timers
        assertEquals(
            BuiltInTags.COLLEGE,
            ScheduledMultiTimerPlanner.resolveTimerTagId(tCollegeManual, schedules, customTags)
        )
        assertEquals(
            dstlTag.id,
            ScheduledMultiTimerPlanner.resolveTimerTagId(tDstlManual, schedules, customTags)
        )

        // 2. College workspace returns ONLY College timers, sorted chronologically (7:00, 7:30, manual)
        val collegeTimers = ScheduledMultiTimerPlanner.filterTimersByTag(
            timers = allTimers,
            schedules = schedules,
            customTags = customTags,
            tagFilter = BuiltInTags.COLLEGE
        )
        assertEquals(listOf("t_college_700", "t_college_730", "t_college_manual"), collegeTimers.map { it.id })

        // 3. Custom tag workspace (DSTL PUT) returns ONLY DSTL PUT timers
        val dstlTimers = ScheduledMultiTimerPlanner.filterTimersByTag(
            timers = allTimers,
            schedules = schedules,
            customTags = customTags,
            tagFilter = dstlTag.id
        )
        assertEquals(listOf("t_dstl_manual"), dstlTimers.map { it.id })

        // 4. College-scoped timeline excludes Vacation & DSTL PUT at 07:00 AM
        val collegeTimeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = allTimers,
            schedules = schedules,
            includeUnlinkedSchedules = true,
            nowEpochMillis = baseEpochMillis,
            todayKey = today,
            tagFilter = BuiltInTags.COLLEGE
        )
        assertEquals(listOf("sched_college_700", "sched_college_730"), collegeTimeline.map { it.scheduleId })
        assertTrue(collegeTimeline.all { it.tagId == BuiltInTags.COLLEGE })

        val at700College = ScheduledMultiTimerPlanner.evaluateAutoTriggers(
            timeline = collegeTimeline,
            activeTimers = emptyList(),
            triggeredSlotKeys = emptySet(),
            dismissedSlotKeys = emptySet(),
            autoStartUnqueuedEntries = true,
            nowSecondsOfDay = 7L * 3600L,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )
        assertEquals(1, at700College.newlyStartedRuns.size)
        assertEquals("sched_college_700", at700College.newlyStartedRuns.first().scheduleId)
        assertEquals(BuiltInTags.COLLEGE, at700College.newlyStartedRuns.first().tagId)

        // 5. All-Tags timeline (tagFilter = null) includes every tag's enabled schedules
        val allTagsTimeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = allTimers,
            schedules = schedules,
            includeUnlinkedSchedules = true,
            nowEpochMillis = baseEpochMillis,
            todayKey = today,
            tagFilter = null,
            customTags = customTags
        )
        assertEquals(4, allTagsTimeline.size)
        assertTrue(allTagsTimeline.any { it.tagId == BuiltInTags.COLLEGE })
        assertTrue(allTagsTimeline.any { it.tagId == BuiltInTags.VACATION })
        assertTrue(allTagsTimeline.any { it.tagId == dstlTag.id })
    }

    @Test
    fun lateAutoStartAndBatchLaunchSkip800And900AndStartFrom1000() {
        val s800 = ScheduleItem(
            id = "sched_800",
            title = "Morning Warmup",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 8L * 60L,
            durationMinutes = 60L,
            enabled = true
        )
        val s900 = ScheduleItem(
            id = "sched_900",
            title = "Lecture 1",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 9L * 60L,
            durationMinutes = 60L,
            enabled = true
        )
        val s1000 = ScheduleItem(
            id = "sched_1000",
            title = "Lecture 2",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 10L * 60L,
            durationMinutes = 45L,
            enabled = true
        )
        val schedules = listOf(s800, s900, s1000)
        val timers = listOf(
            TimerItem(id = "t_800", label = s800.title, durationSeconds = 3600L, fromSchedule = true, scheduleId = s800.id, groupName = "College"),
            TimerItem(id = "t_900", label = s900.title, durationSeconds = 3600L, fromSchedule = true, scheduleId = s900.id, groupName = "College"),
            TimerItem(id = "t_1000", label = s1000.title, durationSeconds = 2700L, fromSchedule = true, scheduleId = s1000.id, groupName = "College")
        )

        val timeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = timers,
            schedules = schedules,
            includeUnlinkedSchedules = true,
            nowEpochMillis = baseEpochMillis,
            todayKey = today,
            tagFilter = BuiltInTags.COLLEGE
        )

        // User enables Auto-Start at 09:15 AM (late for both 08:00 and 09:00, before 10:00)
        val now915 = 9L * 3600L + 15L * 60L
        val minStart915 = now915 - ScheduledMultiTimerPlanner.AUTO_START_GRACE_SECONDS

        // 1. Auto-trigger at 09:15 AM MUST NOT retroactively start 08:00 or 09:00
        val at915 = ScheduledMultiTimerPlanner.evaluateAutoTriggers(
            timeline = timeline,
            activeTimers = emptyList(),
            triggeredSlotKeys = emptySet(),
            dismissedSlotKeys = emptySet(),
            autoStartUnqueuedEntries = true,
            nowSecondsOfDay = now915,
            nowEpochMillis = baseEpochMillis,
            todayKey = today,
            minStartSecondsOfDay = minStart915
        )
        assertTrue(at915.newlyStartedRuns.isEmpty())

        // 2. Display partition places 10:00 AM as #1 upcoming and marks 08:00 & 09:00 as skipped earlier
        val partition = ScheduledMultiTimerPlanner.partitionTimelineForDisplay(
            timeline = timeline,
            activeTimers = emptyList(),
            nowSecondsOfDay = now915,
            minStartSecondsOfDay = minStart915
        )
        assertEquals(listOf("sched_1000"), partition.upcomingOrActive.map { it.scheduleId })
        assertEquals(listOf("sched_800", "sched_900"), partition.skippedEarlierToday.map { it.scheduleId })

        // 3. OS background start & completion alarms ONLY arm 10:00 AM (not 08:00 or 09:00)
        val osAlarms = ScheduledMultiTimerPlanner.computeOsTimerAlarms(
            activeTimers = emptyList(),
            timeline = timeline,
            autoStartEnabled = true,
            dismissedSlotKeys = emptySet(),
            nowSecondsOfDay = now915,
            nowEpochMillis = baseEpochMillis,
            todayKey = today,
            minStartSecondsOfDay = minStart915
        )
        assertEquals(listOf("start_sched_1000", "sched_1000"), osAlarms.map { it.alertId })

        // 4. At 10:00:00 AM -> 10:00 AM auto-starts automatically!
        val at1000 = ScheduledMultiTimerPlanner.evaluateAutoTriggers(
            timeline = timeline,
            activeTimers = emptyList(),
            triggeredSlotKeys = emptySet(),
            dismissedSlotKeys = emptySet(),
            autoStartUnqueuedEntries = true,
            nowSecondsOfDay = 10L * 3600L,
            nowEpochMillis = baseEpochMillis + 2_700_000L,
            todayKey = today,
            minStartSecondsOfDay = minStart915
        )
        assertEquals(1, at1000.newlyStartedRuns.size)
        assertEquals("sched_1000", at1000.newlyStartedRuns.first().scheduleId)

        // 5. Batch launch ("Run / Arm Selected") at 09:15 AM skips 08:00 & 09:00 and ONLY arms 10:00 AM
        val batch = ScheduledMultiTimerPlanner.planBatchLaunch(
            timersToLaunch = timers,
            schedules = schedules,
            existingActiveTimers = emptyList(),
            nowSecondsOfDay = now915,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )
        assertEquals(0, batch.startedNowCount)
        assertEquals(2, batch.skippedPastCount)
        assertEquals(listOf("sched_1000"), batch.armedUpcomingRuns.map { it.scheduleId })
    }

    @Test
    fun scheduleSyncNeverMixesIdenticalTitlesAcrossDifferentTagsAndMatchesCanonicalCustomTagAliases() {
        val dstlTag = CustomTag(id = "tag_firestore_abc", name = "DSTL PUT")
        val customTags = listOf(dstlTag)

        // Both College and DSTL PUT have a schedule titled "Study Block" (AI-imported DSTL PUT uses name alias "dstl put")
        val collegeStudy = ScheduleItem(
            id = "sched_college_study",
            title = "Study Block",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 10L * 60L,
            durationMinutes = 30L,
            enabled = true
        )
        val dstlStudy = ScheduleItem(
            id = "sched_dstl_study",
            title = "Study Block",
            tagId = "dstl put", // AI-pasted name alias instead of Firestore doc ID
            timeMinutes = 10L * 60L,
            durationMinutes = 50L,
            enabled = true
        )
        val schedules = listOf(collegeStudy, dstlStudy)

        val collegeTimer = TimerItem(
            id = "t_college_study",
            label = "Study Block",
            durationSeconds = 30L * 60L,
            fromSchedule = true,
            scheduleId = collegeStudy.id,
            groupName = "College"
        )
        val dstlTimer = TimerItem(
            id = "t_dstl_study",
            label = "Study Block",
            durationSeconds = 50L * 60L,
            fromSchedule = true,
            scheduleId = dstlStudy.id,
            groupName = "DSTL PUT"
        )
        val allTimers = listOf(collegeTimer, dstlTimer)

        // 1. DSTL PUT timeline matches AI-alias "dstl put" schedule, uses canonical ID, and NEVER pulls College's timer/duration
        val dstlTimeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = allTimers,
            schedules = schedules,
            includeUnlinkedSchedules = true,
            nowEpochMillis = baseEpochMillis,
            todayKey = today,
            tagFilter = dstlTag.id,
            customTags = customTags
        )
        assertEquals(1, dstlTimeline.size)
        assertEquals("sched_dstl_study", dstlTimeline.first().scheduleId)
        assertEquals("t_dstl_study", dstlTimeline.first().timerId)
        assertEquals(50L * 60L, dstlTimeline.first().durationSeconds)
        assertEquals(dstlTag.id, dstlTimeline.first().tagId)

        // 2. College timeline ONLY gets College's schedule & timer (30m), never DSTL PUT's 50m timer
        val collegeTimeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = allTimers,
            schedules = schedules,
            includeUnlinkedSchedules = true,
            nowEpochMillis = baseEpochMillis,
            todayKey = today,
            tagFilter = BuiltInTags.COLLEGE,
            customTags = customTags
        )
        assertEquals(1, collegeTimeline.size)
        assertEquals("sched_college_study", collegeTimeline.first().scheduleId)
        assertEquals("t_college_study", collegeTimeline.first().timerId)
        assertEquals(30L * 60L, collegeTimeline.first().durationSeconds)

        // 3. Saved timers filtering is strictly isolated per tag
        assertEquals(
            listOf("t_dstl_study"),
            ScheduledMultiTimerPlanner.filterTimersByTag(allTimers, schedules, customTags, dstlTag.id).map { it.id }
        )
        assertEquals(
            listOf("t_college_study"),
            ScheduledMultiTimerPlanner.filterTimersByTag(allTimers, schedules, customTags, BuiltInTags.COLLEGE).map { it.id }
        )
    }

    @Test
    fun autoTicksElapsedAndSkippedSchedulesWhileRespectingActiveTimersAndManualUncheck() {
        val s800 = ScheduleItem(
            id = "sched_800",
            title = "Morning Prep",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 8L * 60L,
            durationMinutes = 30L, // ends 08:30
            enabled = true
        )
        val s900 = ScheduleItem(
            id = "sched_900",
            title = "Extended Lab",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 9L * 60L,
            durationMinutes = 30L, // ends 09:30, but still actively running via +1m
            enabled = true
        )
        val s915ManuallyUnchecked = ScheduleItem(
            id = "sched_915",
            title = "Redo Notes",
            tagId = BuiltInTags.VACATION,
            timeMinutes = 9L * 60L + 15L,
            durationMinutes = 15L, // ends 09:30, manually unchecked by user
            enabled = true
        )
        val s1000Upcoming = ScheduleItem(
            id = "sched_1000",
            title = "Upcoming Lecture",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 10L * 60L,
            durationMinutes = 45L, // starts 10:00 (still left!)
            enabled = true
        )
        val schedules = listOf(s800, s900, s915ManuallyUnchecked, s1000Upcoming)

        // At 09:35 AM, s900 has an active running timer card (user extended it with +1m)
        val runningS900 = ActiveTimerRun(
            runId = "run_900",
            timerId = "t_900",
            label = s900.title,
            totalSeconds = 1860L,
            remainingSeconds = 60L,
            running = true,
            finished = false,
            scheduleId = s900.id,
            tagId = BuiltInTags.COLLEGE
        )
        val manualUncheckedKey = ScheduledMultiTimerPlanner.slotKey(today, s915ManuallyUnchecked.id, s915ManuallyUnchecked.timeMinutes)

        val elapsedAt935 = ScheduledMultiTimerPlanner.findElapsedSchedulesToAutoTick(
            schedules = schedules,
            activeTimers = listOf(runningS900),
            nowSecondsOfDay = 9L * 3600L + 35L * 60L,
            nowEpochMillis = baseEpochMillis,
            todayKey = today,
            manuallyUncheckedKeys = setOf(manualUncheckedKey)
        )
        // Only s800 is auto-ticked: s900 is still running, s915 was manually unchecked, s1000 is upcoming
        assertEquals(listOf("sched_800"), elapsedAt935.map { it.id })

        // Batch launch at 09:35 AM skips past schedules and reports their exact scheduleIds for auto-ticking
        val timers = listOf(
            TimerItem(id = "t_800", label = s800.title, durationSeconds = 1800L, fromSchedule = true, scheduleId = s800.id, groupName = "College"),
            TimerItem(id = "t_1000", label = s1000Upcoming.title, durationSeconds = 2700L, fromSchedule = true, scheduleId = s1000Upcoming.id, groupName = "College")
        )
        val batch = ScheduledMultiTimerPlanner.planBatchLaunch(
            timersToLaunch = timers,
            schedules = schedules,
            existingActiveTimers = emptyList(),
            nowSecondsOfDay = 9L * 3600L + 35L * 60L,
            nowEpochMillis = baseEpochMillis,
            todayKey = today
        )
        assertEquals(listOf("sched_800"), batch.skippedScheduleIds)
        assertEquals(listOf("sched_1000"), batch.armedUpcomingRuns.map { it.scheduleId })
    }

    @Test
    fun isolatesActiveAutoStartTagAndTurnsOffOtherTagsScheduledTimers() {
        val dsputTag = CustomTag(id = "tag_dsput", name = "DSPUT")
        val customTags = listOf(dsputTag)

        val dsputRunning = ActiveTimerRun(
            runId = "run_dsput",
            timerId = "t_dsput",
            label = "DSPUT Revision",
            totalSeconds = 1800L,
            remainingSeconds = 1200L,
            running = true,
            finished = false,
            scheduleId = "sched_dsput_1",
            tagId = dsputTag.id,
            scheduledTimeMinutes = 10L * 60L,
            waitingForSchedule = false,
            autoStarted = true,
            targetEndEpochMillis = baseEpochMillis + 1_200_000L
        )
        val collegeRunning = ActiveTimerRun(
            runId = "run_college_active",
            timerId = "t_college_1",
            label = "College Lecture",
            totalSeconds = 1800L,
            remainingSeconds = 900L,
            running = true,
            finished = false,
            scheduleId = "sched_college_1",
            tagId = BuiltInTags.COLLEGE,
            scheduledTimeMinutes = 10L * 60L,
            waitingForSchedule = false,
            autoStarted = true,
            targetEndEpochMillis = baseEpochMillis + 900_000L
        )
        val vacationWaiting = ActiveTimerRun(
            runId = "run_vacation_wait",
            timerId = "t_vacation_1",
            label = "Vacation Walk",
            totalSeconds = 1200L,
            remainingSeconds = 1200L,
            running = false,
            finished = false,
            scheduleId = "sched_vacation_1",
            tagId = BuiltInTags.VACATION,
            scheduledTimeMinutes = 10L * 60L,
            waitingForSchedule = true,
            autoStarted = false
        )
        val manualTimer = ActiveTimerRun(
            runId = "run_manual",
            timerId = "t_manual",
            label = "Tea Break",
            totalSeconds = 300L,
            remainingSeconds = 240L,
            running = true,
            finished = false,
            scheduleId = "",
            tagId = BuiltInTags.COLLEGE,
            waitingForSchedule = false,
            autoStarted = false,
            targetEndEpochMillis = baseEpochMillis + 240_000L
        )
        val mixedRuns = listOf(dsputRunning, collegeRunning, vacationWaiting, manualTimer)

        // 1. stripOtherTagsScheduledRuns removes College & Vacation scheduled timers while preserving DSPUT & manual timer
        val (keptForDsput, removedOtherTags) = ScheduledMultiTimerPlanner.stripOtherTagsScheduledRuns(
            activeTimers = mixedRuns,
            keepTagId = dsputTag.id,
            customTags = customTags
        )
        assertEquals(listOf("run_dsput", "run_manual"), keptForDsput.map { it.runId })
        assertEquals(listOf("run_college_active", "run_vacation_wait"), removedOtherTags.map { it.runId })

        // 2. stripTagScheduledRuns stops running/auto-started scheduled timers when Auto-Start is turned OFF for College
        val (keptAfterCollegeOff, removedCollege) = ScheduledMultiTimerPlanner.stripTagScheduledRuns(
            activeTimers = mixedRuns,
            targetTagId = BuiltInTags.COLLEGE,
            customTags = customTags
        )
        assertEquals(listOf("run_college_active"), removedCollege.map { it.runId })
        assertTrue(keptAfterCollegeOff.any { it.runId == "run_manual" })
        assertTrue(keptAfterCollegeOff.any { it.runId == "run_dsput" })

        // 3. evaluateAutoTriggers with isolatedTagId refuses to promote other tags' waitingForSchedule runs
        val dsputWaiting = ActiveTimerRun(
            runId = "run_dsput_wait",
            timerId = "t_dsput_2",
            label = "DSPUT Practice",
            totalSeconds = 1800L,
            remainingSeconds = 1800L,
            running = false,
            finished = false,
            scheduleId = "sched_dsput_2",
            tagId = "DSPUT", // alias matched canonically
            scheduledTimeMinutes = 10L * 60L,
            waitingForSchedule = true
        )
        val isolatedPlan = ScheduledMultiTimerPlanner.evaluateAutoTriggers(
            timeline = emptyList(),
            activeTimers = listOf(vacationWaiting, dsputWaiting),
            triggeredSlotKeys = emptySet(),
            dismissedSlotKeys = emptySet(),
            autoStartUnqueuedEntries = false,
            nowSecondsOfDay = 10L * 3600L,
            nowEpochMillis = baseEpochMillis,
            todayKey = today,
            isolatedTagId = dsputTag.id,
            customTags = customTags
        )
        assertEquals(listOf("run_dsput_wait"), isolatedPlan.newlyStartedRuns.map { it.runId })
        val vacationAfter = isolatedPlan.updatedActiveTimers.first { it.runId == "run_vacation_wait" }
        assertTrue(vacationAfter.waitingForSchedule && !vacationAfter.running)

        // 4. computeOsTimerAlarms with isolatedTagId excludes College & Vacation scheduled alarms and tags DSPUT's alarm
        val dsputSchedule = ScheduleItem(
            id = "sched_dsput_upcoming",
            title = "DSPUT Mock Test",
            tagId = dsputTag.id,
            timeMinutes = 11L * 60L,
            durationMinutes = 30L,
            enabled = true
        )
        val dsputTimeline = ScheduledMultiTimerPlanner.buildScheduledTimeline(
            timers = emptyList(),
            schedules = listOf(dsputSchedule),
            includeUnlinkedSchedules = true,
            nowEpochMillis = baseEpochMillis,
            todayKey = today,
            tagFilter = dsputTag.id,
            customTags = customTags
        )
        val osAlarms = ScheduledMultiTimerPlanner.computeOsTimerAlarms(
            activeTimers = mixedRuns,
            timeline = dsputTimeline,
            autoStartEnabled = true,
            dismissedSlotKeys = emptySet(),
            nowSecondsOfDay = 10L * 3600L,
            nowEpochMillis = baseEpochMillis,
            todayKey = today,
            isolatedTagId = dsputTag.id,
            customTags = customTags
        )
        assertEquals(
            listOf("sched_dsput_1", "run_manual", "start_sched_dsput_upcoming", "sched_dsput_upcoming"),
            osAlarms.map { it.alertId }
        )
        assertEquals(dsputTag.id, osAlarms.first { it.alertId == "sched_dsput_1" }.tagId)
        assertEquals(dsputTag.id, osAlarms.first { it.alertId == "start_sched_dsput_upcoming" }.tagId)
        assertTrue(osAlarms.first { it.alertId == "start_sched_dsput_upcoming" }.isStartAlert)
        assertEquals(dsputTag.id, osAlarms.first { it.alertId == "sched_dsput_upcoming" }.tagId)
        assertEquals("", osAlarms.first { it.alertId == "run_manual" }.tagId)
    }

    @Test
    fun singleTagDisplayStatusAndAlarmCountdownOnlyShowForActiveTag() {
        val dsputTag = CustomTag(id = "tag_dsput", name = "DSPUT")
        val schoolTag = CustomTag(id = "tag_school", name = "School")
        val customTags = listOf(dsputTag, schoolTag)
        val now95530 = 9L * 3600L + 55L * 60L + 30L // 09:55:30 AM

        // 1. When DSPUT is the single active tag, DSPUT shows exact live countdown while College & School show "Stopped"
        assertEquals(
            "Starts in 4m 30s",
            ScheduledMultiTimerPlanner.scheduleDisplayStatus(
                entryTagId = dsputTag.id,
                timeMinutes = 10L * 60L,
                durationSeconds = 1800L,
                nowSecondsOfDay = now95530,
                isRunningNow = false,
                isWaitingCardArmed = false,
                activeAutoStartTagId = dsputTag.id,
                customTags = customTags
            )
        )
        assertEquals(
            "Stopped",
            ScheduledMultiTimerPlanner.scheduleDisplayStatus(
                entryTagId = BuiltInTags.COLLEGE,
                timeMinutes = 10L * 60L,
                durationSeconds = 1800L,
                nowSecondsOfDay = now95530,
                isRunningNow = false,
                isWaitingCardArmed = false,
                activeAutoStartTagId = dsputTag.id,
                customTags = customTags
            )
        )
        assertEquals(
            "Stopped",
            ScheduledMultiTimerPlanner.scheduleDisplayStatus(
                entryTagId = schoolTag.id,
                timeMinutes = 10L * 60L,
                durationSeconds = 1800L,
                nowSecondsOfDay = now95530,
                isRunningNow = false,
                isWaitingCardArmed = false,
                activeAutoStartTagId = dsputTag.id,
                customTags = customTags
            )
        )

        // 2. When ALL tags are off (activeAutoStartTagId = null), every tag shows "Stopped"
        assertEquals(
            "Stopped",
            ScheduledMultiTimerPlanner.scheduleDisplayStatus(
                entryTagId = dsputTag.id,
                timeMinutes = 10L * 60L,
                durationSeconds = 1800L,
                nowSecondsOfDay = now95530,
                isRunningNow = false,
                isWaitingCardArmed = false,
                activeAutoStartTagId = null,
                customTags = customTags
            )
        )

        // 3. Exact hour / minute / second alarm countdown formatting
        assertEquals(
            "Upcoming in 1h 4m 30s",
            ScheduledMultiTimerPlanner.alarmCountdownLabel(11L * 60L, now95530)
        )
        assertEquals(
            "Upcoming in 4m 30s",
            ScheduledMultiTimerPlanner.alarmCountdownLabel(10L * 60L, now95530)
        )
        assertEquals(
            "Upcoming in 30s",
            ScheduledMultiTimerPlanner.alarmCountdownLabel(9L * 60L + 56L, now95530)
        )

        // 4. Single-tag alarm filter keeps ONLY DSPUT + manual alarms and blocks College & School alarms
        val dsputAlarm = AlarmItem(id = "a_dsput", label = "DSPUT", timeMinutes = 600L, tagId = "DSPUT", enabled = true)
        val collegeAlarm = AlarmItem(id = "a_college", label = "College", timeMinutes = 600L, tagId = BuiltInTags.COLLEGE, enabled = true)
        val schoolAlarm = AlarmItem(id = "a_school", label = "School", timeMinutes = 600L, tagId = schoolTag.id, enabled = true)
        val manualAlarm = AlarmItem(id = "a_manual", label = "Wake", timeMinutes = 600L, tagId = "", enabled = true)

        assertTrue(ScheduledMultiTimerPlanner.isAlarmAllowedInSingleTagMode(dsputAlarm, dsputTag.id, customTags))
        assertTrue(ScheduledMultiTimerPlanner.isAlarmAllowedInSingleTagMode(manualAlarm, dsputTag.id, customTags))
        assertFalse(ScheduledMultiTimerPlanner.isAlarmAllowedInSingleTagMode(collegeAlarm, dsputTag.id, customTags))
        assertFalse(ScheduledMultiTimerPlanner.isAlarmAllowedInSingleTagMode(schoolAlarm, dsputTag.id, customTags))
    }
}
