package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Lightweight zero-dependency HTTP client for calling external AI providers directly from the device:
 * - Google Gemini Cloud REST API (with user-entered Gemini API key)
 * - OpenAI / Groq / OpenRouter / DeepSeek / Ollama / any OpenAI-compatible endpoint
 * - Anthropic Claude Messages API
 */
object ExternalAiHttpClient {
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 45_000

    fun requestCompletion(
        provider: AiProviderType,
        config: AiProviderConfig,
        systemInstruction: String,
        userPrompt: String,
        jsonMode: Boolean = true,
        maxTokens: Int = 2048
    ): String {
        val model = config.modelFor(provider)
        val apiKey = config.apiKeyFor(provider)

        if (provider.requiresApiKey && apiKey.isBlank()) {
            throw IllegalStateException(
                "${provider.displayName} needs an API key. Open AI Provider settings and paste your key."
            )
        }

        return when (provider) {
            AiProviderType.FIREBASE_GEMINI -> {
                throw IllegalStateException("Use Firebase.ai directly for Built-in Gemini Cloud.")
            }

            AiProviderType.GEMINI_API_KEY -> {
                callDirectGeminiRest(
                    apiKey = apiKey,
                    modelName = model,
                    systemInstruction = systemInstruction,
                    userPrompt = userPrompt,
                    jsonMode = jsonMode,
                    maxTokens = maxTokens
                )
            }

            AiProviderType.ANTHROPIC -> {
                callAnthropicRest(
                    apiKey = apiKey,
                    modelName = model,
                    systemInstruction = systemInstruction,
                    userPrompt = userPrompt,
                    maxTokens = maxTokens
                )
            }

            AiProviderType.OPENAI,
            AiProviderType.GROQ,
            AiProviderType.OPENROUTER,
            AiProviderType.CUSTOM_OPENAI -> {
                val rawUrl = if (provider == AiProviderType.CUSTOM_OPENAI) {
                    config.customBaseUrl.trim()
                } else {
                    provider.defaultEndpoint
                }
                if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) {
                    throw IllegalStateException("Enter a valid Custom AI endpoint URL starting with https:// or http://.")
                }
                val endpoint = normalizeOpenAiEndpoint(rawUrl)
                val extraHeaders = if (provider == AiProviderType.OPENROUTER) {
                    mapOf(
                        "HTTP-Referer" to "https://chronosync.app",
                        "X-Title" to "ChronoSync"
                    )
                } else {
                    emptyMap()
                }
                callOpenAiCompatibleRest(
                    endpointUrl = endpoint,
                    providerName = provider.displayName,
                    apiKey = apiKey,
                    modelName = model,
                    systemInstruction = systemInstruction,
                    userPrompt = userPrompt,
                    jsonMode = jsonMode,
                    maxTokens = maxTokens,
                    extraHeaders = extraHeaders
                )
            }
        }
    }

    private fun normalizeOpenAiEndpoint(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        return when {
            trimmed.endsWith("/chat/completions", ignoreCase = true) -> trimmed
            trimmed.endsWith("/v1", ignoreCase = true) -> "$trimmed/chat/completions"
            trimmed.endsWith("/openai/v1", ignoreCase = true) -> "$trimmed/chat/completions"
            trimmed.endsWith("/api/v1", ignoreCase = true) -> "$trimmed/chat/completions"
            else -> trimmed
        }
    }

    private fun callDirectGeminiRest(
        apiKey: String,
        modelName: String,
        systemInstruction: String,
        userPrompt: String,
        jsonMode: Boolean,
        maxTokens: Int
    ): String {
        val cleanModel = modelName.trim().removePrefix("models/")
        val encodedModel = URLEncoder.encode(cleanModel, "UTF-8")
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$encodedModel:generateContent"

        val body = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.3)
                    put("maxOutputTokens", maxTokens)
                    if (jsonMode) {
                        put("responseMimeType", "application/json")
                    }
                }
            )
        }

        val (statusCode, responseBody) = postJson(
            urlStr = endpoint,
            headers = mapOf("x-goog-api-key" to apiKey),
            payload = body.toString()
        )
        if (statusCode !in 200..299) {
            throw IllegalStateException(formatHttpError("Gemini API", statusCode, responseBody))
        }

        val root = JSONObject(responseBody)
        val candidates = root.optJSONArray("candidates")
        val firstCandidate = candidates?.optJSONObject(0)
        val parts = firstCandidate?.optJSONObject("content")?.optJSONArray("parts")
        val combined = StringBuilder()
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val partText = parts.optJSONObject(i)?.optString("text", "").orEmpty()
                if (partText.isNotEmpty()) combined.append(partText)
            }
        }
        val text = combined.toString().trim()
        if (text.isBlank()) {
            throw IllegalStateException("Gemini API returned an empty response.")
        }
        return text
    }

    private fun callOpenAiCompatibleRest(
        endpointUrl: String,
        providerName: String,
        apiKey: String,
        modelName: String,
        systemInstruction: String,
        userPrompt: String,
        jsonMode: Boolean,
        maxTokens: Int,
        extraHeaders: Map<String, String>
    ): String {
        fun buildBody(includeResponseFormat: Boolean): String {
            return JSONObject().apply {
                put("model", modelName)
                put("temperature", 0.3)
                put("max_tokens", maxTokens)
                if (includeResponseFormat) {
                    put("response_format", JSONObject().put("type", "json_object"))
                }
                put(
                    "messages",
                    JSONArray().apply {
                        put(JSONObject().put("role", "system").put("content", systemInstruction))
                        put(JSONObject().put("role", "user").put("content", userPrompt))
                    }
                )
            }.toString()
        }

        val headers = mutableMapOf<String, String>()
        if (apiKey.isNotBlank()) {
            headers["Authorization"] = "Bearer $apiKey"
        }
        headers.putAll(extraHeaders)

        var (statusCode, responseBody) = postJson(
            urlStr = endpointUrl,
            headers = headers,
            payload = buildBody(includeResponseFormat = jsonMode)
        )

        // Some custom OpenAI-compatible endpoints reject response_format=json_object with HTTP 400; retry cleanly without it.
        if (statusCode == 400 && jsonMode && responseBody.contains("response_format", ignoreCase = true)) {
            val retryResult = postJson(
                urlStr = endpointUrl,
                headers = headers,
                payload = buildBody(includeResponseFormat = false)
            )
            statusCode = retryResult.first
            responseBody = retryResult.second
        }

        if (statusCode !in 200..299) {
            throw IllegalStateException(formatHttpError(providerName, statusCode, responseBody))
        }

        val root = JSONObject(responseBody)
        val choice = root.optJSONArray("choices")?.optJSONObject(0)
        val messageObj = choice?.optJSONObject("message")
        val text = messageObj?.optString("content", "").orEmpty().trim()
        if (text.isBlank()) {
            throw IllegalStateException("$providerName returned an empty response.")
        }
        return text
    }

    private fun callAnthropicRest(
        apiKey: String,
        modelName: String,
        systemInstruction: String,
        userPrompt: String,
        maxTokens: Int
    ): String {
        val body = JSONObject().apply {
            put("model", modelName)
            put("max_tokens", maxTokens)
            put("temperature", 0.3)
            put("system", systemInstruction)
            put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", userPrompt)
                )
            )
        }

        val (statusCode, responseBody) = postJson(
            urlStr = AiProviderType.ANTHROPIC.defaultEndpoint,
            headers = mapOf(
                "x-api-key" to apiKey,
                "anthropic-version" to "2023-06-01"
            ),
            payload = body.toString()
        )
        if (statusCode !in 200..299) {
            throw IllegalStateException(formatHttpError("Claude (Anthropic)", statusCode, responseBody))
        }

        val root = JSONObject(responseBody)
        val contentArr = root.optJSONArray("content")
        val combined = StringBuilder()
        if (contentArr != null) {
            for (i in 0 until contentArr.length()) {
                val block = contentArr.optJSONObject(i)
                if (block?.optString("type") == "text") {
                    combined.append(block.optString("text", ""))
                }
            }
        }
        val text = combined.toString().trim()
        if (text.isBlank()) {
            throw IllegalStateException("Claude returned an empty response.")
        }
        return text
    }

    private fun postJson(
        urlStr: String,
        headers: Map<String, String>,
        payload: String
    ): Pair<Int, String> {
        val connection = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doInput = true
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload)
                writer.flush()
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else (connection.errorStream ?: connection.inputStream)
            val body = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }.orEmpty()
            return code to body
        } finally {
            connection.disconnect()
        }
    }

    private fun formatHttpError(providerName: String, statusCode: Int, responseBody: String): String {
        val extractedMessage = try {
            val obj = JSONObject(responseBody)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: obj.optString("error").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }

        val hint = when (statusCode) {
            401 -> "Check that your $providerName API key is valid."
            403 -> "Access denied for $providerName (check API key permissions or billing/quota)."
            404 -> "Model or endpoint not found on $providerName (check the model ID)."
            429 -> "$providerName rate limit or quota exceeded. Wait a moment or switch AI provider."
            else -> null
        }

        return buildString {
            append("$providerName error ($statusCode)")
            if (!extractedMessage.isNullOrBlank()) {
                append(": ${extractedMessage.take(220)}")
            } else if (hint != null) {
                append(": $hint")
            }
        }
    }
}
