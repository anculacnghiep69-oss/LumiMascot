package com.lumimascot.app.skills

import android.content.Context
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.data.LumiPreferences
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.model.MascotStateBus
import com.lumimascot.app.model.TaskPriority
import com.lumimascot.app.model.WorkTask

/**
 * Kỹ năng Quản lý Công việc (Task / Todo Manager) có cấu trúc:
 * Thêm đầu việc mới (kèm mức ưu tiên & hạn chót), liệt kê việc tồn đọng, đánh dấu hoàn thành hoặc dọn việc đã xong.
 */
class WorkTaskSkill(
    private val prefs: LumiPreferences,
    private val onTasksChanged: (List<WorkTask>) -> Unit
) : MascotSkill {

    override val id: String = "work.task.manage"
    override val displayName: String = "Quản lý Đầu việc"
    override val description: String = "Quản lý danh sách công việc cần làm (To-do): thêm việc mới kèm độ ưu tiên (HIGH/MEDIUM/NORMAL) và hạn hoàn thành, xem danh sách việc chưa xong, đánh dấu hoàn thành việc, hoặc xóa các việc đã xong."
    override val keywords: List<String> = listOf(
        "thêm việc", "thêm công việc", "giao việc", "cần làm", "danh sách việc",
        "việc hôm nay", "còn việc gì", "xong việc", "hoàn thành việc", "xóa việc đã xong", "todo"
    )
    override val parameterSchema: Map<String, String> = mapOf(
        "action" to "'add' (thêm việc mới), 'list' (liệt kê các việc cần làm), 'complete' (đánh dấu xong 1 việc), hoặc 'clear_done' (xóa các việc đã hoàn thành)",
        "title" to "Tên công việc cần thêm (khi action='add') hoặc từ khóa/số thứ tự công việc cần đánh dấu xong (khi action='complete')",
        "priority" to "Mức ưu tiên khi thêm việc: 'HIGH' (khẩn cấp), 'MEDIUM' (quan trọng), hoặc 'NORMAL' (thường)",
        "due" to "Thời hạn hoặc khung giờ hoàn thành nếu có (ví dụ: '15:00 hôm nay', 'Thứ 3', 'Tối nay')"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val lower = rawInput.lowercase()
        val action = params["action"]?.lowercase()?.takeIf { it.isNotBlank() } ?: when {
            lower.contains("xóa việc đã xong") || lower.contains("dọn việc") -> "clear_done"
            lower.contains("hoàn thành") || lower.contains("xong việc") || lower.startsWith("xong ") -> "complete"
            lower.contains("danh sách việc") || lower.contains("còn việc gì") || lower.contains("việc hôm nay") || lower.contains("xem việc") -> "list"
            else -> "add"
        }

        return when (action) {
            "list" -> {
                val all = prefs.getTasks()
                val pending = all.filter { !it.done }
                syncBus(all)
                if (pending.isEmpty()) {
                    SkillResult(
                        success = true,
                        replyText = "✅ Hiện tại bạn không còn đầu việc nào tồn đọng. Bạn có thể nói \"Thêm việc: Gửi báo giá lúc 15h\" để tạo việc mới.",
                        mood = MascotMood.HAPPY
                    )
                } else {
                    val lines = pending.take(8).mapIndexed { idx, t ->
                        val duePart = if (t.dueLabel.isNotBlank()) " (Hạn: ${t.dueLabel})" else ""
                        "${idx + 1}. ${t.priority.badge} ${t.title}$duePart"
                    }.joinToString("\n")
                    SkillResult(
                        success = true,
                        replyText = "📋 Bạn đang có ${pending.size} đầu việc cần xử lý:\n$lines",
                        mood = MascotMood.WORKING
                    )
                }
            }

            "complete" -> {
                val query = params["title"]?.takeIf { it.isNotBlank() }
                    ?: rawInput.replace(Regex("""^(đánh dấu\s+)?(hoàn thành việc|hoàn thành|xong việc|đã xong|xong)\s*:?\s*""", RegexOption.IGNORE_CASE), "").trim()
                val completed = prefs.completeTaskByKeyword(query)
                val updated = prefs.getTasks()
                syncBus(updated)
                if (completed != null) {
                    val left = updated.count { !it.done }
                    SkillResult(
                        success = true,
                        replyText = "✅ Đã đánh dấu hoàn thành: \"${completed.title}\". Còn lại $left việc chưa xong.",
                        mood = MascotMood.HAPPY
                    )
                } else {
                    SkillResult(
                        success = false,
                        replyText = "Không tìm thấy đầu việc nào khớp với \"$query\" trong danh sách đang chờ.",
                        mood = MascotMood.ALERT
                    )
                }
            }

            "clear_done" -> {
                val remaining = prefs.deleteCompletedTasks()
                syncBus(remaining)
                SkillResult(
                    success = true,
                    replyText = "🧹 Đã dọn sạch các công việc đã hoàn thành. Còn ${remaining.size} việc đang chờ xử lý.",
                    mood = MascotMood.HAPPY
                )
            }

            else -> {
                val title = params["title"]?.takeIf { it.isNotBlank() }
                    ?: rawInput.replace(
                        Regex("""^(thêm công việc|thêm việc|giao việc|tạo việc|việc cần làm|cần làm)\s*:?\s*""", RegexOption.IGNORE_CASE),
                        ""
                    ).trim()

                if (title.isBlank()) {
                    return SkillResult(
                        success = false,
                        replyText = "Vui lòng nêu rõ tên công việc cần thêm, ví dụ: \"Thêm việc duyệt hợp đồng trước 16h\".",
                        mood = MascotMood.IDLE
                    )
                }

                val prioParam = params["priority"]?.uppercase().orEmpty()
                val priority = when {
                    prioParam == "HIGH" || lower.contains("khẩn") || lower.contains("gấp") -> TaskPriority.HIGH
                    prioParam == "MEDIUM" || lower.contains("quan trọng") -> TaskPriority.MEDIUM
                    else -> TaskPriority.NORMAL
                }
                val due = params["due"].orEmpty().trim()
                val created = prefs.addTask(title = title, priority = priority, dueLabel = due)
                val updated = prefs.getTasks()
                syncBus(updated)

                val dueText = if (created.dueLabel.isNotBlank()) " (Hạn: ${created.dueLabel})" else ""
                SkillResult(
                    success = true,
                    replyText = "📌 Đã thêm vào bảng công việc: ${created.priority.badge} \"${created.title}\"$dueText.",
                    mood = MascotMood.HAPPY
                )
            }
        }
    }

    private fun syncBus(tasks: List<WorkTask>) {
        MascotStateBus.setPendingTasksCount(tasks.count { !it.done })
        onTasksChanged(tasks)
    }
}
