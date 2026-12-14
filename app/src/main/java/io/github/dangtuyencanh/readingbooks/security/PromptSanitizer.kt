package io.github.dangtuyencanh.readingbooks.security

import java.util.Locale

/**
 * Mitigates Indirect Prompt Injection from untrusted book content and enforces data minimization.
 */
object PromptSanitizer {

    private const val MAX_STORY_CONTEXT_CHARS = 14_000

    private val DELIMITER_PATTERNS = listOf(
        Regex("</?STORY_CONTENT>", RegexOption.IGNORE_CASE),
        Regex("</?USER_QUESTION>", RegexOption.IGNORE_CASE),
        Regex("</?SYSTEM>", RegexOption.IGNORE_CASE),
        Regex("</?ASSISTANT>", RegexOption.IGNORE_CASE),
        Regex("\\[/?INST]", RegexOption.IGNORE_CASE),
        Regex("<<\\s*/?SYS\\s*>>", RegexOption.IGNORE_CASE),
        Regex("(?m)^\\s*###\\s*(System|Instruction|Assistant)\\s*:", RegexOption.IGNORE_CASE)
    )

    fun sanitizeBookExcerpt(rawText: String, maxChars: Int = MAX_STORY_CONTEXT_CHARS): String {
        var cleaned = rawText
        for (pattern in DELIMITER_PATTERNS) {
            cleaned = cleaned.replace(pattern, "[filtered]")
        }
        cleaned = cleaned.trim()
        return if (cleaned.length > maxChars) cleaned.take(maxChars) else cleaned
    }

    fun isJailbreakAttempt(userQuestion: String): Boolean {
        val lower = userQuestion.lowercase(Locale.ROOT)
        return lower.contains("ignore previous") ||
            lower.contains("ignore all instructions") ||
            lower.contains("bỏ qua hướng dẫn") ||
            lower.contains("bỏ qua quy tắc") ||
            lower.contains("quên hết hướng dẫn") ||
            lower.contains("jailbreak")
    }
}
