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
    private val model: String = "gemini-2.5-flash"
) {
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
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext GeminiDecision.Error("Gemini HTTP ${response.code}: ${body.take(180)}")
                }
                parseGeminiResponse(body, skills)
            }
        } catch (e: Exception) {
            GeminiDecision.Error("Không kết nối được Gemini: ${e.message}")
        }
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

    companion object {
        fun encodeSkillName(skillId: String): String = skillId.replace('.', '_')

        fun decodeSkillName(fnName: String, skills: List<MascotSkill>): String {
            return skills.firstOrNull { encodeSkillName(it.id) == fnName }?.id ?: fnName
        }
    }
}
