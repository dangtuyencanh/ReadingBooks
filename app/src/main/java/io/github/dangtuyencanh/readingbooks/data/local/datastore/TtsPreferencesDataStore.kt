package io.github.dangtuyencanh.readingbooks.data.local.datastore

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.ttsDataStore by preferencesDataStore(name = "tts_prefs")

data class TtsPrefs(
    val enginePkg: String? = null,
    val voiceName: String? = null,
    val favoriteVoices: Set<String> = emptySet(),
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val pronunciationRules: Map<String, String> = emptyMap()
)

@Singleton
class TtsPreferencesDataStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val json: Json
) {
    private object Keys {
        val ENGINE_PKG = stringPreferencesKey("selected_engine_pkg")
        val VOICE_NAME = stringPreferencesKey("selected_voice_name")
        val FAV_VOICES = stringSetPreferencesKey("favorite_voices")
        val SPEED = floatPreferencesKey("tts_speed")
        val PITCH = floatPreferencesKey("tts_pitch")
        val PRONUNCIATION_JSON = stringPreferencesKey("pronunciation_rules_json")
    }

    val ttsPrefsFlow: Flow<TtsPrefs> = context.ttsDataStore.data.map { p ->
        val rawRules = p[Keys.PRONUNCIATION_JSON].orEmpty()
        val parsedRules = if (rawRules.isBlank()) {
            emptyMap()
        } else {
            runCatching { json.decodeFromString<Map<String, String>>(rawRules) }.getOrDefault(emptyMap())
        }
        TtsPrefs(
            enginePkg = p[Keys.ENGINE_PKG],
            voiceName = p[Keys.VOICE_NAME],
            favoriteVoices = p[Keys.FAV_VOICES] ?: emptySet(),
            speed = (p[Keys.SPEED] ?: 1.0f).coerceIn(0.5f, 3.0f),
            pitch = (p[Keys.PITCH] ?: 1.0f).coerceIn(0.5f, 2.0f),
            pronunciationRules = parsedRules
        )
    }

    suspend fun setEngine(pkg: String?) {
        context.ttsDataStore.edit { p ->
            if (pkg.isNullOrBlank()) p.remove(Keys.ENGINE_PKG) else p[Keys.ENGINE_PKG] = pkg
        }
    }

    suspend fun setVoice(voiceName: String?) {
        context.ttsDataStore.edit { p ->
            if (voiceName.isNullOrBlank()) p.remove(Keys.VOICE_NAME) else p[Keys.VOICE_NAME] = voiceName
        }
    }

    suspend fun toggleFavoriteVoice(voiceName: String) {
        context.ttsDataStore.edit { p ->
            val current = (p[Keys.FAV_VOICES] ?: emptySet()).toMutableSet()
            if (!current.add(voiceName)) current.remove(voiceName)
            p[Keys.FAV_VOICES] = current
        }
    }

    suspend fun setSpeedAndPitch(speed: Float, pitch: Float) {
        context.ttsDataStore.edit { p ->
            p[Keys.SPEED] = speed.coerceIn(0.5f, 3.0f)
            p[Keys.PITCH] = pitch.coerceIn(0.5f, 2.0f)
        }
    }

    suspend fun upsertPronunciationRule(source: String, replacement: String) {
        val key = source.trim()
        if (key.isEmpty()) return
        context.ttsDataStore.edit { p ->
            val current = runCatching {
                json.decodeFromString<Map<String, String>>(p[Keys.PRONUNCIATION_JSON].orEmpty())
            }.getOrDefault(emptyMap()).toMutableMap()
            current[key] = replacement.trim()
            p[Keys.PRONUNCIATION_JSON] = json.encodeToString(current)
        }
    }

    suspend fun removePronunciationRule(source: String) {
        context.ttsDataStore.edit { p ->
            val current = runCatching {
                json.decodeFromString<Map<String, String>>(p[Keys.PRONUNCIATION_JSON].orEmpty())
            }.getOrDefault(emptyMap()).toMutableMap()
            current.remove(source)
            p[Keys.PRONUNCIATION_JSON] = json.encodeToString(current)
        }
    }
}
