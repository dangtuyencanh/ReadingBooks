package io.github.dangtuyencanh.readingbooks.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.datastore.TtsPreferencesDataStore
import io.github.dangtuyencanh.readingbooks.data.local.datastore.TtsPrefs
import io.github.dangtuyencanh.readingbooks.data.repository.AudiobookRepository
import io.github.dangtuyencanh.readingbooks.data.repository.BookRepository
import io.github.dangtuyencanh.readingbooks.domain.model.BookContent
import io.github.dangtuyencanh.readingbooks.service.audio.AudiobookPlaybackState
import io.github.dangtuyencanh.readingbooks.service.audio.GlobalAudioController
import io.github.dangtuyencanh.readingbooks.service.tts.TtsPosition
import io.github.dangtuyencanh.readingbooks.service.tts.TtsUiState
import io.github.dangtuyencanh.readingbooks.utils.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AudioPlayerUiState(
    val isTtsMode: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: UiText? = null,
    val bookContent: BookContent? = null,
    val audiobookState: AudiobookPlaybackState = AudiobookPlaybackState(),
    val ttsState: TtsUiState = TtsUiState(),
    val ttsPrefs: TtsPrefs = TtsPrefs()
)

@HiltViewModel
class AudioPlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val bookRepository: BookRepository,
    private val audiobookRepository: AudiobookRepository,
    private val ttsPrefsDataStore: TtsPreferencesDataStore,
    private val audioController: GlobalAudioController
) : ViewModel() {

    private val bookId: Int = savedStateHandle.get<Int>("bookId") ?: 0
    private val audiobookId: Long = savedStateHandle.get<Long>("audiobookId") ?: -1L
    private val startTts: Boolean = savedStateHandle.get<Boolean>("startTts") ?: false

    private val localMeta = MutableStateFlow(Triple(bookId > 0, false, null as UiText?))
    private val loadedBook = MutableStateFlow<BookContent?>(null)

    val uiState: StateFlow<AudioPlayerUiState> = combine(
        localMeta,
        loadedBook,
        audioController.audiobookState,
        audioController.ttsManager.state,
        ttsPrefsDataStore.ttsPrefsFlow
    ) { (isTts, loading, err), book, ab, tts, ttsPrefs ->
        AudioPlayerUiState(
            isTtsMode = isTts,
            isLoading = loading,
            errorMessage = err,
            bookContent = book,
            audiobookState = ab,
            ttsState = tts,
            ttsPrefs = ttsPrefs
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AudioPlayerUiState(isTtsMode = bookId > 0))

    init {
        if (bookId > 0) {
            loadBookForTts()
        } else if (audiobookId > 0L) {
            loadAudiobook()
        }
    }

    private fun loadBookForTts() {
        viewModelScope.launch {
            localMeta.value = Triple(true, true, null)
            runCatching { bookRepository.loadBookContent(bookId) }
                .onSuccess { content ->
                    loadedBook.value = content
                    localMeta.value = Triple(true, false, null)
                    val active = audioController.ttsManager.state.value
                    if (startTts || active.bookId != bookId) {
                        val prog = bookRepository.getProgress(bookId)
                        audioController.startTts(
                            book = content,
                            chapterIndex = prog?.chapterIndex ?: 0,
                            paragraphIndex = prog?.paragraphIndex ?: 0,
                            sentenceIndex = prog?.sentenceIndex ?: 0
                        )
                    }
                }
                .onFailure { err ->
                    val errText = err.message?.takeIf { it.isNotBlank() }?.let { UiText.Dynamic(it) }
                        ?: UiText.Resource(R.string.reader_load_failed)
                    localMeta.value = Triple(true, false, errText)
                }
        }
    }

    private fun loadAudiobook() {
        viewModelScope.launch {
            localMeta.value = Triple(false, true, null)
            val entity = audiobookRepository.getById(audiobookId)
            if (entity == null) {
                localMeta.value = Triple(false, false, UiText.Resource(R.string.audio_not_found))
            } else {
                localMeta.value = Triple(false, false, null)
                audioController.playAudiobook(entity)
            }
        }
    }

    fun togglePlayPause() = audioController.togglePlayPause()
    fun seekAudiobookTo(ms: Long) = audioController.seekAudiobookTo(ms)
    fun seekAudiobookBy(deltaMs: Long) = audioController.seekAudiobookBy(deltaMs)
    fun setAudiobookSpeed(speed: Float) = audioController.setAudiobookSpeed(speed)
    fun setAudiobookSleepTimer(minutes: Int?) = audioController.setAudiobookSleepTimer(minutes)

    fun ttsNextSentence() = audioController.ttsManager.nextSentence()
    fun ttsPrevSentence() = audioController.ttsManager.previousSentence()
    fun ttsNextChapter() = audioController.ttsManager.nextChapter()
    fun ttsPrevChapter() = audioController.ttsManager.previousChapter()
    fun ttsJumpTo(ch: Int, para: Int, sent: Int = 0) =
        audioController.ttsManager.jumpTo(TtsPosition(ch, para, sent), autoPlay = true)
    fun setTtsSleepTimer(minutes: Int?) = audioController.ttsManager.setSleepTimerMinutes(minutes)
    fun setTtsStopEndChapter(enabled: Boolean) = audioController.ttsManager.setStopAtEndOfChapter(enabled)
    fun refreshTts() = audioController.ttsManager.refreshEnginesAndVoices()
    fun previewTts(sample: String) = audioController.ttsManager.speakPreview(sample)

    fun setTtsEngine(pkg: String?) { viewModelScope.launch { ttsPrefsDataStore.setEngine(pkg) } }
    fun setTtsVoice(name: String?) { viewModelScope.launch { ttsPrefsDataStore.setVoice(name) } }
    fun toggleFavoriteVoice(name: String) { viewModelScope.launch { ttsPrefsDataStore.toggleFavoriteVoice(name) } }
    fun setTtsSpeedPitch(speed: Float, pitch: Float) {
        viewModelScope.launch { ttsPrefsDataStore.setSpeedAndPitch(speed, pitch) }
    }
    fun addPronunciationRule(src: String, dst: String) {
        viewModelScope.launch { ttsPrefsDataStore.upsertPronunciationRule(src, dst) }
    }
    fun removePronunciationRule(src: String) {
        viewModelScope.launch { ttsPrefsDataStore.removePronunciationRule(src) }
    }
}
