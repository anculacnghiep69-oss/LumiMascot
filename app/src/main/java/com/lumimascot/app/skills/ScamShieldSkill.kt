package com.lumimascot.app.skills

import android.content.Context
import com.lumimascot.app.brain.GeminiClient
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.system.ScamShieldEngine

/**
 * Kỹ năng kiểm định tin nhắn / đường link lừa đảo chuyên sâu (Heuristic + Gemini AI Forensic).
 */
class ScamShieldSkill(
    private val geminiClient: GeminiClient
) : MascotSkill {

    override val id: String = "security.scam.check"
    override val displayName: String = "Khiên Chống Lừa Đảo"
    override val description: String = "Phân tích tin nhắn, cuộc gọi hoặc đường link nghi ngờ lừa đảo để cảnh báo rủi ro."
    override val keywords: List<String> = listOf("lừa đảo", "scam", "kiểm tra tin nhắn", "khiên bảo vệ", "có an toàn không", "link lạ")
    override val parameterSchema: Map<String, String> = mapOf(
        "content" to "Nội dung tin nhắn, kịch bản hoặc đường link cần kiểm tra lừa đảo"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val sample = params["content"]?.takeIf { it.isNotBlank() } ?: rawInput
        val local = ScamShieldEngine.analyze(sample)

        // Nếu có Gemini API Key -> phân tích pháp y ngôn ngữ sâu hơn
        val aiCheck = geminiClient.askSpecialist(
            systemRole = "Bạn là chuyên gia an ninh mạng chống lừa đảo tại Việt Nam. Hãy phân tích cực kỳ ngắn gọn (tối đa 3 câu): Mức độ rủi ro (Thấp/Trung bình/CAO), dấu hiệu lừa đảo chính và lời khuyên hành động ngay.",
            prompt = "Kiểm tra nội dung nghi ngờ lừa đảo sau:\n$sample"
        )

        if (aiCheck.isSuccess) {
            val aiText = aiCheck.getOrThrow()
            val dangerous = local.isDangerous || aiText.contains("CAO", ignoreCase = true) || aiText.contains("lừa đảo", ignoreCase = true)
            return SkillResult(
                success = true,
                replyText = "🛡️ Kết quả Khiên Lumi (điểm nghi vấn cục bộ: ${local.score}/100):\n$aiText",
                mood = if (dangerous) MascotMood.ALERT else MascotMood.HAPPY
            )
        }

        return if (local.isDangerous) {
            SkillResult(
                success = true,
                replyText = "🚨 CẢNH BÁO RỦI RO CAO (${local.score}/100)! Phát hiện dấu hiệu: ${local.reasons.joinToString(", ")}. TUYỆT ĐỐI không bấm link, không đọc mã OTP và không chuyển tiền nhé sếp!",
                mood = MascotMood.ALERT
            )
        } else if (local.score > 0) {
            SkillResult(
                success = true,
                replyText = "⚠️ Cảnh báo nhẹ (${local.score}/100): ${local.reasons.joinToString(", ")}. Sếp nên xác minh trực tiếp qua số hotline chính thức trước khi làm theo!",
                mood = MascotMood.ALERT
            )
        } else {
            SkillResult(
                success = true,
                replyText = "🛡️ Chưa thấy dấu hiệu lừa đảo điển hình trong nội dung này (0/100). Khiên Lumi vẫn đang trực 24/7 trên mọi thông báo đến!",
                mood = MascotMood.HAPPY
            )
        }
    }
}
