package io.github.dangtuyencanh.readingbooks.service.tts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.datastore.TtsPreferencesDataStore
import io.github.dangtuyencanh.readingbooks.data.local.datastore.TtsPrefs
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.ReadingProgressEntity
import io.github.dangtuyencanh.readingbooks.data.repository.BookRepository
import io.github.dangtuyencanh.readingbooks.domain.model.BookContent
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

enum class TtsPlaybackStatus {
    IDLE, INITIALIZING, PLAYING, PAUSED, ERROR
}

data class TtsPosition(
    val chapterIndex: Int = 0,
    val paragraphIndex: Int = 0,
    val sentenceIndex: Int = 0
)

data class TtsUiState(
    val status: TtsPlaybackStatus = TtsPlaybackStatus.IDLE,
    val bookId: Int = -1,
    val bookTitle: String = "",
    val coverPath: String? = null,
    val chapterTitle: String = "",
    val position: TtsPosition = TtsPosition(),
    val currentSentenceText: String = "",
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val sleepTimerEndMs: Long? = null,
    val stopAtEndOfChapter: Boolean = false,
    val errorMessage: String? = null,
    val availableEngines: List<TtsEngineInfo> = emptyList(),
    val availableVoices: List<TtsVoiceInfo> = emptyList()
) {
    val isActive: Boolean
        get() = bookId > 0 && (
            status == TtsPlaybackStatus.PLAYING ||
                status == TtsPlaybackStatus.PAUSED ||
                status == TtsPlaybackStatus.INITIALIZING
            )
}

@Singleton
class TtsManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val ttsPrefsDataStore: TtsPreferencesDataStore,
    private val bookRepository: BookRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(TtsUiState())
    val state: StateFlow<TtsUiState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var initializedEnginePkg: String? = null
    private var isEngineReady = false
    private var currentPrefs = TtsPrefs()
    private var currentBook: BookContent? = null

    private var sessionStartMs: Long = 0L
    private var sleepTimerJob: Job? = null
    private var noisyReceiverRegistered = false
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false
    private var duckVolumeMultiplier = 1.0f
    private var currentUtteranceToken: Long = 0L
    private var consecutiveErrorCount: Int = 0

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pause()
            }
        }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                duckVolumeMultiplier = 0.25f
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                duckVolumeMultiplier = 1.0f
            }
        }
    }

    init {
        scope.launch {
            ttsPrefsDataStore.ttsPrefsFlow.collect { prefs ->
                val engineChanged = prefs.enginePkg != currentPrefs.enginePkg && isEngineReady
                currentPrefs = prefs
                _state.update { it.copy(speed = prefs.speed, pitch = prefs.pitch) }
                if (engineChanged) {
                    val wasPlaying = _state.value.status == TtsPlaybackStatus.PLAYING
                    reinitializeEngine(prefs.enginePkg) {
                        if (wasPlaying) speakCurrentPosition()
                    }
                } else if (isEngineReady) {
                    applyVoiceAndRate(prefs)
                }
            }
        }
    }

    fun startBook(
        bookContent: BookContent,
        chapterIndex: Int,
        paragraphIndex: Int = 0,
        sentenceIndex: Int = 0
    ) {
        currentBook = bookContent
        val validPos = findNextSpeakable(bookContent, TtsPosition(chapterIndex, paragraphIndex, sentenceIndex))
        if (validPos == null) {
            _state.update { it.copy(status = TtsPlaybackStatus.ERROR, errorMessage = "No readable text found") }
            return
        }
        val chTitle = bookContent.chapters.getOrNull(validPos.chapterIndex)?.title.orEmpty()
        _state.update {
            it.copy(
                status = TtsPlaybackStatus.INITIALIZING,
                bookId = bookContent.bookId,
                bookTitle = bookContent.title,
                coverPath = bookContent.coverImagePath,
                chapterTitle = chTitle,
                position = validPos,
                errorMessage = null
            )
        }
        ensureEngineReady {
            speakCurrentPosition()
        }
    }

    fun playOrResume() {
        val st = _state.value
        if (st.status == TtsPlaybackStatus.PLAYING) return
        if (currentBook == null) return
        ensureEngineReady {
            speakCurrentPosition()
        }
    }

    fun pause() {
        currentUtteranceToken++
        runCatching { tts?.stop() }
        flushSessionDuration()
        abandonAudioFocus()
        unregisterNoisyReceiver()
        if (_state.value.bookId > 0 && _state.value.status != TtsPlaybackStatus.IDLE) {
            _state.update { it.copy(status = TtsPlaybackStatus.PAUSED) }
            persistProgress()
            TtsMediaSessionService.updateNotification(context, _state.value)
        }
    }

    fun togglePlayPause() {
        if (_state.value.status == TtsPlaybackStatus.PLAYING) pause() else playOrResume()
    }

    fun stop() {
        currentUtteranceToken++
        sleepTimerJob?.cancel()
        runCatching { tts?.stop() }
        flushSessionDuration()
        persistProgress()
        abandonAudioFocus()
        unregisterNoisyReceiver()
        currentBook = null
        _state.update {
            TtsUiState(
                speed = currentPrefs.speed,
                pitch = currentPrefs.pitch,
                availableEngines = it.availableEngines,
                availableVoices = it.availableVoices
            )
        }
        TtsMediaSessionService.stopService(context)
    }

    fun nextSentence() {
        val book = currentBook ?: return
        val next = advanceOneSentence(book, _state.value.position) ?: return
        jumpTo(next, autoPlay = _state.value.status == TtsPlaybackStatus.PLAYING)
    }

    fun previousSentence() {
        val book = currentBook ?: return
        val prev = retreatOneSentence(book, _state.value.position)
        jumpTo(prev, autoPlay = _state.value.status == TtsPlaybackStatus.PLAYING)
    }

    fun nextChapter() {
        val book = currentBook ?: return
        val nextCh = _state.value.position.chapterIndex + 1
        if (nextCh < book.chapters.size) {
            val pos = findNextSpeakable(book, TtsPosition(nextCh, 0, 0)) ?: return
            jumpTo(pos, autoPlay = _state.value.status == TtsPlaybackStatus.PLAYING)
        }
    }

    fun previousChapter() {
        val book = currentBook ?: return
        val prevCh = (_state.value.position.chapterIndex - 1).coerceAtLeast(0)
        val pos = findNextSpeakable(book, TtsPosition(prevCh, 0, 0)) ?: return
        jumpTo(pos, autoPlay = _state.value.status == TtsPlaybackStatus.PLAYING)
    }

    fun jumpTo(position: TtsPosition, autoPlay: Boolean = true) {
        val book = currentBook ?: return
        val valid = findNextSpeakable(book, position) ?: return
        val chTitle = book.chapters.getOrNull(valid.chapterIndex)?.title.orEmpty()
        _state.update { it.copy(position = valid, chapterTitle = chTitle) }
        persistProgress()
        if (autoPlay) {
            ensureEngineReady { speakCurrentPosition() }
        }
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.update { it.copy(sleepTimerEndMs = null, stopAtEndOfChapter = false) }
            return
        }
        val endMs = System.currentTimeMillis() + minutes * 60_000L
        _state.update { it.copy(sleepTimerEndMs = endMs, stopAtEndOfChapter = false) }
        sleepTimerJob = scope.launch {
            delay(minutes.minutes)
            _state.update { it.copy(sleepTimerEndMs = null) }
            pause()
        }
    }

    fun setStopAtEndOfChapter(enabled: Boolean) {
        sleepTimerJob?.cancel()
        _state.update { it.copy(stopAtEndOfChapter = enabled, sleepTimerEndMs = null) }
    }

    fun refreshEnginesAndVoices() {
        ensureEngineReady {
            _state.update {
                it.copy(
                    availableEngines = TtsSpeechUtils.listEngines(tts),
                    availableVoices = TtsSpeechUtils.listVoices(tts)
                )
            }
        }
    }

    fun speakPreview(sampleText: String) {
        ensureEngineReady {
            applyVoiceAndRate(currentPrefs)
            tts?.speak(sampleText, TextToSpeech.QUEUE_FLUSH, null, "preview_${System.currentTimeMillis()}")
        }
    }

    private fun ensureEngineReady(onReady: () -> Unit) {
        if (isEngineReady && tts != null) {
            onReady()
            return
        }
        reinitializeEngine(currentPrefs.enginePkg, onReady)
    }

    private fun reinitializeEngine(enginePkg: String?, onReady: () -> Unit) {
        runCatching { tts?.stop(); tts?.shutdown() }
        isEngineReady = false
        initializedEnginePkg = enginePkg

        val listener = TextToSpeech.OnInitListener { status ->
            scope.launch {
                if (status == TextToSpeech.SUCCESS) {
                    isEngineReady = true
                    applyVoiceAndRate(currentPrefs)
                    attachUtteranceListener()
                    _state.update {
                        it.copy(
                            availableEngines = TtsSpeechUtils.listEngines(tts),
                            availableVoices = TtsSpeechUtils.listVoices(tts)
                        )
                    }
                    onReady()
                } else {
                    _state.update {
                        it.copy(
                            status = TtsPlaybackStatus.ERROR,
                            errorMessage = "TTS engine initialization failed"
                        )
                    }
                }
            }
        }
        tts = if (!enginePkg.isNullOrBlank()) {
            TextToSpeech(context, listener, enginePkg)
        } else {
            TextToSpeech(context, listener)
        }
    }

    private fun applyVoiceAndRate(prefs: TtsPrefs) {
        val engine = tts ?: return
        engine.setSpeechRate(prefs.speed.coerceIn(0.5f, 3.0f))
        engine.setPitch(prefs.pitch.coerceIn(0.5f, 2.0f))
        val targetVoice = prefs.voiceName?.let { wanted ->
            runCatching { engine.voices?.firstOrNull { it.name == wanted } }.getOrNull()
        }
        if (targetVoice != null) {
            runCatching { engine.voice = targetVoice }
        } else {
            val bookLang = currentBook?.language?.trim().orEmpty()
            val bookLocale = if (bookLang.isNotEmpty()) {
                runCatching { Locale.forLanguageTag(bookLang) }.getOrNull()
                    ?.takeIf { loc ->
                        loc.language.isNotBlank() &&
                            engine.isLanguageAvailable(loc) >= TextToSpeech.LANG_AVAILABLE
                    }
            } else null
            runCatching { engine.language = bookLocale ?: Locale.getDefault() }
        }
    }

    private fun attachUtteranceListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                consecutiveErrorCount = 0
            }

            override fun onDone(utteranceId: String?) {
                val expected = "utt_$currentUtteranceToken"
                if (utteranceId != expected) return
                consecutiveErrorCount = 0
                scope.launch { onUtteranceCompleted() }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                val expected = "utt_$currentUtteranceToken"
                if (utteranceId != expected) return
                scope.launch { handleUtteranceError() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val expected = "utt_$currentUtteranceToken"
                if (utteranceId != expected) return
                scope.launch { handleUtteranceError() }
            }
        })
    }

    private fun handleUtteranceError() {
        consecutiveErrorCount++
        if (consecutiveErrorCount <= 2) {
            onUtteranceCompleted()
            return
        }
        consecutiveErrorCount = 0
        currentUtteranceToken++
        runCatching { tts?.stop() }
        flushSessionDuration()
        abandonAudioFocus()
        unregisterNoisyReceiver()
        _state.update {
            it.copy(
                status = TtsPlaybackStatus.ERROR,
                errorMessage = context.getString(R.string.tts_playback_error)
            )
        }
        TtsMediaSessionService.stopService(context)
    }

    private fun speakCurrentPosition() {
        val book = currentBook ?: return
        val engine = tts ?: return
        val pos = _state.value.position
        val chapter = book.chapters.getOrNull(pos.chapterIndex) ?: return
        val para = chapter.paragraphs.getOrNull(pos.paragraphIndex) ?: return
        val rawSentence = para.sentences.getOrNull(pos.sentenceIndex)?.text ?: para.fullText
        if (rawSentence.isBlank()) {
            onUtteranceCompleted()
            return
        }

        if (!hasAudioFocus && !requestAudioFocus()) {
            _state.update { it.copy(status = TtsPlaybackStatus.PAUSED) }
            return
        }
        registerNoisyReceiver()
        applyVoiceAndRate(currentPrefs)
        if (sessionStartMs == 0L) sessionStartMs = System.currentTimeMillis()

        val spoken = TtsSpeechUtils.applyPronunciationRules(rawSentence, currentPrefs.pronunciationRules)
        currentUtteranceToken++
        val uttId = "utt_$currentUtteranceToken"

        _state.update {
            it.copy(
                status = TtsPlaybackStatus.PLAYING,
                chapterTitle = chapter.title,
                currentSentenceText = rawSentence,
                errorMessage = null
            )
        }
        TtsMediaSessionService.startOrUpdate(context)

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, duckVolumeMultiplier)
        }
        engine.speak(spoken, TextToSpeech.QUEUE_FLUSH, params, uttId)
    }

    private fun onUtteranceCompleted() {
        val book = currentBook ?: return
        val prevPos = _state.value.position
        val next = advanceOneSentence(book, prevPos)
        if (next == null) {
            pause()
            return
        }
        if (_state.value.stopAtEndOfChapter && next.chapterIndex != prevPos.chapterIndex) {
            _state.update { it.copy(position = next, stopAtEndOfChapter = false) }
            pause()
            return
        }
        _state.update {
            it.copy(
                position = next,
                chapterTitle = book.chapters.getOrNull(next.chapterIndex)?.title.orEmpty()
            )
        }
        if (next.paragraphIndex != prevPos.paragraphIndex || next.chapterIndex != prevPos.chapterIndex) {
            persistProgress()
        }
        speakCurrentPosition()
    }

    private fun persistProgress() {
        val book = currentBook ?: return
        val pos = _state.value.position
        val totalCh = book.chapters.size.coerceAtLeast(1)
        val ch = book.chapters.getOrNull(pos.chapterIndex)
        val totalP = (ch?.paragraphs?.size ?: 1).coerceAtLeast(1)
        val pct = ((pos.chapterIndex + (pos.paragraphIndex.toFloat() / totalP)) / totalCh * 100f).coerceIn(0f, 100f)

        scope.launch(Dispatchers.IO) {
            bookRepository.saveProgress(
                ReadingProgressEntity(
                    bookId = book.bookId,
                    chapterIndex = pos.chapterIndex,
                    paragraphIndex = pos.paragraphIndex,
                    sentenceIndex = pos.sentenceIndex,
                    progressPercent = pct,
                    chapterTitle = ch?.title.orEmpty(),
                    ttsSpeed = currentPrefs.speed,
                    ttsPitch = currentPrefs.pitch
                )
            )
        }
    }

    private fun flushSessionDuration() {
        val bookId = _state.value.bookId
        if (sessionStartMs > 0L && bookId > 0) {
            val elapsed = System.currentTimeMillis() - sessionStartMs
            sessionStartMs = 0L
            scope.launch(Dispatchers.IO) {
                bookRepository.logReadingSession(bookId = bookId, durationMs = elapsed)
            }
        }
    }

    private fun requestAudioFocus(): Boolean {
        val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setOnAudioFocusChangeListener(audioFocusListener)
            .build()
            .also { audioFocusRequest = it }
        hasAudioFocus = audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (hasAudioFocus) duckVolumeMultiplier = 1.0f
        return hasAudioFocus
    }

    private fun abandonAudioFocus() {
        audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        audioFocusRequest = null
        hasAudioFocus = false
        duckVolumeMultiplier = 1.0f
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        ContextCompat.registerReceiver(
            context,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        noisyReceiverRegistered = true
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        runCatching { context.unregisterReceiver(noisyReceiver) }
        noisyReceiverRegistered = false
    }

    private fun findNextSpeakable(book: BookContent, start: TtsPosition): TtsPosition? {
        for (c in start.chapterIndex.coerceAtLeast(0) until book.chapters.size) {
            val chapter = book.chapters[c]
            val pStart = if (c == start.chapterIndex) start.paragraphIndex.coerceAtLeast(0) else 0
            for (p in pStart until chapter.paragraphs.size) {
                val para = chapter.paragraphs[p]
                if (para.paragraphType == Paragraph.TYPE_IMAGE || para.paragraphType == Paragraph.TYPE_DIVIDER) continue
                if (para.fullText.isBlank()) continue
                val sCount = para.sentences.size.coerceAtLeast(1)
                val sStart = if (c == start.chapterIndex && p == start.paragraphIndex) {
                    start.sentenceIndex.coerceIn(0, sCount - 1)
                } else 0
                return TtsPosition(c, p, sStart)
            }
        }
        return null
    }

    private fun advanceOneSentence(book: BookContent, current: TtsPosition): TtsPosition? {
        val ch = book.chapters.getOrNull(current.chapterIndex) ?: return null
        val para = ch.paragraphs.getOrNull(current.paragraphIndex)
        val sCount = para?.sentences?.size ?: 0
        if (current.sentenceIndex + 1 < sCount) {
            return current.copy(sentenceIndex = current.sentenceIndex + 1)
        }
        if (current.paragraphIndex + 1 < ch.paragraphs.size) {
            return findNextSpeakable(book, TtsPosition(current.chapterIndex, current.paragraphIndex + 1, 0))
        }
        if (current.chapterIndex + 1 < book.chapters.size) {
            return findNextSpeakable(book, TtsPosition(current.chapterIndex + 1, 0, 0))
        }
        return null
    }

    private fun retreatOneSentence(book: BookContent, current: TtsPosition): TtsPosition {
        if (current.sentenceIndex > 0) {
            return current.copy(sentenceIndex = current.sentenceIndex - 1)
        }
        var c = current.chapterIndex
        var p = current.paragraphIndex - 1
        while (c >= 0) {
            val chapter = book.chapters[c]
            while (p >= 0) {
                val para = chapter.paragraphs[p]
                if (para.paragraphType != Paragraph.TYPE_IMAGE &&
                    para.paragraphType != Paragraph.TYPE_DIVIDER &&
                    para.fullText.isNotBlank()
                ) {
                    val lastS = (para.sentences.size - 1).coerceAtLeast(0)
                    return TtsPosition(c, p, lastS)
                }
                p--
            }
            c--
            if (c >= 0) p = book.chapters[c].paragraphs.lastIndex
        }
        return current
    }
}
