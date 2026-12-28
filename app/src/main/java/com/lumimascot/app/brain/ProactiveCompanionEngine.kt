package com.lumimascot.app.brain

import com.lumimascot.app.model.MascotStateBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Nhắc tiến độ công việc chủ động (chỉ chạy khi người dùng bật trong Cài đặt,
 * chu kỳ thưa 3 phút/lần và không bao giờ ngắt quãng lúc đang làm việc).
 */
class ProactiveCompanionEngine(
    private val scope: CoroutineScope,
    private val brain: MascotBrain,
    private val onProactiveMessage: (question: String) -> Unit
) {
    private var monitorJob: Job? = null
    @Volatile
    private var lastInteractionMs: Long = System.currentTimeMillis()

    fun recordUserActivity() {
        lastInteractionMs = System.currentTimeMillis()
    }

    fun start() {
        if (monitorJob?.isActive == true) return
        lastInteractionMs = System.currentTimeMillis()
        monitorJob = scope.launch {
            while (isActive) {
                delay(15_000L)
                val state = MascotStateBus.state.value
                if (!state.proactiveChatEnabled) continue
                if (state.isListening || state.isSpeaking || state.focusRemainingSeconds > 0) continue

                val idleMs = System.currentTimeMillis() - lastInteractionMs
                if (idleMs >= 180_000L) {
                    triggerProactiveNow()
                }
            }
        }
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
    }

    fun triggerProactiveNow() {
        lastInteractionMs = System.currentTimeMillis()
        val briefing = brain.buildWorkBriefing()
        onProactiveMessage(briefing)
    }
}
