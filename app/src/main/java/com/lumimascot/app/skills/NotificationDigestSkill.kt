package com.lumimascot.app.skills

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.model.MascotStateBus
import com.lumimascot.app.system.LumiNotificationListenerService

/**
 * Kỹ năng đọc và tóm tắt các thông báo đến gần đây (Zalo, Messenger, SMS, Email...).
 */
class NotificationDigestSkill : MascotSkill {

    override val id: String = "device.notifications"
    override val displayName: String = "Đọc thông báo"
    override val description: String = "Đọc lại các thông báo/tin nhắn mới đến trên điện thoại hoặc mở trang cấp quyền đọc thông báo."
    override val keywords: List<String> = listOf("thông báo", "tin nhắn mới", "có tin gì", "đọc tin", "notification")
    override val parameterSchema: Map<String, String> = mapOf(
        "action" to "'read' để đọc thông báo gần đây hoặc 'clear' để xóa danh sách đã lưu"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        if (!LumiNotificationListenerService.isPermissionGranted(context)) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
            return SkillResult(
                success = false,
                replyText = "Sếp cần bật quyền 'LumiMascot Đọc Thông Báo' trong màn hình vừa mở để em có thể đọc tin nhắn Zalo, SMS và thông báo giúp sếp nhé!",
                mood = MascotMood.ALERT
            )
        }

        val action = params["action"]?.lowercase().orEmpty()
        if (action == "clear" || rawInput.lowercase().contains("xóa thông báo")) {
            MascotStateBus.clearNotifications()
            return SkillResult(true, "Em đã dọn sạch danh sách thông báo đã lưu rồi sếp!", MascotMood.IDLE)
        }

        val items = MascotStateBus.state.value.recentNotifications
        if (items.isEmpty()) {
            return SkillResult(
                success = true,
                replyText = "Báo cáo sếp: Hiện chưa có thông báo hay tin nhắn mới nào kể từ lúc em bắt đầu trực!",
                mood = MascotMood.HAPPY
            )
        }

        val summary = items.take(4).mapIndexed { i, n ->
            "${i + 1}. ${n.appName}: ${n.title} ${if (n.text.isNotBlank()) "- ${n.text}" else ""}".trim()
        }.joinToString("\n")

        return SkillResult(
            success = true,
            replyText = "Sếp có ${items.size} thông báo gần đây:\n$summary",
            mood = MascotMood.HAPPY
        )
    }
}
