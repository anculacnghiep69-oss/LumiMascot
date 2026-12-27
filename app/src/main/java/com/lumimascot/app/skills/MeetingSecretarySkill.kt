package com.lumimascot.app.skills

import android.content.Context
import com.lumimascot.app.brain.GeminiClient
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.data.LumiPreferences
import com.lumimascot.app.model.MascotMood
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Thư Ký Họp & Tóm Tắt Hành Động Tức Thì (AI Executive Meeting Secretary):
 * Nhận biên bản nói/gõ cuộc họp hoặc ý tưởng dài -> tự động rút gọn thành
 * 3 Ý chính + Danh sách Đầu việc cần làm (Action Items) và tự lưu vào Sổ tay!
 */
class MeetingSecretarySkill(
    private val geminiClient: GeminiClient,
    private val prefs: LumiPreferences
) : MascotSkill {

    override val id: String = "ai.secretary"
    override val displayName: String = "Thư ký Họp AI"
    override val description: String = "Tóm tắt nội dung cuộc họp, cuộc trao đổi hoặc bài giảng thành ý chính và danh sách đầu việc cần làm, tự động lưu sổ tay."
    override val keywords: List<String> = listOf("tóm tắt cuộc họp", "biên bản họp", "thư ký họp", "chốt đầu việc", "tóm tắt nội dung")
    override val parameterSchema: Map<String, String> = mapOf(
        "transcript" to "Nội dung cuộc họp, bài nói hoặc ghi chú thô cần tóm tắt"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val transcript = params["transcript"]?.takeIf { it.isNotBlank() }
            ?: rawInput.replace(
                Regex("""^(tóm tắt cuộc họp|biên bản họp|thư ký họp|chốt đầu việc|tóm tắt nội dung)\s*:?\s*""", RegexOption.IGNORE_CASE),
                ""
            ).trim()

        if (transcript.length < 8) {
            return SkillResult(
                false,
                "Sếp hãy đọc hoặc dán nội dung cuộc họp cần tóm tắt, hoặc bấm nút '🎙️ Thư ký Họp' để em nghe và chốt biên bản giúp sếp nhé!",
                MascotMood.IDLE
            )
        }

        val stamp = SimpleDateFormat("dd/MM HH:mm", Locale("vi", "VN")).format(Date())
        val aiSummary = geminiClient.askSpecialist(
            systemRole = "Bạn là Thư ký Giám đốc xuất sắc. Hãy tóm tắt nội dung sau thành đúng 2 mục cực gọn bằng tiếng Việt:\n" +
                "📌 Ý chính (tối đa 3 gạch đầu dòng)\n" +
                "✅ Đầu việc cần làm (Action Items rõ người/việc/hạn nếu có).",
            prompt = transcript
        )

        return aiSummary.fold(
            onSuccess = { minutes ->
                prefs.addNote("[Biên bản $stamp] ${minutes.replace('\n', ' ').take(180)}")
                SkillResult(
                    success = true,
                    replyText = "📋 BIÊN BẢN THƯ KÝ LUMI ($stamp):\n$minutes\n\n💾 Em đã tự động lưu biên bản này vào Sổ tay cho sếp rồi!",
                    mood = MascotMood.HAPPY
                )
            },
            onFailure = { err ->
                prefs.addNote("[Ghi chép họp $stamp] ${transcript.take(180)}")
                val msg = if (err.message == "NO_API_KEY") {
                    "💾 Em đã lưu nguyên văn ghi chép họp ($stamp) vào Sổ tay! Sếp lưu thêm Gemini API Key để em tự rút gọn ý chính & chốt đầu việc thông minh nhé."
                } else {
                    "💾 Đã lưu ghi chép họp vào Sổ tay (chưa gọi được Gemini để tóm tắt: ${err.message})."
                }
                SkillResult(true, msg, MascotMood.HAPPY)
            }
        )
    }
}
