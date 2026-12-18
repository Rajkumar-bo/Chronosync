package com.example

import com.example.data.AiGeneratedPalette
import com.example.viewmodel.AlarmSnapshotRecord
import com.example.viewmodel.GlobalUndoEntry
import com.example.viewmodel.GlobalUndoPlanner
import com.example.viewmodel.PreferencesSnapshotRecord
import com.example.viewmodel.ScheduleSnapshotRecord
import com.example.viewmodel.TagSnapshotRecord
import com.example.viewmodel.UndoDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalUndoAndThemeTest {

    @Test
    fun `palette normalizes hex strings and falls back gracefully`() {
        val palette = AiGeneratedPalette(
            college = "#3b82f6",
            vacation = "ff6b57",
            addItem = "Emerald",
            alarms = "  ",
            timers = "#06b6d4",
            ai = "8b5cf6",
            tags = "#ec4899",
            settings = "#64748b"
        )

        val hexMap = palette.toSectionHexMap()
        assertEquals("#3B82F6", hexMap["college"])
        assertEquals("#FF6B57", hexMap["vacation"])
        assertEquals("Emerald", hexMap["addItem"])
        assertEquals("#F59E0B", hexMap["alarms"])
        assertEquals("#06B6D4", hexMap["timers"])
        assertEquals("#8B5CF6", hexMap["ai"])
        assertEquals("#EC4899", hexMap["tags"])
        assertEquals("#64748B", hexMap["settings"])
    }

    @Test
    fun `global undo planner supports popLatest, removeSpecific, popAllForRollback, and redo inversion`() {
        val entry1 = GlobalUndoEntry(
            id = "u1",
            domain = UndoDomain.SCHEDULES,
            title = "Added Calculus",
            afterSchedules = listOf(ScheduleSnapshotRecord(id = "s1", title = "Calculus", timeMinutes = 540L))
        )
        val entry2 = GlobalUndoEntry(
            id = "u2",
            domain = UndoDomain.THEME,
            title = "AI Theme: Dusk Studio",
            beforePrefs = PreferencesSnapshotRecord(
                collegeColorName = "Electric Cobalt",
                darkTheme = false
            ),
            afterPrefs = PreferencesSnapshotRecord(
                collegeColorName = "#3B82F6",
                darkTheme = true
            )
        )
        val entry3 = GlobalUndoEntry(
            id = "u3",
            domain = UndoDomain.ALARMS,
            title = "Added Alarm",
            afterAlarms = listOf(AlarmSnapshotRecord(id = "a1", label = "Morning Prep", timeMinutes = 450L))
        )
        val entry4 = GlobalUndoEntry(
            id = "u4",
            domain = UndoDomain.TAGS,
            title = "Created Tag: NEET",
            afterTags = listOf(TagSnapshotRecord(id = "tag_neet", name = "NEET", colorName = "Magenta"))
        )

        var stack = emptyList<GlobalUndoEntry>()
        stack = GlobalUndoPlanner.pushEntry(stack, entry1)
        stack = GlobalUndoPlanner.pushEntry(stack, entry2)
        stack = GlobalUndoPlanner.pushEntry(stack, entry3)
        stack = GlobalUndoPlanner.pushEntry(stack, entry4)

        // Most recent first
        assertEquals(listOf("u4", "u3", "u2", "u1"), stack.map { it.id })

        // Selective undo ANY single entry from the middle
        val (specific, afterSpecific) = GlobalUndoPlanner.removeSpecific(stack, "u2")
        assertNotNull(specific)
        assertEquals("u2", specific?.id)
        assertEquals(listOf("u4", "u3", "u1"), afterSpecific.map { it.id })

        // Non-existent ID leaves stack unchanged
        val (missing, unchanged) = GlobalUndoPlanner.removeSpecific(afterSpecific, "does_not_exist")
        assertNull(missing)
        assertEquals(3, unchanged.size)

        // Describe entry verifies human-readable rollback bullets across domains
        val bullets2 = GlobalUndoPlanner.describeEntry(entry2)
        assertTrue(bullets2.any { it.contains("section accent colors", ignoreCase = true) })
        assertTrue(bullets2.any { it.contains("Light") || it.contains("Dark") })

        val bullets3 = GlobalUndoPlanner.describeEntry(entry3)
        assertTrue(bullets3.any { it.contains("Remove 1 alarm", ignoreCase = true) })

        val bullets4 = GlobalUndoPlanner.describeEntry(entry4)
        assertTrue(bullets4.any { it.contains("Remove tag", ignoreCase = true) })

        // Pop latest
        val (latest, afterPop) = GlobalUndoPlanner.popLatest(afterSpecific)
        assertEquals("u4", latest?.id)
        assertEquals(listOf("u3", "u1"), afterPop.map { it.id })

        // Undo everything returns full ordered rollback list (newest -> oldest)
        val rollbackAll = GlobalUndoPlanner.popAllForRollback(stack)
        assertEquals(listOf("u4", "u3", "u2", "u1"), rollbackAll.map { it.id })

        // Inverted redo flips before/after cleanly
        val redoEntry = entry2.invertedForRedo()
        assertEquals(entry2.afterPrefs, redoEntry.beforePrefs)
        assertEquals(entry2.beforePrefs, redoEntry.afterPrefs)
    }
}
