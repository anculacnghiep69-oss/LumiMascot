package com.lumimascot.app.skills

import android.content.Context
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood

/**
 * Kỹ năng Mắt Thần AI (Multimodal Vision):
 * Kích hoạt camera để Lumi nhìn bài tập, tài liệu tiếng Anh, hóa đơn, nhãn thuốc hoặc vật thể ngoài đời thực
 * và giải thích bằng giọng nói tiếng Việt qua Gemini 2.5 Flash Vision.
 */
class VisionEyeSkill(
    private val onLaunchVisionCamera: (prompt: String) -> Unit
) : MascotSkill {

    override val id: String = "ai.vision.eye"
    override val displayName: String = "Mắt Thần AI (Camera)"
    override val description: String = "Mở camera để Lumi nhìn, đọc hóa đơn, dịch văn bản hoặc giải bài tập ngoài đời thực."
    override val keywords: List<String> = listOf("mắt thần", "nhìn cái này", "chụp ảnh hỏi", "giải bài", "dịch ảnh", "soi camera", "quét hóa đơn")
    override val parameterSchema: Map<String, String> = mapOf(
        "question" to "Câu hỏi hoặc yêu cầu phân tích bức ảnh sắp chụp"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val question = params["question"]?.takeIf { it.isNotBlank() }
            ?: rawInput.ifBlank { "Hãy mô tả chi tiết thứ trong ảnh và giải thích hữu ích nhất cho tôi bằng tiếng Việt." }

        onLaunchVisionCamera(question)
        return SkillResult(
            success = true,
            replyText = "Đang mở Mắt Thần AI! Sếp giơ camera chụp thứ muốn hỏi để em phân tích ngay nhé 👁️✨",
            mood = MascotMood.WORKING
        )
    }
}
