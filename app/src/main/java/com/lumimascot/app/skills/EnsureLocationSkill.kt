package com.lumimascot.app.skills

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import com.lumimascot.app.brain.MascotSkill
import com.lumimascot.app.brain.SkillResult
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.system.LumiDeviceAdminReceiver

/**
 * Kỹ năng đảm bảo Định vị (GPS) được bật trên thiết bị.
 *
 * Hỗ trợ 2 chế độ hợp lệ trên Android:
 * 1. Device Owner (Parental Control trên máy con): tự động gọi DevicePolicyManager.setLocationEnabled(true).
 * 2. App Chuẩn (Standard Android): mở nhanh màn hình Cài đặt Vị trí để người dùng bật chỉ với 1 chạm.
 */
class EnsureLocationSkill : MascotSkill {

    override val id: String = "device.location.ensure"
    override val displayName: String = "Bật định vị"
    override val description: String = "Kiểm tra GPS; nếu đang tắt sẽ tự bật (chế độ Device Owner) hoặc mở cài đặt định vị 1 chạm."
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

        // Chế độ 1: Nếu thiết bị là máy con được quản lý bằng Device Owner (Android 11+)
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && dpm.isDeviceOwnerApp(context.packageName)) {
            return try {
                dpm.setLocationEnabled(LumiDeviceAdminReceiver.getComponentName(context), true)
                SkillResult(
                    success = true,
                    replyText = "Linh vật đã tự động bật định vị (GPS) ở chế độ Quản lý Gia đình!",
                    mood = MascotMood.HAPPY,
                    metadata = mapOf("locationEnabled" to "true", "mode" to "DEVICE_OWNER_AUTO")
                )
            } catch (e: SecurityException) {
                openLocationSettingsFallback(context)
            }
        }

        // Chế độ 2: App chuẩn — mở ngay màn hình bật Vị trí cho người dùng chạm 1 lần
        return openLocationSettingsFallback(context)
    }

    private fun openLocationSettingsFallback(context: Context): SkillResult {
        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return SkillResult(
            success = true,
            replyText = "Định vị đang tắt. Mình đã mở sẵn trang Cài đặt Vị trí để bạn bật ngay với 1 chạm!",
            mood = MascotMood.ALERT,
            metadata = mapOf("locationEnabled" to "false", "mode" to "PROMPTED_ONE_TAP")
        )
    }
}
