package com.lumimascot.app.system

import android.app.Notification
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.lumimascot.app.model.CapturedNotification
import com.lumimascot.app.model.MascotStateBus

/**
 * Dịch vụ đọc thông báo thông minh cho linh vật Lumi.
 * Khi người dùng cấp quyền Truy cập Thông báo, Lumi sẽ tự bắt các thông báo mới
 * (Zalo, Messenger, SMS, Gmail...) để hiện bong bóng trên linh vật nổi và đọc to nếu bật chế độ đọc tự động.
 */
class LumiNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        // Bỏ qua thông báo của chính LumiMascot hoặc thông báo hệ thống đang chạy nền
        if (sbn.packageName == packageName) return
        if (sbn.isOngoing) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val appName = resolveAppLabel(sbn.packageName)
        val captured = CapturedNotification(
            appName = appName,
            title = title,
            text = text
        )

        MascotStateBus.pushNotification(captured)
        onLiveNotificationArrived?.invoke(captured)
    }

    private fun resolveAppLabel(pkg: String): String {
        return runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg.substringAfterLast('.'))
    }

    companion object {
        @Volatile
        var onLiveNotificationArrived: ((CapturedNotification) -> Unit)? = null

        fun isPermissionGranted(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ).orEmpty()
            return enabled.contains(context.packageName)
        }
    }
}
