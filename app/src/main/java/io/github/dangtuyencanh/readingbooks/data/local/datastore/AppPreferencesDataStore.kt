package io.github.dangtuyencanh.readingbooks.data.local.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dangtuyencanh.readingbooks.domain.model.DictionaryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.appPrefsDataStore by preferencesDataStore(name = "app_prefs")

enum class AppThemeMode(val id: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromId(id: String?): AppThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

data class AppPrefs(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val languageCode: String = "vi",
    val biometricLockEnabled: Boolean = false,
    val flagSecureEnabled: Boolean = false,
    val searchHistory: List<String> = emptyList(),
    val savedVocab: List<DictionaryEntry> = emptyList()
)

@Singleton
class AppPreferencesDataStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val json: Json
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("app_theme_mode")
        val LANGUAGE = stringPreferencesKey("selected_language")
        val BIOMETRIC_LOCK = booleanPreferencesKey("security_biometric_lock")
        val FLAG_SECURE = booleanPreferencesKey("security_flag_secure")
        val SEARCH_HISTORY = stringPreferencesKey("search_history_json")
        val SAVED_VOCAB = stringPreferencesKey("saved_vocab_json")
    }

    val appPrefsFlow: Flow<AppPrefs> = context.appPrefsDataStore.data.map { p ->
        val history = runCatching {
            val raw = p[Keys.SEARCH_HISTORY].orEmpty()
            if (raw.isBlank()) emptyList() else json.decodeFromString<List<String>>(raw)
        }.getOrDefault(emptyList())
        val vocab = runCatching {
            val raw = p[Keys.SAVED_VOCAB].orEmpty()
            if (raw.isBlank()) emptyList() else json.decodeFromString<List<DictionaryEntry>>(raw)
        }.getOrDefault(emptyList())
        AppPrefs(
            themeMode = AppThemeMode.fromId(p[Keys.THEME_MODE]),
            languageCode = p[Keys.LANGUAGE] ?: "vi",
            biometricLockEnabled = p[Keys.BIOMETRIC_LOCK] ?: false,
            flagSecureEnabled = p[Keys.FLAG_SECURE] ?: false,
            searchHistory = history,
            savedVocab = vocab
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.appPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.id }
    }

    suspend fun setLanguage(code: String) {
        context.appPrefsDataStore.edit { it[Keys.LANGUAGE] = code }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.appPrefsDataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setFlagSecureEnabled(enabled: Boolean) {
        context.appPrefsDataStore.edit { it[Keys.FLAG_SECURE] = enabled }
    }

    suspend fun addSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        context.appPrefsDataStore.edit { p ->
            val current = runCatching {
                json.decodeFromString<List<String>>(p[Keys.SEARCH_HISTORY].orEmpty())
            }.getOrDefault(emptyList()).toMutableList()
            current.removeAll { it.equals(clean, ignoreCase = true) }
            current.add(0, clean)
            p[Keys.SEARCH_HISTORY] = json.encodeToString(current.take(12))
        }
    }

    suspend fun clearSearchHistory() {
        context.appPrefsDataStore.edit { it.remove(Keys.SEARCH_HISTORY) }
    }

    suspend fun saveVocabEntry(entry: DictionaryEntry) {
        if (entry.word.isBlank()) return
        context.appPrefsDataStore.edit { p ->
            val current = runCatching {
                json.decodeFromString<List<DictionaryEntry>>(p[Keys.SAVED_VOCAB].orEmpty())
            }.getOrDefault(emptyList()).toMutableList()
            current.removeAll { it.word.equals(entry.word, ignoreCase = true) }
            current.add(0, entry)
            p[Keys.SAVED_VOCAB] = json.encodeToString(current.take(200))
        }
    }
}
