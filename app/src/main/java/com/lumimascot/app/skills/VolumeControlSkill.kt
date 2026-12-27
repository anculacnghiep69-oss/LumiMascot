package com.lumimascot.app.skills

import android.content.Context
import android.media.AudioManager
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood

/**
 * Kỹ năng điều chỉnh âm lượng loa phương tiện trên điện thoại.
 * Ví dụ: "Tăng âm lượng", "Giảm âm lượng", "Tắt tiếng", "Âm lượng tối đa".
 */
class VolumeControlSkill : MascotSkill {

    override val id: String = "device.volume"
    override val displayName: String = "Âm lượng"
    override val description: String = "Tăng, giảm, tắt tiếng hoặc đặt mức âm lượng phương tiện trên điện thoại."
    override val keywords: List<String> = listOf("âm lượng", "tắt tiếng", "loa", "nhỏ tiếng", "to tiếng", "volume", "mute")
    override val parameterSchema: Map<String, String> = mapOf(
        "action" to "Hành động: 'up' (tăng), 'down' (giảm), 'mute' (tắt tiếng), 'max' (tối đa), hoặc 'medium' (vừa phải)"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val stream = AudioManager.STREAM_MUSIC
        val maxVol = audio.getStreamMaxVolume(stream).coerceAtLeast(1)
        val currentVol = audio.getStreamVolume(stream)

        val action = params["action"]?.lowercase().orEmpty()
        val text = rawInput.lowercase()

        val targetVol: Int
        val reply: String

        when {
            action == "mute" || text.contains("tắt tiếng") || text.contains("im lặng") || text.contains("mute") -> {
                targetVol = 0
                reply = "Mình đã tắt âm lượng phương tiện xuống 0% rồi nhé."
            }
            action == "max" || text.contains("tối đa") || text.contains("hết cỡ") || text.contains("100%") -> {
                targetVol = maxVol
                reply = "Đã chỉnh âm lượng lên mức tối đa 100%!"
            }
            action == "down" || text.contains("giảm") || text.contains("nhỏ") -> {
                targetVol = (currentVol - (maxVol / 5).coerceAtLeast(1)).coerceAtLeast(0)
                val pct = (targetVol * 100) / maxVol
                reply = "Mình đã giảm âm lượng xuống khoảng $pct%."
            }
            action == "medium" || text.contains("vừa") || text.contains("50%") -> {
                targetVol = maxVol / 2
                reply = "Mình đã đặt âm lượng ở mức vừa phải 50%."
            }
            else -> {
                targetVol = (currentVol + (maxVol / 5).coerceAtLeast(1)).coerceAtMost(maxVol)
                val pct = (targetVol * 100) / maxVol
                reply = "Mình đã tăng âm lượng lên khoảng $pct% rồi nhé!"
            }
        }

        audio.setStreamVolume(stream, targetVol, AudioManager.FLAG_SHOW_UI)
        return SkillResult(
            success = true,
            replyText = reply,
            mood = MascotMood.HAPPY,
            metadata = mapOf("volume" to targetVol.toString(), "maxVolume" to maxVol.toString())
        )
    }
}
