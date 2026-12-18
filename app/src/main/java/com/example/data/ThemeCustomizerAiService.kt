package com.example.data

import android.util.Log
import com.example.ui.theme.AppTypographyTheme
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

private const val THEME_AI_TAG = "ThemeCustomizerAiService"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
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

data class AiGeneratedPalette(
    val college: String,
    val vacation: String,
    val addItem: String,
    val alarms: String,
    val timers: String,
    val ai: String,
    val tags: String,
    val settings: String
) {
    fun toSectionHexMap(): Map<String, String> = mapOf(
        "college" to normalizeHexOrColor(college, "#2563EB"),
        "vacation" to normalizeHexOrColor(vacation, "#FF6B57"),
        "addItem" to normalizeHexOrColor(addItem, "#10B981"),
        "alarms" to normalizeHexOrColor(alarms, "#F59E0B"),
        "timers" to normalizeHexOrColor(timers, "#06B6D4"),
        "ai" to normalizeHexOrColor(ai, "#8B5CF6"),
        "tags" to normalizeHexOrColor(tags, "#D946EF"),
        "settings" to normalizeHexOrColor(settings, "#64748B")
    )

    companion object {
        fun normalizeHexOrColor(raw: String, fallback: String): String {
            val trimmed = raw.trim()
            val candidate = trimmed.removePrefix("#")
            return if (candidate.matches(Regex("^[0-9a-fA-F]{6}$"))) {
                "#${candidate.uppercase()}"
            } else {
                trimmed.ifBlank { fallback }
            }
        }
    }
}

data class AiGeneratedThemeBundle(
    val themeName: String,
    val rationale: String,
    val darkModeRecommended: Boolean,
    val typographyTheme: AppTypographyTheme,
    val typographyReason: String,
    val palette: AiGeneratedPalette
)

/**
 * Firebase AI Logic powered theme & typography generator.
 * Streams structured JSON via Schema.obj using gemini-4-hydrogen (ThinkingLevel.LOW)
 * with transient failover to gemini-3.5-flash-lite (ThinkingLevel.MINIMAL).
 */
class ThemeCustomizerAiService {

    private val themeSchema: Schema = Schema.obj(
        properties = mapOf(
            "themeName" to Schema.string(description = "Creative 2-3 word name for this aesthetic."),
            "rationale" to Schema.string(description = "Short 1-sentence visual rationale explaining color harmony."),
            "darkModeRecommended" to Schema.boolean(description = "True for dark obsidian surface, false for editorial light surface."),
            "typographyThemeId" to Schema.enumeration(
                values = AppTypographyTheme.entries.map { it.id },
                description = "Typography pairing ID best matching the mood."
            ),
            "typographyReason" to Schema.string(description = "Short explanation of why this typography theme fits."),
            "palette" to Schema.obj(
                properties = mapOf(
                    "college" to Schema.string(description = "Vibrant 6-digit hex color like #3B82F6 for College schedules."),
                    "vacation" to Schema.string(description = "Vibrant 6-digit hex color like #FB7185 for Vacation schedules."),
                    "addItem" to Schema.string(description = "Vibrant 6-digit hex color like #10B981 for Add triggers."),
                    "alarms" to Schema.string(description = "Vibrant 6-digit hex color like #F59E0B for Alarms."),
                    "timers" to Schema.string(description = "Vibrant 6-digit hex color like #06B6D4 for Timers."),
                    "ai" to Schema.string(description = "Vibrant 6-digit hex color like #8B5CF6 for AI Studio."),
                    "tags" to Schema.string(description = "Vibrant 6-digit hex color like #EC4899 for Custom Tags."),
                    "settings" to Schema.string(description = "Harmonious 6-digit hex color like #64748B for Settings.")
                )
            )
        )
    )

    private val systemPrompt = content {
        text(
            """
            You are an expert Material 3 UI colorist and typographer for ChronoSync, a productivity schedule & study timer app.
            Given a user mood/aesthetic description, design a harmonious 8-color accent palette (using crisp #RRGGBB hex codes with high legibility and distinct vibrancy across sections) and select the matching typography preset from the allowed enum IDs:
            - chrono_tech: Space Grotesk + Plus Jakarta Sans (clean technical)
            - editorial_serif: Playfair Display + DM Sans (literary magazine serif)
            - modern_geometric: Outfit + DM Sans (minimal geometric studio)
            - warm_atelier: Fraunces + Plus Jakarta Sans (soft expressive organic)
            - focus_neo: Sora + DM Sans + Fira Code (precision sprint)
            - mono_terminal: JetBrains Mono + Fira Code (cyberpunk/developer monospace)
            Avoid muddy grays for primary action colors; keep high contrast against either dark obsidian (#0A0F1E) or light editorial (#F6F8FC).
            """.trimIndent()
        )
    }

    private fun createConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = themeSchema
        temperature = 0.7f
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = createConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = createConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun runWithFallback(
        prompt: String,
        onStreamChunk: (String) -> Unit
    ): String {
        suspend fun collectFrom(model: GenerativeModel, timeoutMs: Long): String {
            return withTimeout(timeoutMs) {
                val buf = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val piece = chunk.text
                    if (!piece.isNullOrEmpty()) {
                        buf.append(piece)
                        onStreamChunk(buf.toString())
                    }
                }
                buf.toString()
            }
        }

        try {
            return collectFrom(primaryModel, PRIMARY_TIMEOUT_MS)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(THEME_AI_TAG, "Primary model timed out; failing over to $FALLBACK_MODEL_NAME", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(THEME_AI_TAG, "Primary model hit transient error; failing over to $FALLBACK_MODEL_NAME", e)
        }
        return collectFrom(fallbackModel, FALLBACK_TIMEOUT_MS)
    }

    suspend fun generateTheme(
        moodPrompt: String,
        currentDarkMode: Boolean,
        onStreamProgress: (String) -> Unit = {}
    ): Result<AiGeneratedThemeBundle> = withContext(Dispatchers.IO) {
        val cleanMood = moodPrompt.trim().ifBlank { "Crisp midnight cosmic productivity" }
        val requestPrompt = buildString {
            appendLine("Design a custom ChronoSync theme palette & typography preset for this vibe: \"$cleanMood\".")
            appendLine("Current surface mode preference: ${if (currentDarkMode) "Dark Obsidian" else "Editorial Light"}.")
            appendLine("Provide distinct, coordinated 6-digit hex accents for all 8 app sections.")
        }

        try {
            val rawJson = runWithFallback(requestPrompt, onStreamProgress)
            if (rawJson.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Gemini returned an empty response."))
            }
            val parsed = parseThemeJson(rawJson)
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(THEME_AI_TAG, "Theme generation timed out", e)
            Result.failure(IllegalStateException("Theme generation timed out. Check connection and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(THEME_AI_TAG, "Firebase AI Logic theme generation failed", e)
            Result.failure(e)
        }
    }

    companion object {
        fun parseThemeJson(rawJson: String): AiGeneratedThemeBundle {
            val json = JSONObject(rawJson)
            val paletteObj = json.getJSONObject("palette")
            val palette = AiGeneratedPalette(
                college = paletteObj.optString("college", "#3B82F6"),
                vacation = paletteObj.optString("vacation", "#FF6B57"),
                addItem = paletteObj.optString("addItem", "#10B981"),
                alarms = paletteObj.optString("alarms", "#F59E0B"),
                timers = paletteObj.optString("timers", "#06B6D4"),
                ai = paletteObj.optString("ai", "#8B5CF6"),
                tags = paletteObj.optString("tags", "#D946EF"),
                settings = paletteObj.optString("settings", "#64748B")
            )
            val typographyTheme = AppTypographyTheme.fromId(json.optString("typographyThemeId"))
            return AiGeneratedThemeBundle(
                themeName = json.optString("themeName").ifBlank { "Custom Studio Theme" },
                rationale = json.optString("rationale").ifBlank { "Harmonized Material 3 accent palette." },
                darkModeRecommended = json.optBoolean("darkModeRecommended", true),
                typographyTheme = typographyTheme,
                typographyReason = json.optString("typographyReason").ifBlank { typographyTheme.pairingLabel },
                palette = palette
            )
        }
    }
}
