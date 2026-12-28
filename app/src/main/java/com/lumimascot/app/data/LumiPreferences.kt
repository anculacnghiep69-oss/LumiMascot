package com.lumimascot.app.data

import android.content.Context
import com.lumimascot.app.model.FamilyRole
import com.lumimascot.app.model.TaskPriority
import com.lumimascot.app.model.WorkTask
import org.json.JSONArray

/**
 * Lưu trữ bền vững Công việc (WorkTask), Ghi chú/Biên bản, Hồ sơ cá nhân, Gemini API Key và cài đặt.
 */
class LumiPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("lumi_mascot_prefs", Context.MODE_PRIVATE)

    var geminiApiKey: String
        get() = prefs.getString(KEY_GEMINI_API, "").orEmpty().trim()
        set(value) {
            prefs.edit().putString(KEY_GEMINI_API, value.trim()).commit()
        }

    var voiceReplyEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_VOICE_ENABLED, value).apply()
        }

    var proactiveChatEnabled: Boolean
        get() = prefs.getBoolean(KEY_PROACTIVE_CHAT, false)
        set(value) {
            prefs.edit().putBoolean(KEY_PROACTIVE_CHAT, value).commit()
        }

    var suitStyleName: String
        get() = prefs.getString(KEY_SUIT_STYLE, "NAVY_EXECUTIVE").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_SUIT_STYLE, value).commit()
        }

    var renderModeName: String
        get() = prefs.getString(KEY_RENDER_MODE, "EXECUTIVE_DESK").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_RENDER_MODE, value).commit()
        }

    var voiceEngineModeName: String
        get() = prefs.getString(KEY_VOICE_ENGINE_MODE, "GEMINI_NEURAL").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_VOICE_ENGINE_MODE, value).commit()
        }

    var voicePersonaId: String
        get() = prefs.getString(KEY_VOICE_PERSONA, "Despina").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_VOICE_PERSONA, value).commit()
        }

    var voiceSpeed: Float
        get() = prefs.getFloat(KEY_VOICE_SPEED, 1.0f).coerceIn(0.80f, 1.30f)
        set(value) {
            prefs.edit().putFloat(KEY_VOICE_SPEED, value.coerceIn(0.80f, 1.30f)).commit()
        }

    // Cấu hình kết nối Gia đình (tùy chọn)
    var backendUrl: String
        get() = prefs.getString(KEY_BACKEND_URL, "http://10.0.2.2:8080").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_BACKEND_URL, value.trim().trimEnd('/')).commit()
        }

    var familyId: String
        get() = prefs.getString(KEY_FAMILY_ID, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_FAMILY_ID, value.trim()).commit()
        }

    var inviteCode: String
        get() = prefs.getString(KEY_INVITE_CODE, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_INVITE_CODE, value.trim().uppercase()).commit()
        }

    var deviceId: String
        get() = prefs.getString(KEY_DEVICE_ID, "dev_parent_01").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_DEVICE_ID, value.trim()).commit()
        }

    var targetChildDeviceId: String
        get() = prefs.getString(KEY_CHILD_DEVICE_ID, "dev_child_01").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_CHILD_DEVICE_ID, value.trim()).commit()
        }

    var role: FamilyRole
        get() = if (prefs.getString(KEY_ROLE, "PARENT") == "CHILD") FamilyRole.CHILD else FamilyRole.PARENT
        set(value) {
            prefs.edit().putString(KEY_ROLE, value.name).commit()
        }

    // === QUẢN LÝ DANH SÁCH CÔNG VIỆC (WORK TASKS) ===
    fun getTasks(): List<WorkTask> {
        val raw = prefs.getString(KEY_WORK_TASKS, "[]").orEmpty()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> WorkTask.fromJson(arr.getJSONObject(idx)) }
                .filter { it.title.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveTasks(tasks: List<WorkTask>) {
        val arr = JSONArray()
        tasks.take(100).forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_WORK_TASKS, arr.toString()).commit()
    }

    fun addTask(title: String, priority: TaskPriority = TaskPriority.NORMAL, dueLabel: String = ""): WorkTask {
        val task = WorkTask(
            title = title.trim(),
            priority = priority,
            dueLabel = dueLabel.trim()
        )
        val updated = listOf(task) + getTasks()
        saveTasks(updated)
        return task
    }

    fun toggleTaskDone(taskId: String): List<WorkTask> {
        val updated = getTasks().map {
            if (it.id == taskId) it.copy(done = !it.done) else it
        }
        saveTasks(updated)
        return updated
    }

    fun completeTaskByKeyword(keyword: String): WorkTask? {
        val q = keyword.trim().lowercase()
        if (q.isEmpty()) return null
        val current = getTasks().toMutableList()
        val index = current.indexOfFirst { !it.done && (it.title.lowercase().contains(q) || it.id.equals(q, true)) }
            .let { idx -> if (idx >= 0) idx else q.toIntOrNull()?.minus(1)?.takeIf { it in current.indices } ?: -1 }
        if (index < 0) return null
        val completed = current[index].copy(done = true)
        current[index] = completed
        saveTasks(current)
        return completed
    }

    fun deleteCompletedTasks(): List<WorkTask> {
        val remaining = getTasks().filter { !it.done }
        saveTasks(remaining)
        return remaining
    }

    // === GHI CHÚ & BIÊN BẢN HỌP ===
    fun getNotes(): List<String> = readJsonList(KEY_NOTES)

    fun addNote(note: String): List<String> {
        val updated = (listOf(note.trim()) + getNotes()).distinct().take(50)
        writeJsonList(KEY_NOTES, updated)
        return updated
    }

    fun clearNotes() = writeJsonList(KEY_NOTES, emptyList())

    // === HỒ SƠ CÁ NHÂN / NGỮ CẢNH CÔNG VIỆC ===
    fun getPersonalMemories(): List<String> = readJsonList(KEY_PERSONAL_MEMORIES)

    fun addPersonalMemory(fact: String): List<String> {
        val cleaned = fact.trim()
        if (cleaned.isBlank()) return getPersonalMemories()
        val updated = (listOf(cleaned) + getPersonalMemories()).distinct().take(30)
        writeJsonList(KEY_PERSONAL_MEMORIES, updated)
        return updated
    }

    fun clearPersonalMemories() = writeJsonList(KEY_PERSONAL_MEMORIES, emptyList())

    private fun readJsonList(key: String): List<String> {
        val raw = prefs.getString(key, "[]").orEmpty()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeJsonList(key: String, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString(key, arr.toString()).commit()
    }

    companion object {
        private const val KEY_GEMINI_API = "gemini_api_key"
        private const val KEY_VOICE_ENABLED = "voice_reply_enabled"
        private const val KEY_PROACTIVE_CHAT = "proactive_chat_enabled"
        private const val KEY_SUIT_STYLE = "suit_style"
        private const val KEY_RENDER_MODE = "render_mode"
        private const val KEY_VOICE_ENGINE_MODE = "voice_engine_mode"
        private const val KEY_VOICE_PERSONA = "voice_persona_id"
        private const val KEY_VOICE_SPEED = "voice_speed_rate"
        private const val KEY_BACKEND_URL = "backend_url"
        private const val KEY_FAMILY_ID = "family_id"
        private const val KEY_INVITE_CODE = "invite_code"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_CHILD_DEVICE_ID = "child_device_id"
        private const val KEY_ROLE = "family_role"
        private const val KEY_WORK_TASKS = "work_tasks_json"
        private const val KEY_NOTES = "saved_notes_json"
        private const val KEY_PERSONAL_MEMORIES = "personal_memories_json"
    }
}
