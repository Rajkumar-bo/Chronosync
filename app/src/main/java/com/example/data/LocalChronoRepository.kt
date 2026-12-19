package com.example.data

import android.content.Context
import android.util.Log
import com.example.ui.theme.ThemePreferenceCache
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.UUID

private const val LOCAL_REPO_TAG = "LocalChronoRepository"
private const val LOCAL_STORE_FILE = "chronosync_local_workspace.json"
private const val GUEST_PREFS_NAME = "chronosync_session_prefs"
private const val KEY_GUEST_MODE = "guest_mode_enabled"

/**
 * Persists whether the user chose to open ChronoSync without Gmail / Google Sign-In.
 */
object GuestModeCache {
    fun isGuestModeEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(GUEST_PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_GUEST_MODE, true)
    }

    fun setGuestMode(context: Context, enabled: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(GUEST_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_GUEST_MODE, enabled).apply()
    }
}

/**
 * Pure on-device repository allowing full offline/local usage of ChronoSync without a Gmail or
 * Google account. Never accesses Firestore or Firebase Auth.
 */
class LocalChronoRepository(context: Context) : ChronoDataSource {
    private val appContext = context.applicationContext
    private val storeFile = File(appContext.filesDir, LOCAL_STORE_FILE)
    private val writeMutex = Mutex()
    private val batchDepth = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile
    private var dirtyDuringBatch = false

    private val schedulesFlow = MutableStateFlow<List<ScheduleItem>>(emptyList())
    private val customTagsFlow = MutableStateFlow<List<CustomTag>>(emptyList())
    private val alarmsFlow = MutableStateFlow<List<AlarmItem>>(emptyList())
    private val timersFlow = MutableStateFlow<List<TimerItem>>(emptyList())
    private val preferencesFlow = MutableStateFlow(
        AppPreferences(
            autoSyncEnabled = false,
            darkTheme = ThemePreferenceCache.loadDarkTheme(appContext, fallback = true)
        )
    )
    private val aiSessionsFlow = MutableStateFlow<List<AiChatSession>>(emptyList())
    private val aiMessagesMapFlow = MutableStateFlow<Map<String, List<AiChatMessage>>>(emptyMap())

    init {
        loadFromDisk()
    }

    // --- OBSERVATION FLOWS ---

    override fun observeSchedules(userId: String): Flow<List<ScheduleItem>> =
        schedulesFlow.map { list ->
            list.sortedWith(compareBy<ScheduleItem> { it.sortOrder }.thenBy { it.timeMinutes })
        }

    override fun observeCustomTags(userId: String): Flow<List<CustomTag>> =
        customTagsFlow.map { list -> list.sortedBy { it.sortOrder } }

    override fun observeAlarms(userId: String): Flow<List<AlarmItem>> =
        alarmsFlow.map { list -> list.sortedBy { it.timeMinutes } }

    override fun observeTimers(userId: String): Flow<List<TimerItem>> =
        timersFlow.map { list -> list.sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE } }

    override fun observePreferences(userId: String): Flow<AppPreferences> = preferencesFlow

    override fun observeAiSessions(userId: String): Flow<List<AiChatSession>> =
        aiSessionsFlow.map { list ->
            list.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
        }

    override fun observeAiMessages(userId: String, sessionId: String): Flow<List<AiChatMessage>> =
        aiMessagesMapFlow.map { map ->
            map[sessionId].orEmpty().sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }

    // --- SCHEDULE MUTATIONS ---

    override suspend fun addScheduleItem(draft: ScheduleDraft, sortOrder: Long): Result<String> =
        writeMutex.withLock {
            runCatching {
                val cleanTitle = draft.title.trim().take(120)
                require(cleanTitle.isNotEmpty()) { "Title cannot be empty" }
                val id = UUID.randomUUID().toString()
                val now = Timestamp(Date())
                val safeTempHours = if (draft.permanent) 0L else draft.tempDurationHours.coerceIn(1L, 87600L)
                val expiresAt = when {
                    draft.permanent -> 0L
                    draft.expiresAtMillis > 0L -> draft.expiresAtMillis
                    else -> System.currentTimeMillis() + (safeTempHours * 3_600_000L)
                }
                val item = ScheduleItem(
                    id = id,
                    title = cleanTitle,
                    notes = draft.notes.trim().take(1000),
                    tagId = draft.tagId.trim().take(64).ifEmpty { BuiltInTags.COLLEGE },
                    timeMinutes = draft.timeMinutes.coerceIn(0L, 1439L),
                    durationMinutes = draft.durationMinutes.coerceIn(1L, 1440L),
                    enabled = draft.enabled,
                    autoAlarm = draft.autoAlarm,
                    autoTimer = draft.autoTimer,
                    sortOrder = sortOrder.coerceIn(0L, 100000L),
                    completedDate = "",
                    permanent = draft.permanent,
                    expiresAtMillis = expiresAt,
                    durationHours = safeTempHours,
                    repeatDays = normalizeRepeatDays(draft.repeatDays),
                    createdAt = now,
                    updatedAt = now
                )
                schedulesFlow.value = schedulesFlow.value + item
                persistToDisk()
                id
            }
        }

    override suspend fun addScheduleItemsBulk(
        drafts: List<ScheduleDraft>,
        startingOrder: Long
    ): Result<Int> = writeMutex.withLock {
        runCatching {
            val validDrafts = drafts.filter { it.title.trim().isNotEmpty() }
            require(validDrafts.isNotEmpty()) { "Add at least one schedule item with a title" }
            val now = Timestamp(Date())
            val nowMs = System.currentTimeMillis()
            val created = validDrafts.mapIndexed { idx, draft ->
                val safeTempHours = if (draft.permanent) 0L else draft.tempDurationHours.coerceIn(1L, 87600L)
                val expiresAt = when {
                    draft.permanent -> 0L
                    draft.expiresAtMillis > 0L -> draft.expiresAtMillis
                    else -> nowMs + (safeTempHours * 3_600_000L)
                }
                ScheduleItem(
                    id = UUID.randomUUID().toString(),
                    title = draft.title.trim().take(120),
                    notes = draft.notes.trim().take(1000),
                    tagId = draft.tagId.trim().take(64).ifEmpty { BuiltInTags.COLLEGE },
                    timeMinutes = draft.timeMinutes.coerceIn(0L, 1439L),
                    durationMinutes = draft.durationMinutes.coerceIn(1L, 1440L),
                    enabled = draft.enabled,
                    autoAlarm = draft.autoAlarm,
                    autoTimer = draft.autoTimer,
                    sortOrder = (startingOrder + idx).coerceIn(0L, 100000L),
                    completedDate = "",
                    permanent = draft.permanent,
                    expiresAtMillis = expiresAt,
                    durationHours = safeTempHours,
                    repeatDays = normalizeRepeatDays(draft.repeatDays),
                    createdAt = now,
                    updatedAt = now
                )
            }
            schedulesFlow.value = schedulesFlow.value + created
            persistToDisk()
            created.size
        }
    }

    override suspend fun updateScheduleItem(
        scheduleId: String,
        title: String?,
        notes: String?,
        tagId: String?,
        timeMinutes: Long?,
        durationMinutes: Long?,
        enabled: Boolean?,
        autoAlarm: Boolean?,
        autoTimer: Boolean?,
        sortOrder: Long?,
        completedDate: String?,
        permanent: Boolean?,
        tempDurationHours: Long?,
        expiresAtMillis: Long?,
        repeatDays: List<Int>?
    ): Result<Unit> = writeMutex.withLock {
        runCatching {
            require(scheduleId.isNotBlank()) { "Schedule ID required" }
            val now = Timestamp(Date())
            schedulesFlow.value = schedulesFlow.value.map { item ->
                if (item.id != scheduleId) item
                else {
                    val nextTitle = title?.let {
                        val trimmed = it.trim().take(120)
                        require(trimmed.isNotEmpty()) { "Title cannot be blank" }
                        trimmed
                    } ?: item.title
                    val nextPermanent = permanent ?: item.permanent
                    val nextDurationHours = when {
                        permanent == null -> item.durationHours
                        nextPermanent -> 0L
                        else -> (tempDurationHours ?: item.durationHours.takeIf { it > 0L } ?: 24L).coerceIn(1L, 87600L)
                    }
                    val nextExpiresAt = when {
                        permanent == null -> item.expiresAtMillis
                        nextPermanent -> 0L
                        expiresAtMillis != null && expiresAtMillis > 0L -> expiresAtMillis
                        else -> System.currentTimeMillis() + (nextDurationHours * 3_600_000L)
                    }
                    item.copy(
                        title = nextTitle,
                        notes = notes?.trim()?.take(1000) ?: item.notes,
                        tagId = tagId?.trim()?.take(64)?.ifEmpty { BuiltInTags.COLLEGE } ?: item.tagId,
                        timeMinutes = timeMinutes?.coerceIn(0L, 1439L) ?: item.timeMinutes,
                        durationMinutes = durationMinutes?.coerceIn(1L, 1440L) ?: item.durationMinutes,
                        enabled = enabled ?: item.enabled,
                        autoAlarm = autoAlarm ?: item.autoAlarm,
                        autoTimer = autoTimer ?: item.autoTimer,
                        sortOrder = sortOrder?.coerceIn(0L, 100000L) ?: item.sortOrder,
                        completedDate = completedDate?.trim()?.take(16) ?: item.completedDate,
                        permanent = nextPermanent,
                        expiresAtMillis = nextExpiresAt,
                        durationHours = nextDurationHours,
                        repeatDays = repeatDays?.let(::normalizeRepeatDays) ?: item.repeatDays,
                        updatedAt = now
                    )
                }
            }
            persistToDisk()
        }
    }

    override suspend fun swapScheduleOrder(first: ScheduleItem, second: ScheduleItem): Result<Unit> =
        writeMutex.withLock {
            runCatching {
                val firstOrder = first.sortOrder
                val secondOrder = if (second.sortOrder == firstOrder) firstOrder + 1L else second.sortOrder
                val now = Timestamp(Date())
                schedulesFlow.value = schedulesFlow.value.map { item ->
                    when (item.id) {
                        first.id -> item.copy(sortOrder = secondOrder.coerceIn(0L, 100000L), updatedAt = now)
                        second.id -> item.copy(sortOrder = firstOrder.coerceIn(0L, 100000L), updatedAt = now)
                        else -> item
                    }
                }
                persistToDisk()
            }
        }

    override suspend fun deleteScheduleItem(scheduleId: String): Result<Unit> = writeMutex.withLock {
        runCatching {
            require(scheduleId.isNotBlank())
            schedulesFlow.value = schedulesFlow.value.filterNot { it.id == scheduleId }
            persistToDisk()
        }
    }

    override suspend fun deleteAllSchedulesInTag(items: List<ScheduleItem>): Result<Int> =
        writeMutex.withLock {
            runCatching {
                if (items.isEmpty()) return@runCatching 0
                val ids = items.map { it.id }.toSet()
                schedulesFlow.value = schedulesFlow.value.filterNot { it.id in ids }
                persistToDisk()
                items.size
            }
        }

    // --- CUSTOM TAG MUTATIONS ---

    override suspend fun addCustomTag(
        name: String,
        colorName: String,
        permanent: Boolean,
        durationHours: Long,
        sortOrder: Long
    ): Result<String> = writeMutex.withLock {
        runCatching {
            val cleanName = name.trim().take(50)
            require(cleanName.isNotEmpty()) { "Tag name cannot be empty" }
            val safeHours = if (permanent) 0L else durationHours.coerceIn(1L, 87600L)
            val expiresAt = if (permanent) 0L else System.currentTimeMillis() + (safeHours * 3_600_000L)
            val now = Timestamp(Date())
            val id = UUID.randomUUID().toString()
            val tag = CustomTag(
                id = id,
                name = cleanName,
                colorName = colorName.trim().take(40).ifEmpty { "Magenta" },
                permanent = permanent,
                expiresAtMillis = expiresAt,
                durationHours = safeHours,
                sortOrder = sortOrder.coerceIn(0L, 10000L),
                createdAt = now,
                updatedAt = now
            )
            customTagsFlow.value = customTagsFlow.value + tag
            persistToDisk()
            id
        }
    }

    override suspend fun deleteCustomTag(tagId: String): Result<Unit> = writeMutex.withLock {
        runCatching {
            require(tagId.isNotBlank())
            customTagsFlow.value = customTagsFlow.value.filterNot { it.id == tagId }
            persistToDisk()
        }
    }

    // --- ALARM MUTATIONS ---

    override suspend fun addAlarm(
        label: String,
        timeMinutes: Long,
        enabled: Boolean,
        fromSchedule: Boolean,
        scheduleId: String,
        tagId: String,
        repeatDaily: Boolean
    ): Result<AlarmItem> = writeMutex.withLock {
        runCatching {
            val cleanLabel = label.trim().take(120).ifEmpty { "Scheduled Alarm" }
            val safeMinutes = timeMinutes.coerceIn(0L, 1439L)
            val now = Timestamp(Date())
            val alarm = AlarmItem(
                id = UUID.randomUUID().toString(),
                label = cleanLabel,
                timeMinutes = safeMinutes,
                enabled = enabled,
                fromSchedule = fromSchedule,
                scheduleId = scheduleId.take(128),
                tagId = tagId.take(64),
                repeatDaily = repeatDaily,
                createdAt = now,
                updatedAt = now
            )
            alarmsFlow.value = alarmsFlow.value + alarm
            persistToDisk()
            alarm
        }
    }

    override suspend fun updateAlarm(
        alarmId: String,
        enabled: Boolean?,
        repeatDaily: Boolean?,
        timeMinutes: Long?,
        label: String?
    ): Result<Unit> = writeMutex.withLock {
        runCatching {
            require(alarmId.isNotBlank())
            val now = Timestamp(Date())
            alarmsFlow.value = alarmsFlow.value.map { alarm ->
                if (alarm.id != alarmId) alarm
                else {
                    val nextLabel = label?.let {
                        val clean = it.trim().take(120)
                        require(clean.isNotEmpty())
                        clean
                    } ?: alarm.label
                    alarm.copy(
                        enabled = enabled ?: alarm.enabled,
                        repeatDaily = repeatDaily ?: alarm.repeatDaily,
                        timeMinutes = timeMinutes?.coerceIn(0L, 1439L) ?: alarm.timeMinutes,
                        label = nextLabel,
                        updatedAt = now
                    )
                }
            }
            persistToDisk()
        }
    }

    override suspend fun deleteAlarm(alarmId: String): Result<Unit> = writeMutex.withLock {
        runCatching {
            require(alarmId.isNotBlank())
            alarmsFlow.value = alarmsFlow.value.filterNot { it.id == alarmId }
            persistToDisk()
        }
    }

    override suspend fun deleteAllAlarms(alarms: List<AlarmItem>): Result<Int> = writeMutex.withLock {
        runCatching {
            if (alarms.isEmpty()) return@runCatching 0
            val ids = alarms.map { it.id }.toSet()
            alarmsFlow.value = alarmsFlow.value.filterNot { it.id in ids }
            persistToDisk()
            alarms.size
        }
    }

    // --- TIMER MUTATIONS ---

    override suspend fun addTimer(
        label: String,
        durationSeconds: Long,
        selectedForBatch: Boolean,
        fromSchedule: Boolean,
        scheduleId: String,
        groupName: String
    ): Result<String> = writeMutex.withLock {
        runCatching {
            val cleanLabel = label.trim().take(120).ifEmpty { "Timer" }
            val safeSeconds = durationSeconds.coerceIn(1L, 86400L)
            val now = Timestamp(Date())
            val id = UUID.randomUUID().toString()
            val timer = TimerItem(
                id = id,
                label = cleanLabel,
                durationSeconds = safeSeconds,
                selectedForBatch = selectedForBatch,
                fromSchedule = fromSchedule,
                scheduleId = scheduleId.take(128),
                groupName = groupName.trim().take(60),
                createdAt = now,
                updatedAt = now
            )
            timersFlow.value = timersFlow.value + timer
            persistToDisk()
            id
        }
    }

    override suspend fun updateTimerSelection(timerId: String, selectedForBatch: Boolean): Result<Unit> =
        writeMutex.withLock {
            runCatching {
                require(timerId.isNotBlank())
                val now = Timestamp(Date())
                timersFlow.value = timersFlow.value.map { timer ->
                    if (timer.id != timerId) timer
                    else timer.copy(selectedForBatch = selectedForBatch, updatedAt = now)
                }
                persistToDisk()
            }
        }

    override suspend fun updateTimerDuration(timerId: String, durationSeconds: Long): Result<Unit> =
        writeMutex.withLock {
            runCatching {
                require(timerId.isNotBlank())
                val safeSeconds = durationSeconds.coerceIn(1L, 86400L)
                val now = Timestamp(Date())
                timersFlow.value = timersFlow.value.map { timer ->
                    if (timer.id != timerId) timer
                    else timer.copy(durationSeconds = safeSeconds, updatedAt = now)
                }
                persistToDisk()
            }
        }

    override suspend fun deleteTimer(timerId: String): Result<Unit> = writeMutex.withLock {
        runCatching {
            require(timerId.isNotBlank())
            timersFlow.value = timersFlow.value.filterNot { it.id == timerId }
            persistToDisk()
        }
    }

    // --- PREFERENCES ---

    override suspend fun ensurePreferencesDocument(): Result<Unit> = writeMutex.withLock {
        runCatching {
            if (!storeFile.exists()) {
                val now = Timestamp(Date())
                preferencesFlow.value = preferencesFlow.value.copy(
                    createdAt = preferencesFlow.value.createdAt ?: now,
                    updatedAt = now
                )
                persistToDisk()
            }
        }
    }

    override suspend fun updatePreferencesFields(updates: Map<String, Any>): Result<Unit> =
        writeMutex.withLock {
            runCatching {
                val current = preferencesFlow.value
                val now = Timestamp(Date())
                var next = current.copy(
                    createdAt = current.createdAt ?: now,
                    updatedAt = now
                )
                updates.forEach { (key, value) ->
                    when (key) {
                        "collegeColorName" -> (value as? String)?.let { next = next.copy(collegeColorName = it.take(40)) }
                        "vacationColorName" -> (value as? String)?.let { next = next.copy(vacationColorName = it.take(40)) }
                        "addItemColorName" -> (value as? String)?.let { next = next.copy(addItemColorName = it.take(40)) }
                        "alarmsColorName" -> (value as? String)?.let { next = next.copy(alarmsColorName = it.take(40)) }
                        "timersColorName" -> (value as? String)?.let { next = next.copy(timersColorName = it.take(40)) }
                        "aiColorName" -> (value as? String)?.let { next = next.copy(aiColorName = it.take(40)) }
                        "settingsColorName" -> (value as? String)?.let { next = next.copy(settingsColorName = it.take(40)) }
                        "tagsColorName" -> (value as? String)?.let { next = next.copy(tagsColorName = it.take(40)) }
                        "autoAlarmEnabled" -> (value as? Boolean)?.let { next = next.copy(autoAlarmEnabled = it) }
                        "autoAlarmLeadMinutes" -> (value as? Number)?.let {
                            next = next.copy(autoAlarmLeadMinutes = it.toLong().coerceIn(0L, 120L))
                        }
                        "autoTimerEnabled" -> (value as? Boolean)?.let { next = next.copy(autoTimerEnabled = it) }
                        "autoSyncEnabled" -> (value as? Boolean)?.let { next = next.copy(autoSyncEnabled = it) }
                        "earlyAlertEnabled" -> (value as? Boolean)?.let { next = next.copy(earlyAlertEnabled = it) }
                        "darkTheme" -> (value as? Boolean)?.let { next = next.copy(darkTheme = it) }
                    }
                }
                preferencesFlow.value = next
                persistToDisk()
            }
        }

    override suspend fun triggerCloudBackupSync(): Result<Unit> = Result.success(Unit)

    // --- AI CHAT HISTORY ---

    override suspend fun createAiSession(title: String, firstPreview: String): Result<String> =
        writeMutex.withLock {
            runCatching {
                val id = UUID.randomUUID().toString()
                val now = Timestamp(Date())
                val session = AiChatSession(
                    id = id,
                    title = title.trim().take(120).ifEmpty { "AI Customization" },
                    lastMessagePreview = firstPreview.trim().take(300),
                    messageCount = 0L,
                    createdAt = now,
                    updatedAt = now
                )
                aiSessionsFlow.value = listOf(session) + aiSessionsFlow.value
                aiMessagesMapFlow.value = aiMessagesMapFlow.value + (id to emptyList())
                persistToDisk()
                id
            }
        }

    override suspend fun appendAiMessage(
        sessionId: String,
        role: String,
        text: String,
        appliedActions: String,
        newMessageCount: Long
    ): Result<Unit> = writeMutex.withLock {
        runCatching {
            require(sessionId.isNotBlank())
            val safeRole = if (role == "model") "model" else "user"
            val cleanText = text.trim().take(10000).ifEmpty { "(empty)" }
            val now = Timestamp(Date())
            val msg = AiChatMessage(
                id = UUID.randomUUID().toString(),
                role = safeRole,
                text = cleanText,
                appliedActions = appliedActions.trim().take(1000),
                createdAt = now
            )
            val existing = aiMessagesMapFlow.value[sessionId].orEmpty()
            aiMessagesMapFlow.value = aiMessagesMapFlow.value + (sessionId to (existing + msg))
            aiSessionsFlow.value = aiSessionsFlow.value.map { session ->
                if (session.id != sessionId) session
                else session.copy(
                    lastMessagePreview = cleanText.take(300),
                    messageCount = newMessageCount.coerceIn(0L, 10000L),
                    updatedAt = now
                )
            }
            persistToDisk()
        }
    }

    override suspend fun deleteAiSession(sessionId: String): Result<Unit> = writeMutex.withLock {
        runCatching {
            require(sessionId.isNotBlank())
            aiSessionsFlow.value = aiSessionsFlow.value.filterNot { it.id == sessionId }
            aiMessagesMapFlow.value = aiMessagesMapFlow.value - sessionId
            persistToDisk()
        }
    }

    // --- JSON DISK PERSISTENCE ---

    private fun loadFromDisk() {
        if (!storeFile.exists()) return
        try {
            val raw = storeFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return
            val root = JSONObject(raw)

            root.optJSONArray("schedules")?.let { arr ->
                val list = mutableListOf<ScheduleItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val parsedDays = buildList {
                        val daysArr = o.optJSONArray("repeatDays")
                        if (daysArr != null) {
                            for (d in 0 until daysArr.length()) {
                                val day = daysArr.optInt(d, -1)
                                if (day in 1..7) add(day)
                            }
                        }
                    }
                    list.add(
                        ScheduleItem(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            notes = o.optString("notes"),
                            tagId = o.optString("tagId", BuiltInTags.COLLEGE),
                            timeMinutes = o.optLong("timeMinutes", 540L),
                            durationMinutes = o.optLong("durationMinutes", 45L),
                            enabled = o.optBoolean("enabled", true),
                            autoAlarm = o.optBoolean("autoAlarm", true),
                            autoTimer = o.optBoolean("autoTimer", false),
                            sortOrder = o.optLong("sortOrder", i.toLong()),
                            completedDate = o.optString("completedDate", ""),
                            permanent = o.optBoolean("permanent", true),
                            expiresAtMillis = o.optLong("expiresAtMillis", 0L),
                            durationHours = o.optLong("durationHours", 0L),
                            repeatDays = normalizeRepeatDays(parsedDays),
                            createdAt = o.optTimestamp("createdAt"),
                            updatedAt = o.optTimestamp("updatedAt")
                        )
                    )
                }
                schedulesFlow.value = list
            }

            root.optJSONArray("customTags")?.let { arr ->
                val list = mutableListOf<CustomTag>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list.add(
                        CustomTag(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            colorName = o.optString("colorName", "Magenta"),
                            permanent = o.optBoolean("permanent", true),
                            expiresAtMillis = o.optLong("expiresAtMillis", 0L),
                            durationHours = o.optLong("durationHours", 0L),
                            sortOrder = o.optLong("sortOrder", i.toLong()),
                            createdAt = o.optTimestamp("createdAt"),
                            updatedAt = o.optTimestamp("updatedAt")
                        )
                    )
                }
                customTagsFlow.value = list
            }

            root.optJSONArray("alarms")?.let { arr ->
                val list = mutableListOf<AlarmItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list.add(
                        AlarmItem(
                            id = o.optString("id"),
                            label = o.optString("label"),
                            timeMinutes = o.optLong("timeMinutes", 480L),
                            enabled = o.optBoolean("enabled", true),
                            fromSchedule = o.optBoolean("fromSchedule", false),
                            scheduleId = o.optString("scheduleId", ""),
                            tagId = o.optString("tagId", ""),
                            repeatDaily = o.optBoolean("repeatDaily", true),
                            createdAt = o.optTimestamp("createdAt"),
                            updatedAt = o.optTimestamp("updatedAt")
                        )
                    )
                }
                alarmsFlow.value = list
            }

            root.optJSONArray("timers")?.let { arr ->
                val list = mutableListOf<TimerItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list.add(
                        TimerItem(
                            id = o.optString("id"),
                            label = o.optString("label"),
                            durationSeconds = o.optLong("durationSeconds", 1500L),
                            selectedForBatch = o.optBoolean("selectedForBatch", true),
                            fromSchedule = o.optBoolean("fromSchedule", false),
                            scheduleId = o.optString("scheduleId", ""),
                            groupName = o.optString("groupName", ""),
                            createdAt = o.optTimestamp("createdAt"),
                            updatedAt = o.optTimestamp("updatedAt")
                        )
                    )
                }
                timersFlow.value = list
            }

            root.optJSONObject("preferences")?.let { p ->
                preferencesFlow.value = AppPreferences(
                    id = "preferences",
                    collegeColorName = p.optString("collegeColorName", "Cobalt"),
                    vacationColorName = p.optString("vacationColorName", "Coral"),
                    addItemColorName = p.optString("addItemColorName", "Emerald"),
                    alarmsColorName = p.optString("alarmsColorName", "Amber"),
                    timersColorName = p.optString("timersColorName", "Cyan"),
                    aiColorName = p.optString("aiColorName", "Violet"),
                    settingsColorName = p.optString("settingsColorName", "Slate"),
                    tagsColorName = p.optString("tagsColorName", "Magenta"),
                    autoAlarmEnabled = p.optBoolean("autoAlarmEnabled", true),
                    autoAlarmLeadMinutes = p.optLong("autoAlarmLeadMinutes", 5L),
                    autoTimerEnabled = p.optBoolean("autoTimerEnabled", false),
                    autoSyncEnabled = p.optBoolean("autoSyncEnabled", false),
                    earlyAlertEnabled = p.optBoolean("earlyAlertEnabled", true),
                    darkTheme = p.optBoolean(
                        "darkTheme",
                        ThemePreferenceCache.loadDarkTheme(appContext, fallback = true)
                    ),
                    createdAt = p.optTimestamp("createdAt"),
                    updatedAt = p.optTimestamp("updatedAt")
                )
            }

            root.optJSONArray("aiSessions")?.let { arr ->
                val list = mutableListOf<AiChatSession>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list.add(
                        AiChatSession(
                            id = o.optString("id"),
                            title = o.optString("title", "AI Customization"),
                            lastMessagePreview = o.optString("lastMessagePreview", ""),
                            messageCount = o.optLong("messageCount", 0L),
                            createdAt = o.optTimestamp("createdAt"),
                            updatedAt = o.optTimestamp("updatedAt")
                        )
                    )
                }
                aiSessionsFlow.value = list
            }

            root.optJSONObject("aiMessages")?.let { obj ->
                val map = mutableMapOf<String, List<AiChatMessage>>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val sid = keys.next()
                    val arr = obj.optJSONArray(sid) ?: continue
                    val msgs = mutableListOf<AiChatMessage>()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        msgs.add(
                            AiChatMessage(
                                id = o.optString("id"),
                                role = o.optString("role", "user"),
                                text = o.optString("text", ""),
                                appliedActions = o.optString("appliedActions", ""),
                                createdAt = o.optTimestamp("createdAt")
                            )
                        )
                    }
                    map[sid] = msgs
                }
                aiMessagesMapFlow.value = map
            }
        } catch (e: Exception) {
            Log.w(LOCAL_REPO_TAG, "Failed to load local workspace store", e)
        }
    }

    override suspend fun <T> withBatchedWrites(block: suspend () -> T): T {
        batchDepth.incrementAndGet()
        return try {
            block()
        } finally {
            if (batchDepth.decrementAndGet() == 0 && dirtyDuringBatch) {
                writeMutex.withLock {
                    if (dirtyDuringBatch) {
                        dirtyDuringBatch = false
                        flushSnapshotToDisk()
                    }
                }
            }
        }
    }

    private suspend fun persistToDisk() {
        if (batchDepth.get() > 0) {
            dirtyDuringBatch = true
            return
        }
        flushSnapshotToDisk()
    }

    private suspend fun flushSnapshotToDisk() {
        val snapshotJson = buildJsonSnapshot()
        withContext(Dispatchers.IO) {
            try {
                val tempFile = File(appContext.filesDir, "$LOCAL_STORE_FILE.tmp")
                tempFile.writeText(snapshotJson, Charsets.UTF_8)
                if (!tempFile.renameTo(storeFile)) {
                    storeFile.writeText(snapshotJson, Charsets.UTF_8)
                    tempFile.delete()
                }
            } catch (e: Exception) {
                Log.w(LOCAL_REPO_TAG, "Failed to save local workspace store", e)
            }
        }
    }

    private fun buildJsonSnapshot(): String {
        val root = JSONObject()

        val schedulesArr = JSONArray()
        schedulesFlow.value.forEach { s ->
            schedulesArr.put(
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
                    put("sortOrder", s.sortOrder)
                    put("completedDate", s.completedDate)
                    put("permanent", s.permanent)
                    put("expiresAtMillis", s.expiresAtMillis)
                    put("durationHours", s.durationHours)
                    put("repeatDays", JSONArray(normalizeRepeatDays(s.repeatDays)))
                    s.createdAt?.let { put("createdAt", it.toDate().time) }
                    s.updatedAt?.let { put("updatedAt", it.toDate().time) }
                }
            )
        }
        root.put("schedules", schedulesArr)

        val tagsArr = JSONArray()
        customTagsFlow.value.forEach { t ->
            tagsArr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("name", t.name)
                    put("colorName", t.colorName)
                    put("permanent", t.permanent)
                    put("expiresAtMillis", t.expiresAtMillis)
                    put("durationHours", t.durationHours)
                    put("sortOrder", t.sortOrder)
                    t.createdAt?.let { put("createdAt", it.toDate().time) }
                    t.updatedAt?.let { put("updatedAt", it.toDate().time) }
                }
            )
        }
        root.put("customTags", tagsArr)

        val alarmsArr = JSONArray()
        alarmsFlow.value.forEach { a ->
            alarmsArr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("label", a.label)
                    put("timeMinutes", a.timeMinutes)
                    put("enabled", a.enabled)
                    put("fromSchedule", a.fromSchedule)
                    put("scheduleId", a.scheduleId)
                    put("tagId", a.tagId)
                    put("repeatDaily", a.repeatDaily)
                    a.createdAt?.let { put("createdAt", it.toDate().time) }
                    a.updatedAt?.let { put("updatedAt", it.toDate().time) }
                }
            )
        }
        root.put("alarms", alarmsArr)

        val timersArr = JSONArray()
        timersFlow.value.forEach { tm ->
            timersArr.put(
                JSONObject().apply {
                    put("id", tm.id)
                    put("label", tm.label)
                    put("durationSeconds", tm.durationSeconds)
                    put("selectedForBatch", tm.selectedForBatch)
                    put("fromSchedule", tm.fromSchedule)
                    put("scheduleId", tm.scheduleId)
                    put("groupName", tm.groupName)
                    tm.createdAt?.let { put("createdAt", it.toDate().time) }
                    tm.updatedAt?.let { put("updatedAt", it.toDate().time) }
                }
            )
        }
        root.put("timers", timersArr)

        val prefs = preferencesFlow.value
        root.put(
            "preferences",
            JSONObject().apply {
                put("collegeColorName", prefs.collegeColorName)
                put("vacationColorName", prefs.vacationColorName)
                put("addItemColorName", prefs.addItemColorName)
                put("alarmsColorName", prefs.alarmsColorName)
                put("timersColorName", prefs.timersColorName)
                put("aiColorName", prefs.aiColorName)
                put("settingsColorName", prefs.settingsColorName)
                put("tagsColorName", prefs.tagsColorName)
                put("autoAlarmEnabled", prefs.autoAlarmEnabled)
                put("autoAlarmLeadMinutes", prefs.autoAlarmLeadMinutes)
                put("autoTimerEnabled", prefs.autoTimerEnabled)
                put("autoSyncEnabled", prefs.autoSyncEnabled)
                put("earlyAlertEnabled", prefs.earlyAlertEnabled)
                put("darkTheme", prefs.darkTheme)
                prefs.createdAt?.let { put("createdAt", it.toDate().time) }
                prefs.updatedAt?.let { put("updatedAt", it.toDate().time) }
            }
        )

        val sessionsArr = JSONArray()
        aiSessionsFlow.value.forEach { s ->
            sessionsArr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("lastMessagePreview", s.lastMessagePreview)
                    put("messageCount", s.messageCount)
                    s.createdAt?.let { put("createdAt", it.toDate().time) }
                    s.updatedAt?.let { put("updatedAt", it.toDate().time) }
                }
            )
        }
        root.put("aiSessions", sessionsArr)

        val msgsObj = JSONObject()
        aiMessagesMapFlow.value.forEach { (sid, list) ->
            val arr = JSONArray()
            list.forEach { m ->
                arr.put(
                    JSONObject().apply {
                        put("id", m.id)
                        put("role", m.role)
                        put("text", m.text)
                        put("appliedActions", m.appliedActions)
                        m.createdAt?.let { put("createdAt", it.toDate().time) }
                    }
                )
            }
            msgsObj.put(sid, arr)
        }
        root.put("aiMessages", msgsObj)

        return root.toString()
    }

    private fun JSONObject.optTimestamp(key: String): Timestamp? {
        if (!has(key)) return null
        val millis = optLong(key, -1L)
        return if (millis > 0L) Timestamp(Date(millis)) else null
    }
}
