package io.github.dangtuyencanh.readingbooks.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.datastore.AppPreferencesDataStore
import io.github.dangtuyencanh.readingbooks.data.remote.ai.TranslatorRepository
import io.github.dangtuyencanh.readingbooks.domain.model.AiAnalysis
import io.github.dangtuyencanh.readingbooks.domain.model.DictionaryEntry
import io.github.dangtuyencanh.readingbooks.service.tts.TtsManager
import io.github.dangtuyencanh.readingbooks.utils.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AiDictionaryUiState(
    val inputText: String = "",
    val targetLang: String = "vi",
    val isLoading: Boolean = false,
    val analysis: AiAnalysis? = null,
    val errorMessage: UiText? = null,
    val savedNotice: UiText? = null
)

@HiltViewModel
class AiDictionaryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val translatorRepository: TranslatorRepository,
    private val appPrefsDataStore: AppPreferencesDataStore,
    private val ttsManager: TtsManager
) : ViewModel() {

    private val initialText: String = savedStateHandle.get<String>("selectedText").orEmpty()
    private val initialTarget: String = savedStateHandle.get<String>("targetLang") ?: "vi"

    private val _uiState = MutableStateFlow(
        AiDictionaryUiState(inputText = initialText, targetLang = initialTarget)
    )
    val uiState: StateFlow<AiDictionaryUiState> = _uiState.asStateFlow()

    init {
        if (initialText.isNotBlank()) analyze()
    }

    fun updateInput(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun analyze() {
        val text = _uiState.value.inputText.trim()
        if (text.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { translatorRepository.analyzeText(text, _uiState.value.targetLang) }
                .onSuccess { res ->
                    _uiState.update { it.copy(isLoading = false, analysis = res) }
                }
                .onFailure { err ->
                    val errText = err.message?.takeIf { it.isNotBlank() }?.let { UiText.Dynamic(it) }
                        ?: UiText.Resource(R.string.ai_analysis_failed)
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = errText)
                    }
                }
        }
    }

    fun pronounce(word: String) {
        if (word.isNotBlank()) ttsManager.speakPreview(word)
    }

    fun saveVocab(entry: DictionaryEntry) {
        viewModelScope.launch {
            appPrefsDataStore.saveVocabEntry(entry)
            _uiState.update { it.copy(savedNotice = UiText.Resource(R.string.ai_saved_vocab_notice, entry.word)) }
        }
    }

    fun consumeNotice() {
        _uiState.update { it.copy(savedNotice = null) }
    }
}
