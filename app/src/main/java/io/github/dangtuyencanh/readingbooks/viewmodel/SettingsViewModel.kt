package io.github.dangtuyencanh.readingbooks.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dangtuyencanh.readingbooks.data.local.datastore.AiConfigDataStore
import io.github.dangtuyencanh.readingbooks.data.local.datastore.AppPreferencesDataStore
import io.github.dangtuyencanh.readingbooks.data.local.datastore.AppPrefs
import io.github.dangtuyencanh.readingbooks.data.local.datastore.AppThemeMode
import io.github.dangtuyencanh.readingbooks.data.local.datastore.LibraryPreferencesDataStore
import io.github.dangtuyencanh.readingbooks.data.local.datastore.LibraryPrefs
import io.github.dangtuyencanh.readingbooks.data.local.datastore.TtsPreferencesDataStore
import io.github.dangtuyencanh.readingbooks.data.local.datastore.TtsPrefs
import io.github.dangtuyencanh.readingbooks.domain.model.AiConfig
import io.github.dangtuyencanh.readingbooks.service.tts.TtsEngineInfo
import io.github.dangtuyencanh.readingbooks.service.tts.TtsManager
import io.github.dangtuyencanh.readingbooks.service.tts.TtsVoiceInfo
import io.github.dangtuyencanh.readingbooks.utils.LanguageManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val appPrefs: AppPrefs = AppPrefs(),
    val libraryPrefs: LibraryPrefs = LibraryPrefs(),
    val aiConfig: AiConfig = AiConfig(),
    val ttsPrefs: TtsPrefs = TtsPrefs(),
    val ttsEngines: List<TtsEngineInfo> = emptyList(),
    val ttsVoices: List<TtsVoiceInfo> = emptyList()
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val appPrefsDataStore: AppPreferencesDataStore,
    private val libraryPrefsDataStore: LibraryPreferencesDataStore,
    aiConfigDataStore: AiConfigDataStore,
    private val ttsPrefsDataStore: TtsPreferencesDataStore,
    private val ttsManager: TtsManager
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(
        appPrefsDataStore.appPrefsFlow,
        libraryPrefsDataStore.libraryPrefsFlow,
        aiConfigDataStore.aiConfigFlow,
        ttsPrefsDataStore.ttsPrefsFlow,
        ttsManager.state
    ) { appPrefs, libraryPrefs, aiConfig, ttsPrefs, ttsState ->
        SettingsUiState(
            appPrefs = appPrefs,
            libraryPrefs = libraryPrefs,
            aiConfig = aiConfig,
            ttsPrefs = ttsPrefs,
            ttsEngines = ttsState.availableEngines,
            ttsVoices = ttsState.availableVoices
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { appPrefsDataStore.setThemeMode(mode) }
    }

    fun setLibraryAutoHideBars(enabled: Boolean) {
        viewModelScope.launch { libraryPrefsDataStore.setAutoHideBars(enabled) }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch {
            appPrefsDataStore.setLanguage(code)
            LanguageManager.applyLanguage(code)
        }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch { appPrefsDataStore.setBiometricLockEnabled(enabled) }
    }

    fun setFlagSecure(enabled: Boolean) {
        viewModelScope.launch { appPrefsDataStore.setFlagSecureEnabled(enabled) }
    }

    fun refreshTtsInfo() = ttsManager.refreshEnginesAndVoices()

    fun setTtsEngine(pkg: String?) {
        viewModelScope.launch { ttsPrefsDataStore.setEngine(pkg) }
    }

    fun setTtsVoice(name: String?) {
        viewModelScope.launch { ttsPrefsDataStore.setVoice(name) }
    }

    fun toggleFavoriteVoice(name: String) {
        viewModelScope.launch { ttsPrefsDataStore.toggleFavoriteVoice(name) }
    }

    fun setTtsSpeedPitch(speed: Float, pitch: Float) {
        viewModelScope.launch { ttsPrefsDataStore.setSpeedAndPitch(speed, pitch) }
    }

    fun upsertPronunciationRule(source: String, replacement: String) {
        viewModelScope.launch { ttsPrefsDataStore.upsertPronunciationRule(source, replacement) }
    }

    fun removePronunciationRule(source: String) {
        viewModelScope.launch { ttsPrefsDataStore.removePronunciationRule(source) }
    }

    fun previewTts(sample: String) = ttsManager.speakPreview(sample)
}
