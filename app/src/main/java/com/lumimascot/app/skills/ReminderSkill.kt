package com.lumimascot.app.skills

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.system.ReminderReceiver

/**
 * Kỹ năng đặt lịch nhắc công việc bằng AlarmManager.
 * Ví dụ lệnh: "nhắc uống nước sau 1 phút", "nhắc họp sau 5 phút".
 */
class ReminderSkill(
    private val onReminderScheduled: (title: String, triggerAtMillis: Long) -> Unit = { _, _ -> }
) : MascotSkill {

    override val id: String = "reminder.create"
    override val displayName: String = "Nhắc công việc"
    override val description: String = "Đặt lịch nhắc công việc sau một khoảng thời gian và phát thông báo."
    override val keywords: List<String> = listOf("nhắc", "lịch", "báo thức", "remind", "việc")
    override val parameterSchema: Map<String, String> = mapOf(
        "title" to "Nội dung công việc cần nhắc người dùng",
        "delayMinutes" to "Số phút tính từ hiện tại cho đến lúc nhắc (số nguyên, mặc định 1)"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val delayMinutes = params["delayMinutes"]?.toLongOrNull()
            ?: Regex("""(\d+)\s*(phút|p|min)""", RegexOption.IGNORE_CASE)
                .find(rawInput)?.groupValues?.getOrNull(1)?.toLongOrNull()
            ?: 1L

        val title = params["title"]?.takeIf { it.isNotBlank() }
            ?: rawInput.replace(Regex("""^(nhắc|nhắc tôi|nhắc mình)\s*""", RegexOption.IGNORE_CASE), "")
                .ifBlank { "Công việc đã hẹn với Lumi" }

        val triggerAt = System.currentTimeMillis() + delayMinutes * 60_000L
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
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }

        onReminderScheduled(title, triggerAt)

        return SkillResult(
            success = true,
            replyText = "Đã ghi nhớ! Mình sẽ nhắc bạn \"$title\" sau $delayMinutes phút nữa nhé.",
            mood = MascotMood.HAPPY,
            metadata = mapOf("title" to title, "delayMinutes" to delayMinutes.toString())
        )
    }
}
