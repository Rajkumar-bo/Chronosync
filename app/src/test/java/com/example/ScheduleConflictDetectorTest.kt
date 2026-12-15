package com.example

import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.viewmodel.AiConflictMove
import com.example.viewmodel.ConflictSeverity
import com.example.viewmodel.ScheduleConflictDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleConflictDetectorTest {

    @Test
    fun detectConflicts_ignoresAdjacentBackToBackAndDisabledSchedules() {
        val schedules = listOf(
            ScheduleItem(
                id = "c1",
                title = "Data Structures",
                tagId = BuiltInTags.COLLEGE,
                timeMinutes = 540L, // 9:00 AM - 10:00 AM
                durationMinutes = 60L,
                enabled = true
            ),
            ScheduleItem(
                id = "c2",
                title = "Operating Systems",
                tagId = BuiltInTags.COLLEGE,
                timeMinutes = 600L, // 10:00 AM - 11:00 AM (adjacent, zero overlap)
                durationMinutes = 60L,
                enabled = true
            ),
            ScheduleItem(
                id = "c3",
                title = "Disabled Overlap",
                tagId = BuiltInTags.COLLEGE,
                timeMinutes = 555L, // Would overlap c1 if enabled
                durationMinutes = 45L,
                enabled = false
            )
        )

        val report = ScheduleConflictDetector.detectConflicts(schedules)

        assertFalse(report.hasConflicts)
        assertTrue(report.conflicts.isEmpty())
        assertTrue(report.conflictingScheduleIds.isEmpty())
    }

    @Test
    fun detectConflicts_flagsPartialFullContainmentAndMinorOverlapsWithSeverities() {
        val customTags = listOf(CustomTag(id = "tag_lab", name = "Lab", colorName = "Cyan"))
        val schedules = listOf(
            ScheduleItem(
                id = "s1",
                title = "Physics Lecture",
                tagId = BuiltInTags.COLLEGE,
                timeMinutes = 540L, // 9:00 AM - 10:00 AM
                durationMinutes = 60L,
                enabled = true
            ),
            ScheduleItem(
                id = "s2",
                title = "Quick Standup",
                tagId = "tag_lab",
                timeMinutes = 555L, // 9:15 AM - 9:30 AM (fully contained -> SEVERE, different tag)
                durationMinutes = 15L,
                enabled = true
            ),
            ScheduleItem(
                id = "s3",
                title = "Math Tutorial",
                tagId = BuiltInTags.COLLEGE,
                timeMinutes = 597L, // 9:57 AM - 10:45 AM (3m overlap with s1 -> TIGHT_OVERLAP, same tag)
                durationMinutes = 48L,
                enabled = true
            )
        )

        val report = ScheduleConflictDetector.detectConflicts(schedules, customTags)

        assertTrue(report.hasConflicts)
        assertEquals(2, report.conflicts.size)

        val severePair = report.conflicts.first { it.second.id == "s2" }
        assertEquals(15L, severePair.overlapMinutes)
        assertEquals(ConflictSeverity.SEVERE, severePair.severity)
        assertFalse(severePair.sameTag)

        val tightPair = report.conflicts.first { it.second.id == "s3" }
        assertEquals(3L, tightPair.overlapMinutes)
        assertEquals(ConflictSeverity.TIGHT_OVERLAP, tightPair.severity)
        assertTrue(tightPair.sameTag)

        assertEquals(setOf("s1", "s2", "s3"), report.conflictingScheduleIds)
        assertEquals(15L, report.overlapMinutesByScheduleId["s1"])
        assertEquals(15L, report.overlapMinutesByScheduleId["s2"])
        assertEquals(3L, report.overlapMinutesByScheduleId["s3"])
    }

    @Test
    fun computeFreeGaps_mergesBusyIntervalsAndReturnsUsableWindows() {
        val schedules = listOf(
            ScheduleItem(
                id = "a1",
                title = "Morning Class",
                timeMinutes = 540L, // 9:00 AM - 10:30 AM
                durationMinutes = 90L,
                enabled = true
            ),
            ScheduleItem(
                id = "a2",
                title = "Overlapping Seminar",
                timeMinutes = 600L, // 10:00 AM - 11:00 AM
                durationMinutes = 60L,
                enabled = true
            ),
            ScheduleItem(
                id = "a3",
                title = "Afternoon Lab",
                timeMinutes = 840L, // 2:00 PM - 4:00 PM
                durationMinutes = 120L,
                enabled = true
            )
        )

        val gaps = ScheduleConflictDetector.computeFreeGaps(
            activeSchedules = schedules,
            windowStartMinutes = 480L, // 8:00 AM
            windowEndMinutes = 1080L   // 6:00 PM
        )

        assertEquals(3, gaps.size)
        // 8:00 AM - 9:00 AM (60m)
        assertEquals(480L, gaps[0].startMinutes)
        assertEquals(540L, gaps[0].endMinutes)
        assertEquals(60L, gaps[0].durationMinutes)
        // 11:00 AM - 2:00 PM (180m)
        assertEquals(660L, gaps[1].startMinutes)
        assertEquals(840L, gaps[1].endMinutes)
        assertEquals(180L, gaps[1].durationMinutes)
        // 4:00 PM - 6:00 PM (120m)
        assertEquals(960L, gaps[2].startMinutes)
        assertEquals(1080L, gaps[2].endMinutes)
        assertEquals(120L, gaps[2].durationMinutes)
    }

    @Test
    fun simulateMovesConflictCount_verifiesOverlapElimination() {
        val schedules = listOf(
            ScheduleItem(
                id = "lecture",
                title = "Algorithms Lecture",
                timeMinutes = 600L, // 10:00 AM - 11:00 AM
                durationMinutes = 60L,
                enabled = true
            ),
            ScheduleItem(
                id = "study",
                title = "Self Study Sprint",
                timeMinutes = 630L, // 10:30 AM - 11:30 AM (30m overlap)
                durationMinutes = 60L,
                enabled = true
            )
        )

        assertEquals(1, ScheduleConflictDetector.detectConflicts(schedules).conflicts.size)

        // Move "study" to 11:10 AM (670m) -> 0 conflicts remain
        val resolvingMoves = listOf(
            AiConflictMove(
                scheduleId = "study",
                scheduleTitle = "Self Study Sprint",
                originalTimeMinutes = 630L,
                suggestedTimeMinutes = 670L,
                durationMinutes = 60L,
                reason = "Move after lecture with 10m ergonomic break"
            )
        )
        assertEquals(
            0,
            ScheduleConflictDetector.simulateMovesConflictCount(schedules, resolvingMoves)
        )

        // Move "study" to 10:15 AM (615m) -> still 1 conflict
        val stillConflictingMoves = listOf(
            AiConflictMove(
                scheduleId = "study",
                scheduleTitle = "Self Study Sprint",
                originalTimeMinutes = 630L,
                suggestedTimeMinutes = 615L,
                durationMinutes = 60L,
                reason = "Still overlaps lecture"
            )
        )
        assertEquals(
            1,
            ScheduleConflictDetector.simulateMovesConflictCount(schedules, stillConflictingMoves)
        )
    }
}
