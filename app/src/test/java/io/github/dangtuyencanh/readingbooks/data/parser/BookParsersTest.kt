package io.github.dangtuyencanh.readingbooks.data.parser

import io.github.dangtuyencanh.readingbooks.data.parser.docx.DocxBookParser
import io.github.dangtuyencanh.readingbooks.data.parser.epub.EpubArchiveReader
import io.github.dangtuyencanh.readingbooks.data.parser.epub.EpubHtmlNormalizer
import io.github.dangtuyencanh.readingbooks.data.parser.txt.TxtBookParser
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BookParsersTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun docxResolveDocumentMediaTarget_handlesRelativeAndTraversalPaths() {
        val parser = DocxBookParser()
        assertEquals("word/media/image1.png", parser.resolveDocumentMediaTarget("media/image1.png"))
        assertEquals("word/media/image2.jpg", parser.resolveDocumentMediaTarget("./media/image2.jpg#frag"))
        assertEquals("media/logo.png", parser.resolveDocumentMediaTarget("../media/logo.png"))
        assertNull(parser.resolveDocumentMediaTarget("../../outside.png"))
        assertNull(parser.resolveDocumentMediaTarget("http://evil.com/img.png"))
        assertNull(parser.resolveDocumentMediaTarget(""))
    }

    @Test
    fun txtBookParser_splitsChaptersByHeadingPatterns() {
        val file = File(tempFolder.root, "novel.txt")
        file.writeText(
            """
            Chương 1: Khởi đầu
            Đoạn văn thứ nhất của chương một.

            Đoạn văn thứ hai của chương một.

            Chương 2: Tiếp nối
            Nội dung chương hai ở đây.
            """.trimIndent(),
            Charsets.UTF_8
        )

        val content = TxtBookParser().parseContent(
            bookId = 7,
            sourceFile = file,
            bookAssetsDir = tempFolder.newFolder("assets"),
            fallbackTitle = "Truyện mẫu"
        )

        assertEquals(BookFileFormat.TXT, content.fileFormat)
        assertEquals(2, content.chapters.size)
        assertEquals("Chương 1: Khởi đầu", content.chapters[0].title)
        assertEquals("Chương 2: Tiếp nối", content.chapters[1].title)
        assertEquals(Paragraph.TYPE_HEADING, content.chapters[0].paragraphs.first().paragraphType)
    }

    @Test
    fun epubHtmlNormalizer_preservesInlineSpansAndNestedParagraphBoundaries() {
        val epubFile = File(tempFolder.root, "sample.epub")
        ZipOutputStream(FileOutputStream(epubFile)).use { zos ->
            zos.putNextEntry(ZipEntry("OEBPS/ch1.xhtml"))
            zos.write("<html/>".toByteArray())
            zos.closeEntry()
        }

        val html = """
            <html><body>
                <h2>Heading Title</h2>
                <p>Hello <b>bold</b> and <i>italic</i> text.</p>
                <blockquote><p>Line one</p><p>Line two</p></blockquote>
            </body></html>
        """.trimIndent()

        val imagesDir = tempFolder.newFolder("images")
        val paragraphs = EpubArchiveReader(epubFile).use { archive ->
            EpubHtmlNormalizer.parseHtml(
                html = html,
                chapterIndex = 0,
                chapterArchivePath = "OEBPS/ch1.xhtml",
                archive = archive,
                imagesDir = imagesDir
            )
        }

        assertEquals(3, paragraphs.size)
        assertEquals(Paragraph.TYPE_HEADING, paragraphs[0].paragraphType)
        assertEquals("Heading Title", paragraphs[0].fullText)

        val formatted = paragraphs[1]
        assertTrue(formatted.inlineSpans.any { it.type == "bold" && formatted.fullText.substring(it.start, it.end) == "bold" })
        assertTrue(formatted.inlineSpans.any { it.type == "italic" && formatted.fullText.substring(it.start, it.end) == "italic" })

        val quoteText = paragraphs[2].fullText
        assertTrue(quoteText.contains("Line one") && quoteText.contains("Line two"))
        assertFalse(quoteText.contains("oneLine"))
    }

    @Test
    fun docxBookParser_rejectsUnsafeArchiveEntriesUsingJavaZip() {
        val badDocx = File(tempFolder.root, "traversal.docx")
        ZipOutputStream(FileOutputStream(badDocx)).use { zos ->
            zos.putNextEntry(ZipEntry("../../evil.xml"))
            zos.write("bad".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val parser = DocxBookParser()
        val assetsDir = tempFolder.newFolder("docx_assets")
        var thrown = false
        try {
            parser.parseContent(9, badDocx, assetsDir, "Fallback")
        } catch (e: java.io.IOException) {
            thrown = e.message?.contains("Unsafe DOCX entry path") == true
        }
        assertTrue(thrown)
    }

    private fun assertFalse(condition: Boolean) = org.junit.Assert.assertFalse(condition)
}
