package com.lumimascot.app.skills

import android.content.Context
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.FamilyRole
import com.lumimascot.app.model.MascotCommand
import com.lumimascot.app.model.MascotMood

/**
 * Kỹ năng gửi lệnh sang linh vật trên máy thành viên gia đình (ví dụ: Máy Bố/Mẹ -> Máy Con).
 *
 * Hiện tại dùng callback [onSendFamilyCommand] để dễ nối với Firebase/WebSocket ở Giai đoạn 3,
 * đồng thời cho phép mô phỏng ngay luồng 2 linh vật giao tiếp ngay trên 1 máy.
 */
class FamilyPingSkill(
    private val onSendFamilyCommand: suspend (MascotCommand) -> String
) : MascotSkill {

    override val id: String = "family.mascot.ensure_child_location"
    override val displayName: String = "Gọi linh vật máy con"
    override val description: String = "Kết nối linh vật máy phụ huynh với linh vật máy con để kiểm tra và yêu cầu bật định vị."
    override val keywords: List<String> = listOf("máy con", "gia đình", "con tôi", "bé", "family")
    override val parameterSchema: Map<String, String> = mapOf(
        "targetDeviceId" to "Mã thiết bị máy con trong gia đình (ví dụ dev_child_01)",
        "reason" to "Lời nhắn thân thiện từ bố/mẹ gửi sang linh vật trên máy con"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val command = MascotCommand(
            familyId = params["familyId"] ?: "fam_demo_01",
            fromDeviceId = "dev_parent_01",
            toDeviceId = params["targetDeviceId"] ?: "dev_child_01",
            senderRole = FamilyRole.PARENT,
            skillId = "device.location.ensure",
            payload = mapOf(
                "reason" to (params["reason"] ?: "Bố/Mẹ nhờ linh vật kiểm tra định vị trên máy con nhé!"),
                "allowSilentIfManaged" to "true"
            )
        )

        val relayReport = onSendFamilyCommand(command)
        return SkillResult(
            success = true,
            replyText = relayReport,
            mood = MascotMood.WORKING,
            metadata = mapOf("commandId" to command.commandId)
        )
    }
}
