package io.github.dangtuyencanh.readingbooks.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.AiChatDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.AnnotationDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.AudiobookDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.BookDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.CustomFontDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.ReadingProgressDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.ReadingSessionDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.TranslatedParagraphDao
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.AiChatMessageEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookmarkEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.CustomFontEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.HighlightEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.LocalAudiobookEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.ReadingProgressEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.ReadingSessionEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.TranslatedParagraphEntity

@Database(
    entities = [
        BookEntity::class,
        ReadingProgressEntity::class,
        ReadingSessionEntity::class,
        BookmarkEntity::class,
        HighlightEntity::class,
        CustomFontEntity::class,
        LocalAudiobookEntity::class,
        TranslatedParagraphEntity::class,
        AiChatMessageEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun readingProgressDao(): ReadingProgressDao
    abstract fun readingSessionDao(): ReadingSessionDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun customFontDao(): CustomFontDao
    abstract fun audiobookDao(): AudiobookDao
    abstract fun translatedParagraphDao(): TranslatedParagraphDao
    abstract fun aiChatDao(): AiChatDao

    companion object {
        const val DB_NAME = "reading_books_db"
    }
}
