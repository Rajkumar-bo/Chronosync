package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val AI_TAG = "AiCustomizerService"
private const val PRIMARY_MODEL_NAME = "gemini-3.8-flash"
private const val FAST_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 35_000L
private const val FALLBACK_TIMEOUT_MS = 25_000L
private const val EXTERNAL_TIMEOUT_MS = 45_000L
private const val TAG_SUGGESTION_TIMEOUT_MS = 30_000L

data class AiActionInstruction(
    val type: String,
    val title: String = "",
    val matchTitle: String = "",
    val notes: String = "",
    val tagId: String = "",
    val timeMinutes: Long = -1L,
    val durationMinutes: Long = -1L,
    val durationSeconds: Long = -1L,
    val enabled: Boolean? = null,
    val completedToday: Boolean? = null,
    val repeatDaily: Boolean? = null,
    val sectionKey: String = "",
    val colorName: String = "",
    val permanent: Boolean? = null,
    val durationHours: Long = -1L,
    val autoAlarmEnabled: Boolean? = null,
    val autoAlarmLeadMinutes: Long = -1L,
    val autoTimerEnabled: Boolean? = null,
    val earlyAlertEnabled: Boolean? = null,
    val darkTheme: Boolean? = null,
    val groupName: String = "",
    val repeatDays: List<Int>? = null
)

data class AiCustomizerResult(
    val reply: String,
    val actions: List<AiActionInstruction>,
    val providerUsed: String = AiProviderType.FIREBASE_GEMINI.shortLabel
)

data class AiTagSuggestion(
    val category: String, // "COLLEGE", "VACATION", "CALL_LIST", or "CUSTOM"
    val existingCustomTagId: String = "",
    val suggestedTagLabel: String,
    val suggestedColorName: String = "Magenta",
    val reason: String = ""
)

class AiCustomizerService(
    private val providerStore: AiProviderStore? = null
) {

    private val responseSchema: Schema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(description = "Concise reply summarizing the answer or changes."),
            "actions" to Schema.array(
                description = "App customization actions to execute; empty if only chatting.",
                items = Schema.obj(
                    properties = mapOf(
                        "type" to Schema.enumeration(
                            values = listOf(
                                "ADD_SCHEDULE",
                                "UPDATE_SCHEDULE",
                                "DELETE_SCHEDULE",
                                "DELETE_ALL_SCHEDULES_IN_TAG",
                                "SET_SECTION_COLOR",
                                "SET_THEME",
                                "ADD_ALARM",
                                "UPDATE_ALARM",
                                "DELETE_ALARM",
                                "ADD_TIMER",
                                "DELETE_TIMER",
                                "CREATE_TAG",
                                "DELETE_TAG",
                                "UPDATE_AUTO_SETTINGS",
                                "SYNC_ALARMS_FROM_SCHEDULES",
                                "SYNC_TIMERS_FROM_SCHEDULES"
                            )
                        ),
                        "title" to Schema.string(),
                        "matchTitle" to Schema.string(),
                        "notes" to Schema.string(),
                        "tagId" to Schema.string(),
                        "timeMinutes" to Schema.integer(),
                        "durationMinutes" to Schema.integer(),
                        "durationSeconds" to Schema.integer(),
                        "enabled" to Schema.boolean(),
                        "completedToday" to Schema.boolean(),
                        "repeatDaily" to Schema.boolean(),
                        "sectionKey" to Schema.enumeration(
                            values = listOf(
                                "COLLEGE", "VACATION", "ADD_ITEM", "ALARMS",
                                "TIMERS", "AI", "TAGS", "SETTINGS"
                            )
                        ),
                        "colorName" to Schema.string(),
                        "permanent" to Schema.boolean(),
                        "durationHours" to Schema.integer(),
                        "autoAlarmEnabled" to Schema.boolean(),
                        "autoAlarmLeadMinutes" to Schema.integer(),
                        "autoTimerEnabled" to Schema.boolean(),
                        "earlyAlertEnabled" to Schema.boolean(),
                        "darkTheme" to Schema.boolean(),
                        "groupName" to Schema.string(),
                        "repeatDays" to Schema.array(
                            description = "Optional ISO weekdays 1=Mon..7=Sun (empty for Every Day).",
                            items = Schema.integer()
                        )
                    ),
                    optionalProperties = listOf(
                        "title", "matchTitle", "notes", "tagId", "timeMinutes",
                        "durationMinutes", "durationSeconds", "enabled", "completedToday",
                        "repeatDaily", "sectionKey", "colorName", "permanent", "durationHours",
                        "autoAlarmEnabled", "autoAlarmLeadMinutes", "autoTimerEnabled",
                        "earlyAlertEnabled", "darkTheme", "groupName", "repeatDays"
                    )
                )
            )
        )
    )

    private val customizerSystemPromptText: String = """
        You are ChronoSync AI, a full-control in-app customizer for an Android schedule, alarm, multi-timer, and theme app.
        Return ONLY valid JSON with exact structure: {"reply": "string", "actions": [ ... ]}.
        Action types you can execute directly inside the app:
        1. ADD_SCHEDULE: title, notes, tagId ('college', 'vacation', 'call_list', or custom tag id/name), timeMinutes (0..1439, e.g. 540=9:00 AM, 810=1:30 PM), durationMinutes (1..1440), enabled, permanent (true/false), durationHours (1..87600 if temporary), repeatDays (optional array of ISO weekdays 1=Mon..7=Sun; omit or [] for every day).
        2. UPDATE_SCHEDULE: matchTitle (existing schedule title substring), plus any fields to change (title, notes, tagId, timeMinutes, durationMinutes, enabled, completedToday, permanent, durationHours, repeatDays).
        3. DELETE_SCHEDULE: matchTitle.
        4. DELETE_ALL_SCHEDULES_IN_TAG: tagId ('college', 'vacation', 'call_list', or custom tag name/id).
        5. SET_SECTION_COLOR: sectionKey in [COLLEGE, VACATION, ADD_ITEM, ALARMS, TIMERS, AI, TAGS, SETTINGS], colorName (e.g. Cobalt, Coral, Emerald, Gold, Crimson, Violet, Cyan, Magenta, Slate, Mint, Rose, Midnight Blue).
        6. SET_THEME: darkTheme (true for dark mode, false for light mode).
        7. ADD_ALARM: title, timeMinutes (0..1439), repeatDaily (true/false), enabled.
        8. UPDATE_ALARM: matchTitle, plus title/timeMinutes/enabled/repeatDaily.
        9. DELETE_ALARM: matchTitle (or 'ALL' to delete all alarms).
        10. ADD_TIMER: title, durationSeconds (1..86400) or durationMinutes, groupName.
        11. DELETE_TIMER: matchTitle.
        12. CREATE_TAG: title, colorName, permanent (true/false), durationHours if temporary.
        13. DELETE_TAG: matchTitle.
        14. UPDATE_AUTO_SETTINGS: autoAlarmEnabled, autoAlarmLeadMinutes (0..120), autoTimerEnabled, earlyAlertEnabled, darkTheme.
        15. SYNC_ALARMS_FROM_SCHEDULES: auto-creates alarms from all active schedules.
        16. SYNC_TIMERS_FROM_SCHEDULES: auto-creates timers from all active schedules.
        Leave actions as [] if the user is just asking a question. Keep reply concise and helpful.
    """.trimIndent()

    private val customizerSystemInstruction by lazy {
        content { text(customizerSystemPromptText) }
    }

    private val model: GenerativeModel by lazy {
        val config = generationConfig {
            responseMimeType = "application/json"
            responseSchema = this@AiCustomizerService.responseSchema
            temperature = 0.3f
            maxOutputTokens = 2048
            thinkingConfig = thinkingConfig {
                thinkingLevel = ThinkingLevel.LOW
            }
        }
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = config,
            systemInstruction = customizerSystemInstruction
        )
    }

    private val fastFallbackModel: GenerativeModel by lazy {
        val config = generationConfig {
            responseMimeType = "application/json"
            responseSchema = this@AiCustomizerService.responseSchema
            temperature = 0.3f
            maxOutputTokens = 2048
        }
        Firebase.ai.generativeModel(
            modelName = FAST_MODEL_NAME,
            generationConfig = config,
            systemInstruction = customizerSystemInstruction
        )
    }

    private suspend fun collectStreamedText(
        targetModel: GenerativeModel,
        prompt: String,
        timeoutMs: Long
    ): String {
        return withTimeout(timeoutMs) {
            val buffer = StringBuilder()
            targetModel.generateContentStream(prompt).collect { chunk ->
                val text = chunk.text
                if (!text.isNullOrEmpty()) {
                    buffer.append(text)
                }
            }
            buffer.toString()
        }
    }

    private suspend fun callBuiltInFirebaseGemini(prompt: String): String {
        return try {
            collectStreamedText(model, prompt, PRIMARY_TIMEOUT_MS)
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                Log.w(AI_TAG, "Primary model ($PRIMARY_MODEL_NAME) timed out; retrying with $FAST_MODEL_NAME")
                collectStreamedText(fastFallbackModel, prompt, FALLBACK_TIMEOUT_MS)
            } else {
                throw e
            }
        } catch (e: Exception) {
            Log.w(AI_TAG, "Primary model ($PRIMARY_MODEL_NAME) failed (${e.javaClass.simpleName}); retrying with $FAST_MODEL_NAME", e)
            collectStreamedText(fastFallbackModel, prompt, FALLBACK_TIMEOUT_MS)
        }
    }

    suspend fun sendCustomizationPrompt(
        userPrompt: String,
        recentHistory: List<AiChatMessage>,
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag>,
        alarms: List<AlarmItem>,
        timers: List<TimerItem>,
        preferences: AppPreferences
    ): Result<AiCustomizerResult> = withContext(Dispatchers.IO) {
        val config = providerStore?.currentConfig() ?: AiProviderConfig()
        val activeProvider = config.activeProvider
        try {
            val snapshotSummary = buildAppStateContext(schedules, customTags, alarms, timers, preferences)
            val historyText = recentHistory.takeLast(6).joinToString("\n") { msg ->
                val label = if (msg.role == "user") "User" else "Assistant"
                "$label: ${msg.text.take(300)}"
            }

            val fullPrompt = buildString {
                appendLine("=== APP STATE ===")
                appendLine(snapshotSummary)
                if (historyText.isNotBlank()) {
                    appendLine("\n=== RECENT CHAT ===")
                    appendLine(historyText)
                }
                appendLine("\n=== REQUEST ===")
                appendLine(userPrompt)
            }

            val (rawResponse, usedProviderLabel) = executeWithRouting(
                activeProvider = activeProvider,
                config = config,
                systemPrompt = customizerSystemPromptText,
                userPrompt = fullPrompt,
                firebaseCall = { callBuiltInFirebaseGemini(fullPrompt) }
            )

            if (rawResponse.isBlank()) {
                return@withContext Result.failure(IllegalStateException("AI returned an empty response."))
            }

            val parsed = parseStructuredResponse(rawResponse, usedProviderLabel)
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(AI_TAG, "AI customization timed out", e)
            Result.failure(Exception("AI request timed out. Tap Retry or switch AI provider."))
        } catch (e: RequestTimeoutException) {
            Log.e(AI_TAG, "AI customization request timed out", e)
            Result.failure(Exception("AI request timed out. Tap Retry or switch AI provider."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AI_TAG, "AI customization failed (${activeProvider.name})", e)
            Result.failure(Exception(formatUserFacingError(activeProvider, e)))
        }
    }

    private suspend fun executeWithRouting(
        activeProvider: AiProviderType,
        config: AiProviderConfig,
        systemPrompt: String,
        userPrompt: String,
        firebaseCall: suspend () -> String,
        maxTokens: Int = 2048
    ): Pair<String, String> {
        if (activeProvider == AiProviderType.FIREBASE_GEMINI) {
            return try {
                firebaseCall() to AiProviderType.FIREBASE_GEMINI.shortLabel
            } catch (primaryErr: CancellationException) {
                if (primaryErr is TimeoutCancellationException && config.autoFallbackToCustomAi) {
                    val backup = config.firstConfiguredExternalProvider()
                    if (backup != null) {
                        val fallbackText = withTimeout(EXTERNAL_TIMEOUT_MS) {
                            ExternalAiHttpClient.requestCompletion(
                                provider = backup,
                                config = config,
                                systemInstruction = systemPrompt,
                                userPrompt = userPrompt,
                                jsonMode = true,
                                maxTokens = maxTokens
                            )
                        }
                        fallbackText to "${backup.shortLabel} (Fallback)"
                    } else {
                        throw primaryErr
                    }
                } else {
                    throw primaryErr
                }
            } catch (primaryErr: Exception) {
                if (config.autoFallbackToCustomAi) {
                    val backup = config.firstConfiguredExternalProvider()
                    if (backup != null) {
                        Log.w(AI_TAG, "Built-in Gemini failed; falling back to ${backup.displayName}", primaryErr)
                        val fallbackText = withTimeout(EXTERNAL_TIMEOUT_MS) {
                            ExternalAiHttpClient.requestCompletion(
                                provider = backup,
                                config = config,
                                systemInstruction = systemPrompt,
                                userPrompt = userPrompt,
                                jsonMode = true,
                                maxTokens = maxTokens
                            )
                        }
                        return fallbackText to "${backup.shortLabel} (Fallback)"
                    }
                }
                throw primaryErr
            }
        } else {
            val externalText = withTimeout(EXTERNAL_TIMEOUT_MS) {
                ExternalAiHttpClient.requestCompletion(
                    provider = activeProvider,
                    config = config,
                    systemInstruction = systemPrompt,
                    userPrompt = userPrompt,
                    jsonMode = true,
                    maxTokens = maxTokens
                )
            }
            return externalText to activeProvider.shortLabel
        }
    }

    suspend fun testConnection(config: AiProviderConfig): Result<String> = withContext(Dispatchers.IO) {
        val provider = config.activeProvider
        try {
            val pingPrompt = "Reply with JSON: {\"reply\":\"Connected!\",\"actions\":[]}"
            val response = if (provider == AiProviderType.FIREBASE_GEMINI) {
                collectStreamedText(fastFallbackModel, pingPrompt, 20_000L)
            } else {
                withTimeout(25_000L) {
                    ExternalAiHttpClient.requestCompletion(
                        provider = provider,
                        config = config,
                        systemInstruction = "Respond with valid JSON {\"reply\":\"Connected\",\"actions\":[]}.",
                        userPrompt = pingPrompt,
                        jsonMode = true,
                        maxTokens = 128
                    )
                }
            }
            if (response.isBlank()) {
                Result.failure(IllegalStateException("Provider returned an empty response."))
            } else {
                Result.success("Connected to ${provider.displayName} (${config.modelFor(provider)})!")
            }
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                Result.failure(Exception("Connection timed out for ${provider.displayName}."))
            } else {
                throw e
            }
        } catch (e: Exception) {
            Log.w(AI_TAG, "Connection test failed for ${provider.displayName}", e)
            Result.failure(Exception(formatUserFacingError(provider, e)))
        }
    }

    fun buildExternalAiBridgePrompt(
        userRequest: String,
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag>,
        alarms: List<AlarmItem>,
        timers: List<TimerItem>,
        preferences: AppPreferences
    ): String {
        val state = buildAppStateContext(schedules, customTags, alarms, timers, preferences)
        return buildString {
            appendLine(customizerSystemPromptText)
            appendLine()
            appendLine("EXAMPLE JSON FOR CUSTOM TAG + SCHEDULES:")
            appendLine("""{"reply":"Added schedules to DSTLPUT.","actions":[{"type":"CREATE_TAG","title":"DSTLPUT","colorName":"Violet","permanent":true},{"type":"ADD_SCHEDULE","title":"Unit 1 Revision","notes":"Chapter 1-2","tagId":"DSTLPUT","timeMinutes":540,"durationMinutes":60,"enabled":true,"permanent":true}]}""")
            appendLine("NOTE: For custom tags, set tagId to the exact tag name (e.g. \"DSTLPUT\") or its id listed in CustomTags below.")
            appendLine()
            appendLine("=== CURRENT CHRONOSYNC APP STATE ===")
            appendLine(state)
            appendLine()
            appendLine("=== MY REQUEST ===")
            appendLine(userRequest.ifBlank { "Customize my ChronoSync schedule, colors, alarms, or timers." })
            appendLine()
            appendLine("IMPORTANT: Output ONLY the JSON object {\"reply\": \"...\", \"actions\": [...]} so I can paste it straight into ChronoSync.")
        }
    }

    fun parseExternalAiResponse(rawInput: String): Result<AiCustomizerResult> {
        return runCatching {
            val trimmed = rawInput.trim()
            require(trimmed.isNotEmpty()) { "Paste a JSON response from your AI first." }
            val root = extractJsonObjectStrict(trimmed)
                ?: throw IllegalArgumentException(
                    "Could not find a valid JSON block in the pasted text. Copy the JSON reply from your AI (starting with { or [) and paste it here."
                )
            parseStructuredResponseFromRoot(root, "External AI")
        }
    }

    private val tagSuggestionSchema: Schema = Schema.obj(
        properties = mapOf(
            "category" to Schema.enumeration(
                values = listOf("COLLEGE", "VACATION", "CALL_LIST", "CUSTOM")
            ),
            "existingCustomTagId" to Schema.string(),
            "suggestedTagLabel" to Schema.string(),
            "suggestedColorName" to Schema.string(),
            "reason" to Schema.string()
        ),
        optionalProperties = listOf("existingCustomTagId", "suggestedColorName")
    )

    private val tagSuggestionSystemText: String = """
        You are a fast schedule auto-tagging classifier for ChronoSync.
        Return ONLY valid JSON: {"category":"COLLEGE|VACATION|CALL_LIST|CUSTOM","existingCustomTagId":"","suggestedTagLabel":"","suggestedColorName":"Magenta","reason":""}.
        Pick the single best tag category:
        - COLLEGE: classes, lectures, labs, exams, homework, study groups, campus.
        - VACATION: flights, hotels, trips, beaches, sightseeing, packing, holidays.
        - CALL_LIST: phone calls, callbacks, client/family calls.
        - CUSTOM: anything else (gym, work, groceries, health, bills).
          If an existing custom tag matches, set existingCustomTagId to its id and suggestedTagLabel to its name.
          Otherwise leave existingCustomTagId empty and suggest a 1-2 word suggestedTagLabel and suggestedColorName (Emerald, Coral, Gold, Violet, Cyan, Magenta).
        Keep reason to 6-12 words.
    """.trimIndent()

    private val tagSuggestionModel by lazy {
        val config = generationConfig {
            responseMimeType = "application/json"
            responseSchema = this@AiCustomizerService.tagSuggestionSchema
            temperature = 0.2f
            maxOutputTokens = 256
        }
        Firebase.ai.generativeModel(
            modelName = FAST_MODEL_NAME,
            generationConfig = config,
            systemInstruction = content { text(tagSuggestionSystemText) }
        )
    }

    suspend fun suggestTagForSchedule(
        title: String,
        notes: String,
        customTags: List<CustomTag>
    ): Result<AiTagSuggestion> = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanNotes = notes.trim()
        if (cleanTitle.isEmpty() && cleanNotes.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Enter a title or notes first"))
        }
        val config = providerStore?.currentConfig() ?: AiProviderConfig()
        try {
            val customTagsSummary = if (customTags.isEmpty()) {
                "None"
            } else {
                customTags.take(20).joinToString("; ") { "id='${it.id}', name='${it.name}'" }
            }
            val prompt = buildString {
                appendLine("Title: $cleanTitle")
                appendLine("Notes: ${cleanNotes.take(200).ifEmpty { "(none)" }}")
                appendLine("Existing Custom Tags: $customTagsSummary")
            }

            val (rawJson, _) = executeWithRouting(
                activeProvider = config.activeProvider,
                config = config,
                systemPrompt = tagSuggestionSystemText,
                userPrompt = prompt,
                firebaseCall = { collectStreamedText(tagSuggestionModel, prompt, TAG_SUGGESTION_TIMEOUT_MS) },
                maxTokens = 256
            )
            if (rawJson.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Empty AI suggestion"))
            }
            val root = extractJsonObject(rawJson)
            val category = root.optString("category", "CUSTOM").uppercase()
            val existingId = root.optString("existingCustomTagId", "").trim()
            val matchedExisting = customTags.firstOrNull {
                it.id.equals(existingId, ignoreCase = true) ||
                    it.name.equals(root.optString("suggestedTagLabel", "").trim(), ignoreCase = true)
            }
            val label = when (category) {
                "COLLEGE" -> "College"
                "VACATION" -> "Vacation"
                "CALL_LIST" -> "Call List"
                else -> matchedExisting?.name ?: root.optString("suggestedTagLabel", "Custom")
                    .trim()
                    .take(30)
                    .ifEmpty { "Custom" }
            }
            val colorName = root.optString("suggestedColorName", "Magenta").trim().ifEmpty { "Magenta" }
            val reason = root.optString("reason", "").trim()

            Result.success(
                AiTagSuggestion(
                    category = category,
                    existingCustomTagId = matchedExisting?.id ?: "",
                    suggestedTagLabel = label,
                    suggestedColorName = colorName,
                    reason = reason
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.w(AI_TAG, "Tag suggestion timed out", e)
            Result.failure(Exception("AI tag suggestion timed out. Please try again."))
        } catch (e: RequestTimeoutException) {
            Log.w(AI_TAG, "Tag suggestion request timed out", e)
            Result.failure(Exception("AI tag suggestion timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AI_TAG, "Tag suggestion failed", e)
            Result.failure(Exception(formatUserFacingError(config.activeProvider, e)))
        }
    }

    private fun tryParseJsonRoot(candidate: String): JSONObject? {
        val text = candidate.trim()
        if (text.isEmpty()) return null
        if (text.startsWith("{")) {
            runCatching { return JSONObject(text) }
        }
        if (text.startsWith("[")) {
            runCatching {
                val arr = JSONArray(text)
                return JSONObject().put("reply", "Applied AI actions.").put("actions", arr)
            }
        }
        return null
    }

    private fun unwrapRootEnvelope(root: JSONObject, depth: Int = 0): JSONObject {
        if (depth >= 3) return root
        if (hasDirectActionKeys(root)) return root
        val wrapperKeys = listOf(
            "response", "result", "data", "output", "payload",
            "chronosync", "plan", "update", "updates", "body", "content"
        )
        for (wk in wrapperKeys) {
            if (!root.has(wk) || root.isNull(wk)) continue
            val nestedObj = root.optJSONObject(wk)
            if (nestedObj != null) {
                return unwrapRootEnvelope(nestedObj, depth + 1)
            }
            val nestedArr = root.optJSONArray(wk)
            if (nestedArr != null) {
                return JSONObject()
                    .put("reply", root.optString("reply", "Applied AI actions."))
                    .put("actions", nestedArr)
            }
            val nestedStr = root.optString(wk, "").trim()
            if (nestedStr.startsWith("{") || nestedStr.startsWith("[")) {
                val parsedNested = tryParseJsonRoot(AiJsonSanitizer.sanitizeJsonPayload(nestedStr))
                if (parsedNested != null) {
                    return unwrapRootEnvelope(parsedNested, depth + 1)
                }
            }
        }
        return root
    }

    private fun hasDirectActionKeys(obj: JSONObject): Boolean {
        return obj.has("actions") ||
            obj.has("changes") ||
            obj.has("commands") ||
            obj.has("operations") ||
            obj.has("steps") ||
            obj.has("mutations") ||
            obj.has("schedules") ||
            obj.has("schedule") ||
            obj.has("items") ||
            obj.has("events") ||
            obj.has("tasks") ||
            obj.has("timetable") ||
            obj.has("classes") ||
            obj.has("tags") ||
            obj.has("customTags") ||
            obj.has("custom_tags") ||
            obj.has("alarms") ||
            obj.has("timers") ||
            obj.has("schedulesByTag") ||
            obj.has("type") ||
            obj.has("action") ||
            obj.has("op") ||
            obj.has("operation") ||
            obj.has("command")
    }

    private fun extractJsonObjectStrict(raw: String): JSONObject? {
        val normalized = AiJsonSanitizer.normalizeClipboardText(raw)
        if (normalized.isEmpty()) return null

        // Fast path 1: raw clipboard text is already clean JSON or mildly sanitized JSON
        if (normalized.startsWith("{") || normalized.startsWith("[")) {
            tryParseJsonRoot(normalized)?.let { root ->
                val unwrapped = unwrapRootEnvelope(root)
                if (runCatching { parseStructuredResponseFromRoot(unwrapped, "External AI").actions.isNotEmpty() }.getOrDefault(false)) {
                    return unwrapped
                }
            }
            val directSanitized = AiJsonSanitizer.sanitizeJsonPayload(normalized)
            if (directSanitized != normalized && (directSanitized.startsWith("{") || directSanitized.startsWith("["))) {
                tryParseJsonRoot(directSanitized)?.let { root ->
                    val unwrapped = unwrapRootEnvelope(root)
                    if (runCatching { parseStructuredResponseFromRoot(unwrapped, "External AI").actions.isNotEmpty() }.getOrDefault(false)) {
                        return unwrapped
                    }
                }
            }
        }

        // Fast path 2: first valid fenced markdown block (```json ... ```) using linear indexOf
        if (normalized.contains("```")) {
            for (block in AiJsonSanitizer.extractFencedBlocksFast(normalized)) {
                val sanitized = AiJsonSanitizer.sanitizeJsonPayload(block)
                val parsed = tryParseJsonRoot(sanitized)?.let { unwrapRootEnvelope(it) } ?: continue
                if (runCatching { parseStructuredResponseFromRoot(parsed, "External AI").actions.isNotEmpty() }.getOrDefault(false)) {
                    return parsed
                }
            }
        }

        // Recovery path: full candidate extraction for messy/truncated/multi-object pastes
        val candidates = AiJsonSanitizer.extractCandidates(normalized)
        if (candidates.isEmpty()) return null

        val parsedRoots = candidates.mapNotNull { candidate ->
            tryParseJsonRoot(candidate)?.let { unwrapRootEnvelope(it) }
        }
        if (parsedRoots.isEmpty()) return null

        // Prefer the candidate that actually yields the most executable actions
        var bestRoot: JSONObject? = null
        var bestActionCount = -1
        for (root in parsedRoots) {
            val count = runCatching {
                parseStructuredResponseFromRoot(root, "External AI").actions.size
            }.getOrDefault(0)
            if (count > bestActionCount) {
                bestActionCount = count
                bestRoot = root
            }
        }
        if (bestRoot != null && bestActionCount > 0) return bestRoot

        parsedRoots.firstOrNull { hasDirectActionKeys(it) }?.let { return it }
        return parsedRoots.first()
    }

    private fun extractJsonObject(raw: String): JSONObject {
        extractJsonObjectStrict(raw)?.let { return it }
        // Graceful fallback for live chat: treat plain-text reply from third-party model as conversational reply
        return JSONObject().put("reply", raw.trim()).put("actions", JSONArray())
    }

    internal fun parseStructuredResponse(rawJson: String, providerLabel: String): AiCustomizerResult {
        val root = extractJsonObject(rawJson)
        return parseStructuredResponseFromRoot(root, providerLabel)
    }

    private fun parseStructuredResponseFromRoot(rawRoot: JSONObject, providerLabel: String): AiCustomizerResult {
        val root = unwrapRootEnvelope(rawRoot)
        val reply = root.optString("reply").ifBlank {
            root.optString("message").ifBlank {
                root.optString("summary", "Done! Your request has been processed.")
            }
        }
        val parsedActions = mutableListOf<AiActionInstruction>()

        val actionListKeys = listOf("actions", "changes", "commands", "operations", "steps", "mutations")
        var hasActionContainer = false
        for (key in actionListKeys) {
            val arr = root.optJSONArray(key)
            if (arr != null) {
                hasActionContainer = true
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    parseActionObject(obj, parsedActions)
                }
                break
            }
            val singleActionObj = root.optJSONObject(key)
            if (singleActionObj != null) {
                hasActionContainer = true
                parseActionObject(singleActionObj, parsedActions)
                break
            }
        }

        // Support single action object pasted directly (e.g. {"type":"ADD_SCHEDULE",...} or {"action":"CREATE_TAG",...})
        val hasSingleActionType = listOf("type", "action", "op", "operation", "command").any {
            root.optString(it, "").isNotBlank()
        }
        if (!hasActionContainer && hasSingleActionType) {
            parseActionObject(root, parsedActions)
        }

        // Top-level "tags" / "customTags" array or single object shorthand (also handles nested schedules inside a tag)
        val tagKeys = listOf("tags", "customTags", "custom_tags")
        for (tk in tagKeys) {
            val tagsArr = root.optJSONArray(tk)
            if (tagsArr != null) {
                for (i in 0 until tagsArr.length()) {
                    val tagObj = tagsArr.optJSONObject(i)
                    if (tagObj != null) {
                        parseTagShorthandObject(tagObj, parsedActions)
                    } else {
                        val tagNameStr = tagsArr.optString(i, "").trim()
                        if (tagNameStr.isNotEmpty()) {
                            parsedActions.add(AiActionInstruction(type = "CREATE_TAG", title = tagNameStr))
                        }
                    }
                }
            } else {
                root.optJSONObject(tk)?.let { parseTagShorthandObject(it, parsedActions) }
            }
        }

        // Top-level "schedules" / "schedule" / "items" / "events" / "tasks" / "timetable" / "classes" shorthand
        val defaultTag = extractTagNameOrId(root)
        val scheduleKeys = listOf("schedules", "schedule", "items", "events", "tasks", "timetable", "classes")
        for (sk in scheduleKeys) {
            val arr = root.optJSONArray(sk)
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val schedObj = arr.optJSONObject(i) ?: continue
                    parseScheduleShorthandObject(schedObj, defaultTag, parsedActions)
                }
            } else {
                val singleSched = root.optJSONObject(sk)
                if (singleSched != null && !hasSingleActionType) {
                    parseScheduleShorthandObject(singleSched, defaultTag, parsedActions)
                }
            }
        }

        // Top-level "alarms" / "alarm" shorthand
        listOf("alarms", "alarm").forEach { ak ->
            val arr = root.optJSONArray(ak)
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val merged = JSONObject(obj.toString()).apply { if (!has("type")) put("type", "ADD_ALARM") }
                    parseActionObject(merged, parsedActions)
                }
            } else {
                root.optJSONObject(ak)?.let { obj ->
                    val merged = JSONObject(obj.toString()).apply { if (!has("type")) put("type", "ADD_ALARM") }
                    parseActionObject(merged, parsedActions)
                }
            }
        }

        // Top-level "timers" / "timer" shorthand
        listOf("timers", "timer").forEach { tk ->
            val arr = root.optJSONArray(tk)
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val merged = JSONObject(obj.toString()).apply { if (!has("type")) put("type", "ADD_TIMER") }
                    parseActionObject(merged, parsedActions)
                }
            } else {
                root.optJSONObject(tk)?.let { obj ->
                    val merged = JSONObject(obj.toString()).apply { if (!has("type")) put("type", "ADD_TIMER") }
                    parseActionObject(merged, parsedActions)
                }
            }
        }

        // Map-of-tag-to-schedules shorthand: {"schedulesByTag":{"DSTLPUT":[...]}} or {"DSTLPUT":[{...}]}
        val byTagObj = root.optJSONObject("schedulesByTag") ?: root.optJSONObject("schedules_by_tag")
        if (byTagObj != null) {
            parseTagGroupedScheduleMap(byTagObj, parsedActions)
        } else if (parsedActions.isEmpty()) {
            parseTagGroupedScheduleMap(root, parsedActions)
        }

        // Last-resort single schedule object without explicit type (e.g. {"title":"Math","tag":"DSTLPUT","time":"9:00 AM"})
        if (parsedActions.isEmpty() && firstNonBlankString(root, "title", "name", "subject", "event", "task").isNotBlank()) {
            val merged = JSONObject(root.toString()).apply { put("type", "ADD_SCHEDULE") }
            parseActionObject(merged, parsedActions)
        }

        return AiCustomizerResult(reply = reply, actions = parsedActions, providerUsed = providerLabel)
    }

    private fun parseTagShorthandObject(tagObj: JSONObject, out: MutableList<AiActionInstruction>) {
        val merged = JSONObject(tagObj.toString()).apply {
            if (!has("type")) put("type", "CREATE_TAG")
        }
        parseActionObject(merged, out)
        val tagLabel = firstNonBlankString(tagObj, "name", "title", "tagName", "tag_name", "id", "tagId")
        val nestedScheds = tagObj.optJSONArray("schedules")
            ?: tagObj.optJSONArray("items")
            ?: tagObj.optJSONArray("events")
            ?: tagObj.optJSONArray("tasks")
        if (nestedScheds != null) {
            for (j in 0 until nestedScheds.length()) {
                val schedObj = nestedScheds.optJSONObject(j) ?: continue
                parseScheduleShorthandObject(schedObj, tagLabel, out)
            }
        }
    }

    private fun parseScheduleShorthandObject(
        schedObj: JSONObject,
        defaultTag: String,
        out: MutableList<AiActionInstruction>
    ) {
        val merged = JSONObject(schedObj.toString()).apply {
            if (!has("type")) put("type", "ADD_SCHEDULE")
            if (defaultTag.isNotBlank() && extractTagNameOrId(this).isBlank()) {
                put("tagId", defaultTag)
            }
        }
        parseActionObject(merged, out)
    }

    private fun parseTagGroupedScheduleMap(mapObj: JSONObject, out: MutableList<AiActionInstruction>) {
        val reserved = setOf(
            "reply", "message", "summary", "actions", "changes", "commands", "operations",
            "steps", "mutations", "tags", "customTags", "custom_tags", "schedules",
            "schedule", "items", "events", "tasks", "alarms", "timers", "settings"
        )
        val keys = mapObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key.lowercase() in reserved) continue
            val arr = mapObj.optJSONArray(key) ?: continue
            var foundScheduleObj = false
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                if (firstNonBlankString(item, "title", "name", "subject", "event", "task", "label").isNotBlank()) {
                    if (!foundScheduleObj) {
                        foundScheduleObj = true
                        out.add(AiActionInstruction(type = "CREATE_TAG", title = key.trim()))
                    }
                    parseScheduleShorthandObject(item, key.trim(), out)
                }
            }
        }
    }

    private fun extractTagNameOrId(obj: JSONObject): String {
        val direct = firstNonBlankString(
            obj,
            "tagId", "tag_id", "tagName", "tag_name", "tag",
            "category", "section", "list", "customTag", "custom_tag", "scheduleTag"
        )
        if (direct.isNotBlank()) return direct
        for (nestedKey in listOf("tag", "customTag", "custom_tag", "category")) {
            val nested = obj.optJSONObject(nestedKey) ?: continue
            val extracted = firstNonBlankString(nested, "id", "tagId", "name", "title", "label")
            if (extracted.isNotBlank()) return extracted
        }
        return ""
    }

    private fun parseActionObject(rawObj: JSONObject, out: MutableList<AiActionInstruction>) {
        // Extract tagId from nested tag objects BEFORE flattening so nested {"tag":{"name":"DSTLPUT"}} isn't lost
        val preExtractedTag = extractTagNameOrId(rawObj)

        // Merge nested wrapper objects (payload / data / params / schedule / item / alarm / timer / settings)
        val obj = JSONObject(rawObj.toString())
        val wrapperKeys = listOf("payload", "data", "params", "schedule", "item", "alarm", "timer", "settings")
        for (wk in wrapperKeys) {
            val nested = rawObj.optJSONObject(wk) ?: continue
            val keys = nested.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (!obj.has(k) || obj.isNull(k)) {
                    obj.put(k, nested.get(k))
                }
            }
        }
        // Only flatten nested "tag" object for CREATE_TAG / DELETE_TAG actions
        val rawTypeProbe = firstNonBlankString(obj, "type", "action", "op", "operation", "command").uppercase()
        if (rawTypeProbe.contains("TAG")) {
            rawObj.optJSONObject("tag")?.let { nestedTag ->
                val keys = nestedTag.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (!obj.has(k) || obj.isNull(k)) {
                        obj.put(k, nestedTag.get(k))
                    }
                }
            }
        }

        val rawType = firstNonBlankString(obj, "type", "action", "op", "operation", "command")
            .uppercase()
            .replace('-', '_')
            .replace(' ', '_')

        // Unpack bulk schedule arrays inside a single action (e.g. {"type":"ADD_SCHEDULES","items":[...]})
        val nestedList = obj.optJSONArray("schedules")
            ?: obj.optJSONArray("items")
            ?: obj.optJSONArray("events")
            ?: obj.optJSONArray("tasks")
        if (nestedList != null && (rawType.contains("SCHEDULE") || rawType.contains("TASK") || rawType.contains("EVENT") || rawType.isBlank())) {
            val parentTag = preExtractedTag.ifBlank { extractTagNameOrId(obj) }
            for (i in 0 until nestedList.length()) {
                val child = nestedList.optJSONObject(i) ?: continue
                val mergedChild = JSONObject(child.toString()).apply {
                    if (!has("type")) put("type", "ADD_SCHEDULE")
                    if (parentTag.isNotBlank() && extractTagNameOrId(this).isBlank()) {
                        put("tagId", parentTag)
                    }
                }
                parseActionObject(mergedChild, out)
            }
            return
        }

        val canonicalType = normalizeActionType(rawType, obj)
        if (canonicalType.isBlank()) return

        val title = when (canonicalType) {
            "CREATE_TAG" -> firstNonBlankString(obj, "title", "name", "tagName", "tag_name", "label", "tag")
            else -> firstNonBlankString(obj, "title", "name", "label", "subject", "event", "task", "scheduleTitle", "schedule_title")
        }
        val matchTitle = firstNonBlankString(obj, "matchTitle", "match_title", "oldTitle", "old_title", "targetTitle", "target", "find")
        val notes = firstNonBlankString(obj, "notes", "description", "details", "desc", "note", "subtitle")
        val tagId = preExtractedTag.ifBlank { extractTagNameOrId(obj) }

        val parsedTime = parseTimeMinutesFlexible(obj)
        var parsedDurationMin = parseDurationMinutesFlexible(obj)
        if (parsedDurationMin !in 1L..1440L) {
            // If AI gave a time range like "09:30 - 10:30" or startTime + endTime, infer duration
            val endMin = parseTimeStringToMinutes(firstNonBlankString(obj, "endTime", "end_time", "to"))
            val rangeDur = parseRangeDurationMinutes(firstNonBlankString(obj, "time", "startTime", "start_time", "timeRange", "slot"))
            parsedDurationMin = when {
                rangeDur in 1L..1440L -> rangeDur
                parsedTime in 0L..1439L && endMin in 0L..1439L && endMin > parsedTime -> (endMin - parsedTime).coerceIn(1L, 1440L)
                else -> -1L
            }
        }

        val durationSeconds = parseLongFlexible(obj, "durationSeconds", "duration_seconds", "seconds")
        val permanentVal = parseBooleanFlexible(obj, "permanent", "isPermanent", "is_permanent")
            ?: parseBooleanFlexible(obj, "temporary", "isTemporary", "is_temporary")?.let { !it }

        var durationHours = parseLongFlexible(obj, "durationHours", "duration_hours", "tempDurationHours", "temp_duration_hours", "hours")
        if (durationHours <= 0L) {
            val days = parseLongFlexible(obj, "durationDays", "duration_days", "days")
            if (days > 0L) durationHours = (days * 24L).coerceAtMost(87600L)
        }

        val darkThemeVal = parseBooleanFlexible(obj, "darkTheme", "dark_theme", "darkMode", "dark_mode")
            ?: firstNonBlankString(obj, "theme", "mode").lowercase().let { mode ->
                when (mode) {
                    "dark" -> true
                    "light" -> false
                    else -> null
                }
            }
            ?: when (rawType) {
                "ENABLE_DARK_MODE" -> true
                "DISABLE_DARK_MODE" -> false
                else -> null
            }

        val effectiveMatchTitle = if (matchTitle.isBlank() && rawType in setOf("DELETE_ALL_ALARMS", "CLEAR_ALARMS")) {
            "ALL"
        } else {
            matchTitle
        }

        out.add(
            AiActionInstruction(
                type = canonicalType,
                title = title,
                matchTitle = effectiveMatchTitle,
                notes = notes,
                tagId = tagId,
                timeMinutes = parsedTime,
                durationMinutes = parsedDurationMin,
                durationSeconds = durationSeconds,
                enabled = parseBooleanFlexible(obj, "enabled", "isEnabled", "active"),
                completedToday = parseBooleanFlexible(obj, "completedToday", "completed_today", "completed", "done"),
                repeatDaily = parseBooleanFlexible(obj, "repeatDaily", "repeat_daily", "repeat"),
                sectionKey = firstNonBlankString(obj, "sectionKey", "section_key", "section", "targetSection"),
                colorName = firstNonBlankString(obj, "colorName", "color_name", "color"),
                permanent = permanentVal,
                durationHours = durationHours,
                autoAlarmEnabled = parseBooleanFlexible(obj, "autoAlarmEnabled", "auto_alarm_enabled"),
                autoAlarmLeadMinutes = parseLongFlexible(obj, "autoAlarmLeadMinutes", "auto_alarm_lead_minutes"),
                autoTimerEnabled = parseBooleanFlexible(obj, "autoTimerEnabled", "auto_timer_enabled"),
                earlyAlertEnabled = parseBooleanFlexible(obj, "earlyAlertEnabled", "early_alert_enabled"),
                darkTheme = darkThemeVal,
                groupName = firstNonBlankString(obj, "groupName", "group_name", "group"),
                repeatDays = parseRepeatDaysFlexible(obj)
            )
        )
    }

    private fun parseRepeatDaysFlexible(obj: JSONObject): List<Int>? {
        val keys = arrayOf("repeatDays", "repeat_days", "daysOfWeek", "days_of_week", "weekdays")
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val arr = obj.optJSONArray(k)
            if (arr != null) {
                val parsed = mutableListOf<Int>()
                for (i in 0 until arr.length()) {
                    val elem = arr.opt(i)
                    when (elem) {
                        is Number -> if (elem.toInt() in 1..7) parsed.add(elem.toInt())
                        is String -> parsed.addAll(parseRepeatDaysText(elem))
                    }
                }
                return normalizeRepeatDays(parsed)
            }
            val str = obj.optString(k, "").trim()
            if (str.isNotEmpty()) {
                return parseRepeatDaysText(str)
            }
        }
        return null
    }

    private fun normalizeActionType(rawType: String, obj: JSONObject): String {
        return when (rawType) {
            "ADD_SCHEDULE", "CREATE_SCHEDULE", "ADD_SCHEDULE_ITEM", "CREATE_SCHEDULE_ITEM",
            "NEW_SCHEDULE", "ADD_EVENT", "CREATE_EVENT", "ADD_TASK", "CREATE_TASK",
            "ADD_ITEM", "CREATE_ITEM", "SCHEDULE_ADD", "SCHEDULE_ITEM", "INSERT_SCHEDULE" -> "ADD_SCHEDULE"

            "UPDATE_SCHEDULE", "EDIT_SCHEDULE", "MODIFY_SCHEDULE", "CHANGE_SCHEDULE",
            "UPDATE_SCHEDULE_ITEM", "EDIT_SCHEDULE_ITEM", "UPDATE_ITEM", "EDIT_ITEM",
            "UPDATE_TASK", "EDIT_TASK", "RESCHEDULE" -> "UPDATE_SCHEDULE"

            "DELETE_SCHEDULE", "REMOVE_SCHEDULE", "DELETE_SCHEDULE_ITEM", "REMOVE_SCHEDULE_ITEM",
            "DELETE_ITEM", "REMOVE_ITEM", "DELETE_TASK", "REMOVE_TASK" -> "DELETE_SCHEDULE"

            "DELETE_ALL_SCHEDULES_IN_TAG", "CLEAR_SCHEDULES", "CLEAR_TAG_SCHEDULES",
            "DELETE_ALL_SCHEDULES", "CLEAR_ALL_SCHEDULES", "CLEAR_SCHEDULE", "CLEAR_TAG",
            "REMOVE_ALL_SCHEDULES", "WIPE_TAG" -> "DELETE_ALL_SCHEDULES_IN_TAG"

            "SET_SECTION_COLOR", "SET_COLOR", "CHANGE_COLOR", "UPDATE_COLOR", "UPDATE_SECTION_COLOR" -> "SET_SECTION_COLOR"

            "SET_THEME", "CHANGE_THEME", "UPDATE_THEME", "TOGGLE_THEME",
            "SET_DARK_MODE", "SET_DARK_THEME", "ENABLE_DARK_MODE", "DISABLE_DARK_MODE" -> "SET_THEME"

            "ADD_ALARM", "CREATE_ALARM", "SET_ALARM", "NEW_ALARM" -> "ADD_ALARM"
            "UPDATE_ALARM", "EDIT_ALARM", "MODIFY_ALARM", "TOGGLE_ALARM" -> "UPDATE_ALARM"
            "DELETE_ALARM", "REMOVE_ALARM", "CLEAR_ALARMS", "DELETE_ALL_ALARMS" -> "DELETE_ALARM"

            "ADD_TIMER", "CREATE_TIMER", "SET_TIMER", "NEW_TIMER" -> "ADD_TIMER"
            "DELETE_TIMER", "REMOVE_TIMER" -> "DELETE_TIMER"

            "CREATE_TAG", "ADD_TAG", "NEW_TAG", "CREATE_CUSTOM_TAG", "ADD_CUSTOM_TAG",
            "NEW_CUSTOM_TAG", "CREATE_CATEGORY", "ADD_CATEGORY", "SET_TAG" -> "CREATE_TAG"
            "DELETE_TAG", "REMOVE_TAG", "DELETE_CUSTOM_TAG", "REMOVE_CUSTOM_TAG" -> "DELETE_TAG"

            "UPDATE_AUTO_SETTINGS", "UPDATE_SETTINGS", "SET_SETTINGS", "UPDATE_PREFERENCES", "SET_PREFERENCES" -> "UPDATE_AUTO_SETTINGS"
            "SYNC_ALARMS_FROM_SCHEDULES", "SYNC_ALARMS", "AUTO_SET_ALARMS" -> "SYNC_ALARMS_FROM_SCHEDULES"
            "SYNC_TIMERS_FROM_SCHEDULES", "SYNC_TIMERS", "AUTO_SET_TIMERS" -> "SYNC_TIMERS_FROM_SCHEDULES"

            else -> {
                // Infer ADD_SCHEDULE if object looks like a schedule item without an explicit type
                if (rawType.isBlank() && firstNonBlankString(obj, "title", "name", "subject", "event", "task").isNotBlank()) {
                    "ADD_SCHEDULE"
                } else {
                    rawType
                }
            }
        }
    }

    private fun firstNonBlankString(obj: JSONObject, vararg keys: String): String {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                val raw = obj.opt(k)
                if (raw is String && raw.trim().isNotEmpty()) return raw.trim()
                if (raw is Number) return raw.toString()
            }
        }
        return ""
    }

    private fun parseBooleanFlexible(obj: JSONObject, vararg keys: String): Boolean? {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                when (val v = obj.opt(k)) {
                    is Boolean -> return v
                    is String -> {
                        val s = v.trim().lowercase()
                        if (s == "true" || s == "yes" || s == "on" || s == "1") return true
                        if (s == "false" || s == "no" || s == "off" || s == "0") return false
                    }
                    is Number -> return v.toInt() != 0
                }
            }
        }
        return null
    }

    private fun parseLongFlexible(obj: JSONObject, vararg keys: String): Long {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                when (val v = obj.opt(k)) {
                    is Number -> return v.toLong()
                    is String -> {
                        val trimmed = v.trim()
                        trimmed.toLongOrNull()?.let { return it }
                        trimmed.toDoubleOrNull()?.let { return it.toLong() }
                    }
                }
            }
        }
        return -1L
    }

    private fun parseTimeMinutesFlexible(obj: JSONObject): Long {
        val numericKeys = arrayOf("timeMinutes", "time_minutes", "startMinutes", "start_minutes", "minutesFromMidnight")
        for (k in numericKeys) {
            if (obj.has(k) && !obj.isNull(k)) {
                when (val v = obj.opt(k)) {
                    is Number -> {
                        val m = v.toLong()
                        if (m in 0L..1439L) return m
                    }
                    is String -> {
                        val parsed = parseTimeStringToMinutes(v)
                        if (parsed in 0L..1439L) return parsed
                    }
                }
            }
        }
        val stringKeys = arrayOf("time", "startTime", "start_time", "start", "from", "begin", "at", "timeRange", "slot")
        for (k in stringKeys) {
            if (obj.has(k) && !obj.isNull(k)) {
                val raw = obj.opt(k)
                if (raw is Number && raw.toLong() in 0L..1439L) return raw.toLong()
                if (raw is String) {
                    val startPart = raw.split(Regex("""\s*(?:-|–|—|\bto\b)\s*""", RegexOption.IGNORE_CASE))
                        .firstOrNull().orEmpty()
                    val parsed = parseTimeStringToMinutes(startPart)
                    if (parsed in 0L..1439L) return parsed
                }
            }
        }
        return -1L
    }

    internal fun parseTimeStringToMinutes(raw: String): Long {
        val cleaned = raw.trim().lowercase()
        if (cleaned.isEmpty()) return -1L
        cleaned.toLongOrNull()?.let { num ->
            return if (num in 0L..1439L) num else -1L
        }
        if (cleaned.startsWith("24:00")) return 1439L
        val regex = Regex("""(\d{1,2})(?::(\d{2}))?(?::\d{2})?\s*(a\.?m\.?|p\.?m\.?)?""")
        val match = regex.find(cleaned) ?: return -1L
        var hour = match.groupValues[1].toIntOrNull() ?: return -1L
        val minute = match.groupValues[2].toIntOrNull() ?: 0
        val meridiem = match.groupValues[3].replace(".", "")
        if (minute !in 0..59) return -1L
        if (meridiem.isNotEmpty()) {
            if (hour !in 1..12) return -1L
            if (meridiem == "pm" && hour != 12) hour += 12
            if (meridiem == "am" && hour == 12) hour = 0
        } else {
            if (hour !in 0..23) return -1L
        }
        return (hour * 60 + minute).toLong()
    }

    private fun parseRangeDurationMinutes(raw: String): Long {
        if (raw.isBlank()) return -1L
        val parts = raw.split(Regex("""\s*(?:-|–|—|\bto\b)\s*""", RegexOption.IGNORE_CASE))
        if (parts.size < 2) return -1L
        val start = parseTimeStringToMinutes(parts[0])
        val end = parseTimeStringToMinutes(parts[1])
        if (start in 0L..1439L && end in 0L..1439L && end > start) {
            return (end - start).coerceIn(1L, 1440L)
        }
        return -1L
    }

    private fun parseDurationMinutesFlexible(obj: JSONObject): Long {
        val keys = arrayOf("durationMinutes", "duration_minutes", "duration", "lengthMinutes", "length", "minutes")
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                when (val v = obj.opt(k)) {
                    is Number -> {
                        val m = v.toLong()
                        if (m in 1L..1440L) return m
                    }
                    is String -> {
                        val s = v.trim().lowercase()
                        s.toLongOrNull()?.let { if (it in 1L..1440L) return it }
                        var total = 0L
                        Regex("""(\d+(?:\.\d+)?)\s*h""").find(s)?.groupValues?.get(1)?.toDoubleOrNull()?.let {
                            total += (it * 60).toLong()
                        }
                        Regex("""(\d+)\s*m""").find(s)?.groupValues?.get(1)?.toLongOrNull()?.let {
                            total += it
                        }
                        if (total in 1L..1440L) return total
                    }
                }
            }
        }
        return -1L
    }

    private fun formatUserFacingError(provider: AiProviderType, error: Exception): String {
        val raw = error.localizedMessage ?: error.message ?: "AI request failed."
        if (provider == AiProviderType.FIREBASE_GEMINI) {
            val isAppCheckOrAuth = raw.contains("403", ignoreCase = true) ||
                raw.contains("app check", ignoreCase = true) ||
                raw.contains("appcheck", ignoreCase = true) ||
                raw.contains("api key", ignoreCase = true) ||
                raw.contains("attestation", ignoreCase = true) ||
                raw.contains("permission", ignoreCase = true) ||
                raw.contains("firebaseapp", ignoreCase = true)
            if (isAppCheckOrAuth) {
                return "Built-in Gemini Cloud was blocked on this device ($raw). Tap 'Connect AI' to enter a Gemini API key or connect OpenAI, Groq, Claude, OpenRouter, or any custom AI."
            }
        }
        return raw
    }

    private fun buildAppStateContext(
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag>,
        alarms: List<AlarmItem>,
        timers: List<TimerItem>,
        prefs: AppPreferences
    ): String {
        return buildString {
            appendLine("Theme: darkTheme=${prefs.darkTheme}, earlyAlert=${prefs.earlyAlertEnabled}")
            appendLine("Colors: College=${prefs.collegeColorName}, Vacation=${prefs.vacationColorName}, AddItem=${prefs.addItemColorName}, Alarms=${prefs.alarmsColorName}, Timers=${prefs.timersColorName}, AI=${prefs.aiColorName}, Tags=${prefs.tagsColorName}, Settings=${prefs.settingsColorName}")
            appendLine("Auto: alarm=${prefs.autoAlarmEnabled}(${prefs.autoAlarmLeadMinutes}m), timer=${prefs.autoTimerEnabled}")
            appendLine("CustomTags: ${if (customTags.isEmpty()) "none" else customTags.take(20).joinToString { "${it.name}(id=${it.id})" }}")
            appendLine("Schedules(${schedules.size}):")
            schedules.take(25).forEach { s ->
                val notePart = if (s.notes.isNotBlank()) " '${s.notes.take(80)}'" else ""
                val tempPart = if (!s.permanent) " [Temp:${s.remainingLabel()}]" else ""
                val dayPart = if (s.repeatDays.isNotEmpty()) " (${s.repeatDaysLabel()})" else ""
                appendLine("  - [${s.tagId}] ${s.title} ${formatTime12h(s.timeMinutes)}(${s.timeMinutes}m) ${s.durationMinutes}m$dayPart${tempPart}${notePart}")
            }
            if (alarms.isNotEmpty()) {
                appendLine("Alarms(${alarms.size}): ${alarms.take(15).joinToString { "${it.label}@${formatTime12h(it.timeMinutes)}(on=${it.enabled})" }}")
            }
            if (timers.isNotEmpty()) {
                appendLine("Timers(${timers.size}): ${timers.take(15).joinToString { "${it.label}(${it.durationSeconds}s)" }}")
            }
        }
    }
}
