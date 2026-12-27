package com.lumimascot.app.brain

import android.content.Context
import com.lumimascot.app.model.CommandStatus
import com.lumimascot.app.model.MascotCommand
import com.lumimascot.app.model.MascotCommandAck
import com.lumimascot.app.model.MascotMood
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Bộ Não Tự Chủ Đa Bước + Trí Tuệ Hội Thoại 2 Chiều Chủ Động (v0.6):
 * - Ghi nhớ mạch hội thoại nhiều lượt liên tiếp
 * - Chủ động đặt câu hỏi phản hồi sâu sắc đúng chất trợ lý trí tuệ
 * - Tự chủ khởi xướng cuộc trò chuyện dựa trên thời gian, ký ức, ghi chú và cảm biến
 */
class MascotBrain(
    val registry: SkillRegistry,
    private val geminiClient: GeminiClient? = null,
    private val notesProvider: () -> List<String> = { emptyList() },
    private val personalMemoriesProvider: () -> List<String> = { emptyList() },
    private val onLearnedPersonalMemory: (String) -> Unit = {}
) {
    private val recentHistory = mutableListOf<MemoryTurn>()
    private val recentProactiveStarters = mutableListOf<String>()

    suspend fun handleUserInput(context: Context, userText: String): SkillResult {
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) {
            return SkillResult(
                success = true,
                replyText = "Dạ sếp! Em đang ngồi tại bàn làm việc chờ nghe chuyện từ sếp nè. Hôm nay có việc gì quan trọng nhất sếp muốn giải quyết trước?",
                mood = MascotMood.HAPPY
            )
        }

        val lower = trimmed.lowercase()
        if (lower.contains("dừng nói chuyện") || lower.contains("tạm nghỉ") || lower.contains("dừng đàm thoại") || lower.contains("im lặng chút")) {
            val bye = "Dạ vâng thưa sếp! Em tạm dừng đàm thoại để sếp tập trung nhé, khi nào cần cứ gọi em ạ."
            recordTurn(trimmed, bye)
            return SkillResult(
                success = true,
                replyText = bye,
                mood = MascotMood.IDLE,
                metadata = mapOf("stopLiveDialogue" to "true")
            )
        }

        // 1. Bộ Não Tự Chủ Đa Bước + Hội thoại 2 chiều qua Gemini AI
        if (geminiClient != null) {
            val planResult = geminiClient.planAutonomousGoal(
                userText = trimmed,
                skills = registry.listAll(),
                personalMemories = personalMemoriesProvider(),
                savedNotes = notesProvider(),
                recentHistory = recentHistory
            )

            if (planResult.isSuccess) {
                val planJson = planResult.getOrThrow()
                val newMem = planJson.optString("newMemory", "").trim()
                val memoryNotice = if (newMem.isNotBlank()) {
                    onLearnedPersonalMemory(newMem)
                    "\n🧠 Đã tự học vào hồ sơ ký ức: \"$newMem\""
                } else {
                    ""
                }

                val stepsArray = planJson.optJSONArray("steps")
                val finalSummary = planJson.optString("finalSummary", "").trim()

                if (stepsArray != null && stepsArray.length() > 0) {
                    val stepReports = mutableListOf<String>()
                    var lastMood = MascotMood.HAPPY
                    var spokenExternally = false
                    val count = stepsArray.length().coerceAtMost(4)

                    for (i in 0 until count) {
                        val stepObj = stepsArray.getJSONObject(i)
                        val skillId = stepObj.optString("skillId")
                        val paramsObj = stepObj.optJSONObject("params")
                        val paramsMap = mutableMapOf<String, String>()
                        if (paramsObj != null) {
                            val keys = paramsObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                paramsMap[k] = paramsObj.opt(k)?.toString().orEmpty()
                            }
                        }
                        val skill = registry.getById(skillId)
                        if (skill != null) {
                            val res = skill.execute(context, trimmed, paramsMap)
                            lastMood = res.mood
                            if (res.metadata["spokenExternally"] == "true") spokenExternally = true
                            val prefix = if (count > 1) "✅ Bước ${i + 1} (${skill.displayName}): " else ""
                            stepReports.add("$prefix${res.replyText}")
                        }
                    }

                    if (stepReports.isNotEmpty()) {
                        val combined = if (count > 1) {
                            buildString {
                                append("⚡ Kế hoạch tự chủ ($count bước):\n")
                                append(stepReports.joinToString("\n"))
                                if (finalSummary.isNotBlank()) append("\n\n🎩 $finalSummary")
                                append(memoryNotice)
                            }
                        } else {
                            val followUp = if (finalSummary.isNotBlank() && !spokenExternally) "\n\n🎩 $finalSummary" else ""
                            "${stepReports.first()}$followUp$memoryNotice"
                        }
                        recordTurn(trimmed, combined)
                        return SkillResult(
                            success = true,
                            replyText = combined,
                            mood = lastMood,
                            metadata = if (spokenExternally) mapOf("spokenExternally" to "true") else emptyMap()
                        )
                    }
                }

                if (finalSummary.isNotBlank()) {
                    val reply = "$finalSummary$memoryNotice"
                    recordTurn(trimmed, reply)
                    return SkillResult(true, reply, MascotMood.HAPPY)
                }
            } else {
                val errMsg = planResult.exceptionOrNull()?.message.orEmpty()
                if (errMsg != "NO_API_KEY") {
                    val fallback = executeOffline(context, trimmed)
                    if (fallback != null) {
                        recordTurn(trimmed, fallback.replyText)
                        return fallback
                    }
                    return SkillResult(
                        success = false,
                        replyText = "Tạm thời chưa kết nối được Gemini ($errMsg). Sếp kiểm tra lại API Key trong tab 'AI & Gia đình' nhé!",
                        mood = MascotMood.ALERT
                    )
                }
            }
        }

        // 2. Chế độ xử lý ngoại tuyến thông minh (vẫn hỏi lại 2 chiều!)
        val offlineResult = executeOffline(context, trimmed)
        if (offlineResult != null) {
            recordTurn(trimmed, offlineResult.replyText)
            return offlineResult
        }

        val reply = "Em nghe rõ sếp nói: \"$trimmed\". Sếp muốn em ghi nhớ điều này, tìm kiếm thêm thông tin, hay thảo luận sâu hơn với não bộ Gemini AI nào?"
        recordTurn(trimmed, reply)
        return SkillResult(true, reply, MascotMood.HAPPY)
    }

    /**
     * Lumi CHỦ ĐỘNG nghĩ ra một câu hỏi/lời bắt chuyện thông minh để hỏi ngược lại sếp!
     */
    suspend fun generateProactiveStarter(
        ambientLux: Float,
        batteryTempC: Float
    ): String {
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val period = when (hour) {
            in 5..10 -> "Buổi sáng ($hour giờ)"
            in 11..13 -> "Buổi trưa ($hour giờ)"
            in 14..17 -> "Buổi chiều ($hour giờ)"
            in 18..21 -> "Buổi tối ($hour giờ)"
            else -> "Đêm khuya ($hour giờ)"
        }

        val notes = notesProvider()
        val memories = personalMemoriesProvider()

        if (geminiClient != null) {
            val aiStarter = geminiClient.generateProactiveQuestion(
                timeContext = period,
                personalMemories = memories,
                savedNotes = notes,
                recentHistory = recentHistory,
                previousStarters = recentProactiveStarters,
                ambientLux = ambientLux,
                batteryTempC = batteryTempC
            )
            if (aiStarter.isSuccess) {
                val question = aiStarter.getOrThrow().trim()
                if (question.isNotBlank()) {
                    recordProactive(question)
                    return question
                }
            }
        }

        // Kho câu hỏi chủ động thông minh ngoại tuyến theo ngữ cảnh thời gian + ghi chú + ký ức
        val candidates = mutableListOf<String>()
        if (notes.isNotEmpty()) {
            val latestNote = notes.first().take(60)
            candidates.add("Sếp ơi, lúc trước sếp có ghi chú \"$latestNote\" — việc này tiến triển tới đâu rồi, có cần em nhắc lịch giúp không ạ?")
        }
        if (memories.isEmpty()) {
            candidates.add("À sếp ơi, em muốn hiểu sếp hơn để hỗ trợ chuẩn gu — sếp thích em gọi sếp bằng tên gì và lĩnh vực sếp đang quan tâm nhất tuần này là gì ạ?")
        }
        when (hour) {
            in 5..10 -> {
                candidates.add("Chào buổi sáng sếp! Hôm nay có 1 đầu việc nào quan trọng nhất mà sếp muốn em giúp giải quyết gọn trong sáng nay không?")
                candidates.add("Sếp đã uống cà phê hay ăn sáng chưa ạ? Nếu cần em soạn lịch trình ưu tiên cho hôm nay thì cứ nói với em nhé!")
            }
            in 11..13 -> {
                candidates.add("Đến giờ trưa rồi sếp ơi! Sáng nay công việc có suôn sẻ không, trưa nay sếp định ăn món gì để em gợi ý giúp nè?")
            }
            in 14..17 -> {
                candidates.add("Buổi chiều dễ hụt năng lượng lắm đó sếp! Sếp có muốn em bật phiên tập trung 25 phút hay trò chuyện chút cho tỉnh táo không?")
            }
            in 18..21 -> {
                candidates.add("Tối rồi sếp ơi, hôm nay có chuyện gì vui hoặc đáng nhớ không kể em nghe với? Em đang sẵn sàng lắng nghe đây!")
                candidates.add("Buổi tối bên gia đình thế nào rồi sếp? Có cần em kiểm tra định vị máy con hay gợi ý trò chơi đố vui cho bé tối nay không ạ?")
            }
            else -> {
                candidates.add("Khuya rồi mà sếp vẫn còn thức thế! Đang còn việc gấp cần em phụ gánh hay sếp khó ngủ cần tâm sự chút không?")
            }
        }
        if (ambientLux < 15f) {
            candidates.add("Xung quanh sếp đang khá tối rồi nè, sếp nhớ bảo vệ mắt nhé! Sếp có muốn em bật đèn pin hay chuyển sang nói chuyện rảnh tay không?")
        }

        val fresh = candidates.filterNot { it in recentProactiveStarters }
        val chosen = (fresh.ifEmpty { candidates }).random()
        recordProactive(chosen)
        return chosen
    }

    private fun recordProactive(question: String) {
        recentProactiveStarters.add(question)
        while (recentProactiveStarters.size > 8) recentProactiveStarters.removeAt(0)
        recentHistory.add(MemoryTurn(isUser = false, text = question))
        while (recentHistory.size > 12) recentHistory.removeAt(0)
    }

    private suspend fun executeOffline(context: Context, input: String): SkillResult? {
        val matchedSkill = registry.matchByText(input)
        if (matchedSkill != null) {
            return matchedSkill.execute(context, input)
        }

        val lower = input.lowercase()
        val viLocale = Locale("vi", "VN")
        return when {
            lower.contains("mấy giờ") || lower.contains("giờ rồi") -> {
                val timeStr = SimpleDateFormat("HH:mm", viLocale).format(Date())
                SkillResult(true, "Bây giờ là $timeStr thưa sếp! Sếp có lịch hẹn nào sắp tới cần em đặt nhắc không ạ?", MascotMood.HAPPY)
            }
            lower.contains("hôm nay") && (lower.contains("ngày") || lower.contains("thứ")) -> {
                val dateStr = SimpleDateFormat("EEEE, 'ngày' dd/MM/yyyy", viLocale).format(Date())
                SkillResult(true, "Hôm nay là $dateStr. Sếp đã có kế hoạch gì đặc biệt cho hôm nay chưa?", MascotMood.HAPPY)
            }
            lower.contains("xin chào") || lower == "chào" || lower.contains("hello") || lower.contains("chào lumi") -> {
                SkillResult(true, "Chào sếp! Em nhớ sếp quá nè! Hôm nay tâm trạng sếp thế nào, có việc gì muốn em xử lý trước không ạ?", MascotMood.HAPPY)
            }
            lower.contains("cảm ơn") || lower.contains("tuyệt quá") || lower.contains("giỏi quá") -> {
                SkillResult(true, "Hehe cảm ơn sếp khen nha! Tiếp theo sếp muốn em hỗ trợ việc gì nữa nào?", MascotMood.HAPPY)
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
                message = "Lệnh đã hết hạn nên linh vật bỏ qua để đảm bảo an toàn."
            )
        }

        val skill = registry.getById(command.skillId)
            ?: return MascotCommandAck(
                commandId = command.commandId,
                fromDeviceId = currentDeviceId,
                status = CommandStatus.FAILED,
                message = "Linh vật chưa cài đặt kỹ năng '${command.skillId}'."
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
