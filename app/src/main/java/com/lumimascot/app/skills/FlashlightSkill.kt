package com.lumimascot.app.skills

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.model.MascotStateBus

/**
 * Kỹ năng bật/tắt đèn pin (Flashlight) trực tiếp bằng CameraManager.
 * Ví dụ: "Bật đèn pin", "Tắt đèn pin", "Mở đèn flash".
 */
class FlashlightSkill : MascotSkill {

    override val id: String = "device.flashlight"
    override val displayName: String = "Đèn pin"
    override val description: String = "Bật hoặc tắt đèn pin (flash) trên điện thoại."
    override val keywords: List<String> = listOf("đèn pin", "đèn flash", "flashlight", "soi sáng")
    override val parameterSchema: Map<String, String> = mapOf(
        "action" to "Hành động mong muốn: 'on' (bật), 'off' (tắt), hoặc 'toggle' (đảo trạng thái)"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val actionParam = params["action"]?.lowercase().orEmpty()
        val normalized = rawInput.lowercase()

        val targetOn = when {
            actionParam == "on" -> true
            actionParam == "off" -> false
            normalized.contains("tắt") || normalized.contains("off") -> false
            normalized.contains("bật") || normalized.contains("mở") || normalized.contains("on") -> true
            else -> !MascotStateBus.state.value.isFlashlightOn
        }

        val outcome = setTorch(context, targetOn)
        return if (outcome.isSuccess) {
            val stateText = if (targetOn) "BẬT" else "TẮT"
            SkillResult(
                success = true,
                replyText = "Mình đã $stateText đèn pin giúp bạn rồi nhé!",
                mood = MascotMood.HAPPY,
                metadata = mapOf("flashlightOn" to targetOn.toString())
            )
        } else {
            SkillResult(
                success = false,
                replyText = "Thiết bị này không có đèn flash hoặc đang bận camera (${outcome.exceptionOrNull()?.message}).",
                mood = MascotMood.ALERT
            )
        }
    }

    companion object {
        fun setTorch(context: Context, enabled: Boolean): Result<Boolean> {
            return runCatching {
                val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                    val chars = cameraManager.getCameraCharacteristics(id)
                    chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                } ?: error("Không tìm thấy đèn flash")

                cameraManager.setTorchMode(cameraId, enabled)
                MascotStateBus.setFlashlight(enabled)
                enabled
            }
        }
    }
}
