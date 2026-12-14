package io.github.dangtuyencanh.readingbooks.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.AiChatMessageEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookmarkEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.CustomFontEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.HighlightEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.LocalAudiobookEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.ReadingProgressEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.ReadingSessionEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.ReadingTimePerDay
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.TranslatedParagraphEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBook(book: BookEntity): Long

    @Update
    suspend fun updateBook(book: BookEntity)

    @Query("SELECT * FROM books ORDER BY addedAt DESC")
    fun observeAllBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE bookId = :bookId LIMIT 1")
    fun observeBook(bookId: Int): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE bookId = :bookId LIMIT 1")
    suspend fun getBookById(bookId: Int): BookEntity?

    @Query("SELECT * FROM books WHERE sha256Hash = :hash LIMIT 1")
    suspend fun findBySha256(hash: String): BookEntity?

    @Query("SELECT * FROM books ORDER BY addedAt DESC")
    suspend fun getAllBooksSync(): List<BookEntity>

    @Query("UPDATE books SET isFavorite = :favorite WHERE bookId = :bookId")
    suspend fun updateFavorite(bookId: Int, favorite: Boolean)

    @Query("UPDATE books SET totalChapters = :totalChapters, lastUpdated = :updatedAt WHERE bookId = :bookId")
    suspend fun updateTotalChapters(bookId: Int, totalChapters: Int, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM books WHERE bookId = :bookId")
    suspend fun deleteBook(bookId: Int)
}

@Dao
interface ReadingProgressDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: ReadingProgressEntity)

    @Query("SELECT * FROM reading_progress WHERE bookId = :bookId LIMIT 1")
    fun observeProgress(bookId: Int): Flow<ReadingProgressEntity?>

    @Query("SELECT * FROM reading_progress ORDER BY updatedAt DESC")
    fun observeAllProgress(): Flow<List<ReadingProgressEntity>>

    @Query("SELECT * FROM reading_progress WHERE bookId = :bookId LIMIT 1")
    suspend fun getProgress(bookId: Int): ReadingProgressEntity?

    @Query("DELETE FROM reading_progress WHERE bookId = :bookId")
    suspend fun deleteByBookId(bookId: Int)
}

@Dao
interface ReadingSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: ReadingSessionEntity)

    @Query("SELECT SUM(durationMs) FROM reading_sessions WHERE date = :date")
    fun observeTotalDurationByDate(date: Long): Flow<Long?>

    @Query("SELECT date, SUM(durationMs) as totalDuration FROM reading_sessions GROUP BY date ORDER BY date DESC")
    fun observeAllReadingTimePerDay(): Flow<List<ReadingTimePerDay>>

    @Query("SELECT * FROM reading_sessions ORDER BY createdAt DESC LIMIT 100")
    fun observeRecentSessions(): Flow<List<ReadingSessionEntity>>

    @Query("DELETE FROM reading_sessions WHERE bookId = :bookId")
    suspend fun deleteByBookId(bookId: Int)
}

@Dao
interface AnnotationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)

    @Query("DELETE FROM bookmarks WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND paragraphIndex = :paragraphIndex")
    suspend fun deleteBookmarkAt(bookId: Int, chapterIndex: Int, paragraphIndex: Int)

    @Query("DELETE FROM bookmarks WHERE bookId = :bookId")
    suspend fun deleteBookmarksByBookId(bookId: Int)

    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY chapterIndex ASC, paragraphIndex ASC")
    fun observeBookmarksForBook(bookId: Int): Flow<List<BookmarkEntity>>

    @Query("SELECT COUNT(*) FROM bookmarks WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND paragraphIndex = :paragraphIndex")
    suspend fun countBookmarkAt(bookId: Int, chapterIndex: Int, paragraphIndex: Int): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHighlight(highlight: HighlightEntity): Long

    @Query("UPDATE highlights SET note = :note, colorHex = :colorHex WHERE id = :id")
    suspend fun updateHighlight(id: Long, note: String, colorHex: String)

    @Query("DELETE FROM highlights WHERE id = :id")
    suspend fun deleteHighlightById(id: Long)

    @Query("DELETE FROM highlights WHERE bookId = :bookId")
    suspend fun deleteHighlightsByBookId(bookId: Int)

    @Query("SELECT * FROM highlights WHERE bookId = :bookId ORDER BY chapterIndex ASC, paragraphIndex ASC, charStart ASC")
    fun observeHighlightsForBook(bookId: Int): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights WHERE bookId = :bookId AND chapterIndex = :chapterIndex ORDER BY paragraphIndex ASC, charStart ASC")
    fun observeHighlightsForChapter(bookId: Int, chapterIndex: Int): Flow<List<HighlightEntity>>
}

@Dao
interface CustomFontDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFont(font: CustomFontEntity): Long

    @Query("DELETE FROM custom_fonts WHERE id = :id")
    suspend fun deleteFontById(id: Long)

    @Query("SELECT * FROM custom_fonts ORDER BY addedAt DESC")
    fun observeAllFonts(): Flow<List<CustomFontEntity>>

    @Query("SELECT * FROM custom_fonts WHERE id = :id LIMIT 1")
    suspend fun getFontById(id: Long): CustomFontEntity?

    @Query("SELECT * FROM custom_fonts WHERE filePath = :filePath LIMIT 1")
    suspend fun findByFilePath(filePath: String): CustomFontEntity?
}

@Dao
interface AudiobookDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: LocalAudiobookEntity): Long

    @Update
    suspend fun update(entity: LocalAudiobookEntity)

    @Query("SELECT * FROM audiobooks ORDER BY CASE WHEN lastListenedAt > 0 THEN lastListenedAt ELSE addedAt END DESC")
    fun observeAll(): Flow<List<LocalAudiobookEntity>>

    @Query("SELECT * FROM audiobooks WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): LocalAudiobookEntity?

    @Query("SELECT * FROM audiobooks WHERE sha256Hash = :hash LIMIT 1")
    suspend fun findBySha256(hash: String): LocalAudiobookEntity?

    @Query("UPDATE audiobooks SET positionMs = :positionMs, durationMs = :durationMs, lastListenedAt = :lastListenedAt WHERE id = :id")
    suspend fun updatePlaybackPosition(id: Long, positionMs: Long, durationMs: Long, lastListenedAt: Long)

    @Query("UPDATE audiobooks SET playbackSpeed = :speed WHERE id = :id")
    suspend fun updateSpeed(id: Long, speed: Float)

    @Query("UPDATE audiobooks SET isFavorite = :favorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM audiobooks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface TranslatedParagraphDao {
    @Query("SELECT * FROM translated_paragraphs WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND targetLang = :targetLang ORDER BY paragraphIndex ASC")
    suspend fun getChapterTranslations(bookId: Int, chapterIndex: Int, targetLang: String): List<TranslatedParagraphEntity>

    @Query("SELECT * FROM translated_paragraphs WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND targetLang = :targetLang ORDER BY paragraphIndex ASC")
    fun observeChapterTranslations(bookId: Int, chapterIndex: Int, targetLang: String): Flow<List<TranslatedParagraphEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TranslatedParagraphEntity>)

    @Query("DELETE FROM translated_paragraphs WHERE bookId = :bookId")
    suspend fun deleteByBookId(bookId: Int)
}

@Dao
interface AiChatDao {
    @Query("SELECT * FROM ai_chat_messages WHERE bookId = :bookId ORDER BY createdAt ASC")
    fun observeMessagesForBook(bookId: Int): Flow<List<AiChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: AiChatMessageEntity): Long

    @Query("DELETE FROM ai_chat_messages WHERE bookId = :bookId")
    suspend fun deleteByBookId(bookId: Int)
}
