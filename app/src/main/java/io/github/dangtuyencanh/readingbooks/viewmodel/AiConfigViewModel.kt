package io.github.dangtuyencanh.readingbooks.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.datastore.AiConfigDataStore
import io.github.dangtuyencanh.readingbooks.data.remote.ai.TranslatorRepository
import io.github.dangtuyencanh.readingbooks.domain.model.AiConfig
import io.github.dangtuyencanh.readingbooks.domain.model.AiProvider
import io.github.dangtuyencanh.readingbooks.utils.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AiConfigUiState(
    val provider: AiProvider = AiProvider.OPENROUTER,
    val model: String = AiProvider.OPENROUTER.suggestedModels.first(),
    val apiKey: String = "",
    val customBaseUrl: String = "",
    val isTesting: Boolean = false,
    val statusMessage: UiText? = null,
    val isError: Boolean = false
)

@HiltViewModel
class AiConfigViewModel @Inject constructor(
    private val aiConfigDataStore: AiConfigDataStore,
    private val translatorRepository: TranslatorRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiConfigUiState())
    val uiState: StateFlow<AiConfigUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val current = aiConfigDataStore.getCurrentConfig()
            _uiState.update {
                it.copy(
                    provider = current.provider,
                    model = current.model,
                    apiKey = current.apiKey,
                    customBaseUrl = current.customBaseUrl,
                    statusMessage = if (current.keyDecryptionFailed) {
                        UiText.Resource(R.string.ai_key_decrypt_failed)
                    } else null,
                    isError = current.keyDecryptionFailed
                )
            }
        }
    }

    fun selectProvider(provider: AiProvider) {
        viewModelScope.launch {
            val savedKey = aiConfigDataStore.getApiKeyForProvider(provider)
            val savedModel = aiConfigDataStore.getModelForProvider(provider)
            val savedUrl = aiConfigDataStore.getCustomBaseUrlForProvider(provider)
            _uiState.update {
                it.copy(
                    provider = provider,
                    model = savedModel,
                    apiKey = savedKey,
                    customBaseUrl = savedUrl,
                    statusMessage = null,
                    isError = false
                )
            }
        }
    }

    fun updateModel(model: String) {
        _uiState.update { it.copy(model = model, statusMessage = null) }
    }

    fun updateApiKey(key: String) {
        _uiState.update { it.copy(apiKey = key, statusMessage = null) }
    }

    fun updateCustomBaseUrl(url: String) {
        _uiState.update { it.copy(customBaseUrl = url, statusMessage = null) }
    }

    fun saveConfig() {
        val st = _uiState.value
        viewModelScope.launch {
            runCatching {
                aiConfigDataStore.saveConfig(
                    provider = st.provider,
                    model = st.model,
                    apiKey = st.apiKey,
                    customBaseUrl = st.customBaseUrl
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(statusMessage = UiText.Resource(R.string.ai_config_saved), isError = false)
                }
            }.onFailure { err ->
                val msg = err.message?.takeIf { it.isNotBlank() }?.let { UiText.Dynamic(it) }
                    ?: UiText.Resource(R.string.ai_connection_failed)
                _uiState.update { it.copy(statusMessage = msg, isError = true) }
            }
        }
    }

    fun testConnection() {
        val st = _uiState.value
        val config = AiConfig(
            provider = st.provider,
            model = st.model,
            apiKey = st.apiKey,
            customBaseUrl = st.customBaseUrl
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isTesting = true, statusMessage = null, isError = false) }
            runCatching { translatorRepository.testConnection(config) }
                .onSuccess { reply ->
                    _uiState.update {
                        it.copy(
                            isTesting = false,
                            statusMessage = UiText.Resource(
                                R.string.ai_connected_status,
                                config.provider.displayName,
                                config.effectiveModel,
                                reply
                            ),
                            isError = false
                        )
                    }
                }
                .onFailure { err ->
                    val errText = err.message?.takeIf { it.isNotBlank() }?.let { UiText.Dynamic(it) }
                        ?: UiText.Resource(R.string.ai_connection_failed)
                    _uiState.update {
                        it.copy(
                            isTesting = false,
                            statusMessage = errText,
                            isError = true
                        )
                    }
                }
        }
    }
}
