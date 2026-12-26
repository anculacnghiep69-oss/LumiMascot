package com.lumimascot.app.system

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context

/**
 * Receiver dành cho chế độ quản lý thiết bị gia đình (Device Owner / Parental Control).
 * Khi máy con được phụ huynh thiết lập hợp lệ ở chế độ Device Owner,
 * EnsureLocationSkill có thể bật định vị tự động thông qua DevicePolicyManager.
 */
class LumiDeviceAdminReceiver : DeviceAdminReceiver() {
    companion object {
        fun getComponentName(context: Context): ComponentName {
            return ComponentName(context.applicationContext, LumiDeviceAdminReceiver::class.java)
        }
    }
}
