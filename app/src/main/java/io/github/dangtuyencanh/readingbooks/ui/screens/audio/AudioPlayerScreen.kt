package io.github.dangtuyencanh.readingbooks.ui.screens.audio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import coil3.compose.AsyncImage
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.service.tts.TtsPlaybackStatus
import io.github.dangtuyencanh.readingbooks.ui.screens.settings.TtsSettingsSheet
import io.github.dangtuyencanh.readingbooks.viewmodel.AudioPlayerViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
    onBack: () -> Unit,
    viewModel: AudioPlayerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var showSleepDialog by remember { mutableStateOf(false) }
    var showTtsSheet by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (state.isTtsMode) {
                            state.ttsState.bookTitle.ifBlank { stringResource(R.string.audio_player_title) }
                        } else {
                            state.audiobookState.title.ifBlank { stringResource(R.string.audio_player_title) }
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.btn_back))
                    }
                },
                actions = {
                    IconButton(onClick = { showSleepDialog = true }) {
                        Icon(Icons.Rounded.Bedtime, contentDescription = stringResource(R.string.audio_sleep_timer))
                    }
                    if (state.isTtsMode) {
                        IconButton(onClick = { showTtsSheet = true }) {
                            Icon(Icons.Rounded.Tune, contentDescription = stringResource(R.string.settings_tts))
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        if (state.isTtsMode) {
            // Mode B: TTS Transcript Player
            val tts = state.ttsState
            val chapter = state.bookContent?.chapters?.getOrNull(tts.position.chapterIndex)
            val listState = rememberLazyListState()

            LaunchedEffect(tts.position.chapterIndex, tts.position.paragraphIndex) {
                if (chapter != null && tts.position.paragraphIndex in chapter.paragraphs.indices) {
                    listState.animateScrollToItem(tts.position.paragraphIndex)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Text(
                    text = tts.chapterTitle.ifBlank { stringResource(R.string.reader_chapter_number, tts.position.chapterIndex + 1) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val paragraphs = chapter?.paragraphs.orEmpty()
                    items(paragraphs, key = { it.paragraphId }) { para ->
                        val isActive = para.paragraphIndex == tts.position.paragraphIndex
                        Surface(
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.ttsJumpTo(tts.position.chapterIndex, para.paragraphIndex, 0)
                                }
                        ) {
                            Text(
                                text = para.fullText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // Bottom TTS Transport Controls
                Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = viewModel::ttsPrevChapter) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(R.string.audio_prev_chapter))
                            }
                            IconButton(onClick = viewModel::ttsPrevSentence) {
                                Icon(Icons.Rounded.Replay10, contentDescription = stringResource(R.string.audio_prev_sentence))
                            }
                            FilledIconButton(
                                onClick = viewModel::togglePlayPause,
                                shape = CircleShape,
                                modifier = Modifier.size(64.dp)
                            ) {
                                Icon(
                                    if (tts.status == TtsPlaybackStatus.PLAYING) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(
                                        if (tts.status == TtsPlaybackStatus.PLAYING) R.string.audio_pause else R.string.audio_play
                                    ),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            IconButton(onClick = viewModel::ttsNextSentence) {
                                Icon(Icons.Rounded.Forward30, contentDescription = stringResource(R.string.audio_next_sentence))
                            }
                            IconButton(onClick = viewModel::ttsNextChapter) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.audio_next_chapter))
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.tts_speed_pitch_summary, state.ttsPrefs.speed, state.ttsPrefs.pitch),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            // Mode A: Local Audiobook ExoPlayer
            val ab = state.audiobookState
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                val coverFile = ab.coverPath?.let { File(it) }?.takeIf { it.exists() }
                if (coverFile != null) {
                    AsyncImage(
                        model = coverFile,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(240.dp)
                            .clip(RoundedCornerShape(24.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(220.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Headphones,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(88.dp)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = ab.title.ifBlank { stringResource(R.string.audio_audiobook_default) },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                    if (ab.author.isNotBlank()) {
                        Text(
                            text = ab.author,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    val dur = ab.durationMs.coerceAtLeast(1L)
                    Slider(
                        value = ab.positionMs.toFloat().coerceIn(0f, dur.toFloat()),
                        onValueChange = { viewModel.seekAudiobookTo(it.toLong()) },
                        valueRange = 0f..dur.toFloat()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatDuration(ab.positionMs), style = MaterialTheme.typography.labelMedium)
                        Text(formatDuration(ab.durationMs), style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { viewModel.seekAudiobookBy(-10_000L) }) {
                            Icon(Icons.Rounded.Replay10, contentDescription = stringResource(R.string.audio_rewind_10s), modifier = Modifier.size(32.dp))
                        }
                        FilledIconButton(
                            onClick = viewModel::togglePlayPause,
                            shape = CircleShape,
                            modifier = Modifier.size(72.dp)
                        ) {
                            Icon(
                                if (ab.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(
                                    if (ab.isPlaying) R.string.audio_pause else R.string.audio_play
                                ),
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        IconButton(onClick = { viewModel.seekAudiobookBy(30_000L) }) {
                            Icon(Icons.Rounded.Forward30, contentDescription = stringResource(R.string.audio_forward_30s), modifier = Modifier.size(32.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        listOf(0.8f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { sp ->
                            FilterChip(
                                selected = kotlin.math.abs(ab.speed - sp) < 0.05f,
                                onClick = { viewModel.setAudiobookSpeed(sp) },
                                label = { Text("${sp}x") },
                                modifier = Modifier.padding(horizontal = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSleepDialog) {
        val timerOptions = listOf(null, 15, 30, 45, 60)
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text(stringResource(R.string.audio_sleep_timer)) },
            text = {
                Column {
                    timerOptions.forEach { mins ->
                        val label = if (mins == null) {
                            stringResource(R.string.audio_sleep_off)
                        } else {
                            stringResource(R.string.audio_sleep_minutes, mins)
                        }
                        TextButton(
                            onClick = {
                                if (state.isTtsMode) viewModel.setTtsSleepTimer(mins)
                                else viewModel.setAudiobookSleepTimer(mins)
                                showSleepDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(label)
                        }
                    }
                    if (state.isTtsMode) {
                        TextButton(
                            onClick = {
                                viewModel.setTtsStopEndChapter(true)
                                showSleepDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.audio_sleep_end_chapter))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text(stringResource(R.string.btn_close)) }
            }
        )
    }

    if (showTtsSheet) {
        TtsSettingsSheet(
            prefs = state.ttsPrefs,
            engines = state.ttsState.availableEngines,
            voices = state.ttsState.availableVoices,
            onRefresh = viewModel::refreshTts,
            onSelectEngine = viewModel::setTtsEngine,
            onSelectVoice = viewModel::setTtsVoice,
            onToggleFavoriteVoice = viewModel::toggleFavoriteVoice,
            onSpeedPitchChange = viewModel::setTtsSpeedPitch,
            onAddRule = viewModel::addPronunciationRule,
            onRemoveRule = viewModel::removePronunciationRule,
            onPreview = viewModel::previewTts,
            onDismiss = { showTtsSheet = false }
        )
    }
}
