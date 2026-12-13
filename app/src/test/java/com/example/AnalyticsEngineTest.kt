package com.example

import com.example.analytics.AnalyticsEngine
import com.example.analytics.AttendanceHealthBand
import com.example.analytics.DailyAnalyticsRecord
import com.example.analytics.TagDailyRecord
import com.example.data.ActiveTimerRun
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyticsEngineTest {

    private fun sampleSchedule(
        id: String,
        title: String,
        tagId: String,
        timeMinutes: Long,
        durationMinutes: Long,
        completedDate: String = "",
        enabled: Boolean = true
    ) = ScheduleItem(
        id = id,
        title = title,
        tagId = tagId,
        timeMinutes = timeMinutes,
        durationMinutes = durationMinutes,
        completedDate = completedDate,
        enabled = enabled
    )

    @Test
    fun computesStudyTimeDistributionByTagAndTimeOfDay() {
        val today = "2026-12-13"
        val customTags = listOf(CustomTag(id = "exam_prep", name = "Exam Prep", colorName = "Emerald"))
        val schedules = listOf(
            sampleSchedule("s1", "Calculus", BuiltInTags.COLLEGE, 540L, 60L, completedDate = today), // 9:00 AM Morning
            sampleSchedule("s2", "Physics Lab", BuiltInTags.COLLEGE, 840L, 120L, completedDate = ""), // 2:00 PM Afternoon
            sampleSchedule("s3", "DSA Revision", "exam_prep", 1140L, 60L, completedDate = today),      // 7:00 PM Evening
            sampleSchedule("s4", "Night Reading", BuiltInTags.VACATION, 1320L, 60L, completedDate = "") // 10:00 PM Night
        )

        val snapshot = AnalyticsEngine.computeSnapshot(
            schedules = schedules,
            customTags = customTags,
            activeTimers = emptyList(),
            historyByDate = emptyMap(),
            todayKey = today
        )

        assertEquals(300L, snapshot.totalPlannedMinutesToday)
        assertEquals(120L, snapshot.completedStudyMinutesToday)
        assertEquals(50f, snapshot.todayAttendancePercent, 0.01f)
        assertEquals(2, snapshot.todayAttendedCount)
        assertEquals(4, snapshot.todayTotalCount)

        // Category shares: College = 180/300 (60%), Exam Prep = 60/300 (20%), Vacation = 60/300 (20%)
        val collegeSlice = snapshot.categoryDistribution.first { it.tagId == BuiltInTags.COLLEGE }
        assertEquals(180L, collegeSlice.plannedMinutes)
        assertEquals(60f, collegeSlice.sharePercent, 0.01f)

        val examSlice = snapshot.categoryDistribution.first { it.tagId == "exam_prep" }
        assertEquals("Exam Prep", examSlice.tagName)
        assertEquals(20f, examSlice.sharePercent, 0.01f)

        // Time of day buckets: Morning 60m, Afternoon 120m, Evening 60m, Night 60m
        assertEquals(60L, snapshot.timeOfDayDistribution.first { it.id == "morning" }.plannedMinutes)
        assertEquals(120L, snapshot.timeOfDayDistribution.first { it.id == "afternoon" }.plannedMinutes)
        assertEquals(60L, snapshot.timeOfDayDistribution.first { it.id == "evening" }.plannedMinutes)
        assertEquals(60L, snapshot.timeOfDayDistribution.first { it.id == "night" }.plannedMinutes)
    }

    @Test
    fun aggregatesMultiDayAttendanceAndHealthBands() {
        val today = "2026-12-13"
        val yesterday = "2026-12-12"
        val schedules = listOf(
            sampleSchedule("c1", "Algorithms", BuiltInTags.COLLEGE, 600L, 60L, completedDate = today),
            sampleSchedule("c2", "DBMS", BuiltInTags.COLLEGE, 720L, 60L, completedDate = today)
        )
        val history = mapOf(
            yesterday to DailyAnalyticsRecord(
                dateKey = yesterday,
                attendedCount = 1,
                totalCount = 2,
                plannedMinutes = 120L,
                completedMinutes = 60L,
                tagBreakdown = mapOf(
                    BuiltInTags.COLLEGE to TagDailyRecord(BuiltInTags.COLLEGE, 1, 2, 120L, 60L)
                ),
                attendedScheduleIds = setOf("c1"),
                scheduledIds = setOf("c1", "c2")
            )
        )

        val snapshot = AnalyticsEngine.computeSnapshot(
            schedules = schedules,
            customTags = emptyList(),
            activeTimers = listOf(
                ActiveTimerRun(
                    runId = "r1",
                    timerId = "t1",
                    label = "Algorithms Focus",
                    tagId = BuiltInTags.COLLEGE,
                    totalSeconds = 3600L,
                    remainingSeconds = 2400L, // 20 mins elapsed
                    running = true
                )
            ),
            historyByDate = history,
            todayKey = today
        )

        // Yesterday 1/2 + Today 2/2 = 3/4 = 75% (HEALTHY)
        assertEquals(3, snapshot.overallAttendedSessions)
        assertEquals(4, snapshot.overallTotalSessions)
        assertEquals(75f, snapshot.overallAttendancePercent, 0.01f)
        assertEquals(AttendanceHealthBand.HEALTHY, snapshot.overallHealthBand)
        assertEquals(2, snapshot.streakDays)
        assertEquals(20L, snapshot.activeTimerFocusMinutes)

        // Per-subject: c1 attended 2/2 (100%), c2 attended 1/2 (50%)
        val c1 = snapshot.subjectAttendance.first { it.schedule.id == "c1" }
        val c2 = snapshot.subjectAttendance.first { it.schedule.id == "c2" }
        assertEquals(100f, c1.percentage, 0.01f)
        assertEquals(50f, c2.percentage, 0.01f)

        // 7-day trend always has 7 points ending on today
        assertEquals(7, snapshot.sevenDayTrend.size)
        assertTrue(snapshot.sevenDayTrend.last().isToday)
        assertEquals(100f, snapshot.sevenDayTrend.last().attendancePercent, 0.01f)
        assertEquals(50f, snapshot.sevenDayTrend[5].attendancePercent, 0.01f)
    }

    @Test
    fun filtersCorrectlyBySelectedTag() {
        val today = "2026-12-13"
        val schedules = listOf(
            sampleSchedule("s1", "Math", BuiltInTags.COLLEGE, 540L, 60L, completedDate = today),
            sampleSchedule("s2", "Beach Walk", BuiltInTags.VACATION, 1080L, 90L, completedDate = "")
        )

        val collegeOnly = AnalyticsEngine.computeSnapshot(
            schedules = schedules,
            customTags = emptyList(),
            activeTimers = emptyList(),
            historyByDate = emptyMap(),
            todayKey = today,
            filterTagId = BuiltInTags.COLLEGE
        )

        assertEquals(1, collegeOnly.todayTotalCount)
        assertEquals(100f, collegeOnly.overallAttendancePercent, 0.01f)
        assertEquals(60L, collegeOnly.totalPlannedMinutesToday)
        assertEquals(1, collegeOnly.subjectAttendance.size)
        assertEquals("Math", collegeOnly.subjectAttendance.first().schedule.title)
    }

}
