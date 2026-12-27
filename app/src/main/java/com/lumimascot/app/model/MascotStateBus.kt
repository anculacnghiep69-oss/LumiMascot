package com.lumimascot.app.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 3 phong cách trang phục Vest trợ lý 3D cho linh vật Lumi.
 */
enum class MascotSuitStyle(val labelVi: String) {
    NAVY_EXECUTIVE("Vest Xanh Giám đốc"),
    BLACK_AGENT("Vest Đen Mật vụ AI"),
    ROYAL_WHITE("Vest Trắng Quản gia")
}

/**
 * 2 chế độ đồ họa 3D:
 * - PIXAR_3D: Hình 3D Pixar siêu nét tách nền kết hợp nghiêng 3D sống động
 * - TRUE_360_3D: Mô hình 3D thật xoay tự do 360 độ bằng cử chỉ vuốt hoặc tự xoay
 */
enum class MascotRenderMode(val labelVi: String) {
    PIXAR_3D("✨ Pixar 3D"),
    TRUE_360_3D("🌀 3D Xoay 360°")
}

data class CapturedNotification(
    val appName: String,
    val title: String,
    val text: String,
    val scamScore: Int = 0,
    val scamReason: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

data class MascotLiveState(
    val mood: MascotMood = MascotMood.HAPPY,
    val suitStyle: MascotSuitStyle = MascotSuitStyle.NAVY_EXECUTIVE,
    val renderMode: MascotRenderMode = MascotRenderMode.PIXAR_3D,
    val bubbleText: String = "Xin chào sếp! Lumi v4.0 đã trang bị 3D Xoay 360°, Mắt Thần AI, Khiên Chống Lừa Đảo & Hội đồng Chuyên gia 🎩✨",
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isFlashlightOn: Boolean = false,
    val autoReadNotifications: Boolean = false,
    val scamShieldEnabled: Boolean = true,
    val sixthSenseEnabled: Boolean = true,
    val ambientLux: Float = 200f,
    val batteryTempC: Float = 32f,
    val focusRemainingSeconds: Int = 0,
    val focusTaskLabel: String = "",
    val affectionScore: Int = 10,
    val energyLevel: Int = 98,
    val overlayActive: Boolean = false,
    val scamAlertsCount: Int = 0,
    val recentNotifications: List<CapturedNotification> = emptyList()
)

object MascotStateBus {
    private val _state = MutableStateFlow(MascotLiveState())
    val state: StateFlow<MascotLiveState> = _state.asStateFlow()

    fun updateMood(mood: MascotMood, bubble: String? = null) {
        _state.update { current ->
            current.copy(
                mood = mood,
                bubbleText = bubble ?: current.bubbleText
            )
        }
    }

    fun setSuitStyle(style: MascotSuitStyle) {
        _state.update {
            it.copy(
                suitStyle = style,
                mood = MascotMood.HAPPY,
                bubbleText = "Đã thay sang ${style.labelVi}! Nhìn bảnh bao chưa sếp 😎"
            )
        }
    }

    fun restoreSuitStyle(style: MascotSuitStyle) {
        _state.update { it.copy(suitStyle = style) }
    }

    fun setRenderMode(mode: MascotRenderMode) {
        _state.update {
            it.copy(
                renderMode = mode,
                mood = MascotMood.HAPPY,
                bubbleText = if (mode == MascotRenderMode.TRUE_360_3D) {
                    "Chế độ 3D thật 360°! Sếp thử vuốt ngang trên người em để xoay đủ mọi góc nhé 🌀"
                } else {
                    "Chế độ Pixar 3D Studio siêu sắc nét ✨"
                }
            )
        }
    }

    fun restoreRenderMode(mode: MascotRenderMode) {
        _state.update { it.copy(renderMode = mode) }
    }

    fun setBubble(text: String) {
        _state.update { it.copy(bubbleText = text) }
    }

    fun setListening(listening: Boolean) {
        _state.update {
            it.copy(
                isListening = listening,
                mood = if (listening) MascotMood.LISTENING else it.mood,
                bubbleText = if (listening) "Dạ, Lumi đang lắng nghe sếp nói nè... 🎙️" else it.bubbleText
            )
        }
    }

    fun setSpeaking(speaking: Boolean) {
        _state.update { it.copy(isSpeaking = speaking) }
    }

    fun setFlashlight(on: Boolean) {
        _state.update { it.copy(isFlashlightOn = on) }
    }

    fun setAutoReadNotifications(enabled: Boolean) {
        _state.update { it.copy(autoReadNotifications = enabled) }
    }

    fun setScamShieldEnabled(enabled: Boolean) {
        _state.update { it.copy(scamShieldEnabled = enabled) }
    }

    fun setSixthSenseEnabled(enabled: Boolean) {
        _state.update { it.copy(sixthSenseEnabled = enabled) }
    }

    fun updateEnvironment(lux: Float? = null, batteryTempC: Float? = null) {
        _state.update {
            it.copy(
                ambientLux = lux ?: it.ambientLux,
                batteryTempC = batteryTempC ?: it.batteryTempC
            )
        }
    }

    fun pushNotification(item: CapturedNotification) {
        _state.update { current ->
            val updated = (listOf(item) + current.recentNotifications).take(20)
            val isScam = item.scamScore >= 60
            current.copy(
                recentNotifications = updated,
                scamAlertsCount = if (isScam) current.scamAlertsCount + 1 else current.scamAlertsCount,
                mood = MascotMood.ALERT,
                bubbleText = if (isScam) {
                    "🚨 CẢNH BÁO LỪA ĐẢO (${item.appName}): ${item.scamReason}"
                } else {
                    "📩 ${item.appName}: ${item.title.ifBlank { item.text }}"
                }
            )
        }
    }

    fun clearNotifications() {
        _state.update { it.copy(recentNotifications = emptyList()) }
    }

    fun updateFocusTimer(remainingSeconds: Int, taskLabel: String = "") {
        _state.update {
            it.copy(
                focusRemainingSeconds = remainingSeconds,
                focusTaskLabel = if (remainingSeconds > 0) taskLabel.ifBlank { it.focusTaskLabel } else ""
            )
        }
    }

    fun setOverlayActive(active: Boolean) {
        _state.update { it.copy(overlayActive = active) }
    }

    fun petMascot(): Int {
        var newScore = 10
        _state.update {
            newScore = it.affectionScore + 1
            it.copy(
                affectionScore = newScore,
                energyLevel = (it.energyLevel + 5).coerceAtMost(100),
                mood = MascotMood.HAPPY,
                bubbleText = listOf(
                    "Hehe, xoa nhẹ thôi kẻo lệch kính vàng của Lumi nha sếp! 💙",
                    "Chỉnh lại cà vạt nào! Sếp cần em bật Mắt Thần hay họp Hội đồng AI? ✨",
                    "Khiên chống lừa đảo đang trực 24/7, sếp cứ yên tâm!",
                    "Thân thiết +1! Sếp là ông chủ xịn nhất hệ mặt trời 🎩"
                ).random()
            )
        }
        return newScore
    }

    fun restoreAffection(score: Int) {
        _state.update { it.copy(affectionScore = score.coerceAtLeast(1)) }
    }
}
