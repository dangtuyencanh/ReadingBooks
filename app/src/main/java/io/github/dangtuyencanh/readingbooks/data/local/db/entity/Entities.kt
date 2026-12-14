package io.github.dangtuyencanh.readingbooks.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat

@Entity(
    tableName = "books",
    indices = [
        Index(value = ["seriesName"]),
        Index(value = ["sha256Hash"], unique = true),
        Index(value = ["fileFormat"])
    ]
)
data class BookEntity(
    @PrimaryKey(autoGenerate = true)
    val bookId: Int = 0,
    val title: String,
    val author: String = "",
    val description: String = "",
    val categoryName: String = "",
    val language: String = "",
    val fileFormat: String = BookFileFormat.EPUB.code,
    val storagePath: String,
    val originalFilename: String = "",
    val fileSizeBytes: Long = 0L,
    val coverImagePath: String? = null,
    val seriesName: String? = null,
    val seriesIndex: Int? = null,
    val sha256Hash: String,
    val isFavorite: Boolean = false,
    val totalChapters: Int = 0,
    val addedAt: Long = System.currentTimeMillis(),
    val lastUpdated: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reading_progress",
    indices = [Index(value = ["bookId"], unique = true)]
)
data class ReadingProgressEntity(
    @PrimaryKey
    val bookId: Int,
    val chapterIndex: Int = 0,
    val paragraphIndex: Int = 0,
    val sentenceIndex: Int = 0,
    val progressPercent: Float = 0f,
    val chapterTitle: String = "",
    val ttsSpeed: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val scrollOffset: Float = 0f,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reading_sessions",
    indices = [Index(value = ["date"]), Index(value = ["bookId"])]
)
data class ReadingSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val date: Long, // Start-of-day local timestamp (00:00:00)
    val bookId: Int,
    val chapterCount: Int = 0,
    val paragraphCount: Int = 0,
    val durationMs: Long,
    val createdAt: Long = System.currentTimeMillis()
)

data class ReadingTimePerDay(
    val date: Long,
    val totalDuration: Long
)

@Entity(
    tableName = "bookmarks",
    indices = [
        Index(value = ["bookId"]),
        Index(value = ["bookId", "chapterIndex", "paragraphIndex"])
    ]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val bookId: Int,
    val chapterIndex: Int,
    val paragraphIndex: Int,
    val chapterTitle: String = "",
    val snippet: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "highlights",
    indices = [
        Index(value = ["bookId"]),
        Index(value = ["bookId", "chapterIndex"])
    ]
)
data class HighlightEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val bookId: Int,
    val chapterIndex: Int,
    val paragraphIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val selectedText: String,
    val colorHex: String = COLOR_YELLOW,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val COLOR_YELLOW = "#FEF08A"
        const val COLOR_GREEN = "#BBF7D0"
        const val COLOR_BLUE = "#BFDBFE"
        const val COLOR_PINK = "#FBCFE8"
    }
}

@Entity(tableName = "custom_fonts")
data class CustomFontEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val displayName: String,
    val filePath: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "audiobooks",
    indices = [Index(value = ["sha256Hash"])]
)
data class LocalAudiobookEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val author: String = "",
    val sha256Hash: String = "",
    val filePath: String,
    val format: String = "MP3",
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val coverPath: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val lastListenedAt: Long = 0L,
    val isFavorite: Boolean = false
)

@Entity(
    tableName = "translated_paragraphs",
    indices = [
        Index(
            value = ["bookId", "chapterIndex", "targetLang", "paragraphIndex"],
            unique = true
        )
    ]
)
data class TranslatedParagraphEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val bookId: Int,
    val chapterIndex: Int,
    val paragraphIndex: Int,
    val targetLang: String,
    val sourceHash: String,
    val translatedText: String,
    val engineName: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ai_chat_messages",
    indices = [Index(value = ["bookId", "createdAt"])]
)
data class AiChatMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val bookId: Int,
    val chapterIndex: Int = -1,
    val role: String, // "user" or "assistant"
    val content: String,
    val engineName: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
