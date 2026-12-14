package io.github.dangtuyencanh.readingbooks.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.remote.opds.OpdsClient
import io.github.dangtuyencanh.readingbooks.data.repository.BookRepository
import io.github.dangtuyencanh.readingbooks.domain.model.OpdsEntry
import io.github.dangtuyencanh.readingbooks.domain.model.OpdsFeed
import io.github.dangtuyencanh.readingbooks.utils.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OpdsUiState(
    val customUrlInput: String = "",
    val currentFeed: OpdsFeed? = null,
    val historyStack: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val downloadingEntryId: String? = null,
    val downloadProgress: Float = 0f,
    val errorMessage: UiText? = null,
    val snackbarMessage: UiText? = null
)

@HiltViewModel
class OpdsBrowserViewModel @Inject constructor(
    private val opdsClient: OpdsClient,
    private val bookRepository: BookRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(OpdsUiState())
    val uiState: StateFlow<OpdsUiState> = _uiState.asStateFlow()

    fun updateCustomUrl(url: String) {
        _uiState.update { it.copy(customUrlInput = url) }
    }

    fun openFeed(url: String, pushHistory: Boolean = true) {
        val clean = url.trim()
        if (clean.isEmpty()) return
        val normalized = if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "https://$clean"

        viewModelScope.launch {
            val prevUrl = _uiState.value.currentFeed?.feedUrl
            val newStack = if (pushHistory && !prevUrl.isNullOrBlank()) {
                _uiState.value.historyStack + prevUrl
            } else {
                _uiState.value.historyStack
            }
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    customUrlInput = normalized,
                    historyStack = newStack
                )
            }
            runCatching { opdsClient.fetchFeed(normalized) }
                .onSuccess { feed ->
                    _uiState.update { it.copy(isLoading = false, currentFeed = feed) }
                }
                .onFailure { err ->
                    val errText = err.message?.takeIf { it.isNotBlank() }?.let { UiText.Dynamic(it) }
                        ?: UiText.Resource(R.string.opds_load_failed)
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = errText)
                    }
                }
        }
    }

    fun goBackFeed(): Boolean {
        val stack = _uiState.value.historyStack
        if (stack.isEmpty()) {
            if (_uiState.value.currentFeed != null) {
                _uiState.update { it.copy(currentFeed = null, errorMessage = null) }
                return true
            }
            return false
        }
        val prev = stack.last()
        _uiState.update { it.copy(historyStack = stack.dropLast(1)) }
        openFeed(prev, pushHistory = false)
        return true
    }

    fun downloadAndImport(entry: OpdsEntry) {
        val downloadUrl = entry.acquisitionEpubUrl ?: return
        if (_uiState.value.downloadingEntryId != null) return

        viewModelScope.launch {
            _uiState.update { it.copy(downloadingEntryId = entry.id, downloadProgress = 0f) }
            runCatching {
                val (tempFile, fileName) = opdsClient.downloadBookToTemp(
                    url = downloadUrl,
                    suggestedName = entry.title,
                    onProgress = { pct -> _uiState.update { it.copy(downloadProgress = pct) } }
                )
                try {
                    bookRepository.importDownloadedBook(tempFile, fileName)
                } finally {
                    tempFile.delete()
                }
            }.onSuccess { result ->
                val msg = if (result.alreadyExisted) {
                    UiText.Resource(R.string.opds_download_exists, result.book.title)
                } else {
                    UiText.Resource(R.string.opds_download_success, result.book.title)
                }
                _uiState.update {
                    it.copy(downloadingEntryId = null, downloadProgress = 0f, snackbarMessage = msg)
                }
            }.onFailure { err ->
                val errText = err.message?.takeIf { it.isNotBlank() }?.let { UiText.Dynamic(it) }
                    ?: UiText.Resource(R.string.opds_download_failed)
                _uiState.update {
                    it.copy(
                        downloadingEntryId = null,
                        downloadProgress = 0f,
                        snackbarMessage = errText
                    )
                }
            }
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }
}
