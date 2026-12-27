package com.lumimascot.app.system

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.model.MascotStateBus

/**
 * Giác Quan Thứ 6 (Sixth Sense Proactive Engine):
 * Giám sát cảm biến ánh sáng môi trường (Light Sensor) & nhiệt độ pin thực tế
 * để Lumi chủ động quan tâm sếp trước cả khi sếp ra lệnh!
 */
class SixthSenseMonitor(
    private val context: Context,
    private val onProactiveAlert: (message: String, mood: MascotMood) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val lightSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

    private var lastDarkAlertMs = 0L
    private var lastHeatAlertMs = 0L

    fun start() {
        lightSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        checkBatteryTemperature()
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    fun checkBatteryTemperature() {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val tempC = tempTenths / 10f
        MascotStateBus.updateEnvironment(batteryTempC = tempC)

        val now = System.currentTimeMillis()
        if (MascotStateBus.state.value.sixthSenseEnabled && tempC >= 42.0f && now - lastHeatAlertMs > 5 * 60_000L) {
            lastHeatAlertMs = now
            onProactiveAlert(
                "Cảnh báo Giác quan thứ 6: Máy đang khá nóng (${tempC}°C)! Sếp nên cho máy nghỉ vài phút để bảo vệ pin nhé!",
                MascotMood.ALERT
            )
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_LIGHT) return
        val lux = event.values[0]
        MascotStateBus.updateEnvironment(lux = lux)

        val now = System.currentTimeMillis()
        val state = MascotStateBus.state.value
        if (state.sixthSenseEnabled && !state.isFlashlightOn && lux < 3.5f && now - lastDarkAlertMs > 4 * 60_000L) {
            lastDarkAlertMs = now
            onProactiveAlert(
                "Trời xung quanh tối quá sếp ơi (${lux.toInt()} lux)! Sếp bảo em 'Bật đèn pin' bất cứ lúc nào nhé 🔦",
                MascotMood.IDLE
            )
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
