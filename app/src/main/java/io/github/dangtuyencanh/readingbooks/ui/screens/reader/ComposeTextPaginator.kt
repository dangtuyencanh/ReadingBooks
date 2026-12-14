package io.github.dangtuyencanh.readingbooks.ui.screens.reader

import android.util.LruCache
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import io.github.dangtuyencanh.readingbooks.domain.model.Chapter
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.domain.model.ReaderStyleConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil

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
    val paragraphSpacingPx: Int,
    val maxImageHeightPx: Int,
    val dividerHeightPx: Int,
    val fontScale: Float,
    val fontKey: String,
    val lineSpacing: Float,
    val firstLineIndent: Boolean,
    val justified: Boolean,
    val overlayHash: Int
)

/**
 * Measures and paginates chapter paragraphs off the main thread (Dispatchers.Default)
 * using Compose TextMeasurer on exact AnnotatedString spans, with LRU caching.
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
        maxImageHeightPx: Int = minOf((viewportHeightPx * 0.45f).toInt(), viewportWidthPx),
        dividerHeightPx: Int = 24,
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
            paragraphSpacingPx = paragraphSpacingPx,
            maxImageHeightPx = maxImageHeightPx,
            dividerHeightPx = dividerHeightPx,
            fontScale = styleConfig.fontScale,
            fontKey = styleConfig.fontKey,
            lineSpacing = styleConfig.lineSpacingMultiplier,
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
                val safeImageHeight = maxImageHeightPx.coerceIn(1, viewportHeightPx)
                if (usedHeight + safeImageHeight > viewportHeightPx && currentSlices.isNotEmpty()) {
                    flushPage()
                }
                currentSlices.add(PageSlice(para, "", 0, 0, true))
                usedHeight += safeImageHeight + paragraphSpacingPx
                continue
            }
            if (para.paragraphType == Paragraph.TYPE_DIVIDER) {
                val safeDividerHeight = dividerHeightPx.coerceAtLeast(1)
                if (usedHeight + safeDividerHeight > viewportHeightPx && currentSlices.isNotEmpty()) {
                    flushPage()
                }
                currentSlices.add(PageSlice(para, "", 0, 0, true))
                usedHeight += safeDividerHeight + paragraphSpacingPx
                continue
            }

            val translated = overlayTranslations[para.paragraphIndex]?.takeIf { it.isNotBlank() }
            val baseText = translated ?: para.fullText
            if (baseText.isBlank()) continue

            val isHeading = para.paragraphType == Paragraph.TYPE_HEADING
            val style = if (isHeading) headingStyle else bodyStyle
            val addIndent = !isHeading && styleConfig.firstLineIndent && para.paragraphType == Paragraph.TYPE_BODY
            val textWithIndent = if (addIndent) "\u3000\u3000$baseText" else baseText
            val rawIndentOffset = if (addIndent) 2 else 0

            val annotatedForMeasure = buildMeasureAnnotatedString(
                paragraph = para,
                displayText = textWithIndent,
                indentShift = rawIndentOffset,
                isTranslatedOverlay = translated != null
            )

            val layout = textMeasurer.measure(
                text = annotatedForMeasure,
                style = style,
                constraints = widthConstraints
            )

            var lineStart = 0
            var firstSlice = true
            while (lineStart < layout.lineCount) {
                val availableHeight = (viewportHeightPx - usedHeight).coerceAtLeast(0)
                val firstLineTop = layout.getLineTop(lineStart)
                val firstLineHeight = ceil((layout.getLineBottom(lineStart) - firstLineTop).toDouble()).toInt().coerceAtLeast(1)

                if (firstLineHeight > availableHeight && currentSlices.isNotEmpty()) {
                    flushPage()
                    continue
                }

                var lineEnd = lineStart
                while (lineEnd + 1 < layout.lineCount) {
                    val nextBottom = ceil((layout.getLineBottom(lineEnd + 1) - firstLineTop).toDouble()).toInt()
                    if (nextBottom > availableHeight) break
                    lineEnd++
                }

                val sliceStart = layout.getLineStart(lineStart)
                var sliceEnd = layout.getLineEnd(lineEnd, visibleEnd = true).coerceAtLeast(sliceStart)
                var sliceHeight: Int

                // Re-verify exact rendered Text height (whole paragraph or sliced subSequence)
                if (lineStart == 0 && lineEnd == layout.lineCount - 1) {
                    val fullH = layout.size.height.coerceAtLeast(1)
                    if (fullH <= availableHeight) {
                        sliceHeight = fullH
                    } else if (lineEnd > lineStart) {
                        lineEnd--
                        sliceEnd = layout.getLineEnd(lineEnd, visibleEnd = true).coerceAtLeast(sliceStart)
                        while (true) {
                            val subAnnotated = annotatedForMeasure.subSequence(sliceStart, sliceEnd)
                            val reLayout = textMeasurer.measure(
                                text = subAnnotated,
                                style = style,
                                constraints = widthConstraints
                            )
                            val exactH = reLayout.size.height.coerceAtLeast(1)
                            if (exactH <= availableHeight) {
                                sliceHeight = exactH
                                break
                            }
                            if (lineEnd > lineStart) {
                                lineEnd--
                                sliceEnd = layout.getLineEnd(lineEnd, visibleEnd = true).coerceAtLeast(sliceStart)
                            } else if (currentSlices.isNotEmpty()) {
                                sliceHeight = -1
                                break
                            } else {
                                sliceHeight = exactH
                                break
                            }
                        }
                        if (sliceHeight < 0) {
                            flushPage()
                            continue
                        }
                    } else if (currentSlices.isNotEmpty()) {
                        flushPage()
                        continue
                    } else {
                        sliceHeight = fullH
                    }
                } else {
                    while (true) {
                        val subAnnotated = annotatedForMeasure.subSequence(sliceStart, sliceEnd)
                        val reLayout = textMeasurer.measure(
                            text = subAnnotated,
                            style = style,
                            constraints = widthConstraints
                        )
                        val exactH = reLayout.size.height.coerceAtLeast(1)
                        if (exactH <= availableHeight) {
                            sliceHeight = exactH
                            break
                        }
                        if (lineEnd > lineStart) {
                            lineEnd--
                            sliceEnd = layout.getLineEnd(lineEnd, visibleEnd = true).coerceAtLeast(sliceStart)
                        } else if (currentSlices.isNotEmpty()) {
                            sliceHeight = -1
                            break
                        } else {
                            sliceHeight = exactH
                            break
                        }
                    }
                    if (sliceHeight < 0) {
                        flushPage()
                        continue
                    }
                }

                val origStart = (sliceStart - rawIndentOffset).coerceIn(0, baseText.length)
                val origEnd = (sliceEnd - rawIndentOffset).coerceIn(origStart, baseText.length)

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

    private fun buildMeasureAnnotatedString(
        paragraph: Paragraph,
        displayText: String,
        indentShift: Int,
        isTranslatedOverlay: Boolean
    ): AnnotatedString {
        if (isTranslatedOverlay || paragraph.inlineSpans.isEmpty()) {
            return AnnotatedString(displayText)
        }
        return buildAnnotatedString {
            append(displayText)
            for (span in paragraph.inlineSpans) {
                val s = (span.start + indentShift).coerceIn(0, displayText.length)
                val e = (span.end + indentShift).coerceIn(s, displayText.length)
                if (e <= s) continue
                val style = when (span.type) {
                    "bold" -> SpanStyle(fontWeight = FontWeight.Bold)
                    "italic" -> SpanStyle(fontStyle = FontStyle.Italic)
                    "underline" -> SpanStyle(textDecoration = TextDecoration.Underline)
                    "strike" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                    "code" -> SpanStyle(fontFamily = FontFamily.Monospace)
                    "link" -> SpanStyle(textDecoration = TextDecoration.Underline)
                    else -> null
                }
                if (style != null) addStyle(style, s, e)
            }
        }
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
                    if (sent.startOffset in slice.startChar..slice.endChar) {
                        return page.pageIndex
                    }
                }
            }
        }
        return pages.firstOrNull { page ->
            page.slices.any { it.paragraph.paragraphIndex == paragraphIndex }
        }?.pageIndex ?: 0
    }

    fun findPageIndexForLocation(
        pages: List<ReaderPage>,
        paragraphIndex: Int,
        charOffset: Int
    ): Int {
        if (pages.isEmpty()) return 0
        val exact = pages.firstOrNull { page ->
            page.slices.any { slice ->
                slice.paragraph.paragraphIndex == paragraphIndex &&
                    charOffset in slice.startChar..slice.endChar
            }
        }
        if (exact != null) return exact.pageIndex
        return pages.firstOrNull { page ->
            page.slices.any { it.paragraph.paragraphIndex >= paragraphIndex }
        }?.pageIndex ?: pages.lastIndex
    }

    fun evictBook(bookId: Int) {
        cache.snapshot().keys.filter { it.bookId == bookId }.forEach { cache.remove(it) }
    }

    fun clearCache() {
        cache.evictAll()
    }
}
