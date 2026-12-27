package com.lumimascot.app.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class MascotSuitStyle(val labelVi: String) {
    NAVY_EXECUTIVE("Vest Xanh Giám đốc"),
    BLACK_AGENT("Vest Đen Mật vụ AI"),
    ROYAL_WHITE("Vest Trắng Quản gia")
}

/**
 * 3 chế độ hiển thị 3D đỉnh cao:
 * - EXECUTIVE_DESK: Bàn làm việc riêng 60fps với cử chỉ mặt, mắt, tay gõ máy, uống cà phê & chân đung đưa cực mượt
 * - TRUE_360_3D: Mô hình 3D thật xoay tự do 360° mọi góc cạnh
 * - PIXAR_3D: Hình 3D Pixar tách nền sắc nét (tối ưu cho Floating Overlay)
 */
enum class MascotRenderMode(val labelVi: String) {
    EXECUTIVE_DESK("🖥️ Bàn Làm Việc 3D"),
    TRUE_360_3D("🌀 3D Xoay 360°"),
    PIXAR_3D("✨ Pixar 3D")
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
    val renderMode: MascotRenderMode = MascotRenderMode.EXECUTIVE_DESK,
    val bubbleText: String = "Chào sếp! Lumi đang ngồi tại bàn làm việc AI, sẵn sàng nhận nhiệm vụ đa bước 🎩✨",
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isFlashlightOn: Boolean = false,
    val autoReadNotifications: Boolean = false,
    val scamShieldEnabled: Boolean = true,
    val sixthSenseEnabled: Boolean = true,
    val clapFinderEnabled: Boolean = false,
    val liveDialogueActive: Boolean = false,
    val proactiveChatEnabled: Boolean = true,
    val interpreterActive: Boolean = false,
    val secretaryActive: Boolean = false,
    val geminiConnected: Boolean = false,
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
                bubbleText = "Đã thay sang ${style.labelVi}! Nhìn chuẩn trợ lý giám đốc chưa sếp 😎"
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
                bubbleText = when (mode) {
                    MascotRenderMode.EXECUTIVE_DESK -> "Lumi đã vào bàn làm việc riêng! Sếp xem em gõ máy & nhâm nhi cà phê nè 🖥️☕"
                    MascotRenderMode.TRUE_360_3D -> "Chế độ 3D thật 360°! Vuốt ngang trên người em để xoay mọi góc nhé 🌀"
                    MascotRenderMode.PIXAR_3D -> "Chế độ Pixar 3D Studio siêu sắc nét ✨"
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

    fun setClapFinderEnabled(enabled: Boolean) {
        _state.update { it.copy(clapFinderEnabled = enabled) }
    }

    fun setLiveDialogueActive(active: Boolean) {
        _state.update { it.copy(liveDialogueActive = active) }
    }

    fun setProactiveChatEnabled(enabled: Boolean) {
        _state.update { it.copy(proactiveChatEnabled = enabled) }
    }

    fun setInterpreterActive(active: Boolean) {
        _state.update { it.copy(interpreterActive = active) }
    }

    fun setSecretaryActive(active: Boolean) {
        _state.update { it.copy(secretaryActive = active) }
    }

    fun setGeminiConnected(connected: Boolean) {
        _state.update { it.copy(geminiConnected = connected) }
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
                    "Hehe, xoa nhẹ thôi kẻo lệch kính vàng của em nha sếp! 💙",
                    "Chỉnh lại cà vạt và gõ bàn phím tiếp thôi! Sếp giao việc gì cứ nói ✨",
                    "Bàn làm việc AI đang hoạt động 100% công suất phục vụ sếp!",
                    "Thân thiết +1! Sếp là ông chủ tuyệt vời nhất của Lumi 🎩"
                ).random()
            )
        }
        return newScore
    }

    fun restoreAffection(score: Int) {
        _state.update { it.copy(affectionScore = score.coerceAtLeast(1)) }
    }
}
