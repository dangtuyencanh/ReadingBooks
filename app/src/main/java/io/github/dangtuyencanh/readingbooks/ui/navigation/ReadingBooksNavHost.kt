package io.github.dangtuyencanh.readingbooks.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.service.audio.ActiveAudioMode
import io.github.dangtuyencanh.readingbooks.ui.components.GlobalAudioMiniBar
import io.github.dangtuyencanh.readingbooks.ui.screens.ai.AiConfigScreen
import io.github.dangtuyencanh.readingbooks.ui.screens.ai.AiDictionaryScreen
import io.github.dangtuyencanh.readingbooks.ui.screens.audio.AudioLibraryScreen
import io.github.dangtuyencanh.readingbooks.ui.screens.audio.AudioPlayerScreen
import io.github.dangtuyencanh.readingbooks.ui.screens.detail.BookDetailScreen
import io.github.dangtuyencanh.readingbooks.ui.screens.library.LibraryScreen
import io.github.dangtuyencanh.readingbooks.ui.screens.opds.OpdsBrowserScreen
import io.github.dangtuyencanh.readingbooks.ui.screens.reader.BookLoadingScreen
import io.github.dangtuyencanh.readingbooks.ui.screens.reader.ReaderScreen
import io.github.dangtuyencanh.readingbooks.ui.screens.settings.SettingsScreen
import io.github.dangtuyencanh.readingbooks.ui.screens.stats.OfflineLibraryScreen
import io.github.dangtuyencanh.readingbooks.ui.screens.stats.ReadingHistoryScreen
import io.github.dangtuyencanh.readingbooks.ui.screens.stats.ReadingTimeScreen
import io.github.dangtuyencanh.readingbooks.viewmodel.GlobalAudioViewModel

@Composable
fun ReadingBooksNavHost(
    modifier: Modifier = Modifier,
    globalAudioViewModel: GlobalAudioViewModel = hiltViewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val audioState by globalAudioViewModel.audioState.collectAsState()

    val isLibraryRoute = currentDestination?.hasRoute<Route.Library>() == true
    val isSettingsRoute = currentDestination?.hasRoute<Route.Settings>() == true
    var libraryBarVisibility by remember { mutableFloatStateOf(1f) }
    var navBarHeightPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(isLibraryRoute) {
        if (!isLibraryRoute) libraryBarVisibility = 1f
    }

    val showBottomNav = isLibraryRoute || isSettingsRoute
    val effectiveBarVisibility = if (isLibraryRoute) libraryBarVisibility else 1f

    val hideMiniBar = currentDestination?.let { dest ->
        dest.hasRoute<Route.AudioPlayer>() || dest.hasRoute<Route.Reader>() || dest.hasRoute<Route.BookLoading>()
    } ?: false
    val showMiniBar = !hideMiniBar && audioState.mode != ActiveAudioMode.NONE
    val navBarHeightDp = with(LocalDensity.current) { navBarHeightPx.toDp() }
    val nonLibraryBottomReserve = when {
        isSettingsRoute -> navBarHeightDp + if (showMiniBar) 68.dp else 0.dp
        !isLibraryRoute && showMiniBar -> 68.dp
        else -> 0.dp
    }

    Box(modifier = modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = Route.Library,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = nonLibraryBottomReserve)
        ) {
            composable<Route.Library> {
                LibraryScreen(
                    onOpenBookDetail = { bookId -> navController.navigate(Route.BookDetail(bookId)) },
                    onOpenReader = { bookId -> navController.navigate(Route.BookLoading(bookId)) },
                    onOpenTtsPlayer = { bookId ->
                        navController.navigate(Route.AudioPlayer(bookId = bookId, startTts = true))
                    },
                    onOpenOpds = { navController.navigate(Route.OpdsBrowser) },
                    onOpenAudioLibrary = { navController.navigate(Route.AudioLibrary) },
                    onBarVisibilityFraction = { libraryBarVisibility = it }
                )
            }
            composable<Route.Settings> {
                SettingsScreen(
                    onOpenAiConfig = { navController.navigate(Route.AiConfig) },
                    onOpenReadingTime = { navController.navigate(Route.ReadingTime) },
                    onOpenReadingHistory = { navController.navigate(Route.ReadingHistory) },
                    onOpenOfflineLibrary = { navController.navigate(Route.OfflineLibrary) }
                )
            }
            composable<Route.BookDetail> {
                BookDetailScreen(
                    onBack = { navController.popBackStack() },
                    onReadNow = { bookId, ch, para ->
                        navController.navigate(Route.BookLoading(bookId, ch, para))
                    },
                    onListenTts = { bookId ->
                        navController.navigate(Route.AudioPlayer(bookId = bookId, startTts = true))
                    }
                )
            }
            composable<Route.BookLoading> {
                BookLoadingScreen(
                    onReadyToRead = { bookId, ch, para ->
                        navController.navigate(Route.Reader(bookId, ch, para)) {
                            popUpTo<Route.BookLoading> { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            composable<Route.Reader> {
                ReaderScreen(
                    onBack = { navController.popBackStack() },
                    onOpenAiDictionary = { text, targetLang ->
                        navController.navigate(Route.AiDictionary(selectedText = text, targetLang = targetLang))
                    }
                )
            }
            composable<Route.AudioLibrary> {
                AudioLibraryScreen(
                    onBack = { navController.popBackStack() },
                    onOpenAudiobook = { abId -> navController.navigate(Route.AudioPlayer(audiobookId = abId)) },
                    onOpenTtsBook = { bookId ->
                        navController.navigate(Route.AudioPlayer(bookId = bookId, startTts = true))
                    }
                )
            }
            composable<Route.AudioPlayer> {
                AudioPlayerScreen(onBack = { navController.popBackStack() })
            }
            composable<Route.OpdsBrowser> {
                OpdsBrowserScreen(onBack = { navController.popBackStack() })
            }
            composable<Route.AiConfig> {
                AiConfigScreen(onBack = { navController.popBackStack() })
            }
            composable<Route.AiDictionary> {
                AiDictionaryScreen(onBack = { navController.popBackStack() })
            }
            composable<Route.OfflineLibrary> {
                OfflineLibraryScreen(
                    onBack = { navController.popBackStack() },
                    onOpenBook = { bookId -> navController.navigate(Route.BookDetail(bookId)) }
                )
            }
            composable<Route.ReadingHistory> {
                ReadingHistoryScreen(
                    onBack = { navController.popBackStack() },
                    onOpenReader = { bookId -> navController.navigate(Route.BookLoading(bookId)) }
                )
            }
            composable<Route.ReadingTime> {
                ReadingTimeScreen(onBack = { navController.popBackStack() })
            }
        }

        if (showMiniBar || showBottomNav) {
            Column(modifier = Modifier.align(Alignment.BottomCenter)) {
                if (showMiniBar) {
                    GlobalAudioMiniBar(
                        state = audioState,
                        onOpenPlayer = {
                            if (audioState.mode == ActiveAudioMode.TTS) {
                                navController.navigate(Route.AudioPlayer(bookId = audioState.bookId, startTts = false))
                            } else {
                                navController.navigate(Route.AudioPlayer(audiobookId = audioState.audiobookId))
                            }
                        },
                        onTogglePlayPause = globalAudioViewModel::togglePlayPause,
                        onStop = globalAudioViewModel::stopAll,
                        modifier = Modifier.graphicsLayer {
                            if (showBottomNav && navBarHeightPx > 0) {
                                translationY = (1f - effectiveBarVisibility) * navBarHeightPx
                            }
                        }
                    )
                }
                if (showBottomNav) {
                    NavigationBar(
                        modifier = Modifier
                            .onSizeChanged { navBarHeightPx = it.height }
                            .graphicsLayer {
                                translationY = (1f - effectiveBarVisibility) * size.height
                                alpha = effectiveBarVisibility
                            }
                    ) {
                        val isLibrarySelected = isLibraryRoute
                        NavigationBarItem(
                            selected = isLibrarySelected,
                            onClick = {
                                navController.navigate(Route.Library) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (isLibrarySelected) Icons.Rounded.AutoStories else Icons.Outlined.AutoStories,
                                    contentDescription = stringResource(R.string.nav_library)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_library)) }
                        )

                        val isSettingsSelected = isSettingsRoute
                        NavigationBarItem(
                            selected = isSettingsSelected,
                            onClick = {
                                navController.navigate(Route.Settings) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (isSettingsSelected) Icons.Rounded.Settings else Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.nav_settings)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_settings)) }
                        )
                    }
                }
            }
        }
    }
}
