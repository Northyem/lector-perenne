package app.lumen.epubreader.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import app.lumen.epubreader.bridge.ChapterPlaybackPlan
import app.lumen.epubreader.bridge.LumenBridge
import app.lumen.epubreader.bridge.PlaybackCue
import app.lumen.epubreader.bridge.PlaybackMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.Locale

data class PlaybackUiState(
    val isPlaying: Boolean = false,
    val isPrepared: Boolean = false,
    val ttsReady: Boolean = false,
    val mode: PlaybackMode = PlaybackMode.TTS_READ_ALOUD,
    val bookId: String? = null,
    val bookTitle: String = "",
    val chapterIndex: Int = 0,
    val chapterTitle: String = "",
    val hasMediaOverlays: Boolean = false,
    val cueIndex: Int = 0,
    val totalCues: Int = 0,
    val activeBlockIndex: Int = -1,
    val activeCharStart: Int = 0,
    val activeCharEnd: Int = 0,
    val activeCueText: String = "",
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val selectedVoiceName: String = "",
    val availableVoices: List<VoiceOption> = emptyList(),
    val sleepTimerMinutes: Int = 0,
    val sleepTimerRemainingSec: Int = 0,
    val autoAdvance: Boolean = true,
    val error: String? = null,
)

data class VoiceOption(
    val name: String,
    val displayLabel: String,
    val localeTag: String,
)

/**
 * Unified EPUB Playback Controller handling both:
 *  - EPUB 3 Media Overlays (embedded `.smil` + audio tracks via MediaPlayer)
 *  - Read-Aloud Text-to-Speech narration (via Android TextToSpeech)
 */
class PlaybackController(
    private val context: Context,
    private val onChapterFinished: (nextChapterIndex: Int) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val ttsLock = Any()
    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsInitStarted = false
    @Volatile
    private var pendingPlayAfterTtsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var loadedAudioPath: String? = null
    private var activePlan: ChapterPlaybackPlan? = null
    private var audioPollRunnable: Runnable? = null
    private var sleepTimerRunnable: Runnable? = null

    /**
     * Inicializa el motor TextToSpeech bajo demanda (fuera del arranque en frío de la app).
     */
    fun ensureTtsInitialized() {
        if (ttsInitStarted) return
        synchronized(ttsLock) {
            if (ttsInitStarted) return
            ttsInitStarted = true
        }
        Thread {
            runCatching {
                val instance = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        val engine = tts ?: return@TextToSpeech
                        Thread {
                            val locale = Locale.getDefault()
                            val res = engine.setLanguage(locale)
                            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                                engine.setLanguage(Locale.US)
                            }
                            engine.setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                    .build()
                            )
                            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) = Unit

                                override fun onDone(utteranceId: String?) {
                                    mainHandler.post {
                                        if (!_state.value.isPlaying || _state.value.mode != PlaybackMode.TTS_READ_ALOUD) {
                                            return@post
                                        }
                                        if (utteranceId == currentUtteranceId(_state.value.cueIndex)) {
                                            advanceCueOrChapter()
                                        }
                                    }
                                }

                                @Deprecated("Deprecated in Java")
                                override fun onError(utteranceId: String?) {
                                    mainHandler.post {
                                        _state.update { it.copy(isPlaying = false, error = "Se interrumpió la lectura en voz alta") }
                                        syncNotification()
                                    }
                                }

                                override fun onError(utteranceId: String?, errorCode: Int) {
                                    mainHandler.post {
                                        _state.update { it.copy(isPlaying = false, error = "Error de voz ($errorCode)") }
                                        syncNotification()
                                    }
                                }
                            })

                            val voices = runCatching {
                                engine.voices
                                    .orEmpty()
                                    .filter { !it.isNetworkConnectionRequired }
                                    .sortedBy { it.locale.displayName + it.name }
                                    .take(30)
                                    .map { v: Voice ->
                                        VoiceOption(
                                            name = v.name,
                                            displayLabel = "${v.locale.displayLanguage} (${v.locale.country.ifEmpty { v.locale.language }}) · ${v.name.substringAfterLast('-')}",
                                            localeTag = v.locale.toLanguageTag(),
                                        )
                                    }
                            }.getOrDefault(emptyList())

                            _state.update {
                                it.copy(
                                    ttsReady = true,
                                    availableVoices = voices,
                                    error = if (it.error == "Iniciando servicio de voz…") null else it.error,
                                )
                            }
                            applyVoice(_state.value.selectedVoiceName)
                            if (pendingPlayAfterTtsReady) {
                                pendingPlayAfterTtsReady = false
                                mainHandler.post {
                                    if (activePlan != null) {
                                        playCurrentCue()
                                    }
                                }
                            }
                        }.start()
                    } else {
                        pendingPlayAfterTtsReady = false
                        _state.update { it.copy(ttsReady = false, isPlaying = false, error = "La lectura en voz alta no está disponible en este dispositivo") }
                    }
                }
                tts = instance
            }.onFailure {
                pendingPlayAfterTtsReady = false
                ttsInitStarted = false
                _state.update { it.copy(ttsReady = false, isPlaying = false, error = "No se pudo iniciar el servicio de voz") }
            }
        }.start()
    }

    fun loadPlan(
        bookId: String,
        bookTitle: String,
        plan: ChapterPlaybackPlan,
        startCueIndex: Int = 0,
        autoPlay: Boolean = false,
    ) {
        if (plan.mode == PlaybackMode.TTS_READ_ALOUD) {
            ensureTtsInitialized()
        }
        stopInternalAudio(resetPlaying = false)
        activePlan = plan
        val clamped = startCueIndex.coerceIn(0, (plan.cues.size - 1).coerceAtLeast(0))
        val cue = plan.cues.getOrNull(clamped)

        _state.update {
            it.copy(
                isPrepared = plan.cues.isNotEmpty(),
                mode = plan.mode,
                bookId = bookId,
                bookTitle = bookTitle,
                chapterIndex = plan.chapterIndex,
                chapterTitle = plan.chapterTitle,
                hasMediaOverlays = plan.hasMediaOverlays,
                cueIndex = clamped,
                totalCues = plan.cues.size,
                activeBlockIndex = cue?.blockIndex ?: -1,
                activeCharStart = cue?.charStart ?: 0,
                activeCharEnd = cue?.charEnd ?: 0,
                activeCueText = cue?.text.orEmpty(),
                error = if (plan.cues.isEmpty()) "No se encontró texto reproducible en este capítulo" else null,
            )
        }

        if (autoPlay && plan.cues.isNotEmpty()) {
            playCurrentCue()
        } else {
            syncNotification()
        }
    }

    fun togglePlayPause() {
        val current = _state.value
        if (current.isPlaying) {
            pause()
        } else {
            if (!current.isPrepared) return
            playCurrentCue()
        }
    }

    fun playFromBlock(blockIndex: Int) {
        val plan = activePlan ?: return
        val matchIdx = plan.cues.indexOfFirst { it.blockIndex >= blockIndex }.takeIf { it >= 0 } ?: 0
        jumpToCue(matchIdx, startPlaying = true)
    }

    fun jumpToCue(index: Int, startPlaying: Boolean = _state.value.isPlaying) {
        val plan = activePlan ?: return
        if (plan.cues.isEmpty()) return
        val clamped = index.coerceIn(0, plan.cues.lastIndex)
        val cue = plan.cues[clamped]
        stopInternalAudio(resetPlaying = false)
        _state.update {
            it.copy(
                cueIndex = clamped,
                activeBlockIndex = cue.blockIndex,
                activeCharStart = cue.charStart,
                activeCharEnd = cue.charEnd,
                activeCueText = cue.text,
                error = null,
            )
        }
        if (startPlaying) {
            playCurrentCue()
        } else {
            syncNotification()
        }
    }

    fun previousCue() {
        val cur = _state.value.cueIndex
        if (cur > 0) jumpToCue(cur - 1, startPlaying = _state.value.isPlaying)
    }

    fun nextCue() {
        val plan = activePlan ?: return
        val cur = _state.value.cueIndex
        if (cur + 1 < plan.cues.size) {
            jumpToCue(cur + 1, startPlaying = _state.value.isPlaying)
        } else if (_state.value.autoAdvance) {
            onChapterFinished(_state.value.chapterIndex + 1)
        }
    }

    fun pause() {
        pendingPlayAfterTtsReady = false
        stopInternalAudio(resetPlaying = true)
        syncNotification()
    }

    fun stop() {
        pendingPlayAfterTtsReady = false
        stopInternalAudio(resetPlaying = true)
        cancelSleepTimer()
        _state.update {
            it.copy(
                isPlaying = false,
                activeBlockIndex = -1,
                activeCharStart = 0,
                activeCharEnd = 0,
                sleepTimerRemainingSec = 0,
            )
        }
        PlaybackService.stop(context)
    }

    fun updateSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        _state.update { it.copy(speed = clamped) }
        tts?.setSpeechRate(clamped)
        mediaPlayer?.let { mp ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching {
                    val params = mp.playbackParams ?: PlaybackParams()
                    params.speed = clamped
                    mp.playbackParams = params
                }
            }
        }
    }

    fun updatePitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.6f, 1.5f)
        _state.update { it.copy(pitch = clamped) }
        tts?.setPitch(clamped)
    }

    fun updateVoice(voiceName: String) {
        _state.update { it.copy(selectedVoiceName = voiceName) }
        applyVoice(voiceName)
        if (_state.value.isPlaying && _state.value.mode == PlaybackMode.TTS_READ_ALOUD) {
            playCurrentCue()
        }
    }

    fun setAutoAdvance(enabled: Boolean) {
        _state.update { it.copy(autoAdvance = enabled) }
    }

    fun setSleepTimer(minutes: Int) {
        cancelSleepTimer()
        _state.update {
            it.copy(
                sleepTimerMinutes = minutes,
                sleepTimerRemainingSec = if (minutes > 0) minutes * 60 else 0,
            )
        }
        if (minutes > 0) {
            startSleepCountdown()
        }
    }

    private fun startSleepCountdown() {
        val runnable = object : Runnable {
            override fun run() {
                val rem = _state.value.sleepTimerRemainingSec - 1
                if (rem <= 0) {
                    _state.update { it.copy(sleepTimerRemainingSec = 0, sleepTimerMinutes = 0) }
                    pause()
                } else {
                    _state.update { it.copy(sleepTimerRemainingSec = rem) }
                    mainHandler.postDelayed(this, 1000L)
                }
            }
        }
        sleepTimerRunnable = runnable
        mainHandler.postDelayed(runnable, 1000L)
    }

    private fun cancelSleepTimer() {
        sleepTimerRunnable?.let { mainHandler.removeCallbacks(it) }
        sleepTimerRunnable = null
    }

    private fun applyVoice(name: String) {
        if (name.isEmpty()) return
        runCatching {
            val match = tts?.voices?.firstOrNull { it.name == name }
            if (match != null) {
                tts?.voice = match
            }
        }
    }

    private fun playCurrentCue() {
        val plan = activePlan ?: return
        val cue = plan.cues.getOrNull(_state.value.cueIndex) ?: return

        _state.update {
            it.copy(
                isPlaying = true,
                activeBlockIndex = cue.blockIndex,
                activeCharStart = cue.charStart,
                activeCharEnd = cue.charEnd,
                activeCueText = cue.text,
                error = null,
            )
        }

        if (plan.mode == PlaybackMode.MEDIA_OVERLAY && cue.audioPath != null) {
            playMediaOverlayCue(cue)
        } else {
            playTtsCue(cue)
        }
        syncNotification()
    }

    private fun playTtsCue(cue: PlaybackCue) {
        val engine = tts
        if (engine == null || !_state.value.ttsReady) {
            pendingPlayAfterTtsReady = true
            ensureTtsInitialized()
            _state.update { it.copy(isPlaying = false, error = "Iniciando servicio de voz…") }
            return
        }
        engine.setSpeechRate(_state.value.speed)
        engine.setPitch(_state.value.pitch)
        val uttId = currentUtteranceId(cue.cueIndex)
        engine.speak(cue.text, TextToSpeech.QUEUE_FLUSH, null, uttId)
    }

    private fun playMediaOverlayCue(cue: PlaybackCue) {
        val bookId = _state.value.bookId ?: return
        val relAudio = cue.audioPath ?: return
        val cached = LumenBridge.extractResourceToCache(bookId, relAudio).getOrElse { err ->
            _state.update { it.copy(isPlaying = false, error = "Falta la pista de audio: ${err.message}") }
            return
        }

        if (!File(cached).exists()) {
            _state.update { it.copy(isPlaying = false, error = "No se encontró el archivo de audio extraído") }
            return
        }

        runCatching {
            val mp = if (mediaPlayer != null && loadedAudioPath == cached) {
                mediaPlayer!!
            } else {
                releaseMediaPlayer()
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    setDataSource(cached)
                    prepare()
                    setOnCompletionListener {
                        mainHandler.post {
                            if (_state.value.isPlaying) advanceCueOrChapter()
                        }
                    }
                    mediaPlayer = this
                    loadedAudioPath = cached
                }
            }

            mp.seekTo(cue.clipBeginMs.toInt())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val params = mp.playbackParams ?: PlaybackParams()
                params.speed = _state.value.speed
                mp.playbackParams = params
            }
            mp.start()

            cancelAudioPoll()
            val endMs = cue.clipEndMs
            if (endMs != null && endMs > cue.clipBeginMs) {
                val poll = object : Runnable {
                    override fun run() {
                        val player = mediaPlayer ?: return
                        if (!_state.value.isPlaying) return
                        if (player.currentPosition.toLong() >= endMs) {
                            advanceCueOrChapter()
                        } else {
                            mainHandler.postDelayed(this, 60L)
                        }
                    }
                }
                audioPollRunnable = poll
                mainHandler.postDelayed(poll, 60L)
            }
        }.onFailure { err ->
            _state.update { it.copy(isPlaying = false, error = "Falló la reproducción de audio: ${err.message}") }
        }
    }

    private fun advanceCueOrChapter() {
        val plan = activePlan ?: return
        val nextIdx = _state.value.cueIndex + 1
        if (nextIdx < plan.cues.size) {
            jumpToCue(nextIdx, startPlaying = true)
        } else {
            // End-of-chapter sleep timer stops here cleanly.
            if (_state.value.sleepTimerMinutes == -1) {
                _state.update { it.copy(sleepTimerMinutes = 0) }
                pause()
            } else if (_state.value.autoAdvance) {
                onChapterFinished(_state.value.chapterIndex + 1)
            } else {
                pause()
            }
        }
    }

    private fun stopInternalAudio(resetPlaying: Boolean) {
        cancelAudioPoll()
        tts?.stop()
        runCatching {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        }
        if (resetPlaying) {
            _state.update { it.copy(isPlaying = false) }
        }
    }

    private fun cancelAudioPoll() {
        audioPollRunnable?.let { mainHandler.removeCallbacks(it) }
        audioPollRunnable = null
    }

    private fun releaseMediaPlayer() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        loadedAudioPath = null
    }

    private fun currentUtteranceId(index: Int): String = "lumen_cue_${_state.value.chapterIndex}_$index"

    private fun syncNotification() {
        val s = _state.value
        if (s.isPlaying) {
            PlaybackService.startOrUpdate(
                context = context,
                title = s.bookTitle.ifEmpty { "Lector Perenne" },
                subtitle = s.chapterTitle.ifEmpty { s.mode.label },
                isPlaying = true,
            )
        } else if (s.isPrepared) {
            PlaybackService.startOrUpdate(
                context = context,
                title = s.bookTitle.ifEmpty { "Lector Perenne" },
                subtitle = s.chapterTitle.ifEmpty { "En pausa" },
                isPlaying = false,
            )
        }
    }

    fun release() {
        pendingPlayAfterTtsReady = false
        stopInternalAudio(resetPlaying = true)
        cancelSleepTimer()
        releaseMediaPlayer()
        tts?.shutdown()
        tts = null
        ttsInitStarted = false
        PlaybackService.stop(context)
    }
}
