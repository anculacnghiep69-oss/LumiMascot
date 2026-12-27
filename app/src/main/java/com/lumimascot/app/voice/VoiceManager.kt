package com.lumimascot.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.model.MascotStateBus
import java.util.Locale
import java.util.UUID

/**
 * Quản lý giao tiếp giọng nói 2 chiều đa ngôn ngữ cho linh vật Lumi:
 * - TTS tiếng Việt biến đổi ngữ điệu theo [MascotMood]
 * - TTS đa ngôn ngữ [speakInLocale] cho Phiên dịch Cabin 2 chiều (Anh / Nhật / Hàn / Trung / Việt)
 * - STT qua Android SpeechRecognizer
 */
class VoiceManager(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var speechRecognizer: SpeechRecognizer? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val viLocale = Locale("vi", "VN")
                val result = tts?.setLanguage(viLocale)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.getDefault())
                }
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        MascotStateBus.setSpeaking(true)
                    }

                    override fun onDone(utteranceId: String?) {
                        MascotStateBus.setSpeaking(false)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        MascotStateBus.setSpeaking(false)
                    }
                })
                isTtsReady = true
            }
        }
    }

    fun speak(text: String, mood: MascotMood = MascotMood.HAPPY, enabled: Boolean = true) {
        if (!enabled || !isTtsReady || text.isBlank()) return

        val cleanText = text
            .replace(Regex("""[*_`#\[\]]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleanText.isEmpty()) return

        tts?.setLanguage(Locale("vi", "VN"))
        when (mood) {
            MascotMood.HAPPY -> {
                tts?.setPitch(1.12f)
                tts?.setSpeechRate(1.04f)
            }
            MascotMood.ALERT -> {
                tts?.setPitch(1.05f)
                tts?.setSpeechRate(1.10f)
            }
            MascotMood.SLEEPY -> {
                tts?.setPitch(0.92f)
                tts?.setSpeechRate(0.88f)
            }
            else -> {
                tts?.setPitch(1.06f)
                tts?.setSpeechRate(1.0f)
            }
        }

        val utteranceId = "lumi_${UUID.randomUUID()}"
        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    /**
     * Đọc giọng nói theo ngôn ngữ bất kỳ (Phiên dịch Cabin 2 chiều: Anh / Nhật / Hàn / Trung / Việt).
     */
    fun speakInLocale(text: String, locale: Locale, enabled: Boolean = true) {
        if (!enabled || !isTtsReady || text.isBlank()) return
        val cleanText = text
            .replace(Regex("""[*_`#\[\]]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleanText.isEmpty()) return

        val langRes = tts?.setLanguage(locale)
        if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale.US)
        }
        tts?.setPitch(1.04f)
        tts?.setSpeechRate(0.98f)
        val utteranceId = "lumi_interp_${UUID.randomUUID()}"
        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stopSpeaking() {
        tts?.stop()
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
                    SpeechRecognizer.ERROR_NO_MATCH -> "Em chưa nghe rõ sếp nói gì, thử lại nhé!"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Em chưa nghe thấy giọng nói nào."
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
                    onError("Em chưa nghe rõ câu lệnh, sếp nói lại nhé!")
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
        stopListening()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
