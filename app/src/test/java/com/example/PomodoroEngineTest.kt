package com.example

import com.example.data.ActiveTimerRun
import com.example.data.BuiltInTags
import com.example.data.ScheduleItem
import com.example.viewmodel.PomodoroPhase
import com.example.viewmodel.PomodoroPlanner
import com.example.viewmodel.PomodoroPreset
import com.example.viewmodel.PomodoroSessionState
import com.example.widget.ChronoWidgetSnapshot
import com.example.widget.ChronoWidgetSnapshotBuilder
import com.example.widget.WidgetDisplayMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PomodoroEngineTest {

    @Test
    fun pickRecommendedClass_prefersInProgressThenUpcoming() {
        val morning = ScheduleItem(
            id = "s_morning",
            title = "Linear Algebra",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 540L, // 9:00 AM
            durationMinutes = 60L,
            enabled = true
        )
        val afternoon = ScheduleItem(
            id = "s_afternoon",
            title = "Operating Systems",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 840L, // 2:00 PM
            durationMinutes = 50L,
            enabled = true
        )

        val pickedInProgress = PomodoroPlanner.pickRecommendedClass(
            schedules = listOf(morning, afternoon),
            selectedTagId = BuiltInTags.COLLEGE,
            nowMinutesOfDay = 560L, // 9:20 AM inside 9:00-10:00
            todayKey = "2026-12-15"
        )
        assertEquals("s_morning", pickedInProgress?.id)

        val pickedUpcoming = PomodoroPlanner.pickRecommendedClass(
            schedules = listOf(morning, afternoon),
            selectedTagId = BuiltInTags.COLLEGE,
            nowMinutesOfDay = 660L, // 11:00 AM
            todayKey = "2026-12-15"
        )
        assertEquals("s_afternoon", pickedUpcoming?.id)
    }

    @Test
    fun computeClassFitSpec_respectsHealthLimitAndBreakMinutes() {
        val shortClass = PomodoroPlanner.computeClassFitSpec(
            classDurationMinutes = 25L,
            maxContinuousStudyMinutes = 30,
            stretchBreakMinutes = 5
        )
        assertEquals(25, shortClass.focusMinutes)
        assertEquals(5, shortClass.shortBreakMinutes)
        assertEquals(2, shortClass.cyclesInSet)

        val longClass = PomodoroPlanner.computeClassFitSpec(
            classDurationMinutes = 90L,
            maxContinuousStudyMinutes = 30,
            stretchBreakMinutes = 7
        )
        assertTrue(longClass.focusMinutes <= 30)
        assertEquals(7, longClass.shortBreakMinutes)
        assertEquals(3, longClass.cyclesInSet)
    }

    @Test
    fun tick_transitionsFocusToStretchBreakThenNextFocusAndLongBreak() {
        val now = 1_750_000_000_000L
        val classItem = ScheduleItem(
            id = "os_1",
            title = "Systems Lab",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 600L,
            durationMinutes = 50L,
            enabled = true
        )
        var state = PomodoroPlanner.bindToClass(
            current = PomodoroSessionState(),
            classItem = classItem,
            preset = PomodoroPreset.CLASSIC_25_5,
            autoStart = true,
            nowEpochMillis = now
        ).copy(totalCyclesInSet = 2, cycleIndex = 1)

        // Advance right past end of Focus #1
        val (afterFocus1, finished1) = PomodoroPlanner.tick(
            current = state,
            nowEpochMillis = now + 25L * 60_000L + 500L
        )
        assertEquals(PomodoroPhase.FOCUS, finished1)
        assertEquals(PomodoroPhase.SHORT_BREAK, afterFocus1.phase)
        assertEquals(1, afterFocus1.completedFocusSessionsToday)
        assertEquals(25, afterFocus1.completedFocusMinutesToday)

        // Advance past Short Break -> Cycle #2 Focus
        val startedBreak = PomodoroPlanner.toggleStartPause(afterFocus1, nowEpochMillis = now)
        val (afterBreak1, finishedBreak) = PomodoroPlanner.tick(
            current = startedBreak,
            nowEpochMillis = now + 5L * 60_000L + 500L
        )
        assertEquals(PomodoroPhase.SHORT_BREAK, finishedBreak)
        assertEquals(PomodoroPhase.FOCUS, afterBreak1.phase)
        assertEquals(2, afterBreak1.cycleIndex)

        // Advance past Final Cycle Focus -> Long Break
        val startedFocus2 = PomodoroPlanner.toggleStartPause(afterBreak1, nowEpochMillis = now)
        val (afterFocus2, finishedFocus2) = PomodoroPlanner.tick(
            current = startedFocus2,
            nowEpochMillis = now + 25L * 60_000L + 500L
        )
        assertEquals(PomodoroPhase.FOCUS, finishedFocus2)
        assertEquals(PomodoroPhase.LONG_BREAK, afterFocus2.phase)
        assertEquals(2, afterFocus2.completedFocusSessionsToday)
    }

    @Test
    fun widgetSnapshot_showsRunningOrPausedPomodoroWhenActive() {
        val nowEpoch = 1_750_000_000_000L
        val classItem = ScheduleItem(
            id = "c1",
            title = "Physics 201",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 700L,
            durationMinutes = 60L,
            enabled = true
        )
        val runningPomodoro = PomodoroPlanner.bindToClass(
            current = PomodoroSessionState(),
            classItem = classItem,
            preset = PomodoroPreset.CLASSIC_25_5,
            autoStart = true,
            nowEpochMillis = nowEpoch
        )

        val liveSnap = ChronoWidgetSnapshotBuilder.buildSnapshot(
            schedules = listOf(classItem),
            activeTimers = emptyList<ActiveTimerRun>(),
            customTags = emptyList(),
            nowEpochMillis = nowEpoch,
            nowMinutesOfDay = 680L,
            todayKey = "2026-12-15",
            pomodoroState = runningPomodoro
        )
        assertEquals(WidgetDisplayMode.LIVE_TIMER, liveSnap.mode)
        assertTrue(liveSnap.badgeLabel.contains("POMODORO"))
        assertEquals("Physics 201", liveSnap.primaryTitle)
        assertNotNull(liveSnap.countdownTargetEpochMillis)
        assertEquals(ChronoWidgetSnapshot.TAB_CLOCK, liveSnap.openTabKey)

        // Paused after partial progress -> still shown on widget
        val pausedPomodoro = runningPomodoro.copy(
            running = false,
            remainingSeconds = 900L,
            targetEndEpochMillis = null
        )
        val pausedSnap = ChronoWidgetSnapshotBuilder.buildSnapshot(
            schedules = listOf(classItem),
            activeTimers = emptyList(),
            customTags = emptyList(),
            nowEpochMillis = nowEpoch,
            nowMinutesOfDay = 680L,
            todayKey = "2026-12-15",
            pomodoroState = pausedPomodoro
        )
        assertEquals(WidgetDisplayMode.PAUSED_TIMER, pausedSnap.mode)
        assertTrue(pausedSnap.badgeLabel.contains("POMODORO PAUSED"))
        assertNull(pausedSnap.countdownTargetEpochMillis)
        assertEquals("15:00", pausedSnap.staticTimeDisplay)
    }
}
