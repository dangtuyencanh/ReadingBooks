package io.github.dangtuyencanh.readingbooks.service.tts

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice

data class TtsEngineInfo(
    val packageName: String,
    val label: String
)

data class TtsVoiceInfo(
    val name: String,
    val localeDisplay: String,
    val languageTag: String,
    val isNetwork: Boolean
)

object TtsSpeechUtils {

    fun applyPronunciationRules(text: String, rules: Map<String, String>): String {
        if (rules.isEmpty() || text.isBlank()) return text
        var result = text
        for ((src, replacement) in rules) {
            if (src.isBlank()) continue
            val regex = Regex("\\b${Regex.escape(src)}\\b", RegexOption.IGNORE_CASE)
            result = result.replace(regex, replacement)
        }
        return result
    }

    fun listEngines(tts: TextToSpeech?): List<TtsEngineInfo> {
        if (tts == null) return emptyList()
        return runCatching {
            tts.engines.map { TtsEngineInfo(it.name, it.label.ifBlank { it.name }) }
        }.getOrDefault(emptyList())
    }

    fun listVoices(tts: TextToSpeech?): List<TtsVoiceInfo> {
        if (tts == null) return emptyList()
        return runCatching {
            tts.voices.orEmpty()
                .filter { !it.isNetworkConnectionRequired || it.locale != null }
                .map { v: Voice ->
                    TtsVoiceInfo(
                        name = v.name,
                        localeDisplay = v.locale?.displayName ?: v.name,
                        languageTag = v.locale?.toLanguageTag().orEmpty(),
                        isNetwork = v.isNetworkConnectionRequired
                    )
                }
                .sortedWith(compareBy<TtsVoiceInfo> { it.languageTag }.thenBy { it.name })
        }.getOrDefault(emptyList())
    }
}
