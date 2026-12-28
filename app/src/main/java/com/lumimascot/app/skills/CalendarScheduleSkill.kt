package com.lumimascot.app.skills

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood
import java.util.Calendar

/**
 * Kỹ năng Tạo Lịch hẹn / Cuộc họp thật vào ứng dụng Lịch (Google Calendar / Hệ thống) của Android.
 */
class CalendarScheduleSkill : MascotSkill {

    override val id: String = "work.calendar.insert"
    override val displayName: String = "Đặt Lịch Họp (Calendar)"
    override val description: String = "Tạo sự kiện cuộc họp hoặc lịch hẹn trực tiếp vào ứng dụng Lịch (Google Calendar) của điện thoại với tiêu đề, giờ bắt đầu, thời lượng và địa điểm."
    override val keywords: List<String> = listOf(
        "đặt lịch họp", "tạo lịch họp", "thêm vào lịch", "lịch hẹn", "lên lịch họp", "google calendar"
    )
    override val parameterSchema: Map<String, String> = mapOf(
        "title" to "Tiêu đề cuộc họp hoặc lịch hẹn (ví dụ: 'Họp chốt báo giá với khách hàng')",
        "dayOffset" to "Số ngày tính từ hôm nay: '0' (hôm nay), '1' (ngày mai), '2' (ngày kia)...",
        "hour" to "Giờ bắt đầu theo định dạng 24h (0-23), ví dụ '9', '14', '15'",
        "minute" to "Phút bắt đầu (0-59), mặc định '0'",
        "durationMinutes" to "Thời lượng cuộc họp tính bằng phút (mặc định '60')",
        "location" to "Địa điểm hoặc link phòng họp nếu có",
        "description" to "Ghi chú nội dung cuộc họp"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val title = params["title"]?.takeIf { it.isNotBlank() }
            ?: rawInput.replace(
                Regex("""^(đặt lịch họp|tạo lịch họp|thêm vào lịch|lên lịch họp|tạo lịch hẹn)\s*:?\s*""", RegexOption.IGNORE_CASE),
                ""
            ).trim().ifBlank { "Lịch làm việc" }

        val lower = rawInput.lowercase()
        val dayOffset = params["dayOffset"]?.toIntOrNull() ?: when {
            lower.contains("ngày kia") -> 2
            lower.contains("ngày mai") || lower.contains("sáng mai") || lower.contains("chiều mai") -> 1
            else -> 0
        }

        val parsedHour = params["hour"]?.toIntOrNull()
            ?: Regex("""(\d{1,2})\s*(h|giờ|:)""").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: 9
        val hour24 = when {
            parsedHour in 1..11 && (lower.contains("chiều") || lower.contains("tối")) -> parsedHour + 12
            else -> parsedHour.coerceIn(0, 23)
        }
        val minute = params["minute"]?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val durationMin = params["durationMinutes"]?.toIntOrNull()?.coerceIn(15, 480) ?: 60

        val beginCal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endMillis = beginCal.timeInMillis + durationMin * 60_000L

        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginCal.timeInMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            params["location"]?.takeIf { it.isNotBlank() }?.let {
                putExtra(CalendarContract.Events.EVENT_LOCATION, it)
            }
            params["description"]?.takeIf { it.isNotBlank() }?.let {
                putExtra(CalendarContract.Events.DESCRIPTION, it)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return runCatching {
            context.startActivity(intent)
            val timeStr = String.format("%02d:%02d", hour24, minute)
            val dayStr = when (dayOffset) {
                0 -> "hôm nay"
                1 -> "ngày mai"
                else -> "sau $dayOffset ngày"
            }
            SkillResult(
                success = true,
                replyText = "📅 Đã mở sẵn sự kiện Lịch \"$title\" lúc $timeStr ($dayStr, $durationMin phút) — bạn chỉ cần bấm Lưu trên Lịch để xác nhận.",
                mood = MascotMood.HAPPY
            )
        }.getOrElse {
            SkillResult(
                success = false,
                replyText = "Thiết bị này chưa cài ứng dụng Lịch (Calendar) hỗ trợ tạo sự kiện.",
                mood = MascotMood.ALERT
            )
        }
    }
}
