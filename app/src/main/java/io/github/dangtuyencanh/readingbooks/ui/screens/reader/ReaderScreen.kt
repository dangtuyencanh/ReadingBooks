package io.github.dangtuyencanh.readingbooks.ui.screens.reader

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.service.tts.TtsPlaybackStatus
import io.github.dangtuyencanh.readingbooks.utils.EpubLinkResolver
import io.github.dangtuyencanh.readingbooks.utils.EpubLinkTarget
import io.github.dangtuyencanh.readingbooks.viewmodel.ReaderViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun ReaderScreen(
    onBack: () -> Unit,
    onOpenAiDictionary: (text: String, targetLang: String) -> Unit,
    viewModel: ReaderViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val palette = remember(state.styleConfig.themeKey, systemDark) {
        state.styleConfig.resolvePalette(systemDark)
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val activity = context as? Activity
    val uriHandler = LocalUriHandler.current

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(false) }
    var selectedParagraph by remember { mutableStateOf<Paragraph?>(null) }
    var activeFootnote by remember { mutableStateOf<EpubLinkTarget.Internal?>(null) }

    val handleBookLinkClick: (String, String) -> Unit = { href, label ->
        val currentBook = state.core.bookContent
        val currentCh = state.currentChapter
        if (currentBook != null && currentCh != null) {
            when (val target = EpubLinkResolver.resolve(currentBook, currentCh, href, label)) {
                is EpubLinkTarget.External -> runCatching { uriHandler.openUri(target.url) }
                is EpubLinkTarget.Internal -> {
                    if (target.isFootnote && target.previewText.isNotBlank()) {
                        activeFootnote = target
                    } else {
                        viewModel.goToChapter(target.chapterIndex, target.paragraphIndex)
                    }
                }
                null -> viewModel.notifyLinkNotFound()
            }
        }
    }

    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importCustomFont(uri)
    }

    // Apply keepScreenOn & brightness without resetting the reading session timer on slider drag
    DisposableEffect(activity, state.styleConfig.keepScreenOn, state.styleConfig.useSystemBrightness, state.styleConfig.customBrightness) {
        val window = activity?.window
        if (window != null) {
            if (state.styleConfig.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            val lp = window.attributes
            lp.screenBrightness = if (state.styleConfig.useSystemBrightness) {
                WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            } else {
                state.styleConfig.customBrightness.coerceIn(0.05f, 1.0f)
            }
            window.attributes = lp
        }
        onDispose {
            val w = activity?.window
            if (w != null) {
                w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                w.attributes = w.attributes.apply {
                    screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.flushReadingSession()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.flushReadingSession()
        }
    }

    LaunchedEffect(state.core.snackbarMessage) {
        state.core.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg.asString(context))
            viewModel.consumeSnackbar()
        }
    }

    // Auto-switch chapter when active TTS advances into the next chapter
    LaunchedEffect(state.ttsState.isActive, state.ttsState.bookId, state.ttsState.position.chapterIndex) {
        if ((state.ttsState.isActive &&
                state.ttsState.bookId == viewModel.bookId &&
                state.ttsState.position.chapterIndex != state.core.currentChapterIndex)
        ) {
            viewModel.goToChapter(state.ttsState.position.chapterIndex, state.ttsState.position.paragraphIndex)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgColor)
    ) {
        when {
            state.core.isLoading -> {
                CircularProgressIndicator(
                    color = palette.accentColor,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            state.core.errorMessage != null || state.currentChapter == null || state.core.bookContent == null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = state.core.errorMessage?.asString() ?: stringResource(R.string.reader_empty_content),
                        color = palette.primaryTextColor,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = onBack) { Text(stringResource(R.string.btn_back)) }
                        Button(onClick = viewModel::reloadBook) { Text(stringResource(R.string.btn_retry)) }
                    }
                }
            }
            else -> {
                val chapter = state.currentChapter
                val book = state.core.bookContent
                if (chapter != null && book != null) {
                    val isChromeVisibleState by rememberUpdatedState(state.core.isChromeVisible)
                    val isPaginatedState by rememberUpdatedState(
                        state.styleConfig.paginatedMode ||
                            (book.fileFormat == BookFileFormat.PDF && state.styleConfig.pdfOriginalPageMode)
                    )
                    var suppressChromeOnTopPull by remember { mutableStateOf(false) }
                    val suppressChromeRevealState by rememberUpdatedState(suppressChromeOnTopPull)
                    val chromeAutoHideNestedScroll = remember {
                        var downAccum = 0f
                        var upAccum = 0f
                        var horizAccum = 0f
                        object : NestedScrollConnection {
                            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                if (source != NestedScrollSource.UserInput) return super.onPreScroll(available, source)
                                if (isPaginatedState) {
                                    if (isChromeVisibleState) {
                                        horizAccum += abs(available.x)
                                        if (horizAccum > 20f) {
                                            horizAccum = 0f
                                            viewModel.hideChrome()
                                        }
                                    } else {
                                        horizAccum = 0f
                                    }
                                    return super.onPreScroll(available, source)
                                }
                                val dy = available.y
                                if (dy < 0f) {
                                    upAccum = 0f
                                    if (isChromeVisibleState) {
                                        downAccum += -dy
                                        if (downAccum > 20f) {
                                            downAccum = 0f
                                            viewModel.hideChrome()
                                        }
                                    }
                                } else if (dy > 0f) {
                                    downAccum = 0f
                                    if (!isChromeVisibleState && !suppressChromeRevealState) {
                                        upAccum += dy
                                        if (upAccum > 24f) {
                                            upAccum = 0f
                                            viewModel.showChrome()
                                        }
                                    }
                                }
                                return super.onPreScroll(available, source)
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .nestedScroll(chromeAutoHideNestedScroll)
                    ) {
                        if (state.core.isOverlayEnabled) {
                            Surface(
                                color = palette.chromeBgColor,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (state.core.isOverlayTranslating) {
                                            stringResource(
                                                R.string.reader_translating_progress,
                                                state.core.overlayTranslatedCount,
                                                state.core.overlayTotalCount
                                            )
                                        } else {
                                            stringResource(
                                                R.string.reader_overlay_banner,
                                                state.styleConfig.overlayTargetLang.uppercase()
                                            )
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.primaryTextColor
                                    )
                                    IconButton(onClick = viewModel::toggleOverlayTranslation) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.reader_close_overlay_translation),
                                            tint = palette.primaryTextColor
                                        )
                                    }
                                }
                            }
                        }

                        val isPdfOriginalActive = book.fileFormat == BookFileFormat.PDF &&
                            state.styleConfig.pdfOriginalPageMode &&
                            !state.core.bookStoragePath.isNullOrBlank()

                        if (isPdfOriginalActive) {
                            PdfOriginalPageViewer(
                                pdfFilePath = state.core.bookStoragePath.orEmpty(),
                                currentChapterIndex = state.core.currentChapterIndex,
                                totalChapters = book.chapters.size,
                                jumpRequestToken = state.core.scrollRequestToken,
                                styleConfig = state.styleConfig,
                                palette = palette,
                                onToggleChrome = viewModel::toggleChrome,
                                onShowChrome = viewModel::showChrome,
                                onHideChrome = viewModel::hideChrome,
                                onPageChanged = viewModel::onPdfPageChanged,
                                modifier = Modifier.weight(1f)
                            )
                        } else if (state.styleConfig.paginatedMode) {
                            ReaderHorizontalPager(
                                bookId = viewModel.bookId,
                                chapter = chapter,
                                nextChapter = book.chapters.getOrNull(chapter.chapterIndex + 1),
                                hasPrevChapter = state.core.currentChapterIndex > 0,
                                hasNextChapter = state.core.currentChapterIndex < book.chapters.lastIndex,
                                initialParagraphIndex = state.core.currentParagraphIndex,
                                openAtEnd = state.core.openChapterAtEnd,
                                scrollRequestToken = state.core.scrollRequestToken,
                                styleConfig = state.styleConfig,
                                palette = palette,
                                highlights = state.chapterHighlights,
                                overlayTranslations = state.core.overlayTranslations,
                                ttsState = state.ttsState,
                                onToggleChrome = viewModel::toggleChrome,
                                onShowChrome = viewModel::showChrome,
                                onHideChrome = viewModel::hideChrome,
                                onParagraphLongPress = { selectedParagraph = it },
                                onParagraphChanged = viewModel::onVisibleParagraphChanged,
                                onLinkClick = handleBookLinkClick,
                                onNextChapter = viewModel::nextChapter,
                                onPrevChapter = { viewModel.previousChapter(openAtEnd = true) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            // Vertical scroll mode
                            val listState = rememberLazyListState(
                                initialFirstVisibleItemIndex = state.core.currentParagraphIndex.coerceIn(0, (chapter.paragraphs.size - 1).coerceAtLeast(0))
                            )
                            val fontFamily = remember(state.styleConfig.fontKey) {
                                ReaderTextRenderer.resolveFontFamily(state.styleConfig.fontKey)
                            }
                            val density = LocalDensity.current

                            LaunchedEffect(chapter.chapterIndex, state.core.scrollRequestToken) {
                                listState.scrollToItem(
                                    state.core.currentParagraphIndex.coerceIn(0, (chapter.paragraphs.size - 1).coerceAtLeast(0))
                                )
                                if (state.core.openChapterAtEnd) {
                                    while (listState.canScrollForward) {
                                        listState.scroll { scrollBy(10_000f) }
                                    }
                                }
                            }

                            LaunchedEffect(listState) {
                                snapshotFlow { listState.firstVisibleItemIndex }
                                    .distinctUntilChanged()
                                    .collect { idx -> viewModel.onVisibleParagraphChanged(idx) }
                            }

                            // Smooth continuous auto-scroll loop
                            LaunchedEffect(state.core.isAutoScrolling, state.styleConfig.autoScrollSpeed) {
                                if (!state.core.isAutoScrolling) return@LaunchedEffect
                                val basePxPerSec = with(density) { 48.dp.toPx() }
                                while (state.core.isAutoScrolling) {
                                    currentCoroutineContext().ensureActive()
                                    if (listState.isScrollInProgress) {
                                        delay(100.milliseconds)
                                        continue
                                    }
                                    try {
                                        listState.scroll {
                                            var lastNanos = 0L
                                            while (state.core.isAutoScrolling) {
                                                val canContinue = withFrameNanos { frameNanos ->
                                                    if (lastNanos == 0L) {
                                                        lastNanos = frameNanos
                                                        true
                                                    } else {
                                                        val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                                                        lastNanos = frameNanos
                                                        if (!listState.canScrollForward) {
                                                            false
                                                        } else {
                                                            scrollBy(basePxPerSec * state.styleConfig.autoScrollSpeed * dtSec)
                                                            true
                                                        }
                                                    }
                                                }
                                                if (!canContinue) break
                                            }
                                        }
                                        if (!listState.canScrollForward) {
                                            viewModel.stopAutoScroll()
                                            break
                                        }
                                    } catch (_: CancellationException) {
                                        currentCoroutineContext().ensureActive()
                                        // User manually dragged; pause briefly before resuming auto-scroll
                                        delay(400.milliseconds)
                                    }
                                }
                            }

                            // Auto-scroll to active TTS paragraph
                            LaunchedEffect(state.ttsState.isActive, state.ttsState.position) {
                                if (state.ttsState.isActive &&
                                    state.ttsState.bookId == viewModel.bookId &&
                                    state.ttsState.position.chapterIndex == chapter.chapterIndex &&
                                    state.ttsState.position.paragraphIndex in chapter.paragraphs.indices
                                ) {
                                    listState.animateScrollToItem(state.ttsState.position.paragraphIndex)
                                }
                            }

                            val bodyStyle = TextStyle(
                                fontFamily = fontFamily,
                                fontSize = (18f * state.styleConfig.fontScale).sp,
                                lineHeight = (18f * state.styleConfig.fontScale * state.styleConfig.lineSpacingMultiplier).sp,
                                color = palette.textColor,
                                textAlign = if (state.styleConfig.justified) TextAlign.Justify else TextAlign.Start
                            )
                            val headingStyle = TextStyle(
                                fontFamily = fontFamily,
                                fontSize = (22f * state.styleConfig.fontScale).sp,
                                lineHeight = (22f * state.styleConfig.fontScale * 1.35f).sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.primaryTextColor
                            )

                            val hasPrevChapter by rememberUpdatedState(state.core.currentChapterIndex > 0)
                            val hasNextChapter by rememberUpdatedState(state.core.currentChapterIndex < book.chapters.lastIndex)
                            val chapterPullThresholdPx = with(density) { 72.dp.toPx() }
                            var boundaryPullDy by remember(chapter.chapterIndex) { mutableFloatStateOf(0f) }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .pointerInput(chapter.chapterIndex) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(
                                                requireUnconsumed = false,
                                                pass = PointerEventPass.Initial
                                            )
                                            val startedAtTop = !listState.canScrollBackward
                                            val startedAtBottom = !listState.canScrollForward
                                            var totalDx = 0f
                                            var totalDy = 0f
                                            var lastPos = down.position
                                            boundaryPullDy = 0f
                                            suppressChromeOnTopPull = false
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                if (!change.pressed) {
                                                    if (abs(totalDy) > abs(totalDx) * 1.2f) {
                                                        if (startedAtTop && totalDy >= chapterPullThresholdPx &&
                                                            !listState.canScrollBackward && hasPrevChapter
                                                        ) {
                                                            viewModel.hideChrome()
                                                            viewModel.previousChapter(openAtEnd = true)
                                                        } else if (startedAtBottom && -totalDy >= chapterPullThresholdPx &&
                                                            !listState.canScrollForward && hasNextChapter
                                                        ) {
                                                            viewModel.hideChrome()
                                                            viewModel.nextChapter()
                                                        }
                                                    }
                                                    boundaryPullDy = 0f
                                                    suppressChromeOnTopPull = false
                                                    break
                                                }
                                                totalDx += change.position.x - lastPos.x
                                                totalDy += change.position.y - lastPos.y
                                                lastPos = change.position
                                                if (abs(totalDy) > 16f && abs(totalDy) > abs(totalDx) * 1.2f) {
                                                    val nextPull = when {
                                                        startedAtTop && totalDy > 0f && !listState.canScrollBackward && hasPrevChapter -> totalDy
                                                        startedAtBottom && totalDy < 0f && !listState.canScrollForward && hasNextChapter -> totalDy
                                                        else -> 0f
                                                    }
                                                    boundaryPullDy = nextPull
                                                    suppressChromeOnTopPull = nextPull > 0f
                                                } else {
                                                    boundaryPullDy = 0f
                                                    suppressChromeOnTopPull = false
                                                }
                                            }
                                        }
                                    }
                            ) {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(
                                        start = state.styleConfig.horizontalMarginDp.dp,
                                        end = state.styleConfig.horizontalMarginDp.dp,
                                        top = 68.dp,
                                        bottom = 80.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(state.styleConfig.paragraphSpacingDp.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(Unit) {
                                            detectTapGestures(onTap = { viewModel.toggleChrome() })
                                        }
                                ) {
                                    items(chapter.paragraphs, key = { it.paragraphId }) { para ->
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
                                                            .heightIn(max = 320.dp)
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
                                                val translated = state.core.overlayTranslations[para.paragraphIndex]
                                                val baseText = translated?.takeIf { it.isNotBlank() } ?: para.fullText
                                                val withIndent = if (para.paragraphType == Paragraph.TYPE_BODY && state.styleConfig.firstLineIndent) {
                                                    "\u3000\u3000$baseText"
                                                } else baseText
                                                val paraHighlights = state.chapterHighlights.filter { it.paragraphIndex == para.paragraphIndex }
                                                val activeTtsSent = if (
                                                    state.ttsState.isActive &&
                                                    state.ttsState.bookId == viewModel.bookId &&
                                                    state.ttsState.position.chapterIndex == chapter.chapterIndex &&
                                                    state.ttsState.position.paragraphIndex == para.paragraphIndex
                                                ) state.ttsState.position.sentenceIndex else null

                                                val annotated = ReaderTextRenderer.buildParagraphAnnotatedString(
                                                    paragraph = para,
                                                    displayText = withIndent,
                                                    charOffsetInParagraph = 0,
                                                    highlights = paraHighlights,
                                                    activeTtsSentenceIndex = activeTtsSent,
                                                    palette = palette,
                                                    hasLeadingIndent = state.styleConfig.firstLineIndent,
                                                    isTranslatedOverlay = translated != null
                                                )
                                                var textLayoutResult by remember(para.paragraphId, annotated) {
                                                    mutableStateOf<TextLayoutResult?>(null)
                                                }
                                                Text(
                                                    text = annotated,
                                                    style = if (para.paragraphType == Paragraph.TYPE_HEADING) headingStyle else bodyStyle,
                                                    onTextLayout = { textLayoutResult = it },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .pointerInput(para.paragraphId, annotated) {
                                                            detectTapGestures(
                                                                onTap = { tapOffset ->
                                                                    val charOffset = textLayoutResult?.getOffsetForPosition(tapOffset)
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
                                                                        handleBookLinkClick(linkAnn.item, label)
                                                                    } else {
                                                                        viewModel.toggleChrome()
                                                                    }
                                                                },
                                                                onLongPress = { selectedParagraph = para }
                                                            )
                                                        }
                                                )
                                            }
                                        }
                                    }
                                }

                                // Top / bottom pull hints to switch chapters in vertical scroll mode
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = boundaryPullDy > 24f && hasPrevChapter,
                                    enter = fadeIn(),
                                    exit = fadeOut(),
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = if (state.core.isChromeVisible) 68.dp else 12.dp)
                                ) {
                                    Surface(
                                        color = palette.chromeBgColor.copy(alpha = 0.94f),
                                        shape = RoundedCornerShape(20.dp),
                                        shadowElevation = 4.dp
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (boundaryPullDy >= chapterPullThresholdPx) R.string.reader_release_prev_chapter_hint
                                                else R.string.reader_swipe_prev_chapter_hint
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (boundaryPullDy >= chapterPullThresholdPx) palette.accentColor else palette.primaryTextColor,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }

                                androidx.compose.animation.AnimatedVisibility(
                                    visible = -boundaryPullDy > 24f && hasNextChapter,
                                    enter = fadeIn(),
                                    exit = fadeOut(),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = if (state.core.isChromeVisible) 76.dp else 16.dp)
                                ) {
                                    Surface(
                                        color = palette.chromeBgColor.copy(alpha = 0.94f),
                                        shape = RoundedCornerShape(20.dp),
                                        shadowElevation = 4.dp
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (-boundaryPullDy >= chapterPullThresholdPx) R.string.reader_release_next_chapter_hint
                                                else R.string.reader_swipe_next_chapter_hint
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (-boundaryPullDy >= chapterPullThresholdPx) palette.accentColor else palette.primaryTextColor,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }

                            if (state.styleConfig.showBottomProgress) {
                                val verticalProgress by remember(chapter.chapterIndex, chapter.paragraphs.size) {
                                    derivedStateOf {
                                        val total = chapter.paragraphs.size
                                        if (total <= 0) {
                                            0f
                                        } else if (!listState.canScrollForward) {
                                            1f
                                        } else if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                                            0f
                                        } else {
                                            val visibleCount = listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
                                            val maxFirst = (total - visibleCount).coerceAtLeast(1)
                                            (listState.firstVisibleItemIndex.toFloat() / maxFirst.toFloat()).coerceIn(0f, 1f)
                                        }
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            horizontal = state.styleConfig.horizontalMarginDp.dp,
                                            vertical = 6.dp
                                        )
                                ) {
                                    LinearProgressIndicator(
                                        progress = { verticalProgress },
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
                                            text = "${(verticalProgress * 100f).roundToInt()}% • ${chapter.chapterNumber}/${book.chapters.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.secondaryTextColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top Overlay Chrome
        AnimatedVisibility(
            visible = state.core.isChromeVisible,
            enter = slideInVertically(tween(240, easing = FastOutSlowInEasing)) { -it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { -it } + fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                color = palette.chromeBgColor.copy(alpha = 0.96f),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.btn_back),
                            tint = palette.primaryTextColor
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.core.bookContent?.title.orEmpty(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.primaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = state.currentChapter?.title.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.secondaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (state.core.bookContent?.fileFormat == BookFileFormat.PDF) {
                        IconButton(
                            onClick = { viewModel.updateStyle { it.copy(pdfOriginalPageMode = !it.pdfOriginalPageMode) } }
                        ) {
                            Icon(
                                Icons.Rounded.PictureAsPdf,
                                contentDescription = stringResource(R.string.reader_pdf_display_mode),
                                tint = if (state.styleConfig.pdfOriginalPageMode) palette.accentColor else palette.primaryTextColor
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.toggleBookmarkAt() }) {
                        Icon(
                            if (state.isCurrentPositionBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = stringResource(
                                if (state.isCurrentPositionBookmarked) R.string.reader_bookmark_remove else R.string.reader_bookmark_add
                            ),
                            tint = palette.accentColor
                        )
                    }
                    IconButton(onClick = { showSearchSheet = true }) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.reader_search),
                            tint = palette.primaryTextColor
                        )
                    }
                    IconButton(onClick = { showAiSheet = true }) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = stringResource(R.string.reader_ai_assistant),
                            tint = palette.accentColor
                        )
                    }
                }
            }
        }

        // Floating Active Control Bars (TTS and/or Auto-Scroll)
        val isPaginatedOrOriginal = state.styleConfig.paginatedMode ||
            (state.core.bookContent?.fileFormat == BookFileFormat.PDF && state.styleConfig.pdfOriginalPageMode)
        val hasTtsBar = state.ttsState.isActive && state.ttsState.bookId == viewModel.bookId
        val hasAutoScrollBar = state.core.isAutoScrolling && !isPaginatedOrOriginal
        val floatingBottomPadding by animateDpAsState(
            targetValue = if (state.core.isChromeVisible) 76.dp else 16.dp,
            animationSpec = tween(240, easing = FastOutSlowInEasing),
            label = "floatingBarBottomPadding"
        )
        if (hasTtsBar || hasAutoScrollBar) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = floatingBottomPadding, start = 16.dp, end = 16.dp)
            ) {
                if (hasAutoScrollBar) {
                    Surface(
                        color = palette.chromeBgColor.copy(alpha = 0.96f),
                        shape = RoundedCornerShape(24.dp),
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    viewModel.updateStyle { cfg ->
                                        val next = (((cfg.autoScrollSpeed - 0.2f) * 10f).roundToInt() / 10f).coerceIn(0.5f, 3.0f)
                                        cfg.copy(autoScrollSpeed = next)
                                    }
                                },
                                enabled = state.styleConfig.autoScrollSpeed > 0.55f
                            ) {
                                Icon(
                                    Icons.Rounded.Remove,
                                    contentDescription = stringResource(R.string.reader_auto_scroll_slower),
                                    tint = palette.primaryTextColor
                                )
                            }
                            Text(
                                text = String.format(LocalLocale.current.platformLocale, "%.1fx", state.styleConfig.autoScrollSpeed),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accentColor,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            IconButton(
                                onClick = {
                                    viewModel.updateStyle { cfg ->
                                        val next = (((cfg.autoScrollSpeed + 0.2f) * 10f).roundToInt() / 10f).coerceIn(0.5f, 3.0f)
                                        cfg.copy(autoScrollSpeed = next)
                                    }
                                },
                                enabled = state.styleConfig.autoScrollSpeed < 2.95f
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.reader_auto_scroll_faster),
                                    tint = palette.primaryTextColor
                                )
                            }
                            IconButton(onClick = viewModel::stopAutoScroll) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.reader_auto_scroll_stop),
                                    tint = palette.secondaryTextColor
                                )
                            }
                        }
                    }
                }

                if (hasTtsBar) {
                    Surface(
                        color = palette.chromeBgColor,
                        shape = RoundedCornerShape(16.dp),
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = viewModel::ttsPrevSentence) {
                                Icon(
                                    Icons.Rounded.SkipPrevious,
                                    contentDescription = stringResource(R.string.audio_prev_sentence),
                                    tint = palette.primaryTextColor
                                )
                            }
                            IconButton(onClick = viewModel::toggleTtsPlayPause) {
                                Icon(
                                    if (state.ttsState.status == TtsPlaybackStatus.PLAYING) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(
                                        if (state.ttsState.status == TtsPlaybackStatus.PLAYING) R.string.audio_pause else R.string.audio_play
                                    ),
                                    tint = palette.accentColor
                                )
                            }
                            IconButton(onClick = viewModel::ttsNextSentence) {
                                Icon(
                                    Icons.Rounded.SkipNext,
                                    contentDescription = stringResource(R.string.audio_next_sentence),
                                    tint = palette.primaryTextColor
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(onClick = viewModel::stopTts) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.audio_stop),
                                    tint = palette.secondaryTextColor
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Overlay Chrome
        AnimatedVisibility(
            visible = state.core.isChromeVisible,
            enter = slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = palette.chromeBgColor.copy(alpha = 0.96f),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showTocSheet = true }) {
                        Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = stringResource(R.string.reader_toc), tint = palette.primaryTextColor)
                    }
                    if (!isPaginatedOrOriginal) {
                        IconButton(onClick = viewModel::toggleAutoScroll) {
                            Icon(
                                Icons.Rounded.KeyboardDoubleArrowDown,
                                contentDescription = stringResource(R.string.reader_auto_scroll),
                                tint = if (state.core.isAutoScrolling) palette.accentColor else palette.primaryTextColor
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.startTtsFrom() }) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = stringResource(R.string.reader_tts_action), tint = palette.primaryTextColor)
                    }
                    IconButton(onClick = viewModel::toggleOverlayTranslation) {
                        Icon(
                            Icons.Rounded.Translate,
                            contentDescription = stringResource(R.string.reader_translate_action),
                            tint = if (state.core.isOverlayEnabled) palette.accentColor else palette.primaryTextColor
                        )
                    }
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.reader_settings), tint = palette.primaryTextColor)
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 72.dp)
        )
    }

    if (showSettingsSheet) {
        ReaderSettingsSheet(
            style = state.styleConfig,
            isPdfBook = state.core.bookContent?.fileFormat == BookFileFormat.PDF,
            isAutoScrolling = state.core.isAutoScrolling,
            customFonts = state.customFonts,
            onUpdateStyle = viewModel::updateStyle,
            onToggleAutoScroll = viewModel::toggleAutoScroll,
            onImportFontClick = { fontPicker.launch(arrayOf("*/*")) },
            onDeleteFont = viewModel::deleteCustomFont,
            onDismiss = { showSettingsSheet = false }
        )
    }
    activeFootnote?.let { footnote ->
        AlertDialog(
            onDismissRequest = { activeFootnote = null },
            title = {
                Text(
                    text = footnote.chapterTitle.ifBlank { stringResource(R.string.reader_footnote_title) }
                )
            },
            text = { Text(footnote.previewText) },
            confirmButton = {
                TextButton(
                    onClick = {
                        activeFootnote = null
                        viewModel.goToChapter(footnote.chapterIndex, footnote.paragraphIndex)
                    }
                ) {
                    Text(stringResource(R.string.reader_link_jump))
                }
            },
            dismissButton = {
                TextButton(onClick = { activeFootnote = null }) {
                    Text(stringResource(R.string.btn_close))
                }
            }
        )
    }
    if (showTocSheet) {
        TocAndAnnotationsSheet(
            chapters = state.core.bookContent?.chapters.orEmpty(),
            currentChapterIndex = state.core.currentChapterIndex,
            bookmarks = state.bookmarks,
            highlights = state.highlights,
            onSelectChapter = { viewModel.goToChapter(it, 0) },
            onJumpTo = { ch, p -> viewModel.goToChapter(ch, p) },
            onDeleteBookmark = viewModel::deleteBookmark,
            onDeleteHighlight = viewModel::deleteHighlight,
            onDismiss = { showTocSheet = false }
        )
    }
    if (showSearchSheet) {
        BookSearchSheet(
            hits = state.core.searchHits,
            onSearch = viewModel::searchInBook,
            onJumpTo = { ch, p -> viewModel.goToChapter(ch, p) },
            onDismiss = { showSearchSheet = false }
        )
    }
    if (showAiSheet) {
        ReaderAiChatSheet(
            messages = state.aiChatMessages,
            isThinking = state.core.isAiThinking,
            onSendQuestion = viewModel::sendReaderAiQuestion,
            onClearChat = viewModel::clearAiChat,
            onDismiss = { showAiSheet = false }
        )
    }
    selectedParagraph?.let { para ->
        ParagraphActionSheet(
            paragraph = para,
            onHighlight = { colorHex, note -> viewModel.addHighlight(para, colorHex, note) },
            onBookmark = { viewModel.toggleBookmarkAt(para.paragraphIndex) },
            onOpenAiDictionary = { txt -> onOpenAiDictionary(txt, state.styleConfig.overlayTargetLang) },
            onPlayTtsFromHere = { viewModel.startTtsFrom(para.paragraphIndex) },
            onDismiss = { selectedParagraph = null }
        )
    }
}
