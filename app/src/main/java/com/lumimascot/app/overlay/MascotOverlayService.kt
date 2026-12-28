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
import com.lumimascot.app.model.MascotStateBus
import com.lumimascot.app.ui.components.MascotAvatar
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Linh vật Trợ lý Công việc nổi trên màn hình:
 * - Hiển thị số đầu việc tồn đọng & đồng hồ tập trung Pomodoro trực tiếp
 * - Thanh hành động nhanh phục vụ công việc: 🎙️ Giao việc giọng nói, 📋 Mở Bảng việc, 🏠 Mở Trợ lý
 */
class MascotOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var overlayView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private lateinit var windowParams: WindowManager.LayoutParams

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForeground(NOTIFICATION_ID, createForegroundNotification())
        MascotStateBus.setOverlayActive(true)
        attachMascotOverlay()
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
                FloatingWorkAssistant(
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
                    onOpenTasksTab = {
                        val tasksIntent = Intent(this@MascotOverlayService, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            putExtra(MainActivity.EXTRA_OPEN_TAB, 1)
                        }
                        startActivity(tasksIntent)
                    },
                    onOpenAssistant = {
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
            "Trợ lý Công việc Lumi",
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
            .setContentTitle("Trợ lý Công việc Lumi đang trực")
            .setContentText("Chạm vào Lumi để giao việc nhanh bằng giọng nói")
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
private fun FloatingWorkAssistant(
    onDrag: (dx: Float, dy: Float) -> Unit,
    onQuickVoice: () -> Unit,
    onOpenTasksTab: () -> Unit,
    onOpenAssistant: () -> Unit
) {
    val liveState by MascotStateBus.state.collectAsState()
    var showQuickDock by remember { mutableStateOf(false) }
    var showBubble by remember { mutableStateOf(true) }

    LaunchedEffect(liveState.bubbleText) {
        showBubble = true
        delay(8000L)
        if (!liveState.isListening && !liveState.isSpeaking) {
            showBubble = false
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
    ) {
        if (liveState.focusRemainingSeconds > 0) {
            val mins = liveState.focusRemainingSeconds / 60
            val secs = liveState.focusRemainingSeconds % 60
            Text(
                text = String.format("⏱️ %02d:%02d", mins, secs),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .shadow(4.dp, RoundedCornerShape(14.dp))
                    .background(Color(0xFF4F46E5), RoundedCornerShape(14.dp))
                    .clickable { onOpenAssistant() }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
        } else if (liveState.pendingTasksCount > 0) {
            Text(
                text = "📋 ${liveState.pendingTasksCount} việc cần làm",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier
                    .shadow(4.dp, RoundedCornerShape(12.dp))
                    .background(Color(0xFF0F172A), RoundedCornerShape(12.dp))
                    .clickable { onOpenTasksTab() }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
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
                    .widthIn(max = 190.dp)
                    .shadow(4.dp, RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.96f), RoundedCornerShape(14.dp))
                    .clickable { showBubble = false }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        MascotAvatar(
            mood = liveState.mood,
            size = 96.dp,
            isListening = liveState.isListening,
            isSpeaking = liveState.isSpeaking,
            suitStyle = liveState.suitStyle,
            modifier = Modifier.clickable {
                showQuickDock = !showQuickDock
            }
        )

        if (showQuickDock) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .shadow(6.dp, RoundedCornerShape(20.dp))
                    .background(Color(0xFF0F172A).copy(alpha = 0.94f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                OverlayMiniAction(label = "🎙️ Giao việc") {
                    showQuickDock = false
                    onQuickVoice()
                }
                OverlayMiniAction(label = "📋 Việc (${liveState.pendingTasksCount})") {
                    showQuickDock = false
                    onOpenTasksTab()
                }
                OverlayMiniAction(label = "🏠 Mở") {
                    showQuickDock = false
                    onOpenAssistant()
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
