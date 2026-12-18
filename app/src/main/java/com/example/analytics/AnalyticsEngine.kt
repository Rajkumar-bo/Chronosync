package com.example.analytics

import android.content.Context
import com.example.data.ActiveTimerRun
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.todayDateKey
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

enum class AttendanceHealthBand {
    HEALTHY, // >= 75%
    CAUTION, // 60% - 74%
    LOW,     // < 60%
    NO_DATA
}

data class TagDailyRecord(
    val tagId: String,
    val attendedCount: Int,
    val totalCount: Int,
    val plannedMinutes: Long,
    val completedMinutes: Long
)

data class DailyAnalyticsRecord(
    val dateKey: String,
    val attendedCount: Int,
    val totalCount: Int,
    val plannedMinutes: Long,
    val completedMinutes: Long,
    val tagBreakdown: Map<String, TagDailyRecord> = emptyMap(),
    val attendedScheduleIds: Set<String> = emptySet(),
    val scheduledIds: Set<String> = emptySet()
)

data class StudyCategorySlice(
    val tagId: String,
    val tagName: String,
    val colorName: String,
    val plannedMinutes: Long,
    val completedMinutes: Long,
    val sharePercent: Float,
    val sessionCount: Int,
    val attendedCount: Int
)

data class TimeOfDayBucket(
    val id: String,
    val label: String,
    val rangeLabel: String,
    val plannedMinutes: Long,
    val completedMinutes: Long,
    val sharePercent: Float,
    val sessionCount: Int
)

data class TagAttendanceStat(
    val tagId: String,
    val tagName: String,
    val colorName: String,
    val attendedCount: Int,
    val totalCount: Int,
    val percentage: Float,
    val healthBand: AttendanceHealthBand
)

data class SubjectAttendanceStat(
    val schedule: ScheduleItem,
    val tagName: String,
    val colorName: String,
    val attendedCount: Int,
    val totalCount: Int,
    val percentage: Float,
    val attendedToday: Boolean,
    val healthBand: AttendanceHealthBand
)

data class DailyTrendPoint(
    val dateKey: String,
    val dayLabel: String,
    val isToday: Boolean,
    val hasData: Boolean,
    val attendancePercent: Float,
    val attendedCount: Int,
    val totalCount: Int,
    val completedMinutes: Long,
    val plannedMinutes: Long
)

data class AnalyticsDashboardSnapshot(
    val filterTagId: String?,
    val overallAttendancePercent: Float,
    val overallHealthBand: AttendanceHealthBand,
    val overallAttendedSessions: Int,
    val overallTotalSessions: Int,
    val todayAttendancePercent: Float,
    val todayAttendedCount: Int,
    val todayTotalCount: Int,
    val totalPlannedMinutesToday: Long,
    val completedStudyMinutesToday: Long,
    val activeTimerFocusMinutes: Long,
    val averageSessionMinutes: Long,
    val recordedDaysCount: Int,
    val streakDays: Int,
    val categoryDistribution: List<StudyCategorySlice>,
    val timeOfDayDistribution: List<TimeOfDayBucket>,
    val tagAttendance: List<TagAttendanceStat>,
    val subjectAttendance: List<SubjectAttendanceStat>,
    val sevenDayTrend: List<DailyTrendPoint>
)

object AnalyticsEngine {

    const val TARGET_ATTENDANCE_PERCENT = 75f

    fun healthBandFor(percent: Float, totalCount: Int): AttendanceHealthBand = when {
        totalCount <= 0 -> AttendanceHealthBand.NO_DATA
        percent >= TARGET_ATTENDANCE_PERCENT -> AttendanceHealthBand.HEALTHY
        percent >= 60f -> AttendanceHealthBand.CAUTION
        else -> AttendanceHealthBand.LOW
    }

    fun buildDailyRecordFromSchedules(
        dateKey: String,
        schedules: List<ScheduleItem>
    ): DailyAnalyticsRecord {
        val dayIso = com.example.data.weekdayIsoFromDateKey(dateKey)
        val active = schedules.filter { it.enabled && (dayIso == null || it.runsOnDay(dayIso)) }
        val byTag = active.groupBy { it.tagId.ifBlank { BuiltInTags.COLLEGE } }
        val tagMap = byTag.mapValues { (tagId, list) ->
            val attended = list.filter { it.isCompletedToday(dateKey) }
            TagDailyRecord(
                tagId = tagId,
                attendedCount = attended.size,
                totalCount = list.size,
                plannedMinutes = list.sumOf { it.durationMinutes.coerceAtLeast(0L) },
                completedMinutes = attended.sumOf { it.durationMinutes.coerceAtLeast(0L) }
            )
        }
        val attendedAll = active.filter { it.isCompletedToday(dateKey) }
        return DailyAnalyticsRecord(
            dateKey = dateKey,
            attendedCount = attendedAll.size,
            totalCount = active.size,
            plannedMinutes = active.sumOf { it.durationMinutes.coerceAtLeast(0L) },
            completedMinutes = attendedAll.sumOf { it.durationMinutes.coerceAtLeast(0L) },
            tagBreakdown = tagMap,
            attendedScheduleIds = attendedAll.map { it.id }.toSet(),
            scheduledIds = active.map { it.id }.toSet()
        )
    }

    fun computeSnapshot(
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag>,
        activeTimers: List<ActiveTimerRun>,
        historyByDate: Map<String, DailyAnalyticsRecord>,
        todayKey: String = todayDateKey(),
        filterTagId: String? = null
    ): AnalyticsDashboardSnapshot {
        val todayDayIso = com.example.data.weekdayIsoFromDateKey(todayKey)
        val enabledSchedules = schedules.filter { it.enabled && (todayDayIso == null || it.runsOnDay(todayDayIso)) }
        val filteredSchedules = if (filterTagId.isNullOrBlank()) {
            enabledSchedules
        } else {
            enabledSchedules.filter { it.tagId.equals(filterTagId, ignoreCase = true) }
        }

        // Merge live today's record with historical records (today always wins live)
        val todayLiveRecord = buildDailyRecordFromSchedules(todayKey, enabledSchedules)
        val mergedHistory = historyByDate.toMutableMap()
        if (todayLiveRecord.totalCount > 0 || mergedHistory.containsKey(todayKey)) {
            mergedHistory[todayKey] = todayLiveRecord
        }

        // Compute filtered daily totals across all recorded days (for overall attendance & streak)
        fun recordForFilter(record: DailyAnalyticsRecord): Pair<Int, Int> {
            if (filterTagId.isNullOrBlank()) {
                return record.attendedCount to record.totalCount
            }
            val tagEntry = record.tagBreakdown.entries
                .firstOrNull { it.key.equals(filterTagId, ignoreCase = true) }
                ?.value
            return (tagEntry?.attendedCount ?: 0) to (tagEntry?.totalCount ?: 0)
        }

        fun minutesForFilter(record: DailyAnalyticsRecord): Pair<Long, Long> {
            if (filterTagId.isNullOrBlank()) {
                return record.completedMinutes to record.plannedMinutes
            }
            val tagEntry = record.tagBreakdown.entries
                .firstOrNull { it.key.equals(filterTagId, ignoreCase = true) }
                ?.value
            return (tagEntry?.completedMinutes ?: 0L) to (tagEntry?.plannedMinutes ?: 0L)
        }

        var overallAttended = 0
        var overallTotal = 0
        var recordedDaysWithData = 0
        mergedHistory.values.forEach { record ->
            val (att, tot) = recordForFilter(record)
            if (tot > 0) {
                recordedDaysWithData++
                overallAttended += att
                overallTotal += tot
            }
        }

        val overallAttendancePercent = if (overallTotal > 0) {
            (overallAttended.toFloat() / overallTotal.toFloat()) * 100f
        } else 0f

        val todayAttendedList = filteredSchedules.filter { it.isCompletedToday(todayKey) }
        val todayAttendedCount = todayAttendedList.size
        val todayTotalCount = filteredSchedules.size
        val todayAttendancePercent = if (todayTotalCount > 0) {
            (todayAttendedCount.toFloat() / todayTotalCount.toFloat()) * 100f
        } else 0f

        val totalPlannedMinutesToday = filteredSchedules.sumOf { it.durationMinutes.coerceAtLeast(0L) }
        val completedStudyMinutesToday = todayAttendedList.sumOf { it.durationMinutes.coerceAtLeast(0L) }

        val activeTimerFocusMinutes = activeTimers
            .filter { run ->
                filterTagId.isNullOrBlank() || run.tagId.equals(filterTagId, ignoreCase = true)
            }
            .sumOf { run ->
                val elapsedSec = (run.totalSeconds - run.remainingSeconds).coerceAtLeast(0L)
                elapsedSec / 60L
            }

        val averageSessionMinutes = if (filteredSchedules.isNotEmpty()) {
            (totalPlannedMinutesToday.toFloat() / filteredSchedules.size.toFloat()).roundToInt().toLong()
        } else 0L

        // Study Time Distribution by Tag/Category (always computed across all tags or filtered tag)
        val totalCategoryMinutes = filteredSchedules.sumOf { it.durationMinutes.coerceAtLeast(1L) }.coerceAtLeast(1L)
        val categoryDistribution = filteredSchedules
            .groupBy { it.tagId.ifBlank { BuiltInTags.COLLEGE } }
            .map { (tagId, items) ->
                val planned = items.sumOf { it.durationMinutes.coerceAtLeast(0L) }
                val attendedItems = items.filter { it.isCompletedToday(todayKey) }
                val completed = attendedItems.sumOf { it.durationMinutes.coerceAtLeast(0L) }
                StudyCategorySlice(
                    tagId = tagId,
                    tagName = BuiltInTags.displayName(tagId, customTags),
                    colorName = resolveTagColorName(tagId, customTags),
                    plannedMinutes = planned,
                    completedMinutes = completed,
                    sharePercent = (planned.toFloat() / totalCategoryMinutes.toFloat()) * 100f,
                    sessionCount = items.size,
                    attendedCount = attendedItems.size
                )
            }
            .sortedByDescending { it.plannedMinutes }

        // Study Time Distribution by Time-of-Day Slot
        val bucketDefs = listOf(
            Triple("morning", "Morning", "5 AM–12 PM"),
            Triple("afternoon", "Afternoon", "12–5 PM"),
            Triple("evening", "Evening", "5–9 PM"),
            Triple("night", "Night", "9 PM–5 AM")
        )
        val timeOfDayDistribution = bucketDefs.map { (id, label, range) ->
            val items = filteredSchedules.filter { timeBucketIdFor(it.timeMinutes) == id }
            val planned = items.sumOf { it.durationMinutes.coerceAtLeast(0L) }
            val completed = items.filter { it.isCompletedToday(todayKey) }
                .sumOf { it.durationMinutes.coerceAtLeast(0L) }
            TimeOfDayBucket(
                id = id,
                label = label,
                rangeLabel = range,
                plannedMinutes = planned,
                completedMinutes = completed,
                sharePercent = if (totalPlannedMinutesToday > 0L) {
                    (planned.toFloat() / totalPlannedMinutesToday.toFloat()) * 100f
                } else 0f,
                sessionCount = items.size
            )
        }

        // Attendance Percentage by Tag (across mergedHistory so historical attendance counts too)
        val allTagIds = buildSet {
            enabledSchedules.forEach { add(it.tagId.ifBlank { BuiltInTags.COLLEGE }) }
            mergedHistory.values.forEach { rec -> addAll(rec.tagBreakdown.keys) }
        }
        val tagAttendance = allTagIds
            .filter { filterTagId.isNullOrBlank() || it.equals(filterTagId, ignoreCase = true) }
            .mapNotNull { tagId ->
                var attended = 0
                var total = 0
                mergedHistory.values.forEach { rec ->
                    val entry = rec.tagBreakdown.entries
                        .firstOrNull { it.key.equals(tagId, ignoreCase = true) }
                        ?.value
                    if (entry != null) {
                        attended += entry.attendedCount
                        total += entry.totalCount
                    }
                }
                if (total <= 0) return@mapNotNull null
                val pct = (attended.toFloat() / total.toFloat()) * 100f
                TagAttendanceStat(
                    tagId = tagId,
                    tagName = BuiltInTags.displayName(tagId, customTags),
                    colorName = resolveTagColorName(tagId, customTags),
                    attendedCount = attended,
                    totalCount = total,
                    percentage = pct,
                    healthBand = healthBandFor(pct, total)
                )
            }
            .sortedByDescending { it.totalCount }

        // Per-Session / Subject Attendance Stats
        val subjectAttendance = filteredSchedules
            .sortedBy { it.timeMinutes }
            .map { item ->
                var attended = 0
                var total = 0
                mergedHistory.values.forEach { rec ->
                    if (item.id in rec.scheduledIds) {
                        total++
                        if (item.id in rec.attendedScheduleIds) {
                            attended++
                        }
                    }
                }
                if (total == 0) {
                    total = 1
                    attended = if (item.isCompletedToday(todayKey)) 1 else 0
                }
                val pct = (attended.toFloat() / total.toFloat()) * 100f
                SubjectAttendanceStat(
                    schedule = item,
                    tagName = BuiltInTags.displayName(item.tagId, customTags),
                    colorName = resolveTagColorName(item.tagId, customTags),
                    attendedCount = attended,
                    totalCount = total,
                    percentage = pct,
                    attendedToday = item.isCompletedToday(todayKey),
                    healthBand = healthBandFor(pct, total)
                )
            }

        // Last 7 days trend
        val last7Keys = recentDateKeys(todayKey, count = 7)
        val sevenDayTrend = last7Keys.mapIndexed { idx, key ->
            val rec = mergedHistory[key]
            val (att, tot) = if (rec != null) recordForFilter(rec) else (0 to 0)
            val (compMin, planMin) = if (rec != null) minutesForFilter(rec) else (0L to 0L)
            val isToday = idx == last7Keys.lastIndex
            val pct = if (tot > 0) (att.toFloat() / tot.toFloat()) * 100f else 0f
            DailyTrendPoint(
                dateKey = key,
                dayLabel = if (isToday) "Today" else shortWeekdayLabel(key),
                isToday = isToday,
                hasData = tot > 0,
                attendancePercent = pct,
                attendedCount = att,
                totalCount = tot,
                completedMinutes = compMin,
                plannedMinutes = planMin
            )
        }

        val streakDays = computeStreakDays(todayKey, mergedHistory) { rec ->
            val (att, _) = recordForFilter(rec)
            att > 0
        }

        return AnalyticsDashboardSnapshot(
            filterTagId = filterTagId,
            overallAttendancePercent = overallAttendancePercent,
            overallHealthBand = healthBandFor(overallAttendancePercent, overallTotal),
            overallAttendedSessions = overallAttended,
            overallTotalSessions = overallTotal,
            todayAttendancePercent = todayAttendancePercent,
            todayAttendedCount = todayAttendedCount,
            todayTotalCount = todayTotalCount,
            totalPlannedMinutesToday = totalPlannedMinutesToday,
            completedStudyMinutesToday = completedStudyMinutesToday,
            activeTimerFocusMinutes = activeTimerFocusMinutes,
            averageSessionMinutes = averageSessionMinutes,
            recordedDaysCount = recordedDaysWithData,
            streakDays = streakDays,
            categoryDistribution = categoryDistribution,
            timeOfDayDistribution = timeOfDayDistribution,
            tagAttendance = tagAttendance,
            subjectAttendance = subjectAttendance,
            sevenDayTrend = sevenDayTrend
        )
    }

    fun timeBucketIdFor(timeMinutes: Long): String {
        val normalized = ((timeMinutes % 1440L) + 1440L) % 1440L
        return when (normalized) {
            in 300L..719L -> "morning"     // 5:00 AM - 11:59 AM
            in 720L..1019L -> "afternoon"  // 12:00 PM - 4:59 PM
            in 1020L..1259L -> "evening"   // 5:00 PM - 8:59 PM
            else -> "night"                // 9:00 PM - 4:59 AM
        }
    }

    fun resolveTagColorName(tagId: String, customTags: List<CustomTag>): String {
        return when (tagId.lowercase(Locale.US)) {
            BuiltInTags.COLLEGE -> "Cobalt"
            BuiltInTags.VACATION -> "Coral"
            BuiltInTags.CALL_LIST -> "Teal"
            else -> customTags.firstOrNull { it.id.equals(tagId, ignoreCase = true) }
                ?.colorName?.takeIf { it.isNotBlank() }
                ?: "Violet"
        }
    }

    fun formatStudyMinutes(minutes: Long): String {
        val safe = minutes.coerceAtLeast(0L)
        val hours = safe / 60L
        val mins = safe % 60L
        return when {
            hours > 0L && mins > 0L -> "${hours}h ${mins}m"
            hours > 0L -> "${hours}h"
            else -> "${mins}m"
        }
    }

    internal fun recentDateKeys(todayKey: String, count: Int): List<String> {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        val parsed = runCatching { parser.parse(todayKey) }.getOrNull()
        if (parsed != null) {
            cal.time = parsed
        }
        cal.add(Calendar.DAY_OF_YEAR, -(count - 1))
        return buildList(count) {
            repeat(count) {
                add(parser.format(cal.time))
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        }
    }

    internal fun shortWeekdayLabel(dateKey: String): String {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val out = SimpleDateFormat("EEE", Locale.US)
        val date = runCatching { parser.parse(dateKey) }.getOrNull() ?: return dateKey.takeLast(2)
        return out.format(date)
    }

    private fun computeStreakDays(
        todayKey: String,
        historyByDate: Map<String, DailyAnalyticsRecord>,
        predicate: (DailyAnalyticsRecord) -> Boolean
    ): Int {
        val keys = recentDateKeys(todayKey, count = 30).asReversed()
        var streak = 0
        for ((index, key) in keys.withIndex()) {
            val rec = historyByDate[key]
            if (rec != null && predicate(rec)) {
                streak++
            } else if (index == 0) {
                // Allow streak to continue if today hasn't had a completed session yet
                continue
            } else {
                break
            }
        }
        return streak
    }
}

/**
 * Lightweight local SharedPreferences store that records daily attendance & study snapshots
 * for up to 30 days so the Analytics Dashboard shows authentic multi-day attendance trends
 * without altering Firestore security rules or document schemas.
 */
object AnalyticsHistoryStore {
    private const val PREFS_PREFIX = "chronosync_analytics_history_"
    private const val KEY_RECORDS_JSON = "daily_records_v1"
    private const val MAX_RETAINED_DAYS = 30

    fun load(context: Context, userId: String): Map<String, DailyAnalyticsRecord> {
        val prefs = context.applicationContext.getSharedPreferences(
            PREFS_PREFIX + userId.ifBlank { "default" },
            Context.MODE_PRIVATE
        )
        val raw = prefs.getString(KEY_RECORDS_JSON, null) ?: return emptyMap()
        return deserialize(raw)
    }

    fun recordSnapshot(
        context: Context,
        userId: String,
        dateKey: String,
        schedules: List<ScheduleItem>
    ): Map<String, DailyAnalyticsRecord> {
        val existing = load(context, userId).toMutableMap()
        val live = AnalyticsEngine.buildDailyRecordFromSchedules(dateKey, schedules)
        if (live.totalCount > 0 || existing.containsKey(dateKey)) {
            existing[dateKey] = live
        }
        val trimmed = existing.entries
            .sortedBy { it.key }
            .takeLast(MAX_RETAINED_DAYS)
            .associate { it.key to it.value }

        val prefs = context.applicationContext.getSharedPreferences(
            PREFS_PREFIX + userId.ifBlank { "default" },
            Context.MODE_PRIVATE
        )
        prefs.edit().putString(KEY_RECORDS_JSON, serialize(trimmed)).apply()
        return trimmed
    }

    fun serialize(records: Map<String, DailyAnalyticsRecord>): String {
        val root = JSONObject()
        records.forEach { (dateKey, rec) ->
            val obj = JSONObject().apply {
                put("dateKey", rec.dateKey)
                put("attendedCount", rec.attendedCount)
                put("totalCount", rec.totalCount)
                put("plannedMinutes", rec.plannedMinutes)
                put("completedMinutes", rec.completedMinutes)
                val tagsObj = JSONObject()
                rec.tagBreakdown.forEach { (tagId, t) ->
                    tagsObj.put(
                        tagId,
                        JSONObject().apply {
                            put("attendedCount", t.attendedCount)
                            put("totalCount", t.totalCount)
                            put("plannedMinutes", t.plannedMinutes)
                            put("completedMinutes", t.completedMinutes)
                        }
                    )
                }
                put("tagBreakdown", tagsObj)
                put("attendedIds", JSONArray(rec.attendedScheduleIds.toList()))
                put("scheduledIds", JSONArray(rec.scheduledIds.toList()))
            }
            root.put(dateKey, obj)
        }
        return root.toString()
    }

    fun deserialize(rawJson: String): Map<String, DailyAnalyticsRecord> {
        if (rawJson.isBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(rawJson)
            val result = linkedMapOf<String, DailyAnalyticsRecord>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val dateKey = keys.next()
                val obj = root.optJSONObject(dateKey) ?: continue
                val tagsObj = obj.optJSONObject("tagBreakdown")
                val tagMap = linkedMapOf<String, TagDailyRecord>()
                if (tagsObj != null) {
                    val tKeys = tagsObj.keys()
                    while (tKeys.hasNext()) {
                        val tagId = tKeys.next()
                        val tObj = tagsObj.optJSONObject(tagId) ?: continue
                        tagMap[tagId] = TagDailyRecord(
                            tagId = tagId,
                            attendedCount = tObj.optInt("attendedCount", 0),
                            totalCount = tObj.optInt("totalCount", 0),
                            plannedMinutes = tObj.optLong("plannedMinutes", 0L),
                            completedMinutes = tObj.optLong("completedMinutes", 0L)
                        )
                    }
                }
                val attendedIds = linkedSetOf<String>()
                val attendedArr = obj.optJSONArray("attendedIds")
                if (attendedArr != null) {
                    for (i in 0 until attendedArr.length()) {
                        attendedArr.optString(i).takeIf { it.isNotBlank() }?.let(attendedIds::add)
                    }
                }
                val scheduledIds = linkedSetOf<String>()
                val scheduledArr = obj.optJSONArray("scheduledIds")
                if (scheduledArr != null) {
                    for (i in 0 until scheduledArr.length()) {
                        scheduledArr.optString(i).takeIf { it.isNotBlank() }?.let(scheduledIds::add)
                    }
                }
                result[dateKey] = DailyAnalyticsRecord(
                    dateKey = obj.optString("dateKey", dateKey),
                    attendedCount = obj.optInt("attendedCount", 0),
                    totalCount = obj.optInt("totalCount", 0),
                    plannedMinutes = obj.optLong("plannedMinutes", 0L),
                    completedMinutes = obj.optLong("completedMinutes", 0L),
                    tagBreakdown = tagMap,
                    attendedScheduleIds = attendedIds,
                    scheduledIds = scheduledIds
                )
            }
            result.toMap()
        }.getOrDefault(emptyMap())
    }
}
