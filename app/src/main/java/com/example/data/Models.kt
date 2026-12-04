package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BuiltInTags {
    const val COLLEGE = "college"
    const val VACATION = "vacation"
    const val CALL_LIST = "call_list"

    fun isBuiltIn(tagId: String): Boolean =
        tagId == COLLEGE || tagId == VACATION || tagId == CALL_LIST

    fun displayName(tagId: String, customTags: List<CustomTag>): String {
        return when (tagId) {
            COLLEGE -> "College"
            VACATION -> "Vacation"
            CALL_LIST -> "Call List"
            else -> customTags.firstOrNull { it.id == tagId }?.name ?: tagId
        }
    }
}

enum class SectionKey(val label: String, val description: String) {
    COLLEGE("College", "College classes & campus schedule"),
    VACATION("Vacation", "Holiday & travel plans"),
    ADD_ITEM("Add Schedule", "Schedule creator & bulk entry"),
    ALARMS("Alarms", "Schedule alarms & auto-alarms"),
    TIMERS("Timers", "Multi-timers & auto-timers"),
    AI("AI Studio", "AI app customizer & chat"),
    TAGS("Custom Tags", "Call list & temporary/permanent tags"),
    SETTINGS("Settings", "Color themes & Google cloud sync")
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class ScheduleItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val notes: String = "",
    val tagId: String = BuiltInTags.COLLEGE,
    val timeMinutes: Long = 540L, // 09:00 AM
    val durationMinutes: Long = 45L,
    val enabled: Boolean = true,
    val autoAlarm: Boolean = true,
    val autoTimer: Boolean = false,
    val sortOrder: Long = 0L,
    val completedDate: String = "",
    val permanent: Boolean = true,
    val expiresAtMillis: Long = 0L,
    val durationHours: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isCompletedToday(todayKey: String = todayDateKey()): Boolean =
        completedDate.isNotBlank() && completedDate == todayKey

    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean =
        !permanent && expiresAtMillis > 0L && nowMillis > expiresAtMillis

    fun remainingLabel(nowMillis: Long = System.currentTimeMillis()): String {
        if (permanent) return "Permanent"
        if (expiresAtMillis <= 0L) {
            return if (durationHours > 0L) "${durationHours}h limit" else "Temporary"
        }
        val diffMs = expiresAtMillis - nowMillis
        if (diffMs <= 0L) return "Expired"
        val totalHours = diffMs / 3_600_000L
        val days = totalHours / 24L
        val hours = totalHours % 24L
        return when {
            days > 0 -> "${days}d ${hours}h left"
            totalHours > 0 -> "${totalHours}h left"
            else -> "${(diffMs / 60_000L).coerceAtLeast(1)}m left"
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CustomTag(
    @DocumentId val id: String = "",
    val name: String = "",
    val colorName: String = "Magenta",
    val permanent: Boolean = true,
    val expiresAtMillis: Long = 0L,
    val durationHours: Long = 0L,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return !permanent && expiresAtMillis > 0L && nowMillis > expiresAtMillis
    }

    fun remainingLabel(nowMillis: Long = System.currentTimeMillis()): String {
        if (permanent) return "Permanent"
        if (expiresAtMillis <= 0L) return "${durationHours}h limit"
        val diffMs = expiresAtMillis - nowMillis
        if (diffMs <= 0L) return "Expired"
        val totalHours = diffMs / 3_600_000L
        val days = totalHours / 24L
        val hours = totalHours % 24L
        return when {
            days > 0 -> "${days}d ${hours}h left"
            totalHours > 0 -> "${totalHours}h left"
            else -> "${(diffMs / 60_000L).coerceAtLeast(1)}m left"
        }
    }
}

@Keep
@IgnoreExtraProperties
data class AlarmItem(
    @DocumentId val id: String = "",
    val label: String = "",
    val timeMinutes: Long = 480L,
    val enabled: Boolean = true,
    val fromSchedule: Boolean = false,
    val scheduleId: String = "",
    val tagId: String = "",
    val repeatDaily: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TimerItem(
    @DocumentId val id: String = "",
    val label: String = "",
    val durationSeconds: Long = 1500L,
    val selectedForBatch: Boolean = true,
    val fromSchedule: Boolean = false,
    val scheduleId: String = "",
    val groupName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppPreferences(
    @DocumentId val id: String = "preferences",
    val collegeColorName: String = "Cobalt",
    val vacationColorName: String = "Coral",
    val addItemColorName: String = "Emerald",
    val alarmsColorName: String = "Amber",
    val timersColorName: String = "Cyan",
    val aiColorName: String = "Violet",
    val settingsColorName: String = "Slate",
    val tagsColorName: String = "Magenta",
    val autoAlarmEnabled: Boolean = true,
    val autoAlarmLeadMinutes: Long = 5L,
    val autoTimerEnabled: Boolean = true,
    val autoSyncEnabled: Boolean = true,
    val earlyAlertEnabled: Boolean = true,
    val darkTheme: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun colorNameFor(section: SectionKey): String = when (section) {
        SectionKey.COLLEGE -> collegeColorName
        SectionKey.VACATION -> vacationColorName
        SectionKey.ADD_ITEM -> addItemColorName
        SectionKey.ALARMS -> alarmsColorName
        SectionKey.TIMERS -> timersColorName
        SectionKey.AI -> aiColorName
        SectionKey.TAGS -> tagsColorName
        SectionKey.SETTINGS -> settingsColorName
    }
}

@Keep
@IgnoreExtraProperties
data class AiChatSession(
    @DocumentId val id: String = "",
    val title: String = "New Customization",
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiChatMessage(
    @DocumentId val id: String = "",
    val role: String = "user",
    val text: String = "",
    val appliedActions: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

/**
 * In-memory live ticking state for simultaneously running multi-timers.
 */
data class ActiveTimerRun(
    val runId: String,
    val timerId: String,
    val label: String,
    val totalSeconds: Long,
    val remainingSeconds: Long,
    val running: Boolean,
    val finished: Boolean = false,
    val scheduleId: String = "",
    val tagId: String = "",
    val scheduledTimeMinutes: Long? = null,
    val waitingForSchedule: Boolean = false,
    val autoStarted: Boolean = false,
    val targetEndEpochMillis: Long? = null,
    val slotKey: String = ""
) {
    val progress: Float
        get() = if (totalSeconds <= 0L) 0f
        else (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
}

data class ScheduleDraft(
    val title: String = "",
    val notes: String = "",
    val tagId: String = BuiltInTags.COLLEGE,
    val timeMinutes: Long = 540L,
    val durationMinutes: Long = 45L,
    val enabled: Boolean = true,
    val autoAlarm: Boolean = true,
    val autoTimer: Boolean = false,
    val permanent: Boolean = true,
    val tempDurationHours: Long = 24L,
    val expiresAtMillis: Long = 0L
)

fun formatTime12h(timeMinutes: Long): String {
    val clamped = timeMinutes.coerceIn(0L, 1439L)
    val hour24 = (clamped / 60L).toInt()
    val minute = (clamped % 60L).toInt()
    val period = if (hour24 < 12) "AM" else "PM"
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    return String.format(Locale.US, "%02d:%02d %s", hour12, minute, period)
}

fun formatDurationSeconds(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hours = safe / 3600L
    val mins = (safe % 3600L) / 60L
    val secs = safe % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

fun todayDateKey(nowMillis: Long = System.currentTimeMillis()): String {
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
}

fun formatDurationCompact(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(1L)
    val hours = safe / 3600L
    val mins = (safe % 3600L) / 60L
    val secs = safe % 60L
    return buildString {
        if (hours > 0) append("${hours}h ")
        if (mins > 0) append("${mins}m ")
        if (secs > 0 || (hours == 0L && mins == 0L)) append("${secs}s")
    }.trim()
}
