package com.example.viewmodel

import com.example.data.ScheduleItem
import com.example.data.formatTime12h
import java.util.Locale

enum class SittingHealthMode(
    val label: String,
    val shortLabel: String,
    val maxSittingMinutes: Long?,
    val standBreakMinutes: Long,
    val description: String
) {
    HEALTHY_30_MIN(
        label = "Healthy 30m Cap + 5m Stand",
        shortLabel = "30m Cap + 5m Break",
        maxSittingMinutes = 30L,
        standBreakMinutes = 5L,
        description = "Caps each sitting block at 30 min with a 5 min stand/stretch gap between blocks."
    ),
    GENTLE_NIGHT_25_MIN(
        label = "Gentle Night 25m + 5m Stand",
        shortLabel = "25m Gentle + 5m Break",
        maxSittingMinutes = 25L,
        standBreakMinutes = 5L,
        description = "Lighter 25 min sitting intervals with 5 min breaks to avoid late-day fatigue."
    ),
    KEEP_WITH_BREAK(
        label = "Keep Duration + 5m Stand",
        shortLabel = "Original + 5m Break",
        maxSittingMinutes = null,
        standBreakMinutes = 5L,
        description = "Preserves each item's original duration while adding 5 min stand gaps."
    )
}

enum class ReschedulePresetKind(val title: String) {
    EVENING_FOCUS("Evening Focus Window"),
    BALANCED_SPLIT("Evening + Night Split"),
    NIGHT_CALM("Night Study Window"),
    AFTERNOON_RECOVERY("Afternoon Catch-Up"),
    CUSTOM("Custom Time & Health Pace")
}

data class RescheduledSlotPreview(
    val item: ScheduleItem,
    val newTimeMinutes: Long,
    val newDurationMinutes: Long,
    val durationAdjusted: Boolean,
    val targetSectionLabel: String
)

data class RecommendedReschedulePlan(
    val preset: ReschedulePresetKind,
    val title: String,
    val subtitle: String,
    val badgeText: String?,
    val isRecommended: Boolean,
    val healthMode: SittingHealthMode,
    val slots: List<RescheduledSlotPreview>,
    val totalSittingMinutes: Long,
    val originalSittingMinutes: Long,
    val breakCount: Int,
    val fitsCleanlyInWindow: Boolean,
    val windowSummary: String
)

/**
 * Pure-Kotlin planner that detects morning sitting schedules (in Vacation or any custom tab)
 * and computes health-wise Evening/Night reschedules avoiding meals, walks, and sleep.
 */
object MorningReschedulePlanner {

    private val strongSittingKeywords = listOf(
        "seated", "sitting", "sit ", "study", "desk", "pyq", "revision",
        "recap", "coding", "reading", "read ", "homework", "assignment",
        "maths", "math", "data structures", "coa", "dstl", "solve",
        "practice", "deep work", "focus", "exam", "chapter", "lecture",
        "physics", "chemistry", "biology", "lab", "problems", "numericals",
        "notes", "science", "english", "code", "development"
    )

    private val nonSittingKeywords = listOf(
        "wake up", "hydrate", "water", "walk", "walking", "bath", "bathing",
        "shower", "fresh up", "fresh", "breakfast", "stretch", "stand break",
        "sleep", "bedtime", "commute", "leave for", "lunch", "dinner",
        "snack", "leisure", "no college", "tea", "coffee", "toilet",
        "natural call", "nap", "rest eyes"
    )

    private val flexibleLeisureKeywords = listOf(
        "free time", "optional leisure", "leisure", "chess", "youtube",
        "reels", "relax", "projects / chess", "break & leisure"
    )

    private val sleepKeywords = listOf("sleep", "bedtime", "lights out")

    fun isMorningSchedule(item: ScheduleItem): Boolean {
        val m = item.timeMinutes.coerceIn(0L, 1439L)
        if (m in 240L..719L) return true
        // Early pre-4am items are only morning if they aren't overnight sleep blocks
        return m < 240L && !looksLikeSleep(item)
    }

    fun isBreakSchedule(item: ScheduleItem): Boolean {
        val text = "${item.title} ${item.notes}".lowercase(Locale.US)
        return (text.contains("stretch") || text.contains("stand break")) &&
            item.durationMinutes <= 15L
    }

    fun isSittingSchedule(item: ScheduleItem): Boolean {
        if (!isMorningSchedule(item)) return false
        val text = "${item.title} ${item.notes}".lowercase(Locale.US)
        if (nonSittingKeywords.any { text.contains(it) }) {
            return false
        }
        if (text.contains("seated") || text.contains("sitting") || text.contains("max 30m seated")) {
            return true
        }
        if (strongSittingKeywords.any { text.contains(it) }) {
            return true
        }
        return false
    }

    fun looksLikeSleep(item: ScheduleItem): Boolean {
        val text = "${item.title} ${item.notes}".lowercase(Locale.US)
        return sleepKeywords.any { text.contains(it) }
    }

    fun isFlexibleLeisureSlot(item: ScheduleItem): Boolean {
        val text = "${item.title} ${item.notes}".lowercase(Locale.US)
        return flexibleLeisureKeywords.any { text.contains(it) }
    }

    fun sanitizeTitleForShift(title: String, targetSectionLabel: String): String {
        var clean = title.trim()
        val lower = clean.lowercase(Locale.US)
        if (lower.contains("morning")) {
            clean = clean.replace(Regex("(?i)morning"), targetSectionLabel)
        }
        if (lower.contains("am")) {
            clean = clean.replace(Regex("(?i)\\b(am)\\b"), "PM")
        }
        return clean
    }

    fun morningCandidates(tagItems: List<ScheduleItem>): List<ScheduleItem> {
        return tagItems
            .filter { isMorningSchedule(it) }
            .sortedWith(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }, { it.title.lowercase(Locale.US) }))
    }

    data class SkippedMorningStudyResult(
        val skippedSlots: List<ScheduleItem>,
        val upcomingMorningStudy: List<ScheduleItem>,
        val allMorningStudy: List<ScheduleItem>,
        val recommendedDefaultSelection: List<ScheduleItem>
    )

    const val EVENING_SLIDER_MIN_MINUTES = 990L  // 4:30 PM
    const val EVENING_SLIDER_MAX_MINUTES = 1290L // 9:30 PM

    fun morningSittingCandidates(tagItems: List<ScheduleItem>): List<ScheduleItem> {
        return morningCandidates(tagItems).filter { isSittingSchedule(it) }
    }

    /**
     * Detects morning study/sitting slots and splits them into:
     * - [SkippedMorningStudyResult.skippedSlots]: enabled, unfinished morning study slots whose start time has already passed.
     * - [SkippedMorningStudyResult.upcomingMorningStudy]: unfinished morning study slots still ahead.
     * - [SkippedMorningStudyResult.recommendedDefaultSelection]: skipped slots if any exist, otherwise all unfinished morning study slots.
     */
    fun skippedMorningStudyCandidates(
        tagItems: List<ScheduleItem>,
        currentMinutesOfDay: Long
    ): SkippedMorningStudyResult {
        val now = currentMinutesOfDay.coerceIn(0L, 1439L)
        val allStudy = morningSittingCandidates(tagItems)
        val skipped = allStudy.filter { item ->
            item.enabled && !item.isCompletedToday() && item.timeMinutes < now
        }
        val upcoming = allStudy.filter { item ->
            item.enabled && !item.isCompletedToday() && item.timeMinutes >= now
        }
        val unfinished = allStudy.filter { item -> item.enabled && !item.isCompletedToday() }
        val defaultSelection = when {
            skipped.isNotEmpty() -> skipped
            unfinished.isNotEmpty() -> unfinished
            else -> allStudy
        }
        return SkippedMorningStudyResult(
            skippedSlots = skipped,
            upcomingMorningStudy = upcoming,
            allMorningStudy = allStudy,
            recommendedDefaultSelection = defaultSelection
        )
    }

    /**
     * Computes the smartest initial evening slider start time (snapped to 15-min intervals in 4:30 PM..9:30 PM).
     */
    fun defaultEveningSlideStartMinutes(
        tagItems: List<ScheduleItem>,
        selectedIds: Set<String>
    ): Long {
        val raw = preferredEveningStart(tagItems, selectedIds)
            .coerceIn(EVENING_SLIDER_MIN_MINUTES, EVENING_SLIDER_MAX_MINUTES)
        return ((raw + 7L) / 15L) * 15L
    }

    /**
     * Builds a 1-click evening slide plan starting at [eveningStartMinutes] (clamped to evening/night hours),
     * automatically spacing blocks with healthy stand breaks and skipping around fixed meals/walks/sleep.
     */
    fun buildEveningSlidePlan(
        tagItems: List<ScheduleItem>,
        selectedItems: List<ScheduleItem>,
        eveningStartMinutes: Long,
        healthMode: SittingHealthMode = SittingHealthMode.HEALTHY_30_MIN,
        avoidConflicts: Boolean = true,
        maxStudyMinutes: Int? = null,
        stretchBreakMinutes: Int? = null
    ): RecommendedReschedulePlan? {
        val clampedStart = eveningStartMinutes.coerceIn(960L, 1320L)
        val plan = buildCustomPlan(
            tagItems = tagItems,
            selectedItems = selectedItems,
            customStartMinutes = clampedStart,
            healthMode = healthMode,
            avoidConflicts = avoidConflicts,
            maxStudyMinutes = maxStudyMinutes,
            stretchBreakMinutes = stretchBreakMinutes
        ) ?: return null
        val effectiveMax = maxStudyMinutes ?: healthMode.maxSittingMinutes?.toInt() ?: 30
        val effectiveBreak = stretchBreakMinutes ?: healthMode.standBreakMinutes.toInt()
        return plan.copy(
            preset = ReschedulePresetKind.EVENING_FOCUS,
            title = "Evening Slide (${formatTime12h(clampedStart)})",
            subtitle = "${effectiveMax}m max study + ${effectiveBreak}m break • ${plan.windowSummary}",
            badgeText = "1-Click Evening",
            isRecommended = true
        )
    }

    fun buildRecommendedPlans(
        tagItems: List<ScheduleItem>,
        selectedItems: List<ScheduleItem>
    ): List<RecommendedReschedulePlan> {
        val orderedSelected = selectedItems
            .sortedWith(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }))
        if (orderedSelected.isEmpty()) return emptyList()

        val selectedIds = orderedSelected.map { it.id }.toSet()
        val busyAnchors = extractFixedBusyIntervals(tagItems, selectedIds)
        val sleepStart = findSleepCutoffMinutes(tagItems, selectedIds)
        val nightEndLimit = sleepStart?.let { (it - 10L).coerceAtLeast(1230L) } ?: 1380L // 11:00 PM fallback

        // 1. Evening Focus Plan (4:30 PM - 7:45 PM primary window, prefers free-time/evening open blocks)
        val eveningStart = preferredEveningStart(tagItems, selectedIds)
        val eveningSlots = placeItemsInWindows(
            items = orderedSelected,
            windows = listOf(eveningStart..1185L, 1200L..nightEndLimit),
            busyIntervals = busyAnchors,
            healthMode = SittingHealthMode.HEALTHY_30_MIN,
            avoidConflicts = true
        )
        val eveningFitsBeforeDinner = eveningSlots.all { it.newTimeMinutes + it.newDurationMinutes <= 1185L }

        // 2. Balanced Split (Evening + Night) — best when >= 3 sitting blocks or Evening is tight
        val splitIndex = if (orderedSelected.size >= 2) (orderedSelected.size + 1) / 2 else orderedSelected.size
        val firstHalf = orderedSelected.take(splitIndex)
        val secondHalf = orderedSelected.drop(splitIndex)
        val splitEveningSlots = placeItemsInWindows(
            items = firstHalf,
            windows = listOf(eveningStart..1185L, 1200L..nightEndLimit),
            busyIntervals = busyAnchors,
            healthMode = SittingHealthMode.HEALTHY_30_MIN,
            avoidConflicts = true
        )
        val splitUsedBusy = busyAnchors + splitEveningSlots.map {
            it.newTimeMinutes until (it.newTimeMinutes + it.newDurationMinutes + 5L)
        }
        val nightStart = preferredNightStart(tagItems, selectedIds)
        val splitNightSlots = placeItemsInWindows(
            items = secondHalf,
            windows = listOf(nightStart..nightEndLimit, 1200L..1420L),
            busyIntervals = splitUsedBusy,
            healthMode = SittingHealthMode.GENTLE_NIGHT_25_MIN,
            avoidConflicts = true
        )
        val splitAllSlots = (splitEveningSlots + splitNightSlots).sortedBy { it.newTimeMinutes }

        // 3. Night Study Window (8:00 PM+ post-dinner, gentle 25m cap)
        val nightSlots = placeItemsInWindows(
            items = orderedSelected,
            windows = listOf(nightStart..nightEndLimit, 1200L..1420L),
            busyIntervals = busyAnchors,
            healthMode = SittingHealthMode.GENTLE_NIGHT_25_MIN,
            avoidConflicts = true
        )
        val nightFitsBeforeSleep = sleepStart == null || nightSlots.all {
            it.newTimeMinutes + it.newDurationMinutes <= sleepStart
        }

        // 4. Afternoon Catch-Up (2:00 PM - 5:15 PM)
        val afternoonStart = preferredAfternoonStart(tagItems, selectedIds)
        val afternoonSlots = placeItemsInWindows(
            items = orderedSelected,
            windows = listOf(afternoonStart..1050L, eveningStart..nightEndLimit),
            busyIntervals = busyAnchors,
            healthMode = SittingHealthMode.HEALTHY_30_MIN,
            avoidConflicts = true
        )
        val afternoonFitsCleanly = afternoonSlots.all { it.newTimeMinutes + it.newDurationMinutes <= 1050L }

        val preferSplit = orderedSelected.size >= 3 && !eveningFitsBeforeDinner
        val preferNight = !preferSplit && !eveningFitsBeforeDinner && nightFitsBeforeSleep
        val preferEvening = !preferSplit && !preferNight

        return listOf(
            buildPlanModel(
                preset = ReschedulePresetKind.EVENING_FOCUS,
                title = "Evening Focus Block",
                subtitle = if (eveningFitsBeforeDinner) {
                    "Fits into open evening gap (${formatRange(eveningSlots)}) • max 30m seated + 5m stand"
                } else {
                    "Starts in evening (${formatRange(eveningSlots)}) & avoids dinner/walk anchors"
                },
                badgeText = if (preferEvening) "Recommended" else "Pre-Dinner",
                isRecommended = preferEvening,
                healthMode = SittingHealthMode.HEALTHY_30_MIN,
                slots = eveningSlots,
                fitsCleanly = eveningFitsBeforeDinner
            ),
            buildPlanModel(
                preset = ReschedulePresetKind.BALANCED_SPLIT,
                title = "Split Evening + Night",
                subtitle = "Splits ${firstHalf.size} in Evening & ${secondHalf.size} in Night (${formatRange(splitAllSlots)}) for lower posture fatigue",
                badgeText = if (preferSplit) "Recommended" else "Health-Balanced",
                isRecommended = preferSplit,
                healthMode = SittingHealthMode.HEALTHY_30_MIN,
                slots = splitAllSlots,
                fitsCleanly = sleepStart == null || splitAllSlots.all { it.newTimeMinutes + it.newDurationMinutes <= sleepStart }
            ),
            buildPlanModel(
                preset = ReschedulePresetKind.NIGHT_CALM,
                title = "Night Study Window",
                subtitle = "Post-dinner gentle 25m blocks (${formatRange(nightSlots)}) • 5m stand breaks before sleep",
                badgeText = if (preferNight) "Recommended" else "Night Calm",
                isRecommended = preferNight,
                healthMode = SittingHealthMode.GENTLE_NIGHT_25_MIN,
                slots = nightSlots,
                fitsCleanly = nightFitsBeforeSleep
            ),
            buildPlanModel(
                preset = ReschedulePresetKind.AFTERNOON_RECOVERY,
                title = "Afternoon Catch-Up",
                subtitle = "Post-lunch recovery window (${formatRange(afternoonSlots)}) • 30m cap + 5m stand",
                badgeText = "Afternoon",
                isRecommended = false,
                healthMode = SittingHealthMode.HEALTHY_30_MIN,
                slots = afternoonSlots,
                fitsCleanly = afternoonFitsCleanly
            )
        )
    }

    fun buildCustomPlan(
        tagItems: List<ScheduleItem>,
        selectedItems: List<ScheduleItem>,
        customStartMinutes: Long,
        healthMode: SittingHealthMode,
        avoidConflicts: Boolean,
        maxStudyMinutes: Int? = null,
        stretchBreakMinutes: Int? = null
    ): RecommendedReschedulePlan? {
        val orderedSelected = selectedItems
            .sortedWith(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }))
        if (orderedSelected.isEmpty()) return null

        val selectedIds = orderedSelected.map { it.id }.toSet()
        val busyAnchors = if (avoidConflicts) extractFixedBusyIntervals(tagItems, selectedIds) else emptyList()
        val clampedStart = customStartMinutes.coerceIn(0L, 1420L)

        val effectiveMaxSitting = maxStudyMinutes?.toLong() ?: healthMode.maxSittingMinutes
        val effectiveStandBreak = stretchBreakMinutes?.toLong() ?: healthMode.standBreakMinutes

        val slots = placeItemsInWindows(
            items = orderedSelected,
            windows = listOf(clampedStart..1425L),
            busyIntervals = busyAnchors,
            maxSittingMinutes = effectiveMaxSitting,
            standBreakMinutes = effectiveStandBreak,
            avoidConflicts = avoidConflicts
        )
        val sleepStart = findSleepCutoffMinutes(tagItems, selectedIds)
        val fitsBeforeSleep = sleepStart == null || slots.all { it.newTimeMinutes + it.newDurationMinutes <= sleepStart }

        return buildPlanModel(
            preset = ReschedulePresetKind.CUSTOM,
            title = "Custom (${formatTime12h(clampedStart)} start)",
            subtitle = "${effectiveMaxSitting ?: "Orig"}m study cap + ${effectiveStandBreak}m break • ${formatRange(slots)}",
            badgeText = "Custom",
            isRecommended = false,
            healthMode = healthMode,
            slots = slots,
            fitsCleanly = fitsBeforeSleep
        )
    }

    private fun buildPlanModel(
        preset: ReschedulePresetKind,
        title: String,
        subtitle: String,
        badgeText: String?,
        isRecommended: Boolean,
        healthMode: SittingHealthMode,
        slots: List<RescheduledSlotPreview>,
        fitsCleanly: Boolean
    ): RecommendedReschedulePlan {
        val sittingOnly = slots.filterNot { isBreakSchedule(it.item) }
        val totalSitting = sittingOnly.sumOf { it.newDurationMinutes }
        val origSitting = sittingOnly.sumOf { it.item.durationMinutes.coerceAtLeast(1L) }
        val breakCount = (sittingOnly.size - 1).coerceAtLeast(0) + slots.count { isBreakSchedule(it.item) }
        return RecommendedReschedulePlan(
            preset = preset,
            title = title,
            subtitle = subtitle,
            badgeText = badgeText,
            isRecommended = isRecommended,
            healthMode = healthMode,
            slots = slots,
            totalSittingMinutes = totalSitting,
            originalSittingMinutes = origSitting,
            breakCount = breakCount,
            fitsCleanlyInWindow = fitsCleanly,
            windowSummary = formatRange(slots)
        )
    }

    private fun extractFixedBusyIntervals(
        tagItems: List<ScheduleItem>,
        excludedIds: Set<String>
    ): List<LongRange> {
        return tagItems
            .filter { item ->
                item.enabled &&
                    item.id !in excludedIds &&
                    item.timeMinutes >= 720L &&
                    !isFlexibleLeisureSlot(item) &&
                    !looksLikeSleep(item)
            }
            .map { item ->
                val start = item.timeMinutes.coerceIn(0L, 1439L)
                val end = (start + item.durationMinutes.coerceIn(1L, 720L)).coerceAtMost(1440L)
                start until end
            }
            .sortedBy { it.first }
    }

    private fun findSleepCutoffMinutes(
        tagItems: List<ScheduleItem>,
        excludedIds: Set<String>
    ): Long? {
        return tagItems
            .filter { item ->
                item.enabled &&
                    item.id !in excludedIds &&
                    item.timeMinutes >= 1200L &&
                    looksLikeSleep(item)
            }
            .minOfOrNull { it.timeMinutes }
    }

    private fun preferredEveningStart(
        tagItems: List<ScheduleItem>,
        excludedIds: Set<String>
    ): Long {
        val eveningFree = tagItems
            .filter { item ->
                item.enabled &&
                    item.id !in excludedIds &&
                    item.timeMinutes in 990L..1140L &&
                    isFlexibleLeisureSlot(item)
            }
            .minByOrNull { it.timeMinutes }
        return eveningFree?.timeMinutes ?: 1020L // 05:00 PM
    }

    private fun preferredNightStart(
        tagItems: List<ScheduleItem>,
        excludedIds: Set<String>
    ): Long {
        val nightFree = tagItems
            .filter { item ->
                item.enabled &&
                    item.id !in excludedIds &&
                    item.timeMinutes in 1185L..1290L &&
                    isFlexibleLeisureSlot(item)
            }
            .minByOrNull { it.timeMinutes }
        return nightFree?.timeMinutes ?: 1230L // 08:30 PM
    }

    private fun preferredAfternoonStart(
        tagItems: List<ScheduleItem>,
        excludedIds: Set<String>
    ): Long {
        val afternoonFree = tagItems
            .filter { item ->
                item.enabled &&
                    item.id !in excludedIds &&
                    item.timeMinutes in 780L..960L &&
                    isFlexibleLeisureSlot(item)
            }
            .minByOrNull { it.timeMinutes }
        return afternoonFree?.timeMinutes ?: 870L // 02:30 PM
    }

    private fun placeItemsInWindows(
        items: List<ScheduleItem>,
        windows: List<LongRange>,
        busyIntervals: List<LongRange>,
        maxSittingMinutes: Long?,
        standBreakMinutes: Long,
        avoidConflicts: Boolean
    ): List<RescheduledSlotPreview> {
        if (items.isEmpty()) return emptyList()
        val result = mutableListOf<RescheduledSlotPreview>()
        val safeWindows = windows.ifEmpty { listOf(1020L..1425L) }
        var windowIdx = 0
        var cursor = safeWindows[0].first
        var lastPlacedEnd = safeWindows.last().first

        items.forEach { item ->
            val origDur = item.durationMinutes.coerceIn(1L, 360L)
            val isBreak = isBreakSchedule(item)
            val newDur = when {
                isBreak -> origDur.coerceIn(1L, 30L)
                maxSittingMinutes != null -> origDur.coerceAtMost(maxSittingMinutes)
                else -> origDur
            }

            var placedStart: Long? = null
            while (windowIdx < safeWindows.size && placedStart == null) {
                val win = safeWindows[windowIdx]
                var candidate = maxOf(cursor, win.first)
                while (candidate + newDur <= win.last) {
                    val conflicting = if (avoidConflicts) {
                        busyIntervals.firstOrNull { busy ->
                            candidate < (busy.last + 1L) && (candidate + newDur) > busy.first
                        }
                    } else null
                    if (conflicting == null) {
                        placedStart = candidate
                        break
                    }
                    candidate = conflicting.last + 1L
                }
                if (placedStart == null) {
                    windowIdx++
                    if (windowIdx < safeWindows.size) {
                        cursor = safeWindows[windowIdx].first
                    }
                }
            }

            val gapAfter = if (isBreak) 0L else standBreakMinutes
            val finalStart = (placedStart ?: maxOf(cursor, lastPlacedEnd))
                .coerceIn(0L, (1439L - newDur).coerceAtLeast(0L))
            lastPlacedEnd = (finalStart + newDur + gapAfter).coerceAtMost(1435L)
            cursor = lastPlacedEnd

            result.add(
                RescheduledSlotPreview(
                    item = item,
                    newTimeMinutes = finalStart,
                    newDurationMinutes = newDur,
                    durationAdjusted = newDur != origDur,
                    targetSectionLabel = sectionLabelForTime(finalStart)
                )
            )
        }

        return result
    }

    private fun placeItemsInWindows(
        items: List<ScheduleItem>,
        windows: List<LongRange>,
        busyIntervals: List<LongRange>,
        healthMode: SittingHealthMode,
        avoidConflicts: Boolean
    ): List<RescheduledSlotPreview> = placeItemsInWindows(
        items = items,
        windows = windows,
        busyIntervals = busyIntervals,
        maxSittingMinutes = healthMode.maxSittingMinutes,
        standBreakMinutes = healthMode.standBreakMinutes,
        avoidConflicts = avoidConflicts
    )

    fun sectionLabelForTime(timeMinutes: Long): String {
        val m = timeMinutes.coerceIn(0L, 1439L)
        return when {
            m < 720L -> "Morning"
            m < 990L -> "Afternoon"
            m < 1200L -> "Evening"
            else -> "Night"
        }
    }

    private fun formatRange(slots: List<RescheduledSlotPreview>): String {
        if (slots.isEmpty()) return ""
        val first = slots.first()
        val last = slots.last()
        val endMin = (last.newTimeMinutes + last.newDurationMinutes).coerceIn(0L, 1439L)
        return "${formatTime12h(first.newTimeMinutes)} – ${formatTime12h(endMin)}"
    }
}
