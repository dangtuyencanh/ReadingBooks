package io.github.dangtuyencanh.readingbooks.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.LocalAudiobookEntity
import io.github.dangtuyencanh.readingbooks.data.repository.AudiobookRepository
import io.github.dangtuyencanh.readingbooks.data.repository.BookRepository
import io.github.dangtuyencanh.readingbooks.utils.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AudioLibraryUiState(
    val audiobooks: List<LocalAudiobookEntity> = emptyList(),
    val ttsBooks: List<BookEntity> = emptyList(),
    val isImporting: Boolean = false,
    val message: UiText? = null
)

@HiltViewModel
class AudioLibraryViewModel @Inject constructor(
    private val audiobookRepository: AudiobookRepository,
    bookRepository: BookRepository
) : ViewModel() {

    private val importStatus = MutableStateFlow(Pair(false, null as UiText?))

    val uiState: StateFlow<AudioLibraryUiState> = combine(
        audiobookRepository.observeAll(),
        bookRepository.observeAllBooks(),
        importStatus
    ) { audiobooks, books, (importing, msg) ->
        AudioLibraryUiState(
            audiobooks = audiobooks,
            ttsBooks = books,
            isImporting = importing,
            message = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AudioLibraryUiState())

    fun importAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            importStatus.value = true to null
            var count = 0
            var lastErr: String? = null
            for (uri in uris) {
                runCatching { audiobookRepository.importAudiobook(uri) }
                    .onSuccess { count++ }
                    .onFailure { lastErr = it.message }
            }
            val msg: UiText = when {
                count > 0 -> UiText.Plural(R.plurals.audio_import_success, count, count)
                !lastErr.isNullOrBlank() -> UiText.Dynamic(lastErr)
                else -> UiText.Resource(R.string.audio_import_failed)
            }
            importStatus.value = false to msg
        }
    }

    fun deleteAudiobook(entity: LocalAudiobookEntity) {
        viewModelScope.launch { audiobookRepository.deleteAudiobook(entity) }
    }

    fun consumeMessage() {
        importStatus.update { it.first to null }
    }
}
