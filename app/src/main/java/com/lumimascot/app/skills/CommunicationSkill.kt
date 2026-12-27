package com.lumimascot.app.skills

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood

/**
 * Kỹ năng gọi điện hoặc soạn tin nhắn SMS nhanh bằng giọng nói (an toàn: mở sẵn số & nội dung để xác nhận 1 chạm).
 * Ví dụ: "Gọi 0912345678", "Nhắn tin 0912345678 nội dung bố sắp về tới nhà".
 */
class CommunicationSkill : MascotSkill {

    override val id: String = "device.communicate"
    override val displayName: String = "Gọi điện & Nhắn tin"
    override val description: String = "Mở nhanh trình gọi điện hoặc soạn sẵn tin nhắn SMS theo số điện thoại người dùng đọc."
    override val keywords: List<String> = listOf("gọi điện", "gọi số", "nhắn tin", "gửi sms", "gọi 0")
    override val parameterSchema: Map<String, String> = mapOf(
        "mode" to "'call' (gọi điện) hoặc 'sms' (nhắn tin)",
        "phone" to "Số điện thoại người nhận (chỉ gồm chữ số)",
        "message" to "Nội dung tin nhắn nếu mode là 'sms'"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val text = rawInput.lowercase()
        val mode = params["mode"]?.lowercase()?.takeIf { it.isNotBlank() }
            ?: if (text.contains("nhắn") || text.contains("sms")) "sms" else "call"

        val digits = params["phone"]?.filter { it.isDigit() || it == '+' }?.takeIf { it.length >= 3 }
            ?: Regex("""(\+?\d[\d\s.-]{6,14}\d)""").find(rawInput)?.value?.filter { it.isDigit() || it == '+' }

        if (digits.isNullOrBlank()) {
            return SkillResult(
                success = false,
                replyText = "Sếp đọc kèm số điện thoại giúp em nhé, ví dụ: \"Gọi 0912345678\" hoặc \"Nhắn tin 0912345678 bố sắp về\".",
                mood = MascotMood.IDLE
            )
        }

        return if (mode == "sms") {
            val body = params["message"]?.takeIf { it.isNotBlank() }
                ?: rawInput.substringAfter("nội dung", "").trim()
                    .ifBlank { rawInput.replace(Regex(""".*$digits"""), "").trim() }

            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$digits")).apply {
                putExtra("sms_body", body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(intent)
                SkillResult(true, "Em đã soạn sẵn tin nhắn tới số $digits rồi, sếp bấm Gửi là xong nhé!", MascotMood.HAPPY)
            }.getOrElse {
                SkillResult(false, "Thiết bị này không có ứng dụng Nhắn tin SMS.", MascotMood.ALERT)
            }
        } else {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(intent)
                SkillResult(true, "Em đã quay sẵn số $digits rồi, sếp chạm nút Gọi là kết nối ngay!", MascotMood.HAPPY)
            }.getOrElse {
                SkillResult(false, "Thiết bị này không hỗ trợ trình gọi điện thoại.", MascotMood.ALERT)
            }
        }
    }
}
