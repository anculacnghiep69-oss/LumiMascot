package com.lumimascot.app.brain

import android.content.Context
import com.lumimascot.app.model.CommandStatus
import com.lumimascot.app.model.MascotCommand
import com.lumimascot.app.model.MascotCommandAck
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.model.WorkTask
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Bộ Não Điều Hành Công Việc Chính Xác (Executive Work Brain — v1.0-work):
 * - Dùng Native Gemini Function Calling để gọi chính xác 1 hoặc nhiều công cụ công việc liên tiếp.
 * - Nạp thời gian thực + danh sách việc tồn đọng thực tế vào mỗi lượt để AI không bao giờ trả lời sai ngữ cảnh.
 * - Khi offline hoặc chưa nhập API Key: Bộ phân tích tiếng Việt cục bộ chạy chính xác từng lệnh công việc.
 */
class MascotBrain(
    val registry: SkillRegistry,
    private val geminiClient: GeminiClient? = null,
    private val tasksProvider: () -> List<WorkTask> = { emptyList() },
    private val notesProvider: () -> List<String> = { emptyList() },
    private val personalMemoriesProvider: () -> List<String> = { emptyList() }
) {
    private val recentHistory = mutableListOf<MemoryTurn>()

    suspend fun handleUserInput(context: Context, userText: String): SkillResult {
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) {
            return SkillResult(
                success = true,
                replyText = "Sẵn sàng nhận việc. Bạn cần thêm đầu việc, đặt lịch họp, soạn văn bản hay tóm tắt biên bản?",
                mood = MascotMood.IDLE
            )
        }

        val lower = trimmed.lowercase()
        if (lower == "dừng nói chuyện" || lower == "tạm nghỉ" || lower == "dừng đàm thoại") {
            val bye = "Đã dừng chế độ đàm thoại liên tục."
            recordTurn(trimmed, bye)
            return SkillResult(
                success = true,
                replyText = bye,
                mood = MascotMood.IDLE,
                metadata = mapOf("stopLiveDialogue" to "true")
            )
        }

        val viLocale = Locale("vi", "VN")
        val nowInfo = SimpleDateFormat("HH:mm, EEEE dd/MM/yyyy", viLocale).format(Date())
        val pendingTasks = tasksProvider().filter { !it.done }
        val tasksSummary = if (pendingTasks.isEmpty()) {
            "Không có công việc tồn đọng."
        } else {
            pendingTasks.take(10).mapIndexed { i, t ->
                "${i + 1}. [${t.priority.labelVi}] ${t.title}${if (t.dueLabel.isNotBlank()) " (Hạn: ${t.dueLabel})" else ""}"
            }.joinToString("\n")
        }

        // 1. Ưu tiên xử lý qua Native Gemini Function Calling khi có API Key hợp lệ
        if (geminiClient != null) {
            val outcome = geminiClient.runWorkTurn(
                userText = trimmed,
                skills = registry.listAll(),
                currentTimeInfo = nowInfo,
                pendingTasksSummary = tasksSummary,
                savedNotes = notesProvider(),
                personalMemories = personalMemoriesProvider(),
                recentHistory = recentHistory
            )

            when (outcome) {
                is GeminiAgentOutcome.ExecuteTools -> {
                    val reports = mutableListOf<String>()
                    var lastMood = MascotMood.HAPPY
                    var spokenExternally = false

                    for (call in outcome.calls) {
                        val skill = registry.getById(call.skillId)
                        if (skill != null) {
                            val res = skill.execute(context, trimmed, call.args)
                            lastMood = res.mood
                            if (res.metadata["spokenExternally"] == "true") spokenExternally = true
                            reports.add(res.replyText)
                        }
                    }

                    if (reports.isNotEmpty()) {
                        val finalOutput = if (reports.size == 1) {
                            reports.first()
                        } else {
                            reports.joinToString("\n\n")
                        }
                        recordTurn(trimmed, finalOutput)
                        return SkillResult(
                            success = true,
                            replyText = finalOutput,
                            mood = lastMood,
                            metadata = if (spokenExternally) mapOf("spokenExternally" to "true") else emptyMap()
                        )
                    }
                }

                is GeminiAgentOutcome.DirectReply -> {
                    recordTurn(trimmed, outcome.text)
                    return SkillResult(
                        success = true,
                        replyText = outcome.text,
                        mood = MascotMood.HAPPY
                    )
                }

                is GeminiAgentOutcome.Error -> {
                    // Nếu có lệnh công việc cục bộ khớp rõ ràng, thực thi ngay lập tức để không gián đoạn việc!
                    val offlineFallback = executeOffline(context, trimmed)
                    if (offlineFallback != null) {
                        recordTurn(trimmed, offlineFallback.replyText)
                        return offlineFallback
                    }
                    if (outcome.message != "NO_API_KEY") {
                        return SkillResult(
                            success = false,
                            replyText = "⚠️ Chưa gọi được Gemini AI: ${outcome.message}",
                            mood = MascotMood.ALERT
                        )
                    }
                }
            }
        }

        // 2. Xử lý công việc ngoại tuyến chính xác (khi chưa nhập API Key)
        val offlineResult = executeOffline(context, trimmed)
        if (offlineResult != null) {
            recordTurn(trimmed, offlineResult.replyText)
            return offlineResult
        }

        val guide = "Chưa kết nối Gemini AI nên chỉ chạy được các lệnh trực tiếp (Thêm việc, Danh sách việc, Đặt lịch họp, Nhắc việc, Ghi chú, Pomodoro, Mở app, Đèn pin). Hãy mở tab 'Cài đặt' dán Gemini API Key (AIzaSy...) để xử lý mọi yêu cầu công việc phức tạp."
        recordTurn(trimmed, guide)
        return SkillResult(false, guide, MascotMood.ALERT)
    }

    /**
     * Tạo bản báo cáo công việc ngắn gọn theo thời gian thực (chỉ chạy khi người dùng yêu cầu hoặc bật nhắc việc chủ động).
     */
    fun buildWorkBriefing(): String {
        val viLocale = Locale("vi", "VN")
        val timeStr = SimpleDateFormat("HH:mm", viLocale).format(Date())
        val pending = tasksProvider().filter { !it.done }
        return if (pending.isEmpty()) {
            "Bây giờ là $timeStr. Bảng công việc đang trống, bạn muốn lên danh sách đầu việc ưu tiên cho hôm nay không?"
        } else {
            val topTask = pending.first()
            "Bây giờ là $timeStr. Bạn đang có ${pending.size} việc cần xử lý, ưu tiên nhất là: \"${topTask.title}\". Bạn muốn bắt đầu phiên tập trung hay xử lý việc này ngay?"
        }
    }

    private suspend fun executeOffline(context: Context, input: String): SkillResult? {
        val matchedSkill = registry.matchByText(input)
        if (matchedSkill != null) {
            return matchedSkill.execute(context, input)
        }

        val lower = input.lowercase()
        val viLocale = Locale("vi", "VN")
        return when {
            lower.contains("mấy giờ") || lower.contains("giờ rồi") || lower.contains("ngày mấy") -> {
                val nowStr = SimpleDateFormat("HH:mm, EEEE dd/MM/yyyy", viLocale).format(Date())
                SkillResult(true, "Hiện tại là $nowStr.", MascotMood.IDLE)
            }
            lower == "xin chào" || lower == "chào" || lower == "hello" -> {
                SkillResult(true, buildWorkBriefing(), MascotMood.HAPPY)
            }
            else -> null
        }
    }

    private fun recordTurn(userText: String, assistantReply: String) {
        recentHistory.add(MemoryTurn(isUser = true, text = userText))
        recentHistory.add(MemoryTurn(isUser = false, text = assistantReply))
        while (recentHistory.size > 12) {
            recentHistory.removeAt(0)
        }
    }

    suspend fun handleRemoteCommand(
        context: Context,
        command: MascotCommand,
        currentDeviceId: String
    ): MascotCommandAck {
        if (System.currentTimeMillis() > command.expiresAtEpochMs) {
            return MascotCommandAck(
                commandId = command.commandId,
                fromDeviceId = currentDeviceId,
                status = CommandStatus.FAILED,
                message = "Lệnh đã hết hạn."
            )
        }

        val skill = registry.getById(command.skillId)
            ?: return MascotCommandAck(
                commandId = command.commandId,
                fromDeviceId = currentDeviceId,
                status = CommandStatus.FAILED,
                message = "Chưa hỗ trợ kỹ năng '${command.skillId}'."
            )

        val result = skill.execute(
            context = context,
            rawInput = command.payload["reason"].orEmpty(),
            params = command.payload
        )

        val ackStatus = when (result.metadata["mode"]) {
            "PROMPTED_ONE_TAP" -> CommandStatus.PROMPTED_ONE_TAP
            else -> if (result.success) CommandStatus.SUCCESS else CommandStatus.FAILED
        }

        return MascotCommandAck(
            commandId = command.commandId,
            fromDeviceId = currentDeviceId,
            status = ackStatus,
            message = result.replyText,
            data = result.metadata
        )
    }
}
