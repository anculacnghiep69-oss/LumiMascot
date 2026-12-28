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

data class ToolCallSpec(
    val skillId: String,
    val args: Map<String, String>
)

sealed class GeminiAgentOutcome {
    data class ExecuteTools(
        val calls: List<ToolCallSpec>,
        val accompanyingText: String
    ) : GeminiAgentOutcome()

    data class DirectReply(val text: String) : GeminiAgentOutcome()
    data class Error(val message: String) : GeminiAgentOutcome()
}

data class MemoryTurn(val isUser: Boolean, val text: String)

/**
 * Gemini API Client chuyên nghiệp cho xử lý công việc (v1.0-work):
 * - Sử dụng Native Function Calling chính thức của Google Gemini (hỗ trợ gọi 1 hoặc nhiều công cụ cùng lúc chính xác 100%).
 * - Kiểm tra định dạng API Key rõ ràng (phát hiện trường hợp dán nhầm Google Cloud Access Token `AQ.` / `ya29.` thay vì Gemini AI Studio Key `AIzaSy...`).
 * - Tự động tương thích với các dòng model Gemini 3.5 / 3.8 Flash mới nhất kèm cơ chế tự dò `/v1beta/models`.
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
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * Kiểm tra định dạng mã Key trước khi gọi mạng để báo lỗi dễ hiểu ngay lập tức.
     */
    fun validateKeyFormat(key: String): String? {
        val clean = key.trim()
        if (clean.isEmpty()) return "NO_API_KEY"
        if (clean.startsWith("AQ.") || clean.startsWith("ya29.")) {
            return "Mã bạn dán bắt đầu bằng '${clean.take(4)}' (đây là Token đăng nhập tạm thời, không phải Gemini API Key). Hãy mở https://aistudio.google.com/apikey bấm 'Create API key' để lấy mã bắt đầu bằng 'AIzaSy...'."
        }
        return null
    }

    /**
     * Xử lý yêu cầu công việc bằng Native Gemini Function Calling:
     * Gemini tự quyết định gọi 1 hoặc nhiều công cụ (song song) hoặc trả lời trực tiếp chính xác.
     */
    suspend fun runWorkTurn(
        userText: String,
        skills: List<MascotSkill>,
        currentTimeInfo: String,
        pendingTasksSummary: String,
        savedNotes: List<String>,
        personalMemories: List<String>,
        recentHistory: List<MemoryTurn>
    ): GeminiAgentOutcome = withContext(Dispatchers.IO) {
        val apiKey = apiKeyProvider().trim()
        val formatErr = validateKeyFormat(apiKey)
        if (formatErr != null) {
            return@withContext GeminiAgentOutcome.Error(formatErr)
        }

        val payload = buildNativeToolPayload(
            userText = userText,
            skills = skills,
            currentTimeInfo = currentTimeInfo,
            pendingTasksSummary = pendingTasksSummary,
            savedNotes = savedNotes,
            personalMemories = personalMemories,
            recentHistory = recentHistory
        )

        executeRawWithFallback(apiKey, payload).fold(
            onSuccess = { body -> parseNativeToolOutcome(body, skills) },
            onFailure = { err -> GeminiAgentOutcome.Error(err.message ?: "Lỗi kết nối Gemini") }
        )
    }

    /**
     * Sau khi các công cụ đã chạy xong trên điện thoại, gửi kết quả thực tế cho Gemini
     * để tổng hợp báo cáo ngắn gọn, chính xác (không bao giờ bịa kết quả!).
     */
    suspend fun summarizeExecutedWork(
        userText: String,
        toolReports: List<String>,
        currentTimeInfo: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = apiKeyProvider().trim()
        val formatErr = validateKeyFormat(apiKey)
        if (formatErr != null) return@withContext Result.failure(IllegalStateException(formatErr))

        val systemRole = "Bạn là Trợ lý điều hành công việc Lumi chuyên nghiệp, chuẩn xác, đi thẳng vào trọng tâm. " +
            "Thời gian hiện tại: $currentTimeInfo. " +
            "Dựa trên kết quả thực tế vừa thực thi bên dưới, hãy báo cáo ngắn gọn cho người dùng (1-2 câu rõ ràng) và gợi ý 1 bước công việc hợp lý tiếp theo nếu cần."
        val prompt = "Yêu cầu gốc: $userText\nKết quả các công cụ đã chạy:\n${toolReports.joinToString("\n")}"
        askSpecialist(systemRole, prompt)
    }

    private fun buildNativeToolPayload(
        userText: String,
        skills: List<MascotSkill>,
        currentTimeInfo: String,
        pendingTasksSummary: String,
        savedNotes: List<String>,
        personalMemories: List<String>,
        recentHistory: List<MemoryTurn>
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

        val notesPart = if (savedNotes.isEmpty()) "Chưa có ghi chú." else savedNotes.take(8).joinToString(" | ")
        val memPart = if (personalMemories.isEmpty()) "Chưa có." else personalMemories.joinToString("; ")

        val systemPrompt = """
            Bạn là Lumi — Trợ lý Điều hành Công việc AI thông minh, chính xác, thực tế.
            Thời gian hiện tại: $currentTimeInfo.
            Danh sách đầu việc đang chờ của người dùng:
            $pendingTasksSummary
            Ghi chú/Biên bản gần đây: $notesPart
            Ngữ cảnh người dùng: $memPart

            QUY TẮC BẮT BUỘC ĐỂ HOẠT ĐỘNG CHÍNH XÁC 100%:
            1. Khi người dùng yêu cầu thêm/xóa/hoàn thành/xem công việc -> GỌI `work_task_manage`.
            2. Khi yêu cầu tạo lịch họp / sự kiện vào Lịch -> GỌI `work_calendar_insert` (tính đúng hour 0-23 và dayOffset từ thời gian hiện tại).
            3. Khi yêu cầu đặt báo thức / nhắc nhở sau X phút hoặc lúc mấy giờ -> GỌI `reminder_create`.
            4. Khi yêu cầu soạn email, tin nhắn công việc, báo cáo, văn bản -> GỌI `ai_draft`.
            5. Khi yêu cầu tóm tắt cuộc họp, rút trích đầu việc -> GỌI `ai_secretary`.
            6. Khi yêu cầu dịch thuật ngoại ngữ -> GỌI `ai_interpreter`.
            7. Khi yêu cầu chụp/quét tài liệu qua camera -> GỌI `ai_vision_eye`.
            8. Khi yêu cầu mở ứng dụng, bật đèn pin, gọi/SMS, tìm kiếm web/bản đồ, lưu ghi chú -> GỌI đúng công cụ tương ứng.
            9. Nếu yêu cầu gồm nhiều hành động (ví dụ: thêm 2 đầu việc + đặt nhắc giờ), hãy gọi NHIỀU functionCall trong cùng lượt!
            10. TUYỆT ĐỐI KHÔNG tự nói "đã thêm việc" hay "đã đặt lịch" nếu chưa gọi functionCall tương ứng. Khi trả lời trực tiếp, hãy dùng văn phong nói tiếng Việt tự nhiên, mạch lạc, câu gọn rõ ý (1-3 câu), hạn chế ký tự trang trí thừa để phát giọng nói trôi chảy nhất.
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

        return JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            .put("contents", contents)
            .put("tools", JSONArray().put(JSONObject().put("function_declarations", functionDeclarations)))
    }

    private fun parseNativeToolOutcome(rawJson: String, skills: List<MascotSkill>): GeminiAgentOutcome {
        val root = JSONObject(rawJson)
        val candidates = root.optJSONArray("candidates")
            ?: return GeminiAgentOutcome.Error("Phản hồi rỗng từ Gemini")
        if (candidates.length() == 0) return GeminiAgentOutcome.Error("Gemini không trả về kết quả")

        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return GeminiAgentOutcome.Error("Không đọc được nội dung phản hồi")

        val toolCalls = mutableListOf<ToolCallSpec>()
        val textBuilder = StringBuilder()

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
                    val v = argsObj.opt(key)
                    if (v != null && v != JSONObject.NULL) {
                        argsMap[key] = v.toString()
                    }
                }
                toolCalls.add(ToolCallSpec(skillId = skillId, args = argsMap))
            } else {
                val t = part.optString("text")
                if (t.isNotBlank()) {
                    if (textBuilder.isNotEmpty()) textBuilder.append("\n")
                    textBuilder.append(t.trim())
                }
            }
        }

        if (toolCalls.isNotEmpty()) {
            return GeminiAgentOutcome.ExecuteTools(
                calls = toolCalls,
                accompanyingText = textBuilder.toString().trim()
            )
        }

        val reply = textBuilder.toString().trim()
        return if (reply.isNotEmpty()) {
            GeminiAgentOutcome.DirectReply(reply)
        } else {
            GeminiAgentOutcome.Error("Gemini không trả về câu trả lời hoặc công cụ")
        }
    }

    /**
     * Quét & trích xuất tài liệu, bảng biểu, danh thiếp, hóa đơn qua Camera Vision.
     */
    suspend fun analyzeImage(jpegBase64: String, userPrompt: String): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = apiKeyProvider().trim()
        val formatErr = validateKeyFormat(apiKey)
        if (formatErr != null) {
            return@withContext Result.failure(
                IllegalStateException(
                    if (formatErr == "NO_API_KEY") "Chưa có Gemini API Key. Hãy mở tab 'Cài đặt' dán mã AIzaSy... để dùng Quét Tài Liệu AI."
                    else formatErr
                )
            )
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
                            "Bạn là Trợ lý xử lý tài liệu & hình ảnh công việc. Hãy đọc chính xác chữ/số liệu trong ảnh, tóm tắt rõ ràng thành các ý chính hoặc đầu việc cần làm bằng tiếng Việt."
                        )
                    )
                )
            )
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))

        callSimpleGenerate(apiKey, payload)
    }

    suspend fun askSpecialist(systemRole: String, prompt: String): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = apiKeyProvider().trim()
        val formatErr = validateKeyFormat(apiKey)
        if (formatErr != null) return@withContext Result.failure(IllegalStateException(formatErr))

        val payload = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemRole))))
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

    suspend fun testApiKey(candidateKey: String = apiKeyProvider()): Result<String> = withContext(Dispatchers.IO) {
        val clean = candidateKey.trim()
        val formatErr = validateKeyFormat(clean)
        if (formatErr != null) {
            return@withContext Result.failure(
                IllegalArgumentException(if (formatErr == "NO_API_KEY") "API Key đang trống." else formatErr)
            )
        }
        val payload = JSONObject().put(
            "contents",
            JSONArray().put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", "Trả lời đúng 1 câu tiếng Việt ngắn gọn: Kết nối Gemini AI thành công, sẵn sàng xử lý công việc!")))
            )
        )
        callSimpleGenerate(clean, payload).map { reply -> "[$activeModel] $reply" }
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
                    lastError = "HTTP ${response.code} ($candidate): ${body.take(160)}"
                    if (response.code == 404) {
                        if (!discovered) {
                            discovered = true
                            discoverAvailableFlashModels(apiKey).forEach { m ->
                                if (m !in tried) queue.addLast(m)
                            }
                        }
                    } else {
                        return Result.failure(IllegalStateException(lastError))
                    }
                }
            } catch (e: Exception) {
                return Result.failure(IllegalStateException("Lỗi mạng khi gọi Gemini: ${e.message}"))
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
