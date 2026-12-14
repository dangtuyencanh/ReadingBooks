package io.github.dangtuyencanh.readingbooks.viewmodel

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.datastore.ReaderPreferencesDataStore
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.AiChatMessageEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookmarkEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.CustomFontEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.HighlightEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.ReadingProgressEntity
import io.github.dangtuyencanh.readingbooks.data.remote.ai.ChapterOverlayTranslator
import io.github.dangtuyencanh.readingbooks.data.remote.ai.TranslatorRepository
import io.github.dangtuyencanh.readingbooks.data.repository.AnnotationRepository
import io.github.dangtuyencanh.readingbooks.data.repository.BookRepository
import io.github.dangtuyencanh.readingbooks.data.repository.FontsRepository
import io.github.dangtuyencanh.readingbooks.domain.model.BookContent
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.domain.model.Chapter
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.domain.model.ReaderStyleConfig
import io.github.dangtuyencanh.readingbooks.service.audio.GlobalAudioController
import io.github.dangtuyencanh.readingbooks.service.tts.TtsUiState
import io.github.dangtuyencanh.readingbooks.utils.UiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class BookSearchHit(
    val chapterIndex: Int,
    val chapterTitle: String,
    val paragraphIndex: Int,
    val snippet: String
)

data class ReaderCoreState(
    val isLoading: Boolean = true,
    val errorMessage: UiText? = null,
    val bookContent: BookContent? = null,
    val bookStoragePath: String? = null,
    val currentChapterIndex: Int = 0,
    val currentParagraphIndex: Int = 0,
    val openChapterAtEnd: Boolean = false,
    val scrollRequestToken: Int = 0,
    val isChromeVisible: Boolean = true,
    val isAutoScrolling: Boolean = false,
    val isOverlayEnabled: Boolean = false,
    val isOverlayTranslating: Boolean = false,
    val overlayTranslatedCount: Int = 0,
    val overlayTotalCount: Int = 0,
    val overlayTranslations: Map<Int, String> = emptyMap(),
    val searchHits: List<BookSearchHit> = emptyList(),
    val isAiThinking: Boolean = false,
    val snackbarMessage: UiText? = null
)

data class ReaderUiState(
    val core: ReaderCoreState = ReaderCoreState(),
    val styleConfig: ReaderStyleConfig = ReaderStyleConfig(),
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val highlights: List<HighlightEntity> = emptyList(),
    val customFonts: List<CustomFontEntity> = emptyList(),
    val aiChatMessages: List<AiChatMessageEntity> = emptyList(),
    val ttsState: TtsUiState = TtsUiState()
) {
    val currentChapter: Chapter?
        get() = core.bookContent?.chapters?.getOrNull(core.currentChapterIndex)

    val chapterHighlights: List<HighlightEntity>
        get() = highlights.filter { it.chapterIndex == core.currentChapterIndex }

    val isCurrentPositionBookmarked: Boolean
        get() = bookmarks.any {
            it.chapterIndex == core.currentChapterIndex && it.paragraphIndex == core.currentParagraphIndex
        }
}

@HiltViewModel
class ReaderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val bookRepository: BookRepository,
    private val annotationRepository: AnnotationRepository,
    private val fontsRepository: FontsRepository,
    private val readerPrefs: ReaderPreferencesDataStore,
    private val chapterOverlayTranslator: ChapterOverlayTranslator,
    private val translatorRepository: TranslatorRepository,
    private val audioController: GlobalAudioController
) : ViewModel() {

    val bookId: Int = savedStateHandle.get<Int>("bookId") ?: 0
    private val navChapterIndex: Int = savedStateHandle.get<Int>("chapterIndex") ?: -1
    private val navParagraphIndex: Int = savedStateHandle.get<Int>("paragraphIndex") ?: -1

    private val coreState = MutableStateFlow(ReaderCoreState())
    private var overlayJob: Job? = null
    private var overlayPrefetchJob: Job? = null
    private var sessionStartMs: Long = System.currentTimeMillis()
    private var chaptersReadCount: Int = 0

    private val secondaryFlows = combine(
        annotationRepository.observeBookmarks(bookId),
        annotationRepository.observeHighlights(bookId),
        fontsRepository.observeAllFonts(),
        annotationRepository.observeAiChat(bookId)
    ) { bms, hls, fonts, chats ->
        Quad(bms, hls, fonts, chats)
    }

    val uiState: StateFlow<ReaderUiState> = combine(
        coreState,
        readerPrefs.styleConfigFlow,
        secondaryFlows,
        audioController.ttsManager.state
    ) { core, style, sec, tts ->
        ReaderUiState(
            core = core,
            styleConfig = style,
            bookmarks = sec.first,
            highlights = sec.second,
            customFonts = sec.third,
            aiChatMessages = sec.fourth,
            ttsState = tts
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReaderUiState())

    init {
        loadBook()
        viewModelScope.launch {
            readerPrefs.styleConfigFlow
                .map { it.overlayTargetLang }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    if (coreState.value.isOverlayEnabled) {
                        runOverlayTranslationForCurrentChapter()
                    }
                }
        }
    }

    fun reloadBook() = loadBook()

    private fun loadBook() {
        viewModelScope.launch {
            coreState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { bookRepository.loadBookContent(bookId) }
                .onSuccess { content ->
                    if (content.chapters.isEmpty()) {
                        coreState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = UiText.Resource(R.string.reader_no_chapters_found)
                            )
                        }
                        return@onSuccess
                    }
                    val bookEntity = bookRepository.getBookById(bookId)
                    val saved = bookRepository.getProgress(bookId)
                    val maxCh = (content.chapters.size - 1).coerceAtLeast(0)
                    val ch = if (navChapterIndex >= 0) navChapterIndex.coerceIn(0, maxCh)
                    else (saved?.chapterIndex ?: 0).coerceIn(0, maxCh)
                    val maxPara = (content.chapters.getOrNull(ch)?.paragraphs?.size ?: 1) - 1
                    val para = if (navParagraphIndex >= 0) navParagraphIndex.coerceIn(0, maxPara.coerceAtLeast(0))
                    else (saved?.paragraphIndex ?: 0).coerceIn(0, maxPara.coerceAtLeast(0))

                    sessionStartMs = System.currentTimeMillis()
                    coreState.update {
                        it.copy(
                            isLoading = false,
                            bookContent = content,
                            bookStoragePath = bookEntity?.storagePath,
                            currentChapterIndex = ch,
                            currentParagraphIndex = para
                        )
                    }
                    persistProgress(content, ch, para)
                }
                .onFailure { err ->
                    val errText = err.message?.takeIf { it.isNotBlank() }?.let { UiText.Dynamic(it) }
                        ?: UiText.Resource(R.string.reader_load_failed)
                    coreState.update { it.copy(isLoading = false, errorMessage = errText) }
                }
        }
    }

    fun toggleChrome() {
        coreState.update { it.copy(isChromeVisible = !it.isChromeVisible) }
    }

    fun showChrome() {
        coreState.update { if (!it.isChromeVisible) it.copy(isChromeVisible = true) else it }
    }

    fun hideChrome() {
        coreState.update { if (it.isChromeVisible) it.copy(isChromeVisible = false) else it }
    }

    fun toggleAutoScroll() {
        val style = uiState.value.styleConfig
        val isPdfOriginal = coreState.value.bookContent?.fileFormat == BookFileFormat.PDF && style.pdfOriginalPageMode
        if (style.paginatedMode || isPdfOriginal) {
            coreState.update { it.copy(isAutoScrolling = false) }
            return
        }
        coreState.update {
            val next = !it.isAutoScrolling
            it.copy(
                isAutoScrolling = next,
                isChromeVisible = if (next) false else it.isChromeVisible
            )
        }
    }

    fun stopAutoScroll() {
        coreState.update { it.copy(isAutoScrolling = false) }
    }

    fun updateStyle(transform: (ReaderStyleConfig) -> ReaderStyleConfig) {
        viewModelScope.launch {
            readerPrefs.update { old ->
                val next = transform(old)
                val isPdfOriginal = coreState.value.bookContent?.fileFormat == BookFileFormat.PDF && next.pdfOriginalPageMode
                if (next.paginatedMode || isPdfOriginal) {
                    coreState.update { it.copy(isAutoScrolling = false) }
                }
                next
            }
        }
    }

    fun goToChapter(chapterIndex: Int, paragraphIndex: Int = 0, openAtEnd: Boolean = false) {
        val book = coreState.value.bookContent ?: return
        if (book.chapters.isEmpty()) return
        val clampedCh = chapterIndex.coerceIn(0, book.chapters.lastIndex)
        val maxPara = (book.chapters[clampedCh].paragraphs.size - 1).coerceAtLeast(0)
        val clampedPara = paragraphIndex.coerceIn(0, maxPara)

        if (clampedCh != coreState.value.currentChapterIndex) chaptersReadCount++
        overlayJob?.cancel()
        overlayPrefetchJob?.cancel()
        coreState.update {
            it.copy(
                currentChapterIndex = clampedCh,
                currentParagraphIndex = clampedPara,
                openChapterAtEnd = openAtEnd,
                scrollRequestToken = it.scrollRequestToken + 1,
                overlayTranslations = emptyMap(),
                isOverlayTranslating = false,
                overlayTranslatedCount = 0,
                overlayTotalCount = 0
            )
        }
        persistProgress(book, clampedCh, clampedPara)
        if (coreState.value.isOverlayEnabled) {
            runOverlayTranslationForCurrentChapter()
        }
    }

    fun nextChapter() {
        val book = coreState.value.bookContent ?: return
        val next = coreState.value.currentChapterIndex + 1
        if (next < book.chapters.size) goToChapter(next, 0, openAtEnd = false)
    }

    fun previousChapter(openAtEnd: Boolean = false) {
        val book = coreState.value.bookContent ?: return
        val prev = coreState.value.currentChapterIndex - 1
        if (prev >= 0) {
            val targetPara = if (openAtEnd) {
                (book.chapters[prev].paragraphs.size - 1).coerceAtLeast(0)
            } else {
                0
            }
            goToChapter(prev, targetPara, openAtEnd = openAtEnd)
        }
    }

    fun onVisibleParagraphChanged(paragraphIndex: Int) {
        val book = coreState.value.bookContent ?: return
        val ch = coreState.value.currentChapterIndex
        if (paragraphIndex == coreState.value.currentParagraphIndex && !coreState.value.openChapterAtEnd) return
        coreState.update { it.copy(currentParagraphIndex = paragraphIndex, openChapterAtEnd = false) }
        persistProgress(book, ch, paragraphIndex)
    }

    fun onPdfPageChanged(pageIndex: Int, totalPages: Int) {
        val book = coreState.value.bookContent ?: return
        if (totalPages <= 0 || book.chapters.isEmpty()) return
        val approxCh = ((pageIndex.toFloat() / totalPages) * book.chapters.size)
            .toInt()
            .coerceIn(0, book.chapters.lastIndex)
        val pct = (((pageIndex + 1).toFloat() / totalPages) * 100f).coerceIn(0f, 100f)
        coreState.update {
            it.copy(
                currentChapterIndex = approxCh,
                currentParagraphIndex = 0
            )
        }
        val chTitle = book.chapters.getOrNull(approxCh)?.title.orEmpty()
        viewModelScope.launch(Dispatchers.IO) {
            bookRepository.saveProgress(
                ReadingProgressEntity(
                    bookId = bookId,
                    chapterIndex = approxCh,
                    paragraphIndex = 0,
                    progressPercent = pct,
                    chapterTitle = chTitle
                )
            )
        }
    }

    fun notifyLinkNotFound() {
        showMessage(UiText.Resource(R.string.reader_link_not_found))
    }

    fun toggleBookmarkAt(paragraphIndex: Int? = null) {
        val book = coreState.value.bookContent ?: return
        val chIdx = coreState.value.currentChapterIndex
        val ch = book.chapters.getOrNull(chIdx) ?: return
        val pIdx = paragraphIndex ?: coreState.value.currentParagraphIndex
        val snippet = ch.paragraphs.getOrNull(pIdx)?.fullText.orEmpty()
        viewModelScope.launch {
            val added = annotationRepository.toggleBookmark(bookId, chIdx, pIdx, ch.title, snippet)
            showMessage(
                UiText.Resource(
                    if (added) R.string.reader_snackbar_bookmark_added
                    else R.string.reader_snackbar_bookmark_removed
                )
            )
        }
    }

    fun addHighlight(paragraph: Paragraph, colorHex: String, note: String) {
        val chIdx = coreState.value.currentChapterIndex
        if (paragraph.fullText.isBlank()) return
        viewModelScope.launch {
            annotationRepository.addHighlight(
                HighlightEntity(
                    bookId = bookId,
                    chapterIndex = chIdx,
                    paragraphIndex = paragraph.paragraphIndex,
                    charStart = 0,
                    charEnd = paragraph.fullText.length,
                    selectedText = paragraph.fullText,
                    colorHex = colorHex,
                    note = note.trim()
                )
            )
            showMessage(UiText.Resource(R.string.reader_snackbar_highlight_saved))
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { annotationRepository.deleteBookmark(id) }
    }

    fun deleteHighlight(id: Long) {
        viewModelScope.launch { annotationRepository.deleteHighlight(id) }
    }

    fun importCustomFont(uri: Uri) {
        viewModelScope.launch {
            runCatching { fontsRepository.importFont(uri) }
                .onSuccess { font ->
                    updateStyle { it.copy(fontKey = font.filePath) }
                    showMessage(UiText.Resource(R.string.reader_snackbar_font_imported, font.displayName))
                }
                .onFailure { err ->
                    val errText = err.message?.takeIf { it.isNotBlank() }?.let { UiText.Dynamic(it) }
                        ?: UiText.Resource(R.string.reader_snackbar_font_invalid)
                    showMessage(errText)
                }
        }
    }

    fun deleteCustomFont(font: CustomFontEntity) {
        viewModelScope.launch {
            fontsRepository.deleteFont(font)
            if (uiState.value.styleConfig.fontKey == font.filePath) {
                updateStyle { it.copy(fontKey = "serif") }
            }
        }
    }

    fun toggleOverlayTranslation() {
        val next = !coreState.value.isOverlayEnabled
        overlayJob?.cancel()
        overlayPrefetchJob?.cancel()
        if (!next) {
            coreState.update {
                it.copy(
                    isOverlayEnabled = false,
                    isOverlayTranslating = false,
                    overlayTranslations = emptyMap()
                )
            }
        } else {
            coreState.update { it.copy(isOverlayEnabled = true) }
            runOverlayTranslationForCurrentChapter()
        }
    }

    private fun runOverlayTranslationForCurrentChapter() {
        val book = coreState.value.bookContent ?: return
        val chIdx = coreState.value.currentChapterIndex
        val chapter = book.chapters.getOrNull(chIdx) ?: return
        val targetLang = uiState.value.styleConfig.overlayTargetLang
        val priorityPara = coreState.value.currentParagraphIndex
        overlayJob?.cancel()
        overlayPrefetchJob?.cancel()
        overlayJob = viewModelScope.launch {
            coreState.update { it.copy(isOverlayTranslating = true) }
            val succeeded = runCatching {
                chapterOverlayTranslator.translateChapter(
                    bookId = bookId,
                    chapter = chapter,
                    targetLang = targetLang,
                    priorityParagraphIndex = priorityPara
                ) { map, done, total ->
                    coreState.update {
                        it.copy(
                            overlayTranslations = map,
                            overlayTranslatedCount = done,
                            overlayTotalCount = total
                        )
                    }
                }
            }.onFailure { err ->
                val errText = err.message?.takeIf { it.isNotBlank() }?.let { UiText.Dynamic(it) }
                    ?: UiText.Resource(R.string.reader_snackbar_translation_failed)
                showMessage(errText)
            }.isSuccess
            coreState.update { it.copy(isOverlayTranslating = false) }

            if (succeeded && coreState.value.isOverlayEnabled) {
                val nextChapter = book.chapters.getOrNull(chIdx + 1)
                if (nextChapter != null) {
                    overlayPrefetchJob = viewModelScope.launch {
                        runCatching {
                            chapterOverlayTranslator.prefetchChapter(
                                bookId = bookId,
                                chapter = nextChapter,
                                targetLang = targetLang
                            )
                        }
                    }
                }
            }
        }
    }

    fun searchInBook(query: String) {
        val clean = query.trim()
        val book = coreState.value.bookContent
        if (clean.length < 2 || book == null) {
            coreState.update { it.copy(searchHits = emptyList()) }
            return
        }
        viewModelScope.launch {
            val hits = withContext(Dispatchers.Default) {
                val out = mutableListOf<BookSearchHit>()
                for (ch in book.chapters) {
                    for (p in ch.paragraphs) {
                        val idx = p.fullText.indexOf(clean, ignoreCase = true)
                        if (idx >= 0) {
                            val start = (idx - 40).coerceAtLeast(0)
                            val end = (idx + clean.length + 60).coerceAtMost(p.fullText.length)
                            out.add(
                                BookSearchHit(
                                    chapterIndex = ch.chapterIndex,
                                    chapterTitle = ch.title,
                                    paragraphIndex = p.paragraphIndex,
                                    snippet = p.fullText.substring(start, end)
                                )
                            )
                            if (out.size >= 80) return@withContext out
                        }
                    }
                }
                out
            }
            coreState.update { it.copy(searchHits = hits) }
        }
    }

    fun startTtsFrom(paragraphIndex: Int = coreState.value.currentParagraphIndex) {
        val book = coreState.value.bookContent ?: return
        audioController.startTts(
            book = book,
            chapterIndex = coreState.value.currentChapterIndex,
            paragraphIndex = paragraphIndex,
            sentenceIndex = 0
        )
    }

    fun toggleTtsPlayPause() = audioController.ttsManager.togglePlayPause()
    fun stopTts() = audioController.ttsManager.stop()
    fun ttsNextSentence() = audioController.ttsManager.nextSentence()
    fun ttsPrevSentence() = audioController.ttsManager.previousSentence()

    fun sendReaderAiQuestion(question: String) {
        val clean = question.trim()
        val book = coreState.value.bookContent ?: return
        val chapter = uiState.value.currentChapter ?: return
        if (clean.isEmpty() || coreState.value.isAiThinking) return

        viewModelScope.launch {
            coreState.update { it.copy(isAiThinking = true) }
            annotationRepository.addAiChatMessage(
                AiChatMessageEntity(
                    bookId = bookId,
                    chapterIndex = chapter.chapterIndex,
                    role = "user",
                    content = clean
                )
            )
            // Data minimization: send only plain text excerpt around current reading position
            val center = coreState.value.currentParagraphIndex
            val startP = (center - 25).coerceAtLeast(0)
            val endP = (center + 25).coerceAtMost(chapter.paragraphs.lastIndex)
            val excerpt = if (chapter.paragraphs.isNotEmpty()) {
                chapter.paragraphs.subList(startP, endP + 1)
                    .mapNotNull { it.fullText.takeIf(String::isNotBlank) }
                    .joinToString("\n")
            } else ""

            runCatching {
                translatorRepository.askAboutStory(
                    bookTitle = book.title,
                    storyExcerpt = excerpt,
                    userQuestion = clean,
                    responseLang = uiState.value.styleConfig.overlayTargetLang
                )
            }.onSuccess { result ->
                annotationRepository.addAiChatMessage(
                    AiChatMessageEntity(
                        bookId = bookId,
                        chapterIndex = chapter.chapterIndex,
                        role = "assistant",
                        content = result.text,
                        engineName = result.engineName
                    )
                )
            }.onFailure { err ->
                annotationRepository.addAiChatMessage(
                    AiChatMessageEntity(
                        bookId = bookId,
                        chapterIndex = chapter.chapterIndex,
                        role = "assistant",
                        content = err.message.orEmpty(),
                        engineName = "ERROR"
                    )
                )
            }
            coreState.update { it.copy(isAiThinking = false) }
        }
    }

    fun clearAiChat() {
        viewModelScope.launch { annotationRepository.clearAiChat(bookId) }
    }

    fun flushReadingSession() {
        val elapsed = System.currentTimeMillis() - sessionStartMs
        sessionStartMs = System.currentTimeMillis()
        if (elapsed >= BookRepository.MIN_SESSION_DURATION_MS && bookId > 0) {
            viewModelScope.launch(Dispatchers.IO) {
                bookRepository.logReadingSession(
                    bookId = bookId,
                    durationMs = elapsed,
                    chapterCount = chaptersReadCount
                )
            }
        }
    }

    fun consumeSnackbar() {
        coreState.update { it.copy(snackbarMessage = null) }
    }

    private fun showMessage(msg: UiText) {
        coreState.update { it.copy(snackbarMessage = msg) }
    }

    private fun persistProgress(book: BookContent, chIdx: Int, paraIdx: Int) {
        val totalCh = book.chapters.size.coerceAtLeast(1)
        val ch = book.chapters.getOrNull(chIdx)
        val totalP = (ch?.paragraphs?.size ?: 1).coerceAtLeast(1)
        val pct = ((chIdx + (paraIdx.toFloat() / totalP)) / totalCh * 100f).coerceIn(0f, 100f)
        viewModelScope.launch(Dispatchers.IO) {
            bookRepository.saveProgress(
                ReadingProgressEntity(
                    bookId = bookId,
                    chapterIndex = chIdx,
                    paragraphIndex = paraIdx,
                    progressPercent = pct,
                    chapterTitle = ch?.title.orEmpty()
                )
            )
        }
    }

    override fun onCleared() {
        flushReadingSession()
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
