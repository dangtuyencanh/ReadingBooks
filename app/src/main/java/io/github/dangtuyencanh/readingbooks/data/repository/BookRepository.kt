package io.github.dangtuyencanh.readingbooks.data.repository

import android.net.Uri
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.AiChatDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.AnnotationDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.BookDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.ReadingProgressDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.ReadingSessionDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.TranslatedParagraphDao
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.ReadingProgressEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.ReadingSessionEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.ReadingTimePerDay
import io.github.dangtuyencanh.readingbooks.data.local.storage.ImportBookResult
import io.github.dangtuyencanh.readingbooks.data.local.storage.LocalBookStorageManager
import io.github.dangtuyencanh.readingbooks.data.local.storage.ReaderContentCache
import io.github.dangtuyencanh.readingbooks.data.parser.BookParserFactory
import io.github.dangtuyencanh.readingbooks.domain.model.BookContent
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.ui.screens.reader.ComposeTextPaginator
import io.github.dangtuyencanh.readingbooks.utils.TextUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BookRepository @Inject constructor(
    private val bookDao: BookDao,
    private val progressDao: ReadingProgressDao,
    private val sessionDao: ReadingSessionDao,
    private val annotationDao: AnnotationDao,
    private val translatedParagraphDao: TranslatedParagraphDao,
    private val aiChatDao: AiChatDao,
    private val storageManager: LocalBookStorageManager,
    private val parserFactory: BookParserFactory,
    private val contentCache: ReaderContentCache
) {
    private val prewarmScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun observeAllBooks(): Flow<List<BookEntity>> = bookDao.observeAllBooks()

    fun observeBook(bookId: Int): Flow<BookEntity?> = bookDao.observeBook(bookId)

    fun observeAllProgress(): Flow<List<ReadingProgressEntity>> = progressDao.observeAllProgress()

    fun observeProgress(bookId: Int): Flow<ReadingProgressEntity?> = progressDao.observeProgress(bookId)

    fun observeReadingTimePerDay(): Flow<List<ReadingTimePerDay>> = sessionDao.observeAllReadingTimePerDay()

    fun observeTodayDurationMs(): Flow<Long?> = sessionDao.observeTotalDurationByDate(TextUtils.startOfTodayMillis())

    fun observeRecentSessions(): Flow<List<ReadingSessionEntity>> = sessionDao.observeRecentSessions()

    suspend fun getBookById(bookId: Int): BookEntity? = bookDao.getBookById(bookId)

    suspend fun getProgress(bookId: Int): ReadingProgressEntity? = progressDao.getProgress(bookId)

    suspend fun importBook(uri: Uri): ImportBookResult {
        val result = storageManager.importBookFromUri(uri)
        if (!result.alreadyExisted) {
            prewarmBookInBackground(result.book.bookId)
        }
        return result
    }

    suspend fun importDownloadedBook(tempFile: File, displayName: String): ImportBookResult {
        val result = storageManager.importBookFromFile(tempFile, displayName)
        if (!result.alreadyExisted) {
            prewarmBookInBackground(result.book.bookId)
        }
        return result
    }

    fun prewarmBookInBackground(bookId: Int) {
        prewarmScope.launch {
            runCatching { loadBookContent(bookId) }
        }
    }

    suspend fun toggleFavorite(bookId: Int, currentFavorite: Boolean) {
        bookDao.updateFavorite(bookId, !currentFavorite)
    }

    suspend fun saveProgress(progress: ReadingProgressEntity) {
        progressDao.upsert(progress.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun logReadingSession(
        bookId: Int,
        durationMs: Long,
        chapterCount: Int = 0,
        paragraphCount: Int = 0
    ) {
        if (durationMs < MIN_SESSION_DURATION_MS) return
        sessionDao.insert(
            ReadingSessionEntity(
                date = TextUtils.startOfTodayMillis(),
                bookId = bookId,
                chapterCount = chapterCount,
                paragraphCount = paragraphCount,
                durationMs = durationMs
            )
        )
    }

    suspend fun loadBookContent(bookId: Int): BookContent = withContext(Dispatchers.IO) {
        val book = bookDao.getBookById(bookId) ?: throw IOException("Book not found")
        val sourceFile = File(book.storagePath)
        if (!sourceFile.exists()) throw IOException("Local book file is missing")

        val lastMod = sourceFile.lastModified()
        contentCache.get(bookId, lastMod)?.let { cached ->
            return@withContext cached
        }

        val format = BookFileFormat.fromCode(book.fileFormat)
        val parser = parserFactory.getParser(format)
        val assetsDir = storageManager.getBookAssetsDir(book)

        var updatedBook = book
        if (book.totalChapters == 0 || book.author.isBlank()) {
            runCatching {
                val freshMeta = parser.extractMetadata(sourceFile, assetsDir, book.title)
                val healed = book.copy(
                    title = freshMeta.title?.takeIf { it.isNotBlank() } ?: book.title,
                    author = freshMeta.author?.takeIf { it.isNotBlank() } ?: book.author,
                    description = freshMeta.description?.takeIf { it.isNotBlank() } ?: book.description,
                    categoryName = freshMeta.joinedSubjects.ifBlank { book.categoryName },
                    language = freshMeta.language?.takeIf { it.isNotBlank() } ?: book.language,
                    coverImagePath = freshMeta.coverPath ?: book.coverImagePath,
                    seriesName = freshMeta.seriesName ?: book.seriesName,
                    seriesIndex = freshMeta.seriesIndex ?: book.seriesIndex,
                    lastUpdated = System.currentTimeMillis()
                )
                if (healed != book) {
                    bookDao.updateBook(healed)
                    updatedBook = healed
                }
            }
        }

        val parsed = parser.parseContent(
            bookId = bookId,
            sourceFile = sourceFile,
            bookAssetsDir = assetsDir,
            fallbackTitle = updatedBook.title
        ).copy(
            bookId = bookId,
            title = updatedBook.title,
            author = updatedBook.author,
            description = updatedBook.description,
            language = updatedBook.language,
            coverImagePath = updatedBook.coverImagePath,
            fileFormat = format
        )

        if (parsed.totalChapters != updatedBook.totalChapters) {
            bookDao.updateTotalChapters(bookId, parsed.totalChapters)
        }
        if (parsed.chapters.isNotEmpty()) {
            contentCache.put(bookId, lastMod, parsed)
        }
        parsed
    }

    /**
     * Cascading privacy-preserving deletion: wipes Room records, translations, AI chat history,
     * parsed cache, and internal book directory.
     */
    suspend fun deleteBookCompletely(bookId: Int) = withContext(Dispatchers.IO) {
        val book = bookDao.getBookById(bookId)
        annotationDao.deleteBookmarksByBookId(bookId)
        annotationDao.deleteHighlightsByBookId(bookId)
        translatedParagraphDao.deleteByBookId(bookId)
        aiChatDao.deleteByBookId(bookId)
        progressDao.deleteByBookId(bookId)
        sessionDao.deleteByBookId(bookId)
        bookDao.deleteBook(bookId)
        contentCache.invalidate(bookId)
        ComposeTextPaginator.evictBook(bookId)
        if (book != null) {
            storageManager.deleteBookStorage(book)
        }
    }

    fun getTotalStorageBytes(): Long = storageManager.calculateTotalStorageBytes()

    fun clearParsedCache() {
        contentCache.clearAll()
        ComposeTextPaginator.clearCache()
    }

    companion object {
        const val MIN_SESSION_DURATION_MS = 30_000L
    }
}
