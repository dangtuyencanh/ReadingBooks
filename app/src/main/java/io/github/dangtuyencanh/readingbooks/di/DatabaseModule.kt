package io.github.dangtuyencanh.readingbooks.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.dangtuyencanh.readingbooks.data.local.db.AppDatabase
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.AiChatDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.AnnotationDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.AudiobookDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.BookDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.CustomFontDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.ReadingProgressDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.ReadingSessionDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.TranslatedParagraphDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            AppDatabase.DB_NAME
        ).build()
    }

    @Provides fun provideBookDao(db: AppDatabase): BookDao = db.bookDao()
    @Provides fun provideReadingProgressDao(db: AppDatabase): ReadingProgressDao = db.readingProgressDao()
    @Provides fun provideReadingSessionDao(db: AppDatabase): ReadingSessionDao = db.readingSessionDao()
    @Provides fun provideAnnotationDao(db: AppDatabase): AnnotationDao = db.annotationDao()
    @Provides fun provideCustomFontDao(db: AppDatabase): CustomFontDao = db.customFontDao()
    @Provides fun provideAudiobookDao(db: AppDatabase): AudiobookDao = db.audiobookDao()
    @Provides fun provideTranslatedParagraphDao(db: AppDatabase): TranslatedParagraphDao = db.translatedParagraphDao()
    @Provides fun provideAiChatDao(db: AppDatabase): AiChatDao = db.aiChatDao()
}
