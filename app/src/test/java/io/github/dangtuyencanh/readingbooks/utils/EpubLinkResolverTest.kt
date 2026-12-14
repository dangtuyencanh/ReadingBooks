package io.github.dangtuyencanh.readingbooks.utils

import io.github.dangtuyencanh.readingbooks.domain.model.BookContent
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.domain.model.Chapter
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EpubLinkResolverTest {

    private fun sampleBook(): BookContent {
        val ch0 = Chapter(
            chapterIndex = 0,
            title = "Chapter 1",
            sourceArchivePath = "OEBPS/Text/ch01.xhtml",
            paragraphs = listOf(
                Paragraph("p0", 0, "Main narrative text referencing a footnote [1].", Paragraph.TYPE_BODY),
                Paragraph("p1", 1, "Footnote 1: Detailed historical context.", Paragraph.TYPE_BODY, anchorIds = listOf("fn1"))
            )
        )
        val ch1 = Chapter(
            chapterIndex = 1,
            title = "Chapter 2",
            sourceArchivePath = "OEBPS/Text/ch02.xhtml",
            paragraphs = listOf(
                Paragraph("p2", 0, "Chapter 2 Heading", Paragraph.TYPE_HEADING, anchorIds = listOf("sec2")),
                Paragraph("p3", 1, "Second chapter paragraph.", Paragraph.TYPE_BODY)
            )
        )
        val ch2 = Chapter(
            chapterIndex = 2,
            title = "Endnotes",
            sourceArchivePath = "OEBPS/Notes/endnotes.xhtml",
            paragraphs = listOf(
                Paragraph("p4", 0, "Endnote 12 explains the Latin phrase.", Paragraph.TYPE_BODY, anchorIds = listOf("note-12"))
            )
        )
        return BookContent(
            bookId = 1,
            title = "Sample EPUB",
            fileFormat = BookFileFormat.EPUB,
            chapters = listOf(ch0, ch1, ch2)
        )
    }

    @Test
    fun resolve_sameChapterFootnoteAnchor_returnsFootnotePreview() {
        val book = sampleBook()
        val result = EpubLinkResolver.resolve(book, book.chapters[0], "#fn1", "[1]") as EpubLinkTarget.Internal
        assertEquals(0, result.chapterIndex)
        assertEquals(1, result.paragraphIndex)
        assertTrue(result.isFootnote)
        assertTrue(result.previewText.contains("Detailed historical context"))
    }

    @Test
    fun resolve_crossChapterRelativePathWithAnchor_resolvesTargetChapterAndFootnote() {
        val book = sampleBook()
        val result = EpubLinkResolver.resolve(book, book.chapters[0], "../Notes/endnotes.xhtml#note-12", "12")
            as EpubLinkTarget.Internal
        assertEquals(2, result.chapterIndex)
        assertEquals(0, result.paragraphIndex)
        assertTrue(result.isFootnote)
        assertTrue(result.previewText.contains("Latin phrase"))
    }

    @Test
    fun resolve_crossChapterHeadingLink_isNavigationNotFootnote() {
        val book = sampleBook()
        val result = EpubLinkResolver.resolve(book, book.chapters[0], "ch02.xhtml#sec2", "Go to Chapter 2")
            as EpubLinkTarget.Internal
        assertEquals(1, result.chapterIndex)
        assertEquals(0, result.paragraphIndex)
        assertFalse(result.isFootnote)
    }

    @Test
    fun resolve_externalUrl_returnsExternalTarget() {
        val book = sampleBook()
        val result = EpubLinkResolver.resolve(book, book.chapters[0], "https://example.org/docs", "docs")
        assertEquals(EpubLinkTarget.External("https://example.org/docs"), result)
    }

    @Test
    fun resolve_missingTarget_returnsNull() {
        val book = sampleBook()
        assertNull(EpubLinkResolver.resolve(book, book.chapters[0], "missing.xhtml#nope", "missing"))
    }
}
