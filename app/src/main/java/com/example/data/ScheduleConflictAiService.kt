package com.example.data

import android.util.Log
import com.example.viewmodel.AiConflictMove
import com.example.viewmodel.AiConflictResolutionOption
import com.example.viewmodel.AiConflictResolutionResponse
import com.example.viewmodel.FreeTimeGap
import com.example.viewmodel.ScheduleConflictDetector
import com.example.viewmodel.ScheduleConflictPair
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val CONFLICT_AI_TAG = "ScheduleConflictAi"
private const val CONFLICT_PRIMARY_MODEL = "gemini-4-hydrogen"
private const val CONFLICT_FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val CONFLICT_PRIMARY_TIMEOUT_MS = 25_000L
private const val CONFLICT_FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

/**
 * Firebase AI Logic (Gemini) service that analyzes overlapping classes/events and proposes
 * 2 to 3 optimal, non-overlapping rescheduling options using structured JSON output.
 */
class ScheduleConflictAiService {

    private val conflictResolutionSchema: Schema = Schema.obj(
        properties = mapOf(
            "analysis" to Schema.string(
                description = "Concise 1-2 sentence diagnosis explaining the detected schedule overlaps and rescheduling priority."
            ),
            "options" to Schema.array(
                description = "2 to 3 distinct optimal rescheduling strategies that eliminate overlaps.",
                items = Schema.obj(
                    properties = mapOf(
                        "optionTitle" to Schema.string(
                            description = "Short descriptive title such as 'Minimal Shift (Move 1 Event)' or 'Keep Lectures Anchored'."
                        ),
                        "strategyBadge" to Schema.string(
                            description = "Short 1-2 word badge such as 'Recommended', 'Minimal Change', or 'Balanced'."
                        ),
                        "summary" to Schema.string(
                            description = "1-2 sentence rationale explaining why this rescheduling option is optimal."
                        ),
                        "moves" to Schema.array(
                            description = "Specific schedule items to move to resolve conflicts.",
                            items = Schema.obj(
                                properties = mapOf(
                                    "scheduleId" to Schema.string(
                                        description = "Exact ID of the existing schedule item to move."
                                    ),
                                    "suggestedTimeMinutes" to Schema.integer(
                                        description = "New start time in minutes from midnight (0..1439, e.g. 540=9:00 AM, 870=2:30 PM)."
                                    ),
                                    "reason" to Schema.string(
                                        description = "Brief reason for choosing this new start time."
                                    )
                                )
                            )
                        )
                    )
                )
            )
        )
    )

    private val systemPromptText: String = """
        You are ChronoSync's Schedule Conflict Resolver AI.
        You receive a user's active daily schedule items (with exact schedule IDs, titles, tags, start timeMinutes, and durationMinutes), the exact overlapping conflict pairs, available free time gaps, and the user's posture/ergonomic break preferences.
        Your goal is to propose 2 to 3 practical, optimal rescheduling options that eliminate ALL overlaps.
        Rules:
        1. Prefer moving flexible study/self-work/personal slots over fixed lectures, labs, exams, or meetings.
        2. Place moved items inside available open gaps (or right after an overlapping event with at least the user's ergonomic break buffer) so ZERO new overlaps are created.
        3. Always use the exact `scheduleId` values provided in the input. Never invent IDs.
        4. Keep `suggestedTimeMinutes` within sensible waking hours (360..1350, i.e. 6:00 AM to 10:30 PM) unless the original event was outside that range.
        5. Make each option meaningfully distinct (e.g., Option 1: Minimal Shift moving the fewest items; Option 2: Balanced Flow with ergonomic stretch buffers; Option 3: Evening/Afternoon Shift keeping morning classes anchored).
    """.trimIndent()

    private val systemInstruction by lazy {
        content { text(systemPromptText) }
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = conflictResolutionSchema
        temperature = 0.25f
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = CONFLICT_PRIMARY_MODEL,
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemInstruction
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = CONFLICT_FALLBACK_MODEL,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun streamJsonWithFallback(prompt: String): Pair<String, String> {
        try {
            val raw = withTimeout(CONFLICT_PRIMARY_TIMEOUT_MS) {
                val buffer = StringBuilder()
                primaryModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }
            return raw to "Gemini AI"
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(CONFLICT_AI_TAG, "Primary model timed out after ${CONFLICT_PRIMARY_TIMEOUT_MS}ms; failing over to $CONFLICT_FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(CONFLICT_AI_TAG, "Primary model hit transient error; failing over to $CONFLICT_FALLBACK_MODEL", e)
        }

        val fallbackRaw = withTimeout(CONFLICT_FALLBACK_TIMEOUT_MS) {
            val buffer = StringBuilder()
            fallbackModel.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        return fallbackRaw to "Gemini Flash-Lite"
    }

    suspend fun suggestConflictResolutions(
        schedules: List<ScheduleItem>,
        conflicts: List<ScheduleConflictPair>,
        freeGaps: List<FreeTimeGap>,
        customTags: List<CustomTag>,
        maxStudyMinutes: Int,
        stretchBreakMinutes: Int
    ): Result<AiConflictResolutionResponse> = withContext(Dispatchers.IO) {
        if (conflicts.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No schedule conflicts to resolve."))
        }

        val prompt = buildConflictPrompt(
            schedules = schedules,
            conflicts = conflicts,
            freeGaps = freeGaps,
            customTags = customTags,
            maxStudyMinutes = maxStudyMinutes,
            stretchBreakMinutes = stretchBreakMinutes
        )

        try {
            val (jsonString, providerLabel) = streamJsonWithFallback(prompt)
            if (jsonString.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Gemini AI returned an empty response. Please try again."))
            }
            val parsed = parseConflictResolutionJson(
                jsonString = jsonString,
                schedules = schedules,
                customTags = customTags,
                providerUsed = providerLabel
            )
            if (parsed.options.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("AI could not generate valid move suggestions for these conflicts. Please retry."))
            }
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(CONFLICT_AI_TAG, "AI conflict analysis timed out after fallback attempt", e)
            Result.failure(Exception("AI conflict analysis timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(CONFLICT_AI_TAG, "AI conflict resolution failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Failed to analyze schedule conflicts with Gemini AI."))
        }
    }

    private fun buildConflictPrompt(
        schedules: List<ScheduleItem>,
        conflicts: List<ScheduleConflictPair>,
        freeGaps: List<FreeTimeGap>,
        customTags: List<CustomTag>,
        maxStudyMinutes: Int,
        stretchBreakMinutes: Int
    ): String = buildString {
        appendLine("=== ERGONOMIC PREFERENCES ===")
        appendLine("Max continuous sitting block: ${maxStudyMinutes}m, preferred break buffer: ${stretchBreakMinutes}m")
        appendLine()
        appendLine("=== ACTIVE SCHEDULE ITEMS (${schedules.size}) ===")
        schedules.filter { it.enabled }.sortedBy { it.timeMinutes }.forEach { item ->
            val tagName = BuiltInTags.displayName(item.tagId, customTags)
            val endMin = (item.timeMinutes + item.durationMinutes).coerceAtMost(1440L)
            val notePart = item.notes.trim().take(80).takeIf { it.isNotBlank() }?.let { " | notes: $it" }.orEmpty()
            appendLine(
                "- id=${item.id} | title=\"${item.title}\" | tag=$tagName | start=${formatTime12h(item.timeMinutes)} (${item.timeMinutes}m) -> end=${formatTime12h(endMin % 1440L)} (${endMin}m) | duration=${item.durationMinutes}m$notePart"
            )
        }
        appendLine()
        appendLine("=== DETECTED OVERLAPS (${conflicts.size}) ===")
        conflicts.forEachIndexed { idx, pair ->
            appendLine(
                "${idx + 1}. \"${pair.first.title}\" (id=${pair.first.id}) overlaps \"${pair.second.title}\" (id=${pair.second.id}) for ${pair.overlapMinutes}m during ${pair.overlapWindowText()} [${pair.severity.label}]"
            )
        }
        appendLine()
        appendLine("=== AVAILABLE FREE TIME GAPS ===")
        if (freeGaps.isEmpty()) {
            appendLine("None between 6:00 AM and 11:00 PM — shift events into the least crowded slot.")
        } else {
            freeGaps.forEach { gap ->
                appendLine(
                    "- ${formatTime12h(gap.startMinutes)} (${gap.startMinutes}m) to ${formatTime12h(gap.endMinutes % 1440L)} (${gap.endMinutes}m) [${gap.durationMinutes}m free]"
                )
            }
        }
        appendLine()
        appendLine("Generate 2 to 3 optimal rescheduling options that eliminate these overlaps.")
    }

    internal fun parseConflictResolutionJson(
        jsonString: String,
        schedules: List<ScheduleItem>,
        customTags: List<CustomTag>,
        providerUsed: String
    ): AiConflictResolutionResponse {
        val scheduleById = schedules.associateBy { it.id }
        val root = JSONObject(jsonString)
        val analysis = root.optString("analysis", "").trim()
            .ifBlank { "Detected overlapping events. Choose a rescheduling option below to resolve them." }

        val optionsArray = root.optJSONArray("options")
        val options = mutableListOf<AiConflictResolutionOption>()
        if (optionsArray != null) {
            for (i in 0 until optionsArray.length()) {
                val optObj = optionsArray.optJSONObject(i) ?: continue
                val optionTitle = optObj.optString("optionTitle", "").trim()
                    .ifBlank { "Reschedule Plan ${i + 1}" }
                val strategyBadge = optObj.optString("strategyBadge", "").trim()
                    .ifBlank { if (i == 0) "Recommended" else "Alternative" }
                val summary = optObj.optString("summary", "").trim()

                val movesArray = optObj.optJSONArray("moves")
                val validMoves = mutableListOf<AiConflictMove>()
                val seenIds = mutableSetOf<String>()
                if (movesArray != null) {
                    for (m in 0 until movesArray.length()) {
                        val moveObj = movesArray.optJSONObject(m) ?: continue
                        val schedId = moveObj.optString("scheduleId", "").trim()
                        val item = scheduleById[schedId] ?: continue
                        if (!seenIds.add(schedId)) continue
                        val suggestedMin = moveObj.optLong("suggestedTimeMinutes", -1L)
                        if (suggestedMin !in 0L..1439L) continue
                        val reason = moveObj.optString("reason", "").trim()
                            .ifBlank { "Moved into an open non-overlapping time slot." }
                        validMoves.add(
                            AiConflictMove(
                                scheduleId = item.id,
                                scheduleTitle = item.title,
                                originalTimeMinutes = item.timeMinutes,
                                suggestedTimeMinutes = suggestedMin,
                                durationMinutes = item.durationMinutes,
                                reason = reason
                            )
                        )
                    }
                }
                if (validMoves.isNotEmpty()) {
                    val remainingConflicts = ScheduleConflictDetector.simulateMovesConflictCount(
                        schedules = schedules,
                        moves = validMoves,
                        customTags = customTags
                    )
                    options.add(
                        AiConflictResolutionOption(
                            optionTitle = optionTitle,
                            strategyBadge = strategyBadge,
                            summary = summary.ifBlank {
                                "Moves ${validMoves.size} event${if (validMoves.size > 1) "s" else ""} into conflict-free slots."
                            },
                            moves = validMoves,
                            remainingConflictCount = remainingConflicts
                        )
                    )
                }
            }
        }

        // Order best (fewest remaining conflicts) first while preserving AI's ordering on ties
        val rankedOptions = options.sortedBy { it.remainingConflictCount }
        return AiConflictResolutionResponse(
            analysis = analysis,
            options = rankedOptions,
            providerUsed = providerUsed
        )
    }
}
