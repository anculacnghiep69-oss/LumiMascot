package com.lumimascot.app.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class MascotSuitStyle(val labelVi: String) {
    NAVY_EXECUTIVE("Vest Giám đốc"),
    BLACK_AGENT("Vest Đen Chuyên gia"),
    ROYAL_WHITE("Vest Trắng Quản lý")
}

enum class MascotRenderMode(val labelVi: String) {
    EXECUTIVE_DESK("🖥️ Bàn làm việc"),
    PIXAR_3D("✨ Linh vật 3D")
}

data class MascotLiveState(
    val mood: MascotMood = MascotMood.IDLE,
    val suitStyle: MascotSuitStyle = MascotSuitStyle.NAVY_EXECUTIVE,
    val renderMode: MascotRenderMode = MascotRenderMode.EXECUTIVE_DESK,
    val bubbleText: String = "Sẵn sàng xử lý công việc, lịch hẹn và tài liệu.",
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isFlashlightOn: Boolean = false,
    val liveDialogueActive: Boolean = false,
    val proactiveChatEnabled: Boolean = false,
    val geminiConnected: Boolean = false,
    val focusRemainingSeconds: Int = 0,
    val focusTaskLabel: String = "",
    val pendingTasksCount: Int = 0,
    val overlayActive: Boolean = false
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
                bubbleText = "Đã chuyển sang ${style.labelVi}."
            )
        }
    }

    fun restoreSuitStyle(style: MascotSuitStyle) {
        _state.update { it.copy(suitStyle = style) }
    }

    fun setRenderMode(mode: MascotRenderMode) {
        _state.update { it.copy(renderMode = mode) }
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
                bubbleText = if (listening) "Đang nghe yêu cầu công việc... 🎙️" else it.bubbleText
            )
        }
    }

    fun setSpeaking(speaking: Boolean) {
        _state.update { it.copy(isSpeaking = speaking) }
    }

    fun setFlashlight(on: Boolean) {
        _state.update { it.copy(isFlashlightOn = on) }
    }

    fun setLiveDialogueActive(active: Boolean) {
        _state.update { it.copy(liveDialogueActive = active) }
    }

    fun setProactiveChatEnabled(enabled: Boolean) {
        _state.update { it.copy(proactiveChatEnabled = enabled) }
    }

    fun setGeminiConnected(connected: Boolean) {
        _state.update { it.copy(geminiConnected = connected) }
    }

    fun setPendingTasksCount(count: Int) {
        _state.update { it.copy(pendingTasksCount = count) }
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
}
