package com.lumimascot.app.data

import android.content.Context
import com.lumimascot.app.model.FamilyRole

/**
 * Lưu cấu hình cục bộ (Gemini API Key, địa chỉ Family Relay Server, thông tin thiết bị).
 * API Key chỉ lưu trên thiết bị người dùng, không hardcode trong mã nguồn.
 */
class LumiPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("lumi_mascot_prefs", Context.MODE_PRIVATE)

    var geminiApiKey: String
        get() = prefs.getString(KEY_GEMINI_API, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_GEMINI_API, value.trim()).apply()

    var backendUrl: String
        get() = prefs.getString(KEY_BACKEND_URL, "http://10.0.2.2:8080").orEmpty()
        set(value) = prefs.edit().putString(KEY_BACKEND_URL, value.trim().trimEnd('/')).apply()

    var familyId: String
        get() = prefs.getString(KEY_FAMILY_ID, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_FAMILY_ID, value.trim()).apply()

    var deviceId: String
        get() = prefs.getString(KEY_DEVICE_ID, "dev_parent_01").orEmpty()
        set(value) = prefs.edit().putString(KEY_DEVICE_ID, value.trim()).apply()

    var targetChildDeviceId: String
        get() = prefs.getString(KEY_CHILD_DEVICE_ID, "dev_child_01").orEmpty()
        set(value) = prefs.edit().putString(KEY_CHILD_DEVICE_ID, value.trim()).apply()

    var role: FamilyRole
        get() = if (prefs.getString(KEY_ROLE, "PARENT") == "CHILD") FamilyRole.CHILD else FamilyRole.PARENT
        set(value) = prefs.edit().putString(KEY_ROLE, value.name).apply()

    companion object {
        private const val KEY_GEMINI_API = "gemini_api_key"
        private const val KEY_BACKEND_URL = "backend_url"
        private const val KEY_FAMILY_ID = "family_id"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_CHILD_DEVICE_ID = "child_device_id"
        private const val KEY_ROLE = "family_role"
    }
}
