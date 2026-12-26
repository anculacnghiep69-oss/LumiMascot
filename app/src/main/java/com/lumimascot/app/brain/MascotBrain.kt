package com.lumimascot.app.brain

import android.content.Context
import com.lumimascot.app.model.CommandStatus
import com.lumimascot.app.model.MascotCommand
import com.lumimascot.app.model.MascotCommandAck
import com.lumimascot.app.model.MascotMood

/**
 * Bộ não trung tâm của linh vật Lumi.
 *
 * Luồng xử lý:
 * 1. Nếu có cấu hình Gemini API Key -> Gọi [GeminiClient] với Function Calling để hiểu tiếng Việt tự nhiên
 *    và tự chọn đúng [MascotSkill] kèm tham số trích xuất.
 * 2. Nếu chưa có API Key hoặc mất mạng -> Tự động dự phòng sang bộ định tuyến từ khóa cục bộ (offline).
 */
class MascotBrain(
    val registry: SkillRegistry,
    private val geminiClient: GeminiClient? = null
) {

    suspend fun handleUserInput(context: Context, userText: String): SkillResult {
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) {
            return SkillResult(
                success = true,
                replyText = "Chào bạn! Mình là Lumi. Bạn cần mình nhắc việc, kiểm tra máy, hay liên hệ linh vật gia đình nào?",
                mood = MascotMood.HAPPY
            )
        }

        // 1. Ưu tiên gọi Gemini Function Calling nếu có GeminiClient
        if (geminiClient != null) {
            when (val decision = geminiClient.decide(trimmed, registry.listAll())) {
                is GeminiDecision.CallSkill -> {
                    val skill = registry.getById(decision.skillId)
                    if (skill != null) {
                        return skill.execute(context, trimmed, decision.args)
                    }
                }
                is GeminiDecision.DirectReply -> {
                    return SkillResult(
                        success = true,
                        replyText = decision.text,
                        mood = MascotMood.HAPPY,
                        metadata = mapOf("source" to "gemini")
                    )
                }
                is GeminiDecision.Error -> {
                    // Nếu chưa nhập API Key hoặc lỗi mạng -> rơi xuống bộ định tuyến cục bộ
                    if (decision.message != "NO_API_KEY") {
                        val fallback = registry.matchByText(trimmed)
                        if (fallback != null) {
                            return fallback.execute(context, trimmed)
                        }
                        return SkillResult(
                            success = false,
                            replyText = "Tạm thời mình chưa gọi được Gemini (${decision.message}). Bạn vẫn có thể dùng các lệnh cục bộ như nhắc việc, kiểm tra pin hoặc bật định vị nhé!",
                            mood = MascotMood.ALERT
                        )
                    }
                }
            }
        }

        // 2. Dự phòng bộ định tuyến cục bộ (hoạt động cả khi offline)
        val matchedSkill = registry.matchByText(trimmed)
        if (matchedSkill != null) {
            return matchedSkill.execute(context, trimmed)
        }

        val available = registry.listAll().joinToString(", ") { it.displayName }
        return SkillResult(
            success = true,
            replyText = "Mình nghe rồi: \"$trimmed\". Hiện tại mình đã sẵn sàng các kỹ năng: $available. (Mẹo: Nhập Gemini API Key trong Cài đặt để mình trò chuyện tự nhiên hơn nhé!)",
            mood = MascotMood.IDLE
        )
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
