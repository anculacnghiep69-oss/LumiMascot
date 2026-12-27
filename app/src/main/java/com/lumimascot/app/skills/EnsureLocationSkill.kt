package com.lumimascot.app.skills

import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood

/**
 * Kỹ năng kiểm tra và hỗ trợ bật Định vị (GPS) 1 chạm chuẩn an toàn Play Protect.
 */
class EnsureLocationSkill : MascotSkill {

    override val id: String = "device.location.ensure"
    override val displayName: String = "Bật định vị"
    override val description: String = "Kiểm tra GPS; nếu đang tắt sẽ mở nhanh màn hình cài đặt Vị trí để bật chỉ với 1 chạm."
    override val keywords: List<String> = listOf("định vị", "gps", "vị trí", "location")

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val isLocationOn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            locationManager.isLocationEnabled
        } else {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }

        if (isLocationOn) {
            return SkillResult(
                success = true,
                replyText = "Định vị (GPS) trên máy hiện ĐANG BẬT rồi nhé!",
                mood = MascotMood.HAPPY,
                metadata = mapOf("locationEnabled" to "true", "mode" to "ALREADY_ON")
            )
        }

        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return SkillResult(
            success = true,
            replyText = "Định vị đang tắt. Em đã mở sẵn trang Cài đặt Vị trí để sếp/bé bật ngay chỉ với 1 chạm!",
            mood = MascotMood.ALERT,
            metadata = mapOf("locationEnabled" to "false", "mode" to "PROMPTED_ONE_TAP")
        )
    }
}
