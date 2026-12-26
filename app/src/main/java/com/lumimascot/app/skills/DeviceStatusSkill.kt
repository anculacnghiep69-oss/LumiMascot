package com.lumimascot.app.skills

import android.content.Context
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood

/**
 * Kỹ năng kiểm tra tình trạng điện thoại (pin, trạng thái định vị GPS).
 */
class DeviceStatusSkill : MascotSkill {

    override val id: String = "device.status"
    override val displayName: String = "Kiểm tra máy"
    override val description: String = "Đọc phần trăm pin và kiểm tra xem định vị GPS trên điện thoại có đang bật không."
    override val keywords: List<String> = listOf("pin", "trạng thái", "kiểm tra máy", "battery", "status")

    override suspend fun execute(
        context: Context,
        rawInput: String,
        params: Map<String, String>
    ): SkillResult {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val batteryPct = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val isLocationOn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            locationManager.isLocationEnabled
        } else {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }

        val gpsText = if (isLocationOn) "ĐANG BẬT" else "ĐANG TẮT"
        val mood = if (batteryPct in 1..20 || !isLocationOn) MascotMood.ALERT else MascotMood.HAPPY

        return SkillResult(
            success = true,
            replyText = "Báo cáo nhanh: Pin hiện còn $batteryPct%, Định vị (GPS) $gpsText.",
            mood = mood,
            metadata = mapOf(
                "batteryPercent" to batteryPct.toString(),
                "locationEnabled" to isLocationOn.toString()
            )
        )
    }
}
