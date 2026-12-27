package com.lumimascot.app.skills

import android.content.Context
import com.lumimascot.app.brain.GeminiClient
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood

/**
 * Hội Đồng 3 Chuyên Gia AI (Council of Minds):
 * Một quyết định khó sẽ được Lumi phân thân thành 3 chuyên gia tranh luận đa chiều:
 * 1. 👔 Chiến lược gia (Logic, hiệu quả, kế hoạch hành động)
 * 2. 🧠 Chuyên gia Tâm lý & Gia đình (Cảm xúc, con người, sự bền vững)
 * 3. ⚡ Kẻ Phản biện (Chỉ ra rủi ro mù mà sếp chưa nghĩ tới!)
 */
class CouncilOfMindsSkill(
    private val geminiClient: GeminiClient
) : MascotSkill {

    override val id: String = "ai.council"
    override val displayName: String = "Hội đồng 3 Chuyên gia AI"
    override val description: String = "Triệu tập Hội đồng 3 chuyên gia AI (Chiến lược gia, Tâm lý gia, Kẻ phản biện) phân tích đa chiều một quyết định khó."
    override val keywords: List<String> = listOf("họp hội đồng", "hội đồng", "phân tích đa chiều", "tư vấn quyết định", "có nên")
    override val parameterSchema: Map<String, String> = mapOf(
        "topic" to "Vấn đề hoặc quyết định cần Hội đồng 3 Chuyên gia tranh luận"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val topic = params["topic"]?.takeIf { it.isNotBlank() }
            ?: rawInput.replace(Regex("""^(họp hội đồng về|họp hội đồng|hội đồng|phân tích đa chiều)\s*""", RegexOption.IGNORE_CASE), "")
                .trim().ifBlank { "cân bằng giữa công việc và thời gian dành cho gia đình" }

        val aiResp = geminiClient.askSpecialist(
            systemRole = "Bạn là Hội đồng Cố vấn AI cao cấp của Lumi. Với mọi chủ đề, hãy trả lời đúng 4 dòng siêu súc tích bằng tiếng Việt:\n" +
                "👔 Chiến lược gia: (1 câu về lợi ích & kế hoạch)\n" +
                "🧠 Tâm lý & Gia đình: (1 câu về tác động cảm xúc/gia đình)\n" +
                "⚡ Kẻ Phản biện: (1 câu chỉ ra rủi ro ẩn giấu ít ai thấy)\n" +
                "🎩 Chốt của Lumi: (1 câu hành động thực tế nhất ngay hôm nay).",
            prompt = "Chủ đề cần họp hội đồng: $topic"
        )

        if (aiResp.isSuccess) {
            return SkillResult(
                success = true,
                replyText = "🏛️ HỘI ĐỒNG 3 CHUYÊN GIA AI — Chủ đề: \"$topic\"\n\n${aiResp.getOrThrow()}",
                mood = MascotMood.WORKING
            )
        }

        // Dự phòng khung tư duy Hội đồng ngay cả khi chưa nhập API Key
        return SkillResult(
            success = true,
            replyText = "🏛️ HỘI ĐỒNG 3 CHUYÊN GIA AI — \"$topic\":\n" +
                "👔 Chiến lược gia: Chia nhỏ thành 1 bước thử nghiệm tốn ít chi phí nhất trong 7 ngày.\n" +
                "🧠 Tâm lý & Gia đình: Kiểm tra xem quyết định này có giữ được năng lượng và thời gian cho người thân không.\n" +
                "⚡ Kẻ Phản biện: Nếu kịch bản xấu nhất xảy ra, ta có đường lùi an toàn chưa?\n" +
                "🎩 Chốt của Lumi: Gắn thêm Gemini API Key trong tab 'Gia đình & AI' để 3 chuyên gia tranh luận sâu đúng bài toán thực tế của sếp nhé!",
            mood = MascotMood.WORKING
        )
    }
}
