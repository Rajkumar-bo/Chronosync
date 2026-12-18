package com.example

import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.viewmodel.ScheduleChangeHistoryEntry
import com.example.viewmodel.ScheduleChangeHistoryPlanner
import com.example.viewmodel.ScheduleChangeType
import com.example.viewmodel.ScheduleSnapshotRecord
import com.example.viewmodel.SkippedClassHealthyShifter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkippedClassHealthyShifterTest {

    @Test
    fun `shifts skipped custom tag classes around fixed classes and splits with stretch breaks`() {
        val customTag = CustomTag(id = "custom_neet", name = "NEET Prep")
        val skippedBio = ScheduleItem(
            id = "bio_1",
            title = "Biology Revision",
            tagId = customTag.id,
            timeMinutes = 540L, // 9:00 AM
            durationMinutes = 65L,
            enabled = true
        )
        val fixedEveningClass = ScheduleItem(
            id = "chem_fixed",
            title = "Live Chemistry Lab",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 1040L, // 5:20 PM - 6:05 PM
            durationMinutes = 45L,
            enabled = true
        )

        val plan = SkippedClassHealthyShifter.planHealthyShift(
            allSchedules = listOf(skippedBio, fixedEveningClass),
            selectedSkippedIds = setOf("bio_1"),
            anchorStartMinutes = 1020L, // 5:00 PM
            maxContinuousMinutes = 30,
            stretchBreakMinutes = 5,
            dailySittingCapMinutes = 240,
            enforceDailyCap = true
        )

        // 65m splits into 30m + 30m + 5m -> small <10m tail rebalances last pair to 18m + 17m -> chunks: [30, 18, 17]
        assertEquals(3, plan.slots.size)
        assertEquals(1, plan.splitClassCount)
        assertEquals(0, plan.deferredCount)
        assertTrue(plan.slots.all { !it.deferredOverDailyCap })

        // First 30m block collides with fixed 5:20 PM (1040) -> automatically jumps to 6:05 PM (1085)
        val part1 = plan.slots[0]
        assertEquals("Biology Revision (Part 1/3)", part1.resultingTitle)
        assertEquals(1085L, part1.shiftedStartMinutes)
        assertEquals(30L, part1.shiftedDurationMinutes)
        assertTrue(part1.isPrimaryReplacement)
        assertEquals(5, part1.stretchBreakAfterMinutes)

        // Second block starts after 5m mandatory stretch break: 1085 + 30 + 5 = 1120
        val part2 = plan.slots[1]
        assertEquals("Biology Revision (Part 2/3)", part2.resultingTitle)
        assertEquals(1120L, part2.shiftedStartMinutes)
        assertEquals(18L, part2.shiftedDurationMinutes)
        assertFalse(part2.isPrimaryReplacement)
        assertEquals(5, part2.stretchBreakAfterMinutes)

        // Third block starts after 5m mandatory stretch break: 1120 + 18 + 5 = 1143
        val part3 = plan.slots[2]
        assertEquals("Biology Revision (Part 3/3)", part3.resultingTitle)
        assertEquals(1143L, part3.shiftedStartMinutes)
        assertEquals(17L, part3.shiftedDurationMinutes)
        assertEquals(2, plan.stretchBreakCount)
        assertEquals(10, plan.totalStretchMinutes)
        assertEquals(110, plan.projectedDailySittingMinutes) // 45m fixed + 65m shifted
    }

    @Test
    fun `enforces daily healthy sitting cap and defers overflow blocks safely`() {
        val fixedDayClasses = listOf(
            ScheduleItem(id = "f1", title = "Morning Lecture", tagId = BuiltInTags.COLLEGE, timeMinutes = 540L, durationMinutes = 90L, enabled = true),
            ScheduleItem(id = "f2", title = "Afternoon Seminar", tagId = BuiltInTags.COLLEGE, timeMinutes = 780L, durationMinutes = 60L, enabled = true)
        )
        val skippedCustom = ScheduleItem(
            id = "c1",
            title = "Tuition Mock Test",
            tagId = "custom_tuition",
            timeMinutes = 660L,
            durationMinutes = 60L,
            enabled = true
        )

        // Daily sitting cap = 180m; existing fixed = 150m; remaining healthy daily budget = 30m!
        val plan = SkippedClassHealthyShifter.planHealthyShift(
            allSchedules = fixedDayClasses + skippedCustom,
            selectedSkippedIds = setOf("c1"),
            anchorStartMinutes = 1020L, // 5:00 PM
            maxContinuousMinutes = 30,
            stretchBreakMinutes = 5,
            dailySittingCapMinutes = 180,
            enforceDailyCap = true
        )

        assertEquals(2, plan.slots.size)
        assertEquals(150, plan.existingSeatedTodayMinutes)
        assertEquals(30, plan.shiftedSittingMinutesToday)
        assertEquals(180, plan.projectedDailySittingMinutes)
        assertEquals(1, plan.scheduledTodayCount)
        assertEquals(1, plan.deferredCount)

        assertFalse(plan.slots[0].deferredOverDailyCap)
        assertEquals(1020L, plan.slots[0].shiftedStartMinutes)
        assertTrue(plan.slots[1].deferredOverDailyCap)
        assertTrue(plan.slots[1].deferralReason.contains("180m"))
    }

    @Test
    fun `suggestMissedTodayIds filters by custom tag when provided`() {
        val list = listOf(
            ScheduleItem(id = "m1", title = "Early Class", tagId = "custom_a", timeMinutes = 480L, completedDate = ""),
            ScheduleItem(id = "m2", title = "Done Class", tagId = "custom_a", timeMinutes = 500L, completedDate = "2026-12-18"),
            ScheduleItem(id = "m3", title = "Evening Class", tagId = "custom_a", timeMinutes = 1200L, completedDate = ""),
            ScheduleItem(id = "m4", title = "Other Tag", tagId = "custom_b", timeMinutes = 480L, completedDate = "")
        )

        val pickedA = SkippedClassHealthyShifter.suggestMissedTodayIds(
            schedules = list,
            nowMinutes = 900L,
            todayKey = "2026-12-18",
            tagFilterId = "custom_a"
        )
        assertEquals(setOf("m1"), pickedA)

        val pickedAll = SkippedClassHealthyShifter.suggestMissedTodayIds(
            schedules = list,
            nowMinutes = 900L,
            todayKey = "2026-12-18",
            tagFilterId = null
        )
        assertEquals(setOf("m1", "m4"), pickedAll)
    }

    @Test
    fun `restoring healthy shift snapshot updates original item and removes extra split segments`() {
        val orig = ScheduleSnapshotRecord(id = "s1", title = "Physics", timeMinutes = 540L, durationMinutes = 60L)
        val after1 = ScheduleSnapshotRecord(id = "s1", title = "Physics (Part 1/2)", timeMinutes = 1020L, durationMinutes = 30L)
        val after2 = ScheduleSnapshotRecord(id = "s1_split_2", title = "Physics (Part 2/2)", timeMinutes = 1055L, durationMinutes = 30L)

        val entry = ScheduleChangeHistoryEntry(
            changeType = ScheduleChangeType.HEALTHY_SHIFT,
            summary = "Healthy shift test",
            beforeSnapshots = listOf(orig),
            afterSnapshots = listOf(after1, after2)
        )

        val currentSchedules = listOf(
            ScheduleItem(id = "s1", title = "Physics (Part 1/2)", timeMinutes = 1020L, durationMinutes = 30L),
            ScheduleItem(id = "s1_split_2", title = "Physics (Part 2/2)", timeMinutes = 1055L, durationMinutes = 30L)
        )

        val restorePlan = ScheduleChangeHistoryPlanner.buildRestorePlan(entry, currentSchedules)
        assertEquals(listOf("s1"), restorePlan.itemsToUpdate.map { it.id })
        assertEquals(listOf("s1_split_2"), restorePlan.addedIdsToDelete)
    }

    @Test
    fun `resolves anchor strictly after last taken class and after latest scheduled class`() {
        val today = "2026-12-18"
        val taken = ScheduleItem(
            id = "t1",
            title = "Taken Organic Chem",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 600L, // 10:00 AM
            durationMinutes = 60L, // ends 11:00 AM (660)
            enabled = true,
            completedDate = today
        )
        val eveningActive = ScheduleItem(
            id = "e1",
            title = "Evening Physics",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 1020L, // 5:00 PM
            durationMinutes = 45L, // ends 5:45 PM (1065)
            enabled = true,
            completedDate = ""
        )
        val skipped = ScheduleItem(
            id = "s_skip",
            title = "Missed Math",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 540L,
            durationMinutes = 30L,
            enabled = true
        )

        val afterTaken = SkippedClassHealthyShifter.afterLastTakenClassMinutes(
            allSchedules = listOf(taken, eveningActive, skipped),
            selectedSkippedIds = setOf("s_skip"),
            todayKey = today,
            stretchBreakMinutes = 5
        )
        assertEquals(665L, afterTaken)

        val afterLast = SkippedClassHealthyShifter.afterLastClassStartMinutes(
            allSchedules = listOf(taken, eveningActive, skipped),
            selectedSkippedIds = setOf("s_skip"),
            todayKey = today,
            stretchBreakMinutes = 5
        )
        assertEquals(1070L, afterLast)

        val defaultAnchor = SkippedClassHealthyShifter.resolvedDefaultAnchorMinutes(
            allSchedules = listOf(taken, eveningActive, skipped),
            selectedSkippedIds = setOf("s_skip"),
            nowMinutes = 900L, // 3:00 PM
            todayKey = today,
            stretchBreakMinutes = 5
        )
        assertEquals(1070L, defaultAnchor)

        // When user picks a custom start time (e.g., after taken class at 11:05 AM = 665),
        // the shifter respects it while still jumping any real conflicting active blocks.
        val plan = SkippedClassHealthyShifter.planHealthyShift(
            allSchedules = listOf(taken, eveningActive, skipped),
            selectedSkippedIds = setOf("s_skip"),
            anchorStartMinutes = afterTaken!!,
            maxContinuousMinutes = 45,
            stretchBreakMinutes = 5,
            dailySittingCapMinutes = 240,
            enforceDailyCap = true
        )
        assertEquals(1, plan.slots.size)
        assertEquals(665L, plan.slots[0].shiftedStartMinutes)
    }
}

