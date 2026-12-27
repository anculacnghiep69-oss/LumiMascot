package com.lumimascot.app.data

import android.content.Context
import com.lumimascot.app.model.FamilyRole
import org.json.JSONArray

/**
 * Lưu cấu hình cục bộ, trí nhớ ghi chú và chỉ số thân thiết của Lumi.
 * Dữ liệu chỉ lưu trên thiết bị người dùng, không hardcode bí mật trong mã nguồn.
 */
class LumiPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("lumi_mascot_prefs", Context.MODE_PRIVATE)

    var geminiApiKey: String
        get() = prefs.getString(KEY_GEMINI_API, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_GEMINI_API, value.trim()).apply()

    var voiceReplyEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_ENABLED, value).apply()

    var backendUrl: String
        get() = prefs.getString(KEY_BACKEND_URL, "http://10.0.2.2:8080").orEmpty()
        set(value) = prefs.edit().putString(KEY_BACKEND_URL, value.trim().trimEnd('/')).apply()

    var familyId: String
        get() = prefs.getString(KEY_FAMILY_ID, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_FAMILY_ID, value.trim()).apply()

    var inviteCode: String
        get() = prefs.getString(KEY_INVITE_CODE, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_INVITE_CODE, value.trim().uppercase()).apply()

    var deviceId: String
        get() = prefs.getString(KEY_DEVICE_ID, "dev_parent_01").orEmpty()
        set(value) = prefs.edit().putString(KEY_DEVICE_ID, value.trim()).apply()

    var targetChildDeviceId: String
        get() = prefs.getString(KEY_CHILD_DEVICE_ID, "dev_child_01").orEmpty()
        set(value) = prefs.edit().putString(KEY_CHILD_DEVICE_ID, value.trim()).apply()

    var role: FamilyRole
        get() = if (prefs.getString(KEY_ROLE, "PARENT") == "CHILD") FamilyRole.CHILD else FamilyRole.PARENT
        set(value) = prefs.edit().putString(KEY_ROLE, value.name).apply()

    var affectionScore: Int
        get() = prefs.getInt(KEY_AFFECTION, 10)
        set(value) = prefs.edit().putInt(KEY_AFFECTION, value).apply()

    var suitStyleName: String
        get() = prefs.getString(KEY_SUIT_STYLE, "NAVY_EXECUTIVE").orEmpty()
        set(value) = prefs.edit().putString(KEY_SUIT_STYLE, value).apply()

    var autoReadNotifications: Boolean
        get() = prefs.getBoolean(KEY_AUTO_READ_NOTIF, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_READ_NOTIF, value).apply()

    var renderModeName: String
        get() = prefs.getString(KEY_RENDER_MODE, "PIXAR_3D").orEmpty()
        set(value) = prefs.edit().putString(KEY_RENDER_MODE, value).apply()

    var scamShieldEnabled: Boolean
        get() = prefs.getBoolean(KEY_SCAM_SHIELD, true)
        set(value) = prefs.edit().putBoolean(KEY_SCAM_SHIELD, value).apply()

    var sixthSenseEnabled: Boolean
        get() = prefs.getBoolean(KEY_SIXTH_SENSE, true)
        set(value) = prefs.edit().putBoolean(KEY_SIXTH_SENSE, value).apply()

    fun getNotes(): List<String> {
        val raw = prefs.getString(KEY_NOTES, "[]").orEmpty()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addNote(note: String): List<String> {
        val updated = (listOf(note.trim()) + getNotes()).take(30)
        saveNotes(updated)
        return updated
    }

    fun clearNotes() {
        saveNotes(emptyList())
    }

    fun getTimeCapsules(): List<String> {
        val raw = prefs.getString(KEY_TIME_CAPSULES, "[]").orEmpty()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addTimeCapsule(entry: String): List<String> {
        val updated = (listOf(entry.trim()) + getTimeCapsules()).take(50)
        val arr = JSONArray()
        updated.forEach { arr.put(it) }
        prefs.edit().putString(KEY_TIME_CAPSULES, arr.toString()).apply()
        return updated
    }

    private fun saveNotes(notes: List<String>) {
        val arr = JSONArray()
        notes.forEach { arr.put(it) }
        prefs.edit().putString(KEY_NOTES, arr.toString()).apply()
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
        private const val KEY_NOTES = "saved_notes_json"
        private const val KEY_TIME_CAPSULES = "time_capsules_json"
    }
}
