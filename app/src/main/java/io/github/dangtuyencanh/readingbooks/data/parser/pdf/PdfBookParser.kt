package io.github.dangtuyencanh.readingbooks.data.parser.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.parser.BookParser
import io.github.dangtuyencanh.readingbooks.domain.model.BookContent
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.domain.model.Chapter
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.domain.model.ParsedBookMetadata
import io.github.dangtuyencanh.readingbooks.utils.TextUtils
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Extracts text from PDF via pdfbox-android grouped by PDF Outlines or 12-page virtual chapters,
 * and renders page 1 to a cover JPEG using Android SDK PdfRenderer.
 */
@Singleton
class PdfBookParser private constructor(
    private val context: Context?,
    @Suppress("UNUSED_PARAMETER") marker: Unit
) : BookParser {

    @Inject
    constructor(@ApplicationContext context: Context) : this(context, Unit)

    internal constructor() : this(null, Unit)

    override val format: BookFileFormat = BookFileFormat.PDF

    override fun extractMetadata(
        sourceFile: File,
        bookAssetsDir: File,
        fallbackTitle: String
    ): ParsedBookMetadata {
        var title = fallbackTitle
        var author = ""
        var description = ""

        runCatching {
            PDDocument.load(sourceFile).use { doc ->
                val info = doc.documentInformation
                if (!info.title.isNullOrBlank()) title = info.title.trim()
                if (!info.author.isNullOrBlank()) author = info.author.trim()
                if (!info.subject.isNullOrBlank()) description = info.subject.trim()
            }
        }

        val coverFile = File(bookAssetsDir, "cover.jpg")
        val renderedCover = renderFirstPageCover(sourceFile, coverFile)
            ?: TextUtils.generateCoverImage(title, author, format.code, coverFile)

        return ParsedBookMetadata(
            title = title,
            author = author,
            description = description,
            coverPath = renderedCover
        )
    }

    override fun parseContent(
        bookId: Int,
        sourceFile: File,
        bookAssetsDir: File,
        fallbackTitle: String
    ): BookContent {
        val chapters = mutableListOf<Chapter>()
        var docTitle = fallbackTitle
        var docAuthor = ""

        PDDocument.load(sourceFile).use { doc ->
            val info = doc.documentInformation
            if (!info.title.isNullOrBlank()) docTitle = info.title.trim()
            if (!info.author.isNullOrBlank()) docAuthor = info.author.trim()

            val totalPages = doc.numberOfPages
            if (totalPages > 0) {
                val outlineSlices = extractOutlineRanges(doc, totalPages)
                val ranges = if (outlineSlices.isNotEmpty()) {
                    outlineSlices
                } else {
                    buildVirtualPageRanges(totalPages, PAGES_PER_VIRTUAL_CHAPTER)
                }

                val stripper = PDFTextStripper()
                ranges.forEachIndexed { chIdx, slice ->
                    stripper.startPage = slice.startPage
                    stripper.endPage = slice.endPage
                    val rawText = runCatching { stripper.getText(doc) }.getOrDefault("")
                    val paragraphs = splitPdfTextToParagraphs(rawText, chIdx)
                    if (paragraphs.isNotEmpty()) {
                        chapters.add(
                            Chapter(
                                chapterIndex = chapters.size,
                                title = slice.title,
                                paragraphs = paragraphs
                            )
                        )
                    }
                }
            }
        }

        val existingCover = File(bookAssetsDir, "cover.jpg").takeIf { it.exists() }?.absolutePath
        return BookContent(
            bookId = bookId,
            title = docTitle,
            author = docAuthor,
            coverImagePath = existingCover,
            fileFormat = BookFileFormat.PDF,
            chapters = chapters
        )
    }

    private data class PageSlice(val title: String, val startPage: Int, val endPage: Int)

    private fun extractOutlineRanges(doc: PDDocument, totalPages: Int): List<PageSlice> {
        val root = doc.documentCatalog?.documentOutline ?: return emptyList()
        val entries = mutableListOf<Pair<String, Int>>()
        var current: PDOutlineItem? = root.firstChild
        while (current != null) {
            val page = runCatching { current.findDestinationPage(doc) }.getOrNull()
            val pageIdx = if (page != null) doc.pages.indexOf(page) + 1 else -1
            val label = current.title?.trim().orEmpty()
            if (pageIdx in 1..totalPages && label.isNotEmpty()) {
                entries.add(label to pageIdx)
            }
            current = current.nextSibling
        }
        if (entries.size < 2) return emptyList()
        val sorted = entries.sortedBy { it.second }.distinctBy { it.second }
        val result = mutableListOf<PageSlice>()
        for (i in sorted.indices) {
            val (title, start) = sorted[i]
            val end = if (i + 1 < sorted.size) (sorted[i + 1].second - 1).coerceAtLeast(start) else totalPages
            if (end - start + 1 > MAX_OUTLINE_CHAPTER_PAGES) {
                // Sub-chunk huge outline chapters to avoid RAM spikes
                var cursor = start
                var part = 1
                while (cursor <= end) {
                    val subEnd = minOf(cursor + PAGES_PER_VIRTUAL_CHAPTER - 1, end)
                    val partTitle = if (part == 1) title else "$title ($part)"
                    result.add(PageSlice(partTitle, cursor, subEnd))
                    cursor = subEnd + 1
                    part++
                }
            } else {
                result.add(PageSlice(title, start, end))
            }
        }
        return result
    }

    private fun buildVirtualPageRanges(totalPages: Int, chunkSize: Int): List<PageSlice> {
        val result = mutableListOf<PageSlice>()
        var page = 1
        while (page <= totalPages) {
            val end = minOf(page + chunkSize - 1, totalPages)
            val label = if (page == end) {
                context?.getString(R.string.pdf_chapter_single_page, page) ?: "Page $page"
            } else {
                context?.getString(R.string.pdf_chapter_page_range, page, end) ?: "Pages $page–$end"
            }
            result.add(PageSlice(label, page, end))
            page = end + 1
        }
        return result
    }

    private fun splitPdfTextToParagraphs(rawText: String, chapterIndex: Int): List<Paragraph> {
        val normalized = rawText.replace("\r\n", "\n").replace('\r', '\n')
        val blocks = normalized.split(Regex("\\n\\s*\\n+"))
        val out = mutableListOf<Paragraph>()
        for (block in blocks) {
            val cleaned = block.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString(" ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.isEmpty()) continue
            val idx = out.size
            out.add(
                Paragraph(
                    paragraphId = "c${chapterIndex}_p$idx",
                    paragraphIndex = idx,
                    fullText = cleaned,
                    paragraphType = Paragraph.TYPE_BODY
                )
            )
        }
        return out
    }

    private fun renderFirstPageCover(sourceFile: File, outputFile: File): String? {
        return runCatching {
            outputFile.parentFile?.mkdirs()
            ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return null
                    renderer.openPage(0).use { page ->
                        val targetWidth = 480
                        val ratio = targetWidth.toFloat() / page.width.coerceAtLeast(1)
                        val targetHeight = (page.height * ratio).toInt().coerceIn(320, 960)
                        val bitmap = createBitmap(targetWidth, targetHeight)
                        Canvas(bitmap).drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        FileOutputStream(outputFile).use { fos ->
                            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                        }
                        bitmap.recycle()
                        outputFile.absolutePath
                    }
                }
            }
        }.getOrNull()
    }

    companion object {
        private const val PAGES_PER_VIRTUAL_CHAPTER = 12
        private const val MAX_OUTLINE_CHAPTER_PAGES = 25
    }
}
