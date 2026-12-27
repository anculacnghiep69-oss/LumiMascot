package com.lumimascot.app.skills

import android.content.Context
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillRegistry
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Kỹ năng Kịch bản Tự động Đa bước (AI Agent Routines — 1 lệnh làm nhiều việc liên hoàn):
 * - "Chào buổi sáng": Báo ngày giờ + kiểm tra pin/GPS + đọc sổ tay ghi chú + kiểm tra thông báo mới
 * - "Chế độ làm việc" / "Vào việc": Tắt tiếng loa phương tiện + bật đồng hồ Pomodoro 25 phút
 * - "Chế độ đi ngủ": Tắt tiếng + tắt đèn pin + chúc ngủ ngon & chuyển Lumi sang trạng thái ngủ
 * - "An toàn gia đình": Kiểm tra trạng thái máy + gọi linh vật máy con kiểm tra định vị
 */
class RoutineSkill(
    private val registryProvider: () -> SkillRegistry
) : MascotSkill {

    override val id: String = "automation.routine"
    override val displayName: String = "Kịch bản 1 chạm"
    override val description: String = "Chạy chuỗi hành động tự động nhiều bước: 'morning' (Chào buổi sáng), 'deep_work' (Chế độ tập trung), 'sleep' (Đi ngủ), 'family_safety' (An toàn gia đình)."
    override val keywords: List<String> = listOf(
        "chào buổi sáng", "bản tin sáng", "chế độ làm việc", "vào việc",
        "chế độ đi ngủ", "chúc ngủ ngon", "an toàn gia đình", "kịch bản"
    )
    override val parameterSchema: Map<String, String> = mapOf(
        "routine" to "Tên kịch bản: 'morning', 'deep_work', 'sleep', hoặc 'family_safety'"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val registry = registryProvider()
        val lower = rawInput.lowercase()
        val chosen = params["routine"]?.lowercase()?.takeIf { it.isNotBlank() } ?: when {
            lower.contains("buổi sáng") || lower.contains("bản tin sáng") -> "morning"
            lower.contains("đi ngủ") || lower.contains("ngủ ngon") -> "sleep"
            lower.contains("an toàn") || lower.contains("gia đình") -> "family_safety"
            else -> "deep_work"
        }

        return when (chosen) {
            "morning" -> {
                val nowStr = SimpleDateFormat("HH:mm, EEEE dd/MM", Locale("vi", "VN")).format(Date())
                val status = registry.getById("device.status")?.execute(context, "")?.replyText.orEmpty()
                val notes = registry.getById("memory.note")?.execute(context, "xem ghi chú", mapOf("action" to "list"))?.replyText.orEmpty()
                SkillResult(
                    success = true,
                    replyText = "Chào buổi sáng sếp! Bây giờ là $nowStr. $status $notes Chúc sếp một ngày làm việc thật bùng nổ ☀️",
                    mood = MascotMood.HAPPY
                )
            }
            "sleep" -> {
                registry.getById("device.volume")?.execute(context, "tắt tiếng", mapOf("action" to "mute"))
                FlashlightSkill.setTorch(context, false)
                SkillResult(
                    success = true,
                    replyText = "Đã bật chế độ đi ngủ: em đã tắt tiếng loa và tắt đèn pin. Chúc sếp ngủ thật ngon nhé 🌙😴",
                    mood = MascotMood.SLEEPY
                )
            }
            "family_safety" -> {
                val myStatus = registry.getById("device.status")?.execute(context, "")?.replyText.orEmpty()
                val childCheck = registry.getById("family.mascot.ensure_child_location")?.execute(context, rawInput)?.replyText.orEmpty()
                SkillResult(
                    success = true,
                    replyText = "Báo cáo an toàn gia đình:\n• Máy sếp: $myStatus\n• Máy con: $childCheck",
                    mood = MascotMood.WORKING
                )
            }
            else -> {
                registry.getById("device.volume")?.execute(context, "tắt tiếng", mapOf("action" to "mute"))
                val pomo = registry.getById("productivity.pomodoro")?.execute(
                    context,
                    "Tập trung 25 phút",
                    mapOf("minutes" to "25", "task" to "Chế độ làm việc sâu")
                )?.replyText.orEmpty()
                SkillResult(
                    success = true,
                    replyText = "Đã kích hoạt Chế độ Làm việc Sâu: em đã tắt tiếng loa để tránh phân tâm. $pomo",
                    mood = MascotMood.WORKING
                )
            }
        }
    }
}
