package io.github.dangtuyencanh.readingbooks.service.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.LocalAudiobookEntity
import io.github.dangtuyencanh.readingbooks.data.repository.AudiobookRepository
import io.github.dangtuyencanh.readingbooks.domain.model.BookContent
import io.github.dangtuyencanh.readingbooks.service.tts.TtsManager
import io.github.dangtuyencanh.readingbooks.service.tts.TtsPlaybackStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class ActiveAudioMode { NONE, AUDIOBOOK, TTS }

data class AudiobookPlaybackState(
    val audiobookId: Long = -1L,
    val title: String = "",
    val author: String = "",
    val coverPath: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
    val sleepTimerEndMs: Long? = null
)

data class GlobalAudioState(
    val mode: ActiveAudioMode = ActiveAudioMode.NONE,
    val title: String = "",
    val subtitle: String = "",
    val coverPath: String? = null,
    val isPlaying: Boolean = false,
    val bookId: Int = -1,
    val audiobookId: Long = -1L,
    val progressFraction: Float = 0f
)

@Singleton
class GlobalAudioController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val audiobookRepository: AudiobookRepository,
    val ttsManager: TtsManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _audiobookState = MutableStateFlow(AudiobookPlaybackState())
    val audiobookState: StateFlow<AudiobookPlaybackState> = _audiobookState

    val globalState: StateFlow<GlobalAudioState> = combine(
        _audiobookState,
        ttsManager.state
    ) { ab, tts ->
        when {
            tts.isActive -> GlobalAudioState(
                mode = ActiveAudioMode.TTS,
                title = tts.bookTitle,
                subtitle = tts.chapterTitle.ifBlank { tts.currentSentenceText },
                coverPath = tts.coverPath,
                isPlaying = tts.status == TtsPlaybackStatus.PLAYING,
                bookId = tts.bookId,
                progressFraction = 0f
            )
            ab.audiobookId > 0L -> GlobalAudioState(
                mode = ActiveAudioMode.AUDIOBOOK,
                title = ab.title,
                subtitle = ab.author,
                coverPath = ab.coverPath,
                isPlaying = ab.isPlaying,
                audiobookId = ab.audiobookId,
                progressFraction = if (ab.durationMs > 0L) {
                    (ab.positionMs.toFloat() / ab.durationMs).coerceIn(0f, 1f)
                } else 0f
            )
            else -> GlobalAudioState()
        }
    }.stateIn(scope, SharingStarted.Eagerly, GlobalAudioState())

    private var controller: MediaController? = null
    private var positionTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var lastPauseTimeMs: Long = 0L

    fun playAudiobook(entity: LocalAudiobookEntity) {
        ttsManager.stop()
        withController { ctrl ->
            val file = File(entity.filePath)
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.fromFile(file))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(entity.title)
                        .setArtist(entity.author)
                        .build()
                )
                .build()

            val sameTrack = _audiobookState.value.audiobookId == entity.id && ctrl.mediaItemCount > 0
            if (!sameTrack) {
                ctrl.setMediaItem(mediaItem)
                ctrl.prepare()
                if (entity.positionMs > 0L) {
                    val smartStart = (entity.positionMs - 10_000L).coerceAtLeast(0L)
                    ctrl.seekTo(smartStart)
                }
            }
            ctrl.setPlaybackSpeed(entity.playbackSpeed.coerceIn(0.5f, 3.0f))
            ctrl.play()

            _audiobookState.update {
                it.copy(
                    audiobookId = entity.id,
                    title = entity.title,
                    author = entity.author,
                    coverPath = entity.coverPath,
                    isPlaying = true,
                    positionMs = ctrl.currentPosition,
                    durationMs = ctrl.duration.takeIf { d -> d > 0 } ?: entity.durationMs,
                    speed = entity.playbackSpeed
                )
            }
            startPositionTicker()
        }
    }

    fun startTts(book: BookContent, chapterIndex: Int, paragraphIndex: Int = 0, sentenceIndex: Int = 0) {
        stopAudiobook()
        ttsManager.startBook(book, chapterIndex, paragraphIndex, sentenceIndex)
    }

    fun togglePlayPause() {
        when (globalState.value.mode) {
            ActiveAudioMode.TTS -> ttsManager.togglePlayPause()
            ActiveAudioMode.AUDIOBOOK -> toggleAudiobookPlayPause()
            ActiveAudioMode.NONE -> Unit
        }
    }

    fun toggleAudiobookPlayPause() {
        val ctrl = controller ?: return
        if (ctrl.isPlaying) {
            ctrl.pause()
            lastPauseTimeMs = System.currentTimeMillis()
            persistAudiobookPosition()
        } else {
            // Smart rewind 10s if paused for more than 15 seconds
            if (lastPauseTimeMs > 0L && System.currentTimeMillis() - lastPauseTimeMs > 15_000L) {
                ctrl.seekTo((ctrl.currentPosition - 10_000L).coerceAtLeast(0L))
            }
            ctrl.play()
        }
    }

    fun seekAudiobookTo(positionMs: Long) {
        val ctrl = controller ?: return
        val clamped = positionMs.coerceIn(0L, ctrl.duration.coerceAtLeast(0L))
        ctrl.seekTo(clamped)
        _audiobookState.update { it.copy(positionMs = clamped) }
    }

    fun seekAudiobookBy(deltaMs: Long) {
        val ctrl = controller ?: return
        seekAudiobookTo(ctrl.currentPosition + deltaMs)
    }

    fun setAudiobookSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        controller?.setPlaybackSpeed(clamped)
        _audiobookState.update { it.copy(speed = clamped) }
        val id = _audiobookState.value.audiobookId
        if (id > 0L) {
            scope.launch(Dispatchers.IO) { audiobookRepository.updateSpeed(id, clamped) }
        }
    }

    fun setAudiobookSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _audiobookState.update { it.copy(sleepTimerEndMs = null) }
            return
        }
        val endMs = System.currentTimeMillis() + minutes * 60_000L
        _audiobookState.update { it.copy(sleepTimerEndMs = endMs) }
        sleepTimerJob = scope.launch {
            delay(minutes * 60_000L)
            _audiobookState.update { it.copy(sleepTimerEndMs = null) }
            controller?.pause()
            persistAudiobookPosition()
        }
    }

    fun stopAll() {
        ttsManager.stop()
        stopAudiobook()
    }

    fun stopAudiobook() {
        sleepTimerJob?.cancel()
        positionTickerJob?.cancel()
        persistAudiobookPosition()
        controller?.stop()
        _audiobookState.value = AudiobookPlaybackState()
    }

    private fun withController(action: (MediaController) -> Unit) {
        controller?.let {
            action(it)
            return
        }
        val token = SessionToken(context, ComponentName(context, AudiobookPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                runCatching {
                    val ctrl = future.get()
                    controller = ctrl
                    ctrl.addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            _audiobookState.update {
                                it.copy(
                                    isPlaying = isPlaying,
                                    positionMs = ctrl.currentPosition,
                                    durationMs = ctrl.duration.takeIf { d -> d > 0 } ?: it.durationMs
                                )
                            }
                            if (!isPlaying) persistAudiobookPosition()
                        }
                    })
                    action(ctrl)
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            var tick = 0
            while (_audiobookState.value.audiobookId > 0L) {
                delay(1000L)
                val ctrl = controller ?: break
                val pos = ctrl.currentPosition
                val dur = ctrl.duration.takeIf { it > 0L } ?: _audiobookState.value.durationMs
                _audiobookState.update { it.copy(positionMs = pos, durationMs = dur, isPlaying = ctrl.isPlaying) }
                tick++
                if (tick % 5 == 0 && ctrl.isPlaying) {
                    persistAudiobookPosition()
                }
            }
        }
    }

    private fun persistAudiobookPosition() {
        val st = _audiobookState.value
        if (st.audiobookId <= 0L) return
        val pos = controller?.currentPosition ?: st.positionMs
        val dur = controller?.duration?.takeIf { it > 0L } ?: st.durationMs
        scope.launch(Dispatchers.IO) {
            audiobookRepository.savePosition(st.audiobookId, pos, dur)
        }
    }
}
