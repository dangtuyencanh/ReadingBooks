package io.github.dangtuyencanh.readingbooks.ui.navigation

import kotlinx.serialization.Serializable

sealed interface Route {
    @Serializable
    data object Library : Route

    @Serializable
    data object Settings : Route

    @Serializable
    data class BookDetail(val bookId: Int) : Route

    @Serializable
    data class BookLoading(
        val bookId: Int,
        val chapterIndex: Int = -1,
        val paragraphIndex: Int = -1
    ) : Route

    @Serializable
    data class Reader(
        val bookId: Int,
        val chapterIndex: Int = -1,
        val paragraphIndex: Int = -1
    ) : Route

    @Serializable
    data object AudioLibrary : Route

    @Serializable
    data class AudioPlayer(
        val bookId: Int = 0,
        val audiobookId: Long = -1L,
        val startTts: Boolean = false
    ) : Route

    @Serializable
    data object OpdsBrowser : Route

    @Serializable
    data object AiConfig : Route

    @Serializable
    data class AiDictionary(
        val selectedText: String,
        val sourceLang: String = "auto",
        val targetLang: String = "vi"
    ) : Route

    @Serializable
    data object OfflineLibrary : Route

    @Serializable
    data object ReadingHistory : Route

    @Serializable
    data object ReadingTime : Route
}
