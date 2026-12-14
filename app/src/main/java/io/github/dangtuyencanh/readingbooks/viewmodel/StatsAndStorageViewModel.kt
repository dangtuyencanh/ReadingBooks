package io.github.dangtuyencanh.readingbooks.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.ReadingTimePerDay
import io.github.dangtuyencanh.readingbooks.data.repository.BookRepository
import io.github.dangtuyencanh.readingbooks.utils.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StatsStorageUiState(
    val books: List<BookEntity> = emptyList(),
    val historyItems: List<BookWithProgress> = emptyList(),
    val dailyTimes: List<ReadingTimePerDay> = emptyList(),
    val todayDurationMs: Long = 0L,
    val totalStorageBytes: Long = 0L,
    val statusMessage: UiText? = null
)

@HiltViewModel
class StatsAndStorageViewModel @Inject constructor(
    private val bookRepository: BookRepository
) : ViewModel() {

    private val refreshTrigger = MutableStateFlow(0)
    private val statusMsg = MutableStateFlow<UiText?>(null)

    val uiState: StateFlow<StatsStorageUiState> = combine(
        bookRepository.observeAllBooks(),
        bookRepository.observeAllProgress(),
        bookRepository.observeReadingTimePerDay(),
        bookRepository.observeTodayDurationMs(),
        combine(refreshTrigger, statusMsg) { a, b -> a to b }
    ) { books, progressList, daily, todayMs, (_, msg) ->
        val bookMap = books.associateBy { it.bookId }
        val history = progressList
            .sortedByDescending { it.updatedAt }
            .mapNotNull { prog -> bookMap[prog.bookId]?.let { BookWithProgress(it, prog) } }

        StatsStorageUiState(
            books = books,
            historyItems = history,
            dailyTimes = daily,
            todayDurationMs = todayMs ?: 0L,
            totalStorageBytes = bookRepository.getTotalStorageBytes(),
            statusMessage = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsStorageUiState())

    fun clearParsedCache() {
        bookRepository.clearParsedCache()
        refreshTrigger.value++
        statusMsg.value = UiText.Resource(R.string.storage_cache_cleared)
    }

    fun deleteBook(bookId: Int) {
        viewModelScope.launch {
            bookRepository.deleteBookCompletely(bookId)
            refreshTrigger.value++
            statusMsg.value = UiText.Resource(R.string.storage_book_deleted)
        }
    }

    fun consumeMessage() {
        statusMsg.value = null
    }
}
