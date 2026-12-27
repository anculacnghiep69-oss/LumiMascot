package com.lumimascot.app.brain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed class GeminiDecision {
    data class CallSkill(
        val skillId: String,
        val args: Map<String, String>
    ) : GeminiDecision()

    data class DirectReply(val text: String) : GeminiDecision()
    data class Error(val message: String) : GeminiDecision()
}

data class MemoryTurn(val isUser: Boolean, val text: String)

/**
 * Client gọi trực tiếp Gemini REST API hỗ trợ Function Calling + Trí nhớ hội thoại + Ghi chú cá nhân.
 */
class GeminiClient(
    private val apiKeyProvider: () -> String,
    initialModel: String = "gemini-3.5-flash-lite"
) {
    private val fallbackModels = listOf(
        initialModel,
        "gemini-3.5-flash-lite",
        "gemini-3.8-flash",
        "gemini-flash-latest",
        "gemini-3-flash-preview",
        "gemini-3.1-flash-lite-preview",
        "gemini-2.5-flash-lite"
    ).distinct()

    @Volatile
    var activeModel: String = initialModel
        private set

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun decide(
        userText: String,
        skills: List<MascotSkill>,
        recentHistory: List<MemoryTurn> = emptyList(),
        savedNotes: List<String> = emptyList()
    ): GeminiDecision = withContext(Dispatchers.IO) {
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isEmpty()) {
            return@withContext GeminiDecision.Error("NO_API_KEY")
        }

        val payload = buildRequestBody(userText, skills, recentHistory, savedNotes)
        val rawResult = executeRawWithFallback(apiKey, payload)
        rawResult.fold(
            onSuccess = { body -> parseGeminiResponse(body, skills) },
            onFailure = { err -> GeminiDecision.Error(err.message ?: "Không kết nối được Gemini") }
        )
    }

    private fun buildRequestBody(
        userText: String,
        skills: List<MascotSkill>,
        recentHistory: List<MemoryTurn>,
        savedNotes: List<String>
    ): JSONObject {
        val functionDeclarations = JSONArray()
        for (skill in skills) {
            val fnName = encodeSkillName(skill.id)
            val props = JSONObject()
            for ((paramName, paramDesc) in skill.parameterSchema) {
                props.put(
                    paramName,
                    JSONObject()
                        .put("type", "STRING")
                        .put("description", paramDesc)
                )
            }

            val fnObj = JSONObject()
                .put("name", fnName)
                .put("description", skill.description)
                .put(
                    "parameters",
                    JSONObject()
                        .put("type", "OBJECT")
                        .put("properties", props)
                )
            functionDeclarations.put(fnObj)
        }

        val notesSection = if (savedNotes.isNotEmpty()) {
            "\nTrí nhớ ghi chú hiện tại của người dùng:\n" + savedNotes.take(8).joinToString("\n") { "- $it" }
        } else {
            ""
        }

        val systemInstruction = JSONObject().put(
            "parts",
            JSONArray().put(
                JSONObject().put(
                    "text",
                    "Bạn là Lumi, một linh vật trợ lý ảo sống động, thông minh, ấm áp và hài hước đang sinh hoạt trên màn hình điện thoại Android. " +
                        "Trả lời bằng tiếng Việt ngắn gọn (1-3 câu) để đọc thành tiếng nghe tự nhiên. " +
                        "Nếu người dùng yêu cầu thực hiện bất kỳ hành động nào khớp với công cụ (đèn pin, mở ứng dụng, âm lượng, tập trung Pomodoro, " +
                        "tìm kiếm/bản đồ, ghi chú, nhắc việc, kiểm tra pin/định vị, hoặc gọi linh vật máy con), HÃY GỌI ĐÚNG CÔNG CỤ ĐÓ.$notesSection"
                )
            )
        )

        val contents = JSONArray()
        for (turn in recentHistory.takeLast(6)) {
            contents.put(
                JSONObject()
                    .put("role", if (turn.isUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
            )
        }
        contents.put(
            JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", userText)))
        )

        return JSONObject()
            .put("system_instruction", systemInstruction)
            .put("contents", contents)
            .put("tools", JSONArray().put(JSONObject().put("function_declarations", functionDeclarations)))
    }

    private fun parseGeminiResponse(rawJson: String, skills: List<MascotSkill>): GeminiDecision {
        val root = JSONObject(rawJson)
        val candidates = root.optJSONArray("candidates") ?: return GeminiDecision.Error("Phản hồi rỗng từ Gemini")
        if (candidates.length() == 0) return GeminiDecision.Error("Không có câu trả lời từ Gemini")

        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return GeminiDecision.Error("Không tìm thấy nội dung phản hồi")

        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            val fnCall = part.optJSONObject("functionCall")
            if (fnCall != null) {
                val fnName = fnCall.optString("name")
                val skillId = decodeSkillName(fnName, skills)
                val argsObj = fnCall.optJSONObject("args") ?: JSONObject()
                val argsMap = mutableMapOf<String, String>()
                val keys = argsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    argsMap[key] = argsObj.opt(key)?.toString().orEmpty()
                }
                return GeminiDecision.CallSkill(skillId = skillId, args = argsMap)
            }
        }

        val textBuilder = StringBuilder()
        for (i in 0 until parts.length()) {
            val text = parts.getJSONObject(i).optString("text")
            if (text.isNotBlank()) textBuilder.append(text)
        }
        val reply = textBuilder.toString().trim()
        return if (reply.isNotEmpty()) {
            GeminiDecision.DirectReply(reply)
        } else {
            GeminiDecision.Error("Gemini không trả về văn bản hoặc lệnh gọi công cụ")
        }
    }

    /**
     * Mắt Thần AI (Multimodal Vision): Gửi ảnh Base64 + câu hỏi tới Gemini 2.5 Flash để nhìn,
     * giải bài tập, dịch tài liệu, đọc hóa đơn hoặc nhận diện vật thể.
     */
    suspend fun analyzeImage(jpegBase64: String, userPrompt: String): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Chưa có Gemini API Key. Sếp vào tab 'Gia đình & AI' nhập key để bật Mắt Thần AI nhé!"))
        }

        val parts = JSONArray()
            .put(JSONObject().put("text", userPrompt))
            .put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", jpegBase64)
                )
            )

        val payload = JSONObject()
            .put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(
                        JSONObject().put(
                            "text",
                            "Bạn là Lumi, trợ lý AI có Mắt Thần quan sát qua camera. Hãy phân tích bức ảnh chính xác, dễ hiểu, ngắn gọn bằng tiếng Việt (tối đa 5 câu) để đọc thành tiếng."
                        )
                    )
                )
            )
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))

        callSimpleGenerate(apiKey, payload)
    }

    /**
     * Gọi chuyên gia AI chuyên sâu (dùng cho Hội đồng 3 Chuyên gia & Kiểm định Lừa đảo).
     */
    suspend fun askSpecialist(systemRole: String, prompt: String): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("NO_API_KEY"))
        }
        val payload = JSONObject()
            .put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemRole)))
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
        callSimpleGenerate(apiKey, payload)
    }

    /**
     * Kiểm tra trực tiếp Gemini API Key có hoạt động không (dùng cho nút "Kiểm tra kết nối AI").
     */
    suspend fun testApiKey(candidateKey: String = apiKeyProvider()): Result<String> = withContext(Dispatchers.IO) {
        val key = candidateKey.trim()
        if (key.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("API Key đang trống."))
        }
        val payload = JSONObject().put(
            "contents",
            JSONArray().put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", "Trả lời ngắn đúng 1 câu tiếng Việt: Xin chào sếp, não bộ Gemini AI của Lumi đã kết nối thành công!")))
            )
        )
        callSimpleGenerate(key, payload)
    }

    /**
     * Bộ lập kế hoạch tự chủ đa bước + Hội thoại 2 chiều thông minh (v0.6):
     * - Ghi nhớ ngữ cảnh hội thoại gần đây
     * - Tự trích xuất ký ức mới về sếp
     * - Chủ động đặt câu hỏi nối tiếp tinh tế đúng chất trợ lý AI trí tuệ!
     */
    suspend fun planAutonomousGoal(
        userText: String,
        skills: List<MascotSkill>,
        personalMemories: List<String>,
        savedNotes: List<String>,
        recentHistory: List<MemoryTurn> = emptyList()
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("NO_API_KEY"))
        }

        val skillsCatalog = skills.joinToString("\n") { s ->
            val paramsStr = s.parameterSchema.entries.joinToString(", ") { "${it.key}: ${it.value}" }
            "- id=\"${s.id}\": ${s.description} | params={$paramsStr}"
        }
        val memStr = if (personalMemories.isEmpty()) "(chưa có)" else personalMemories.joinToString("; ")
        val notesStr = if (savedNotes.isEmpty()) "(trống)" else savedNotes.take(8).joinToString("; ")

        val systemPrompt = """
            Bạn là Bộ Não Tự Chủ Cấp Cao của Trợ lý AI Lumi — một trợ lý mặc vest lịch lãm, sắc sảo, ấm áp và có khả năng GIAO TIẾP 2 CHIỀU chủ động.
            Nhiệm vụ: Phân tích yêu cầu của sếp và trả về DUY NHẤT một đối tượng JSON hợp lệ (KHÔNG bọc markdown ```json).
            Cấu trúc JSON bắt buộc:
            {
              "newMemory": "Nếu sếp vừa tiết lộ thông tin cá nhân quan trọng về bản thân/gia đình/sở thích (tên, con cái, công việc...), tóm tắt 1 câu ngắn để nhớ mãi; nếu không thì để chuỗi rỗng \"\"",
              "steps": [
                { "skillId": "mã skill chính xác từ danh sách", "params": { "key": "value" }, "note": "mô tả ngắn bước này" }
              ],
              "finalSummary": "Câu trả lời tự nhiên, sắc sảo bằng tiếng Việt (2-3 câu ngắn gọn để đọc thành tiếng mượt mà). QUAN TRỌNG: Hãy giao tiếp 2 chiều như một trợ lý trí tuệ thật sự — sau khi trả lời hoặc thực hiện xong, hãy KHÉO LÉO hỏi lại sếp 1 câu hỏi ngắn thông minh, sâu sắc hoặc gợi ý bước tiếp theo phù hợp ngữ cảnh để duy trì cuộc trò chuyện (trừ khi sếp nói muốn nghỉ/dừng)."
            }
            Quy tắc quan trọng:
            - Nếu sếp giao nhiệm vụ gồm NHIỀU bước, tạo đủ các bước theo đúng thứ tự trong mảng "steps" (tối đa 4 bước).
            - Chỉ dùng skillId có trong danh sách sau:
            $skillsCatalog

            Hồ sơ ký ức về sếp: $memStr
            Ghi chú hiện có: $notesStr
        """.trimIndent()

        val contents = JSONArray()
        for (turn in recentHistory.takeLast(6)) {
            contents.put(
                JSONObject()
                    .put("role", if (turn.isUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
            )
        }
        contents.put(
            JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", userText)))
        )

        val payload = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))

        callSimpleGenerate(apiKey, payload).mapCatching { raw ->
            val cleaned = raw
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            JSONObject(cleaned)
        }
    }

    /**
     * Trí Tuệ Chủ Động Bắt Chuyện (Proactive AI Conversation Starter):
     * Lumi tự phân tích thời điểm trong ngày, ký ức về sếp, ghi chú đang dang dở, cảm biến ánh sáng/pin
     * và cuộc trò chuyện gần nhất để CHỦ ĐỘNG mở lời hỏi thăm sếp một câu thông minh, tự nhiên, không lặp lại!
     */
    suspend fun generateProactiveQuestion(
        timeContext: String,
        personalMemories: List<String>,
        savedNotes: List<String>,
        recentHistory: List<MemoryTurn>,
        previousStarters: List<String>,
        ambientLux: Float,
        batteryTempC: Float
    ): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("NO_API_KEY"))
        }

        val memStr = if (personalMemories.isEmpty()) "(chưa rõ tên hay sở thích — có thể khéo léo hỏi thăm để tìm hiểu sếp)" else personalMemories.joinToString("; ")
        val notesStr = if (savedNotes.isEmpty()) "(không có)" else savedNotes.take(5).joinToString("; ")
        val recentStr = if (recentHistory.isEmpty()) "(chưa trò chuyện)" else recentHistory.takeLast(4).joinToString(" | ") { "${if (it.isUser) "Sếp" else "Lumi"}: ${it.text.take(80)}" }
        val avoidStr = if (previousStarters.isEmpty()) "(chưa có)" else previousStarters.takeLast(4).joinToString(" | ")

        val systemPrompt = """
            Bạn là Trợ lý AI Lumi thông minh, tinh tế, ấm áp đang ngồi tại bàn làm việc cùng sếp.
            Bây giờ sếp đang im lặng — BẠN hãy CHỦ ĐỘNG mở lời hỏi chuyện sếp trước (đúng chất trợ lý trí tuệ chủ động, không đợi sếp hỏi!).
            Yêu cầu:
            - Chỉ nói 1 đến 2 câu tiếng Việt cực kỳ tự nhiên, gần gũi, dí dỏm hoặc sâu sắc (dưới 38 từ để nghe giọng nói rất cuốn hút).
            - Luôn kết thúc bằng một CÂU HỎI MỞ thú vị mời sếp trò chuyện lại (về công việc, gia đình/con cái, ghi chú đang dang dở, mục tiêu tuần này, sức khỏe, hoặc 1 ý tưởng sáng tạo bất ngờ).
            - Không lặp lại các câu đã hỏi gần đây. Không dùng markdown hay dấu ngoặc kép.
        """.trimIndent()

        val contextPrompt = """
            Thời điểm hiện tại: $timeContext
            Hồ sơ ký ức về sếp: $memStr
            Ghi chú/công việc sếp đã lưu: $notesStr
            Ngữ cảnh cảm biến: ánh sáng ${ambientLux.toInt()} lux, nhiệt độ máy ${batteryTempC}°C
            Hội thoại gần nhất: $recentStr
            Các câu đã chủ động hỏi trước đó (tránh lặp): $avoidStr
            Hãy đặt 1 câu mở lời hỏi chuyện sếp thật thông minh ngay bây giờ!
        """.trimIndent()

        val payload = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", contextPrompt)))
                )
            )

        callSimpleGenerate(apiKey, payload)
    }

    private fun callSimpleGenerate(apiKey: String, payload: JSONObject): Result<String> {
        return executeRawWithFallback(apiKey, payload).mapCatching { body ->
            val root = JSONObject(body)
            val parts = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: error("Không có phản hồi từ Gemini")

            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val t = parts.getJSONObject(i).optString("text")
                if (t.isNotBlank()) sb.append(t)
            }
            sb.toString().trim().ifEmpty { error("Phản hồi rỗng") }
        }
    }

    /**
     * Gọi Gemini API kèm tự động chuyển sang model mới khả dụng (Gemini 3.5 / 3.8 / Flash Latest)
     * và tự quét danh sách model từ Google (/v1beta/models) nếu gặp lỗi 404.
     */
    private fun executeRawWithFallback(apiKey: String, payload: JSONObject): Result<String> {
        val tried = linkedSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(activeModel)
        fallbackModels.forEach { if (it != activeModel) queue.add(it) }

        var discovered = false
        var lastError = "Không kết nối được Gemini"

        while (queue.isNotEmpty()) {
            val candidate = queue.removeFirst()
            if (!tried.add(candidate)) continue

            val url = "https://generativelanguage.googleapis.com/v1beta/models/$candidate:generateContent?key=$apiKey"
            val request = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            try {
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        activeModel = candidate
                        return Result.success(body)
                    }
                    lastError = "Gemini HTTP ${response.code} ($candidate): ${body.take(180)}"
                    if (response.code == 404) {
                        // Nếu gặp 404, thử tự quét danh sách model thực tế tài khoản này được cấp quyền
                        if (!discovered) {
                            discovered = true
                            discoverAvailableFlashModels(apiKey).forEach { m ->
                                if (m !in tried) queue.addLast(m)
                            }
                        }
                    } else {
                        // Lỗi không phải 404 (ví dụ 401/403/429) -> dừng luôn để báo chính xác
                        return Result.failure(IllegalStateException(lastError))
                    }
                }
            } catch (e: Exception) {
                return Result.failure(IllegalStateException("Không kết nối được Gemini: ${e.message}"))
            }
        }

        return Result.failure(IllegalStateException(lastError))
    }

    private fun discoverAvailableFlashModels(apiKey: String): List<String> {
        val url = "https://generativelanguage.googleapis.com/v1beta/models?key=$apiKey"
        val req = Request.Builder().url(url).get().build()
        return runCatching {
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val raw = res.body?.string().orEmpty()
                val arr = JSONObject(raw).optJSONArray("models") ?: return emptyList()
                val found = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    val methods = m.optJSONArray("supportedGenerationMethods")
                    var supportsGen = false
                    if (methods != null) {
                        for (j in 0 until methods.length()) {
                            if (methods.optString(j) == "generateContent") {
                                supportsGen = true
                                break
                            }
                        }
                    }
                    val id = m.optString("name").removePrefix("models/")
                    if (supportsGen && id.contains("gemini") && id.contains("flash") && !id.contains("image") && !id.contains("tts") && !id.contains("audio")) {
                        found.add(id)
                    }
                }
                // Ưu tiên bản mới nhất (số phiên bản lớn nhất) lên đầu
                found.sortedDescending()
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        fun encodeSkillName(skillId: String): String = skillId.replace('.', '_')

        fun decodeSkillName(fnName: String, skills: List<MascotSkill>): String {
            return skills.firstOrNull { encodeSkillName(it.id) == fnName }?.id ?: fnName
        }
    }
}
