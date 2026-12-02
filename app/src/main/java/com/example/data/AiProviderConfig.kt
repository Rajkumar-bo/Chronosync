package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val AI_PROVIDER_PREFS = "chronosync_ai_providers"

enum class AiProviderType(
    val displayName: String,
    val shortLabel: String,
    val subtitle: String,
    val defaultModel: String,
    val defaultEndpoint: String,
    val requiresApiKey: Boolean
) {
    FIREBASE_GEMINI(
        displayName = "Built-in Gemini Cloud",
        shortLabel = "Built-in Gemini",
        subtitle = "Integrated Firebase AI Logic (no API key required)",
        defaultModel = "gemini-3.8-flash",
        defaultEndpoint = "",
        requiresApiKey = false
    ),
    GEMINI_API_KEY(
        displayName = "Gemini Cloud (API Key)",
        shortLabel = "Gemini API",
        subtitle = "Direct Google AI Studio Gemini API — works on any device/APK",
        defaultModel = "gemini-2.5-flash",
        defaultEndpoint = "https://generativelanguage.googleapis.com/v1beta",
        requiresApiKey = true
    ),
    OPENAI(
        displayName = "OpenAI (ChatGPT)",
        shortLabel = "OpenAI",
        subtitle = "GPT-4o / GPT-4.1 via OpenAI API",
        defaultModel = "gpt-4o-mini",
        defaultEndpoint = "https://api.openai.com/v1/chat/completions",
        requiresApiKey = true
    ),
    ANTHROPIC(
        displayName = "Claude (Anthropic)",
        shortLabel = "Claude",
        subtitle = "Claude 3.5 / 3.7 Sonnet or Haiku via Anthropic API",
        defaultModel = "claude-3-5-sonnet-latest",
        defaultEndpoint = "https://api.anthropic.com/v1/messages",
        requiresApiKey = true
    ),
    GROQ(
        displayName = "Groq AI (Ultra-Fast)",
        shortLabel = "Groq",
        subtitle = "Fast Llama 3.3 / Mixtral inference via Groq Cloud",
        defaultModel = "llama-3.3-70b-versatile",
        defaultEndpoint = "https://api.groq.com/openai/v1/chat/completions",
        requiresApiKey = true
    ),
    OPENROUTER(
        displayName = "OpenRouter (Any Model)",
        shortLabel = "OpenRouter",
        subtitle = "Access Gemini, Claude, GPT, DeepSeek, Llama & 200+ models",
        defaultModel = "google/gemini-2.5-flash",
        defaultEndpoint = "https://openrouter.ai/api/v1/chat/completions",
        requiresApiKey = true
    ),
    CUSTOM_OPENAI(
        displayName = "Custom AI Endpoint",
        shortLabel = "Custom AI",
        subtitle = "Any OpenAI-compatible URL (DeepSeek, Mistral, Ollama, LM Studio)",
        defaultModel = "deepseek-chat",
        defaultEndpoint = "https://api.deepseek.com/v1/chat/completions",
        requiresApiKey = false
    );

    companion object {
        fun fromNameOrDefault(name: String?): AiProviderType {
            return entries.firstOrNull { it.name == name } ?: FIREBASE_GEMINI
        }
    }
}

data class AiProviderConfig(
    val activeProvider: AiProviderType = AiProviderType.FIREBASE_GEMINI,
    val geminiApiKey: String = "",
    val geminiModel: String = AiProviderType.GEMINI_API_KEY.defaultModel,
    val openAiApiKey: String = "",
    val openAiModel: String = AiProviderType.OPENAI.defaultModel,
    val anthropicApiKey: String = "",
    val anthropicModel: String = AiProviderType.ANTHROPIC.defaultModel,
    val groqApiKey: String = "",
    val groqModel: String = AiProviderType.GROQ.defaultModel,
    val openRouterApiKey: String = "",
    val openRouterModel: String = AiProviderType.OPENROUTER.defaultModel,
    val customBaseUrl: String = AiProviderType.CUSTOM_OPENAI.defaultEndpoint,
    val customApiKey: String = "",
    val customModel: String = AiProviderType.CUSTOM_OPENAI.defaultModel,
    val autoFallbackToCustomAi: Boolean = true
) {
    fun apiKeyFor(provider: AiProviderType): String = when (provider) {
        AiProviderType.FIREBASE_GEMINI -> ""
        AiProviderType.GEMINI_API_KEY -> geminiApiKey.trim()
        AiProviderType.OPENAI -> openAiApiKey.trim()
        AiProviderType.ANTHROPIC -> anthropicApiKey.trim()
        AiProviderType.GROQ -> groqApiKey.trim()
        AiProviderType.OPENROUTER -> openRouterApiKey.trim()
        AiProviderType.CUSTOM_OPENAI -> customApiKey.trim()
    }

    fun modelFor(provider: AiProviderType): String = when (provider) {
        AiProviderType.FIREBASE_GEMINI -> AiProviderType.FIREBASE_GEMINI.defaultModel
        AiProviderType.GEMINI_API_KEY -> geminiModel.trim().ifEmpty { provider.defaultModel }
        AiProviderType.OPENAI -> openAiModel.trim().ifEmpty { provider.defaultModel }
        AiProviderType.ANTHROPIC -> anthropicModel.trim().ifEmpty { provider.defaultModel }
        AiProviderType.GROQ -> groqModel.trim().ifEmpty { provider.defaultModel }
        AiProviderType.OPENROUTER -> openRouterModel.trim().ifEmpty { provider.defaultModel }
        AiProviderType.CUSTOM_OPENAI -> customModel.trim().ifEmpty { provider.defaultModel }
    }

    fun isConfigured(provider: AiProviderType): Boolean = when (provider) {
        AiProviderType.FIREBASE_GEMINI -> true
        AiProviderType.CUSTOM_OPENAI -> customBaseUrl.trim().startsWith("http") && modelFor(provider).isNotBlank()
        else -> apiKeyFor(provider).isNotBlank()
    }

    fun firstConfiguredExternalProvider(): AiProviderType? {
        val priorityOrder = listOf(
            AiProviderType.GEMINI_API_KEY,
            AiProviderType.GROQ,
            AiProviderType.OPENAI,
            AiProviderType.OPENROUTER,
            AiProviderType.ANTHROPIC,
            AiProviderType.CUSTOM_OPENAI
        )
        return priorityOrder.firstOrNull { isConfigured(it) }
    }

    fun activeDisplaySummary(): String {
        return "${activeProvider.shortLabel} • ${modelFor(activeProvider)}"
    }
}

/**
 * Persists the user's selected AI provider and optional user-entered API keys privately on-device.
 * No API keys are ever hardcoded in source code or synced to public files.
 */
class AiProviderStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        AI_PROVIDER_PREFS,
        Context.MODE_PRIVATE
    )

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<AiProviderConfig> = _config.asStateFlow()

    fun currentConfig(): AiProviderConfig = _config.value

    fun saveConfig(updated: AiProviderConfig) {
        prefs.edit()
            .putString(KEY_ACTIVE_PROVIDER, updated.activeProvider.name)
            .putString(KEY_GEMINI_API_KEY, updated.geminiApiKey.trim())
            .putString(KEY_GEMINI_MODEL, updated.geminiModel.trim().ifEmpty { AiProviderType.GEMINI_API_KEY.defaultModel })
            .putString(KEY_OPENAI_API_KEY, updated.openAiApiKey.trim())
            .putString(KEY_OPENAI_MODEL, updated.openAiModel.trim().ifEmpty { AiProviderType.OPENAI.defaultModel })
            .putString(KEY_ANTHROPIC_API_KEY, updated.anthropicApiKey.trim())
            .putString(KEY_ANTHROPIC_MODEL, updated.anthropicModel.trim().ifEmpty { AiProviderType.ANTHROPIC.defaultModel })
            .putString(KEY_GROQ_API_KEY, updated.groqApiKey.trim())
            .putString(KEY_GROQ_MODEL, updated.groqModel.trim().ifEmpty { AiProviderType.GROQ.defaultModel })
            .putString(KEY_OPENROUTER_API_KEY, updated.openRouterApiKey.trim())
            .putString(KEY_OPENROUTER_MODEL, updated.openRouterModel.trim().ifEmpty { AiProviderType.OPENROUTER.defaultModel })
            .putString(KEY_CUSTOM_BASE_URL, updated.customBaseUrl.trim())
            .putString(KEY_CUSTOM_API_KEY, updated.customApiKey.trim())
            .putString(KEY_CUSTOM_MODEL, updated.customModel.trim())
            .putBoolean(KEY_AUTO_FALLBACK, updated.autoFallbackToCustomAi)
            .apply()
        _config.value = updated
    }

    private fun loadConfig(): AiProviderConfig {
        return AiProviderConfig(
            activeProvider = AiProviderType.fromNameOrDefault(prefs.getString(KEY_ACTIVE_PROVIDER, null)),
            geminiApiKey = prefs.getString(KEY_GEMINI_API_KEY, "").orEmpty(),
            geminiModel = prefs.getString(KEY_GEMINI_MODEL, AiProviderType.GEMINI_API_KEY.defaultModel)
                .orEmpty().ifBlank { AiProviderType.GEMINI_API_KEY.defaultModel },
            openAiApiKey = prefs.getString(KEY_OPENAI_API_KEY, "").orEmpty(),
            openAiModel = prefs.getString(KEY_OPENAI_MODEL, AiProviderType.OPENAI.defaultModel)
                .orEmpty().ifBlank { AiProviderType.OPENAI.defaultModel },
            anthropicApiKey = prefs.getString(KEY_ANTHROPIC_API_KEY, "").orEmpty(),
            anthropicModel = prefs.getString(KEY_ANTHROPIC_MODEL, AiProviderType.ANTHROPIC.defaultModel)
                .orEmpty().ifBlank { AiProviderType.ANTHROPIC.defaultModel },
            groqApiKey = prefs.getString(KEY_GROQ_API_KEY, "").orEmpty(),
            groqModel = prefs.getString(KEY_GROQ_MODEL, AiProviderType.GROQ.defaultModel)
                .orEmpty().ifBlank { AiProviderType.GROQ.defaultModel },
            openRouterApiKey = prefs.getString(KEY_OPENROUTER_API_KEY, "").orEmpty(),
            openRouterModel = prefs.getString(KEY_OPENROUTER_MODEL, AiProviderType.OPENROUTER.defaultModel)
                .orEmpty().ifBlank { AiProviderType.OPENROUTER.defaultModel },
            customBaseUrl = prefs.getString(KEY_CUSTOM_BASE_URL, AiProviderType.CUSTOM_OPENAI.defaultEndpoint)
                .orEmpty().ifBlank { AiProviderType.CUSTOM_OPENAI.defaultEndpoint },
            customApiKey = prefs.getString(KEY_CUSTOM_API_KEY, "").orEmpty(),
            customModel = prefs.getString(KEY_CUSTOM_MODEL, AiProviderType.CUSTOM_OPENAI.defaultModel)
                .orEmpty().ifBlank { AiProviderType.CUSTOM_OPENAI.defaultModel },
            autoFallbackToCustomAi = prefs.getBoolean(KEY_AUTO_FALLBACK, true)
        )
    }

    companion object {
        private const val KEY_ACTIVE_PROVIDER = "active_provider"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_OPENAI_API_KEY = "openai_api_key"
        private const val KEY_OPENAI_MODEL = "openai_model"
        private const val KEY_ANTHROPIC_API_KEY = "anthropic_api_key"
        private const val KEY_ANTHROPIC_MODEL = "anthropic_model"
        private const val KEY_GROQ_API_KEY = "groq_api_key"
        private const val KEY_GROQ_MODEL = "groq_model"
        private const val KEY_OPENROUTER_API_KEY = "openrouter_api_key"
        private const val KEY_OPENROUTER_MODEL = "openrouter_model"
        private const val KEY_CUSTOM_BASE_URL = "custom_base_url"
        private const val KEY_CUSTOM_API_KEY = "custom_api_key"
        private const val KEY_CUSTOM_MODEL = "custom_model"
        private const val KEY_AUTO_FALLBACK = "auto_fallback_custom_ai"
    }
}
