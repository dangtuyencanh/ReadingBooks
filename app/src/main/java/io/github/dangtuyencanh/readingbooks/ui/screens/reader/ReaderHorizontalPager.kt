package io.github.dangtuyencanh.readingbooks.ui.screens.reader

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.HighlightEntity
import io.github.dangtuyencanh.readingbooks.domain.model.Chapter
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.domain.model.ReaderStyleConfig
import io.github.dangtuyencanh.readingbooks.domain.model.ReaderThemePalette
import io.github.dangtuyencanh.readingbooks.service.tts.TtsUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun ReaderHorizontalPager(
    bookId: Int,
    chapter: Chapter,
    nextChapter: Chapter?,
    hasPrevChapter: Boolean,
    hasNextChapter: Boolean,
    initialParagraphIndex: Int,
    openAtEnd: Boolean,
    scrollRequestToken: Int,
    styleConfig: ReaderStyleConfig,
    palette: ReaderThemePalette,
    highlights: List<HighlightEntity>,
    overlayTranslations: Map<Int, String>,
    ttsState: TtsUiState,
    onToggleChrome: () -> Unit,
    onShowChrome: () -> Unit,
    onHideChrome: () -> Unit,
    onParagraphLongPress: (Paragraph) -> Unit,
    onParagraphChanged: (Int) -> Unit,
    onLinkClick: (href: String, label: String) -> Unit,
    onNextChapter: () -> Unit,
    onPrevChapter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val coroutineScope = rememberCoroutineScope()
    val fontFamily = remember(styleConfig.fontKey) { ReaderTextRenderer.resolveFontFamily(styleConfig.fontKey) }

    val bodyFontSp = (18f * styleConfig.fontScale).sp
    val bodyLineHeightSp = (18f * styleConfig.fontScale * styleConfig.lineSpacingMultiplier).sp
    val bodyStyle = remember(styleConfig, palette, fontFamily) {
        TextStyle(
            fontFamily = fontFamily,
            fontSize = bodyFontSp,
            lineHeight = bodyLineHeightSp,
            color = palette.textColor,
            textAlign = if (styleConfig.justified) TextAlign.Justify else TextAlign.Start
        )
    }
    val headingStyle = remember(styleConfig, palette, fontFamily) {
        TextStyle(
            fontFamily = fontFamily,
            fontSize = (22f * styleConfig.fontScale).sp,
            lineHeight = (22f * styleConfig.fontScale * 1.35f).sp,
            fontWeight = FontWeight.Bold,
            color = palette.primaryTextColor
        )
    }

    var currentPageDisplay by remember(chapter.chapterIndex) { mutableIntStateOf(1) }
    var totalPagesDisplay by remember(chapter.chapterIndex) { mutableIntStateOf(1) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(
                horizontal = styleConfig.horizontalMarginDp.dp,
                vertical = styleConfig.verticalMarginDp.dp
            )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val viewportWidthPx = with(density) { maxWidth.roundToPx() }
            val viewportHeightPx = with(density) { maxHeight.roundToPx() }.coerceAtLeast(100)
            val paraSpacingPx = with(density) { styleConfig.paragraphSpacingDp.dp.roundToPx() }
            val maxImageHeightPx = minOf(
                (viewportHeightPx * 0.45f).toInt(),
                with(density) { 280.dp.roundToPx() }
            ).coerceAtLeast(60)
            val maxImageHeightDp = with(density) { maxImageHeightPx.toDp() }
            val dividerHeightPx = with(density) { 21.dp.roundToPx() }
            val chapterSwipeThresholdPx = with(density) { 72.dp.toPx() }

            var pages by remember(chapter.chapterIndex) { mutableStateOf<List<ReaderPage>>(emptyList()) }
            var isPaginating by remember(chapter.chapterIndex) { mutableStateOf(true) }
            var anchorParagraphIndex by remember(chapter.chapterIndex) { mutableIntStateOf(initialParagraphIndex) }
            var anchorCharOffset by remember(chapter.chapterIndex) {
                mutableIntStateOf(if (openAtEnd) Int.MAX_VALUE else 0)
            }

            LaunchedEffect(scrollRequestToken) {
                anchorParagraphIndex = initialParagraphIndex
                anchorCharOffset = if (openAtEnd) Int.MAX_VALUE else 0
            }

            LaunchedEffect(
                bookId,
                chapter.chapterIndex,
                viewportWidthPx,
                viewportHeightPx,
                styleConfig,
                overlayTranslations
            ) {
                isPaginating = true
                pages = ComposeTextPaginator.paginateChapter(
                    bookId = bookId,
                    chapter = chapter,
                    overlayTranslations = overlayTranslations,
                    viewportWidthPx = viewportWidthPx,
                    viewportHeightPx = viewportHeightPx,
                    paragraphSpacingPx = paraSpacingPx,
                    maxImageHeightPx = maxImageHeightPx,
                    dividerHeightPx = dividerHeightPx,
                    styleConfig = styleConfig,
                    bodyStyle = bodyStyle,
                    headingStyle = headingStyle,
                    textMeasurer = textMeasurer
                )
                isPaginating = false
            }

            // Background pre-pagination of the next chapter once current chapter pages are ready
            LaunchedEffect(
                bookId,
                nextChapter?.chapterIndex,
                isPaginating,
                viewportWidthPx,
                viewportHeightPx,
                styleConfig
            ) {
                val targetNext = nextChapter ?: return@LaunchedEffect
                if (isPaginating || pages.isEmpty()) return@LaunchedEffect
                delay(250.milliseconds)
                ComposeTextPaginator.paginateChapter(
                    bookId = bookId,
                    chapter = targetNext,
                    overlayTranslations = emptyMap(),
                    viewportWidthPx = viewportWidthPx,
                    viewportHeightPx = viewportHeightPx,
                    paragraphSpacingPx = paraSpacingPx,
                    maxImageHeightPx = maxImageHeightPx,
                    dividerHeightPx = dividerHeightPx,
                    styleConfig = styleConfig,
                    bodyStyle = bodyStyle,
                    headingStyle = headingStyle,
                    textMeasurer = textMeasurer
                )
            }

            if (isPaginating && pages.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.accentColor)
                }
                return@BoxWithConstraints
            }

            val safePages = pages.ifEmpty { listOf(ReaderPage(0, emptyList())) }
            val resolvedInitialPage = if (anchorCharOffset == Int.MAX_VALUE) {
                safePages.lastIndex
            } else {
                ComposeTextPaginator.findPageIndexForLocation(
                    safePages,
                    anchorParagraphIndex,
                    anchorCharOffset
                ).coerceIn(0, safePages.lastIndex)
            }
            val pagerState = rememberPagerState(
                initialPage = resolvedInitialPage,
                pageCount = { safePages.size }
            )

            LaunchedEffect(pagerState.currentPage, safePages.size) {
                currentPageDisplay = pagerState.currentPage + 1
                totalPagesDisplay = safePages.size
            }

            // Preserve reading paragraph & char offset across re-pagination (font scale, translation, rotation)
            LaunchedEffect(safePages, scrollRequestToken) {
                if (!isPaginating && safePages.isNotEmpty()) {
                    val targetPage = if (anchorCharOffset == Int.MAX_VALUE) {
                        safePages.lastIndex
                    } else {
                        ComposeTextPaginator.findPageIndexForLocation(
                            safePages,
                            anchorParagraphIndex,
                            anchorCharOffset
                        ).coerceIn(0, safePages.lastIndex)
                    }
                    if (targetPage != pagerState.currentPage) {
                        pagerState.scrollToPage(targetPage)
                    }
                }
            }

            // Update persisted paragraph whenever user turns a page
            LaunchedEffect(pagerState.currentPage, isPaginating) {
                if (isPaginating) return@LaunchedEffect
                val firstSlice = safePages.getOrNull(pagerState.currentPage)?.slices?.firstOrNull()
                if (firstSlice != null) {
                    anchorParagraphIndex = firstSlice.paragraph.paragraphIndex
                    anchorCharOffset = firstSlice.startChar
                    onParagraphChanged(firstSlice.paragraph.paragraphIndex)
                }
            }

            // Automatically turn HorizontalPager page when active TTS sentence moves to another page
            LaunchedEffect(
                ttsState.bookId,
                ttsState.isActive,
                ttsState.position.chapterIndex,
                ttsState.position.paragraphIndex,
                ttsState.position.sentenceIndex,
                safePages
            ) {
                if (ttsState.isActive &&
                    ttsState.bookId == bookId &&
                    ttsState.position.chapterIndex == chapter.chapterIndex &&
                    safePages.isNotEmpty()
                ) {
                    val targetPage = ComposeTextPaginator.findPageIndexForTts(
                        pages = safePages,
                        paragraphIndex = ttsState.position.paragraphIndex,
                        sentenceIndex = ttsState.position.sentenceIndex
                    ).coerceIn(0, safePages.lastIndex)
                    if (targetPage != pagerState.currentPage) {
                        pagerState.animateScrollToPage(targetPage)
                    }
                }
            }

            var pagerWidthPx by remember { mutableFloatStateOf(1f) }
            var pagerWindowLeftPx by remember { mutableFloatStateOf(0f) }
            var boundarySwipeDx by remember { mutableFloatStateOf(0f) }
            val currentTapToTurn by rememberUpdatedState(styleConfig.tapToTurnPage)
            val currentPageCount by rememberUpdatedState(safePages.size)
            val currentHasPrevChapter by rememberUpdatedState(hasPrevChapter)
            val currentHasNextChapter by rememberUpdatedState(hasNextChapter)

            fun handleTapAtWindowX(windowX: Float) {
                val relX = ((windowX - pagerWindowLeftPx) / pagerWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                if (currentTapToTurn && relX < 0.28f) {
                    onHideChrome()
                    if (pagerState.currentPage > 0) {
                        coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                    } else if (currentHasPrevChapter) {
                        onPrevChapter()
                    }
                } else if (currentTapToTurn && relX > 0.72f) {
                    onHideChrome()
                    if (pagerState.currentPage < currentPageCount - 1) {
                        coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    } else if (currentHasNextChapter) {
                        onNextChapter()
                    }
                } else {
                    onToggleChrome()
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        pagerWidthPx = coords.size.width.toFloat().coerceAtLeast(1f)
                        pagerWindowLeftPx = coords.positionInWindow().x
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val startPage = pagerState.currentPage
                            val lastPageIdx = currentPageCount - 1
                            var totalDx = 0f
                            var totalDy = 0f
                            var verticalHandled = false
                            var lastPos = down.position
                            boundarySwipeDx = 0f
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    if (!verticalHandled && abs(totalDx) > abs(totalDy) * 1.25f) {
                                        if (startPage == 0 && totalDx >= chapterSwipeThresholdPx &&
                                            pagerState.currentPage == 0 && currentHasPrevChapter
                                        ) {
                                            onHideChrome()
                                            onPrevChapter()
                                        } else if (startPage == lastPageIdx && -totalDx >= chapterSwipeThresholdPx &&
                                            pagerState.currentPage == lastPageIdx && currentHasNextChapter
                                        ) {
                                            onHideChrome()
                                            onNextChapter()
                                        }
                                    }
                                    boundarySwipeDx = 0f
                                    break
                                }
                                totalDx += change.position.x - lastPos.x
                                totalDy += change.position.y - lastPos.y
                                lastPos = change.position
                                if (!verticalHandled && abs(totalDy) > 48f && abs(totalDy) > abs(totalDx) * 1.4f) {
                                    verticalHandled = true
                                    boundarySwipeDx = 0f
                                    if (totalDy > 0f) onShowChrome() else onHideChrome()
                                } else if (!verticalHandled && abs(totalDx) > 16f && abs(totalDx) > abs(totalDy) * 1.25f) {
                                    boundarySwipeDx = when {
                                        startPage == 0 && totalDx > 0f && currentHasPrevChapter -> totalDx
                                        startPage == lastPageIdx && totalDx < 0f && currentHasNextChapter -> totalDx
                                        else -> 0f
                                    }
                                }
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            handleTapAtWindowX(pagerWindowLeftPx + offset.x)
                        }
                    }
            ) { pageIdx ->
                val page = safePages[pageIdx]
                Column(modifier = Modifier.fillMaxSize()) {
                    page.slices.forEachIndexed { sliceIdx, slice ->
                        val para = slice.paragraph
                        when (para.paragraphType) {
                            Paragraph.TYPE_IMAGE -> {
                                val file = para.imageUrl?.let { File(it) }?.takeIf { it.exists() }
                                if (file != null) {
                                    AsyncImage(
                                        model = file,
                                        contentDescription = para.imageAltText,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = maxImageHeightDp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                }
                            }
                            Paragraph.TYPE_DIVIDER -> {
                                HorizontalDivider(
                                    color = palette.chromeDividerColor,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                            else -> {
                                val paraHighlights = highlights.filter { it.paragraphIndex == para.paragraphIndex }
                                val activeTtsSent = if (
                                    ttsState.isActive &&
                                    ttsState.bookId == bookId &&
                                    ttsState.position.chapterIndex == chapter.chapterIndex &&
                                    ttsState.position.paragraphIndex == para.paragraphIndex
                                ) ttsState.position.sentenceIndex else null

                                val isTranslated = overlayTranslations.containsKey(para.paragraphIndex)
                                val annotated = ReaderTextRenderer.buildParagraphAnnotatedString(
                                    paragraph = para,
                                    displayText = slice.displayText,
                                    charOffsetInParagraph = slice.startChar,
                                    highlights = paraHighlights,
                                    activeTtsSentenceIndex = activeTtsSent,
                                    palette = palette,
                                    hasLeadingIndent = slice.isFirstSliceOfParagraph && styleConfig.firstLineIndent,
                                    isTranslatedOverlay = isTranslated
                                )
                                var textWindowLeftPx by remember { mutableFloatStateOf(0f) }
                                var layoutResult by remember(para.paragraphId, slice.startChar, annotated) {
                                    mutableStateOf<TextLayoutResult?>(null)
                                }
                                Text(
                                    text = annotated,
                                    style = if (para.paragraphType == Paragraph.TYPE_HEADING) headingStyle else bodyStyle,
                                    onTextLayout = { layoutResult = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { coords ->
                                            textWindowLeftPx = coords.positionInWindow().x
                                        }
                                        .pointerInput(para.paragraphId, slice.startChar, annotated) {
                                            detectTapGestures(
                                                onTap = { localOffset ->
                                                    val charOffset = layoutResult?.getOffsetForPosition(localOffset)
                                                    val linkAnn = charOffset?.let { off ->
                                                        annotated.getStringAnnotations(
                                                            tag = ReaderTextRenderer.LINK_ANNOTATION_TAG,
                                                            start = off,
                                                            end = off
                                                        ).firstOrNull()
                                                    }
                                                    if (linkAnn != null) {
                                                        val label = annotated.text.substring(
                                                            linkAnn.start.coerceIn(0, annotated.text.length),
                                                            linkAnn.end.coerceIn(0, annotated.text.length)
                                                        )
                                                        onLinkClick(linkAnn.item, label)
                                                    } else {
                                                        handleTapAtWindowX(textWindowLeftPx + localOffset.x)
                                                    }
                                                },
                                                onLongPress = { onParagraphLongPress(para) }
                                            )
                                        }
                                )
                            }
                        }
                        if (sliceIdx < page.slices.lastIndex) {
                            Spacer(modifier = Modifier.height(styleConfig.paragraphSpacingDp.dp))
                        }
                    }
                }
            }

            // Visual edge hints when swiping beyond first/last page to switch chapters
            androidx.compose.animation.AnimatedVisibility(
                visible = boundarySwipeDx > 24f && hasPrevChapter,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 4.dp)
            ) {
                Surface(
                    color = palette.chromeBgColor.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 4.dp
                ) {
                    Text(
                        text = stringResource(
                            if (boundarySwipeDx >= chapterSwipeThresholdPx) R.string.reader_release_prev_chapter_hint
                            else R.string.reader_swipe_prev_chapter_hint
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (boundarySwipeDx >= chapterSwipeThresholdPx) palette.accentColor else palette.primaryTextColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = -boundarySwipeDx > 24f && hasNextChapter,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp)
            ) {
                Surface(
                    color = palette.chromeBgColor.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 4.dp
                ) {
                    Text(
                        text = stringResource(
                            if (-boundarySwipeDx >= chapterSwipeThresholdPx) R.string.reader_release_next_chapter_hint
                            else R.string.reader_swipe_next_chapter_hint
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (-boundarySwipeDx >= chapterSwipeThresholdPx) palette.accentColor else palette.primaryTextColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        if (styleConfig.showBottomProgress) {
            val pageFraction = (currentPageDisplay.toFloat() / totalPagesDisplay.coerceAtLeast(1).toFloat())
                .coerceIn(0f, 1f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                LinearProgressIndicator(
                    progress = { pageFraction },
                    color = palette.accentColor,
                    trackColor = palette.chromeDividerColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = chapter.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Text(
                        text = stringResource(R.string.reader_page_counter, currentPageDisplay, totalPagesDisplay),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.secondaryTextColor
                    )
                }
            }
        }
    }
}
