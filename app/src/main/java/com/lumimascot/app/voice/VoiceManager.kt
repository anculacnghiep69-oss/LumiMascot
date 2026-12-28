package com.lumimascot.app.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.lumimascot.app.data.LumiPreferences
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.model.MascotStateBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

/**
 * Hệ thống Giọng nói Lai (Hybrid Neural + Enhanced Local Voice Engine — v1.0.1):
 * 1. Giọng AI Studio (Gemini Neural TTS): Phát âm thanh người thật 24kHz WAV theo cơ chế cuốn chiếu từng câu
 *    (câu 1 phát ngay trong khi câu 2 tải ngầm song song -> nối câu mượt không khoảng lặng).
 * 2. Giọng Google Thiết bị nâng cấp:
 *    - Ép kết nối trực tiếp vào Google Speech Services (`com.google.android.tts`) thay vì bộ đọc mặc định thô cứng của hãng máy.
 *    - Tự động chọn Voice tiếng Việt chất lượng cao nhất (`QUALITY_VERY_HIGH` / Neural / Network).
 *    - Giữ nguyên `pitch = 1.0f` để bảo toàn tuyệt đối 6 thanh điệu tiếng Việt (không làm méo tiếng kim loại).
 * 3. Tự động chuẩn hóa văn bản tiếng Việt qua [SpeechTextNormalizer] trước khi đọc.
 */
class VoiceManager(
    private val context: Context,
    private val prefs: LumiPreferences
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val voiceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val speechAudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private var activeFocusRequest: AudioFocusRequest? = null
    private val geminiTts = GeminiTtsEngine(appContext) { prefs.geminiApiKey }

    private val sessionCounter = AtomicLong(0L)
    private var activeSpeechJob: Job? = null
    private var activeMediaPlayer: MediaPlayer? = null

    @Volatile
    private var activeFinalUtteranceId: String? = null
    private val completionCallbacks = ConcurrentHashMap<String, () -> Unit>()

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var speechRecognizer: SpeechRecognizer? = null

    init {
        initLocalTts(preferGoogleEngine = true)
    }

    private fun initLocalTts(preferGoogleEngine: Boolean) {
        val listener = TextToSpeech.OnInitListener { status ->
            if (status == TextToSpeech.SUCCESS) {
                configureReadyTts()
            } else if (preferGoogleEngine) {
                // Nếu máy không cài gói Google Speech Services riêng, chuyển về engine mặc định của hệ thống
                initLocalTts(preferGoogleEngine = false)
            }
        }

        tts = if (preferGoogleEngine) {
            TextToSpeech(appContext, listener, GOOGLE_TTS_PACKAGE)
        } else {
            TextToSpeech(appContext, listener)
        }
    }

    private fun configureReadyTts() {
        val engine = tts ?: return
        val viLocale = Locale("vi", "VN")
        val langResult = engine.setLanguage(viLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.getDefault())
        }

        applyBestVietnameseVoice(preferFemale = LumiVoicePersona.fromId(prefs.voicePersonaId).isFemale)

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                MascotStateBus.setSpeaking(true)
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId != null && utteranceId == activeFinalUtteranceId) {
                    activeFinalUtteranceId = null
                    MascotStateBus.setSpeaking(false)
                    abandonSpeechAudioFocus()
                    val cb = completionCallbacks.remove(utteranceId)
                    if (cb != null) mainHandler.post { cb() }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == null || utteranceId == activeFinalUtteranceId) {
                    activeFinalUtteranceId = null
                    MascotStateBus.setSpeaking(false)
                    abandonSpeechAudioFocus()
                }
                if (utteranceId != null) {
                    val cb = completionCallbacks.remove(utteranceId)
                    if (cb != null) mainHandler.post { cb() }
                }
            }
        })
        isTtsReady = true
    }

    /**
     * Quét danh sách giọng đọc tiếng Việt có sẵn trong Google Speech Services và chọn giọng Neural/Network mượt nhất.
     */
    private fun applyBestVietnameseVoice(preferFemale: Boolean) {
        val engine = tts ?: return
        runCatching {
            val available = engine.voices ?: return@runCatching
            val viVoices = available.filter { voice ->
                voice.locale?.language.equals("vi", ignoreCase = true) &&
                    !voice.features.orEmpty().contains("notInstalled")
            }
            if (viVoices.isEmpty()) {
                engine.setLanguage(Locale("vi", "VN"))
                return@runCatching
            }

            val bestVoice = viVoices.maxByOrNull { voice ->
                scoreVoiceQuality(voice, preferFemale)
            }
            if (bestVoice != null) {
                engine.voice = bestVoice
            } else {
                engine.setLanguage(Locale("vi", "VN"))
            }
        }.onFailure {
            engine.setLanguage(Locale("vi", "VN"))
        }
    }

    private fun scoreVoiceQuality(voice: Voice, preferFemale: Boolean): Int {
        var score = 0
        val lowerName = voice.name.lowercase()
        score += when {
            voice.quality >= Voice.QUALITY_VERY_HIGH -> 1000
            voice.quality >= Voice.QUALITY_HIGH -> 650
            voice.quality >= Voice.QUALITY_NORMAL -> 300
            else -> 0
        }
        if (lowerName.contains("neural") || lowerName.contains("wavenet") || lowerName.contains("network")) {
            score += 220
        }
        // Ưu tiên màu giọng khớp giới tính đã chọn (Google TTS thường đặt mã gft/vie/sfg cho nữ, vnm/gfm cho nam)
        val looksMale = lowerName.contains("male") && !lowerName.contains("female") ||
            lowerName.contains("-vnm-") || lowerName.contains("-gfm-") || lowerName.endsWith("-d-local")
        if (preferFemale && !looksMale) score += 110
        if (!preferFemale && looksMale) score += 110
        score -= (voice.latency / 10)
        return score
    }

    fun speak(
        text: String,
        mood: MascotMood = MascotMood.HAPPY,
        enabled: Boolean = true,
        onDone: (() -> Unit)? = null
    ) {
        if (!enabled || text.isBlank()) {
            if (onDone != null) mainHandler.post { onDone() }
            return
        }

        val normalized = SpeechTextNormalizer.toSpokenVietnamese(text)
        val sentences = SpeechTextNormalizer.splitIntoSmoothSentences(normalized)
        if (sentences.isEmpty()) {
            if (onDone != null) mainHandler.post { onDone() }
            return
        }

        stopSpeaking()
        val sessionId = sessionCounter.incrementAndGet()

        val engineMode = runCatching { VoiceEngineMode.valueOf(prefs.voiceEngineModeName) }
            .getOrDefault(VoiceEngineMode.GEMINI_NEURAL)
        val persona = LumiVoicePersona.fromId(prefs.voicePersonaId)
        val speed = prefs.voiceSpeed.coerceIn(0.80f, 1.30f)

        if (engineMode == VoiceEngineMode.GEMINI_NEURAL && geminiTts.hasValidApiKey()) {
            val stylePrompt = when (mood) {
                MascotMood.ALERT -> "clear, attentive, calm and professional Vietnamese assistant"
                MascotMood.SLEEPY -> "gentle, soft, warm and soothing Vietnamese assistant"
                else -> "warm, smooth, natural, friendly Vietnamese executive assistant"
            }
            activeSpeechJob = voiceScope.launch {
                playPipelinedNeuralSentences(
                    sentences = sentences,
                    persona = persona,
                    stylePrompt = stylePrompt,
                    speed = speed,
                    sessionId = sessionId,
                    fallbackLocale = Locale("vi", "VN"),
                    onDone = onDone
                )
            }
        } else {
            speakSentencesWithLocalTts(
                sentences = sentences,
                locale = Locale("vi", "VN"),
                preferFemale = persona.isFemale,
                speed = speed,
                sessionId = sessionId,
                onDone = onDone
            )
        }
    }

    fun speakInLocale(
        text: String,
        locale: Locale,
        enabled: Boolean = true,
        onDone: (() -> Unit)? = null
    ) {
        if (!enabled || text.isBlank()) {
            if (onDone != null) mainHandler.post { onDone() }
            return
        }

        val normalized = if (locale.language.equals("vi", ignoreCase = true)) {
            SpeechTextNormalizer.toSpokenVietnamese(text)
        } else {
            text.replace(Regex("""[*_`#\[\]]"""), " ").replace(Regex("""\s+"""), " ").trim()
        }
        val sentences = SpeechTextNormalizer.splitIntoSmoothSentences(normalized)
        if (sentences.isEmpty()) {
            if (onDone != null) mainHandler.post { onDone() }
            return
        }

        stopSpeaking()
        val sessionId = sessionCounter.incrementAndGet()
        val engineMode = runCatching { VoiceEngineMode.valueOf(prefs.voiceEngineModeName) }
            .getOrDefault(VoiceEngineMode.GEMINI_NEURAL)
        val persona = LumiVoicePersona.fromId(prefs.voicePersonaId)
        val speed = prefs.voiceSpeed.coerceIn(0.80f, 1.30f)

        if (engineMode == VoiceEngineMode.GEMINI_NEURAL && geminiTts.hasValidApiKey()) {
            activeSpeechJob = voiceScope.launch {
                playPipelinedNeuralSentences(
                    sentences = sentences,
                    persona = persona,
                    stylePrompt = "clear, smooth, natural native pronunciation",
                    speed = speed,
                    sessionId = sessionId,
                    fallbackLocale = locale,
                    onDone = onDone
                )
            }
        } else {
            speakSentencesWithLocalTts(
                sentences = sentences,
                locale = locale,
                preferFemale = persona.isFemale,
                speed = speed,
                sessionId = sessionId,
                onDone = onDone
            )
        }
    }

    /**
     * Tổng hợp và phát cuốn chiếu (Sentence Pipelining):
     * Tải trước song song tối đa 2 câu tiếp theo trong lúc câu hiện tại đang phát trên loa,
     * đảm bảo chuyển câu liền mạch 0ms. Nếu rớt mạng giữa chừng, tự chuyển phần còn lại sang Local TTS.
     */
    private suspend fun playPipelinedNeuralSentences(
        sentences: List<String>,
        persona: LumiVoicePersona,
        stylePrompt: String,
        speed: Float,
        sessionId: Long,
        fallbackLocale: Locale,
        onDone: (() -> Unit)?
    ) {
        val prefetched = HashMap<Int, Deferred<Result<File>>>()

        fun ensurePrefetched(index: Int) {
            if (index in sentences.indices && !prefetched.containsKey(index)) {
                prefetched[index] = voiceScope.async(Dispatchers.IO) {
                    geminiTts.synthesizeToWav(sentences[index], persona, stylePrompt)
                }
            }
        }

        // Khởi động tổng hợp ngay câu 0 và câu 1 cùng lúc
        ensurePrefetched(0)
        ensurePrefetched(1)

        try {
            for (i in sentences.indices) {
                if (sessionCounter.get() != sessionId) return
                // Tải gối đầu câu i + 2 trong lúc chuẩn bị phát câu i
                ensurePrefetched(i + 2)

                val wavResult = prefetched.remove(i)?.await()
                    ?: geminiTts.synthesizeToWav(sentences[i], persona, stylePrompt)

                if (sessionCounter.get() != sessionId) return

                if (wavResult.isFailure) {
                    // Hủy các bản tải ngầm còn lại và chuyển mượt phần câu chưa đọc sang Google Local TTS
                    prefetched.values.forEach { it.cancel() }
                    prefetched.clear()
                    val remaining = sentences.subList(i, sentences.size)
                    speakSentencesWithLocalTts(
                        sentences = remaining,
                        locale = fallbackLocale,
                        preferFemale = persona.isFemale,
                        speed = speed,
                        sessionId = sessionId,
                        onDone = onDone
                    )
                    return
                }

                val wavFile = wavResult.getOrThrow()
                if (i == 0) {
                    requestSpeechAudioFocus()
                    MascotStateBus.setSpeaking(true)
                }
                val playedOk = playWavFileSuspend(wavFile, speed, sessionId)
                if (!playedOk && sessionCounter.get() == sessionId) {
                    prefetched.values.forEach { it.cancel() }
                    prefetched.clear()
                    val remaining = sentences.subList(i, sentences.size)
                    speakSentencesWithLocalTts(
                        sentences = remaining,
                        locale = fallbackLocale,
                        preferFemale = persona.isFemale,
                        speed = speed,
                        sessionId = sessionId,
                        onDone = onDone
                    )
                    return
                }
            }

            if (sessionCounter.get() == sessionId) {
                MascotStateBus.setSpeaking(false)
                abandonSpeechAudioFocus()
                onDone?.invoke()
            }
        } finally {
            prefetched.values.forEach { it.cancel() }
            prefetched.clear()
        }
    }

    private suspend fun playWavFileSuspend(
        wavFile: File,
        speed: Float,
        sessionId: Long
    ): Boolean = suspendCancellableCoroutine { cont ->
        if (sessionCounter.get() != sessionId) {
            cont.resume(false)
            return@suspendCancellableCoroutine
        }

        val player = MediaPlayer()
        activeMediaPlayer = player

        cont.invokeOnCancellation {
            releasePlayerSafely(player)
        }

        try {
            player.setAudioAttributes(speechAudioAttributes)
            player.setDataSource(wavFile.absolutePath)
            player.prepare()

            // Giữ pitch = 1.0f tuyệt đối để âm sắc tiếng Việt tự nhiên, chỉ áp dụng tốc độ đọc
            runCatching {
                player.playbackParams = PlaybackParams()
                    .setPitch(1.0f)
                    .setSpeed(speed.coerceIn(0.80f, 1.30f))
            }

            player.setOnCompletionListener { mp ->
                releasePlayerSafely(mp)
                if (cont.isActive) cont.resume(true)
            }
            player.setOnErrorListener { mp, _, _ ->
                releasePlayerSafely(mp)
                if (cont.isActive) cont.resume(false)
                true
            }
            player.start()
        } catch (_: Exception) {
            releasePlayerSafely(player)
            if (cont.isActive) cont.resume(false)
        }
    }

    private fun speakSentencesWithLocalTts(
        sentences: List<String>,
        locale: Locale,
        preferFemale: Boolean,
        speed: Float,
        sessionId: Long,
        onDone: (() -> Unit)?
    ) {
        val engine = tts
        if (!isTtsReady || engine == null || sentences.isEmpty() || sessionCounter.get() != sessionId) {
            MascotStateBus.setSpeaking(false)
            abandonSpeechAudioFocus()
            if (onDone != null) mainHandler.post { onDone() }
            return
        }

        if (locale.language.equals("vi", ignoreCase = true)) {
            applyBestVietnameseVoice(preferFemale)
        } else {
            val res = engine.setLanguage(locale)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
        }

        // BẮT BUỘC giữ pitch = 1.0f để không bóp méo thanh điệu tiếng Việt!
        engine.setPitch(1.0f)
        engine.setSpeechRate(speed.coerceIn(0.80f, 1.30f))
        engine.setAudioAttributes(speechAudioAttributes)
        requestSpeechAudioFocus()

        val batchPrefix = "lumi_${sessionId}_${UUID.randomUUID()}"
        val lastIndex = sentences.lastIndex
        val finalId = "${batchPrefix}_$lastIndex"
        activeFinalUtteranceId = finalId
        if (onDone != null) {
            completionCallbacks[finalId] = onDone
        }

        sentences.forEachIndexed { idx, sentence ->
            val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val uttId = "${batchPrefix}_$idx"
            engine.speak(sentence, queueMode, null, uttId)
        }
    }

    private fun releasePlayerSafely(player: MediaPlayer?) {
        if (player == null) return
        if (activeMediaPlayer === player) {
            activeMediaPlayer = null
        }
        runCatching {
            if (player.isPlaying) player.stop()
        }
        runCatching { player.reset() }
        runCatching { player.release() }
    }

    private fun requestSpeechAudioFocus() {
        runCatching {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(speechAudioAttributes)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener { }
                .build()
            activeFocusRequest = req
            audioManager.requestAudioFocus(req)
        }
    }

    private fun abandonSpeechAudioFocus() {
        val req = activeFocusRequest ?: return
        activeFocusRequest = null
        runCatching { audioManager.abandonAudioFocusRequest(req) }
    }

    fun stopSpeaking() {
        sessionCounter.incrementAndGet()
        activeFinalUtteranceId = null
        completionCallbacks.clear()
        geminiTts.cancelInFlight()
        activeSpeechJob?.cancel()
        activeSpeechJob = null
        releasePlayerSafely(activeMediaPlayer)
        runCatching { tts?.stop() }
        abandonSpeechAudioFocus()
        MascotStateBus.setSpeaking(false)
    }

    fun startListening(
        languageTag: String = "vi-VN",
        onPartialResult: (String) -> Unit,
        onFinalResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        stopSpeaking()

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("Thiết bị chưa bật dịch vụ nhận diện giọng nói Google.")
            return
        }

        stopListening()

        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                MascotStateBus.setListening(true)
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                MascotStateBus.setListening(false)
            }

            override fun onError(error: Int) {
                MascotStateBus.setListening(false)
                val friendly = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Lỗi ghi âm micro."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Bạn chưa cấp quyền Micro cho Lumi."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Cần kết nối mạng để nhận diện giọng nói."
                    SpeechRecognizer.ERROR_NO_MATCH -> "NO_MATCH"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "SPEECH_TIMEOUT"
                    else -> "Chưa nhận diện được giọng nói (mã $error)."
                }
                onError(friendly)
            }

            override fun onResults(results: Bundle?) {
                MascotStateBus.setListening(false)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spoken = matches?.firstOrNull().orEmpty().trim()
                if (spoken.isNotEmpty()) {
                    onFinalResult(spoken)
                } else {
                    onError("NO_MATCH")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (partial.isNotBlank()) {
                    onPartialResult(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        recognizer.startListening(intent)
    }

    fun stopListening() {
        speechRecognizer?.stopListening()
        speechRecognizer?.destroy()
        speechRecognizer = null
        MascotStateBus.setListening(false)
    }

    fun release() {
        stopSpeaking()
        stopListening()
        voiceScope.cancel()
        runCatching { tts?.shutdown() }
        tts = null
    }

    companion object {
        private const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"
    }
}
