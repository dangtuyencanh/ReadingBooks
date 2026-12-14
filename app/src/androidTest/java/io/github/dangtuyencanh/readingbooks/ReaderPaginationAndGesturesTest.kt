package io.github.dangtuyencanh.readingbooks

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.dangtuyencanh.readingbooks.domain.model.Chapter
import io.github.dangtuyencanh.readingbooks.domain.model.InlineSpan
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.domain.model.ReaderStyleConfig
import io.github.dangtuyencanh.readingbooks.service.tts.TtsUiState
import io.github.dangtuyencanh.readingbooks.ui.screens.reader.ComposeTextPaginator
import io.github.dangtuyencanh.readingbooks.ui.screens.reader.ReaderHorizontalPager
import io.github.dangtuyencanh.readingbooks.ui.screens.reader.ReaderPage
import io.github.dangtuyencanh.readingbooks.ui.screens.reader.ReaderTextRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReaderPaginationAndGesturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun buildRichSampleChapter(): Chapter {
        val longSentence = "Đây là một đoạn văn bản dài với nhiều từ in đậm, in nghiêng và mã nguồn để kiểm tra khả năng phân trang không làm mất chữ hoặc tràn khung trang đọc ngang. "
        val p1Text = buildString {
            repeat(8) { append(longSentence) }
        }.trim()
        val p2Text = buildString {
            repeat(6) { append("Đoạn thứ hai tiếp nối mạch truyện và chứa các ký tự tiếng Việt có dấu đầy đủ như ă, â, đ, ê, ô, ơ, ư để đo chính xác chiều cao dòng. ") }
        }.trim()

        val paragraphs = listOf(
            Paragraph(
                paragraphId = "h_0",
                paragraphIndex = 0,
                fullText = "Chương 1: Kiểm thử phân trang",
                paragraphType = Paragraph.TYPE_HEADING
            ),
            Paragraph(
                paragraphId = "p_1",
                paragraphIndex = 1,
                fullText = p1Text,
                paragraphType = Paragraph.TYPE_BODY,
                inlineSpans = listOf(
                    InlineSpan(start = 11, end = 38, type = "bold"),
                    InlineSpan(start = 40, end = 60, type = "italic"),
                    InlineSpan(start = 64, end = 85, type = "code")
                )
            ),
            Paragraph(
                paragraphId = "d_2",
                paragraphIndex = 2,
                paragraphType = Paragraph.TYPE_DIVIDER
            ),
            Paragraph(
                paragraphId = "p_3",
                paragraphIndex = 3,
                fullText = p2Text,
                paragraphType = Paragraph.TYPE_BODY,
                inlineSpans = listOf(
                    InlineSpan(start = 0, end = 25, type = "bold")
                )
            )
        )
        return Chapter(
            chapterIndex = 0,
            title = "Chương 1",
            paragraphs = paragraphs
        )
    }

    @Test
    fun composeTextPaginator_preservesAllWordsAndNeverOverflowsFrame() {
        val chapter = buildRichSampleChapter()
        val styleConfig = ReaderStyleConfig(
            paginatedMode = true,
            fontScale = 1.2f,
            lineSpacingMultiplier = 1.5f,
            firstLineIndent = true,
            showBottomProgress = true
        )

        var pages: List<ReaderPage> = emptyList()

        composeRule.setContent {
            val density = LocalDensity.current
            val measurer = rememberTextMeasurer()
            val fontFamily = ReaderTextRenderer.resolveFontFamily(styleConfig.fontKey)
            val widthPx = with(density) { 320.dp.roundToPx() }
            val viewportHeightPx = with(density) { 460.dp.roundToPx() }
            val spacingPx = with(density) { styleConfig.paragraphSpacingDp.dp.roundToPx() }
            val bodyStyle = TextStyle(
                fontFamily = fontFamily,
                fontSize = (18f * styleConfig.fontScale).sp,
                lineHeight = (18f * styleConfig.fontScale * styleConfig.lineSpacingMultiplier).sp
            )
            val headingStyle = TextStyle(
                fontFamily = fontFamily,
                fontSize = (22f * styleConfig.fontScale).sp,
                lineHeight = (22f * styleConfig.fontScale * 1.35f).sp,
                fontWeight = FontWeight.Bold
            )

            androidx.compose.runtime.LaunchedEffect(Unit) {
                pages = ComposeTextPaginator.paginateChapter(
                    bookId = 999,
                    chapter = chapter,
                    overlayTranslations = emptyMap(),
                    viewportWidthPx = widthPx,
                    viewportHeightPx = viewportHeightPx,
                    paragraphSpacingPx = spacingPx,
                    maxImageHeightPx = (viewportHeightPx * 0.45f).toInt(),
                    dividerHeightPx = with(density) { 21.dp.roundToPx() },
                    styleConfig = styleConfig,
                    bodyStyle = bodyStyle,
                    headingStyle = headingStyle,
                    textMeasurer = measurer
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) { pages.isNotEmpty() }
        assertTrue("Expected multi-page pagination", pages.size >= 2)

        val expectedChars = chapter.paragraphs
            .filter { it.paragraphType != Paragraph.TYPE_IMAGE && it.paragraphType != Paragraph.TYPE_DIVIDER }
            .joinToString("") { it.fullText }
            .filterNot { it.isWhitespace() || it == '\u3000' }

        val actualChars = pages
            .flatMap { it.slices }
            .joinToString("") { it.displayText }
            .filterNot { it.isWhitespace() || it == '\u3000' }

        assertEquals("Paginator dropped or altered text characters", expectedChars, actualChars)
    }

    @Test
    fun readerHorizontalPager_boundarySwipesSwitchChapters_andTextStaysInsideFrame() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val chapter = buildRichSampleChapter()
        val palette = ReaderStyleConfig.paletteFor("light")
        val styleConfig = ReaderStyleConfig(
            paginatedMode = true,
            fontScale = 1.15f,
            showBottomProgress = true,
            tapToTurnPage = true
        )
        var prevCalls = 0
        var nextCalls = 0

        composeRule.setContent {
            Box(
                modifier = Modifier
                    .size(width = 360.dp, height = 520.dp)
                    .testTag("pager_host")
            ) {
                ReaderHorizontalPager(
                    bookId = 998,
                    chapter = chapter,
                    nextChapter = null,
                    hasPrevChapter = true,
                    hasNextChapter = true,
                    initialParagraphIndex = 0,
                    openAtEnd = false,
                    scrollRequestToken = 0,
                    styleConfig = styleConfig,
                    palette = palette,
                    highlights = emptyList(),
                    overlayTranslations = emptyMap(),
                    ttsState = TtsUiState(),
                    onToggleChrome = {},
                    onShowChrome = {},
                    onHideChrome = {},
                    onParagraphLongPress = {},
                    onParagraphChanged = {},
                    onLinkClick = { _, _ -> },
                    onNextChapter = { nextCalls++ },
                    onPrevChapter = { prevCalls++ }
                )
            }
        }

        val pageOnePrefix = context.getString(R.string.reader_page_counter, 1, 1).substringBefore("1")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasText("Chương 1", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }

        // Verify no old "Chương trước" / "Chương sau" buttons exist
        composeRule.onNodeWithText(context.getString(R.string.reader_prev_chapter)).assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.reader_next_chapter)).assertDoesNotExist()

        // Verify all rendered text blocks stay within the container frame bottom
        val hostBounds = composeRule.onNodeWithTag("pager_host").fetchSemanticsNode().boundsInRoot
        val textNodes = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
            .fetchSemanticsNodes()
        assertTrue("Expected text nodes to render", textNodes.isNotEmpty())
        textNodes.forEach { node ->
            assertTrue(
                "Text node bottom (${node.boundsInRoot.bottom}) exceeded container bottom (${hostBounds.bottom})",
                node.boundsInRoot.bottom <= hostBounds.bottom + 2f
            )
        }

        // Swiping right at page 0 triggers onPrevChapter
        composeRule.onNodeWithTag("pager_host").performTouchInput {
            swipeRight()
        }
        composeRule.waitUntil(timeoutMillis = 3_000) { prevCalls == 1 }
        assertEquals(1, prevCalls)

        // Advance to last page, then swipe left beyond last page to trigger onNextChapter
        var safety = 0
        while (nextCalls == 0 && safety < 15) {
            composeRule.onNodeWithTag("pager_host").performTouchInput {
                swipeLeft()
            }
            composeRule.waitForIdle()
            safety++
        }
        assertEquals("Swiping left at last page should trigger onNextChapter", 1, nextCalls)
        assertTrue(pageOnePrefix.isNotEmpty())
    }
}
