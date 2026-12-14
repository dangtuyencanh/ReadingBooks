package io.github.dangtuyencanh.readingbooks.ui.screens.reader

import android.util.LruCache
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import io.github.dangtuyencanh.readingbooks.domain.model.Chapter
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.domain.model.ReaderStyleConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PageSlice(
    val paragraph: Paragraph,
    val displayText: String,
    val startChar: Int,
    val endChar: Int,
    val isFirstSliceOfParagraph: Boolean
)

data class ReaderPage(
    val pageIndex: Int,
    val slices: List<PageSlice>
)

private data class PaginationCacheKey(
    val bookId: Int,
    val chapterIndex: Int,
    val viewportWidthPx: Int,
    val viewportHeightPx: Int,
    val fontScale: Float,
    val fontKey: String,
    val lineSpacing: Float,
    val paragraphSpacingPx: Int,
    val firstLineIndent: Boolean,
    val justified: Boolean,
    val overlayHash: Int
)

/**
 * Measures and paginates chapter paragraphs off the main thread (Dispatchers.Default)
 * using Compose TextMeasurer, with LRU caching keyed by (chapter, viewport, styleConfig).
 */
object ComposeTextPaginator {

    private val cache = LruCache<PaginationCacheKey, List<ReaderPage>>(24)

    suspend fun paginateChapter(
        bookId: Int,
        chapter: Chapter,
        overlayTranslations: Map<Int, String>,
        viewportWidthPx: Int,
        viewportHeightPx: Int,
        paragraphSpacingPx: Int,
        styleConfig: ReaderStyleConfig,
        bodyStyle: TextStyle,
        headingStyle: TextStyle,
        textMeasurer: TextMeasurer
    ): List<ReaderPage> = withContext(Dispatchers.Default) {
        if (viewportWidthPx <= 40 || viewportHeightPx <= 60 || chapter.paragraphs.isEmpty()) {
            return@withContext emptyList()
        }

        val key = PaginationCacheKey(
            bookId = bookId,
            chapterIndex = chapter.chapterIndex,
            viewportWidthPx = viewportWidthPx,
            viewportHeightPx = viewportHeightPx,
            fontScale = styleConfig.fontScale,
            fontKey = styleConfig.fontKey,
            lineSpacing = styleConfig.lineSpacingMultiplier,
            paragraphSpacingPx = paragraphSpacingPx,
            firstLineIndent = styleConfig.firstLineIndent,
            justified = styleConfig.justified,
            overlayHash = overlayTranslations.hashCode()
        )
        cache.get(key)?.let { return@withContext it }

        val pages = mutableListOf<ReaderPage>()
        var currentSlices = mutableListOf<PageSlice>()
        var usedHeight = 0
        val widthConstraints = Constraints(maxWidth = viewportWidthPx)

        fun flushPage() {
            if (currentSlices.isEmpty()) return
            pages.add(ReaderPage(pageIndex = pages.size, slices = currentSlices))
            currentSlices = mutableListOf()
            usedHeight = 0
        }

        for (para in chapter.paragraphs) {
            if (para.paragraphType == Paragraph.TYPE_IMAGE) {
                val estImageHeight = minOf((viewportHeightPx * 0.45f).toInt(), viewportWidthPx)
                if (usedHeight + estImageHeight > viewportHeightPx && currentSlices.isNotEmpty()) {
                    flushPage()
                }
                currentSlices.add(PageSlice(para, "", 0, 0, true))
                usedHeight += estImageHeight + paragraphSpacingPx
                continue
            }
            if (para.paragraphType == Paragraph.TYPE_DIVIDER) {
                val dividerH = 24 + paragraphSpacingPx
                if (usedHeight + dividerH > viewportHeightPx && currentSlices.isNotEmpty()) {
                    flushPage()
                }
                currentSlices.add(PageSlice(para, "", 0, 0, true))
                usedHeight += dividerH
                continue
            }

            val baseText = overlayTranslations[para.paragraphIndex]?.takeIf { it.isNotBlank() } ?: para.fullText
            if (baseText.isBlank()) continue

            val isHeading = para.paragraphType == Paragraph.TYPE_HEADING
            val style = if (isHeading) headingStyle else bodyStyle
            val textWithIndent = if (!isHeading && styleConfig.firstLineIndent && para.paragraphType == Paragraph.TYPE_BODY) {
                "\u3000\u3000$baseText"
            } else {
                baseText
            }

            val layout = textMeasurer.measure(
                text = textWithIndent,
                style = style,
                constraints = widthConstraints
            )

            var lineStart = 0
            var firstSlice = true
            while (lineStart < layout.lineCount) {
                val availableHeight = (viewportHeightPx - usedHeight).coerceAtLeast(0)
                val firstLineTop = layout.getLineTop(lineStart)
                val firstLineHeight = (layout.getLineBottom(lineStart) - firstLineTop).toInt().coerceAtLeast(1)

                if (firstLineHeight > availableHeight && currentSlices.isNotEmpty()) {
                    flushPage()
                    continue
                }

                var lineEnd = lineStart
                while (lineEnd + 1 < layout.lineCount) {
                    val nextBottom = layout.getLineBottom(lineEnd + 1) - firstLineTop
                    if (nextBottom > (viewportHeightPx - usedHeight)) break
                    lineEnd++
                }

                val sliceStart = layout.getLineStart(lineStart)
                val sliceEnd = layout.getLineEnd(lineEnd, visibleEnd = true).coerceAtLeast(sliceStart)
                val rawIndentOffset = if (textWithIndent.length > baseText.length) 2 else 0
                val origStart = (sliceStart - rawIndentOffset).coerceIn(0, baseText.length)
                val origEnd = (sliceEnd - rawIndentOffset).coerceIn(origStart, baseText.length)

                val sliceHeight = (layout.getLineBottom(lineEnd) - firstLineTop).toInt().coerceAtLeast(1)
                currentSlices.add(
                    PageSlice(
                        paragraph = para,
                        displayText = textWithIndent.substring(sliceStart, sliceEnd),
                        startChar = origStart,
                        endChar = origEnd,
                        isFirstSliceOfParagraph = firstSlice
                    )
                )
                usedHeight += sliceHeight
                firstSlice = false
                lineStart = lineEnd + 1

                if (lineStart < layout.lineCount) {
                    flushPage()
                } else {
                    usedHeight += paragraphSpacingPx
                }
            }
        }
        flushPage()

        val result = pages.ifEmpty {
            listOf(ReaderPage(0, emptyList()))
        }
        cache.put(key, result)
        result
    }

    /**
     * Locates the horizontal page index containing a specific (paragraphIndex, sentenceIndex)
     * so HorizontalPager automatically turns pages alongside active TTS speech.
     */
    fun findPageIndexForTts(
        pages: List<ReaderPage>,
        paragraphIndex: Int,
        sentenceIndex: Int
    ): Int {
        if (pages.isEmpty()) return 0
        for (page in pages) {
            for (slice in page.slices) {
                if (slice.paragraph.paragraphIndex == paragraphIndex) {
                    val sent = slice.paragraph.sentences.getOrNull(sentenceIndex)
                    if (sent == null) return page.pageIndex
                    if (sent.startOffset in slice.startChar..slice.endChar ||
                        (slice.startChar <= sent.startOffset && sent.startOffset < slice.endChar)
                    ) {
                        return page.pageIndex
                    }
                }
            }
        }
        // Fallback: first page containing that paragraph
        return pages.firstOrNull { page ->
            page.slices.any { it.paragraph.paragraphIndex == paragraphIndex }
        }?.pageIndex ?: 0
    }

    fun findPageIndexForParagraph(pages: List<ReaderPage>, paragraphIndex: Int): Int {
        if (pages.isEmpty()) return 0
        return pages.firstOrNull { page ->
            page.slices.any { it.paragraph.paragraphIndex >= paragraphIndex }
        }?.pageIndex ?: 0
    }

    fun evictBook(bookId: Int) {
        cache.snapshot().keys.filter { it.bookId == bookId }.forEach { cache.remove(it) }
    }

    fun clearCache() {
        cache.evictAll()
    }
}
