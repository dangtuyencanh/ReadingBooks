package io.github.dangtuyencanh.readingbooks.ui.screens.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookEntity
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.viewmodel.LibraryFilterTab
import io.github.dangtuyencanh.readingbooks.viewmodel.LibraryListItem
import io.github.dangtuyencanh.readingbooks.viewmodel.LibraryViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpenBookDetail: (Int) -> Unit,
    onOpenReader: (Int) -> Unit,
    onOpenTtsPlayer: (Int) -> Unit,
    onOpenOpds: () -> Unit,
    onOpenAudioLibrary: () -> Unit,
    onBarVisibilityFraction: (Float) -> Unit = {},
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()

    var showDisplaySheet by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var isSearchFocused by remember { mutableStateOf(false) }
    var activeBookOptions by remember { mutableStateOf<BookEntity?>(null) }
    var pendingDeleteBook by remember { mutableStateOf<BookEntity?>(null) }
    var activeSeriesGroup by remember { mutableStateOf<LibraryListItem.SeriesGroup?>(null) }

    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val emptyScrollState = rememberScrollState()

    var headerHeightPx by remember { mutableIntStateOf(0) }
    var headerOffsetPx by remember { mutableFloatStateOf(0f) }
    var snapJob by remember { mutableStateOf<Job?>(null) }

    fun snapHeaderTo(target: Float) {
        snapJob?.cancel()
        if (abs(headerOffsetPx - target) < 0.5f) {
            headerOffsetPx = target
            return
        }
        snapJob = coroutineScope.launch {
            animate(
                initialValue = headerOffsetPx,
                targetValue = target,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            ) { value, _ ->
                headerOffsetPx = value
            }
        }
    }

    val isEmptyState = state.allBookCount == 0 && !state.isImporting
    val isAtTop by remember(state.prefs.isGridMode, isEmptyState) {
        derivedStateOf {
            when {
                isEmptyState -> emptyScrollState.value == 0
                state.prefs.isGridMode ->
                    gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
                else ->
                    listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
            }
        }
    }
    val canScrollList by remember(state.prefs.isGridMode, isEmptyState) {
        derivedStateOf {
            when {
                isEmptyState -> emptyScrollState.canScrollForward || emptyScrollState.canScrollBackward
                state.prefs.isGridMode -> gridState.canScrollForward || gridState.canScrollBackward
                else -> listState.canScrollForward || listState.canScrollBackward
            }
        }
    }

    val canHideBars = state.filter.query.isBlank() && canScrollList

    LaunchedEffect(canHideBars, isAtTop) {
        if (!canHideBars || isAtTop) {
            snapHeaderTo(0f)
        }
    }

    val visibilityFraction = if (headerHeightPx > 0) {
        (1f + (headerOffsetPx / headerHeightPx.toFloat())).coerceIn(0f, 1f)
    } else 1f

    LaunchedEffect(visibilityFraction) {
        onBarVisibilityFraction(visibilityFraction)
    }

    DisposableEffect(Unit) {
        onDispose { onBarVisibilityFraction(1f) }
    }

    val currentCanHide by rememberUpdatedState(canHideBars)
    val currentHeaderHeightPx by rememberUpdatedState(headerHeightPx)

    val barsAutoHideNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || !currentCanHide || currentHeaderHeightPx <= 0) {
                    return super.onPreScroll(available, source)
                }
                snapJob?.cancel()
                val minOffset = -currentHeaderHeightPx.toFloat()
                headerOffsetPx = (headerOffsetPx + available.y).coerceIn(minOffset, 0f)
                return super.onPreScroll(available, source)
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (currentCanHide && currentHeaderHeightPx > 0) {
                    val flingVy = if (abs(consumed.y) > abs(available.y)) consumed.y else available.y
                    val target = when {
                        flingVy > 250f -> 0f
                        flingVy < -250f -> -currentHeaderHeightPx.toFloat()
                        headerOffsetPx < -currentHeaderHeightPx * 0.45f -> -currentHeaderHeightPx.toFloat()
                        else -> 0f
                    }
                    snapHeaderTo(target)
                }
                return super.onPostFling(consumed, available)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importBooks(uris)
    }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg.asString(context))
            viewModel.consumeSnackbar()
        }
    }

    val headerTopDp = if (headerHeightPx > 0) with(density) { headerHeightPx.toDp() } else 208.dp
    val navInsetBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { importLauncher.launch(BookFileFormat.SUPPORTED_SAF_MIME_TYPES) },
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp)
                    .graphicsLayer {
                        val travelPx = 180.dp.toPx()
                        translationY = (1f - visibilityFraction) * travelPx
                        alpha = visibilityFraction
                    }
            ) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.library_import_book))
            }
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = (80f * visibilityFraction).dp)
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .nestedScroll(barsAutoHideNestedScroll)
        ) {
            if (state.allBookCount == 0 && !state.isImporting) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(emptyScrollState)
                        .padding(
                            top = headerTopDp + 8.dp,
                            bottom = navInsetBottomDp + 168.dp
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    EmptyLibraryState(
                        onImportClick = { importLauncher.launch(BookFileFormat.SUPPORTED_SAF_MIME_TYPES) },
                        onExploreOpdsClick = onOpenOpds
                    )
                }
            } else {
                val hero = state.continueReadingBook
                val showHero = hero != null &&
                    state.filter.query.isBlank() &&
                    state.filter.selectedTab == LibraryFilterTab.ALL &&
                    state.filter.selectedFormat == null &&
                    state.filter.selectedGenre == null

                if (state.prefs.isGridMode) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = 148.dp),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = headerTopDp + 8.dp,
                            bottom = navInsetBottomDp + 168.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (showHero) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                ContinueReadingHeroCard(
                                    item = hero,
                                    onResume = { onOpenReader(hero.book.bookId) },
                                    onOpenDetail = { onOpenBookDetail(hero.book.bookId) }
                                )
                            }
                        }
                        items(
                            items = state.items,
                            key = {
                                when (it) {
                                    is LibraryListItem.SingleBook -> "b_${it.item.book.bookId}"
                                    is LibraryListItem.SeriesGroup -> "s_${it.seriesName}"
                                }
                            }
                        ) { entry ->
                            when (entry) {
                                is LibraryListItem.SingleBook -> BookGridCard(
                                    item = entry.item,
                                    showProgress = state.prefs.showProgress,
                                    onClick = { onOpenBookDetail(entry.item.book.bookId) },
                                    onToggleFavorite = { viewModel.toggleFavorite(entry.item.book) },
                                    onMoreClick = { activeBookOptions = entry.item.book }
                                )
                                is LibraryListItem.SeriesGroup -> SeriesGridCard(
                                    group = entry,
                                    onClick = { activeSeriesGroup = entry }
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = headerTopDp + 8.dp,
                            bottom = navInsetBottomDp + 168.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (showHero) {
                            item {
                                ContinueReadingHeroCard(
                                    item = hero,
                                    onResume = { onOpenReader(hero.book.bookId) },
                                    onOpenDetail = { onOpenBookDetail(hero.book.bookId) }
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        }
                        items(
                            items = state.items,
                            key = {
                                when (it) {
                                    is LibraryListItem.SingleBook -> "b_${it.item.book.bookId}"
                                    is LibraryListItem.SeriesGroup -> "s_${it.seriesName}"
                                }
                            }
                        ) { entry ->
                            when (entry) {
                                is LibraryListItem.SingleBook -> BookListRow(
                                    item = entry.item,
                                    showProgress = state.prefs.showProgress,
                                    onClick = { onOpenBookDetail(entry.item.book.bookId) },
                                    onToggleFavorite = { viewModel.toggleFavorite(entry.item.book) },
                                    onMoreClick = { activeBookOptions = entry.item.book }
                                )
                                is LibraryListItem.SeriesGroup -> SeriesGridCard(
                                    group = entry,
                                    onClick = { activeSeriesGroup = entry }
                                )
                            }
                        }
                    }
                }
            }

            // Status bar scrim so system icons stay legible when header scrolls away
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.88f))
                    .align(Alignment.TopCenter)
            )

            // Smooth 1:1 scroll-driven Floating Header (TopAppBar + Search + Filter Chips)
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                shadowElevation = if (visibilityFraction > 0.05f && !isAtTop) 2.dp else 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .onSizeChanged { headerHeightPx = it.height }
                    .graphicsLayer {
                        translationY = headerOffsetPx
                        alpha = visibilityFraction
                    }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                        title = {
                            Column {
                                Text(
                                    text = stringResource(R.string.library_title),
                                    fontWeight = FontWeight.Bold
                                )
                                if (state.allBookCount > 0) {
                                    Text(
                                        text = pluralStringResource(R.plurals.library_book_count, state.allBookCount, state.allBookCount),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(onClick = onOpenOpds) {
                                Icon(Icons.Rounded.Public, contentDescription = stringResource(R.string.opds_title))
                            }
                            IconButton(onClick = onOpenAudioLibrary) {
                                Icon(Icons.Rounded.Headphones, contentDescription = stringResource(R.string.audio_library_title))
                            }
                            IconButton(onClick = { showSortSheet = true }) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = stringResource(R.string.library_sort_title))
                            }
                            IconButton(onClick = { showDisplaySheet = true }) {
                                Icon(
                                    if (state.prefs.isGridMode) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList,
                                    contentDescription = stringResource(R.string.library_display_title)
                                )
                            }
                        }
                    )

                    if (state.isImporting) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    if (state.allBookCount > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = state.filter.query,
                                onValueChange = viewModel::updateSearchQuery,
                                placeholder = { Text(stringResource(R.string.library_search_hint), maxLines = 1) },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (state.filter.query.isNotEmpty()) {
                                        IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                            Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.action_clear))
                                        }
                                    }
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        viewModel.submitSearchQuery(state.filter.query)
                                        focusManager.clearFocus()
                                    }
                                ),
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { isSearchFocused = it.isFocused }
                            )
                            IconButton(onClick = { showFilterSheet = true }) {
                                Icon(
                                    Icons.Rounded.FilterList,
                                    contentDescription = stringResource(R.string.library_filter_title),
                                    tint = if (state.filter.selectedFormat != null || state.filter.selectedGenre != null) {
                                        MaterialTheme.colorScheme.primary
                                    } else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (isSearchFocused && state.searchHistory.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                            ) {
                                items(state.searchHistory, key = { it }) { pastQuery ->
                                    AssistChip(
                                        onClick = {
                                            viewModel.submitSearchQuery(pastQuery)
                                            focusManager.clearFocus()
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.History,
                                                contentDescription = null
                                            )
                                        },
                                        label = { Text(pastQuery, maxLines = 1) }
                                    )
                                }
                                item(key = "_clear_history") {
                                    AssistChip(
                                        onClick = viewModel::clearSearchHistory,
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = null
                                            )
                                        },
                                        label = { Text(stringResource(R.string.reader_ai_clear)) }
                                    )
                                }
                            }
                        }

                        val tabs = listOf(
                            LibraryFilterTab.ALL to R.string.library_filter_all,
                            LibraryFilterTab.READING to R.string.library_filter_reading,
                            LibraryFilterTab.UNREAD to R.string.library_filter_unread,
                            LibraryFilterTab.FINISHED to R.string.library_filter_finished,
                            LibraryFilterTab.FAVORITES to R.string.library_filter_favorites,
                            LibraryFilterTab.SERIES to R.string.library_filter_series
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                        ) {
                            items(tabs) { (tab, labelRes) ->
                                FilterChip(
                                    selected = state.filter.selectedTab == tab,
                                    onClick = { viewModel.selectTab(tab) },
                                    label = { Text(stringResource(labelRes)) }
                                )
                            }
                            state.filter.selectedFormat?.let { fmt ->
                                item {
                                    FilterChip(
                                        selected = true,
                                        onClick = { viewModel.selectFormat(null) },
                                        label = { Text("${fmt.code} ×") }
                                    )
                                }
                            }
                            state.filter.selectedGenre?.let { genre ->
                                item {
                                    FilterChip(
                                        selected = true,
                                        onClick = { viewModel.selectGenre(null) },
                                        label = { Text("$genre ×") }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDisplaySheet) {
        LibraryDisplaySheet(
            prefs = state.prefs,
            onSetGridMode = viewModel::setGridMode,
            onSetShowProgress = viewModel::setShowProgress,
            onDismiss = { showDisplaySheet = false }
        )
    }
    if (showSortSheet) {
        LibrarySortSheet(
            selected = state.prefs.sortOption,
            onSelect = viewModel::setSortOption,
            onDismiss = { showSortSheet = false }
        )
    }
    if (showFilterSheet) {
        AdvancedFilterSheet(
            filter = state.filter,
            genres = state.availableGenres,
            onSelectFormat = viewModel::selectFormat,
            onSelectGenre = viewModel::selectGenre,
            onReset = viewModel::resetFilters,
            onDismiss = { showFilterSheet = false }
        )
    }
    activeBookOptions?.let { book ->
        BookOptionsSheet(
            book = book,
            onReadNow = { onOpenReader(book.bookId) },
            onListenTts = { onOpenTtsPlayer(book.bookId) },
            onOpenDetail = { onOpenBookDetail(book.bookId) },
            onToggleFavorite = { viewModel.toggleFavorite(book) },
            onDeleteRequest = { pendingDeleteBook = book },
            onDismiss = { activeBookOptions = null }
        )
    }
    pendingDeleteBook?.let { book ->
        DeleteBookConfirmDialog(
            bookTitle = book.title,
            onConfirm = {
                viewModel.deleteBook(book.bookId)
                pendingDeleteBook = null
            },
            onDismiss = { pendingDeleteBook = null }
        )
    }
    activeSeriesGroup?.let { grp ->
        SeriesBooksSheet(
            group = grp,
            onOpenBook = onOpenBookDetail,
            onDismiss = { activeSeriesGroup = null }
        )
    }
}
