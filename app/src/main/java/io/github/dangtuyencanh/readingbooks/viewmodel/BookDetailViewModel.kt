package io.github.dangtuyencanh.readingbooks.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookmarkEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.HighlightEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.ReadingProgressEntity
import io.github.dangtuyencanh.readingbooks.data.repository.AnnotationRepository
import io.github.dangtuyencanh.readingbooks.data.repository.BookRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BookDetailUiState(
    val book: BookEntity? = null,
    val progress: ReadingProgressEntity? = null,
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val highlights: List<HighlightEntity> = emptyList()
)

@HiltViewModel
class BookDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val bookRepository: BookRepository,
    annotationRepository: AnnotationRepository
) : ViewModel() {

    private val bookId: Int = savedStateHandle.get<Int>("bookId") ?: 0

    init {
        if (bookId > 0) {
            bookRepository.prewarmBookInBackground(bookId)
        }
    }

    val uiState: StateFlow<BookDetailUiState> = combine(
        bookRepository.observeBook(bookId),
        bookRepository.observeProgress(bookId),
        annotationRepository.observeBookmarks(bookId),
        annotationRepository.observeHighlights(bookId)
    ) { book, progress, bookmarks, highlights ->
        BookDetailUiState(
            book = book,
            progress = progress,
            bookmarks = bookmarks,
            highlights = highlights
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BookDetailUiState())

    fun toggleFavorite() {
        val book = uiState.value.book ?: return
        viewModelScope.launch { bookRepository.toggleFavorite(book.bookId, book.isFavorite) }
    }

    fun deleteBook(onDeleted: () -> Unit) {
        viewModelScope.launch {
            bookRepository.deleteBookCompletely(bookId)
            onDeleted()
        }
    }
}
