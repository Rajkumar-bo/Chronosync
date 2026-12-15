package com.example

import com.example.data.BuiltInTags
import com.example.data.ScheduleItem
import com.example.viewmodel.ScheduleChangeHistoryEntry
import com.example.viewmodel.ScheduleChangeHistoryPlanner
import com.example.viewmodel.ScheduleChangeType
import com.example.viewmodel.ScheduleSnapshotRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleChangeHistoryTest {

    @Test
    fun appendEntry_capsAtMaxEntriesNewestFirst() {
        var history = emptyList<ScheduleChangeHistoryEntry>()
        for (i in 1..45) {
            history = ScheduleChangeHistoryPlanner.appendEntry(
                existing = history,
                newEntry = ScheduleChangeHistoryEntry(
                    entryId = "e_$i",
                    timestampMillis = 1000L + i,
                    changeType = ScheduleChangeType.EDITED,
                    summary = "Change $i"
                )
            )
        }
        assertEquals(ScheduleChangeHistoryPlanner.MAX_HISTORY_ENTRIES, history.size)
        assertEquals("e_45", history.first().entryId)
    }

    @Test
    fun formatDiffLines_displaysTimeAndDurationChangesClearly() {
        val before = ScheduleSnapshotRecord(
            id = "s1",
            title = "Morning Revision",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 480L, // 08:00 AM
            durationMinutes = 60L,
            enabled = true
        )
        val after = before.copy(
            title = "Evening Revision",
            timeMinutes = 1080L, // 06:00 PM
            durationMinutes = 30L
        )
        val entry = ScheduleChangeHistoryEntry(
            entryId = "e_shift",
            timestampMillis = 1_750_000_000_000L,
            changeType = ScheduleChangeType.MORNING_SHIFT,
            summary = "Shifted morning revision",
            affectedTagId = BuiltInTags.COLLEGE,
            beforeSnapshots = listOf(before),
            afterSnapshots = listOf(after)
        )

        val diffs = ScheduleChangeHistoryPlanner.formatDiffLines(entry)
        assertEquals(1, diffs.size)
        assertTrue(diffs[0].contains("Morning Revision -> Evening Revision"))
        assertTrue(diffs[0].contains("08:00 AM (60m) -> 06:00 PM (30m)"))
    }

    @Test
    fun buildRestorePlan_distinguishesUpdatesRecreatesAndUndoAdds() {
        val existingItem = ScheduleItem(
            id = "s_exist",
            title = "Physics",
            tagId = BuiltInTags.COLLEGE,
            timeMinutes = 1100L,
            durationMinutes = 30L
        )
        val deletedItemId = "s_deleted"

        val shiftEntry = ScheduleChangeHistoryEntry(
            entryId = "e1",
            changeType = ScheduleChangeType.MORNING_SHIFT,
            beforeSnapshots = listOf(
                ScheduleSnapshotRecord(id = "s_exist", title = "Physics", timeMinutes = 540L, durationMinutes = 60L),
                ScheduleSnapshotRecord(id = deletedItemId, title = "Chemistry", timeMinutes = 600L, durationMinutes = 45L)
            )
        )
        val restorePlan = ScheduleChangeHistoryPlanner.buildRestorePlan(shiftEntry, listOf(existingItem))
        assertEquals(1, restorePlan.itemsToUpdate.size)
        assertEquals("s_exist", restorePlan.itemsToUpdate.first().id)
        assertEquals(1, restorePlan.itemsToRecreate.size)
        assertEquals(deletedItemId, restorePlan.itemsToRecreate.first().id)
        assertTrue(restorePlan.addedIdsToDelete.isEmpty())

        val addedEntry = ScheduleChangeHistoryEntry(
            entryId = "e2",
            changeType = ScheduleChangeType.ADDED,
            beforeSnapshots = emptyList(),
            afterSnapshots = listOf(
                ScheduleSnapshotRecord(id = "s_exist", title = "Physics", timeMinutes = 540L, durationMinutes = 45L)
            )
        )
        val undoAddPlan = ScheduleChangeHistoryPlanner.buildRestorePlan(addedEntry, listOf(existingItem))
        assertEquals(listOf("s_exist"), undoAddPlan.addedIdsToDelete)
        assertTrue(undoAddPlan.itemsToUpdate.isEmpty())
        assertTrue(undoAddPlan.itemsToRecreate.isEmpty())
    }
}
