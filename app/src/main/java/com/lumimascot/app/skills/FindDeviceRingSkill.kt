package com.lumimascot.app.skills

import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Kỹ năng Đổ chuông Tìm máy (đặc biệt hữu ích khi máy Bố/Mẹ gửi lệnh sang máy Con
 * để tìm điện thoại bỏ quên ở nhà ngay cả khi đang để im lặng!).
 */
class FindDeviceRingSkill(
    private val scope: CoroutineScope
) : MascotSkill {

    override val id: String = "device.find.ring"
    override val displayName: String = "Chuông Tìm Máy"
    override val description: String = "Phát chuông báo thức vang lớn trong 5 giây để tìm điện thoại (hỗ trợ gọi từ xa từ máy Phụ huynh sang máy Con)."
    override val keywords: List<String> = listOf("tìm máy", "đổ chuông", "máy ở đâu", "ring")
    override val parameterSchema: Map<String, String> = mapOf(
        "reason" to "Lời nhắn hiển thị khi máy đổ chuông tìm kiếm"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val played = runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val ringtone = RingtoneManager.getRingtone(context.applicationContext, uri)
            ringtone?.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            ringtone?.play()
            scope.launch {
                delay(5000L)
                runCatching { ringtone?.stop() }
            }
            true
        }.getOrDefault(false)

        return if (played) {
            SkillResult(
                success = true,
                replyText = "🔔 Bíp bíp! Điện thoại đang ở ngay đây nè sếp ơi! (Đã phát chuông tìm máy trong 5 giây)",
                mood = MascotMood.ALERT
            )
        } else {
            SkillResult(
                success = false,
                replyText = "Không phát được âm thanh chuông báo thức trên thiết bị này.",
                mood = MascotMood.ALERT
            )
        }
    }
}
