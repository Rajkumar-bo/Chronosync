package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val AI_TAG = "AiCustomizerService"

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
            "reply" to Schema.string(
                description = "Friendly, concise explanation of your answer or the app customizations applied."
            ),
            "actions" to Schema.array(
                description = "List of concrete app customization actions to execute immediately. Leave empty if the user is only chatting or asking a question.",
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
                            ),
                            description = "Action type to apply to the user's ChronoSync app."
                        ),
                        "title" to Schema.string(description = "Title/label for schedule, alarm, timer, or custom tag"),
                        "matchTitle" to Schema.string(description = "Existing schedule title substring to find when updating or deleting"),
                        "notes" to Schema.string(description = "Optional notes for schedule item"),
                        "tagId" to Schema.string(description = "Tag ID: 'college', 'vacation', 'call_list', or custom tag name/id"),
                        "timeMinutes" to Schema.integer(description = "Minutes from midnight 0..1439 (e.g., 540 = 9:00 AM, 870 = 2:30 PM)"),
                        "durationMinutes" to Schema.integer(description = "Schedule duration in minutes 1..1440"),
                        "durationSeconds" to Schema.integer(description = "Timer duration in seconds 1..86400"),
                        "enabled" to Schema.boolean(description = "Enable or disable state"),
                        "sectionKey" to Schema.enumeration(
                            values = listOf(
                                "COLLEGE", "VACATION", "ADD_ITEM", "ALARMS",
                                "TIMERS", "AI", "TAGS", "SETTINGS"
                            ),
                            description = "App section to recolor"
                        ),
                        "colorName" to Schema.string(description = "Color name like 'Cobalt', 'Coral', 'Emerald', 'Gold', 'Midnight Blue'"),
                        "permanent" to Schema.boolean(description = "For CREATE_TAG: true if permanent, false if temporary"),
                        "durationHours" to Schema.integer(description = "For temporary CREATE_TAG: expiry limit in hours (e.g., 24, 168)"),
                        "autoAlarmEnabled" to Schema.boolean(description = "Toggle auto-set alarms"),
                        "autoAlarmLeadMinutes" to Schema.integer(description = "Minutes before schedule to trigger auto-alarm (0..120)"),
                        "autoTimerEnabled" to Schema.boolean(description = "Toggle auto-set timers"),
                        "groupName" to Schema.string(description = "Optional multi-timer group name")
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

    private val model by lazy {
        val config = generationConfig {
            responseMimeType = "application/json"
            responseSchema = this@AiCustomizerService.responseSchema
            temperature = 0.4f
        }
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = config,
            systemInstruction = content {
                text(
                    """
                    You are ChronoSync AI, an intelligent in-app customizer for an Android schedule, alarm, multi-timer, and theme app.
                    You can directly customize the user's app by returning structured actions alongside a clear, helpful reply.
                    All changes you make are saved to the user's cloud account so they can inspect or edit them anytime.
                    Rules:
                    - Convert times into minutes from midnight (0 = 12:00 AM, 540 = 9:00 AM, 810 = 1:30 PM, 1200 = 8:00 PM).
                    - Built-in tagIds are 'college', 'vacation', and 'call_list'. Custom tags may also exist in the provided snapshot.
                    - For recoloring sections, use SET_SECTION_COLOR with sectionKey in [COLLEGE, VACATION, ADD_ITEM, ALARMS, TIMERS, AI, TAGS, SETTINGS] and a clean colorName.
                    - If the user asks to shift or change schedule times, emit UPDATE_SCHEDULE actions with matchTitle and new timeMinutes.
                    - If the user asks for multiple timers or study routines, emit multiple ADD_TIMER actions with durationSeconds.
                    - Keep replies concise, actionable, and clear.
                    """.trimIndent()
                )
            }
        )
    }

    suspend fun sendCustomizationPrompt(
        userPrompt: String,
        recentHistory: List<AiChatMessage>,
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag>,
        timers: List<TimerItem>,
        preferences: AppPreferences
    ): Result<AiCustomizerResult> {
        return try {
            val snapshotSummary = buildAppStateContext(schedules, customTags, timers, preferences)
            val historyText = recentHistory.takeLast(8).joinToString("\n") { msg ->
                "${if (msg.role == "user") "User" else "Assistant"}: ${msg.text}"
            }

            val fullPrompt = buildString {
                appendLine("=== CURRENT APP SNAPSHOT ===")
                appendLine(snapshotSummary)
                if (historyText.isNotBlank()) {
                    appendLine("\n=== RECENT CONVERSATION ===")
                    appendLine(historyText)
                }
                appendLine("\n=== USER REQUEST ===")
                appendLine(userPrompt)
            }

            val response = withTimeout(60_000L) {
                model.generateContent(fullPrompt)
            }
            val rawJson = response.text
                ?: return Result.failure(IllegalStateException("AI returned an empty response."))

            val parsed = parseStructuredResponse(rawJson)
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(AI_TAG, "AI customization timed out", e)
            Result.failure(Exception("AI request timed out after 60 seconds. Please try again."))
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
                values = listOf("COLLEGE", "VACATION", "CALL_LIST", "CUSTOM"),
                description = "Primary tag category: COLLEGE for academic/study/campus events, VACATION for travel/holidays/leisure trips, CALL_LIST for phone calls, or CUSTOM for any other personal/work/fitness/errand category."
            ),
            "existingCustomTagId" to Schema.string(
                description = "If category is CUSTOM and one of the user's existing custom tags matches, put its exact ID here; otherwise leave empty string."
            ),
            "suggestedTagLabel" to Schema.string(
                description = "Display label: 'College', 'Vacation', 'Call List', the matching custom tag name, or a crisp 1-2 word new custom tag name like 'Fitness', 'Work', 'Health', or 'Errands'."
            ),
            "suggestedColorName" to Schema.string(
                description = "Named color for a new custom tag (e.g., 'Emerald', 'Coral', 'Gold', 'Violet', 'Cyan', 'Magenta')."
            ),
            "reason" to Schema.string(
                description = "Short 6-14 word reason why this tag matches the title and notes."
            )
        ),
        optionalProperties = listOf("existingCustomTagId", "suggestedColorName")
    )

    private val tagSuggestionModel by lazy {
        val config = generationConfig {
            responseMimeType = "application/json"
            responseSchema = this@AiCustomizerService.tagSuggestionSchema
            temperature = 0.2f
        }
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = config,
            systemInstruction = content {
                text(
                    """
                    You are a fast, accurate schedule auto-tagging classifier for the ChronoSync Android app.
                    Given a schedule item's title, notes, and the user's existing custom tags, pick the single best tag:
                    - COLLEGE: classes, lectures, labs, exams, homework, study groups, professors, campus clubs, tuition.
                    - VACATION: flights, hotels, road trips, beaches, sightseeing, packing, resort bookings, holiday getaways.
                    - CALL_LIST: phone calls, callbacks, client/family calls, follow-up calls.
                    - CUSTOM: anything else (gym, workout, work meetings, groceries, medical appointments, hobbies, bills).
                      If an existing custom tag fits well, return its exact id in existingCustomTagId and its name in suggestedTagLabel.
                      Otherwise leave existingCustomTagId empty and suggest a short 1-2 word new custom tag name in suggestedTagLabel and a color name in suggestedColorName.
                    Keep the reason concise and natural.
                    """.trimIndent()
                )
            }
        )
    }

    suspend fun suggestTagForSchedule(
        title: String,
        notes: String,
        customTags: List<CustomTag>
    ): Result<AiTagSuggestion> {
        val cleanTitle = title.trim()
        val cleanNotes = notes.trim()
        if (cleanTitle.isEmpty() && cleanNotes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a title or notes first"))
        }
        return try {
            val customTagsSummary = if (customTags.isEmpty()) {
                "None"
            } else {
                customTags.joinToString("; ") { "id='${it.id}', name='${it.name}'" }
            }
            val prompt = buildString {
                appendLine("Title: $cleanTitle")
                appendLine("Notes: ${cleanNotes.ifEmpty { "(none)" }}")
                appendLine("Existing Custom Tags: $customTagsSummary")
            }

            val response = withTimeout(25_000L) {
                tagSuggestionModel.generateContent(prompt)
            }
            val rawJson = response.text
                ?: return Result.failure(IllegalStateException("Empty AI suggestion"))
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
            Result.failure(Exception("AI tag suggestion timed out."))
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
            appendLine("Section Colors: College=${prefs.collegeColorName}, Vacation=${prefs.vacationColorName}, AddItem=${prefs.addItemColorName}, Alarms=${prefs.alarmsColorName}, Timers=${prefs.timersColorName}, AI=${prefs.aiColorName}, Tags=${prefs.tagsColorName}, Settings=${prefs.settingsColorName}")
            appendLine("Automation: autoAlarmEnabled=${prefs.autoAlarmEnabled} (lead ${prefs.autoAlarmLeadMinutes}m), autoTimerEnabled=${prefs.autoTimerEnabled}")
            appendLine("Custom Tags: ${if (customTags.isEmpty()) "none" else customTags.joinToString { "${it.name} (id=${it.id}, ${if (it.permanent) "permanent" else "temp ${it.durationHours}h"})" }}")
            appendLine("Schedules (${schedules.size}):")
            schedules.take(40).forEach { s ->
                appendLine("  - [${s.tagId}] ${s.title} at ${formatTime12h(s.timeMinutes)} (${s.timeMinutes}m), dur=${s.durationMinutes}m, enabled=${s.enabled}, notes='${s.notes}'")
            }
            appendLine("Timers (${timers.size}): ${timers.take(20).joinToString { "${it.label} (${it.durationSeconds}s)" }}")
        }
    }
}
