package com.example.viewmodel

import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.todayDateKey

data class HealthyShiftSlot(
    val sourceItem: ScheduleItem,
    val partIndex: Int,
    val partCount: Int,
    val resultingTitle: String,
    val originalTimeMinutes: Long,
    val shiftedStartMinutes: Long,
    val shiftedDurationMinutes: Long,
    val stretchBreakBeforeMinutes: Int = 0,
    val stretchBreakAfterMinutes: Int = 0,
    val deferredOverDailyCap: Boolean = false,
    val deferralReason: String = ""
) {
    val isPrimaryReplacement: Boolean get() = partIndex == 1
    val wasSplit: Boolean get() = partCount > 1
}

data class SkippedClassShiftPlan(
    val anchorStartMinutes: Long,
    val existingSeatedTodayMinutes: Int,
    val shiftedSittingMinutesToday: Int,
    val projectedDailySittingMinutes: Int,
    val dailySittingCapMinutes: Int,
    val maxContinuousMinutes: Int,
    val stretchBreakMinutes: Int,
    val enforceDailyCap: Boolean,
    val stretchBreakCount: Int,
    val totalStretchMinutes: Int,
    val splitClassCount: Int,
    val deferredCount: Int,
    val slots: List<HealthyShiftSlot>
) {
    val scheduledTodayCount: Int get() = slots.count { !it.deferredOverDailyCap }
    val selectedSourceClassCount: Int get() = slots.map { it.sourceItem.id }.toSet().size
    val exceedsDailyCap: Boolean get() = projectedDailySittingMinutes > dailySittingCapMinutes
}

/**
 * Pure-Kotlin planner that takes skipped classes selected from ANY custom or built-in section
 * and automatically shifts them into conflict-free windows while respecting:
 * 1) Max continuous sitting block length (splitting oversized classes with Part labels)
 * 2) Mandatory ergonomic stretch breaks between blocks
 * 3) Daily healthy sitting cap (deferring overflow safely instead of overloading today)
 */
object SkippedClassHealthyShifter {

    const val MIN_ANCHOR_MINUTES = 360L // 6:00 AM
    const val MAX_DAY_END_MINUTES = 1410L // 11:30 PM

    fun defaultAnchorStartMinutes(
        nowMinutes: Long = ScheduledMultiTimerPlanner.currentSecondsOfDay() / 60L
    ): Long {
        val clamped = nowMinutes.coerceIn(MIN_ANCHOR_MINUTES, 1320L)
        val roundedUp = ((clamped + 14L) / 15L) * 15L
        return roundedUp.coerceIn(MIN_ANCHOR_MINUTES, 1350L)
    }

    /**
     * Computes the end time (+ ergonomic break) of the latest class marked completed/taken today.
     */
    fun afterLastTakenClassMinutes(
        allSchedules: List<ScheduleItem>,
        selectedSkippedIds: Set<String> = emptySet(),
        todayKey: String = todayDateKey(),
        stretchBreakMinutes: Int = 5,
        dayOfWeekIso: Int? = null
    ): Long? {
        val lastTakenEnd = allSchedules
            .asSequence()
            .filter {
                it.id !in selectedSkippedIds &&
                    it.isCompletedToday(todayKey) &&
                    (dayOfWeekIso == null || it.runsOnDay(dayOfWeekIso))
            }
            .maxOfOrNull { (it.timeMinutes + it.durationMinutes.coerceAtLeast(1L)).coerceAtMost(1439L) }
            ?: return null
        return (lastTakenEnd + stretchBreakMinutes.coerceIn(0, 30)).coerceIn(MIN_ANCHOR_MINUTES, 1380L)
    }

    /**
     * Computes the start time strictly after the last taken or active unselected class (+ break).
     */
    fun afterLastClassStartMinutes(
        allSchedules: List<ScheduleItem>,
        selectedSkippedIds: Set<String> = emptySet(),
        todayKey: String = todayDateKey(),
        stretchBreakMinutes: Int = 5,
        nowMillis: Long = System.currentTimeMillis(),
        dayOfWeekIso: Int? = null
    ): Long? {
        val lastEnd = allSchedules
            .asSequence()
            .filter {
                it.id !in selectedSkippedIds &&
                    (dayOfWeekIso == null || it.runsOnDay(dayOfWeekIso)) &&
                    (it.isCompletedToday(todayKey) || (it.enabled && !it.isExpired(nowMillis)))
            }
            .maxOfOrNull { (it.timeMinutes + it.durationMinutes.coerceAtLeast(1L)).coerceAtMost(1439L) }
            ?: return null
        return (lastEnd + stretchBreakMinutes.coerceIn(0, 30)).coerceIn(MIN_ANCHOR_MINUTES, 1380L)
    }

    /**
     * Best default anchor: places skipped classes after the last taken/scheduled class (and not earlier than current time).
     */
    fun resolvedDefaultAnchorMinutes(
        allSchedules: List<ScheduleItem>,
        selectedSkippedIds: Set<String>,
        nowMinutes: Long = ScheduledMultiTimerPlanner.currentSecondsOfDay() / 60L,
        todayKey: String = todayDateKey(),
        stretchBreakMinutes: Int = 5,
        nowMillis: Long = System.currentTimeMillis(),
        dayOfWeekIso: Int? = null
    ): Long {
        val nowSlot = defaultAnchorStartMinutes(nowMinutes)
        val afterLast = afterLastClassStartMinutes(
            allSchedules = allSchedules,
            selectedSkippedIds = selectedSkippedIds,
            todayKey = todayKey,
            stretchBreakMinutes = stretchBreakMinutes,
            nowMillis = nowMillis,
            dayOfWeekIso = dayOfWeekIso
        )
        return maxOf(nowSlot, afterLast ?: nowSlot).coerceIn(MIN_ANCHOR_MINUTES, 1380L)
    }

    /**
     * Suggests classes likely skipped earlier today (not completed today and scheduled before [nowMinutes]).
     */
    fun suggestMissedTodayIds(
        schedules: List<ScheduleItem>,
        nowMinutes: Long = ScheduledMultiTimerPlanner.currentSecondsOfDay() / 60L,
        todayKey: String = todayDateKey(),
        tagFilterId: String? = null,
        customTags: List<CustomTag> = emptyList(),
        dayOfWeekIso: Int? = null
    ): Set<String> {
        return schedules
            .asSequence()
            .filter { item ->
                tagFilterId == null ||
                    ScheduledMultiTimerPlanner.matchesTag(tagFilterId, item.tagId, customTags)
            }
            .filter { item ->
                dayOfWeekIso == null || item.runsOnDay(dayOfWeekIso)
            }
            .filter { item ->
                !item.isCompletedToday(todayKey) && item.timeMinutes < nowMinutes
            }
            .map { it.id }
            .filter { it.isNotBlank() }
            .toSet()
    }

    /**
     * Splits [durationMinutes] into ergonomic chunks never exceeding [maxContinuousMinutes],
     * avoiding tiny <10m tail stubs when possible.
     */
    fun splitIntoHealthyChunks(
        durationMinutes: Long,
        maxContinuousMinutes: Int
    ): List<Long> {
        val total = durationMinutes.coerceIn(1L, 720L)
        val cap = maxContinuousMinutes.coerceIn(15, 60).toLong()
        if (total <= cap) return listOf(total)

        val chunks = mutableListOf<Long>()
        var remaining = total
        while (remaining > cap) {
            chunks.add(cap)
            remaining -= cap
        }
        if (remaining > 0L) {
            if (remaining < 10L && chunks.isNotEmpty()) {
                val combined = chunks.removeAt(chunks.lastIndex) + remaining
                val firstHalf = (combined + 1L) / 2L
                val secondHalf = combined - firstHalf
                chunks.add(firstHalf)
                chunks.add(secondHalf)
            } else {
                chunks.add(remaining)
            }
        }
        return chunks
    }

    fun planHealthyShift(
        allSchedules: List<ScheduleItem>,
        selectedSkippedIds: Set<String>,
        anchorStartMinutes: Long = defaultAnchorStartMinutes(),
        maxContinuousMinutes: Int = 30,
        stretchBreakMinutes: Int = 5,
        dailySittingCapMinutes: Int = 240,
        enforceDailyCap: Boolean = true,
        nowMillis: Long = System.currentTimeMillis(),
        dayOfWeekIso: Int? = null
    ): SkippedClassShiftPlan {
        val safeMaxBlock = maxContinuousMinutes.coerceIn(15, 60)
        val safeStretch = stretchBreakMinutes.coerceIn(3, 15)
        val safeDailyCap = dailySittingCapMinutes.coerceIn(60, 480)
        val safeAnchor = anchorStartMinutes.coerceIn(0L, 1380L)

        val selectedItems = allSchedules
            .filter { it.id in selectedSkippedIds }
            .sortedWith(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }, { it.id }))

        val unselectedActive = allSchedules
            .filter {
                it.id !in selectedSkippedIds &&
                    it.enabled &&
                    !it.isExpired(nowMillis) &&
                    (dayOfWeekIso == null || it.runsOnDay(dayOfWeekIso))
            }

        val existingSeatedTodayMinutes = unselectedActive
            .sumOf { it.durationMinutes.coerceIn(1L, 720L) }
            .toInt()
            .coerceAtLeast(0)

        if (selectedItems.isEmpty()) {
            return SkippedClassShiftPlan(
                anchorStartMinutes = safeAnchor,
                existingSeatedTodayMinutes = existingSeatedTodayMinutes,
                shiftedSittingMinutesToday = 0,
                projectedDailySittingMinutes = existingSeatedTodayMinutes,
                dailySittingCapMinutes = safeDailyCap,
                maxContinuousMinutes = safeMaxBlock,
                stretchBreakMinutes = safeStretch,
                enforceDailyCap = enforceDailyCap,
                stretchBreakCount = 0,
                totalStretchMinutes = 0,
                splitClassCount = 0,
                deferredCount = 0,
                slots = emptyList()
            )
        }

        // Fixed occupied windows from non-skipped enabled schedules
        val busyWindows = mergeIntervals(
            unselectedActive.map { item ->
                val s = item.timeMinutes.coerceIn(0L, 1439L)
                val e = (s + item.durationMinutes.coerceAtLeast(1L)).coerceAtMost(1440L)
                s to e
            }
        )

        var cursor = safeAnchor
        var continuousSeatedMinutes = 0L
        var shiftedSittingMinutesToday = 0
        var stretchBreakCount = 0
        var totalStretchMinutes = 0
        var splitClassCount = 0
        var deferredCount = 0
        val slots = mutableListOf<HealthyShiftSlot>()

        for (item in selectedItems) {
            val cleanBaseTitle = stripPartSuffix(item.title)
            val chunks = splitIntoHealthyChunks(item.durationMinutes, safeMaxBlock)
            if (chunks.size > 1) splitClassCount++

            chunks.forEachIndexed { idx, chunkDur ->
                val partIndex = idx + 1
                val partCount = chunks.size
                val partTitle = if (partCount > 1) {
                    "$cleanBaseTitle (Part $partIndex/$partCount)"
                } else {
                    cleanBaseTitle
                }

                val projectedDailyWithChunk = existingSeatedTodayMinutes + shiftedSittingMinutesToday + chunkDur.toInt()
                val exceedsDaily = enforceDailyCap && projectedDailyWithChunk > safeDailyCap

                if (exceedsDaily) {
                    deferredCount++
                    slots.add(
                        HealthyShiftSlot(
                            sourceItem = item,
                            partIndex = partIndex,
                            partCount = partCount,
                            resultingTitle = partTitle,
                            originalTimeMinutes = item.timeMinutes,
                            shiftedStartMinutes = item.timeMinutes,
                            shiftedDurationMinutes = chunkDur,
                            deferredOverDailyCap = true,
                            deferralReason = "Paused — hits ${safeDailyCap}m daily healthy sitting cap"
                        )
                    )
                } else {
                    var breakBefore = 0
                    val needsStretchBefore = continuousSeatedMinutes > 0L &&
                        (continuousSeatedMinutes + chunkDur > safeMaxBlock.toLong() || idx > 0)
                    if (needsStretchBefore) {
                        cursor += safeStretch.toLong()
                        breakBefore = safeStretch
                        stretchBreakCount++
                        totalStretchMinutes += safeStretch
                        continuousSeatedMinutes = 0L
                        if (slots.isNotEmpty() && !slots.last().deferredOverDailyCap) {
                            val prev = slots.removeAt(slots.lastIndex)
                            slots.add(prev.copy(stretchBreakAfterMinutes = safeStretch))
                        }
                    }

                    // Advance cursor past any overlapping fixed class interval
                    var slotStart = findConflictFreeStart(cursor, chunkDur, busyWindows)
                    if (slotStart > cursor) {
                        // A natural gap or fixed class separated blocks; reset continuous sitting fatigue counter
                        continuousSeatedMinutes = 0L
                    }

                    if (slotStart + chunkDur > MAX_DAY_END_MINUTES) {
                        deferredCount++
                        slots.add(
                            HealthyShiftSlot(
                                sourceItem = item,
                                partIndex = partIndex,
                                partCount = partCount,
                                resultingTitle = partTitle,
                                originalTimeMinutes = item.timeMinutes,
                                shiftedStartMinutes = item.timeMinutes,
                                shiftedDurationMinutes = chunkDur,
                                deferredOverDailyCap = true,
                                deferralReason = "Paused — past late-night rest cutoff (11:30 PM)"
                            )
                        )
                    } else {
                        slots.add(
                            HealthyShiftSlot(
                                sourceItem = item,
                                partIndex = partIndex,
                                partCount = partCount,
                                resultingTitle = partTitle,
                                originalTimeMinutes = item.timeMinutes,
                                shiftedStartMinutes = slotStart,
                                shiftedDurationMinutes = chunkDur,
                                stretchBreakBeforeMinutes = breakBefore,
                                deferredOverDailyCap = false
                            )
                        )
                        shiftedSittingMinutesToday += chunkDur.toInt()
                        continuousSeatedMinutes += chunkDur
                        cursor = slotStart + chunkDur
                    }
                }
            }
        }

        return SkippedClassShiftPlan(
            anchorStartMinutes = safeAnchor,
            existingSeatedTodayMinutes = existingSeatedTodayMinutes,
            shiftedSittingMinutesToday = shiftedSittingMinutesToday,
            projectedDailySittingMinutes = existingSeatedTodayMinutes + shiftedSittingMinutesToday,
            dailySittingCapMinutes = safeDailyCap,
            maxContinuousMinutes = safeMaxBlock,
            stretchBreakMinutes = safeStretch,
            enforceDailyCap = enforceDailyCap,
            stretchBreakCount = stretchBreakCount,
            totalStretchMinutes = totalStretchMinutes,
            splitClassCount = splitClassCount,
            deferredCount = deferredCount,
            slots = slots
        )
    }

    private fun stripPartSuffix(rawTitle: String): String =
        rawTitle.replace(Regex("\\s*\\(Part\\s+\\d+/\\d+\\)$", RegexOption.IGNORE_CASE), "").trim()
            .ifBlank { "Scheduled Class" }

    private fun mergeIntervals(raw: List<Pair<Long, Long>>): List<Pair<Long, Long>> {
        if (raw.isEmpty()) return emptyList()
        val sorted = raw.sortedBy { it.first }
        val merged = mutableListOf(sorted.first())
        for (i in 1 until sorted.size) {
            val next = sorted[i]
            val last = merged.last()
            if (next.first <= last.second) {
                merged[merged.lastIndex] = last.first to maxOf(last.second, next.second)
            } else {
                merged.add(next)
            }
        }
        return merged
    }

    private fun findConflictFreeStart(
        candidateStart: Long,
        durationMinutes: Long,
        busyWindows: List<Pair<Long, Long>>
    ): Long {
        var cursor = candidateStart
        for ((busyStart, busyEnd) in busyWindows) {
            val candidateEnd = cursor + durationMinutes
            if (candidateEnd <= busyStart) {
                return cursor
            }
            if (cursor < busyEnd && candidateEnd > busyStart) {
                cursor = busyEnd
            }
        }
        return cursor
    }
}
