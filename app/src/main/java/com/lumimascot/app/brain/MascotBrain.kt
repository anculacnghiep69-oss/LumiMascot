package com.lumimascot.app.brain

import android.content.Context
import com.lumimascot.app.model.CommandStatus
import com.lumimascot.app.model.MascotCommand
import com.lumimascot.app.model.MascotCommandAck
import com.lumimascot.app.model.MascotMood
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Bộ Não Tự Chủ Đa Bước (Autonomous Multi-Step AI Agent Brain — v0.5):
 * 1. Khi đã kết nối Gemini API Key:
 *    - Tự động lập kế hoạch nhiều bước (tối đa 4 hành động liên hoàn trong 1 câu lệnh duy nhất!)
 *    - Tự trích xuất & lưu ký ức cá nhân dài hạn về sếp & gia đình (Auto-Memory Learning)
 *    - Thực thi lần lượt các kỹ năng và tổng hợp kết quả thông minh
 * 2. Khi ngoại tuyến / chưa nhập Key:
 *    - Chạy bộ định tuyến kỹ năng cục bộ siêu nhanh.
 */
class MascotBrain(
    val registry: SkillRegistry,
    private val geminiClient: GeminiClient? = null,
    private val notesProvider: () -> List<String> = { emptyList() },
    private val personalMemoriesProvider: () -> List<String> = { emptyList() },
    private val onLearnedPersonalMemory: (String) -> Unit = {}
) {
    private val recentHistory = mutableListOf<MemoryTurn>()

    suspend fun handleUserInput(context: Context, userText: String): SkillResult {
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) {
            return SkillResult(
                success = true,
                replyText = "Dạ sếp! Em đang ngồi tại bàn làm việc chờ lệnh. Sếp có thể giao cả chuỗi nhiệm vụ phức tạp trong 1 câu nói nhé!",
                mood = MascotMood.HAPPY
            )
        }

        // 1. Bộ Não Tự Chủ Đa Bước qua Gemini AI (khi có API Key)
        if (geminiClient != null) {
            val planResult = geminiClient.planAutonomousGoal(
                userText = trimmed,
                skills = registry.listAll(),
                personalMemories = personalMemoriesProvider(),
                savedNotes = notesProvider()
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
                            "${stepReports.first()}$memoryNotice"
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
                // Nếu lỗi không phải do thiếu key thì thử Fallback sang Function Calling chuẩn hoặc offline
                val errMsg = planResult.exceptionOrNull()?.message.orEmpty()
                if (errMsg != "NO_API_KEY") {
                    val fallback = executeOffline(context, trimmed)
                    if (fallback != null) {
                        recordTurn(trimmed, fallback.replyText)
                        return fallback
                    }
                    return SkillResult(
                        success = false,
                        replyText = "Tạm thời chưa kết nối được Gemini ($errMsg). Sếp kiểm tra lại API Key trong tab 'Gia đình & AI' hoặc dùng các lệnh cục bộ nhé!",
                        mood = MascotMood.ALERT
                    )
                }
            }
        }

        // 2. Chế độ xử lý ngoại tuyến thông minh
        val offlineResult = executeOffline(context, trimmed)
        if (offlineResult != null) {
            recordTurn(trimmed, offlineResult.replyText)
            return offlineResult
        }

        val reply = "Em nghe sếp nói: \"$trimmed\". Sếp nhập & kiểm tra Gemini API Key ở tab 'Gia đình & AI' để mở khóa Bộ Não Tự Chủ đa bước, Phiên dịch Cabin 2 chiều, Thư ký Họp AI và Soạn thảo tự động nhé!"
        recordTurn(trimmed, reply)
        return SkillResult(true, reply, MascotMood.IDLE)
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
                SkillResult(true, "Bây giờ là $timeStr thưa sếp!", MascotMood.HAPPY)
            }
            lower.contains("hôm nay") && (lower.contains("ngày") || lower.contains("thứ")) -> {
                val dateStr = SimpleDateFormat("EEEE, 'ngày' dd/MM/yyyy", viLocale).format(Date())
                SkillResult(true, "Hôm nay là $dateStr.", MascotMood.HAPPY)
            }
            lower.contains("xin chào") || lower == "chào" || lower.contains("hello") || lower.contains("chào lumi") -> {
                SkillResult(true, "Chào sếp! Em đang ngồi tại bàn làm việc sẵn sàng nhận nhiệm vụ đa bước, phiên dịch cabin, tóm tắt họp và bảo vệ gia đình!", MascotMood.HAPPY)
            }
            lower.contains("cảm ơn") || lower.contains("tuyệt quá") || lower.contains("giỏi quá") -> {
                SkillResult(true, "Cảm ơn sếp! Phục vụ sếp chu đáo là nhiệm vụ số 1 của Lumi 🎩💙", MascotMood.HAPPY)
            }
            else -> null
        }
    }

    private fun recordTurn(userText: String, assistantReply: String) {
        recentHistory.add(MemoryTurn(isUser = true, text = userText))
        recentHistory.add(MemoryTurn(isUser = false, text = assistantReply))
        while (recentHistory.size > 10) {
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
