package com.example.viewmodel

import android.content.Context
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleDraft
import com.example.data.ScheduleItem
import com.example.data.formatTime12h
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class ScheduleChangeType(val label: String) {
    ADDED("Added"),
    BULK_ADDED("Multi-Add"),
    EDITED("Edited"),
    MORNING_SHIFT("Shifted"),
    HEALTHY_SHIFT("Healthy Shift"),
    AI_CONFLICT_FIX("AI Fixed"),
    TOGGLED("Toggled"),
    DELETED("Deleted"),
    RESTORED("Restored")
}

data class ScheduleSnapshotRecord(
    val id: String = "",
    val title: String = "",
    val notes: String = "",
    val tagId: String = BuiltInTags.COLLEGE,
    val timeMinutes: Long = 540L,
    val durationMinutes: Long = 45L,
    val enabled: Boolean = true,
    val autoAlarm: Boolean = true,
    val autoTimer: Boolean = false,
    val completedDate: String = "",
    val permanent: Boolean = true,
    val durationHours: Long = 0L,
    val repeatDays: List<Int> = emptyList(),
    val sortOrder: Long = -1L
) {
    fun toDraft(): ScheduleDraft = ScheduleDraft(
        title = title.ifBlank { "Scheduled Class" },
        notes = notes,
        tagId = tagId.ifBlank { BuiltInTags.COLLEGE },
        timeMinutes = timeMinutes.coerceIn(0L, 1439L),
        durationMinutes = durationMinutes.coerceIn(1L, 720L),
        enabled = enabled,
        autoAlarm = autoAlarm,
        autoTimer = autoTimer,
        permanent = permanent,
        tempDurationHours = if (durationHours > 0L) durationHours else 24L,
        repeatDays = com.example.data.normalizeRepeatDays(repeatDays)
    )

    companion object {
        fun fromScheduleItem(item: ScheduleItem): ScheduleSnapshotRecord = ScheduleSnapshotRecord(
            id = item.id,
            title = item.title,
            notes = item.notes,
            tagId = item.tagId,
            timeMinutes = item.timeMinutes,
            durationMinutes = item.durationMinutes,
            enabled = item.enabled,
            autoAlarm = item.autoAlarm,
            autoTimer = item.autoTimer,
            completedDate = item.completedDate,
            permanent = item.permanent,
            durationHours = item.durationHours,
            repeatDays = com.example.data.normalizeRepeatDays(item.repeatDays),
            sortOrder = item.sortOrder
        )

        fun fromDraft(draft: ScheduleDraft, id: String = ""): ScheduleSnapshotRecord = ScheduleSnapshotRecord(
            id = id,
            title = draft.title,
            notes = draft.notes,
            tagId = draft.tagId,
            timeMinutes = draft.timeMinutes,
            durationMinutes = draft.durationMinutes,
            enabled = draft.enabled,
            autoAlarm = draft.autoAlarm,
            autoTimer = draft.autoTimer,
            completedDate = "",
            permanent = draft.permanent,
            durationHours = if (draft.permanent) 0L else draft.tempDurationHours,
            repeatDays = com.example.data.normalizeRepeatDays(draft.repeatDays)
        )
    }
}

data class ScheduleChangeHistoryEntry(
    val entryId: String = UUID.randomUUID().toString(),
    val timestampMillis: Long = System.currentTimeMillis(),
    val changeType: ScheduleChangeType = ScheduleChangeType.EDITED,
    val summary: String = "",
    val affectedTagId: String = BuiltInTags.COLLEGE,
    val beforeSnapshots: List<ScheduleSnapshotRecord> = emptyList(),
    val afterSnapshots: List<ScheduleSnapshotRecord> = emptyList()
)

data class ScheduleRestorePlan(
    val itemsToUpdate: List<ScheduleSnapshotRecord>,
    val itemsToRecreate: List<ScheduleSnapshotRecord>,
    val addedIdsToDelete: List<String>
) {
    val hasAnyAction: Boolean
        get() = itemsToUpdate.isNotEmpty() || itemsToRecreate.isNotEmpty() || addedIdsToDelete.isNotEmpty()
}

/**
 * Pure Kotlin planner for recording recent schedule mutations in Macro History,
 * formatting clear before -> after diffs, and computing safe restore plans.
 */
object ScheduleChangeHistoryPlanner {

    const val MAX_HISTORY_ENTRIES = 40

    fun appendEntry(
        existing: List<ScheduleChangeHistoryEntry>,
        newEntry: ScheduleChangeHistoryEntry,
        maxEntries: Int = MAX_HISTORY_ENTRIES
    ): List<ScheduleChangeHistoryEntry> {
        val cap = maxEntries.coerceAtLeast(1)
        return (listOf(newEntry) + existing.filterNot { it.entryId == newEntry.entryId }).take(cap)
    }

    fun formatDiffLines(
        entry: ScheduleChangeHistoryEntry,
        customTags: List<CustomTag> = emptyList(),
        maxLines: Int = 4
    ): List<String> {
        val lines = when (entry.changeType) {
            ScheduleChangeType.ADDED,
            ScheduleChangeType.BULK_ADDED,
            ScheduleChangeType.RESTORED -> {
                val targetList = if (entry.afterSnapshots.isNotEmpty()) entry.afterSnapshots else entry.beforeSnapshots
                targetList.take(maxLines).map { snap ->
                    val tagLabel = BuiltInTags.displayName(snap.tagId, customTags)
                    "${snap.title} • ${formatTime12h(snap.timeMinutes)} (${snap.durationMinutes}m) [$tagLabel]"
                }
            }

            ScheduleChangeType.DELETED -> {
                entry.beforeSnapshots.take(maxLines).map { snap ->
                    val tagLabel = BuiltInTags.displayName(snap.tagId, customTags)
                    "Removed ${snap.title} (${formatTime12h(snap.timeMinutes)}, ${snap.durationMinutes}m) [$tagLabel]"
                }
            }

            ScheduleChangeType.TOGGLED -> {
                val pairs = entry.beforeSnapshots.zip(entry.afterSnapshots)
                pairs.take(maxLines).map { (before, after) ->
                    val stateLabel = if (after.enabled) "Enabled" else "Paused"
                    "${before.title} • $stateLabel (${formatTime12h(after.timeMinutes)})"
                }
            }

            ScheduleChangeType.EDITED,
            ScheduleChangeType.MORNING_SHIFT,
            ScheduleChangeType.HEALTHY_SHIFT,
            ScheduleChangeType.AI_CONFLICT_FIX -> {
                val afterById = entry.afterSnapshots.associateBy { it.id }
                entry.beforeSnapshots.take(maxLines).mapIndexed { idx, before ->
                    val after = afterById[before.id] ?: entry.afterSnapshots.getOrNull(idx)
                    if (after == null) {
                        "${before.title} • ${formatTime12h(before.timeMinutes)}"
                    } else {
                        val titlePart = if (before.title != after.title) {
                            "${before.title} -> ${after.title}"
                        } else {
                            before.title
                        }
                        val beforeSlot = "${formatTime12h(before.timeMinutes)} (${before.durationMinutes}m)"
                        val afterSlot = "${formatTime12h(after.timeMinutes)} (${after.durationMinutes}m)"
                        val slotPart = if (beforeSlot != afterSlot) "$beforeSlot -> $afterSlot" else afterSlot
                        val enabledNote = when {
                            before.enabled && !after.enabled -> " [Paused]"
                            !before.enabled && after.enabled -> " [Enabled]"
                            else -> ""
                        }
                        "$titlePart: $slotPart$enabledNote"
                    }
                }
            }
        }
        val totalAffected = maxOf(entry.beforeSnapshots.size, entry.afterSnapshots.size)
        return if (totalAffected > maxLines) {
            lines + "+${totalAffected - maxLines} more schedule item(s)"
        } else {
            lines
        }
    }

    fun buildRestorePlan(
        entry: ScheduleChangeHistoryEntry,
        currentSchedules: List<ScheduleItem>
    ): ScheduleRestorePlan {
        val currentIds = currentSchedules.map { it.id }.toSet()

        if (entry.beforeSnapshots.isEmpty() && entry.afterSnapshots.isNotEmpty()) {
            // Undo an addition by removing the newly added items still present
            val idsToRemove = entry.afterSnapshots
                .map { it.id }
                .filter { it.isNotBlank() && it in currentIds }
            return ScheduleRestorePlan(
                itemsToUpdate = emptyList(),
                itemsToRecreate = emptyList(),
                addedIdsToDelete = idsToRemove
            )
        }

        val beforeIds = entry.beforeSnapshots.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet()
        val toUpdate = mutableListOf<ScheduleSnapshotRecord>()
        val toRecreate = mutableListOf<ScheduleSnapshotRecord>()
        entry.beforeSnapshots.forEach { snap ->
            if (snap.id.isNotBlank() && snap.id in currentIds) {
                toUpdate.add(snap)
            } else {
                toRecreate.add(snap)
            }
        }
        val extraSplitIdsToDelete = entry.afterSnapshots
            .map { it.id }
            .filter { it.isNotBlank() && it !in beforeIds && it in currentIds }
        return ScheduleRestorePlan(
            itemsToUpdate = toUpdate,
            itemsToRecreate = toRecreate,
            addedIdsToDelete = extraSplitIdsToDelete
        )
    }

    fun formatTimestamp(timestampMillis: Long): String {
        val fmt = SimpleDateFormat("MMM d • hh:mm a", Locale.US)
        return fmt.format(Date(timestampMillis))
    }
}

/**
 * Local SharedPreferences JSON store for recent schedule change history per user/profile.
 * Keeps cloud Firestore schema/rules untouched while preserving Macro Schedule History across restarts.
 */
object ScheduleChangeHistoryStore {
    private const val PREFS_NAME = "chronosync_macro_schedule_history_v1"

    private fun keyForUser(userId: String): String {
        val safeUser = userId.trim().ifBlank { "guest" }
        return "history_$safeUser"
    }

    fun load(context: Context, userId: String): List<ScheduleChangeHistoryEntry> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(keyForUser(userId), null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val type = runCatching {
                        ScheduleChangeType.valueOf(obj.optString("changeType", ScheduleChangeType.EDITED.name))
                    }.getOrDefault(ScheduleChangeType.EDITED)
                    add(
                        ScheduleChangeHistoryEntry(
                            entryId = obj.optString("entryId").ifBlank { UUID.randomUUID().toString() },
                            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                            changeType = type,
                            summary = obj.optString("summary", ""),
                            affectedTagId = obj.optString("affectedTagId", BuiltInTags.COLLEGE),
                            beforeSnapshots = decodeSnapshotArray(obj.optJSONArray("before")),
                            afterSnapshots = decodeSnapshotArray(obj.optJSONArray("after"))
                        )
                    )
                }
            }.take(ScheduleChangeHistoryPlanner.MAX_HISTORY_ENTRIES)
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, userId: String, entries: List<ScheduleChangeHistoryEntry>) {
        val arr = JSONArray()
        entries.take(ScheduleChangeHistoryPlanner.MAX_HISTORY_ENTRIES).forEach { entry ->
            val obj = JSONObject().apply {
                put("entryId", entry.entryId)
                put("timestampMillis", entry.timestampMillis)
                put("changeType", entry.changeType.name)
                put("summary", entry.summary)
                put("affectedTagId", entry.affectedTagId)
                put("before", encodeSnapshotArray(entry.beforeSnapshots))
                put("after", encodeSnapshotArray(entry.afterSnapshots))
            }
            arr.put(obj)
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(keyForUser(userId), arr.toString())
            .apply()
    }

    private fun encodeSnapshotArray(list: List<ScheduleSnapshotRecord>): JSONArray {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("notes", s.notes)
                    put("tagId", s.tagId)
                    put("timeMinutes", s.timeMinutes)
                    put("durationMinutes", s.durationMinutes)
                    put("enabled", s.enabled)
                    put("autoAlarm", s.autoAlarm)
                    put("autoTimer", s.autoTimer)
                    put("completedDate", s.completedDate)
                    put("permanent", s.permanent)
                    put("durationHours", s.durationHours)
                    put("repeatDays", JSONArray(com.example.data.normalizeRepeatDays(s.repeatDays)))
                    put("sortOrder", s.sortOrder)
                }
            )
        }
        return arr
    }

    private fun decodeSnapshotArray(arr: JSONArray?): List<ScheduleSnapshotRecord> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val daysArr = obj.optJSONArray("repeatDays")
                val parsedDays = buildList {
                    if (daysArr != null) {
                        for (d in 0 until daysArr.length()) {
                            val day = daysArr.optInt(d, -1)
                            if (day in 1..7) add(day)
                        }
                    }
                }
                add(
                    ScheduleSnapshotRecord(
                        id = obj.optString("id", ""),
                        title = obj.optString("title", ""),
                        notes = obj.optString("notes", ""),
                        tagId = obj.optString("tagId", BuiltInTags.COLLEGE),
                        timeMinutes = obj.optLong("timeMinutes", 540L),
                        durationMinutes = obj.optLong("durationMinutes", 45L),
                        enabled = obj.optBoolean("enabled", true),
                        autoAlarm = obj.optBoolean("autoAlarm", true),
                        autoTimer = obj.optBoolean("autoTimer", false),
                        completedDate = obj.optString("completedDate", ""),
                        permanent = obj.optBoolean("permanent", true),
                        durationHours = obj.optLong("durationHours", 0L),
                        repeatDays = com.example.data.normalizeRepeatDays(parsedDays),
                        sortOrder = obj.optLong("sortOrder", -1L)
                    )
                )
            }
        }
    }
}
