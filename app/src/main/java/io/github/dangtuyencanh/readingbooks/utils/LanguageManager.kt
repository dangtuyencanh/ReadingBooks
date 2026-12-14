package io.github.dangtuyencanh.readingbooks.utils

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

object LanguageManager {
    private val supportedCodes = setOf("vi", "en")

    fun normalizeCode(code: String?): String {
        val primary = code?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_')
        return if (primary in supportedCodes) primary!! else "vi"
    }

    fun getCurrentAppLocaleCode(): String? {
        val current = AppCompatDelegate.getApplicationLocales()
        if (current.isEmpty) return null
        val lang = current[0]?.language?.lowercase() ?: return null
        return if (lang in supportedCodes) lang else null
    }

    fun applyLanguage(languageCode: String) {
        val target = normalizeCode(languageCode)
        if (getCurrentAppLocaleCode() == target) return
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(target))
    }
}
