package com.lumimascot.app.brain

import android.content.Context
import com.lumimascot.app.model.MascotMood

/**
 * Kết quả trả về sau khi một Skill thực thi xong.
 */
data class SkillResult(
    val success: Boolean,
    val replyText: String,
    val mood: MascotMood = if (success) MascotMood.HAPPY else MascotMood.ALERT,
    val metadata: Map<String, String> = emptyMap()
)

/**
 * Hợp đồng chung cho mọi kỹ năng (Plugin/Skill) của linh vật.
 * Khi bạn muốn thêm tác vụ mới sau này (bật Wi-Fi, Pomodoro, đọc tin nhắn...),
 * chỉ cần tạo class implement interface này và đăng ký vào SkillRegistry.
 */
interface MascotSkill {
    /** Mã định danh duy nhất, ví dụ: "reminder.create", "device.location.ensure" */
    val id: String

    /** Tên hiển thị ngắn gọn cho người dùng */
    val displayName: String

    /** Mô tả công dụng (dùng cho LLM Tool Calling ở Giai đoạn 2) */
    val description: String

    /** Từ khóa nhận diện nhanh cục bộ khi chưa gọi LLM */
    val keywords: List<String>

    /**
     * Lược đồ tham số (tên tham số -> mô tả) để Gemini Function Calling tự trích xuất.
     * Ví dụ: mapOf("title" to "Nội dung cần nhắc", "delayMinutes" to "Số phút sau sẽ nhắc")
     */
    val parameterSchema: Map<String, String>
        get() = mapOf("reason" to "Thông tin bổ sung từ yêu cầu của người dùng")

    /** Thực thi tác vụ */
    suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String> = emptyMap()
    ): SkillResult
}
