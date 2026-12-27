package com.lumimascot.app.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.lumimascot.app.MainActivity
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.model.MascotStateBus
import com.lumimascot.app.skills.FlashlightSkill
import com.lumimascot.app.system.ShakeDetector
import com.lumimascot.app.ui.components.MascotAvatar
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * ForegroundService hiển thị linh vật Lumi mặc vest 3D "sinh hoạt" sống động trên mọi ứng dụng Android:
 * - Đồng bộ cảm xúc, trang phục Vest 3D, lời nói, thông báo mới và đồng hồ Pomodoro qua [MascotStateBus]
 * - Cảm biến lắc điện thoại gọi Lumi ([ShakeDetector])
 * - Thanh công cụ mini nổi khi chạm: 🎙️ Nói chuyện, 🔦 Đèn pin, 💙 Vuốt ve, 🏠 Mở App
 */
class MascotOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var overlayView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private lateinit var windowParams: WindowManager.LayoutParams
    private var shakeDetector: ShakeDetector? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForeground(NOTIFICATION_ID, createForegroundNotification())
        MascotStateBus.setOverlayActive(true)
        attachMascotOverlay()

        shakeDetector = ShakeDetector(this) {
            MascotStateBus.updateMood(
                MascotMood.HAPPY,
                "Ối! Chóng mặt quá sếp ơi 😆 Sếp lắc gọi em có việc gì ạ?"
            )
        }.also { it.start() }
    }

    private fun attachMascotOverlay() {
        val owner = OverlayLifecycleOwner().also {
            it.performRestore()
            it.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            it.handleLifecycleEvent(Lifecycle.Event.ON_START)
            it.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
        lifecycleOwner = owner

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        windowParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 36
            y = 240
        }

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                FloatingMascotStage(
                    onDrag = { dx, dy ->
                        windowParams.x += dx.roundToInt()
                        windowParams.y += dy.roundToInt()
                        overlayView?.let { windowManager.updateViewLayout(it, windowParams) }
                    },
                    onQuickVoice = {
                        val voiceIntent = Intent(this@MascotOverlayService, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            putExtra(MainActivity.EXTRA_AUTO_LISTEN, true)
                        }
                        startActivity(voiceIntent)
                    },
                    onToggleFlashlight = {
                        val nextOn = !MascotStateBus.state.value.isFlashlightOn
                        val res = FlashlightSkill.setTorch(this@MascotOverlayService, nextOn)
                        if (res.isSuccess) {
                            MascotStateBus.updateMood(
                                MascotMood.HAPPY,
                                if (nextOn) "Đã BẬT đèn pin 🔦" else "Đã TẮT đèn pin ✨"
                            )
                        } else {
                            MascotStateBus.updateMood(MascotMood.ALERT, "Máy này không hỗ trợ đèn flash")
                        }
                    },
                    onOpenDashboard = {
                        val openIntent = Intent(this@MascotOverlayService, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        startActivity(openIntent)
                    }
                )
            }
        }

        overlayView = view
        windowManager.addView(view, windowParams)
    }

    override fun onDestroy() {
        super.onDestroy()
        shakeDetector?.stop()
        shakeDetector = null
        MascotStateBus.setOverlayActive(false)
        overlayView?.let {
            windowManager.removeView(it)
            overlayView = null
        }
        lifecycleOwner?.let {
            it.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            it.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            it.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            it.viewModelStore.clear()
        }
        lifecycleOwner = null
    }

    private fun createForegroundNotification(): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Linh vật Lumi đang hoạt động",
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Trợ lý Lumi đang trực trên màn hình")
            .setContentText("Chạm hoặc lắc nhẹ điện thoại để tương tác với Lumi")
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "lumi_overlay_channel"
        private const val NOTIFICATION_ID = 1001
    }
}

@Composable
private fun FloatingMascotStage(
    onDrag: (dx: Float, dy: Float) -> Unit,
    onQuickVoice: () -> Unit,
    onToggleFlashlight: () -> Unit,
    onOpenDashboard: () -> Unit
) {
    val liveState by MascotStateBus.state.collectAsState()
    var showQuickDock by remember { mutableStateOf(false) }
    var showBubble by remember { mutableStateOf(true) }
    var lastTouchedAt by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            val idleMs = System.currentTimeMillis() - lastTouchedAt
            val current = MascotStateBus.state.value
            if (!current.isListening && !current.isSpeaking && current.focusRemainingSeconds == 0) {
                if (idleMs > 45_000L && current.mood != MascotMood.SLEEPY) {
                    MascotStateBus.updateMood(MascotMood.SLEEPY, "Ngáp... sếp quên em rồi sao 😴")
                    showBubble = true
                } else if (idleMs in 15_000L..44_999L) {
                    showBubble = false
                }
            }
        }
    }

    LaunchedEffect(liveState.bubbleText, liveState.isListening, liveState.isSpeaking) {
        showBubble = true
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    lastTouchedAt = System.currentTimeMillis()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
    ) {
        if (liveState.focusRemainingSeconds > 0) {
            val mins = liveState.focusRemainingSeconds / 60
            val secs = liveState.focusRemainingSeconds % 60
            Text(
                text = String.format("🔥 %02d:%02d", mins, secs),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .shadow(4.dp, RoundedCornerShape(14.dp))
                    .background(Color(0xFF4F46E5), RoundedCornerShape(14.dp))
                    .clickable { onOpenDashboard() }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        if (showBubble && liveState.bubbleText.isNotBlank()) {
            Text(
                text = liveState.bubbleText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF0F172A),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = 195.dp)
                    .shadow(4.dp, RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.96f), RoundedCornerShape(14.dp))
                    .clickable { showBubble = false }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        // Linh vật Lumi 3D mặc vest (Pixar 3D siêu nét hoặc 3D Xoay 360°)
        MascotAvatar(
            mood = liveState.mood,
            size = 104.dp,
            isListening = liveState.isListening,
            isSpeaking = liveState.isSpeaking,
            suitStyle = liveState.suitStyle,
            renderMode = liveState.renderMode,
            enableTouch360 = false,
            autoSpin360 = true,
            modifier = Modifier.clickable {
                lastTouchedAt = System.currentTimeMillis()
                showQuickDock = !showQuickDock
                if (liveState.mood == MascotMood.SLEEPY) {
                    MascotStateBus.updateMood(MascotMood.HAPPY, "Dạ có mặt ngay thưa sếp! 🎩✨")
                }
            }
        )

        // Thanh hành động nhanh nổi ngay dưới chân Lumi
        if (showQuickDock) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .shadow(6.dp, RoundedCornerShape(20.dp))
                    .background(Color(0xFF0F172A).copy(alpha = 0.92f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                OverlayMiniAction(label = "🎙️ Nói") {
                    lastTouchedAt = System.currentTimeMillis()
                    showQuickDock = false
                    onQuickVoice()
                }
                OverlayMiniAction(label = if (liveState.isFlashlightOn) "🔦 Tắt" else "🔦 Đèn") {
                    lastTouchedAt = System.currentTimeMillis()
                    onToggleFlashlight()
                }
                OverlayMiniAction(label = "💙 Vuốt") {
                    lastTouchedAt = System.currentTimeMillis()
                    MascotStateBus.petMascot()
                }
                OverlayMiniAction(label = "🏠 Mở") {
                    lastTouchedAt = System.currentTimeMillis()
                    showQuickDock = false
                    onOpenDashboard()
                }
            }
        }
    }
}

@Composable
private fun OverlayMiniAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
        modifier = Modifier
            .background(Color(0xFF334155), RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

private class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val viewModelStore: ViewModelStore = ViewModelStore()

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    fun performRestore() {
        savedStateRegistryController.performRestore(null)
    }

    fun handleLifecycleEvent(event: Lifecycle.Event) {
        lifecycleRegistry.handleLifecycleEvent(event)
    }
}
