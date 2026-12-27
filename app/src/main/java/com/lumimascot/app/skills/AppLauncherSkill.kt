package com.lumimascot.app.skills

import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.provider.Settings
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood

/**
 * Kỹ năng mở nhanh ứng dụng trên điện thoại bằng giọng nói hoặc câu lệnh.
 * Ví dụ: "Mở YouTube", "Mở Zalo", "Mở bản đồ", "Mở máy ảnh", "Mở cài đặt".
 */
class AppLauncherSkill : MascotSkill {

    override val id: String = "device.app.open"
    override val displayName: String = "Mở ứng dụng"
    override val description: String = "Mở một ứng dụng cài sẵn trên điện thoại như YouTube, Zalo, Google Maps, Chrome, Camera, Cài đặt, Facebook, TikTok."
    override val keywords: List<String> = listOf("mở ứng dụng", "mở app", "mở youtube", "mở zalo", "mở bản đồ", "mở maps", "mở camera", "mở máy ảnh", "mở cài đặt", "mở chrome", "mở facebook", "mở tiktok", "mở ")
    override val parameterSchema: Map<String, String> = mapOf(
        "appName" to "Tên ứng dụng người dùng muốn mở (ví dụ: YouTube, Zalo, Google Maps, Camera, Cài đặt)"
    )

    private val knownPackages = mapOf(
        "youtube" to "com.google.android.youtube",
        "zalo" to "com.zing.zalo",
        "facebook" to "com.facebook.katana",
        "messenger" to "com.facebook.orca",
        "tiktok" to "com.ss.android.ugc.trill",
        "chrome" to "com.android.chrome",
        "bản đồ" to "com.google.android.apps.maps",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "gmail" to "com.google.android.gm",
        "spotify" to "com.spotify.music",
        "telegram" to "org.telegram.messenger",
        "ch play" to "com.android.vending",
        "play store" to "com.android.vending"
    )

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val extracted = params["appName"]?.takeIf { it.isNotBlank() }
            ?: rawInput.replace(Regex("""^(hãy\s+|giúp\s+tôi\s+|mở\s+ứng\s+dụng\s+|mở\s+app\s+|mở\s+)""", RegexOption.IGNORE_CASE), "")
                .trim()

        val query = extracted.lowercase()
        if (query.isBlank()) {
            return SkillResult(
                success = false,
                replyText = "Bạn muốn mình mở ứng dụng nào? Thử nói \"Mở YouTube\", \"Mở Zalo\" hoặc \"Mở máy ảnh\" nhé!",
                mood = MascotMood.IDLE
            )
        }

        // Các ứng dụng hệ thống đặc biệt
        if (query.contains("cài đặt") || query.contains("settings")) {
            val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return SkillResult(true, "Mình đã mở Cài đặt điện thoại rồi nhé!", MascotMood.HAPPY)
        }

        if (query.contains("camera") || query.contains("máy ảnh") || query.contains("chụp ảnh")) {
            val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching {
                context.startActivity(intent)
                SkillResult(true, "Đã mở Máy ảnh! Cười tươi lên nào 📸", MascotMood.HAPPY)
            }.getOrElse {
                SkillResult(false, "Không mở được ứng dụng Máy ảnh trên thiết bị này.", MascotMood.ALERT)
            }
        }

        val pm = context.packageManager

        // 1. Tra cứu theo bảng gói phổ biến
        val directPackage = knownPackages.entries.firstOrNull { (alias, _) -> query.contains(alias) }?.value
        if (directPackage != null) {
            val launchIntent = pm.getLaunchIntentForPackage(directPackage)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return SkillResult(true, "Đang mở $extracted cho bạn ngay đây!", MascotMood.HAPPY)
            }
        }

        // 2. Quét danh sách ứng dụng có biểu tượng Launcher khớp tên hiển thị
        val launcherIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val installed = pm.queryIntentActivities(launcherIntent, 0)
        val matched = installed.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            label.contains(query) || query.contains(label)
        }

        if (matched != null) {
            val pkg = matched.activityInfo.packageName
            val label = matched.loadLabel(pm).toString()
            val launch = pm.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                return SkillResult(true, "Mình đã mở $label giúp bạn rồi nhé!", MascotMood.HAPPY)
            }
        }

        return SkillResult(
            success = false,
            replyText = "Mình chưa tìm thấy ứng dụng \"$extracted\" trên máy này.",
            mood = MascotMood.ALERT
        )
    }
}
