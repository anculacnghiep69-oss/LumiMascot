package com.lumimascot.app.brain

import com.lumimascot.app.model.MascotStateBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Động cơ Trí Tuệ Chủ Động (Proactive Companion Engine):
 * Không thụ động chờ sếp hỏi mới trả lời! Khi sếp im lặng một khoảng thời gian tự nhiên
 * (18 giây đầu khi mở văn phòng, và mỗi 55 giây rảnh rỗi sau đó), Lumi tự quan sát ngữ cảnh
 * và CHỦ ĐỘNG mở lời hỏi thăm, gợi chuyện hoặc nhắc việc tinh tế với sếp!
 */
class ProactiveCompanionEngine(
    private val scope: CoroutineScope,
    private val brain: MascotBrain,
    private val onProactiveMessage: (question: String) -> Unit
) {
    private var monitorJob: Job? = null
    @Volatile
    private var lastInteractionMs: Long = System.currentTimeMillis()
    @Volatile
    private var hasGreetedInitial = false
    @Volatile
    private var isGenerating = false

    fun recordUserActivity() {
        lastInteractionMs = System.currentTimeMillis()
    }

    fun start() {
        if (monitorJob?.isActive == true) return
        lastInteractionMs = System.currentTimeMillis()
        monitorJob = scope.launch {
            while (isActive) {
                delay(5000L)
                val state = MascotStateBus.state.value
                if (!state.proactiveChatEnabled) continue
                if (state.isListening || state.isSpeaking || isGenerating) continue
                // Không làm phiền khi sếp đang chạy đồng hồ tập trung Pomodoro
                if (state.focusRemainingSeconds > 0) continue

                val idleMs = System.currentTimeMillis() - lastInteractionMs
                val thresholdMs = if (!hasGreetedInitial) 18_000L else 55_000L
                if (idleMs >= thresholdMs) {
                    hasGreetedInitial = true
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
        if (isGenerating) return
        isGenerating = true
        lastInteractionMs = System.currentTimeMillis()
        scope.launch {
            try {
                val state = MascotStateBus.state.value
                val question = brain.generateProactiveStarter(
                    ambientLux = state.ambientLux,
                    batteryTempC = state.batteryTempC
                )
                lastInteractionMs = System.currentTimeMillis()
                onProactiveMessage(question)
            } finally {
                isGenerating = false
            }
        }
    }
}
