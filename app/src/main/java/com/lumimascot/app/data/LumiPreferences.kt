package com.lumimascot.app.data

import android.content.Context
import com.lumimascot.app.model.FamilyRole
import org.json.JSONArray

/**
 * Lưu cấu hình cục bộ bằng commit() đồng bộ để đảm bảo Gemini API Key,
 * trí nhớ tự học về người dùng và cài đặt không bao giờ bị mất khi thoát app.
 */
class LumiPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("lumi_mascot_prefs", Context.MODE_PRIVATE)

    var geminiApiKey: String
        get() = prefs.getString(KEY_GEMINI_API, "").orEmpty().trim()
        set(value) {
            // Dùng commit() ghi ngay xuống bộ nhớ để chắc chắn lưu thành công tức thì
            prefs.edit().putString(KEY_GEMINI_API, value.trim()).commit()
        }

    var voiceReplyEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_VOICE_ENABLED, value).apply()
        }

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

    var affectionScore: Int
        get() = prefs.getInt(KEY_AFFECTION, 10)
        set(value) {
            prefs.edit().putInt(KEY_AFFECTION, value).apply()
        }

    var suitStyleName: String
        get() = prefs.getString(KEY_SUIT_STYLE, "NAVY_EXECUTIVE").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_SUIT_STYLE, value).commit()
        }

    var autoReadNotifications: Boolean
        get() = prefs.getBoolean(KEY_AUTO_READ_NOTIF, false)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_READ_NOTIF, value).commit()
        }

    var renderModeName: String
        get() = prefs.getString(KEY_RENDER_MODE, "EXECUTIVE_DESK").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_RENDER_MODE, value).commit()
        }

    var scamShieldEnabled: Boolean
        get() = prefs.getBoolean(KEY_SCAM_SHIELD, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SCAM_SHIELD, value).commit()
        }

    var sixthSenseEnabled: Boolean
        get() = prefs.getBoolean(KEY_SIXTH_SENSE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SIXTH_SENSE, value).commit()
        }

    var clapFinderEnabled: Boolean
        get() = prefs.getBoolean(KEY_CLAP_FINDER, false)
        set(value) {
            prefs.edit().putBoolean(KEY_CLAP_FINDER, value).commit()
        }

    var proactiveChatEnabled: Boolean
        get() = prefs.getBoolean(KEY_PROACTIVE_CHAT, true)
        set(value) {
            prefs.edit().putBoolean(KEY_PROACTIVE_CHAT, value).commit()
        }

    var interpreterTargetLang: String
        get() = prefs.getString(KEY_INTERPRETER_LANG, "en").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_INTERPRETER_LANG, value).commit()
        }

    fun getNotes(): List<String> = readJsonList(KEY_NOTES)

    fun addNote(note: String): List<String> {
        val updated = (listOf(note.trim()) + getNotes()).distinct().take(40)
        writeJsonList(KEY_NOTES, updated)
        return updated
    }

    fun clearNotes() = writeJsonList(KEY_NOTES, emptyList())

    /**
     * Hồ sơ trí nhớ dài hạn tự học về sếp & gia đình (tên, sở thích, con cái, thói quen).
     */
    fun getPersonalMemories(): List<String> = readJsonList(KEY_PERSONAL_MEMORIES)

    fun addPersonalMemory(fact: String): List<String> {
        val cleaned = fact.trim()
        if (cleaned.isBlank()) return getPersonalMemories()
        val updated = (listOf(cleaned) + getPersonalMemories()).distinct().take(30)
        writeJsonList(KEY_PERSONAL_MEMORIES, updated)
        return updated
    }

    fun clearPersonalMemories() = writeJsonList(KEY_PERSONAL_MEMORIES, emptyList())

    fun getTimeCapsules(): List<String> = readJsonList(KEY_TIME_CAPSULES)

    fun addTimeCapsule(entry: String): List<String> {
        val updated = (listOf(entry.trim()) + getTimeCapsules()).take(50)
        writeJsonList(KEY_TIME_CAPSULES, updated)
        return updated
    }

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
        private const val KEY_BACKEND_URL = "backend_url"
        private const val KEY_FAMILY_ID = "family_id"
        private const val KEY_INVITE_CODE = "invite_code"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_CHILD_DEVICE_ID = "child_device_id"
        private const val KEY_ROLE = "family_role"
        private const val KEY_AFFECTION = "affection_score"
        private const val KEY_SUIT_STYLE = "suit_style"
        private const val KEY_RENDER_MODE = "render_mode"
        private const val KEY_AUTO_READ_NOTIF = "auto_read_notif"
        private const val KEY_SCAM_SHIELD = "scam_shield_enabled"
        private const val KEY_SIXTH_SENSE = "sixth_sense_enabled"
        private const val KEY_CLAP_FINDER = "clap_finder_enabled"
        private const val KEY_PROACTIVE_CHAT = "proactive_chat_enabled"
        private const val KEY_INTERPRETER_LANG = "interpreter_lang"
        private const val KEY_NOTES = "saved_notes_json"
        private const val KEY_PERSONAL_MEMORIES = "personal_memories_json"
        private const val KEY_TIME_CAPSULES = "time_capsules_json"
    }
}
