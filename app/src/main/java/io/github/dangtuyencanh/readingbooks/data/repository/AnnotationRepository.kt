package io.github.dangtuyencanh.readingbooks.data.repository

import io.github.dangtuyencanh.readingbooks.data.local.db.dao.AiChatDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.AnnotationDao
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.AiChatMessageEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookmarkEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.HighlightEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AnnotationRepository @Inject constructor(
    private val annotationDao: AnnotationDao,
    private val aiChatDao: AiChatDao
) {
    fun observeBookmarks(bookId: Int): Flow<List<BookmarkEntity>> =
        annotationDao.observeBookmarksForBook(bookId)

    fun observeHighlights(bookId: Int): Flow<List<HighlightEntity>> =
        annotationDao.observeHighlightsForBook(bookId)

    fun observeChapterHighlights(bookId: Int, chapterIndex: Int): Flow<List<HighlightEntity>> =
        annotationDao.observeHighlightsForChapter(bookId, chapterIndex)

    suspend fun toggleBookmark(
        bookId: Int,
        chapterIndex: Int,
        paragraphIndex: Int,
        chapterTitle: String,
        snippet: String
    ): Boolean {
        val exists = annotationDao.countBookmarkAt(bookId, chapterIndex, paragraphIndex) > 0
        return if (exists) {
            annotationDao.deleteBookmarkAt(bookId, chapterIndex, paragraphIndex)
            false
        } else {
            annotationDao.insertBookmark(
                BookmarkEntity(
                    bookId = bookId,
                    chapterIndex = chapterIndex,
                    paragraphIndex = paragraphIndex,
                    chapterTitle = chapterTitle,
                    snippet = snippet.take(180)
                )
            )
            true
        }
    }

    suspend fun deleteBookmark(id: Long) = annotationDao.deleteBookmarkById(id)

    suspend fun addHighlight(highlight: HighlightEntity): Long = annotationDao.insertHighlight(highlight)

    suspend fun updateHighlight(id: Long, note: String, colorHex: String) =
        annotationDao.updateHighlight(id, note, colorHex)

    suspend fun deleteHighlight(id: Long) = annotationDao.deleteHighlightById(id)

    fun observeAiChat(bookId: Int): Flow<List<AiChatMessageEntity>> =
        aiChatDao.observeMessagesForBook(bookId)

    suspend fun addAiChatMessage(message: AiChatMessageEntity): Long =
        aiChatDao.insertMessage(message)

    suspend fun clearAiChat(bookId: Int) = aiChatDao.deleteByBookId(bookId)
}
