package com.example

import com.example.data.BuiltInTags
import com.example.data.ScheduleItem
import com.example.viewmodel.MorningReschedulePlanner
import com.example.viewmodel.ReschedulePresetKind
import com.example.viewmodel.SittingHealthMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MorningReschedulePlannerTest {

    private fun vacationScheduleSample(): List<ScheduleItem> = listOf(
        ScheduleItem(id = "v1", title = "Wake up & water", tagId = BuiltInTags.VACATION, timeMinutes = 390L, durationMinutes = 15L, sortOrder = 0L),
        ScheduleItem(id = "v2", title = "Morning walk", tagId = BuiltInTags.VACATION, timeMinutes = 405L, durationMinutes = 30L, sortOrder = 1L),
        ScheduleItem(id = "v3", title = "Fresh up & breakfast", tagId = BuiltInTags.VACATION, timeMinutes = 435L, durationMinutes = 45L, sortOrder = 2L),
        ScheduleItem(id = "v4", title = "Seated Study 1: Maths-IV", notes = "Max 30m seated", tagId = BuiltInTags.VACATION, timeMinutes = 480L, durationMinutes = 30L, sortOrder = 3L),
        ScheduleItem(id = "v5", title = "Stretch & stand break", tagId = BuiltInTags.VACATION, timeMinutes = 510L, durationMinutes = 5L, sortOrder = 4L),
        ScheduleItem(id = "v6", title = "Seated Study 2: Data Structures", notes = "Max 30m seated", tagId = BuiltInTags.VACATION, timeMinutes = 515L, durationMinutes = 30L, sortOrder = 5L),
        ScheduleItem(id = "v7", title = "Walking Q&A Recall: DSTL", tagId = BuiltInTags.VACATION, timeMinutes = 545L, durationMinutes = 25L, sortOrder = 6L),
        ScheduleItem(id = "v8", title = "Break & Leisure", tagId = BuiltInTags.VACATION, timeMinutes = 570L, durationMinutes = 45L, sortOrder = 7L),
        ScheduleItem(id = "v9", title = "Seated Study 3: COA", tagId = BuiltInTags.VACATION, timeMinutes = 615L, durationMinutes = 30L, sortOrder = 8L),
        ScheduleItem(id = "v10", title = "Seated Study 4: DSTL", tagId = BuiltInTags.VACATION, timeMinutes = 650L, durationMinutes = 30L, sortOrder = 10L),
        ScheduleItem(id = "v11", title = "Evening walk & snack", tagId = BuiltInTags.VACATION, timeMinutes = 990L, durationMinutes = 45L, sortOrder = 18L),
        ScheduleItem(id = "v12", title = "Free time / Projects / Chess", tagId = BuiltInTags.VACATION, timeMinutes = 1035L, durationMinutes = 105L, sortOrder = 19L),
        ScheduleItem(id = "v13", title = "Dinner", tagId = BuiltInTags.VACATION, timeMinutes = 1170L, durationMinutes = 30L, sortOrder = 20L),
        ScheduleItem(id = "v14", title = "Post-dinner walk", tagId = BuiltInTags.VACATION, timeMinutes = 1200L, durationMinutes = 30L, sortOrder = 21L),
        ScheduleItem(id = "v15", title = "Sleep", tagId = BuiltInTags.VACATION, timeMinutes = 1320L, durationMinutes = 510L, sortOrder = 23L)
    )

    @Test
    fun detectsOnlyMorningSittingSchedulesInVacationTab() {
        val sample = vacationScheduleSample()
        val sitting = MorningReschedulePlanner.morningSittingCandidates(sample)

        assertEquals(listOf("v4", "v6", "v9", "v10"), sitting.map { it.id })
        assertFalse(sitting.any { it.id == "v1" || it.id == "v2" || it.id == "v3" || it.id == "v7" || it.id == "v8" })
    }

    @Test
    fun detectsSittingSchedulesInCustomTabWithoutExplicitSeatedWord() {
        val customItems = listOf(
            ScheduleItem(id = "c1", title = "Bathing & Fresh Up", tagId = "custom_exam", timeMinutes = 450L, durationMinutes = 30L),
            ScheduleItem(id = "c2", title = "Physics Numericals", tagId = "custom_exam", timeMinutes = 490L, durationMinutes = 45L),
            ScheduleItem(id = "c3", title = "Deep Work: Android Lab", tagId = "custom_exam", timeMinutes = 540L, durationMinutes = 60L),
            ScheduleItem(id = "c4", title = "Evening Walk", tagId = "custom_exam", timeMinutes = 1050L, durationMinutes = 30L)
        )

        val sitting = MorningReschedulePlanner.morningSittingCandidates(customItems)
        assertEquals(listOf("c2", "c3"), sitting.map { it.id })
    }

    @Test
    fun eveningFocusPlanUsesOpenEveningGapAndAvoidsDinnerAndEnforces5MinBreaks() {
        val sample = vacationScheduleSample()
        val sitting = MorningReschedulePlanner.morningSittingCandidates(sample)
        val plans = MorningReschedulePlanner.buildRecommendedPlans(sample, sitting)

        val eveningPlan = plans.first { it.preset == ReschedulePresetKind.EVENING_FOCUS }
        assertTrue(eveningPlan.fitsCleanlyInWindow)
        assertEquals(4, eveningPlan.slots.size)

        // Starts in 5:15 PM (1035) free time slot and fits all 4 before 7:30 PM (1170) dinner with 5m stand gaps
        assertEquals(1035L, eveningPlan.slots[0].newTimeMinutes)
        assertEquals(1070L, eveningPlan.slots[1].newTimeMinutes)
        assertEquals(1105L, eveningPlan.slots[2].newTimeMinutes)
        assertEquals(1140L, eveningPlan.slots[3].newTimeMinutes)
        assertTrue(eveningPlan.slots.all { it.newTimeMinutes + it.newDurationMinutes <= 1170L })
    }

    @Test
    fun healthCapReducesLongSittingBlocksTo30Or25Minutes() {
        val longCustom = listOf(
            ScheduleItem(id = "l1", title = "Long Sitting Block A", tagId = "custom_1", timeMinutes = 500L, durationMinutes = 60L),
            ScheduleItem(id = "l2", title = "Long Sitting Block B", tagId = "custom_1", timeMinutes = 570L, durationMinutes = 50L)
        )
        val plans = MorningReschedulePlanner.buildRecommendedPlans(longCustom, longCustom)

        val evening = plans.first { it.preset == ReschedulePresetKind.EVENING_FOCUS }
        assertTrue(evening.slots.all { it.newDurationMinutes == 30L && it.durationAdjusted })
        assertEquals(60L, evening.totalSittingMinutes)

        val night = plans.first { it.preset == ReschedulePresetKind.NIGHT_CALM }
        assertTrue(night.slots.all { it.newDurationMinutes == 25L && it.durationAdjusted })
        assertEquals(50L, night.totalSittingMinutes)
        assertTrue(night.slots[1].newTimeMinutes >= night.slots[0].newTimeMinutes + 25L + 5L)
    }

    @Test
    fun customPlanAvoidsBusyDinnerAndPostDinnerWalk() {
        val sample = vacationScheduleSample()
        val sitting = MorningReschedulePlanner.morningSittingCandidates(sample).take(2)

        val custom = MorningReschedulePlanner.buildCustomPlan(
            tagItems = sample,
            selectedItems = sitting,
            customStartMinutes = 1155L, // 07:15 PM right before Dinner (7:30-8:00) & Walk (8:00-8:30)
            healthMode = SittingHealthMode.HEALTHY_30_MIN,
            avoidConflicts = true
        )

        assertNotNull(custom)
        // 07:15 PM + 30m would collide with Dinner (1170..1200) and Post-dinner walk (1200..1230), so jumps to 08:30 PM (1230)
        assertEquals(1230L, custom!!.slots[0].newTimeMinutes)
        assertEquals(1265L, custom.slots[1].newTimeMinutes)
    }

    @Test
    fun skippedMorningStudyCandidates_separatesSkippedFromUpcomingAndCompleted() {
        val sample = vacationScheduleSample().map { item ->
            // Mark v4 (8:00 AM) completed today so only v6 (8:35 AM) & v9 (10:15 AM) are skipped at 10:30 AM (630m)
            if (item.id == "v4") item.copy(completedDate = com.example.data.todayDateKey()) else item
        }
        val result = MorningReschedulePlanner.skippedMorningStudyCandidates(
            tagItems = sample,
            currentMinutesOfDay = 630L // 10:30 AM
        )

        assertEquals(listOf("v6", "v9"), result.skippedSlots.map { it.id })
        assertEquals(listOf("v10"), result.upcomingMorningStudy.map { it.id })
        assertEquals(listOf("v6", "v9"), result.recommendedDefaultSelection.map { it.id })
    }

    @Test
    fun eveningSlidePlan_slidesSkippedMorningSlotsIntoEveningWith15MinDefaultSnap() {
        val sample = vacationScheduleSample()
        val skipped = MorningReschedulePlanner.skippedMorningStudyCandidates(sample, currentMinutesOfDay = 600L).skippedSlots
        assertEquals(listOf("v4", "v6"), skipped.map { it.id })

        val defaultStart = MorningReschedulePlanner.defaultEveningSlideStartMinutes(
            tagItems = sample,
            selectedIds = skipped.map { it.id }.toSet()
        )
        assertTrue(defaultStart in MorningReschedulePlanner.EVENING_SLIDER_MIN_MINUTES..MorningReschedulePlanner.EVENING_SLIDER_MAX_MINUTES)
        assertEquals(0L, defaultStart % 15L)

        val slidePlan = MorningReschedulePlanner.buildEveningSlidePlan(
            tagItems = sample,
            selectedItems = skipped,
            eveningStartMinutes = 1080L, // 6:00 PM
            healthMode = SittingHealthMode.HEALTHY_30_MIN,
            avoidConflicts = true
        )
        assertNotNull(slidePlan)
        assertEquals(2, slidePlan!!.slots.size)
        assertEquals(1080L, slidePlan.slots[0].newTimeMinutes)
        assertEquals(1115L, slidePlan.slots[1].newTimeMinutes) // 6:00 PM + 30m + 5m stand break = 6:35 PM
        assertTrue(slidePlan.slots.all { it.targetSectionLabel == "Evening" })
    }

    @Test
    fun sanitizeTitleForShift_adaptsMorningTitlesToEveningAndPm() {
        val title1 = MorningReschedulePlanner.sanitizeTitleForShift("Morning Study Session 1", "Evening")
        assertEquals("Evening Study Session 1", title1)

        val title2 = MorningReschedulePlanner.sanitizeTitleForShift("Maths 08:00 AM", "Night")
        assertEquals("Maths 08:00 PM", title2)
    }
}

