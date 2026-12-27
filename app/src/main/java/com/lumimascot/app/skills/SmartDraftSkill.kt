package com.lumimascot.app.skills

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.lumimascot.app.brain.GeminiClient
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.data.LumiPreferences
import com.lumimascot.app.model.MascotMood

/**
 * Thư Ký Soạn Thảo Thông Minh + Tự Copy Clipboard (Smart Draft & Paste-Ready):
 * Soạn tin nhắn Zalo, Email công việc, đơn xin nghỉ học cho con, lời chúc đối tác...
 * dựa trên Hồ sơ Ký ức cá nhân của sếp rồi TỰ ĐỘNG COPY vào Clipboard để dán thẳng!
 */
class SmartDraftSkill(
    private val geminiClient: GeminiClient,
    private val prefs: LumiPreferences
) : MascotSkill {

    override val id: String = "ai.draft"
    override val displayName: String = "Soạn Thảo & Copy Ngay"
    override val description: String = "Soạn tin nhắn Zalo, email, lời chúc, thư xin phép chuyên nghiệp theo yêu cầu và tự động sao chép vào bộ nhớ tạm (Clipboard)."
    override val keywords: List<String> = listOf("viết giúp", "soạn tin", "soạn email", "viết email", "viết lời chúc", "soạn thư", "từ chối khéo")
    override val parameterSchema: Map<String, String> = mapOf(
        "request" to "Yêu cầu soạn thảo chi tiết (người nhận, mục đích, giọng điệu)"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val requestText = params["request"]?.takeIf { it.isNotBlank() } ?: rawInput
        val profile = prefs.getPersonalMemories().joinToString("; ").ifBlank { "Người dùng Việt Nam" }

        val draft = geminiClient.askSpecialist(
            systemRole = "Bạn là trợ lý truyền thông & thư ký cá nhân siêu tinh tế. " +
                "Thông tin về sếp của bạn: $profile. " +
                "Hãy viết ĐÚNG nội dung tin nhắn/email hoàn chỉnh, tự nhiên, lịch sự bằng tiếng Việt để người dùng có thể copy dán gửi ngay (không thêm lời bình luận thừa).",
            prompt = requestText
        )

        return draft.fold(
            onSuccess = { text ->
                copyToClipboard(context, text)
                SkillResult(
                    success = true,
                    replyText = "✍️ Em đã soạn xong và TỰ ĐỘNG COPY sẵn vào Clipboard (sếp chỉ cần mở Zalo/Gmail bấm Dán):\n\n$text",
                    mood = MascotMood.HAPPY,
                    metadata = mapOf("copied" to "true")
                )
            },
            onFailure = { err ->
                val hint = if (err.message == "NO_API_KEY") {
                    "Sếp lưu Gemini API Key trong tab 'Gia đình & AI' để em soạn thảo tin nhắn/email cực khéo và tự copy vào Clipboard cho sếp nhé!"
                } else {
                    "Chưa soạn thảo được lúc này: ${err.message}"
                }
                SkillResult(false, hint, MascotMood.ALERT)
            }
        )
    }

    private fun copyToClipboard(context: Context, text: String) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Lumi Smart Draft", text))
        }
    }
}
