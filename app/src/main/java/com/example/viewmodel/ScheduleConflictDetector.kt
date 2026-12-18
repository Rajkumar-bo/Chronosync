package com.example.viewmodel

import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.formatTime12h

enum class ConflictSeverity(val label: String) {
    SEVERE("Major Overlap"),
    MODERATE("Overlap"),
    TIGHT_OVERLAP("Minor Overlap")
}

data class ScheduleConflictPair(
    val first: ScheduleItem,
    val second: ScheduleItem,
    val overlapStartMinutes: Long,
    val overlapEndMinutes: Long,
    val overlapMinutes: Long,
    val severity: ConflictSeverity,
    val sameTag: Boolean
) {
    fun overlapWindowText(): String =
        "${formatTime12h(overlapStartMinutes)} – ${formatTime12h(overlapEndMinutes)} (${overlapMinutes}m)"
}

data class FreeTimeGap(
    val startMinutes: Long,
    val endMinutes: Long
) {
    val durationMinutes: Long get() = (endMinutes - startMinutes).coerceAtLeast(0L)
}

data class ScheduleConflictReport(
    val conflicts: List<ScheduleConflictPair> = emptyList(),
    val conflictingScheduleIds: Set<String> = emptySet(),
    val overlapMinutesByScheduleId: Map<String, Long> = emptyMap(),
    val freeGaps: List<FreeTimeGap> = emptyList()
) {
    val hasConflicts: Boolean get() = conflicts.isNotEmpty()
}

data class AiConflictMove(
    val scheduleId: String,
    val scheduleTitle: String,
    val originalTimeMinutes: Long,
    val suggestedTimeMinutes: Long,
    val durationMinutes: Long,
    val reason: String
)

data class AiConflictResolutionOption(
    val optionTitle: String,
    val strategyBadge: String,
    val summary: String,
    val moves: List<AiConflictMove>,
    val remainingConflictCount: Int = 0
)

data class AiConflictResolutionResponse(
    val analysis: String,
    val options: List<AiConflictResolutionOption>,
    val providerUsed: String = "Gemini AI"
)

/**
 * Pure Kotlin schedule overlap detector, free-gap finder, and AI move simulator.
 * Zero Android runtime dependencies so all interval math is 100% unit-testable.
 */
object ScheduleConflictDetector {

    private const val DAY_WINDOW_START_MINUTES = 360L // 6:00 AM
    private const val DAY_WINDOW_END_MINUTES = 1380L  // 11:00 PM
    private const val MIN_USEFUL_GAP_MINUTES = 15L

    fun schedulesShareAnyDay(a: ScheduleItem, b: ScheduleItem): Boolean {
        return (1..7).any { day -> a.runsOnDay(day) && b.runsOnDay(day) }
    }

    fun detectConflicts(
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
        dayOfWeekIso: Int? = null
    ): ScheduleConflictReport {
        val active = schedules
            .filter { item ->
                item.enabled &&
                    !item.isExpired(nowMillis) &&
                    (dayOfWeekIso == null || item.runsOnDay(dayOfWeekIso))
            }
            .sortedWith(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }, { it.id }))

        if (active.size < 2) {
            return ScheduleConflictReport(
                freeGaps = computeFreeGaps(active)
            )
        }

        val conflicts = mutableListOf<ScheduleConflictPair>()
        val conflictingIds = mutableSetOf<String>()
        val overlapMap = mutableMapOf<String, Long>()

        for (i in active.indices) {
            val a = active[i]
            val aStart = a.timeMinutes.coerceIn(0L, 1439L)
            val aEnd = (aStart + a.durationMinutes.coerceAtLeast(1L)).coerceAtMost(1440L)

            for (j in (i + 1) until active.size) {
                val b = active[j]
                val bStart = b.timeMinutes.coerceIn(0L, 1439L)
                // Because active is sorted by timeMinutes, once bStart >= aEnd no later item overlaps a
                if (bStart >= aEnd) break
                if (dayOfWeekIso == null && !schedulesShareAnyDay(a, b)) continue

                val bEnd = (bStart + b.durationMinutes.coerceAtLeast(1L)).coerceAtMost(1440L)
                val overlapStart = maxOf(aStart, bStart)
                val overlapEnd = minOf(aEnd, bEnd)
                val overlapMin = overlapEnd - overlapStart
                if (overlapMin > 0L) {
                    val fullyContained = (aStart <= bStart && aEnd >= bEnd) || (bStart <= aStart && bEnd >= aEnd)
                    val severity = when {
                        fullyContained || overlapMin >= 20L -> ConflictSeverity.SEVERE
                        overlapMin >= 5L -> ConflictSeverity.MODERATE
                        else -> ConflictSeverity.TIGHT_OVERLAP
                    }
                    val sameTag = BuiltInTags.displayName(a.tagId, customTags)
                        .equals(BuiltInTags.displayName(b.tagId, customTags), ignoreCase = true)

                    conflicts.add(
                        ScheduleConflictPair(
                            first = a,
                            second = b,
                            overlapStartMinutes = overlapStart,
                            overlapEndMinutes = overlapEnd,
                            overlapMinutes = overlapMin,
                            severity = severity,
                            sameTag = sameTag
                        )
                    )
                    if (a.id.isNotBlank()) {
                        conflictingIds.add(a.id)
                        overlapMap[a.id] = maxOf(overlapMap[a.id] ?: 0L, overlapMin)
                    }
                    if (b.id.isNotBlank()) {
                        conflictingIds.add(b.id)
                        overlapMap[b.id] = maxOf(overlapMap[b.id] ?: 0L, overlapMin)
                    }
                }
            }
        }

        return ScheduleConflictReport(
            conflicts = conflicts,
            conflictingScheduleIds = conflictingIds,
            overlapMinutesByScheduleId = overlapMap,
            freeGaps = computeFreeGaps(active)
        )
    }

    fun computeFreeGaps(
        activeSchedules: List<ScheduleItem>,
        windowStartMinutes: Long = DAY_WINDOW_START_MINUTES,
        windowEndMinutes: Long = DAY_WINDOW_END_MINUTES
    ): List<FreeTimeGap> {
        val intervals = activeSchedules
            .filter { it.enabled }
            .map { item ->
                val start = item.timeMinutes.coerceIn(0L, 1439L)
                val end = (start + item.durationMinutes.coerceAtLeast(1L)).coerceAtMost(1440L)
                start to end
            }
            .filter { (start, end) -> end > windowStartMinutes && start < windowEndMinutes }
            .sortedBy { it.first }

        val merged = mutableListOf<Pair<Long, Long>>()
        for ((rawStart, rawEnd) in intervals) {
            val s = rawStart.coerceAtLeast(windowStartMinutes)
            val e = rawEnd.coerceAtMost(windowEndMinutes)
            if (merged.isEmpty()) {
                merged.add(s to e)
            } else {
                val last = merged.last()
                if (s <= last.second) {
                    merged[merged.lastIndex] = last.first to maxOf(last.second, e)
                } else {
                    merged.add(s to e)
                }
            }
        }

        val gaps = mutableListOf<FreeTimeGap>()
        var cursor = windowStartMinutes
        for ((busyStart, busyEnd) in merged) {
            if (busyStart - cursor >= MIN_USEFUL_GAP_MINUTES) {
                gaps.add(FreeTimeGap(startMinutes = cursor, endMinutes = busyStart))
            }
            cursor = maxOf(cursor, busyEnd)
        }
        if (windowEndMinutes - cursor >= MIN_USEFUL_GAP_MINUTES) {
            gaps.add(FreeTimeGap(startMinutes = cursor, endMinutes = windowEndMinutes))
        }
        return gaps
    }

    /**
     * Simulates applying [moves] to [schedules] and returns how many conflicts remain.
     */
    fun simulateMovesConflictCount(
        schedules: List<ScheduleItem>,
        moves: List<AiConflictMove>,
        customTags: List<CustomTag> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
        dayOfWeekIso: Int? = null
    ): Int {
        if (moves.isEmpty()) {
            return detectConflicts(schedules, customTags, nowMillis, dayOfWeekIso).conflicts.size
        }
        val moveById = moves.associateBy { it.scheduleId }
        val simulated = schedules.map { item ->
            val move = moveById[item.id]
            if (move != null) {
                item.copy(timeMinutes = move.suggestedTimeMinutes.coerceIn(0L, 1439L))
            } else {
                item
            }
        }
        return detectConflicts(simulated, customTags, nowMillis, dayOfWeekIso).conflicts.size
    }
}
