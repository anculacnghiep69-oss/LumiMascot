package com.lumimascot.app.skills

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.system.ReminderReceiver
import java.util.Calendar

/**
 * Kỹ năng Đặt Báo thức / Nhắc việc chuẩn xác theo cả số phút đếm ngược ("sau 15 phút")
 * lẫn mốc giờ cụ thể ("lúc 14:30", "8 giờ sáng mai").
 */
class ReminderSkill(
    private val onReminderScheduled: (title: String, triggerAtMillis: Long) -> Unit = { _, _ -> }
) : MascotSkill {

    override val id: String = "reminder.create"
    override val displayName: String = "Hẹn Giờ Nhắc Việc"
    override val description: String = "Đặt thông báo nhắc công việc chính xác theo số phút đếm ngược (delayMinutes) HOẶC theo giờ:phút cụ thể trong ngày (hour, minute)."
    override val keywords: List<String> = listOf("nhắc", "báo thức", "hẹn giờ nhắc", "remind")
    override val parameterSchema: Map<String, String> = mapOf(
        "title" to "Nội dung công việc cần nhắc nhở",
        "delayMinutes" to "Số phút tính từ hiện tại sẽ nhắc (ví dụ: '10', '30'). Để trống nếu dùng hour/minute.",
        "hour" to "Giờ cụ thể muốn nhắc theo định dạng 24h (0-23), ví dụ '14' cho 2h chiều. Để trống nếu dùng delayMinutes.",
        "minute" to "Phút cụ thể muốn nhắc (0-59), mặc định '0'"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val lower = rawInput.lowercase()
        val explicitHour = params["hour"]?.toIntOrNull()
        val explicitDelay = params["delayMinutes"]?.toLongOrNull()

        val now = System.currentTimeMillis()
        val triggerAt: Long
        val timeDesc: String

        if (explicitHour != null) {
            val min = params["minute"]?.toIntOrNull()?.coerceIn(0, 59) ?: 0
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, explicitHour.coerceIn(0, 23))
                set(Calendar.MINUTE, min)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
            }
            triggerAt = cal.timeInMillis
            timeDesc = String.format("lúc %02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        } else {
            // Kiểm tra mẫu "lúc 15h30" hoặc "15:30" trong câu tiếng Việt nếu chạy offline
            val clockMatch = Regex("""lúc\s*(\d{1,2})(?:[:h](\d{1,2}))?""").find(lower)
            if (explicitDelay == null && clockMatch != null) {
                var h = clockMatch.groupValues[1].toIntOrNull() ?: 9
                val m = clockMatch.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }?.toIntOrNull() ?: 0
                if (h in 1..11 && (lower.contains("chiều") || lower.contains("tối"))) h += 12
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, h.coerceIn(0, 23))
                    set(Calendar.MINUTE, m.coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
                }
                triggerAt = cal.timeInMillis
                timeDesc = String.format("lúc %02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
            } else {
                val hoursMatch = Regex("""(\d+)\s*(tiếng|giờ)""").find(lower)?.groupValues?.getOrNull(1)?.toLongOrNull()
                val minsMatch = Regex("""(\d+)\s*(phút|p|min)""").find(lower)?.groupValues?.getOrNull(1)?.toLongOrNull()
                val delayMinutes = explicitDelay
                    ?: ((hoursMatch ?: 0L) * 60L + (minsMatch ?: 0L)).takeIf { it > 0L }
                    ?: 5L
                triggerAt = now + delayMinutes * 60_000L
                timeDesc = "sau $delayMinutes phút nữa"
            }
        }

        val title = params["title"]?.takeIf { it.isNotBlank() }
            ?: rawInput.replace(Regex("""^(hãy\s+)?(nhắc tôi|nhắc mình|nhắc giúp|đặt nhắc|nhắc)\s*""", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { "Công việc đã hẹn" }

        val requestCode = (triggerAt % Int.MAX_VALUE).toInt()
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_REMINDER_TITLE, title)
            putExtra(ReminderReceiver.EXTRA_NOTIFICATION_ID, requestCode)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)

        onReminderScheduled(title, triggerAt)

        return SkillResult(
            success = true,
            replyText = "⏰ Đã đặt nhắc việc \"$title\" $timeDesc.",
            mood = MascotMood.HAPPY,
            metadata = mapOf("title" to title, "triggerAt" to triggerAt.toString())
        )
    }
}
