package com.lumimascot.app.system

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

/**
 * Nhận sự kiện từ AlarmManager để linh vật nhắc công việc đúng giờ.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_REMINDER_TITLE) ?: "Bạn có việc cần làm nè!"
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, System.currentTimeMillis().toInt())

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Nhắc việc từ LumiMascot",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Thông báo nhắc công việc do linh vật Lumi đặt lịch"
        }
        manager.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Lumi nhắc bạn nè!")
            .setContentText(title)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify(notificationId, notification)
    }

    companion object {
        const val CHANNEL_ID = "lumi_reminders_channel"
        const val EXTRA_REMINDER_TITLE = "extra_reminder_title"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
