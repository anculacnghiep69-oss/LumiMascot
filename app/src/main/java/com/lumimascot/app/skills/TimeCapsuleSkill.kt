package com.lumimascot.app.skills

import android.content.Context
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.data.LumiPreferences
import com.lumimascot.app.model.MascotMood
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Hộp Thời Gian Ký Ức (Life Time Capsule):
 * Lưu giữ những thông điệp gửi cho tương lai hoặc gửi cho con cái kèm dấu thời gian,
 * giúp Lumi trở thành người giữ ký ức gắn bó nhiều năm với gia đình.
 */
class TimeCapsuleSkill(
    private val prefs: LumiPreferences
) : MascotSkill {

    override val id: String = "memory.timecapsule"
    override val displayName: String = "Hộp Thời Gian"
    override val description: String = "Tạo hoặc mở Hộp Thời Gian lưu giữ thông điệp ký ức gửi tương lai cho bản thân và gia đình."
    override val keywords: List<String> = listOf("hộp thời gian", "gửi tương lai", "ký ức", "nhật ký cuộc đời", "time capsule")
    override val parameterSchema: Map<String, String> = mapOf(
        "action" to "'save' để cất ký ức mới hoặc 'open' để mở xem các hộp thời gian đã lưu",
        "message" to "Thông điệp gửi tương lai cần lưu vào hộp thời gian"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val lower = rawInput.lowercase()
        val action = params["action"]?.lowercase()?.takeIf { it.isNotBlank() }
            ?: if (lower.contains("mở") || lower.contains("xem") || lower.contains("đọc")) "open" else "save"

        if (action == "open") {
            val capsules = prefs.getTimeCapsules()
            if (capsules.isEmpty()) {
                return SkillResult(
                    true,
                    "Hộp Thời Gian của gia đình đang chờ ký ức đầu tiên! Sếp thử nói: \"Hộp thời gian: Hôm nay con biết đi xe đạp\" nhé ⏳💙",
                    MascotMood.IDLE
                )
            }
            val formatted = capsules.take(5).mapIndexed { idx, c -> "${idx + 1}. $c" }.joinToString("\n")
            return SkillResult(
                true,
                "⏳ Đã mở Hộp Thời Gian (${capsules.size} ký ức quý giá):\n$formatted",
                MascotMood.HAPPY
            )
        }

        val message = params["message"]?.takeIf { it.isNotBlank() }
            ?: rawInput.replace(
                Regex("""^(tạo hộp thời gian|hộp thời gian|gửi tương lai|lưu ký ức|ký ức)\s*:?\s*""", RegexOption.IGNORE_CASE),
                ""
            ).trim()

        if (message.isBlank()) {
            return SkillResult(
                false,
                "Sếp muốn niêm phong lời nhắn gì vào Hộp Thời Gian nào?",
                MascotMood.IDLE
            )
        }

        val stamp = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("vi", "VN")).format(Date())
        prefs.addTimeCapsule("[$stamp] $message")
        return SkillResult(
            true,
            "⏳ Đã niêm phong ký ức vào Hộp Thời Gian ($stamp): \"$message\". Sau này khi nào muốn nghe lại sếp cứ bảo \"Mở hộp thời gian\" nhé 💙",
            MascotMood.HAPPY
        )
    }
}
