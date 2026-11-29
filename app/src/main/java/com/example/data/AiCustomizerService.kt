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
    val sectionKey: String = "",
    val colorName: String = "",
    val permanent: Boolean = true,
    val durationHours: Long = 24L,
    val autoAlarmEnabled: Boolean? = null,
    val autoAlarmLeadMinutes: Long = -1L,
    val autoTimerEnabled: Boolean? = null,
    val groupName: String = ""
)

data class AiCustomizerResult(
    val reply: String,
    val actions: List<AiActionInstruction>
)

data class AiTagSuggestion(
    val category: String, // "COLLEGE", "VACATION", "CALL_LIST", or "CUSTOM"
    val existingCustomTagId: String = "",
    val suggestedTagLabel: String,
    val suggestedColorName: String = "Magenta",
    val reason: String = ""
)

class AiCustomizerService {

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
                                "SET_SECTION_COLOR",
                                "ADD_ALARM",
                                "ADD_TIMER",
                                "CREATE_TAG",
                                "UPDATE_AUTO_SETTINGS"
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
                        "groupName" to Schema.string()
                    ),
                    optionalProperties = listOf(
                        "title", "matchTitle", "notes", "tagId", "timeMinutes",
                        "durationMinutes", "durationSeconds", "enabled", "sectionKey",
                        "colorName", "permanent", "durationHours", "autoAlarmEnabled",
                        "autoAlarmLeadMinutes", "autoTimerEnabled", "groupName"
                    )
                )
            )
        )
    )

    private val customizerSystemInstruction by lazy {
        content {
            text(
                """
                You are ChronoSync AI, an in-app customizer for an Android schedule, alarm, multi-timer, and theme app.
                Return a concise reply and structured actions to apply directly to the user's ChronoSync app.
                Rules:
                - timeMinutes: minutes from midnight 0..1439 (540=9:00 AM, 810=1:30 PM, 1200=8:00 PM).
                - durationMinutes: 1..1440 for schedules; durationSeconds: 1..86400 for timers.
                - tagId: 'college', 'vacation', 'call_list', or an existing custom tag id/name.
                - SET_SECTION_COLOR: sectionKey in [COLLEGE, VACATION, ADD_ITEM, ALARMS, TIMERS, AI, TAGS, SETTINGS] + colorName (e.g. Cobalt, Coral, Emerald, Gold).
                - UPDATE_SCHEDULE/DELETE_SCHEDULE: set matchTitle to the existing schedule title substring.
                - CREATE_TAG: set title, colorName, permanent (true/false), durationHours if temporary.
                - UPDATE_AUTO_SETTINGS: set autoAlarmEnabled, autoAlarmLeadMinutes (0..120), autoTimerEnabled.
                - Leave actions empty if the user is just asking a question.
                """.trimIndent()
            )
        }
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

    suspend fun sendCustomizationPrompt(
        userPrompt: String,
        recentHistory: List<AiChatMessage>,
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag>,
        timers: List<TimerItem>,
        preferences: AppPreferences
    ): Result<AiCustomizerResult> = withContext(Dispatchers.IO) {
        try {
            val snapshotSummary = buildAppStateContext(schedules, customTags, timers, preferences)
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

            val rawJson = try {
                collectStreamedText(model, fullPrompt, PRIMARY_TIMEOUT_MS)
            } catch (e: TimeoutCancellationException) {
                Log.w(AI_TAG, "Primary model ($PRIMARY_MODEL_NAME) timed out after ${PRIMARY_TIMEOUT_MS}ms; retrying with $FAST_MODEL_NAME")
                collectStreamedText(fastFallbackModel, fullPrompt, FALLBACK_TIMEOUT_MS)
            } catch (e: RequestTimeoutException) {
                Log.w(AI_TAG, "Primary model ($PRIMARY_MODEL_NAME) request timeout; retrying with $FAST_MODEL_NAME")
                collectStreamedText(fastFallbackModel, fullPrompt, FALLBACK_TIMEOUT_MS)
            }

            if (rawJson.isBlank()) {
                return@withContext Result.failure(IllegalStateException("AI returned an empty response."))
            }

            val parsed = parseStructuredResponse(rawJson)
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(AI_TAG, "AI customization timed out", e)
            Result.failure(Exception("AI request timed out. Please check your connection and tap Retry."))
        } catch (e: RequestTimeoutException) {
            Log.e(AI_TAG, "AI customization request timed out", e)
            Result.failure(Exception("AI request timed out. Please check your connection and tap Retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AI_TAG, "Firebase AI customization failed", e)
            Result.failure(Exception(e.localizedMessage ?: "AI customization failed."))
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
            systemInstruction = content {
                text(
                    """
                    You are a fast schedule auto-tagging classifier for ChronoSync.
                    Pick the single best tag category:
                    - COLLEGE: classes, lectures, labs, exams, homework, study groups, campus.
                    - VACATION: flights, hotels, trips, beaches, sightseeing, packing, holidays.
                    - CALL_LIST: phone calls, callbacks, client/family calls.
                    - CUSTOM: anything else (gym, work, groceries, health, bills).
                      If an existing custom tag matches, set existingCustomTagId to its id and suggestedTagLabel to its name.
                      Otherwise leave existingCustomTagId empty and suggest a 1-2 word suggestedTagLabel and suggestedColorName (Emerald, Coral, Gold, Violet, Cyan, Magenta).
                    Keep reason to 6-12 words.
                    """.trimIndent()
                )
            }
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

            val rawJson = collectStreamedText(tagSuggestionModel, prompt, TAG_SUGGESTION_TIMEOUT_MS)
            if (rawJson.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Empty AI suggestion"))
            }
            val root = JSONObject(rawJson)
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
            Result.failure(Exception(e.localizedMessage ?: "Could not suggest a tag."))
        }
    }

    private fun parseStructuredResponse(rawJson: String): AiCustomizerResult {
        val root = JSONObject(rawJson)
        val reply = root.optString("reply", "Done! Your request has been processed.")
        val actionsArr = root.optJSONArray("actions") ?: JSONArray()
        val parsedActions = mutableListOf<AiActionInstruction>()
        for (i in 0 until actionsArr.length()) {
            val obj = actionsArr.optJSONObject(i) ?: continue
            val type = obj.optString("type", "")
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
                    sectionKey = obj.optString("sectionKey", ""),
                    colorName = obj.optString("colorName", ""),
                    permanent = obj.optBoolean("permanent", true),
                    durationHours = obj.optLong("durationHours", 24L),
                    autoAlarmEnabled = if (obj.has("autoAlarmEnabled") && !obj.isNull("autoAlarmEnabled")) obj.optBoolean("autoAlarmEnabled") else null,
                    autoAlarmLeadMinutes = if (obj.has("autoAlarmLeadMinutes") && !obj.isNull("autoAlarmLeadMinutes")) obj.optLong("autoAlarmLeadMinutes", -1L) else -1L,
                    autoTimerEnabled = if (obj.has("autoTimerEnabled") && !obj.isNull("autoTimerEnabled")) obj.optBoolean("autoTimerEnabled") else null,
                    groupName = obj.optString("groupName", "")
                )
            )
        }
        return AiCustomizerResult(reply = reply, actions = parsedActions)
    }

    private fun buildAppStateContext(
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag>,
        timers: List<TimerItem>,
        prefs: AppPreferences
    ): String {
        return buildString {
            appendLine("Colors: College=${prefs.collegeColorName}, Vacation=${prefs.vacationColorName}, AddItem=${prefs.addItemColorName}, Alarms=${prefs.alarmsColorName}, Timers=${prefs.timersColorName}, AI=${prefs.aiColorName}, Tags=${prefs.tagsColorName}, Settings=${prefs.settingsColorName}")
            appendLine("Auto: alarm=${prefs.autoAlarmEnabled}(${prefs.autoAlarmLeadMinutes}m), timer=${prefs.autoTimerEnabled}")
            appendLine("CustomTags: ${if (customTags.isEmpty()) "none" else customTags.take(20).joinToString { "${it.name}(id=${it.id})" }}")
            appendLine("Schedules(${schedules.size}):")
            schedules.take(25).forEach { s ->
                val notePart = if (s.notes.isNotBlank()) " '${s.notes.take(80)}'" else ""
                appendLine("  - [${s.tagId}] ${s.title} ${formatTime12h(s.timeMinutes)}(${s.timeMinutes}m) ${s.durationMinutes}m${notePart}")
            }
            if (timers.isNotEmpty()) {
                appendLine("Timers(${timers.size}): ${timers.take(15).joinToString { "${it.label}(${it.durationSeconds}s)" }}")
            }
        }
    }
}
