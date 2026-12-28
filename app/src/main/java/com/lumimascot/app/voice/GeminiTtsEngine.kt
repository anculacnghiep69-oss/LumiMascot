package com.lumimascot.app.voice

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

enum class VoiceEngineMode(val labelVi: String, val descVi: String) {
    GEMINI_NEURAL(
        "Giọng AI Studio (Siêu mượt)",
        "Giọng người thật tự nhiên qua Gemini Neural TTS, tự chuyển về giọng máy khi ngoại tuyến."
    ),
    GOOGLE_LOCAL(
        "Giọng Google Thiết bị (Tức thì)",
        "Phản hồi ngay lập tức 0 giây, hoạt động ngoại tuyến qua Google Speech Services."
    )
}

enum class LumiVoicePersona(val voiceId: String, val labelVi: String, val isFemale: Boolean) {
    DESPINA("Despina", "Despina — Nữ mượt mà, êm dịu", true),
    SULAFAT("Sulafat", "Sulafat — Nữ trầm ấm, truyền cảm", true),
    AOEDE("Aoede", "Aoede — Nữ tự nhiên, thanh thoát", true),
    KORE("Kore", "Kore — Nữ rõ ràng, dứt khoát", true),
    CHARON("Charon", "Charon — Nam điềm tĩnh, chuyên nghiệp", false);

    companion object {
        fun fromId(id: String): LumiVoicePersona =
            entries.firstOrNull { it.voiceId.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
                ?: DESPINA
    }
}

/**
 * Bộ tổng hợp giọng nói Neural AI chất lượng phòng thu qua Google Gemini TTS API:
 * - Ưu tiên dòng Gemini 3.8 Neural TTS (`/v1beta/interactions`: `gemini-3.8-flash-tts`, `gemini-3.8-flash-lite-tts`).
 * - Tự động tương thích ngược với `/v1beta/models/{model}:generateContent` (`gemini-3.1-flash-tts-preview`, `gemini-2.5-flash-preview-tts`).
 * - Tự nhận diện định dạng WAV có sẵn RIFF header hoặc bọc PCM 24kHz 16-bit mono thành WAV chuẩn.
 * - Tích hợp bộ đệm đĩa LRU (40 câu gần nhất) và cho phép hủy tức thì các request đang bay khi người dùng ngắt lời.
 */
class GeminiTtsEngine(
    context: Context,
    private val apiKeyProvider: () -> String
) {
    private val cacheDir = File(context.applicationContext.cacheDir, "lumi_neural_tts").apply { mkdirs() }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val activeCalls = CopyOnWriteArrayList<Call>()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(11, TimeUnit.SECONDS)
        .build()

    // Ghi nhớ tuyến model TTS phản hồi thành công gần nhất để các câu sau không mất thời gian thử lại
    @Volatile
    private var preferredRoute: String? = null

    private val interactionModels = listOf(
        "gemini-3.8-flash-tts",
        "gemini-3.8-flash-lite-tts"
    )

    private val generateContentModels = listOf(
        "gemini-3.1-flash-tts-preview",
        "gemini-2.5-flash-preview-tts"
    )

    fun hasValidApiKey(): Boolean {
        val key = apiKeyProvider().trim()
        return key.isNotEmpty() && !key.startsWith("AQ.") && !key.startsWith("ya29.")
    }

    fun cancelInFlight() {
        val snapshot = activeCalls.toList()
        activeCalls.clear()
        snapshot.forEach { runCatching { it.cancel() } }
    }

    suspend fun synthesizeToWav(
        spokenText: String,
        persona: LumiVoicePersona,
        stylePrompt: String = "warm, smooth, natural, clear conversational assistant"
    ): Result<File> = withContext(Dispatchers.IO) {
        val clean = spokenText.trim()
        if (clean.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Empty speech text"))
        }
        val apiKey = apiKeyProvider().trim()
        if (!hasValidApiKey()) {
            return@withContext Result.failure(IllegalStateException("NO_VALID_API_KEY"))
        }

        // 1. Kiểm tra bộ nhớ đệm WAV trên đĩa (phát tức thì 0ms nếu câu quen thuộc)
        val cacheKey = sha256("${persona.voiceId}|$stylePrompt|$clean")
        val cachedFile = File(cacheDir, "$cacheKey.wav")
        if (cachedFile.exists() && cachedFile.length() > 128L) {
            cachedFile.setLastModified(System.currentTimeMillis())
            return@withContext Result.success(cachedFile)
        }

        // 2. Xây dựng thứ tự ưu tiên model dựa trên model đã chạy thành công trước đó
        val routes = buildOrderedRoutes()
        var lastErr: Throwable? = null

        for (route in routes) {
            val attempt = if (route.startsWith("interactions:")) {
                val model = route.removePrefix("interactions:")
                callInteractionsTts(apiKey, model, clean, persona.voiceId, stylePrompt)
            } else {
                val model = route.removePrefix("generate:")
                callGenerateContentTts(apiKey, model, clean, persona.voiceId)
            }

            if (attempt.isSuccess) {
                val wavBytes = attempt.getOrThrow()
                if (wavBytes.size > 128) {
                    preferredRoute = route
                    writeAndTrimCache(cachedFile, wavBytes)
                    return@withContext Result.success(cachedFile)
                }
            } else {
                val ex = attempt.exceptionOrNull()
                if (ex?.message == "CANCELLED") {
                    return@withContext Result.failure(ex)
                }
                lastErr = ex
            }
        }

        Result.failure(lastErr ?: IllegalStateException("Không tổng hợp được âm thanh Gemini TTS"))
    }

    private fun buildOrderedRoutes(): List<String> {
        val defaults = interactionModels.map { "interactions:$it" } +
            generateContentModels.map { "generate:$it" }
        val saved = preferredRoute
        return if (saved != null && saved in defaults) {
            listOf(saved) + defaults.filterNot { it == saved }
        } else {
            defaults
        }
    }

    private fun callInteractionsTts(
        apiKey: String,
        model: String,
        text: String,
        voiceName: String,
        stylePrompt: String
    ): Result<ByteArray> {
        val payload = JSONObject()
            .put("model", model)
            .put(
                "input",
                JSONArray().put(
                    JSONObject()
                        .put("type", "user_input")
                        .put(
                            "content",
                            JSONArray().put(
                                JSONObject()
                                    .put("type", "text")
                                    .put("text", text)
                                    .put(
                                        "annotations",
                                        JSONArray().put(
                                            JSONObject()
                                                .put("type", "speech_metadata")
                                                .put("style", stylePrompt)
                                        )
                                    )
                            )
                        )
                )
            )
            .put("response_format", JSONObject().put("type", "audio"))
            .put(
                "generation_config",
                JSONObject().put(
                    "speech_config",
                    JSONArray().put(JSONObject().put("voice", voiceName))
                )
            )

        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/interactions")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        return executeCall(request) { bodyStr ->
            val root = JSONObject(bodyStr)
            var base64Audio = root.optJSONObject("output_audio")?.optString("data").orEmpty()

            if (base64Audio.isEmpty()) {
                val steps = root.optJSONArray("steps")
                if (steps != null) {
                    for (i in steps.length() - 1 downTo 0) {
                        val step = steps.optJSONObject(i) ?: continue
                        val content = step.optJSONArray("content") ?: continue
                        for (j in content.length() - 1 downTo 0) {
                            val item = content.optJSONObject(j) ?: continue
                            if (item.optString("type") == "audio") {
                                val data = item.optString("data")
                                if (data.isNotBlank()) {
                                    base64Audio = data
                                    break
                                }
                            }
                        }
                        if (base64Audio.isNotEmpty()) break
                    }
                }
            }

            if (base64Audio.isBlank()) {
                throw IllegalStateException("Phản hồi interactions không chứa dữ liệu âm thanh")
            }
            val rawBytes = Base64.decode(base64Audio, Base64.DEFAULT)
            ensureWavContainer(rawBytes, sampleRate = 24000)
        }
    }

    private fun callGenerateContentTts(
        apiKey: String,
        model: String,
        text: String,
        voiceName: String
    ): Result<ByteArray> {
        val payload = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", text))
                    )
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", voiceName)
                            )
                        )
                    )
            )

        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        return executeCall(request) { bodyStr ->
            val root = JSONObject(bodyStr)
            val parts = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IllegalStateException("Không có candidates âm thanh")

            var base64Audio = ""
            var mimeType = ""
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val inline = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
                if (inline != null) {
                    val data = inline.optString("data")
                    if (data.isNotBlank()) {
                        base64Audio = data
                        mimeType = inline.optString("mimeType").ifBlank { inline.optString("mime_type") }
                        break
                    }
                }
            }

            if (base64Audio.isBlank()) {
                throw IllegalStateException("Phản hồi generateContent không có inlineData âm thanh")
            }

            val sampleRate = Regex("""rate=(\d+)""").find(mimeType)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000
            val rawBytes = Base64.decode(base64Audio, Base64.DEFAULT)
            ensureWavContainer(rawBytes, sampleRate = sampleRate)
        }
    }

    private fun executeCall(request: Request, parser: (String) -> ByteArray): Result<ByteArray> {
        val call = httpClient.newCall(request)
        activeCalls.add(call)
        return try {
            call.execute().use { response ->
                if (call.isCanceled()) {
                    return Result.failure(IllegalStateException("CANCELLED"))
                }
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return Result.failure(IllegalStateException("HTTP ${response.code}"))
                }
                Result.success(parser(bodyStr))
            }
        } catch (e: Exception) {
            if (call.isCanceled()) {
                Result.failure(IllegalStateException("CANCELLED"))
            } else {
                Result.failure(e)
            }
        } finally {
            activeCalls.remove(call)
        }
    }

    /**
     * Nếu dữ liệu đã là file WAV (bắt đầu bằng "RIFF") thì giữ nguyên;
     * nếu là raw 16-bit PCM little-endian mono (`audio/L16`) thì đóng gói header RIFF WAV 44-byte chuẩn.
     */
    private fun ensureWavContainer(audioBytes: ByteArray, sampleRate: Int): ByteArray {
        if (audioBytes.size >= 44 &&
            audioBytes[0] == 'R'.code.toByte() &&
            audioBytes[1] == 'I'.code.toByte() &&
            audioBytes[2] == 'F'.code.toByte() &&
            audioBytes[3] == 'F'.code.toByte()
        ) {
            return audioBytes
        }

        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val dataSize = audioBytes.size
        val totalChunkSize = 36 + dataSize

        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(totalChunkSize)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16) // PCM Subchunk1Size
        buffer.putShort(1) // AudioFormat = 1 (Linear PCM)
        buffer.putShort(channels.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(byteRate)
        buffer.putShort(blockAlign)
        buffer.putShort(bitsPerSample.toShort())
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataSize)
        buffer.put(audioBytes)
        return buffer.array()
    }

    private fun writeAndTrimCache(target: File, bytes: ByteArray) {
        runCatching {
            val tmp = File(cacheDir, "${target.name}.tmp")
            tmp.writeBytes(bytes)
            tmp.renameTo(target)

            val files = cacheDir.listFiles()?.filter { it.name.endsWith(".wav") }.orEmpty()
            if (files.size > 40) {
                files.sortedBy { it.lastModified() }
                    .take(files.size - 40)
                    .forEach { it.delete() }
            }
        }
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(16).joinToString("") { "%02x".format(it) }
    }
}
