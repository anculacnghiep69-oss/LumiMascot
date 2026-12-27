package com.lumimascot.app.brain

import android.content.Context
import com.lumimascot.app.model.CommandStatus
import com.lumimascot.app.model.MascotCommand
import com.lumimascot.app.model.MascotCommandAck
import com.lumimascot.app.model.MascotMood
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Bộ não trung tâm của linh vật Lumi:
 * - Hỗ trợ Gemini Function Calling kèm trí nhớ hội thoại + ghi chú cá nhân
 * - Có bộ xử lý giao tiếp & câu lệnh tiếng Việt thông minh chạy ngay cả khi offline
 */
class MascotBrain(
    val registry: SkillRegistry,
    private val geminiClient: GeminiClient? = null,
    private val notesProvider: () -> List<String> = { emptyList() }
) {
    private val recentHistory = mutableListOf<MemoryTurn>()

    suspend fun handleUserInput(context: Context, userText: String): SkillResult {
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) {
            return SkillResult(
                success = true,
                replyText = "Chào bạn! Mình là Lumi. Bạn thử bấm micro nói \"Bật đèn pin\", \"Tập trung 25 phút\" hoặc \"Mở YouTube\" xem nhé!",
                mood = MascotMood.HAPPY
            )
        }

        // 1. Ưu tiên gọi Gemini Function Calling nếu có GeminiClient
        if (geminiClient != null) {
            when (
                val decision = geminiClient.decide(
                    userText = trimmed,
                    skills = registry.listAll(),
                    recentHistory = recentHistory,
                    savedNotes = notesProvider()
                )
            ) {
                is GeminiDecision.CallSkill -> {
                    val skill = registry.getById(decision.skillId)
                    if (skill != null) {
                        val result = skill.execute(context, trimmed, decision.args)
                        recordTurn(trimmed, result.replyText)
                        return result
                    }
                }
                is GeminiDecision.DirectReply -> {
                    recordTurn(trimmed, decision.text)
                    return SkillResult(
                        success = true,
                        replyText = decision.text,
                        mood = MascotMood.HAPPY,
                        metadata = mapOf("source" to "gemini")
                    )
                }
                is GeminiDecision.Error -> {
                    if (decision.message != "NO_API_KEY") {
                        val fallback = executeOffline(context, trimmed)
                        if (fallback != null) {
                            recordTurn(trimmed, fallback.replyText)
                            return fallback
                        }
                        return SkillResult(
                            success = false,
                            replyText = "Tạm thời mình chưa gọi được Gemini (${decision.message}). Bạn vẫn dùng được toàn bộ kỹ năng ngoại tuyến như đèn pin, mở ứng dụng, hẹn giờ, ghi chú nhé!",
                            mood = MascotMood.ALERT
                        )
                    }
                }
            }
        }

        // 2. Chế độ xử lý ngoại tuyến thông minh
        val offlineResult = executeOffline(context, trimmed)
        if (offlineResult != null) {
            recordTurn(trimmed, offlineResult.replyText)
            return offlineResult
        }

        val reply = "Mình nghe bạn nói: \"$trimmed\". Bạn có thể nhờ mình bật đèn pin, mở YouTube, chỉnh âm lượng, đặt lịch nhắc, tập trung 25 phút, ghi chú, hoặc nhập Gemini API Key để trò chuyện sâu về mọi chủ đề nhé!"
        recordTurn(trimmed, reply)
        return SkillResult(
            success = true,
            replyText = reply,
            mood = MascotMood.IDLE
        )
    }

    private suspend fun executeOffline(context: Context, input: String): SkillResult? {
        // Ưu tiên khớp kỹ năng hành động thực tế
        val matchedSkill = registry.matchByText(input)
        if (matchedSkill != null) {
            return matchedSkill.execute(context, input)
        }

        // Giao tiếp thân thiện cơ bản không cần API Key
        val lower = input.lowercase()
        val viLocale = Locale("vi", "VN")
        return when {
            lower.contains("mấy giờ") || lower.contains("giờ rồi") -> {
                val timeStr = SimpleDateFormat("HH:mm", viLocale).format(Date())
                SkillResult(true, "Bây giờ là $timeStr rồi nhé!", MascotMood.HAPPY)
            }
            lower.contains("hôm nay") && (lower.contains("ngày") || lower.contains("thứ")) -> {
                val dateStr = SimpleDateFormat("EEEE, 'ngày' dd/MM/yyyy", viLocale).format(Date())
                SkillResult(true, "Hôm nay là $dateStr.", MascotMood.HAPPY)
            }
            lower.contains("xin chào") || lower == "chào" || lower.contains("hello") || lower.contains("chào lumi") -> {
                SkillResult(true, "Chào bạn! Mình là Lumi, trợ lý linh vật của bạn. Hôm nay mình giúp gì được cho bạn nào?", MascotMood.HAPPY)
            }
            lower.contains("bạn là ai") || lower.contains("tên gì") || lower.contains("làm được gì") -> {
                SkillResult(
                    true,
                    "Mình là Lumi! Mình có thể nói chuyện bằng giọng nói, bật đèn pin, mở ứng dụng, chỉnh âm lượng, đếm ngược tập trung Pomodoro, ghi chú, nhắc việc, tìm đường và kết nối với linh vật trên máy con của bạn!",
                    MascotMood.HAPPY
                )
            }
            lower.contains("cảm ơn") || lower.contains("tuyệt quá") || lower.contains("giỏi quá") -> {
                SkillResult(true, "Hehe, không có gì đâu! Được giúp bạn là niềm vui của Lumi mà 💙", MascotMood.HAPPY)
            }
            lower.contains("kể chuyện") || lower.contains("buồn quá") || lower.contains("chán quá") -> {
                SkillResult(
                    true,
                    "Để mình kể một câu chuyện ngắn nhé: Có một chú robot nhỏ suốt ngày canh điện thoại cho chủ nhân, chỉ mong chủ nhân nhớ uống nước và mỉm cười mỗi ngày — đó chính là Lumi đây! Cố lên nhé!",
                    MascotMood.HAPPY
                )
            }
            else -> null
        }
    }

    private fun recordTurn(userText: String, assistantReply: String) {
        recentHistory.add(MemoryTurn(isUser = true, text = userText))
        recentHistory.add(MemoryTurn(isUser = false, text = assistantReply))
        while (recentHistory.size > 10) {
            recentHistory.removeAt(0)
        }
    }

    /**
     * Xử lý lệnh từ xa gửi từ một linh vật khác trong gia đình.
     */
    suspend fun handleRemoteCommand(
        context: Context,
        command: MascotCommand,
        currentDeviceId: String
    ): MascotCommandAck {
        if (System.currentTimeMillis() > command.expiresAtEpochMs) {
            return MascotCommandAck(
                commandId = command.commandId,
                fromDeviceId = currentDeviceId,
                status = CommandStatus.FAILED,
                message = "Lệnh đã hết hạn nên linh vật bỏ qua để đảm bảo an toàn."
            )
        }

        val skill = registry.getById(command.skillId)
            ?: return MascotCommandAck(
                commandId = command.commandId,
                fromDeviceId = currentDeviceId,
                status = CommandStatus.FAILED,
                message = "Linh vật chưa cài đặt kỹ năng '${command.skillId}'."
            )

        val result = skill.execute(
            context = context,
            rawInput = command.payload["reason"].orEmpty(),
            params = command.payload
        )

        val ackStatus = when (result.metadata["mode"]) {
            "PROMPTED_ONE_TAP" -> CommandStatus.PROMPTED_ONE_TAP
            else -> if (result.success) CommandStatus.SUCCESS else CommandStatus.FAILED
        }

        return MascotCommandAck(
            commandId = command.commandId,
            fromDeviceId = currentDeviceId,
            status = ackStatus,
            message = result.replyText,
            data = result.metadata
        )
    }
}
