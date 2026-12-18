package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ChronoRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : ChronoDataSource {
    // Resolves the provisioned named Firestore database ID from firebase_applet_config.xml
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    // --- REALTIME OBSERVATION FLOWS ---

    override fun observeSchedules(userId: String): Flow<List<ScheduleItem>> = flow {
        val path = "users/$userId/schedules"
        emitAll(
            userRoot(userId).collection("schedules")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ScheduleItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<ScheduleItem> { it.sortOrder }.thenBy { it.timeMinutes })
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    override fun observeCustomTags(userId: String): Flow<List<CustomTag>> = flow {
        val path = "users/$userId/tags"
        emitAll(
            userRoot(userId).collection("tags")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CustomTag::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.sortOrder }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    override fun observeAlarms(userId: String): Flow<List<AlarmItem>> = flow {
        val path = "users/$userId/alarms"
        emitAll(
            userRoot(userId).collection("alarms")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AlarmItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.timeMinutes }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    override fun observeTimers(userId: String): Flow<List<TimerItem>> = flow {
        val path = "users/$userId/timers"
        emitAll(
            userRoot(userId).collection("timers")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TimerItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    override fun observePreferences(userId: String): Flow<AppPreferences> = flow {
        val path = "users/$userId/settings/preferences"
        emitAll(
            userRoot(userId).collection("settings").document("preferences")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            AppPreferences::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: AppPreferences()
                    } else {
                        AppPreferences()
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    override fun observeAiSessions(userId: String): Flow<List<AiChatSession>> = flow {
        val path = "users/$userId/ai_sessions"
        emitAll(
            userRoot(userId).collection("ai_sessions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AiChatSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    override fun observeAiMessages(userId: String, sessionId: String): Flow<List<AiChatMessage>> = flow {
        val path = "users/$userId/ai_sessions/$sessionId/messages"
        emitAll(
            userRoot(userId).collection("ai_sessions").document(sessionId).collection("messages")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AiChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        op: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    // --- SCHEDULE MUTATIONS ---

    override suspend fun addScheduleItem(draft: ScheduleDraft, sortOrder: Long): Result<String> {
        var docPath = "users/unknown/schedules"
        return try {
            val uid = requireUserId()
            val cleanTitle = draft.title.trim().take(120)
            require(cleanTitle.isNotEmpty()) { "Title cannot be empty" }
            val docRef = userRoot(uid).collection("schedules").document()
            docPath = docRef.path
            val safeTempHours = if (draft.permanent) 0L else draft.tempDurationHours.coerceIn(1L, 87600L)
            val expiresAt = when {
                draft.permanent -> 0L
                draft.expiresAtMillis > 0L -> draft.expiresAtMillis
                else -> System.currentTimeMillis() + (safeTempHours * 3_600_000L)
            }
            val cleanNotes = draft.notes.trim().take(1000)
            val cleanTagId = draft.tagId.trim().take(64).ifEmpty { BuiltInTags.COLLEGE }
            val safeTime = draft.timeMinutes.coerceIn(0L, 1439L)
            val safeDuration = draft.durationMinutes.coerceIn(1L, 1440L)
            val safeOrder = sortOrder.coerceIn(0L, 100000L)
            val cleanRepeatDays = normalizeRepeatDays(draft.repeatDays)
            val payload = mapOf(
                "title" to cleanTitle,
                "notes" to cleanNotes,
                "tagId" to cleanTagId,
                "timeMinutes" to safeTime,
                "durationMinutes" to safeDuration,
                "enabled" to draft.enabled,
                "autoAlarm" to draft.autoAlarm,
                "autoTimer" to draft.autoTimer,
                "sortOrder" to safeOrder,
                "completedDate" to "",
                "permanent" to draft.permanent,
                "expiresAtMillis" to expiresAt,
                "durationHours" to safeTempHours,
                "repeatDays" to cleanRepeatDays,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            try {
                docRef.set(payload).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
                val compatNotes = if (draft.permanent) {
                    cleanNotes
                } else {
                    val tempSuffix = "[Temp ${safeTempHours}h]"
                    if (cleanNotes.isBlank()) tempSuffix else "$cleanNotes $tempSuffix".take(1000)
                }
                val corePayload = mapOf(
                    "title" to cleanTitle,
                    "notes" to compatNotes,
                    "tagId" to cleanTagId,
                    "timeMinutes" to safeTime,
                    "durationMinutes" to safeDuration,
                    "enabled" to draft.enabled,
                    "autoAlarm" to draft.autoAlarm,
                    "autoTimer" to draft.autoTimer,
                    "sortOrder" to safeOrder,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(corePayload).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun addScheduleItemsBulk(drafts: List<ScheduleDraft>, startingOrder: Long): Result<Int> {
        var path = "users/unknown/schedules"
        return try {
            val uid = requireUserId()
            val validDrafts = drafts.filter { it.title.trim().isNotEmpty() }
            require(validDrafts.isNotEmpty()) { "Add at least one schedule item with a title" }
            path = "users/$uid/schedules"
            val nowMs = System.currentTimeMillis()
            val fullBatch = db.batch()
            validDrafts.forEachIndexed { idx, draft ->
                val docRef = userRoot(uid).collection("schedules").document()
                val safeTempHours = if (draft.permanent) 0L else draft.tempDurationHours.coerceIn(1L, 87600L)
                val expiresAt = when {
                    draft.permanent -> 0L
                    draft.expiresAtMillis > 0L -> draft.expiresAtMillis
                    else -> nowMs + (safeTempHours * 3_600_000L)
                }
                val payload = mapOf(
                    "title" to draft.title.trim().take(120),
                    "notes" to draft.notes.trim().take(1000),
                    "tagId" to draft.tagId.trim().take(64).ifEmpty { BuiltInTags.COLLEGE },
                    "timeMinutes" to draft.timeMinutes.coerceIn(0L, 1439L),
                    "durationMinutes" to draft.durationMinutes.coerceIn(1L, 1440L),
                    "enabled" to draft.enabled,
                    "autoAlarm" to draft.autoAlarm,
                    "autoTimer" to draft.autoTimer,
                    "sortOrder" to (startingOrder + idx).coerceIn(0L, 100000L),
                    "completedDate" to "",
                    "permanent" to draft.permanent,
                    "expiresAtMillis" to expiresAt,
                    "durationHours" to safeTempHours,
                    "repeatDays" to normalizeRepeatDays(draft.repeatDays),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                fullBatch.set(docRef, payload)
            }
            try {
                fullBatch.commit().await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
                val compatBatch = db.batch()
                validDrafts.forEachIndexed { idx, draft ->
                    val docRef = userRoot(uid).collection("schedules").document()
                    val cleanNotes = draft.notes.trim().take(1000)
                    val safeTempHours = if (draft.permanent) 0L else draft.tempDurationHours.coerceIn(1L, 87600L)
                    val compatNotes = if (draft.permanent) {
                        cleanNotes
                    } else {
                        val tempSuffix = "[Temp ${safeTempHours}h]"
                        if (cleanNotes.isBlank()) tempSuffix else "$cleanNotes $tempSuffix".take(1000)
                    }
                    val corePayload = mapOf(
                        "title" to draft.title.trim().take(120),
                        "notes" to compatNotes,
                        "tagId" to draft.tagId.trim().take(64).ifEmpty { BuiltInTags.COLLEGE },
                        "timeMinutes" to draft.timeMinutes.coerceIn(0L, 1439L),
                        "durationMinutes" to draft.durationMinutes.coerceIn(1L, 1440L),
                        "enabled" to draft.enabled,
                        "autoAlarm" to draft.autoAlarm,
                        "autoTimer" to draft.autoTimer,
                        "sortOrder" to (startingOrder + idx).coerceIn(0L, 100000L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    compatBatch.set(docRef, corePayload)
                }
                compatBatch.commit().await()
            }
            Result.success(validDrafts.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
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
    ): Result<Unit> {
        var docPath = "users/unknown/schedules/$scheduleId"
        return try {
            val uid = requireUserId()
            require(scheduleId.isNotBlank()) { "Schedule ID required" }
            val docRef = userRoot(uid).collection("schedules").document(scheduleId)
            docPath = docRef.path
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            title?.let {
                val trimmed = it.trim().take(120)
                require(trimmed.isNotEmpty()) { "Title cannot be blank" }
                updates["title"] = trimmed
            }
            notes?.let { updates["notes"] = it.trim().take(1000) }
            tagId?.let { updates["tagId"] = it.trim().take(64).ifEmpty { BuiltInTags.COLLEGE } }
            timeMinutes?.let { updates["timeMinutes"] = it.coerceIn(0L, 1439L) }
            durationMinutes?.let { updates["durationMinutes"] = it.coerceIn(1L, 1440L) }
            enabled?.let { updates["enabled"] = it }
            autoAlarm?.let { updates["autoAlarm"] = it }
            autoTimer?.let { updates["autoTimer"] = it }
            sortOrder?.let { updates["sortOrder"] = it.coerceIn(0L, 100000L) }
            completedDate?.let { updates["completedDate"] = it.trim().take(16) }
            repeatDays?.let { updates["repeatDays"] = normalizeRepeatDays(it) }
            if (permanent != null) {
                updates["permanent"] = permanent
                if (permanent) {
                    updates["durationHours"] = 0L
                    updates["expiresAtMillis"] = 0L
                } else {
                    val safeHours = (tempDurationHours ?: 24L).coerceIn(1L, 87600L)
                    val targetExpiry = expiresAtMillis?.takeIf { it > 0L }
                        ?: (System.currentTimeMillis() + (safeHours * 3_600_000L))
                    updates["durationHours"] = safeHours
                    updates["expiresAtMillis"] = targetExpiry
                }
            }

            try {
                docRef.update(updates).await()
            } catch (e: FirebaseFirestoreException) {
                val hasExtendedFields = updates.containsKey("permanent") ||
                    updates.containsKey("durationHours") ||
                    updates.containsKey("expiresAtMillis") ||
                    updates.containsKey("repeatDays")
                if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED || !hasExtendedFields) {
                    throw e
                }
                val compatUpdates = updates.filterKeys {
                    it != "permanent" &&
                        it != "durationHours" &&
                        it != "expiresAtMillis" &&
                        it != "repeatDays"
                }
                docRef.update(compatUpdates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun swapScheduleOrder(first: ScheduleItem, second: ScheduleItem): Result<Unit> {
        var path = "users/unknown/schedules"
        return try {
            val uid = requireUserId()
            path = "users/$uid/schedules"
            val firstOrder = first.sortOrder
            val secondOrder = if (second.sortOrder == firstOrder) firstOrder + 1L else second.sortOrder
            val batch = db.batch()
            batch.update(
                userRoot(uid).collection("schedules").document(first.id),
                mapOf("sortOrder" to secondOrder.coerceIn(0L, 100000L), "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                userRoot(uid).collection("schedules").document(second.id),
                mapOf("sortOrder" to firstOrder.coerceIn(0L, 100000L), "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteScheduleItem(scheduleId: String): Result<Unit> {
        var docPath = "users/unknown/schedules/$scheduleId"
        return try {
            val uid = requireUserId()
            require(scheduleId.isNotBlank())
            val docRef = userRoot(uid).collection("schedules").document(scheduleId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteAllSchedulesInTag(items: List<ScheduleItem>): Result<Int> {
        var path = "users/unknown/schedules"
        return try {
            val uid = requireUserId()
            path = "users/$uid/schedules"
            if (items.isEmpty()) return Result.success(0)
            items.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { item ->
                    if (item.id.isNotBlank()) {
                        batch.delete(userRoot(uid).collection("schedules").document(item.id))
                    }
                }
                batch.commit().await()
            }
            Result.success(items.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- CUSTOM TAG MUTATIONS ---

    override suspend fun addCustomTag(
        name: String,
        colorName: String,
        permanent: Boolean,
        durationHours: Long,
        sortOrder: Long
    ): Result<String> {
        var docPath = "users/unknown/tags"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(50)
            require(cleanName.isNotEmpty()) { "Tag name cannot be empty" }
            val safeHours = if (permanent) 0L else durationHours.coerceIn(1L, 87600L)
            val expiresAt = if (permanent) 0L else System.currentTimeMillis() + (safeHours * 3_600_000L)
            val docRef = userRoot(uid).collection("tags").document()
            docPath = docRef.path
            val payload = mapOf(
                "name" to cleanName,
                "colorName" to colorName.trim().take(40).ifEmpty { "Magenta" },
                "permanent" to permanent,
                "expiresAtMillis" to expiresAt,
                "durationHours" to safeHours,
                "sortOrder" to sortOrder.coerceIn(0L, 10000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteCustomTag(tagId: String): Result<Unit> {
        var docPath = "users/unknown/tags/$tagId"
        return try {
            val uid = requireUserId()
            require(tagId.isNotBlank())
            val docRef = userRoot(uid).collection("tags").document(tagId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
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
    ): Result<AlarmItem> {
        var docPath = "users/unknown/alarms"
        return try {
            val uid = requireUserId()
            val cleanLabel = label.trim().take(120).ifEmpty { "Scheduled Alarm" }
            val safeMinutes = timeMinutes.coerceIn(0L, 1439L)
            val docRef = userRoot(uid).collection("alarms").document()
            docPath = docRef.path
            val payload = mapOf(
                "label" to cleanLabel,
                "timeMinutes" to safeMinutes,
                "enabled" to enabled,
                "fromSchedule" to fromSchedule,
                "scheduleId" to scheduleId.take(128),
                "tagId" to tagId.take(64),
                "repeatDaily" to repeatDaily,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(
                AlarmItem(
                    id = docRef.id,
                    label = cleanLabel,
                    timeMinutes = safeMinutes,
                    enabled = enabled,
                    fromSchedule = fromSchedule,
                    scheduleId = scheduleId,
                    tagId = tagId,
                    repeatDaily = repeatDaily
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateAlarm(
        alarmId: String,
        enabled: Boolean?,
        repeatDaily: Boolean?,
        timeMinutes: Long?,
        label: String?
    ): Result<Unit> {
        var docPath = "users/unknown/alarms/$alarmId"
        return try {
            val uid = requireUserId()
            require(alarmId.isNotBlank())
            val docRef = userRoot(uid).collection("alarms").document(alarmId)
            docPath = docRef.path
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            enabled?.let { updates["enabled"] = it }
            repeatDaily?.let { updates["repeatDaily"] = it }
            timeMinutes?.let { updates["timeMinutes"] = it.coerceIn(0L, 1439L) }
            label?.let {
                val clean = it.trim().take(120)
                require(clean.isNotEmpty())
                updates["label"] = clean
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteAlarm(alarmId: String): Result<Unit> {
        var docPath = "users/unknown/alarms/$alarmId"
        return try {
            val uid = requireUserId()
            require(alarmId.isNotBlank())
            val docRef = userRoot(uid).collection("alarms").document(alarmId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteAllAlarms(alarms: List<AlarmItem>): Result<Int> {
        var path = "users/unknown/alarms"
        return try {
            val uid = requireUserId()
            path = "users/$uid/alarms"
            if (alarms.isEmpty()) return Result.success(0)
            alarms.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { alarm ->
                    if (alarm.id.isNotBlank()) {
                        batch.delete(userRoot(uid).collection("alarms").document(alarm.id))
                    }
                }
                batch.commit().await()
            }
            Result.success(alarms.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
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
    ): Result<String> {
        var docPath = "users/unknown/timers"
        return try {
            val uid = requireUserId()
            val cleanLabel = label.trim().take(120).ifEmpty { "Timer" }
            val safeSeconds = durationSeconds.coerceIn(1L, 86400L)
            val docRef = userRoot(uid).collection("timers").document()
            docPath = docRef.path
            val payload = mapOf(
                "label" to cleanLabel,
                "durationSeconds" to safeSeconds,
                "selectedForBatch" to selectedForBatch,
                "fromSchedule" to fromSchedule,
                "scheduleId" to scheduleId.take(128),
                "groupName" to groupName.trim().take(60),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateTimerSelection(timerId: String, selectedForBatch: Boolean): Result<Unit> {
        var docPath = "users/unknown/timers/$timerId"
        return try {
            val uid = requireUserId()
            require(timerId.isNotBlank())
            val docRef = userRoot(uid).collection("timers").document(timerId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "selectedForBatch" to selectedForBatch,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateTimerDuration(timerId: String, durationSeconds: Long): Result<Unit> {
        var docPath = "users/unknown/timers/$timerId"
        return try {
            val uid = requireUserId()
            require(timerId.isNotBlank())
            val safeSeconds = durationSeconds.coerceIn(1L, 86400L)
            val docRef = userRoot(uid).collection("timers").document(timerId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "durationSeconds" to safeSeconds,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteTimer(timerId: String): Result<Unit> {
        var docPath = "users/unknown/timers/$timerId"
        return try {
            val uid = requireUserId()
            require(timerId.isNotBlank())
            val docRef = userRoot(uid).collection("timers").document(timerId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- PREFERENCES / SECTION COLORS & SYNC ---

    override suspend fun ensurePreferencesDocument(): Result<Unit> {
        var docPath = "users/unknown/settings/preferences"
        return try {
            val uid = requireUserId()
            val docRef = userRoot(uid).collection("settings").document("preferences")
            docPath = docRef.path
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val defaults = AppPreferences()
                docRef.set(buildPreferencesCreateMap(defaults)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updatePreferencesFields(updates: Map<String, Any>): Result<Unit> {
        var docPath = "users/unknown/settings/preferences"
        return try {
            val uid = requireUserId()
            val docRef = userRoot(uid).collection("settings").document("preferences")
            docPath = docRef.path
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val base = buildPreferencesCreateMap(AppPreferences()).toMutableMap()
                updates.forEach { (k, v) -> base[k] = v }
                base["createdAt"] = FieldValue.serverTimestamp()
                base["updatedAt"] = FieldValue.serverTimestamp()
                docRef.set(base).await()
            } else {
                val payload = updates.toMutableMap()
                payload["updatedAt"] = FieldValue.serverTimestamp()
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun triggerCloudBackupSync(): Result<Unit> {
        return updatePreferencesFields(mapOf("autoSyncEnabled" to true))
    }

    private fun buildPreferencesCreateMap(prefs: AppPreferences): Map<String, Any> = mapOf(
        "collegeColorName" to prefs.collegeColorName.take(40).ifEmpty { "Cobalt" },
        "vacationColorName" to prefs.vacationColorName.take(40).ifEmpty { "Coral" },
        "addItemColorName" to prefs.addItemColorName.take(40).ifEmpty { "Emerald" },
        "alarmsColorName" to prefs.alarmsColorName.take(40).ifEmpty { "Amber" },
        "timersColorName" to prefs.timersColorName.take(40).ifEmpty { "Cyan" },
        "aiColorName" to prefs.aiColorName.take(40).ifEmpty { "Violet" },
        "settingsColorName" to prefs.settingsColorName.take(40).ifEmpty { "Slate" },
        "tagsColorName" to prefs.tagsColorName.take(40).ifEmpty { "Magenta" },
        "autoAlarmEnabled" to prefs.autoAlarmEnabled,
        "autoAlarmLeadMinutes" to prefs.autoAlarmLeadMinutes.coerceIn(0L, 120L),
        "autoTimerEnabled" to prefs.autoTimerEnabled,
        "autoSyncEnabled" to prefs.autoSyncEnabled,
        "earlyAlertEnabled" to prefs.earlyAlertEnabled,
        "darkTheme" to prefs.darkTheme,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    // --- AI CHAT HISTORY MUTATIONS ---

    override suspend fun createAiSession(title: String, firstPreview: String): Result<String> {
        var docPath = "users/unknown/ai_sessions"
        return try {
            val uid = requireUserId()
            val docRef = userRoot(uid).collection("ai_sessions").document()
            docPath = docRef.path
            val payload = mapOf(
                "title" to title.trim().take(120).ifEmpty { "AI Customization" },
                "lastMessagePreview" to firstPreview.trim().take(300),
                "messageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun appendAiMessage(
        sessionId: String,
        role: String,
        text: String,
        appliedActions: String,
        newMessageCount: Long
    ): Result<Unit> {
        var docPath = "users/unknown/ai_sessions/$sessionId/messages"
        return try {
            val uid = requireUserId()
            require(sessionId.isNotBlank())
            val safeRole = if (role == "model") "model" else "user"
            val cleanText = text.trim().take(10000).ifEmpty { "(empty)" }
            val sessionRef = userRoot(uid).collection("ai_sessions").document(sessionId)
            val msgRef = sessionRef.collection("messages").document()
            docPath = msgRef.path

            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "role" to safeRole,
                    "text" to cleanText,
                    "appliedActions" to appliedActions.trim().take(1000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                sessionRef,
                mapOf(
                    "lastMessagePreview" to cleanText.take(300),
                    "messageCount" to newMessageCount.coerceIn(0L, 10000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteAiSession(sessionId: String): Result<Unit> {
        var docPath = "users/unknown/ai_sessions/$sessionId"
        return try {
            val uid = requireUserId()
            require(sessionId.isNotBlank())
            val sessionRef = userRoot(uid).collection("ai_sessions").document(sessionId)
            docPath = sessionRef.path
            val messages = sessionRef.collection("messages").get().await()
            messages.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            sessionRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
