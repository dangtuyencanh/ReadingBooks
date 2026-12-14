package io.github.dangtuyencanh.readingbooks.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.datastore.AppPreferencesDataStore
import io.github.dangtuyencanh.readingbooks.data.local.datastore.LibraryPreferencesDataStore
import io.github.dangtuyencanh.readingbooks.data.local.datastore.LibraryPrefs
import io.github.dangtuyencanh.readingbooks.data.local.datastore.LibrarySortOption
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.ReadingProgressEntity
import io.github.dangtuyencanh.readingbooks.data.repository.BookRepository
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.utils.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LibraryFilterTab { ALL, READING, UNREAD, FINISHED, FAVORITES, SERIES }

data class BookWithProgress(
    val book: BookEntity,
    val progress: ReadingProgressEntity?
) {
    val progressPercent: Float get() = progress?.progressPercent ?: 0f
    val lastReadAt: Long get() = progress?.updatedAt ?: 0L
}

sealed interface LibraryListItem {
    data class SingleBook(val item: BookWithProgress) : LibraryListItem
    data class SeriesGroup(val seriesName: String, val books: List<BookWithProgress>) : LibraryListItem
}

data class LibraryFilterState(
    val query: String = "",
    val selectedTab: LibraryFilterTab = LibraryFilterTab.ALL,
    val selectedFormat: BookFileFormat? = null,
    val selectedGenre: String? = null
)

data class LibraryUiState(
    val allBookCount: Int = 0,
    val continueReadingBook: BookWithProgress? = null,
    val items: List<LibraryListItem> = emptyList(),
    val availableGenres: List<String> = emptyList(),
    val filter: LibraryFilterState = LibraryFilterState(),
    val prefs: LibraryPrefs = LibraryPrefs(),
    val searchHistory: List<String> = emptyList(),
    val isImporting: Boolean = false,
    val snackbarMessage: UiText? = null
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val bookRepository: BookRepository,
    private val libraryPrefsDataStore: LibraryPreferencesDataStore,
    private val appPrefsDataStore: AppPreferencesDataStore
) : ViewModel() {

    private val filterState = MutableStateFlow(LibraryFilterState())
    private val transientState = MutableStateFlow(Pair(false, null as UiText?))

    val uiState: StateFlow<LibraryUiState> = combine(
        bookRepository.observeAllBooks(),
        bookRepository.observeAllProgress(),
        libraryPrefsDataStore.libraryPrefsFlow,
        appPrefsDataStore.appPrefsFlow,
        combine(filterState, transientState) { f, t -> f to t }
    ) { books, progressList, libPrefs, appPrefs, (filter, transient) ->
        val progressMap = progressList.associateBy { it.bookId }
        val combined = books.map { b -> BookWithProgress(b, progressMap[b.bookId]) }

        val continueBook = combined
            .filter { it.progress != null && it.progressPercent < 99f }
            .maxByOrNull { it.lastReadAt }
            ?: combined.filter { it.progress != null }.maxByOrNull { it.lastReadAt }

        val genres = books
            .flatMap { it.categoryName.split(',') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()

        val filtered = combined.filter { bp ->
            val b = bp.book
            val matchesQuery = filter.query.isBlank() ||
                b.title.contains(filter.query, ignoreCase = true) ||
                b.author.contains(filter.query, ignoreCase = true) ||
                b.categoryName.contains(filter.query, ignoreCase = true) ||
                (b.seriesName?.contains(filter.query, ignoreCase = true) == true)

            val matchesTab = when (filter.selectedTab) {
                LibraryFilterTab.ALL -> true
                LibraryFilterTab.READING -> bp.progressPercent in 0.1f..98.9f
                LibraryFilterTab.UNREAD -> bp.progress == null || bp.progressPercent < 0.1f
                LibraryFilterTab.FINISHED -> bp.progressPercent >= 99f
                LibraryFilterTab.FAVORITES -> b.isFavorite
                LibraryFilterTab.SERIES -> !b.seriesName.isNullOrBlank()
            }

            val matchesFormat = filter.selectedFormat == null ||
                b.fileFormat.equals(filter.selectedFormat.code, ignoreCase = true)

            val matchesGenre = filter.selectedGenre.isNullOrBlank() ||
                b.categoryName.contains(filter.selectedGenre, ignoreCase = true)

            matchesQuery && matchesTab && matchesFormat && matchesGenre
        }

        val sorted = when (libPrefs.sortOption) {
            LibrarySortOption.NEWEST -> filtered.sortedByDescending { it.book.addedAt }
            LibrarySortOption.OLDEST -> filtered.sortedBy { it.book.addedAt }
            LibrarySortOption.TITLE_AZ -> filtered.sortedBy { it.book.title.lowercase() }
            LibrarySortOption.AUTHOR_AZ -> filtered.sortedBy { it.book.author.lowercase() }
            LibrarySortOption.RECENT_READ -> filtered.sortedByDescending { it.lastReadAt }
        }

        val displayItems = if (filter.selectedTab == LibraryFilterTab.SERIES ||
            (filter.selectedTab == LibraryFilterTab.ALL && filter.query.isBlank() && filter.selectedFormat == null)
        ) {
            groupSeriesItems(sorted)
        } else {
            sorted.map { LibraryListItem.SingleBook(it) }
        }

        LibraryUiState(
            allBookCount = books.size,
            continueReadingBook = continueBook,
            items = displayItems,
            availableGenres = genres,
            filter = filter,
            prefs = libPrefs,
            searchHistory = appPrefs.searchHistory,
            isImporting = transient.first,
            snackbarMessage = transient.second
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    private fun groupSeriesItems(sorted: List<BookWithProgress>): List<LibraryListItem> {
        val bySeries = sorted.filter { !it.book.seriesName.isNullOrBlank() }
            .groupBy { it.book.seriesName!!.trim() }
        val emittedSeries = mutableSetOf<String>()
        val result = mutableListOf<LibraryListItem>()

        for (bp in sorted) {
            val sName = bp.book.seriesName?.trim()
            if (!sName.isNullOrBlank() && (bySeries[sName]?.size ?: 0) >= 2) {
                if (emittedSeries.add(sName)) {
                    val groupBooks = bySeries[sName]!!.sortedBy { it.book.seriesIndex ?: Int.MAX_VALUE }
                    result.add(LibraryListItem.SeriesGroup(sName, groupBooks))
                }
            } else {
                result.add(LibraryListItem.SingleBook(bp))
            }
        }
        return result
    }

    fun updateSearchQuery(query: String) {
        filterState.update { it.copy(query = query) }
    }

    fun submitSearchQuery(query: String) {
        filterState.update { it.copy(query = query) }
        if (query.isNotBlank()) {
            viewModelScope.launch { appPrefsDataStore.addSearchQuery(query) }
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { appPrefsDataStore.clearSearchHistory() }
    }

    fun selectTab(tab: LibraryFilterTab) {
        filterState.update { it.copy(selectedTab = tab) }
    }

    fun selectFormat(format: BookFileFormat?) {
        filterState.update { it.copy(selectedFormat = format) }
    }

    fun selectGenre(genre: String?) {
        filterState.update { it.copy(selectedGenre = genre) }
    }

    fun resetFilters() {
        filterState.value = LibraryFilterState()
    }

    fun setGridMode(isGrid: Boolean) {
        viewModelScope.launch { libraryPrefsDataStore.setGridMode(isGrid) }
    }

    fun setShowProgress(show: Boolean) {
        viewModelScope.launch { libraryPrefsDataStore.setShowProgress(show) }
    }

    fun setAutoHideBars(autoHide: Boolean) {
        viewModelScope.launch { libraryPrefsDataStore.setAutoHideBars(autoHide) }
    }

    fun setSortOption(option: LibrarySortOption) {
        viewModelScope.launch { libraryPrefsDataStore.setSortOption(option) }
    }

    fun toggleFavorite(book: BookEntity) {
        viewModelScope.launch { bookRepository.toggleFavorite(book.bookId, book.isFavorite) }
    }

    fun deleteBook(bookId: Int) {
        viewModelScope.launch {
            runCatching { bookRepository.deleteBookCompletely(bookId) }
                .onSuccess { showMessage(UiText.Resource(R.string.library_delete_success)) }
                .onFailure {
                    val err = it.message?.takeIf { m -> m.isNotBlank() }?.let { m -> UiText.Dynamic(m) }
                        ?: UiText.Resource(R.string.library_delete_failed)
                    showMessage(err)
                }
        }
    }

    fun importBooks(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            transientState.update { true to null }
            var imported = 0
            var duplicates = 0
            var lastErr: String? = null
            for (uri in uris) {
                runCatching { bookRepository.importBook(uri) }
                    .onSuccess { res ->
                        if (res.alreadyExisted) duplicates++ else imported++
                    }
                    .onFailure { err ->
                        lastErr = err.message
                    }
            }
            val msg: UiText = when {
                imported > 0 && duplicates > 0 -> UiText.Plural(R.plurals.library_import_batch_mixed, imported, imported, duplicates)
                imported > 0 -> UiText.Plural(R.plurals.library_import_batch_success, imported, imported)
                duplicates > 0 -> UiText.Resource(R.string.library_import_batch_duplicate)
                !lastErr.isNullOrBlank() -> UiText.Dynamic(lastErr)
                else -> UiText.Resource(R.string.library_import_generic_failed)
            }
            transientState.update { false to msg }
        }
    }

    fun consumeSnackbar() {
        transientState.update { it.first to null }
    }

    private fun showMessage(msg: UiText) {
        transientState.update { it.first to msg }
    }
}
