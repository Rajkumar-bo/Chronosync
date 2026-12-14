package com.example

import com.example.data.ActiveTimerRun
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.widget.ChronoWidgetSnapshot
import com.example.widget.ChronoWidgetSnapshotBuilder
import com.example.widget.WidgetDisplayMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChronoWidgetSnapshotBuilderTest {

    @Test
    fun buildSnapshot_prioritizesSoonestLiveRunningTimerOverUpcomingClass() {
        val nowEpoch = 1_750_000_000_000L
        val schedules = listOf(
            ScheduleItem(
                id = "s1",
                title = "Operating Systems",
                tagId = BuiltInTags.COLLEGE,
                timeMinutes = 600L, // 10:00 AM
                durationMinutes = 50L,
                enabled = true
            )
        )
        val timers = listOf(
            ActiveTimerRun(
                runId = "r1",
                timerId = "t1",
                label = "Deep Focus Block",
                totalSeconds = 1800L,
                remainingSeconds = 900L,
                running = true,
                targetEndEpochMillis = nowEpoch + 900_000L
            ),
            ActiveTimerRun(
                runId = "r2",
                timerId = "t2",
                label = "Quick Review",
                totalSeconds = 600L,
                remainingSeconds = 300L,
                running = true,
                targetEndEpochMillis = nowEpoch + 300_000L
            )
        )

        val snapshot = ChronoWidgetSnapshotBuilder.buildSnapshot(
            schedules = schedules,
            activeTimers = timers,
            customTags = emptyList(),
            nowEpochMillis = nowEpoch,
            nowMinutesOfDay = 570L, // 9:30 AM
            todayKey = "2026-12-14"
        )

        assertEquals(WidgetDisplayMode.LIVE_TIMER, snapshot.mode)
        assertEquals("Quick Review", snapshot.primaryTitle)
        assertEquals(nowEpoch + 300_000L, snapshot.countdownTargetEpochMillis)
        assertEquals(ChronoWidgetSnapshot.TAB_CLOCK, snapshot.openTabKey)
        assertTrue(snapshot.badgeLabel.contains("2 TIMERS"))
        assertTrue(snapshot.nextUpFooter.contains("Operating Systems"))
    }

    @Test
    fun buildSnapshot_showsPausedTimerWhenNoTimerIsRunning() {
        val nowEpoch = 1_750_000_000_000L
        val timers = listOf(
            ActiveTimerRun(
                runId = "r1",
                timerId = "t1",
                label = "Algorithms Sprint",
                totalSeconds = 1500L,
                remainingSeconds = 745L,
                running = false
            )
        )

        val snapshot = ChronoWidgetSnapshotBuilder.buildSnapshot(
            schedules = emptyList(),
            activeTimers = timers,
            customTags = emptyList(),
            nowEpochMillis = nowEpoch,
            nowMinutesOfDay = 600L,
            todayKey = "2026-12-14"
        )

        assertEquals(WidgetDisplayMode.PAUSED_TIMER, snapshot.mode)
        assertEquals("Algorithms Sprint", snapshot.primaryTitle)
        assertEquals("TIMER PAUSED", snapshot.badgeLabel)
        assertNull(snapshot.countdownTargetEpochMillis)
        assertEquals("12:25", snapshot.staticTimeDisplay)
        assertEquals(ChronoWidgetSnapshot.TAB_CLOCK, snapshot.openTabKey)
    }

    @Test
    fun buildSnapshot_showsNextUpcomingUncompletedClassTodayAndSkipsCompleted() {
        val nowEpoch = 1_750_000_000_000L
        val customTags = listOf(
            CustomTag(id = "tag_lab", name = "Robotics Lab", colorName = "Cyan")
        )
        val schedules = listOf(
            ScheduleItem(
                id = "done_class",
                title = "Morning Lecture",
                tagId = BuiltInTags.COLLEGE,
                timeMinutes = 570L, // 9:30 AM (already completed today)
                durationMinutes = 45L,
                enabled = true,
                completedDate = "2026-12-14"
            ),
            ScheduleItem(
                id = "next_class",
                title = "Sensors Workshop",
                tagId = "tag_lab",
                timeMinutes = 615L, // 10:15 AM
                durationMinutes = 60L,
                enabled = true
            ),
            ScheduleItem(
                id = "later_class",
                title = "Physics Seminar",
                tagId = BuiltInTags.COLLEGE,
                timeMinutes = 720L, // 12:00 PM
                durationMinutes = 50L,
                enabled = true
            )
        )

        val snapshot = ChronoWidgetSnapshotBuilder.buildSnapshot(
            schedules = schedules,
            activeTimers = emptyList(),
            customTags = customTags,
            nowEpochMillis = nowEpoch,
            nowMinutesOfDay = 570L, // 9:30 AM
            todayKey = "2026-12-14"
        )

        assertEquals(WidgetDisplayMode.UPCOMING_CLASS, snapshot.mode)
        assertEquals("Sensors Workshop", snapshot.primaryTitle)
        assertEquals("NEXT • ROBOTICS LAB", snapshot.badgeLabel)
        assertEquals("10:15 AM", snapshot.staticTimeDisplay)
        assertTrue(snapshot.secondarySubtitle.contains("In 45m"))
        assertTrue(snapshot.secondarySubtitle.contains("60m"))
        assertTrue(snapshot.nextUpFooter.contains("Physics Seminar"))
        assertEquals(ChronoWidgetSnapshot.TAB_SCHEDULES, snapshot.openTabKey)
    }

    @Test
    fun buildSnapshot_wrapsToTomorrowWhenAllTodayClassesHavePassed() {
        val nowEpoch = 1_750_000_000_000L
        val schedules = listOf(
            ScheduleItem(
                id = "early_class",
                title = "Calculus I",
                tagId = BuiltInTags.COLLEGE,
                timeMinutes = 510L, // 8:30 AM
                durationMinutes = 50L,
                enabled = true
            )
        )

        val snapshot = ChronoWidgetSnapshotBuilder.buildSnapshot(
            schedules = schedules,
            activeTimers = emptyList(),
            customTags = emptyList(),
            nowEpochMillis = nowEpoch,
            nowMinutesOfDay = 1320L, // 10:00 PM
            todayKey = "2026-12-14"
        )

        assertEquals(WidgetDisplayMode.UPCOMING_CLASS, snapshot.mode)
        assertEquals("Calculus I", snapshot.primaryTitle)
        assertEquals("08:30 AM", snapshot.staticTimeDisplay)
        assertTrue(snapshot.secondarySubtitle.contains("Tomorrow"))
    }

    @Test
    fun buildSnapshot_returnsEmptyStateWhenNoSchedulesOrTimersExist() {
        val snapshot = ChronoWidgetSnapshotBuilder.buildSnapshot(
            schedules = emptyList(),
            activeTimers = emptyList(),
            customTags = emptyList(),
            nowEpochMillis = 1_750_000_000_000L,
            nowMinutesOfDay = 600L,
            todayKey = "2026-12-14"
        )

        assertEquals(WidgetDisplayMode.EMPTY, snapshot.mode)
        assertEquals("All Clear", snapshot.primaryTitle)
        assertNotNull(snapshot.contentSignature())
    }
}
