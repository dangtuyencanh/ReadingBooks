package io.github.dangtuyencanh.readingbooks.ui.screens.reader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.domain.model.ReaderStyleConfig
import io.github.dangtuyencanh.readingbooks.domain.model.ReaderThemePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

private class PdfRenderSession(
    val pfd: ParcelFileDescriptor,
    val renderer: PdfRenderer
) {
    val mutex = Mutex()
    val pageCount: Int get() = renderer.pageCount

    private val maxCacheBytes = 40 * 1024 * 1024
    private val cache = object : LruCache<Int, Bitmap>(maxCacheBytes) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }

    suspend fun getOrRenderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? {
        cache.get(pageIndex)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                cache.get(pageIndex)?.let { cached ->
                    if (!cached.isRecycled) return@withLock cached
                }
                if (pageIndex !in 0 until pageCount) return@withLock null
                runCatching {
                    renderer.openPage(pageIndex).use { page ->
                        val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val w = targetWidthPx.coerceIn(480, 2200)
                        val h = (w * aspect).toInt().coerceIn(480, 3400)
                        val bmp = createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        cache.put(pageIndex, bmp)
                        bmp
                    }
                }.getOrNull()
            }
        }
    }

    fun close() {
        runCatching { renderer.close() }
        runCatching { pfd.close() }
        cache.evictAll()
    }
}

@Composable
fun PdfOriginalPageViewer(
    pdfFilePath: String,
    currentChapterIndex: Int,
    totalChapters: Int,
    jumpRequestToken: Int,
    styleConfig: ReaderStyleConfig,
    palette: ReaderThemePalette,
    onToggleChrome: () -> Unit,
    onShowChrome: () -> Unit,
    onHideChrome: () -> Unit,
    onPageChanged: (pageIndex: Int, totalPages: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val session = remember(pdfFilePath) {
        runCatching {
            val file = File(pdfFilePath)
            if (!file.exists()) null
            else {
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                PdfRenderSession(pfd, PdfRenderer(pfd))
            }
        }.getOrNull()
    }

    DisposableEffect(session) {
        onDispose { session?.close() }
    }

    if (session == null || session.pageCount <= 0) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.reader_pdf_render_error),
                color = palette.primaryTextColor
            )
        }
        return
    }

    val totalPages = session.pageCount
    fun chapterToPage(chIdx: Int): Int =
        ((chIdx.toFloat() / totalChapters.coerceAtLeast(1)) * totalPages)
            .toInt()
            .coerceIn(0, totalPages - 1)

    val pagerState = rememberPagerState(
        initialPage = chapterToPage(currentChapterIndex),
        pageCount = { totalPages }
    )
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current

    LaunchedEffect(jumpRequestToken) {
        if (jumpRequestToken > 0) {
            val target = chapterToPage(currentChapterIndex)
            if (target != pagerState.currentPage) {
                pagerState.scrollToPage(target)
            }
        }
    }

    LaunchedEffect(pagerState.currentPage, totalPages) {
        onPageChanged(pagerState.currentPage, totalPages)
    }

    var isZoomedIn by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bgColor)
    ) {
        val targetRenderWidthPx = with(density) { (maxWidth.toPx() * 1.4f).toInt().coerceIn(720, 2200) }
        val currentTapToTurn by rememberUpdatedState(styleConfig.tapToTurnPage)

        Column(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !isZoomedIn,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(isZoomedIn) {
                        if (isZoomedIn) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            var totalDx = 0f
                            var totalDy = 0f
                            var handled = false
                            var lastPos = down.position
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed || event.changes.size > 1) break
                                totalDx += change.position.x - lastPos.x
                                totalDy += change.position.y - lastPos.y
                                lastPos = change.position
                                if (!handled && abs(totalDy) > 48f && abs(totalDy) > abs(totalDx) * 1.4f) {
                                    handled = true
                                    if (totalDy > 0f) onShowChrome() else onHideChrome()
                                }
                            }
                        }
                    }
            ) { pageIndex ->
                var bitmap by remember(session, pageIndex, targetRenderWidthPx) {
                    mutableStateOf<Bitmap?>(null)
                }
                var failed by remember(session, pageIndex) { mutableStateOf(false) }
                var scale by remember(pageIndex) { mutableFloatStateOf(1f) }
                var offset by remember(pageIndex) { mutableStateOf(Offset.Zero) }
                var containerWidthPx by remember { mutableIntStateOf(1) }

                LaunchedEffect(pageIndex, pagerState.currentPage) {
                    if (pageIndex == pagerState.currentPage) {
                        isZoomedIn = scale > 1.05f
                    }
                }

                LaunchedEffect(session, pageIndex, targetRenderWidthPx) {
                    val rendered = session.getOrRenderPage(pageIndex, targetRenderWidthPx)
                    bitmap = rendered
                    failed = rendered == null
                    // Warm adjacent page asynchronously
                    if (pageIndex + 1 < totalPages) {
                        launch(Dispatchers.IO) {
                            session.getOrRenderPage(pageIndex + 1, targetRenderWidthPx)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(pageIndex, totalPages) {
                            containerWidthPx = size.width.coerceAtLeast(1)
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.05f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                        isZoomedIn = false
                                    } else {
                                        scale = 2.2f
                                        isZoomedIn = true
                                    }
                                },
                                onTap = { tapPos ->
                                    if (scale <= 1.05f && currentTapToTurn) {
                                        val relX = (tapPos.x / containerWidthPx.toFloat()).coerceIn(0f, 1f)
                                        when {
                                            relX < 0.25f && pageIndex > 0 -> {
                                                onHideChrome()
                                                coroutineScope.launch { pagerState.animateScrollToPage(pageIndex - 1) }
                                            }
                                            relX > 0.75f && pageIndex < totalPages - 1 -> {
                                                onHideChrome()
                                                coroutineScope.launch { pagerState.animateScrollToPage(pageIndex + 1) }
                                            }
                                            else -> onToggleChrome()
                                        }
                                    } else {
                                        onToggleChrome()
                                    }
                                }
                            )
                        }
                        .pointerInput(pageIndex) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    if (pressedCount >= 2 || scale > 1.05f) {
                                        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                                        if (nextScale <= 1.05f) {
                                            scale = 1f
                                            offset = Offset.Zero
                                            isZoomedIn = false
                                        } else {
                                            val maxX = size.width * (nextScale - 1f) / 2f
                                            val maxY = size.height * (nextScale - 1f) / 2f
                                            val nextOffset = offset + panChange * nextScale
                                            scale = nextScale
                                            offset = Offset(
                                                x = nextOffset.x.coerceIn(-maxX, maxX),
                                                y = nextOffset.y.coerceIn(-maxY, maxY)
                                            )
                                            isZoomedIn = true
                                        }
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = bitmap
                    when {
                        bmp != null && !bmp.isRecycled -> {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = stringResource(R.string.reader_page_counter, pageIndex + 1, totalPages),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = offset.x
                                        translationY = offset.y
                                    }
                            )
                        }
                        failed -> {
                            Text(
                                text = stringResource(R.string.reader_pdf_render_error),
                                color = palette.secondaryTextColor
                            )
                        }
                        else -> {
                            CircularProgressIndicator(color = palette.accentColor)
                        }
                    }
                }
            }

            if (styleConfig.showBottomProgress) {
                val pdfFraction = ((pagerState.currentPage + 1).toFloat() / totalPages.coerceAtLeast(1).toFloat())
                    .coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { pdfFraction },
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
                            text = stringResource(R.string.reader_pdf_original_mode),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.secondaryTextColor
                        )
                        Text(
                            text = stringResource(R.string.reader_page_counter, pagerState.currentPage + 1, totalPages),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.secondaryTextColor
                        )
                    }
                }
            }
        }
    }
}
