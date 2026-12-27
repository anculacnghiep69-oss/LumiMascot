package com.lumimascot.app.skills

import android.content.Context
import com.lumimascot.app.brain.GeminiClient
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood
import java.util.Locale

/**
 * Phiên Dịch Cabin 2 Chiều Thời Gian Thực (Việt ⇄ Anh / Nhật / Hàn / Trung):
 * Dịch tự nhiên bằng Gemini AI và PHÁT ÂM TRỰC TIẾP bằng giọng bản xứ qua TTS!
 */
class LiveInterpreterSkill(
    private val geminiClient: GeminiClient,
    private val onSpeakInLocale: (text: String, locale: Locale) -> Unit
) : MascotSkill {

    override val id: String = "ai.interpreter"
    override val displayName: String = "Phiên dịch Cabin 2 chiều"
    override val description: String = "Dịch trực tiếp câu nói giữa Tiếng Việt và Tiếng Anh / Nhật / Hàn / Trung kèm đọc phát âm chuẩn bản xứ."
    override val keywords: List<String> = listOf(
        "dịch sang tiếng anh", "dịch tiếng anh", "dịch sang tiếng nhật", "dịch sang tiếng hàn",
        "dịch sang tiếng trung", "phiên dịch", "nói bằng tiếng anh", "translate"
    )
    override val parameterSchema: Map<String, String> = mapOf(
        "text" to "Câu hoặc đoạn văn cần dịch",
        "targetLang" to "Ngôn ngữ đích: 'en' (Anh), 'ja' (Nhật), 'ko' (Hàn), 'zh' (Trung), hoặc 'vi' (Việt)"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val lower = rawInput.lowercase()
        val langCode = params["targetLang"]?.lowercase()?.takeIf { it.isNotBlank() } ?: when {
            lower.contains("nhật") || lower.contains("japanese") -> "ja"
            lower.contains("hàn") || lower.contains("korean") -> "ko"
            lower.contains("trung") || lower.contains("chinese") -> "zh"
            lower.contains("tiếng việt") -> "vi"
            else -> "en"
        }

        val (langName, locale) = when (langCode) {
            "ja" -> "Tiếng Nhật" to Locale.JAPAN
            "ko" -> "Tiếng Hàn" to Locale.KOREA
            "zh" -> "Tiếng Trung" to Locale.CHINA
            "vi" -> "Tiếng Việt" to Locale("vi", "VN")
            else -> "Tiếng Anh" to Locale.US
        }

        val sourceText = params["text"]?.takeIf { it.isNotBlank() }
            ?: rawInput.replace(
                Regex("""^(phiên dịch|dịch sang tiếng anh|dịch tiếng anh|dịch sang tiếng nhật|dịch sang tiếng hàn|dịch sang tiếng trung|nói bằng tiếng anh|translate)\s*:?\s*""", RegexOption.IGNORE_CASE),
                ""
            ).trim()

        if (sourceText.isBlank()) {
            return SkillResult(
                false,
                "Sếp hãy nói câu muốn phiên dịch nhé, ví dụ: \"Dịch sang tiếng Anh: Hẹn gặp bạn lúc 9 giờ sáng mai tại quán cà phê\".",
                MascotMood.IDLE
            )
        }

        val res = geminiClient.askSpecialist(
            systemRole = "Bạn là phiên dịch viên cabin chuyên nghiệp. Chỉ trả về DUY NHẤT bản dịch tự nhiên, chuẩn xác sang $langName (không giải thích thêm, không thêm ngoặc kép).",
            prompt = sourceText
        )

        return res.fold(
            onSuccess = { translated ->
                onSpeakInLocale(translated, locale)
                SkillResult(
                    success = true,
                    replyText = "🌐 Phiên dịch ($langName):\n$translated",
                    mood = MascotMood.HAPPY,
                    metadata = mapOf("spokenExternally" to "true", "translated" to translated)
                )
            },
            onFailure = { err ->
                val hint = if (err.message == "NO_API_KEY") {
                    "Sếp vào tab 'Gia đình & AI' lưu Gemini API Key để kích hoạt Phiên dịch Cabin 2 chiều siêu chuẩn nhé!"
                } else {
                    "Chưa dịch được lúc này: ${err.message}"
                }
                SkillResult(false, hint, MascotMood.ALERT)
            }
        )
    }
}
