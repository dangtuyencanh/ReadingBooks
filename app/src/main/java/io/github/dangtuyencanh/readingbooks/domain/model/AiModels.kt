package io.github.dangtuyencanh.readingbooks.domain.model

import kotlinx.serialization.Serializable

enum class AiProvider(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val suggestedModels: List<String>
) {
    OPENROUTER(
        id = "openrouter",
        displayName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1/chat/completions",
        suggestedModels = listOf(
            "nvidia/nemotron-3-ultra-550b-a55b:free",
            "google/gemini-2.0-flash-exp:free",
            "deepseek/deepseek-chat-v3-0324:free",
            "meta-llama/llama-3.3-70b-instruct:free"
        )
    ),
    GEMINI(
        id = "gemini",
        displayName = "Google Gemini (AI Studio)",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        suggestedModels = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash"
        )
    ),
    OPENAI(
        id = "openai",
        displayName = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1/chat/completions",
        suggestedModels = listOf(
            "gpt-4o-mini",
            "gpt-4.1-mini",
            "gpt-4o"
        )
    ),
    GROQ(
        id = "groq",
        displayName = "Groq",
        defaultBaseUrl = "https://api.groq.com/openai/v1/chat/completions",
        suggestedModels = listOf(
            "llama-3.3-70b-versatile",
            "qwen/qwen3-32b",
            "mixtral-8x7b-32768"
        )
    ),
    CUSTOM_OPENAI(
        id = "custom",
        displayName = "Custom (OpenAI-Compatible)",
        defaultBaseUrl = "http://localhost:11434/v1/chat/completions",
        suggestedModels = listOf("qwen2.5:7b", "llama3.2", "gemma3")
    );

    companion object {
        fun fromId(id: String?): AiProvider {
            return entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: OPENROUTER
        }
    }
}

data class AiConfig(
    val provider: AiProvider = AiProvider.OPENROUTER,
    val model: String = AiProvider.OPENROUTER.suggestedModels.first(),
    val apiKey: String = "",
    val customBaseUrl: String = "",
    val keyDecryptionFailed: Boolean = false
) {
    val effectiveBaseUrl: String
        get() = customBaseUrl.trim().ifEmpty { provider.defaultBaseUrl }

    val effectiveModel: String
        get() = model.trim().ifEmpty { provider.suggestedModels.first() }
}

@Serializable
data class DictionaryEntry(
    val word: String = "",
    val phonetic: String = "",
    val type: String = "",
    val meaning: String = ""
)

@Serializable
data class AiAnalysis(
    val translation: String = "",
    val explanation: String = "",
    val detectedSourceLang: String = "auto",
    val engine: String = "",
    val dictionary: List<DictionaryEntry> = emptyList()
)
