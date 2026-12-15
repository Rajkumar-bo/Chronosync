package com.example.widget

import android.content.Context
import com.example.data.ActiveTimerRun
import com.example.data.BuiltInTags
import com.example.data.CustomTag
import com.example.data.ScheduleItem
import com.example.data.formatDurationSeconds
import com.example.data.formatTime12h
import com.example.viewmodel.PomodoroPhase
import com.example.viewmodel.PomodoroSessionState
import com.example.viewmodel.ScheduledMultiTimerPlanner
import java.util.Locale

enum class WidgetDisplayMode {
    LIVE_TIMER,
    PAUSED_TIMER,
    UPCOMING_CLASS,
    EMPTY
}

/**
 * Serializable snapshot rendered by the ChronoSync Android Home Screen Widget.
 */
data class ChronoWidgetSnapshot(
    val mode: WidgetDisplayMode = WidgetDisplayMode.EMPTY,
    val badgeLabel: String = "CHRONOSYNC",
    val primaryTitle: String = "No Upcoming Class",
    val secondarySubtitle: String = "Tap to plan your schedule or start a timer",
    val staticTimeDisplay: String = "--:--",
    val countdownTargetEpochMillis: Long? = null,
    val nextUpFooter: String = "Tap to open ChronoSync",
    val openTabKey: String = TAB_SCHEDULES,
    val updatedAtMillis: Long = 0L
) {
    /**
     * Signature used to avoid redundant RemoteViews redraws every second while a native
     * Chronometer is already ticking smoothly on the Android home screen.
     */
    fun contentSignature(): String {
        val targetBucket = countdownTargetEpochMillis?.div(2_000L) ?: -1L
        return "$mode|$badgeLabel|$primaryTitle|$secondarySubtitle|$staticTimeDisplay|$targetBucket|$nextUpFooter|$openTabKey"
    }

    companion object {
        const val TAB_SCHEDULES = "schedules"
        const val TAB_CLOCK = "clock"
    }
}

/**
 * Pure Kotlin snapshot planner that decides whether the home screen widget should display
 * an active timer countdown, a paused timer, or the next upcoming class/schedule slot.
 * Zero Android runtime dependencies so all logic is 100% unit-testable.
 */
object ChronoWidgetSnapshotBuilder {

    fun buildSnapshot(
        schedules: List<ScheduleItem>,
        activeTimers: List<ActiveTimerRun>,
        customTags: List<CustomTag>,
        nowEpochMillis: Long,
        nowMinutesOfDay: Long,
        todayKey: String,
        pomodoroState: PomodoroSessionState? = null
    ): ChronoWidgetSnapshot {
        val safeNowMin = nowMinutesOfDay.coerceIn(0L, 1439L)
        val enabledSchedules = schedules.filter { it.enabled }

        val upcomingToday = enabledSchedules
            .filter { !it.isCompletedToday(todayKey) && it.timeMinutes >= safeNowMin }
            .sortedWith(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }))

        val upcomingTomorrow = enabledSchedules
            .sortedWith(compareBy<ScheduleItem>({ it.timeMinutes }, { it.sortOrder }))

        val nextSchedule: ScheduleItem? = upcomingToday.firstOrNull() ?: upcomingTomorrow.firstOrNull()
        val nextScheduleIsToday = upcomingToday.isNotEmpty()
        val followingSchedule: ScheduleItem? = when {
            upcomingToday.size > 1 -> upcomingToday[1]
            upcomingToday.size == 1 -> upcomingTomorrow.firstOrNull { it.id != upcomingToday[0].id }
            upcomingTomorrow.size > 1 -> upcomingTomorrow[1]
            else -> null
        }

        // 0. Live running Pomodoro study timer
        if (pomodoroState != null && pomodoroState.running) {
            val endMillis = pomodoroState.targetEndEpochMillis
                ?: (nowEpochMillis + pomodoroState.remainingSeconds.coerceAtLeast(1L) * 1000L)
            val remainingSec = ((endMillis - nowEpochMillis + 999L) / 1000L).coerceAtLeast(1L)
            val phaseBadge = when (pomodoroState.phase) {
                PomodoroPhase.FOCUS -> "POMODORO • FOCUS ${pomodoroState.cycleIndex}/${pomodoroState.totalCyclesInSet}"
                PomodoroPhase.SHORT_BREAK -> "POMODORO • BREAK"
                PomodoroPhase.LONG_BREAK -> "POMODORO • LONG BREAK"
            }
            val title = pomodoroState.linkedScheduleTitle.ifBlank { pomodoroState.phase.label }
            val classSlotText = pomodoroState.linkedTimeMinutes?.let { "Class at ${formatTime12h(it)}" }
            val subtitle = buildString {
                append(pomodoroState.phase.label)
                if (classSlotText != null) append(" • $classSlotText")
            }
            val footer = nextSchedule?.let { next ->
                val dayHint = if (nextScheduleIsToday) "" else "Tomorrow "
                "Next: ${next.title} • $dayHint${formatTime12h(next.timeMinutes)}"
            } ?: "Tap to control Pomodoro study timer"

            return ChronoWidgetSnapshot(
                mode = WidgetDisplayMode.LIVE_TIMER,
                badgeLabel = phaseBadge,
                primaryTitle = title,
                secondarySubtitle = subtitle,
                staticTimeDisplay = formatDurationSeconds(remainingSec),
                countdownTargetEpochMillis = endMillis,
                nextUpFooter = footer,
                openTabKey = ChronoWidgetSnapshot.TAB_CLOCK,
                updatedAtMillis = nowEpochMillis
            )
        }

        // 1. Live running timer countdown takes top priority
        val runningTimers = activeTimers.filter { it.running && !it.finished && !it.waitingForSchedule }
        if (runningTimers.isNotEmpty()) {
            val soonest = runningTimers.minByOrNull { run ->
                run.targetEndEpochMillis ?: (nowEpochMillis + run.remainingSeconds.coerceAtLeast(1L) * 1000L)
            } ?: runningTimers.first()
            val endMillis = soonest.targetEndEpochMillis
                ?: (nowEpochMillis + soonest.remainingSeconds.coerceAtLeast(1L) * 1000L)
            val remainingSec = ((endMillis - nowEpochMillis + 999L) / 1000L).coerceAtLeast(1L)
            val waitingCount = activeTimers.count { it.waitingForSchedule && !it.finished }

            val badge = if (runningTimers.size > 1) {
                "LIVE • ${runningTimers.size} TIMERS"
            } else {
                "LIVE TIMER"
            }
            val subtitle = when {
                runningTimers.size > 1 -> "${runningTimers.size} timers active in Multi-Timer"
                waitingCount > 0 -> "Counting down • $waitingCount queued next"
                else -> "Live Multi-Timer countdown"
            }
            val footer = nextSchedule?.let { next ->
                val dayHint = if (nextScheduleIsToday) "" else "Tomorrow "
                "Next: ${next.title} • $dayHint${formatTime12h(next.timeMinutes)}"
            } ?: "Tap to control Multi-Timer"

            return ChronoWidgetSnapshot(
                mode = WidgetDisplayMode.LIVE_TIMER,
                badgeLabel = badge,
                primaryTitle = soonest.label.ifBlank { "Active Timer" },
                secondarySubtitle = subtitle,
                staticTimeDisplay = formatDurationSeconds(remainingSec),
                countdownTargetEpochMillis = endMillis,
                nextUpFooter = footer,
                openTabKey = ChronoWidgetSnapshot.TAB_CLOCK,
                updatedAtMillis = nowEpochMillis
            )
        }

        // 2a. Paused Pomodoro study timer with progress
        if (pomodoroState != null && pomodoroState.isActivelyStarted) {
            val rem = pomodoroState.remainingSeconds.coerceAtLeast(1L)
            val title = pomodoroState.linkedScheduleTitle.ifBlank { pomodoroState.phase.label }
            val footer = nextSchedule?.let { next ->
                val dayHint = if (nextScheduleIsToday) "" else "Tomorrow "
                "Next: ${next.title} • $dayHint${formatTime12h(next.timeMinutes)}"
            } ?: "Tap to resume Pomodoro"

            return ChronoWidgetSnapshot(
                mode = WidgetDisplayMode.PAUSED_TIMER,
                badgeLabel = "POMODORO PAUSED",
                primaryTitle = title,
                secondarySubtitle = "${pomodoroState.phase.label} • ${ScheduledMultiTimerPlanner.formatCompactRemainingTitle(rem)} left",
                staticTimeDisplay = formatDurationSeconds(rem),
                countdownTargetEpochMillis = null,
                nextUpFooter = footer,
                openTabKey = ChronoWidgetSnapshot.TAB_CLOCK,
                updatedAtMillis = nowEpochMillis
            )
        }

        // 2b. Paused timer
        val pausedTimers = activeTimers.filter { !it.running && !it.finished && !it.waitingForSchedule }
        if (pausedTimers.isNotEmpty()) {
            val first = pausedTimers.first()
            val rem = first.remainingSeconds.coerceAtLeast(1L)
            val extra = if (pausedTimers.size > 1) " (+${pausedTimers.size - 1} more)" else ""
            val footer = nextSchedule?.let { next ->
                val dayHint = if (nextScheduleIsToday) "" else "Tomorrow "
                "Next: ${next.title} • $dayHint${formatTime12h(next.timeMinutes)}"
            } ?: "Tap to resume timer"

            return ChronoWidgetSnapshot(
                mode = WidgetDisplayMode.PAUSED_TIMER,
                badgeLabel = "TIMER PAUSED",
                primaryTitle = first.label.ifBlank { "Paused Timer" },
                secondarySubtitle = "${ScheduledMultiTimerPlanner.formatCompactRemainingTitle(rem)} remaining$extra",
                staticTimeDisplay = formatDurationSeconds(rem),
                countdownTargetEpochMillis = null,
                nextUpFooter = footer,
                openTabKey = ChronoWidgetSnapshot.TAB_CLOCK,
                updatedAtMillis = nowEpochMillis
            )
        }

        // 3. Upcoming class / scheduled slot
        if (nextSchedule != null) {
            val tagName = BuiltInTags.displayName(nextSchedule.tagId, customTags)
            val minutesUntil = if (nextScheduleIsToday) {
                (nextSchedule.timeMinutes - safeNowMin).coerceAtLeast(0L)
            } else {
                (1440L - safeNowMin) + nextSchedule.timeMinutes
            }
            val relativeLabel = formatRelativeStartLabel(
                minutesUntil = minutesUntil,
                isToday = nextScheduleIsToday
            )
            val durationLabel = "${nextSchedule.durationMinutes.coerceAtLeast(1L)}m"
            val footer = when {
                followingSchedule != null -> {
                    "After: ${followingSchedule.title} • ${formatTime12h(followingSchedule.timeMinutes)}"
                }
                nextScheduleIsToday && upcomingToday.size > 1 -> {
                    "${upcomingToday.size - 1} more scheduled today"
                }
                else -> "Tap to view full $tagName schedule"
            }

            return ChronoWidgetSnapshot(
                mode = WidgetDisplayMode.UPCOMING_CLASS,
                badgeLabel = "NEXT • ${tagName.uppercase(Locale.US)}",
                primaryTitle = nextSchedule.title.ifBlank { "Scheduled Class" },
                secondarySubtitle = "$relativeLabel • $durationLabel",
                staticTimeDisplay = formatTime12h(nextSchedule.timeMinutes),
                countdownTargetEpochMillis = null,
                nextUpFooter = footer,
                openTabKey = ChronoWidgetSnapshot.TAB_SCHEDULES,
                updatedAtMillis = nowEpochMillis
            )
        }

        // 4. Empty state
        return ChronoWidgetSnapshot(
            mode = WidgetDisplayMode.EMPTY,
            badgeLabel = "CHRONOSYNC",
            primaryTitle = "All Clear",
            secondarySubtitle = "No upcoming classes or active timers",
            staticTimeDisplay = "--:--",
            countdownTargetEpochMillis = null,
            nextUpFooter = "Tap to add a class or start a timer",
            openTabKey = ChronoWidgetSnapshot.TAB_SCHEDULES,
            updatedAtMillis = nowEpochMillis
        )
    }

    fun formatRelativeStartLabel(minutesUntil: Long, isToday: Boolean): String {
        val safe = minutesUntil.coerceAtLeast(0L)
        if (!isToday) {
            val hours = safe / 60L
            return if (hours in 1L..23L) "Tomorrow (in ${hours}h)" else "Tomorrow"
        }
        if (safe == 0L) return "Starting now"
        if (safe < 60L) return "In ${safe}m"
        val hours = safe / 60L
        val mins = safe % 60L
        return if (mins == 0L) "In ${hours}h" else "In ${hours}h ${mins}m"
    }
}

/**
 * Local SharedPreferences cache for the home screen widget snapshot so the AppWidgetProvider
 * can render immediately even when the app process is cold-started by the launcher.
 */
object ChronoWidgetStore {
    private const val PREFS_NAME = "chronosync_home_widget_prefs"
    private const val KEY_MODE = "mode"
    private const val KEY_BADGE = "badge_label"
    private const val KEY_TITLE = "primary_title"
    private const val KEY_SUBTITLE = "secondary_subtitle"
    private const val KEY_STATIC_TIME = "static_time_display"
    private const val KEY_TARGET_EPOCH = "countdown_target_epoch"
    private const val KEY_FOOTER = "next_up_footer"
    private const val KEY_OPEN_TAB = "open_tab_key"
    private const val KEY_UPDATED_AT = "updated_at_millis"
    private const val KEY_LAST_SIGNATURE = "last_signature"

    fun loadSnapshot(context: Context): ChronoWidgetSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val mode = runCatching {
            WidgetDisplayMode.valueOf(prefs.getString(KEY_MODE, WidgetDisplayMode.EMPTY.name).orEmpty())
        }.getOrDefault(WidgetDisplayMode.EMPTY)
        val rawTarget = prefs.getLong(KEY_TARGET_EPOCH, -1L)
        val targetEpoch = rawTarget.takeIf { it > 0L }
        return ChronoWidgetSnapshot(
            mode = mode,
            badgeLabel = prefs.getString(KEY_BADGE, "CHRONOSYNC").orEmpty().ifBlank { "CHRONOSYNC" },
            primaryTitle = prefs.getString(KEY_TITLE, "All Clear").orEmpty().ifBlank { "All Clear" },
            secondarySubtitle = prefs.getString(KEY_SUBTITLE, "Tap to add a class or start a timer").orEmpty(),
            staticTimeDisplay = prefs.getString(KEY_STATIC_TIME, "--:--").orEmpty().ifBlank { "--:--" },
            countdownTargetEpochMillis = targetEpoch,
            nextUpFooter = prefs.getString(KEY_FOOTER, "Tap to open ChronoSync").orEmpty(),
            openTabKey = prefs.getString(KEY_OPEN_TAB, ChronoWidgetSnapshot.TAB_SCHEDULES).orEmpty()
                .ifBlank { ChronoWidgetSnapshot.TAB_SCHEDULES },
            updatedAtMillis = prefs.getLong(KEY_UPDATED_AT, 0L)
        )
    }

    /**
     * Persists [snapshot] and returns true if the visible widget content changed and widgets
     * should be pushed an update.
     */
    fun saveSnapshotIfChanged(context: Context, snapshot: ChronoWidgetSnapshot, force: Boolean = false): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val nextSig = snapshot.contentSignature()
        val prevSig = prefs.getString(KEY_LAST_SIGNATURE, null)
        if (!force && prevSig == nextSig) {
            return false
        }
        prefs.edit()
            .putString(KEY_MODE, snapshot.mode.name)
            .putString(KEY_BADGE, snapshot.badgeLabel)
            .putString(KEY_TITLE, snapshot.primaryTitle)
            .putString(KEY_SUBTITLE, snapshot.secondarySubtitle)
            .putString(KEY_STATIC_TIME, snapshot.staticTimeDisplay)
            .putLong(KEY_TARGET_EPOCH, snapshot.countdownTargetEpochMillis ?: -1L)
            .putString(KEY_FOOTER, snapshot.nextUpFooter)
            .putString(KEY_OPEN_TAB, snapshot.openTabKey)
            .putLong(KEY_UPDATED_AT, snapshot.updatedAtMillis)
            .putString(KEY_LAST_SIGNATURE, nextSig)
            .apply()
        return true
    }
}
