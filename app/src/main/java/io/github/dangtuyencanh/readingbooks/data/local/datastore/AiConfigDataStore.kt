package io.github.dangtuyencanh.readingbooks.data.local.datastore

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dangtuyencanh.readingbooks.domain.model.AiConfig
import io.github.dangtuyencanh.readingbooks.domain.model.AiProvider
import io.github.dangtuyencanh.readingbooks.security.CryptoManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

// Excluded from Android Auto Backup & Device Transfer via backup_rules.xml / data_extraction_rules.xml
private val Context.aiSettingsDataStore by preferencesDataStore(name = "ai_settings")

@Singleton
class AiConfigDataStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val cryptoManager: CryptoManager
) {
    private object Keys {
        val PROVIDER = stringPreferencesKey("ai_provider")
        val MODEL = stringPreferencesKey("ai_model")
        val LEGACY_CUSTOM_BASE_URL = stringPreferencesKey("ai_custom_base_url")
        fun apiKeyFor(providerId: String) = stringPreferencesKey("ai_key_enc_$providerId")
        fun modelFor(providerId: String) = stringPreferencesKey("ai_model_$providerId")
        fun baseUrlFor(providerId: String) = stringPreferencesKey("ai_base_url_$providerId")
    }

    val aiConfigFlow: Flow<AiConfig> = context.aiSettingsDataStore.data.map { p ->
        val provider = AiProvider.fromId(p[Keys.PROVIDER])
        val model = p[Keys.modelFor(provider.id)]
            ?: p[Keys.MODEL]
            ?: provider.suggestedModels.first()
        val encryptedKey = p[Keys.apiKeyFor(provider.id)].orEmpty()
        val decryptedKey = cryptoManager.decryptOrNull(encryptedKey)
        val baseUrl = p[Keys.baseUrlFor(provider.id)]
            ?: p[Keys.LEGACY_CUSTOM_BASE_URL].orEmpty()
        AiConfig(
            provider = provider,
            model = model,
            apiKey = decryptedKey.orEmpty(),
            customBaseUrl = baseUrl,
            keyDecryptionFailed = encryptedKey.isNotBlank() && decryptedKey == null
        )
    }

    suspend fun getCurrentConfig(): AiConfig = aiConfigFlow.first()

    suspend fun getApiKeyForProvider(provider: AiProvider): String {
        val prefs = context.aiSettingsDataStore.data.first()
        return cryptoManager.decryptOrNull(prefs[Keys.apiKeyFor(provider.id)].orEmpty()).orEmpty()
    }

    suspend fun getModelForProvider(provider: AiProvider): String {
        val prefs = context.aiSettingsDataStore.data.first()
        return prefs[Keys.modelFor(provider.id)]?.ifBlank { null } ?: provider.suggestedModels.first()
    }

    suspend fun getCustomBaseUrlForProvider(provider: AiProvider): String {
        val prefs = context.aiSettingsDataStore.data.first()
        return prefs[Keys.baseUrlFor(provider.id)].orEmpty()
    }

    suspend fun saveConfig(
        provider: AiProvider,
        model: String,
        apiKey: String,
        customBaseUrl: String
    ) {
        val trimmedKey = apiKey.trim()
        val encryptedKey = if (trimmedKey.isEmpty()) "" else cryptoManager.encryptOrThrow(trimmedKey)
        val cleanModel = model.trim().ifEmpty { provider.suggestedModels.first() }
        val cleanBaseUrl = customBaseUrl.trim()
        context.aiSettingsDataStore.edit { p ->
            p[Keys.PROVIDER] = provider.id
            p[Keys.MODEL] = cleanModel
            p[Keys.modelFor(provider.id)] = cleanModel
            if (trimmedKey.isEmpty()) {
                p.remove(Keys.apiKeyFor(provider.id))
            } else {
                p[Keys.apiKeyFor(provider.id)] = encryptedKey
            }
            if (cleanBaseUrl.isEmpty()) {
                p.remove(Keys.baseUrlFor(provider.id))
            } else {
                p[Keys.baseUrlFor(provider.id)] = cleanBaseUrl
            }
            p.remove(Keys.LEGACY_CUSTOM_BASE_URL)
        }
    }
}
