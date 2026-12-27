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

data class CapturedNotification(
    val appName: String,
    val title: String,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Trạng thái sống đồng bộ theo thời gian thực giữa MainActivity,
 * MascotOverlayService, NotificationListenerService và các Skill.
 */
data class MascotLiveState(
    val mood: MascotMood = MascotMood.HAPPY,
    val suitStyle: MascotSuitStyle = MascotSuitStyle.NAVY_EXECUTIVE,
    val bubbleText: String = "Xin chào sếp! Trợ lý Lumi đã mặc vest chỉnh tề, sẵn sàng phục vụ ✨",
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isFlashlightOn: Boolean = false,
    val autoReadNotifications: Boolean = false,
    val focusRemainingSeconds: Int = 0,
    val focusTaskLabel: String = "",
    val affectionScore: Int = 10,
    val energyLevel: Int = 95,
    val overlayActive: Boolean = false,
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
                bubbleText = "Lumi đã đổi sang ${style.labelVi}! Nhìn bảnh bao chưa sếp 😎"
            )
        }
    }

    fun restoreSuitStyle(style: MascotSuitStyle) {
        _state.update { it.copy(suitStyle = style) }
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

    fun pushNotification(item: CapturedNotification) {
        _state.update { current ->
            val updated = (listOf(item) + current.recentNotifications).take(15)
            current.copy(
                recentNotifications = updated,
                mood = MascotMood.ALERT,
                bubbleText = "📩 ${item.appName}: ${item.title.ifBlank { item.text }}"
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
                    "Hehe, xoa nhẹ thôi kẻo rối tóc Lumi nha sếp! 💙",
                    "Chỉnh lại cà vạt nào! Sếp cần em làm gì cứ ra lệnh ✨",
                    "Báo cáo sếp: năng lượng đã đầy 100%, sẵn sàng nhận việc!",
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
