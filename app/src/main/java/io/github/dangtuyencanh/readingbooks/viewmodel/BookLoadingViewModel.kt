package io.github.dangtuyencanh.readingbooks.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookEntity
import io.github.dangtuyencanh.readingbooks.data.repository.BookRepository
import io.github.dangtuyencanh.readingbooks.utils.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BookLoadingUiState(
    val book: BookEntity? = null,
    val isReady: Boolean = false,
    val errorMessage: UiText? = null
)

@HiltViewModel
class BookLoadingViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val bookRepository: BookRepository
) : ViewModel() {

    val bookId: Int = savedStateHandle.get<Int>("bookId") ?: 0
    val targetChapterIndex: Int = savedStateHandle.get<Int>("chapterIndex") ?: -1
    val targetParagraphIndex: Int = savedStateHandle.get<Int>("paragraphIndex") ?: -1

    private val _uiState = MutableStateFlow(BookLoadingUiState())
    val uiState: StateFlow<BookLoadingUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, isReady = false) }
            val entity = bookRepository.getBookById(bookId)
            _uiState.update { it.copy(book = entity) }
            runCatching { bookRepository.loadBookContent(bookId) }
                .onSuccess {
                    _uiState.update { it.copy(isReady = true) }
                }
                .onFailure { err ->
                    val errText = err.message?.takeIf { it.isNotBlank() }?.let { UiText.Dynamic(it) }
                        ?: UiText.Resource(R.string.reader_parse_failed)
                    _uiState.update { it.copy(errorMessage = errText) }
                }
        }
    }
}
