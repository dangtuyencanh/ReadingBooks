package io.github.dangtuyencanh.readingbooks.domain.model

import io.github.dangtuyencanh.readingbooks.utils.TextUtils
import kotlinx.serialization.Serializable

@Serializable
data class Sentence(
    val sentenceIndex: Int,
    val text: String,
    val startOffset: Int = 0,
    val endOffset: Int = text.length
)

@Serializable
data class InlineSpan(
    val start: Int,
    val end: Int,
    val type: String, // "bold", "italic", "underline", "strike", "code", "link"
    val href: String? = null
)

@Serializable
data class Paragraph(
    val paragraphId: String,
    val paragraphIndex: Int,
    val fullText: String = "",
    val paragraphType: String = TYPE_BODY,
    val inlineSpans: List<InlineSpan> = emptyList(),
    val imageUrl: String? = null,
    val imageAltText: String? = null,
    val anchorIds: List<String> = emptyList()
) {
    /**
     * Lazily computed sentences on demand (e.g. for TTS highlighting) so parsing & caching
     * multi-thousand-chapter books do not duplicate full text in RAM or disk JSON.
     */
    val sentences: List<Sentence> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        TextUtils.splitSentences(fullText)
    }

    companion object {
        const val TYPE_BODY = "body"
        const val TYPE_HEADING = "heading"
        const val TYPE_CENTER = "center"
        const val TYPE_BLOCKQUOTE = "blockquote"
        const val TYPE_IMAGE = "image"
        const val TYPE_DIVIDER = "divider"
    }
}

@Serializable
data class Chapter(
    val chapterIndex: Int,
    val title: String,
    val depth: Int = 0,
    val sourceArchivePath: String? = null,
    val paragraphs: List<Paragraph> = emptyList()
) {
    val chapterNumber: Int get() = chapterIndex + 1
}

@Serializable
data class BookContent(
    val bookId: Int = 0,
    val title: String = "",
    val author: String = "",
    val description: String = "",
    val language: String = "",
    val coverImagePath: String? = null,
    val fileFormat: BookFileFormat = BookFileFormat.EPUB,
    val genres: List<String> = emptyList(),
    val chapters: List<Chapter> = emptyList()
) {
    val totalChapters: Int get() = chapters.size
    val joinedGenres: String get() = genres.joinToString(", ")
}

data class ParsedBookMetadata(
    val title: String? = null,
    val author: String? = null,
    val description: String? = null,
    val language: String? = null,
    val coverPath: String? = null,
    val seriesName: String? = null,
    val seriesIndex: Int? = null,
    val subjects: List<String> = emptyList()
) {
    val joinedSubjects: String get() = subjects.joinToString(", ")
}
