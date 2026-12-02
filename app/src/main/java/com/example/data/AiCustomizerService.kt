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
    val groupName: String = ""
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
                        "groupName" to Schema.string()
                    ),
                    optionalProperties = listOf(
                        "title", "matchTitle", "notes", "tagId", "timeMinutes",
                        "durationMinutes", "durationSeconds", "enabled", "completedToday",
                        "repeatDaily", "sectionKey", "colorName", "permanent", "durationHours",
                        "autoAlarmEnabled", "autoAlarmLeadMinutes", "autoTimerEnabled",
                        "earlyAlertEnabled", "darkTheme", "groupName"
                    )
                )
            )
        )
    )

    private val customizerSystemPromptText: String = """
        You are ChronoSync AI, a full-control in-app customizer for an Android schedule, alarm, multi-timer, and theme app.
        Return ONLY valid JSON with exact structure: {"reply": "string", "actions": [ ... ]}.
        Action types you can execute directly inside the app:
        1. ADD_SCHEDULE: title, notes, tagId ('college', 'vacation', 'call_list', or custom tag id/name), timeMinutes (0..1439, e.g. 540=9:00 AM, 810=1:30 PM), durationMinutes (1..1440), enabled, permanent (true/false), durationHours (1..87600 if temporary).
        2. UPDATE_SCHEDULE: matchTitle (existing schedule title substring), plus any fields to change (title, notes, tagId, timeMinutes, durationMinutes, enabled, completedToday, permanent, durationHours).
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
            parseStructuredResponse(trimmed, "External AI")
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

    private fun extractJsonObject(raw: String): JSONObject {
        val trimmed = raw.trim()
        try {
            return JSONObject(trimmed)
        } catch (_: Exception) {
            // Handle models that wrap JSON inside markdown fences or preamble text
            val cleaned = trimmed
                .removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            try {
                return JSONObject(cleaned)
            } catch (_: Exception) {
                val start = cleaned.indexOf('{')
                val end = cleaned.lastIndexOf('}')
                if (start >= 0 && end > start) {
                    return JSONObject(cleaned.substring(start, end + 1))
                }
                // Graceful fallback: treat plain-text reply from third-party model as conversational reply
                return JSONObject().put("reply", trimmed).put("actions", JSONArray())
            }
        }
    }

    private fun parseStructuredResponse(rawJson: String, providerLabel: String): AiCustomizerResult {
        val root = extractJsonObject(rawJson)
        val reply = root.optString("reply", "Done! Your request has been processed.")
        val actionsArr = root.optJSONArray("actions") ?: JSONArray()
        val parsedActions = mutableListOf<AiActionInstruction>()
        for (i in 0 until actionsArr.length()) {
            val obj = actionsArr.optJSONObject(i) ?: continue
            val type = obj.optString("type", "").trim().uppercase()
            if (type.isBlank()) continue
            parsedActions.add(
                AiActionInstruction(
                    type = type,
                    title = obj.optString("title", ""),
                    matchTitle = obj.optString("matchTitle", ""),
                    notes = obj.optString("notes", ""),
                    tagId = obj.optString("tagId", ""),
                    timeMinutes = if (obj.has("timeMinutes") && !obj.isNull("timeMinutes")) obj.optLong("timeMinutes", -1L) else -1L,
                    durationMinutes = if (obj.has("durationMinutes") && !obj.isNull("durationMinutes")) obj.optLong("durationMinutes", -1L) else -1L,
                    durationSeconds = if (obj.has("durationSeconds") && !obj.isNull("durationSeconds")) obj.optLong("durationSeconds", -1L) else -1L,
                    enabled = if (obj.has("enabled") && !obj.isNull("enabled")) obj.optBoolean("enabled") else null,
                    completedToday = if (obj.has("completedToday") && !obj.isNull("completedToday")) obj.optBoolean("completedToday") else null,
                    repeatDaily = if (obj.has("repeatDaily") && !obj.isNull("repeatDaily")) obj.optBoolean("repeatDaily") else null,
                    sectionKey = obj.optString("sectionKey", ""),
                    colorName = obj.optString("colorName", ""),
                    permanent = if (obj.has("permanent") && !obj.isNull("permanent")) obj.optBoolean("permanent") else null,
                    durationHours = if (obj.has("durationHours") && !obj.isNull("durationHours")) obj.optLong("durationHours", -1L) else -1L,
                    autoAlarmEnabled = if (obj.has("autoAlarmEnabled") && !obj.isNull("autoAlarmEnabled")) obj.optBoolean("autoAlarmEnabled") else null,
                    autoAlarmLeadMinutes = if (obj.has("autoAlarmLeadMinutes") && !obj.isNull("autoAlarmLeadMinutes")) obj.optLong("autoAlarmLeadMinutes", -1L) else -1L,
                    autoTimerEnabled = if (obj.has("autoTimerEnabled") && !obj.isNull("autoTimerEnabled")) obj.optBoolean("autoTimerEnabled") else null,
                    earlyAlertEnabled = if (obj.has("earlyAlertEnabled") && !obj.isNull("earlyAlertEnabled")) obj.optBoolean("earlyAlertEnabled") else null,
                    darkTheme = if (obj.has("darkTheme") && !obj.isNull("darkTheme")) obj.optBoolean("darkTheme") else null,
                    groupName = obj.optString("groupName", "")
                )
            )
        }
        return AiCustomizerResult(reply = reply, actions = parsedActions, providerUsed = providerLabel)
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
                appendLine("  - [${s.tagId}] ${s.title} ${formatTime12h(s.timeMinutes)}(${s.timeMinutes}m) ${s.durationMinutes}m${tempPart}${notePart}")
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
