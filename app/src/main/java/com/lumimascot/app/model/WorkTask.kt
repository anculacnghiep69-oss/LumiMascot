package com.lumimascot.app.model

import org.json.JSONObject
import java.util.UUID

enum class TaskPriority(val labelVi: String, val badge: String) {
    HIGH("Khẩn cấp", "🔴"),
    MEDIUM("Quan trọng", "🟡"),
    NORMAL("Thường", "🔵")
}

/**
 * Công việc thực tế của người dùng có độ ưu tiên, hạn hoàn thành và trạng thái.
 */
data class WorkTask(
    val id: String = UUID.randomUUID().toString().take(8),
    val title: String,
    val priority: TaskPriority = TaskPriority.NORMAL,
    val dueLabel: String = "",
    val done: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("priority", priority.name)
        .put("dueLabel", dueLabel)
        .put("done", done)
        .put("createdAtMs", createdAtMs)

    companion object {
        fun fromJson(obj: JSONObject): WorkTask {
            val prio = runCatching {
                TaskPriority.valueOf(obj.optString("priority", "NORMAL"))
            }.getOrDefault(TaskPriority.NORMAL)
            return WorkTask(
                id = obj.optString("id", UUID.randomUUID().toString().take(8)),
                title = obj.optString("title", ""),
                priority = prio,
                dueLabel = obj.optString("dueLabel", ""),
                done = obj.optBoolean("done", false),
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
            )
        }
    }
}
