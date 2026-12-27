package com.lumimascot.app.system

import android.app.Notification
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.lumimascot.app.model.CapturedNotification
import com.lumimascot.app.model.MascotStateBus

/**
 * Dịch vụ đọc thông báo & Khiên Chống Lừa Đảo tự động 24/7 cho linh vật Lumi.
 * Tự động quét mọi thông báo đến (Zalo, Messenger, SMS, Email...) qua [ScamShieldEngine]
 * và kích hoạt báo động đỏ nếu phát hiện dấu hiệu lừa đảo!
 */
class LumiNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return
        if (sbn.isOngoing) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val appName = resolveAppLabel(sbn.packageName)
        val combined = "$title $text"
        val scamResult = if (MascotStateBus.state.value.scamShieldEnabled) {
            ScamShieldEngine.analyze(combined)
        } else {
            ScamAssessment(0, false, emptyList())
        }

        val captured = CapturedNotification(
            appName = appName,
            title = title,
            text = text,
            scamScore = scamResult.score,
            scamReason = scamResult.reasons.joinToString("; ")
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
