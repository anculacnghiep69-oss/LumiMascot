package com.lumimascot.app.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Bộ cảm biến âm thanh tìm máy RẢNH TAY (Hands-Free Clap-to-Find):
 * Không cần chạm vào điện thoại! Khi bật chế độ này, chỉ cần VỖ TAY 2 CÁI liên tiếp
 * (khoảng cách 0.2s - 1.2s), Lumi sẽ tự nhấp nháy đèn pin + đổ chuông + gọi to "Sếp ơi em ở đây nè!".
 * Xử lý 100% cục bộ trên máy, không ghi âm hay gửi âm thanh ra ngoài.
 */
class ClapFinderEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onDoubleClapDetected: () -> Unit
) {
    private var listenJob: Job? = null
    private var audioRecord: AudioRecord? = null

    @Volatile
    var isRunning: Boolean = false
        private set

    fun start(): Boolean {
        if (isRunning) return true
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return false
        }

        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        }.getOrNull() ?: return false

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }

        audioRecord = recorder
        isRunning = true

        listenJob = scope.launch(Dispatchers.IO) {
            val buffer = ShortArray(1024)
            var lastClapMs = 0L
            var lastTriggerMs = 0L
            var baselineNoise = 700.0

            try {
                recorder.startRecording()
                while (isActive && isRunning) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read <= 0) continue

                    var peak = 0
                    var sumAbs = 0L
                    for (i in 0 until read) {
                        val v = abs(buffer[i].toInt())
                        if (v > peak) peak = v
                        sumAbs += v
                    }
                    val avg = sumAbs.toDouble() / read
                    // Cập nhật nhiễu nền chậm để thích nghi phòng yên tĩnh lẫn phòng ồn
                    baselineNoise = baselineNoise * 0.94 + avg * 0.06

                    val now = System.currentTimeMillis()
                    // Phát hiện tiếng vỗ tay sắc nét: biên độ đỉnh lớn đột ngột so với nhiễu nền
                    val isSharpClap = peak > 14500 && peak > (baselineNoise * 6.0)
                    if (isSharpClap && now - lastClapMs > 180L) {
                        val gap = now - lastClapMs
                        if (gap in 220L..1250L && now - lastTriggerMs > 6000L) {
                            lastTriggerMs = now
                            lastClapMs = 0L
                            launch(Dispatchers.Main) {
                                onDoubleClapDetected()
                            }
                        } else {
                            lastClapMs = now
                        }
                    }
                }
            } catch (_: Exception) {
                // Dừng an toàn nếu micro bị thu hồi bởi cuộc gọi hệ thống
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                if (audioRecord === recorder) audioRecord = null
                isRunning = false
            }
        }
        return true
    }

    fun stop() {
        isRunning = false
        listenJob?.cancel()
        listenJob = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
    }
}
