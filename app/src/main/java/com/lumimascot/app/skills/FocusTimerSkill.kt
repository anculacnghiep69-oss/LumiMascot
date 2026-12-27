package com.lumimascot.app.skills

import android.content.Context
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.model.MascotStateBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Kỹ năng đồng hồ tập trung Pomodoro chạy đồng bộ với linh vật nổi trên màn hình.
 * Khi đang chạy, linh vật nổi sẽ hiển thị đồng hồ đếm ngược trực tiếp và tự chúc mừng bằng giọng nói khi hết giờ!
 */
class FocusTimerSkill(
    private val scope: CoroutineScope,
    private val onTimerFinished: (taskLabel: String) -> Unit
) : MascotSkill {

    override val id: String = "productivity.pomodoro"
    override val displayName: String = "Tập trung Pomodoro"
    override val description: String = "Bắt đầu hoặc hủy bộ đếm ngược tập trung làm việc/học bài (Pomodoro) hiển thị ngay trên linh vật."
    override val keywords: List<String> = listOf("tập trung", "pomodoro", "đếm ngược", "hẹn giờ", "học bài", "dừng tập trung")
    override val parameterSchema: Map<String, String> = mapOf(
        "minutes" to "Số phút tập trung (mặc định 25, hoặc theo số phút người dùng yêu cầu)",
        "task" to "Tên công việc hoặc môn học đang tập trung",
        "action" to "'start' để bắt đầu hoặc 'stop' để dừng bộ đếm hiện tại"
    )

    private var timerJob: Job? = null

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val text = rawInput.lowercase()
        val action = params["action"]?.lowercase().orEmpty()

        if (action == "stop" || text.contains("dừng") || text.contains("hủy") || text.contains("tắt đếm")) {
            timerJob?.cancel()
            timerJob = null
            MascotStateBus.updateFocusTimer(0, "")
            return SkillResult(
                success = true,
                replyText = "Mình đã dừng đồng hồ tập trung rồi. Nghỉ ngơi chút nhé!",
                mood = MascotMood.IDLE
            )
        }

        val minutes = params["minutes"]?.toIntOrNull()
            ?: Regex("""(\d+)\s*(phút|p|min)""", RegexOption.IGNORE_CASE)
                .find(rawInput)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: 25

        val safeMinutes = minutes.coerceIn(1, 180)
        val taskLabel = params["task"]?.takeIf { it.isNotBlank() } ?: "Tập trung cùng Lumi"

        startCountdown(safeMinutes * 60, taskLabel)

        return SkillResult(
            success = true,
            replyText = "Bắt đầu phiên tập trung $safeMinutes phút ($taskLabel)! Mình sẽ canh giờ ngay trên màn hình cùng bạn nhé 🔥",
            mood = MascotMood.WORKING,
            metadata = mapOf("minutes" to safeMinutes.toString(), "task" to taskLabel)
        )
    }

    private fun startCountdown(totalSeconds: Int, taskLabel: String) {
        timerJob?.cancel()
        timerJob = scope.launch {
            var remaining = totalSeconds
            while (remaining > 0) {
                MascotStateBus.updateFocusTimer(remaining, taskLabel)
                delay(1000L)
                remaining--
            }
            MascotStateBus.updateFocusTimer(0, "")
            MascotStateBus.updateMood(
                MascotMood.HAPPY,
                "Hết giờ tập trung rồi! Tuyệt vời quá, nghỉ giải lao 5 phút nhé 🎉"
            )
            onTimerFinished(taskLabel)
        }
    }
}
