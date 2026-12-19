package com.example.viewmodel

import android.content.Context
import com.example.data.AlarmItem
import com.example.data.AppPreferences
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.TimerItem
import com.example.data.formatDurationCompact
import com.example.data.formatTime12h
import com.example.ui.theme.AppTypographyTheme
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class UndoDomain(val label: String) {
    SCHEDULES("Schedules"),
    ALARMS("Alarms"),
    TIMERS("Timers"),
    TAGS("Custom Tags"),
    THEME("Theme & Fonts"),
    SETTINGS("Settings")
}

data class AlarmSnapshotRecord(
    val id: String = "",
    val label: String = "",
    val timeMinutes: Long = 480L,
    val enabled: Boolean = true,
    val fromSchedule: Boolean = false,
    val scheduleId: String = "",
    val tagId: String = "",
    val repeatDaily: Boolean = true
) {
    companion object {
        fun fromAlarmItem(item: AlarmItem): AlarmSnapshotRecord = AlarmSnapshotRecord(
            id = item.id,
            label = item.label,
            timeMinutes = item.timeMinutes,
            enabled = item.enabled,
            fromSchedule = item.fromSchedule,
            scheduleId = item.scheduleId,
            tagId = item.tagId,
            repeatDaily = item.repeatDaily
        )
    }
}

data class TimerSnapshotRecord(
    val id: String = "",
    val label: String = "",
    val durationSeconds: Long = 300L,
    val selectedForBatch: Boolean = true,
    val fromSchedule: Boolean = false,
    val scheduleId: String = "",
    val groupName: String = "General"
) {
    companion object {
        fun fromTimerItem(item: TimerItem): TimerSnapshotRecord = TimerSnapshotRecord(
            id = item.id,
            label = item.label,
            durationSeconds = item.durationSeconds,
            selectedForBatch = item.selectedForBatch,
            fromSchedule = item.fromSchedule,
            scheduleId = item.scheduleId,
            groupName = item.groupName
        )
    }
}

data class TagSnapshotRecord(
    val id: String = "",
    val name: String = "",
    val colorName: String = "Magenta",
    val permanent: Boolean = true,
    val durationHours: Long = 0L,
    val sortOrder: Long = 3L
) {
    companion object {
        fun fromCustomTag(tag: CustomTag): TagSnapshotRecord = TagSnapshotRecord(
            id = tag.id,
            name = tag.name,
            colorName = tag.colorName,
            permanent = tag.permanent,
            durationHours = tag.durationHours,
            sortOrder = tag.sortOrder
        )
    }
}

data class PreferencesSnapshotRecord(
    val collegeColorName: String? = null,
    val vacationColorName: String? = null,
    val addItemColorName: String? = null,
    val alarmsColorName: String? = null,
    val timersColorName: String? = null,
    val aiColorName: String? = null,
    val tagsColorName: String? = null,
    val settingsColorName: String? = null,
    val darkTheme: Boolean? = null,
    val autoAlarmEnabled: Boolean? = null,
    val autoAlarmLeadMinutes: Long? = null,
    val autoTimerEnabled: Boolean? = null,
    val earlyAlertEnabled: Boolean? = null,
    val autoSyncEnabled: Boolean? = null,
    val typographyThemeId: String? = null
) {
    fun toPreferenceFieldsMap(): Map<String, Any> = buildMap {
        collegeColorName?.let { put("collegeColorName", it) }
        vacationColorName?.let { put("vacationColorName", it) }
        addItemColorName?.let { put("addItemColorName", it) }
        alarmsColorName?.let { put("alarmsColorName", it) }
        timersColorName?.let { put("timersColorName", it) }
        aiColorName?.let { put("aiColorName", it) }
        tagsColorName?.let { put("tagsColorName", it) }
        settingsColorName?.let { put("settingsColorName", it) }
        darkTheme?.let { put("darkTheme", it) }
        autoAlarmEnabled?.let { put("autoAlarmEnabled", it) }
        autoAlarmLeadMinutes?.let { put("autoAlarmLeadMinutes", it) }
        autoTimerEnabled?.let { put("autoTimerEnabled", it) }
        earlyAlertEnabled?.let { put("earlyAlertEnabled", it) }
        autoSyncEnabled?.let { put("autoSyncEnabled", it) }
    }

    companion object {
        fun fromAppPreferences(
            prefs: AppPreferences,
            typographyTheme: AppTypographyTheme? = null
        ): PreferencesSnapshotRecord = PreferencesSnapshotRecord(
            collegeColorName = prefs.collegeColorName,
            vacationColorName = prefs.vacationColorName,
            addItemColorName = prefs.addItemColorName,
            alarmsColorName = prefs.alarmsColorName,
            timersColorName = prefs.timersColorName,
            aiColorName = prefs.aiColorName,
            tagsColorName = prefs.tagsColorName,
            settingsColorName = prefs.settingsColorName,
            darkTheme = prefs.darkTheme,
            autoAlarmEnabled = prefs.autoAlarmEnabled,
            autoAlarmLeadMinutes = prefs.autoAlarmLeadMinutes,
            autoTimerEnabled = prefs.autoTimerEnabled,
            earlyAlertEnabled = prefs.earlyAlertEnabled,
            autoSyncEnabled = prefs.autoSyncEnabled,
            typographyThemeId = typographyTheme?.id
        )
    }
}

data class GlobalUndoEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestampMillis: Long = System.currentTimeMillis(),
    val domain: UndoDomain = UndoDomain.SCHEDULES,
    val title: String = "",
    val detail: String = "",
    val beforeSchedules: List<ScheduleSnapshotRecord> = emptyList(),
    val afterSchedules: List<ScheduleSnapshotRecord> = emptyList(),
    val beforeAlarms: List<AlarmSnapshotRecord> = emptyList(),
    val afterAlarms: List<AlarmSnapshotRecord> = emptyList(),
    val beforeTimers: List<TimerSnapshotRecord> = emptyList(),
    val afterTimers: List<TimerSnapshotRecord> = emptyList(),
    val beforeTags: List<TagSnapshotRecord> = emptyList(),
    val afterTags: List<TagSnapshotRecord> = emptyList(),
    val beforePrefs: PreferencesSnapshotRecord? = null,
    val afterPrefs: PreferencesSnapshotRecord? = null
) {
    fun invertedForRedo(): GlobalUndoEntry = copy(
        id = UUID.randomUUID().toString(),
        timestampMillis = System.currentTimeMillis(),
        beforeSchedules = afterSchedules,
        afterSchedules = beforeSchedules,
        beforeAlarms = afterAlarms,
        afterAlarms = beforeAlarms,
        beforeTimers = afterTimers,
        afterTimers = beforeTimers,
        beforeTags = afterTags,
        afterTags = beforeTags,
        beforePrefs = afterPrefs,
        afterPrefs = beforePrefs
    )
}

object GlobalUndoPlanner {

    const val MAX_UNDO_ENTRIES = 60

    fun pushEntry(
        existing: List<GlobalUndoEntry>,
        entry: GlobalUndoEntry,
        maxEntries: Int = MAX_UNDO_ENTRIES
    ): List<GlobalUndoEntry> {
        val cap = maxEntries.coerceAtLeast(1)
        return (listOf(entry) + existing.filterNot { it.id == entry.id }).take(cap)
    }

    fun popLatest(undoStack: List<GlobalUndoEntry>): Pair<GlobalUndoEntry?, List<GlobalUndoEntry>> {
        val first = undoStack.firstOrNull() ?: return null to undoStack
        return first to undoStack.drop(1)
    }

    fun removeSpecific(
        undoStack: List<GlobalUndoEntry>,
        entryId: String
    ): Pair<GlobalUndoEntry?, List<GlobalUndoEntry>> {
        val target = undoStack.firstOrNull { it.id == entryId } ?: return null to undoStack
        return target to undoStack.filterNot { it.id == entryId }
    }

    fun popAllForRollback(undoStack: List<GlobalUndoEntry>): List<GlobalUndoEntry> = undoStack.toList()

    fun describeEntry(entry: GlobalUndoEntry, customTags: List<CustomTag> = emptyList()): List<String> {
        val bullets = mutableListOf<String>()
        if (entry.beforeSchedules.isEmpty() && entry.afterSchedules.isNotEmpty()) {
            entry.afterSchedules.take(3).forEach { s ->
                bullets.add("Remove added \"${s.title}\" (${formatTime12h(s.timeMinutes)})")
            }
            if (entry.afterSchedules.size > 3) bullets.add("+${entry.afterSchedules.size - 3} more added schedule(s)")
        } else if (entry.beforeSchedules.isNotEmpty() && entry.afterSchedules.isEmpty()) {
            entry.beforeSchedules.take(3).forEach { s ->
                val tagName = BuiltInTags.displayName(s.tagId, customTags)
                bullets.add("Restore \"${s.title}\" (${formatTime12h(s.timeMinutes)}, $tagName)")
            }
            if (entry.beforeSchedules.size > 3) bullets.add("+${entry.beforeSchedules.size - 3} more deleted schedule(s)")
        } else if (entry.beforeSchedules.isNotEmpty()) {
            entry.beforeSchedules.take(3).forEach { before ->
                val after = entry.afterSchedules.firstOrNull { it.id == before.id }
                if (after != null && after.timeMinutes != before.timeMinutes) {
                    bullets.add("Revert \"${before.title}\" ${formatTime12h(after.timeMinutes)} -> ${formatTime12h(before.timeMinutes)}")
                } else {
                    bullets.add("Revert \"${before.title}\" to ${formatTime12h(before.timeMinutes)}")
                }
            }
            if (entry.beforeSchedules.size > 3) bullets.add("+${entry.beforeSchedules.size - 3} more schedule changes")
        }

        if (entry.beforeAlarms.isNotEmpty() || entry.afterAlarms.isNotEmpty()) {
            when {
                entry.beforeAlarms.isEmpty() ->
                    bullets.add("Remove ${entry.afterAlarms.size} alarm(s)")
                entry.afterAlarms.isEmpty() ->
                    bullets.add("Restore ${entry.beforeAlarms.size} deleted alarm(s)")
                else ->
                    entry.beforeAlarms.take(2).forEach { a ->
                        bullets.add("Revert alarm \"${a.label}\" (${formatTime12h(a.timeMinutes)})")
                    }
            }
        }

        if (entry.beforeTimers.isNotEmpty() || entry.afterTimers.isNotEmpty()) {
            when {
                entry.beforeTimers.isEmpty() ->
                    bullets.add("Remove ${entry.afterTimers.size} timer(s)")
                entry.afterTimers.isEmpty() ->
                    bullets.add("Restore ${entry.beforeTimers.size} deleted timer(s)")
                else ->
                    entry.beforeTimers.take(2).forEach { t ->
                        bullets.add("Revert timer \"${t.label}\" (${formatDurationCompact(t.durationSeconds)})")
                    }
            }
        }

        if (entry.beforeTags.isNotEmpty() || entry.afterTags.isNotEmpty()) {
            if (entry.beforeTags.isEmpty()) {
                entry.afterTags.take(2).forEach { bullets.add("Remove tag \"${it.name}\"") }
            } else if (entry.afterTags.isEmpty()) {
                entry.beforeTags.take(2).forEach { bullets.add("Restore deleted tag \"${it.name}\"") }
            }
        }

        val bp = entry.beforePrefs
        val ap = entry.afterPrefs
        if (bp != null && ap != null) {
            if (bp.darkTheme != null && bp.darkTheme != ap.darkTheme) {
                bullets.add("Switch back to ${if (bp.darkTheme) "Dark Obsidian" else "Editorial Light"}")
            }
            if (bp.typographyThemeId != null && bp.typographyThemeId != ap.typographyThemeId) {
                bullets.add("Restore font pairing: ${AppTypographyTheme.fromId(bp.typographyThemeId).displayName}")
            }
            if (bp.toPreferenceFieldsMap().any { (k, v) -> k.endsWith("ColorName") && ap.toPreferenceFieldsMap()[k] != v }) {
                bullets.add("Restore previous section accent colors")
            }
            val otherSettingChanged = listOf(
                bp.autoAlarmEnabled != ap.autoAlarmEnabled,
                bp.autoAlarmLeadMinutes != ap.autoAlarmLeadMinutes,
                bp.autoTimerEnabled != ap.autoTimerEnabled,
                bp.earlyAlertEnabled != ap.earlyAlertEnabled,
                bp.autoSyncEnabled != ap.autoSyncEnabled
            ).any { it }
            if (otherSettingChanged) {
                bullets.add("Restore previous automation settings")
            }
        }

        if (bullets.isEmpty() && entry.detail.isNotBlank()) {
            bullets.add(entry.detail)
        }
        return bullets
    }

    fun formatTimestamp(timestampMillis: Long): String {
        val fmt = SimpleDateFormat("MMM d • hh:mm:ss a", Locale.US)
        return fmt.format(Date(timestampMillis))
    }
}

object GlobalUndoStore {
    private const val PREFS_NAME = "chronosync_global_undo_v1"

    private fun undoKey(userId: String): String = "undo_${userId.trim().ifBlank { "guest" }}"
    private fun redoKey(userId: String): String = "redo_${userId.trim().ifBlank { "guest" }}"

    fun loadUndoStack(context: Context, userId: String): List<GlobalUndoEntry> =
        loadList(context, undoKey(userId))

    fun saveUndoStack(context: Context, userId: String, entries: List<GlobalUndoEntry>) =
        saveList(context, undoKey(userId), entries)

    fun loadRedoStack(context: Context, userId: String): List<GlobalUndoEntry> =
        loadList(context, redoKey(userId))

    fun saveRedoStack(context: Context, userId: String, entries: List<GlobalUndoEntry>) =
        saveList(context, redoKey(userId), entries)

    private fun loadList(context: Context, key: String): List<GlobalUndoEntry> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(key, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val domain = runCatching {
                        UndoDomain.valueOf(obj.optString("domain", UndoDomain.SCHEDULES.name))
                    }.getOrDefault(UndoDomain.SCHEDULES)
                    add(
                        GlobalUndoEntry(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                            domain = domain,
                            title = obj.optString("title", ""),
                            detail = obj.optString("detail", ""),
                            beforeSchedules = decodeSchedules(obj.optJSONArray("beforeSchedules")),
                            afterSchedules = decodeSchedules(obj.optJSONArray("afterSchedules")),
                            beforeAlarms = decodeAlarms(obj.optJSONArray("beforeAlarms")),
                            afterAlarms = decodeAlarms(obj.optJSONArray("afterAlarms")),
                            beforeTimers = decodeTimers(obj.optJSONArray("beforeTimers")),
                            afterTimers = decodeTimers(obj.optJSONArray("afterTimers")),
                            beforeTags = decodeTags(obj.optJSONArray("beforeTags")),
                            afterTags = decodeTags(obj.optJSONArray("afterTags")),
                            beforePrefs = decodePrefs(obj.optJSONObject("beforePrefs")),
                            afterPrefs = decodePrefs(obj.optJSONObject("afterPrefs"))
                        )
                    )
                }
            }.take(GlobalUndoPlanner.MAX_UNDO_ENTRIES)
        }.getOrDefault(emptyList())
    }

    private fun saveList(context: Context, key: String, entries: List<GlobalUndoEntry>) {
        val arr = JSONArray()
        entries.take(GlobalUndoPlanner.MAX_UNDO_ENTRIES).forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("timestampMillis", e.timestampMillis)
                    put("domain", e.domain.name)
                    put("title", e.title)
                    put("detail", e.detail)
                    put("beforeSchedules", encodeSchedules(e.beforeSchedules))
                    put("afterSchedules", encodeSchedules(e.afterSchedules))
                    put("beforeAlarms", encodeAlarms(e.beforeAlarms))
                    put("afterAlarms", encodeAlarms(e.afterAlarms))
                    put("beforeTimers", encodeTimers(e.beforeTimers))
                    put("afterTimers", encodeTimers(e.afterTimers))
                    put("beforeTags", encodeTags(e.beforeTags))
                    put("afterTags", encodeTags(e.afterTags))
                    e.beforePrefs?.let { put("beforePrefs", encodePrefs(it)) }
                    e.afterPrefs?.let { put("afterPrefs", encodePrefs(it)) }
                }
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, arr.toString())
            .apply()
    }

    private fun encodeSchedules(list: List<ScheduleSnapshotRecord>): JSONArray = JSONArray().apply {
        list.forEach { s ->
            put(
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
    }

    private fun decodeSchedules(arr: JSONArray?): List<ScheduleSnapshotRecord> {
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

    private fun encodeAlarms(list: List<AlarmSnapshotRecord>): JSONArray = JSONArray().apply {
        list.forEach { a ->
            put(
                JSONObject().apply {
                    put("id", a.id)
                    put("label", a.label)
                    put("timeMinutes", a.timeMinutes)
                    put("enabled", a.enabled)
                    put("fromSchedule", a.fromSchedule)
                    put("scheduleId", a.scheduleId)
                    put("tagId", a.tagId)
                    put("repeatDaily", a.repeatDaily)
                }
            )
        }
    }

    private fun decodeAlarms(arr: JSONArray?): List<AlarmSnapshotRecord> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    AlarmSnapshotRecord(
                        id = obj.optString("id", ""),
                        label = obj.optString("label", ""),
                        timeMinutes = obj.optLong("timeMinutes", 480L),
                        enabled = obj.optBoolean("enabled", true),
                        fromSchedule = obj.optBoolean("fromSchedule", false),
                        scheduleId = obj.optString("scheduleId", ""),
                        tagId = obj.optString("tagId", ""),
                        repeatDaily = obj.optBoolean("repeatDaily", true)
                    )
                )
            }
        }
    }

    private fun encodeTimers(list: List<TimerSnapshotRecord>): JSONArray = JSONArray().apply {
        list.forEach { t ->
            put(
                JSONObject().apply {
                    put("id", t.id)
                    put("label", t.label)
                    put("durationSeconds", t.durationSeconds)
                    put("selectedForBatch", t.selectedForBatch)
                    put("fromSchedule", t.fromSchedule)
                    put("scheduleId", t.scheduleId)
                    put("groupName", t.groupName)
                }
            )
        }
    }

    private fun decodeTimers(arr: JSONArray?): List<TimerSnapshotRecord> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    TimerSnapshotRecord(
                        id = obj.optString("id", ""),
                        label = obj.optString("label", ""),
                        durationSeconds = obj.optLong("durationSeconds", 300L),
                        selectedForBatch = obj.optBoolean("selectedForBatch", true),
                        fromSchedule = obj.optBoolean("fromSchedule", false),
                        scheduleId = obj.optString("scheduleId", ""),
                        groupName = obj.optString("groupName", "General")
                    )
                )
            }
        }
    }

    private fun encodeTags(list: List<TagSnapshotRecord>): JSONArray = JSONArray().apply {
        list.forEach { t ->
            put(
                JSONObject().apply {
                    put("id", t.id)
                    put("name", t.name)
                    put("colorName", t.colorName)
                    put("permanent", t.permanent)
                    put("durationHours", t.durationHours)
                    put("sortOrder", t.sortOrder)
                }
            )
        }
    }

    private fun decodeTags(arr: JSONArray?): List<TagSnapshotRecord> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    TagSnapshotRecord(
                        id = obj.optString("id", ""),
                        name = obj.optString("name", ""),
                        colorName = obj.optString("colorName", "Magenta"),
                        permanent = obj.optBoolean("permanent", true),
                        durationHours = obj.optLong("durationHours", 0L),
                        sortOrder = obj.optLong("sortOrder", 3L)
                    )
                )
            }
        }
    }

    private fun encodePrefs(p: PreferencesSnapshotRecord): JSONObject = JSONObject().apply {
        p.collegeColorName?.let { put("collegeColorName", it) }
        p.vacationColorName?.let { put("vacationColorName", it) }
        p.addItemColorName?.let { put("addItemColorName", it) }
        p.alarmsColorName?.let { put("alarmsColorName", it) }
        p.timersColorName?.let { put("timersColorName", it) }
        p.aiColorName?.let { put("aiColorName", it) }
        p.tagsColorName?.let { put("tagsColorName", it) }
        p.settingsColorName?.let { put("settingsColorName", it) }
        p.darkTheme?.let { put("darkTheme", it) }
        p.autoAlarmEnabled?.let { put("autoAlarmEnabled", it) }
        p.autoAlarmLeadMinutes?.let { put("autoAlarmLeadMinutes", it) }
        p.autoTimerEnabled?.let { put("autoTimerEnabled", it) }
        p.earlyAlertEnabled?.let { put("earlyAlertEnabled", it) }
        p.autoSyncEnabled?.let { put("autoSyncEnabled", it) }
        p.typographyThemeId?.let { put("typographyThemeId", it) }
    }

    private fun decodePrefs(obj: JSONObject?): PreferencesSnapshotRecord? {
        if (obj == null) return null
        return PreferencesSnapshotRecord(
            collegeColorName = if (obj.has("collegeColorName")) obj.optString("collegeColorName") else null,
            vacationColorName = if (obj.has("vacationColorName")) obj.optString("vacationColorName") else null,
            addItemColorName = if (obj.has("addItemColorName")) obj.optString("addItemColorName") else null,
            alarmsColorName = if (obj.has("alarmsColorName")) obj.optString("alarmsColorName") else null,
            timersColorName = if (obj.has("timersColorName")) obj.optString("timersColorName") else null,
            aiColorName = if (obj.has("aiColorName")) obj.optString("aiColorName") else null,
            tagsColorName = if (obj.has("tagsColorName")) obj.optString("tagsColorName") else null,
            settingsColorName = if (obj.has("settingsColorName")) obj.optString("settingsColorName") else null,
            darkTheme = if (obj.has("darkTheme")) obj.optBoolean("darkTheme") else null,
            autoAlarmEnabled = if (obj.has("autoAlarmEnabled")) obj.optBoolean("autoAlarmEnabled") else null,
            autoAlarmLeadMinutes = if (obj.has("autoAlarmLeadMinutes")) obj.optLong("autoAlarmLeadMinutes") else null,
            autoTimerEnabled = if (obj.has("autoTimerEnabled")) obj.optBoolean("autoTimerEnabled") else null,
            earlyAlertEnabled = if (obj.has("earlyAlertEnabled")) obj.optBoolean("earlyAlertEnabled") else null,
            autoSyncEnabled = if (obj.has("autoSyncEnabled")) obj.optBoolean("autoSyncEnabled") else null,
            typographyThemeId = if (obj.has("typographyThemeId")) obj.optString("typographyThemeId") else null
        )
    }
}
