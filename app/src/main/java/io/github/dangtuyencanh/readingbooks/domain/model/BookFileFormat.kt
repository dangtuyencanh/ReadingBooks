package io.github.dangtuyencanh.readingbooks.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class BookFileFormat(
    val code: String,
    val extension: String,
    val mimeType: String
) {
    EPUB("EPUB", "epub", "application/epub+zip"),
    DOCX("DOCX", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    PDF("PDF", "pdf", "application/pdf"),
    TXT("TXT", "txt", "text/plain");

    companion object {
        val SUPPORTED_SAF_MIME_TYPES: Array<String> = arrayOf(
            EPUB.mimeType,
            DOCX.mimeType,
            PDF.mimeType,
            TXT.mimeType
        )

        fun fromCode(code: String?): BookFileFormat {
            if (code.isNullOrBlank()) return EPUB
            return entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) } ?: EPUB
        }
    }
}
