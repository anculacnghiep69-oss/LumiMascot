package com.lumimascot.app.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Trạng thái sống đồng bộ theo thời gian thực giữa màn hình chính (MainActivity),
 * Linh vật nổi trên màn hình (MascotOverlayService) và các Skill.
 */
data class MascotLiveState(
    val mood: MascotMood = MascotMood.HAPPY,
    val bubbleText: String = "Chào bạn! Chạm vào mình hoặc nhấn Micro để nói chuyện nhé ✨",
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isFlashlightOn: Boolean = false,
    val focusRemainingSeconds: Int = 0,
    val focusTaskLabel: String = "",
    val affectionScore: Int = 10,
    val energyLevel: Int = 95,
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

    fun setBubble(text: String) {
        _state.update { it.copy(bubbleText = text) }
    }

    fun setListening(listening: Boolean) {
        _state.update {
            it.copy(
                isListening = listening,
                mood = if (listening) MascotMood.LISTENING else it.mood,
                bubbleText = if (listening) "Mình đang lắng nghe bạn nói nè... 🎙️" else it.bubbleText
            )
        }
    }

    fun setSpeaking(speaking: Boolean) {
        _state.update { it.copy(isSpeaking = speaking) }
    }

    fun setFlashlight(on: Boolean) {
        _state.update { it.copy(isFlashlightOn = on) }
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
                    "Hehe, thích quá! Cảm ơn bạn đã xoa đầu mình 💙",
                    "Năng lượng đầy tràn rồi! Cần mình làm gì cứ nói nhé ✨",
                    "Mình lúc nào cũng sẵn sàng giúp bạn nè!",
                    "Thân thiết +1! Bạn là người bạn tuyệt nhất của Lumi 🌟"
                ).random()
            )
        }
        return newScore
    }

    fun restoreAffection(score: Int) {
        _state.update { it.copy(affectionScore = score.coerceAtLeast(1)) }
    }
}
