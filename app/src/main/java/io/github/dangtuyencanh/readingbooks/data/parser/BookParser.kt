package io.github.dangtuyencanh.readingbooks.data.parser

import io.github.dangtuyencanh.readingbooks.data.parser.docx.DocxBookParser
import io.github.dangtuyencanh.readingbooks.data.parser.epub.EpubBookParser
import io.github.dangtuyencanh.readingbooks.data.parser.pdf.PdfBookParser
import io.github.dangtuyencanh.readingbooks.data.parser.txt.TxtBookParser
import io.github.dangtuyencanh.readingbooks.domain.model.BookContent
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.domain.model.ParsedBookMetadata
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

interface BookParser {
    val format: BookFileFormat

    fun extractMetadata(
        sourceFile: File,
        bookAssetsDir: File,
        fallbackTitle: String
    ): ParsedBookMetadata

    fun parseContent(
        bookId: Int,
        sourceFile: File,
        bookAssetsDir: File,
        fallbackTitle: String
    ): BookContent
}

@Singleton
class BookParserFactory @Inject constructor(
    private val epubBookParser: EpubBookParser,
    private val docxBookParser: DocxBookParser,
    private val pdfBookParser: PdfBookParser,
    private val txtBookParser: TxtBookParser
) {
    fun getParser(format: BookFileFormat): BookParser {
        return when (format) {
            BookFileFormat.EPUB -> epubBookParser
            BookFileFormat.DOCX -> docxBookParser
            BookFileFormat.PDF -> pdfBookParser
            BookFileFormat.TXT -> txtBookParser
        }
    }
}
