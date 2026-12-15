package com.example.viewmodel

import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.todayDateKey
import kotlin.math.ceil

enum class PomodoroPhase(
    val label: String,
    val shortBadge: String
) {
    FOCUS("Focus Session", "FOCUS"),
    SHORT_BREAK("Stretch Break", "BREAK"),
    LONG_BREAK("Long Recharge", "LONG BREAK")
}

enum class PomodoroPreset(
    val label: String,
    val subtitle: String,
    val focusMinutes: Int,
    val shortBreakMinutes: Int,
    val longBreakMinutes: Int
) {
    CLASS_FIT("Class Fit", "Matches class + health limit", 25, 5, 15),
    CLASSIC_25_5("25 / 5", "Classic Pomodoro", 25, 5, 15),
    DEEP_45_10("45 / 10", "Deep Study", 45, 10, 20),
    SPRINT_15_3("15 / 3", "Quick Sprint", 15, 3, 10)
}

data class PomodoroSessionState(
    val linkedScheduleId: String = "",
    val linkedScheduleTitle: String = "",
    val linkedTagId: String = "",
    val linkedTimeMinutes: Long? = null,
    val linkedDurationMinutes: Long = 0L,
    val preset: PomodoroPreset = PomodoroPreset.CLASS_FIT,
    val phase: PomodoroPhase = PomodoroPhase.FOCUS,
    val cycleIndex: Int = 1,
    val totalCyclesInSet: Int = 4,
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val totalSeconds: Long = 25L * 60L,
    val remainingSeconds: Long = 25L * 60L,
    val running: Boolean = false,
    val targetEndEpochMillis: Long? = null,
    val completedFocusSessionsToday: Int = 0,
    val completedFocusMinutesToday: Int = 0
) {
    val progress: Float
        get() = if (totalSeconds <= 0L) 0f
        else (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)

    val hasElapsed: Boolean
        get() = remainingSeconds < totalSeconds

    val isActivelyStarted: Boolean
        get() = running || hasElapsed
}

/**
 * Pure Kotlin Pomodoro study timer planner integrated directly with scheduled classes
 * and ergonomic study/stretch preferences. Zero Android dependencies for clean JVM unit tests.
 */
object PomodoroPlanner {

    fun pickRecommendedClass(
        schedules: List<ScheduleItem>,
        selectedTagId: String?,
        customTags: List<CustomTag> = emptyList(),
        nowMinutesOfDay: Long,
        todayKey: String = todayDateKey(),
        preferredScheduleId: String? = null
    ): ScheduleItem? {
        val enabled = schedules.filter { it.enabled && !it.isExpired() }
        if (enabled.isEmpty()) return null

        if (!preferredScheduleId.isNullOrBlank()) {
            enabled.firstOrNull { it.id == preferredScheduleId }?.let { return it }
        }

        val tagScoped = if (!selectedTagId.isNullOrBlank()) {
            enabled.filter { ScheduledMultiTimerPlanner.matchesTag(it.tagId, selectedTagId, customTags) }
        } else {
            enabled
        }
        val pool = if (tagScoped.isNotEmpty()) tagScoped else enabled
        val safeNow = nowMinutesOfDay.coerceIn(0L, 1439L)

        // 1. Class currently in progress right now
        val inProgress = pool
            .filter { item ->
                !item.isCompletedToday(todayKey) &&
                    safeNow in item.timeMinutes until (item.timeMinutes + item.durationMinutes.coerceAtLeast(1L))
            }
            .minByOrNull { it.timeMinutes }
        if (inProgress != null) return inProgress

        // 2. Next upcoming uncompleted class today
        val upcomingToday = pool
            .filter { !it.isCompletedToday(todayKey) && it.timeMinutes >= safeNow }
            .minWithOrNull(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }))
        if (upcomingToday != null) return upcomingToday

        // 3. First uncompleted class in pool, or earliest enabled class
        return pool.filter { !it.isCompletedToday(todayKey) }
            .minWithOrNull(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }))
            ?: pool.minWithOrNull(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }))
    }

    /**
     * Computes ergonomic Focus, Short Break, and Long Break minutes plus cycle count tailored to a
     * scheduled class duration and the user's continuous sitting limit.
     */
    fun computeClassFitSpec(
        classDurationMinutes: Long,
        maxContinuousStudyMinutes: Int = 30,
        stretchBreakMinutes: Int = 5
    ): QuadSpec {
        val safeClassDur = classDurationMinutes.coerceIn(10L, 240L).toInt()
        val safeMaxStudy = maxContinuousStudyMinutes.coerceIn(15, 60)
        val safeBreak = stretchBreakMinutes.coerceIn(3, 15)
        val longBreak = (safeBreak * 3).coerceIn(10, 25)

        return if (safeClassDur <= safeMaxStudy) {
            QuadSpec(
                focusMinutes = safeClassDur,
                shortBreakMinutes = safeBreak,
                longBreakMinutes = longBreak,
                cyclesInSet = 2
            )
        } else {
            val cycleCount = ((safeClassDur + safeMaxStudy - 1) / safeMaxStudy).coerceIn(2, 6)
            val perCycleFocus = (safeClassDur / cycleCount).coerceIn(15, safeMaxStudy)
            QuadSpec(
                focusMinutes = perCycleFocus,
                shortBreakMinutes = safeBreak,
                longBreakMinutes = longBreak,
                cyclesInSet = cycleCount
            )
        }
    }

    data class QuadSpec(
        val focusMinutes: Int,
        val shortBreakMinutes: Int,
        val longBreakMinutes: Int,
        val cyclesInSet: Int
    )

    fun durationSecondsForPhase(
        phase: PomodoroPhase,
        focusMinutes: Int,
        shortBreakMinutes: Int,
        longBreakMinutes: Int
    ): Long {
        val mins = when (phase) {
            PomodoroPhase.FOCUS -> focusMinutes.coerceIn(1, 120)
            PomodoroPhase.SHORT_BREAK -> shortBreakMinutes.coerceIn(1, 60)
            PomodoroPhase.LONG_BREAK -> longBreakMinutes.coerceIn(1, 90)
        }
        return mins * 60L
    }

    fun bindToClass(
        current: PomodoroSessionState,
        classItem: ScheduleItem?,
        preset: PomodoroPreset = current.preset,
        maxContinuousStudyMinutes: Int = 30,
        stretchBreakMinutes: Int = 5,
        autoStart: Boolean = false,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): PomodoroSessionState {
        val (focusMin, shortMin, longMin, cycles) = resolvePresetSpec(
            preset = preset,
            classDurationMinutes = classItem?.durationMinutes ?: 25L,
            maxContinuousStudyMinutes = maxContinuousStudyMinutes,
            stretchBreakMinutes = stretchBreakMinutes
        )
        val totalSec = durationSecondsForPhase(PomodoroPhase.FOCUS, focusMin, shortMin, longMin)
        return current.copy(
            linkedScheduleId = classItem?.id.orEmpty(),
            linkedScheduleTitle = classItem?.title.orEmpty(),
            linkedTagId = classItem?.tagId.orEmpty(),
            linkedTimeMinutes = classItem?.timeMinutes,
            linkedDurationMinutes = classItem?.durationMinutes ?: 0L,
            preset = preset,
            phase = PomodoroPhase.FOCUS,
            cycleIndex = 1,
            totalCyclesInSet = cycles,
            focusMinutes = focusMin,
            shortBreakMinutes = shortMin,
            longBreakMinutes = longMin,
            totalSeconds = totalSec,
            remainingSeconds = totalSec,
            running = autoStart,
            targetEndEpochMillis = if (autoStart) nowEpochMillis + totalSec * 1000L else null
        )
    }

    fun applyPreset(
        current: PomodoroSessionState,
        preset: PomodoroPreset,
        classItem: ScheduleItem?,
        maxContinuousStudyMinutes: Int = 30,
        stretchBreakMinutes: Int = 5
    ): PomodoroSessionState {
        val (focusMin, shortMin, longMin, cycles) = resolvePresetSpec(
            preset = preset,
            classDurationMinutes = classItem?.durationMinutes ?: current.linkedDurationMinutes.takeIf { it > 0L } ?: 25L,
            maxContinuousStudyMinutes = maxContinuousStudyMinutes,
            stretchBreakMinutes = stretchBreakMinutes
        )
        val totalSec = durationSecondsForPhase(PomodoroPhase.FOCUS, focusMin, shortMin, longMin)
        return current.copy(
            preset = preset,
            phase = PomodoroPhase.FOCUS,
            cycleIndex = 1,
            totalCyclesInSet = cycles,
            focusMinutes = focusMin,
            shortBreakMinutes = shortMin,
            longBreakMinutes = longMin,
            totalSeconds = totalSec,
            remainingSeconds = totalSec,
            running = false,
            targetEndEpochMillis = null
        )
    }

    private fun resolvePresetSpec(
        preset: PomodoroPreset,
        classDurationMinutes: Long,
        maxContinuousStudyMinutes: Int,
        stretchBreakMinutes: Int
    ): QuadSpec {
        return if (preset == PomodoroPreset.CLASS_FIT) {
            computeClassFitSpec(
                classDurationMinutes = classDurationMinutes,
                maxContinuousStudyMinutes = maxContinuousStudyMinutes,
                stretchBreakMinutes = stretchBreakMinutes
            )
        } else {
            QuadSpec(
                focusMinutes = preset.focusMinutes,
                shortBreakMinutes = preset.shortBreakMinutes,
                longBreakMinutes = preset.longBreakMinutes,
                cyclesInSet = 4
            )
        }
    }

    fun toggleStartPause(
        current: PomodoroSessionState,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): PomodoroSessionState {
        return if (current.running) {
            val remaining = if (current.targetEndEpochMillis != null) {
                val diffMs = (current.targetEndEpochMillis - nowEpochMillis).coerceAtLeast(1000L)
                ceil(diffMs / 1000.0).toLong().coerceIn(1L, current.totalSeconds.coerceAtLeast(1L))
            } else {
                current.remainingSeconds.coerceAtLeast(1L)
            }
            current.copy(
                running = false,
                remainingSeconds = remaining,
                targetEndEpochMillis = null
            )
        } else {
            val safeRemaining = current.remainingSeconds.coerceAtLeast(1L)
            current.copy(
                running = true,
                remainingSeconds = safeRemaining,
                targetEndEpochMillis = nowEpochMillis + safeRemaining * 1000L
            )
        }
    }

    fun resetPhase(current: PomodoroSessionState): PomodoroSessionState {
        val totalSec = durationSecondsForPhase(
            phase = current.phase,
            focusMinutes = current.focusMinutes,
            shortBreakMinutes = current.shortBreakMinutes,
            longBreakMinutes = current.longBreakMinutes
        )
        return current.copy(
            totalSeconds = totalSec,
            remainingSeconds = totalSec,
            running = false,
            targetEndEpochMillis = null
        )
    }

    fun addMinutes(
        current: PomodoroSessionState,
        extraMinutes: Int,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): PomodoroSessionState {
        val deltaSec = extraMinutes.coerceAtLeast(1) * 60L
        val nextTotal = (current.totalSeconds + deltaSec).coerceAtMost(180L * 60L)
        val nextRemaining = (current.remainingSeconds + deltaSec).coerceAtMost(nextTotal)
        return current.copy(
            totalSeconds = nextTotal,
            remainingSeconds = nextRemaining,
            targetEndEpochMillis = if (current.running) nowEpochMillis + nextRemaining * 1000L else null
        )
    }

    fun advancePhase(
        current: PomodoroSessionState,
        countFocusCompletion: Boolean,
        autoStartNext: Boolean = false,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): PomodoroSessionState {
        val (nextPhase, nextCycle) = when (current.phase) {
            PomodoroPhase.FOCUS -> {
                if (current.cycleIndex >= current.totalCyclesInSet) {
                    PomodoroPhase.LONG_BREAK to current.cycleIndex
                } else {
                    PomodoroPhase.SHORT_BREAK to current.cycleIndex
                }
            }
            PomodoroPhase.SHORT_BREAK -> {
                PomodoroPhase.FOCUS to (current.cycleIndex + 1).coerceAtMost(current.totalCyclesInSet)
            }
            PomodoroPhase.LONG_BREAK -> {
                PomodoroPhase.FOCUS to 1
            }
        }
        val nextSessionsToday = if (countFocusCompletion && current.phase == PomodoroPhase.FOCUS) {
            current.completedFocusSessionsToday + 1
        } else {
            current.completedFocusSessionsToday
        }
        val nextFocusMinutesToday = if (countFocusCompletion && current.phase == PomodoroPhase.FOCUS) {
            current.completedFocusMinutesToday + current.focusMinutes
        } else {
            current.completedFocusMinutesToday
        }
        val nextSec = durationSecondsForPhase(
            phase = nextPhase,
            focusMinutes = current.focusMinutes,
            shortBreakMinutes = current.shortBreakMinutes,
            longBreakMinutes = current.longBreakMinutes
        )
        return current.copy(
            phase = nextPhase,
            cycleIndex = nextCycle,
            totalSeconds = nextSec,
            remainingSeconds = nextSec,
            running = autoStartNext,
            targetEndEpochMillis = if (autoStartNext) nowEpochMillis + nextSec * 1000L else null,
            completedFocusSessionsToday = nextSessionsToday,
            completedFocusMinutesToday = nextFocusMinutesToday
        )
    }

    /**
     * Advances a running Pomodoro timer using wall-clock [nowEpochMillis].
     * Returns the updated state plus the completed [PomodoroPhase] if the countdown reached 0.
     */
    fun tick(
        current: PomodoroSessionState,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): Pair<PomodoroSessionState, PomodoroPhase?> {
        if (!current.running) return current to null
        val nextRemaining = if (current.targetEndEpochMillis != null) {
            val diffMs = current.targetEndEpochMillis - nowEpochMillis
            if (diffMs <= 0L) 0L else ceil(diffMs / 1000.0).toLong()
        } else {
            (current.remainingSeconds - 1L).coerceAtLeast(0L)
        }
        return if (nextRemaining <= 0L) {
            val finishedPhase = current.phase
            val transitioned = advancePhase(
                current = current,
                countFocusCompletion = finishedPhase == PomodoroPhase.FOCUS,
                autoStartNext = false,
                nowEpochMillis = nowEpochMillis
            )
            transitioned to finishedPhase
        } else {
            current.copy(
                remainingSeconds = nextRemaining,
                targetEndEpochMillis = current.targetEndEpochMillis ?: (nowEpochMillis + nextRemaining * 1000L)
            ) to null
        }
    }
}
