package com.lumimascot.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.lumimascot.app.brain.GeminiClient
import com.lumimascot.app.brain.MascotBrain
import com.lumimascot.app.brain.SkillRegistry
import com.lumimascot.app.data.LumiPreferences
import com.lumimascot.app.model.FamilyRole
import com.lumimascot.app.model.MascotCommand
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.model.MascotRenderMode
import com.lumimascot.app.model.MascotStateBus
import com.lumimascot.app.model.MascotSuitStyle
import com.lumimascot.app.network.FamilyRelayClient
import com.lumimascot.app.overlay.MascotOverlayService
import com.lumimascot.app.skills.AppLauncherSkill
import com.lumimascot.app.skills.CommunicationSkill
import com.lumimascot.app.skills.CouncilOfMindsSkill
import com.lumimascot.app.skills.DeviceStatusSkill
import com.lumimascot.app.skills.EnsureLocationSkill
import com.lumimascot.app.skills.FamilyPingSkill
import com.lumimascot.app.skills.FindDeviceRingSkill
import com.lumimascot.app.skills.FlashlightSkill
import com.lumimascot.app.skills.FocusTimerSkill
import com.lumimascot.app.skills.NotificationDigestSkill
import com.lumimascot.app.skills.QuickNoteSkill
import com.lumimascot.app.skills.ReminderSkill
import com.lumimascot.app.skills.RoutineSkill
import com.lumimascot.app.skills.ScamShieldSkill
import com.lumimascot.app.skills.TimeCapsuleSkill
import com.lumimascot.app.skills.VisionEyeSkill
import com.lumimascot.app.skills.VolumeControlSkill
import com.lumimascot.app.skills.WebSearchSkill
import com.lumimascot.app.system.LumiNotificationListenerService
import com.lumimascot.app.system.ShakeDetector
import com.lumimascot.app.system.SixthSenseMonitor
import com.lumimascot.app.ui.components.MascotAvatar
import com.lumimascot.app.ui.theme.LumiMascotTheme
import com.lumimascot.app.voice.VoiceManager
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

data class ChatBubble(val isUser: Boolean, val text: String)

data class SkillShowcaseItem(
    val emoji: String,
    val title: String,
    val subtitle: String,
    val sampleCommand: String
)

class MainActivity : ComponentActivity() {

    private lateinit var prefs: LumiPreferences
    private lateinit var relayClient: FamilyRelayClient
    private lateinit var voiceManager: VoiceManager
    private lateinit var geminiClient: GeminiClient
    private lateinit var brain: MascotBrain
    private var shakeDetector: ShakeDetector? = null
    private var sixthSenseMonitor: SixthSenseMonitor? = null

    private val voiceEnabledState = mutableStateOf(true)
    private val partialSpeechState = mutableStateOf("")
    private val relayStatusState = mutableStateOf("Chưa kết nối Family Relay (đang dùng chế độ mô phỏng cục bộ)")
    private val relayConnectedState = mutableStateOf(false)
    private val liveMessages = mutableStateListOf<ChatBubble>()

    private var pendingStartListeningAfterPermission = false
    private var pendingVisionPrompt = "Hãy nhìn bức ảnh này, mô tả và giải thích hữu ích nhất bằng tiếng Việt."

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true
        if (micGranted && pendingStartListeningAfterPermission) {
            pendingStartListeningAfterPermission = false
            startVoiceCapture()
        }
    }

    // Mắt Thần AI Camera Capture (không cần quyền lưu trữ rườm rà)
    private val visionCameraLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap == null) {
            MascotStateBus.updateMood(MascotMood.IDLE, "Sếp đã hủy chụp ảnh Mắt Thần.")
            return@registerForActivityResult
        }
        analyzeCapturedPhoto(bitmap, pendingVisionPrompt)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = LumiPreferences(this)
        voiceEnabledState.value = prefs.voiceReplyEnabled
        MascotStateBus.restoreAffection(prefs.affectionScore)
        MascotStateBus.setAutoReadNotifications(prefs.autoReadNotifications)
        MascotStateBus.setScamShieldEnabled(prefs.scamShieldEnabled)
        MascotStateBus.setSixthSenseEnabled(prefs.sixthSenseEnabled)
        runCatching { MascotSuitStyle.valueOf(prefs.suitStyleName) }
            .onSuccess { MascotStateBus.restoreSuitStyle(it) }
        runCatching { MascotRenderMode.valueOf(prefs.renderModeName) }
            .onSuccess { MascotStateBus.restoreRenderMode(it) }

        voiceManager = VoiceManager(this)
        geminiClient = GeminiClient(apiKeyProvider = { prefs.geminiApiKey })

        // Nghe thông báo đến: BÁO ĐỘNG ĐỎ ngay nếu Khiên Chống Lừa Đảo phát hiện dấu hiệu scam!
        LumiNotificationListenerService.onLiveNotificationArrived = { notif ->
            if (notif.scamScore >= 60 && prefs.scamShieldEnabled) {
                val warn = "Cảnh báo lừa đảo từ ${notif.appName}! Phát hiện dấu hiệu: ${notif.scamReason}. Sếp tuyệt đối không bấm link và không đọc mã OTP!"
                liveMessages.add(ChatBubble(isUser = false, text = "🚨 $warn"))
                voiceManager.speak(warn, MascotMood.ALERT, voiceEnabledState.value)
            } else if (prefs.autoReadNotifications && voiceEnabledState.value) {
                val spoken = "Sếp ơi, có thông báo từ ${notif.appName}: ${notif.title} ${notif.text}".take(160)
                voiceManager.speak(spoken, MascotMood.ALERT, enabled = true)
            }
        }

        // Lắc điện thoại để đánh thức Lumi
        shakeDetector = ShakeDetector(this) {
            val greet = "Ối trời ơi! Sếp lắc nhẹ thôi kẻo lệch cà vạt của em! Sếp cần gì ạ?"
            MascotStateBus.updateMood(MascotMood.HAPPY, greet)
            voiceManager.speak(greet, MascotMood.HAPPY, voiceEnabledState.value)
        }

        // Giác quan thứ 6 (Ánh sáng môi trường + Nhiệt độ pin thực tế)
        sixthSenseMonitor = SixthSenseMonitor(this) { alertMsg, mood ->
            MascotStateBus.updateMood(mood, alertMsg)
            liveMessages.add(ChatBubble(isUser = false, text = "🔮 $alertMsg"))
            voiceManager.speak(alertMsg, mood, voiceEnabledState.value)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }

        lateinit var registry: SkillRegistry
        registry = SkillRegistry().apply {
            register(VisionEyeSkill { prompt -> launchVisionEye(prompt) })
            register(CouncilOfMindsSkill(geminiClient))
            register(ScamShieldSkill(geminiClient))
            register(TimeCapsuleSkill(prefs))
            register(FindDeviceRingSkill(lifecycleScope))
            register(RoutineSkill { registry })
            register(NotificationDigestSkill())
            register(CommunicationSkill())
            register(FlashlightSkill())
            register(AppLauncherSkill())
            register(VolumeControlSkill())
            register(
                FocusTimerSkill(scope = lifecycleScope) { finishedTask ->
                    val score = MascotStateBus.petMascot()
                    prefs.affectionScore = score
                    val msg = "Chúc mừng sếp đã hoàn thành phiên $finishedTask! Nghỉ giải lao chút nhé!"
                    liveMessages.add(ChatBubble(isUser = false, text = "🎉 $msg"))
                    voiceManager.speak(msg, MascotMood.HAPPY, voiceEnabledState.value)
                }
            )
            register(WebSearchSkill())
            register(QuickNoteSkill(prefs))
            register(ReminderSkill())
            register(DeviceStatusSkill())
            register(EnsureLocationSkill())
        }

        brain = MascotBrain(
            registry = registry,
            geminiClient = geminiClient,
            notesProvider = { prefs.getNotes() }
        )

        liveMessages.add(
            ChatBubble(
                isUser = false,
                text = "Xin chào sếp! Chào mừng đến với Lumi v4.0 SIÊU CẤP 🎩✨\n" +
                    "• Đồ họa KÉP: Pixar 3D tách nền sắc nét + Mô hình 3D thật xoay tự do 360°!\n" +
                    "• 👁️ Mắt Thần AI: Giơ camera hỏi bất cứ thứ gì (bài tập, hóa đơn, tài liệu).\n" +
                    "• 🏛️ Hội đồng 3 Chuyên gia AI tranh luận đa chiều.\n" +
                    "• 🛡️ Khiên Chống Lừa Đảo 24/7 + 🔮 Giác quan thứ 6 + ⏳ Hộp Thời Gian!"
            )
        )

        relayClient = FamilyRelayClient(
            scope = lifecycleScope,
            onStatusChanged = { connected, msg ->
                relayConnectedState.value = connected
                relayStatusState.value = msg
            },
            onIncomingCommand = { cmd ->
                val incomingNotice = "[Linh vật gia đình] Nhận lệnh '${cmd.skillId}' từ ${cmd.fromDeviceId}..."
                liveMessages.add(ChatBubble(isUser = false, text = incomingNotice))
                val ack = brain.handleRemoteCommand(this, cmd, prefs.deviceId)
                MascotStateBus.updateMood(MascotMood.ALERT, ack.message)
                voiceManager.speak(ack.message, MascotMood.ALERT, voiceEnabledState.value)
                ack
            },
            onAckReceived = { ack ->
                val ackText = "[Phản hồi từ ${ack.fromDeviceId}] (${ack.status}): ${ack.message}"
                liveMessages.add(ChatBubble(isUser = false, text = ackText))
                MascotStateBus.updateMood(MascotMood.HAPPY, ack.message)
                voiceManager.speak(ack.message, MascotMood.HAPPY, voiceEnabledState.value)
            }
        )

        registry.register(
            FamilyPingSkill { command ->
                dispatchFamilySkill(command.skillId, command.payload)
            }
        )

        setContent {
            LumiMascotTheme {
                LumiAppRoot(
                    prefs = prefs,
                    relayClient = relayClient,
                    messages = liveMessages,
                    partialSpeech = partialSpeechState.value,
                    voiceEnabled = voiceEnabledState.value,
                    relayConnected = relayConnectedState.value,
                    relayStatus = relayStatusState.value,
                    onSendCommand = { executeUserCommand(it) },
                    onMicClick = { toggleVoiceListening() },
                    onVisionEyeClick = {
                        launchVisionEye("Hãy phân tích bức ảnh này, giải thích rõ ràng và hữu ích nhất bằng tiếng Việt.")
                    },
                    onToggleVoiceReply = { enabled ->
                        voiceEnabledState.value = enabled
                        prefs.voiceReplyEnabled = enabled
                        if (!enabled) voiceManager.stopSpeaking()
                    },
                    onSelectSuit = { style ->
                        prefs.suitStyleName = style.name
                        MascotStateBus.setSuitStyle(style)
                        voiceManager.speak(
                            "Em đã thay sang ${style.labelVi} rồi, sếp thấy bảnh bao không ạ?",
                            MascotMood.HAPPY,
                            voiceEnabledState.value
                        )
                    },
                    onSelectRenderMode = { mode ->
                        prefs.renderModeName = mode.name
                        MascotStateBus.setRenderMode(mode)
                    },
                    onPetMascot = {
                        val score = MascotStateBus.petMascot()
                        prefs.affectionScore = score
                        voiceManager.speak(
                            MascotStateBus.state.value.bubbleText,
                            MascotMood.HAPPY,
                            voiceEnabledState.value
                        )
                    },
                    onToggleOverlay = { start ->
                        if (start) startMascotOverlay() else stopMascotOverlay()
                    },
                    hasOverlayPermission = { Settings.canDrawOverlays(this) },
                    onOpenNotificationAccess = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onToggleAutoReadNotif = { enabled ->
                        prefs.autoReadNotifications = enabled
                        MascotStateBus.setAutoReadNotifications(enabled)
                    },
                    onToggleScamShield = { enabled ->
                        prefs.scamShieldEnabled = enabled
                        MascotStateBus.setScamShieldEnabled(enabled)
                    },
                    onToggleSixthSense = { enabled ->
                        prefs.sixthSenseEnabled = enabled
                        MascotStateBus.setSixthSenseEnabled(enabled)
                    },
                    onConnectRelay = {
                        relayClient.connect(prefs.backendUrl, prefs.familyId, prefs.deviceId)
                    },
                    onDisconnectRelay = { relayClient.disconnect() },
                    onRemoteFamilySkill = { skillId, reason ->
                        lifecycleScope.launch {
                            val report = dispatchFamilySkill(skillId, mapOf("reason" to reason))
                            liveMessages.add(ChatBubble(isUser = false, text = report))
                            MascotStateBus.updateMood(MascotMood.WORKING, report)
                            voiceManager.speak(report, MascotMood.HAPPY, voiceEnabledState.value)
                        }
                    }
                )
            }
        }

        if (intent?.getBooleanExtra(EXTRA_AUTO_LISTEN, false) == true) {
            toggleVoiceListening()
        }
    }

    private suspend fun dispatchFamilySkill(skillId: String, payload: Map<String, String>): String {
        val targetCmd = MascotCommand(
            familyId = prefs.familyId.ifBlank { "fam_demo_01" },
            fromDeviceId = prefs.deviceId,
            toDeviceId = prefs.targetChildDeviceId,
            senderRole = FamilyRole.PARENT,
            skillId = skillId,
            payload = payload
        )
        return if (relayClient.isConnected && relayClient.sendCommand(targetCmd)) {
            "Đã gửi lệnh [${targetCmd.skillId}] qua Family Relay tới linh vật máy con (${targetCmd.toDeviceId}). Đang chờ phản hồi..."
        } else {
            val simulatedAck = brain.handleRemoteCommand(
                context = this,
                command = targetCmd,
                currentDeviceId = targetCmd.toDeviceId
            )
            "[Mô phỏng cục bộ] Đã gửi lệnh [${targetCmd.skillId}] tới máy con → Phản hồi: ${simulatedAck.message}"
        }
    }

    private fun launchVisionEye(prompt: String) {
        pendingVisionPrompt = prompt
        runCatching {
            visionCameraLauncher.launch(null)
        }.onFailure { err ->
            val msg = "Không mở được camera trên thiết bị này (${err.message})."
            liveMessages.add(ChatBubble(isUser = false, text = msg))
            MascotStateBus.updateMood(MascotMood.ALERT, msg)
        }
    }

    private fun analyzeCapturedPhoto(bitmap: Bitmap, prompt: String) {
        liveMessages.add(ChatBubble(isUser = true, text = "👁️ [Mắt Thần AI đã chụp ảnh] $prompt"))
        MascotStateBus.updateMood(MascotMood.WORKING, "👁️ Mắt Thần đang phân tích ảnh bằng Gemini Vision...")

        lifecycleScope.launch {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            val base64 = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)

            val res = geminiClient.analyzeImage(base64, prompt)
            res.onSuccess { answer ->
                val full = "👁️ Mắt Thần Lumi thấy:\n$answer"
                liveMessages.add(ChatBubble(isUser = false, text = full))
                MascotStateBus.updateMood(MascotMood.HAPPY, answer)
                voiceManager.speak(answer, MascotMood.HAPPY, voiceEnabledState.value)
            }.onFailure { err ->
                val msg = "👁️ ${err.message}"
                liveMessages.add(ChatBubble(isUser = false, text = msg))
                MascotStateBus.updateMood(MascotMood.ALERT, msg)
                voiceManager.speak(msg, MascotMood.ALERT, voiceEnabledState.value)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        shakeDetector?.start()
        sixthSenseMonitor?.start()
    }

    override fun onPause() {
        super.onPause()
        shakeDetector?.stop()
        sixthSenseMonitor?.stop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_AUTO_LISTEN, false)) {
            toggleVoiceListening()
        }
    }

    private fun executeUserCommand(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        liveMessages.add(ChatBubble(isUser = true, text = cleaned))
        MascotStateBus.updateMood(MascotMood.WORKING, "Đang xử lý: $cleaned...")

        lifecycleScope.launch {
            val result = brain.handleUserInput(this@MainActivity, cleaned)
            MascotStateBus.updateMood(result.mood, result.replyText)
            liveMessages.add(ChatBubble(isUser = false, text = result.replyText))
            voiceManager.speak(result.replyText, result.mood, voiceEnabledState.value)
        }
    }

    private fun toggleVoiceListening() {
        if (MascotStateBus.state.value.isListening) {
            voiceManager.stopListening()
            partialSpeechState.value = ""
            return
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingStartListeningAfterPermission = true
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
        }

        startVoiceCapture()
    }

    private fun startVoiceCapture() {
        partialSpeechState.value = "Đang nghe..."
        voiceManager.startListening(
            onPartialResult = { partial ->
                partialSpeechState.value = partial
                MascotStateBus.setBubble("🎙️ $partial")
            },
            onFinalResult = { spoken ->
                partialSpeechState.value = ""
                executeUserCommand(spoken)
            },
            onError = { errMsg ->
                partialSpeechState.value = ""
                MascotStateBus.updateMood(MascotMood.ALERT, errMsg)
                liveMessages.add(ChatBubble(isUser = false, text = errMsg))
            }
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        LumiNotificationListenerService.onLiveNotificationArrived = null
        shakeDetector?.stop()
        sixthSenseMonitor?.stop()
        if (::voiceManager.isInitialized) voiceManager.release()
        if (::relayClient.isInitialized) relayClient.disconnect()
    }

    private fun startMascotOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
            return
        }
        val serviceIntent = Intent(this, MascotOverlayService::class.java)
        ContextCompat.startForegroundService(this, serviceIntent)
    }

    private fun stopMascotOverlay() {
        stopService(Intent(this, MascotOverlayService::class.java))
    }

    companion object {
        const val EXTRA_AUTO_LISTEN = "extra_auto_listen"
    }
}

@Composable
private fun LumiAppRoot(
    prefs: LumiPreferences,
    relayClient: FamilyRelayClient,
    messages: List<ChatBubble>,
    partialSpeech: String,
    voiceEnabled: Boolean,
    relayConnected: Boolean,
    relayStatus: String,
    onSendCommand: (String) -> Unit,
    onMicClick: () -> Unit,
    onVisionEyeClick: () -> Unit,
    onToggleVoiceReply: (Boolean) -> Unit,
    onSelectSuit: (MascotSuitStyle) -> Unit,
    onSelectRenderMode: (MascotRenderMode) -> Unit,
    onPetMascot: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    hasOverlayPermission: () -> Boolean,
    onOpenNotificationAccess: () -> Unit,
    onToggleAutoReadNotif: (Boolean) -> Unit,
    onToggleScamShield: (Boolean) -> Unit,
    onToggleSixthSense: (Boolean) -> Unit,
    onConnectRelay: () -> Unit,
    onDisconnectRelay: () -> Unit,
    onRemoteFamilySkill: (skillId: String, reason: String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Filled.SmartToy, contentDescription = "Lumi") },
                    label = { Text("Lumi 3D") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Filled.AutoAwesome, contentDescription = "Siêu Năng Lực") },
                    label = { Text("17 Siêu Kỹ Năng") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Filled.FamilyRestroom, contentDescription = "Gia đình") },
                    label = { Text("Gia đình & Khiên") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> AssistantTab(
                    messages = messages,
                    partialSpeech = partialSpeech,
                    voiceEnabled = voiceEnabled,
                    onSendCommand = onSendCommand,
                    onMicClick = onMicClick,
                    onVisionEyeClick = onVisionEyeClick,
                    onToggleVoiceReply = onToggleVoiceReply,
                    onSelectSuit = onSelectSuit,
                    onSelectRenderMode = onSelectRenderMode,
                    onPetMascot = onPetMascot,
                    onToggleOverlay = onToggleOverlay,
                    hasOverlayPermission = hasOverlayPermission
                )
                1 -> SkillsShowcaseTab(
                    onTrySkill = { command ->
                        selectedTab = 0
                        onSendCommand(command)
                    }
                )
                2 -> FamilyAndAiSettingsTab(
                    prefs = prefs,
                    relayClient = relayClient,
                    relayConnected = relayConnected,
                    relayStatus = relayStatus,
                    onOpenNotificationAccess = onOpenNotificationAccess,
                    onToggleAutoReadNotif = onToggleAutoReadNotif,
                    onToggleScamShield = onToggleScamShield,
                    onToggleSixthSense = onToggleSixthSense,
                    onConnectRelay = onConnectRelay,
                    onDisconnectRelay = onDisconnectRelay,
                    onRemoteFamilySkill = { skillId, reason ->
                        selectedTab = 0
                        onRemoteFamilySkill(skillId, reason)
                    }
                )
            }
        }
    }
}

@Composable
private fun AssistantTab(
    messages: List<ChatBubble>,
    partialSpeech: String,
    voiceEnabled: Boolean,
    onSendCommand: (String) -> Unit,
    onMicClick: () -> Unit,
    onVisionEyeClick: () -> Unit,
    onToggleVoiceReply: (Boolean) -> Unit,
    onSelectSuit: (MascotSuitStyle) -> Unit,
    onSelectRenderMode: (MascotRenderMode) -> Unit,
    onPetMascot: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    hasOverlayPermission: () -> Boolean
) {
    val liveState by MascotStateBus.state.collectAsState()
    val listState = rememberLazyListState()
    var inputText by remember { mutableStateOf("") }
    var autoSpin360 by remember { mutableStateOf(true) }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        // Sân khấu 3D Kép (Pixar 3D Studio + Mô hình 3D thật xoay 360°)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MascotAvatar(
                        mood = liveState.mood,
                        size = 136.dp,
                        isListening = liveState.isListening,
                        isSpeaking = liveState.isSpeaking,
                        suitStyle = liveState.suitStyle,
                        renderMode = liveState.renderMode,
                        enableTouch360 = true,
                        autoSpin360 = autoSpin360,
                        modifier = Modifier.clickable {
                            if (liveState.renderMode == MascotRenderMode.PIXAR_3D) onPetMascot()
                        }
                    )
                    Column(
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Lumi 3D v4.0",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                            IconButton(onClick = { onToggleVoiceReply(!voiceEnabled) }) {
                                Icon(
                                    imageVector = if (voiceEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                    contentDescription = "Bật/tắt giọng nói",
                                    tint = if (voiceEnabled) MaterialTheme.colorScheme.primary else Color.Gray
                                )
                            }
                        }

                        Text(
                            text = "${liveState.mood.labelVi} • ❤️ ${liveState.affectionScore} • 🛡️ ${if (liveState.scamShieldEnabled) "Khiên Bật" else "Tắt"}",
                            fontSize = 11.sp,
                            color = Color(0xFF475569)
                        )
                        Text(
                            text = "🌡️ ${liveState.batteryTempC}°C  •  💡 ${liveState.ambientLux.toInt()} lux",
                            fontSize = 11.sp,
                            color = Color(0xFF0EA5E9),
                            fontWeight = FontWeight.Medium
                        )

                        if (liveState.focusRemainingSeconds > 0) {
                            val m = liveState.focusRemainingSeconds / 60
                            val s = liveState.focusRemainingSeconds % 60
                            Text(
                                text = String.format("🔥 Pomodoro: %02d:%02d", m, s),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF4F46E5)
                            )
                        } else if (liveState.renderMode == MascotRenderMode.TRUE_360_3D) {
                            Text(
                                text = "👆 Vuốt trực tiếp lên Lumi để xoay 360°!",
                                fontSize = 11.sp,
                                color = Color(0xFF4F46E5),
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = {
                                    onToggleOverlay(true)
                                    if (hasOverlayPermission()) MascotStateBus.setOverlayActive(true)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    if (liveState.overlayActive) "✨ Đang nổi" else "Thả màn hình",
                                    fontSize = 12.sp
                                )
                            }
                            if (liveState.overlayActive) {
                                OutlinedButton(
                                    onClick = { onToggleOverlay(false) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Thu về", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Thanh chuyển chế độ đồ họa 3D (Pixar 3D / 3D Xoay 360°) & Tự xoay
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MascotRenderMode.entries) { mode ->
                        FilterChip(
                            selected = liveState.renderMode == mode,
                            onClick = { onSelectRenderMode(mode) },
                            label = { Text(mode.labelVi, fontSize = 11.sp) }
                        )
                    }
                    if (liveState.renderMode == MascotRenderMode.TRUE_360_3D) {
                        item {
                            FilterChip(
                                selected = autoSpin360,
                                onClick = { autoSpin360 = !autoSpin360 },
                                label = { Text(if (autoSpin360) "🔄 Tự xoay: Bật" else "✋ Vuốt tay", fontSize = 11.sp) }
                            )
                        }
                    }
                    items(MascotSuitStyle.entries) { style ->
                        FilterChip(
                            selected = liveState.suitStyle == style,
                            onClick = { onSelectSuit(style) },
                            label = { Text(style.labelVi, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Dải siêu năng lực 1 chạm
        val quickPrompts = listOf(
            "👁️ Mắt Thần AI" to "Mở mắt thần nhìn cái này",
            "🏛️ Họp Hội Đồng AI" to "Họp hội đồng về việc quản lý thời gian cho con dùng điện thoại",
            "🛡️ Quét Lừa Đảo" to "Kiểm tra lừa đảo: Bạn trúng thưởng xe máy, bấm link bit.ly và đọc mã OTP để nhận quà",
            "⏳ Hộp Thời Gian" to "Mở hộp thời gian",
            "☀️ Chào buổi sáng" to "Chào buổi sáng",
            "🔔 Tìm máy" to "Đổ chuông tìm máy"
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(quickPrompts) { (label, cmd) ->
                AssistChip(
                    onClick = { onSendCommand(cmd) },
                    label = { Text(label, fontSize = 12.sp) }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Text(
                        text = msg.text,
                        fontSize = 14.sp,
                        color = if (msg.isUser) Color.White else Color(0xFF0F172A),
                        modifier = Modifier
                            .background(
                                color = if (msg.isUser) MaterialTheme.colorScheme.primary else Color(0xFFE2E8F0),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .padding(horizontal = 13.dp, vertical = 9.dp)
                    )
                }
            }
        }

        if (partialSpeech.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "🎙️ $partialSpeech",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF059669),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFD1FAE5), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Thanh nhập lệnh + Nút Micro + Nút Mắt Thần AI Camera
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (liveState.isListening) Color(0xFF10B981) else MaterialTheme.colorScheme.primary)
                    .clickable { onMicClick() }
            ) {
                Icon(
                    imageVector = if (liveState.isListening) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDescription = "Nói chuyện với Lumi",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0EA5E9))
                    .clickable { onVisionEyeClick() }
            ) {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = "Mắt Thần AI Camera",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Nói, chụp ảnh hoặc gõ lệnh...") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = {
                    val toSend = inputText
                    inputText = ""
                    onSendCommand(toSend)
                }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Gửi",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun SkillsShowcaseTab(onTrySkill: (String) -> Unit) {
    val skills = remember {
        listOf(
            SkillShowcaseItem("👁️", "Mắt Thần AI — Gemini Vision (MỚI)", "Giơ camera giải bài tập cho con, dịch tài liệu tiếng Anh, đọc hóa đơn & nói thành tiếng", "Mở mắt thần nhìn cái này"),
            SkillShowcaseItem("🏛️", "Hội Đồng 3 Chuyên Gia AI (MỚI)", "Phân thân thành Chiến lược gia + Tâm lý gia + Kẻ phản biện tranh luận mọi quyết định khó", "Họp hội đồng về việc đầu tư kỹ năng AI cho gia đình"),
            SkillShowcaseItem("🛡️", "Khiên Chống Lừa Đảo 24/7 (MỚI)", "Tự động quét tin nhắn Zalo/SMS đến & cảnh báo đỏ ngay nếu phát hiện chiêu trò lừa đảo", "Kiểm tra lừa đảo: Công an yêu cầu tải file apk xác minh VNeID và gửi mã OTP"),
            SkillShowcaseItem("⏳", "Hộp Thời Gian Ký Ức (MỚI)", "Niêm phong lời nhắn gửi tương lai cho bản thân & con cái theo dòng thời gian cuộc đời", "Hộp thời gian: Hôm nay gia đình bắt đầu dùng trợ lý AI Lumi 3D"),
            SkillShowcaseItem("🔔", "Chuông Tìm Máy Từ Xa (MỚI)", "Đổ chuông báo thức vang lớn 5 giây để tìm điện thoại bỏ quên (kể cả máy con)", "Đổ chuông tìm máy"),
            SkillShowcaseItem("⚡", "Kịch bản Chào buổi sáng", "1 lệnh chạy liên hoàn: báo ngày giờ + pin/GPS + đọc sổ tay ghi chú + chúc ngày mới", "Chào buổi sáng"),
            SkillShowcaseItem("🎯", "Kịch bản Làm việc Sâu", "Tự tắt tiếng loa tránh phân tâm + bật đồng hồ Pomodoro 25p trên linh vật nổi", "Chế độ làm việc"),
            SkillShowcaseItem("📩", "Đọc Thông báo Zalo / SMS", "Đọc và tóm tắt tin nhắn mới đến — hỗ trợ tự động đọc to khi đang lái xe", "Đọc thông báo mới"),
            SkillShowcaseItem("📞", "Gọi điện & Soạn SMS giọng nói", "Quay số hoặc soạn sẵn tin nhắn SMS chỉ với 1 chạm xác nhận", "Gọi 0912345678"),
            SkillShowcaseItem("🌙", "Kịch bản Đi ngủ", "Tắt âm lượng + tắt đèn pin + chuyển Lumi sang trạng thái ngủ chúc ngủ ngon", "Chế độ đi ngủ"),
            SkillShowcaseItem("🔦", "Bật / Tắt Đèn pin", "Điều khiển đèn flash trực tiếp bằng giọng nói hoặc ngay trên linh vật nổi", "Bật đèn pin"),
            SkillShowcaseItem("📱", "Mở nhanh Ứng dụng", "Mở YouTube, Zalo, Google Maps, Camera, Cài đặt hoặc app bất kỳ", "Mở YouTube"),
            SkillShowcaseItem("🔊", "Điều khiển Âm lượng", "Tăng, giảm, đặt mức vừa phải hoặc tắt tiếng loa điện thoại", "Tăng âm lượng"),
            SkillShowcaseItem("🔥", "Tập trung Pomodoro", "Đếm ngược hiển thị ngay trên đầu linh vật nổi & chúc mừng bằng giọng nói", "Tập trung 25 phút"),
            SkillShowcaseItem("🗺️", "Tìm kiếm & Chỉ đường", "Tìm địa điểm trên Google Maps, video YouTube hoặc tìm Google", "Tìm quán cà phê gần đây"),
            SkillShowcaseItem("🧠", "Sổ tay & Trí nhớ dài hạn", "Lưu ghi chú dài hạn và tự nạp vào bộ não Gemini AI", "Ghi chú mua sữa và trái cây"),
            SkillShowcaseItem("👨‍👧", "An toàn Gia đình (Bố/Mẹ ↔ Con)", "Kiểm tra máy hiện tại + gọi linh vật máy con kiểm tra & bật định vị GPS", "An toàn gia đình")
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text(
                text = "17 Siêu Kỹ Năng Lumi v4.0",
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
            Text(
                text = "Chạm bất kỳ thẻ nào để trải nghiệm ngay sức mạnh AI tương lai của Trợ lý Lumi 3D!",
                fontSize = 13.sp,
                color = Color(0xFF475569)
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        items(skills) { item ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onTrySkill(item.sampleCommand) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp)
                ) {
                    Text(text = item.emoji, fontSize = 28.sp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = item.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(text = item.subtitle, fontSize = 12.sp, color = Color(0xFF475569))
                        Text(
                            text = "Thử: \"${item.sampleCommand}\"",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FamilyAndAiSettingsTab(
    prefs: LumiPreferences,
    relayClient: FamilyRelayClient,
    relayConnected: Boolean,
    relayStatus: String,
    onOpenNotificationAccess: () -> Unit,
    onToggleAutoReadNotif: (Boolean) -> Unit,
    onToggleScamShield: (Boolean) -> Unit,
    onToggleSixthSense: (Boolean) -> Unit,
    onConnectRelay: () -> Unit,
    onDisconnectRelay: () -> Unit,
    onRemoteFamilySkill: (skillId: String, reason: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val liveState by MascotStateBus.state.collectAsState()
    var apiKey by remember { mutableStateOf(prefs.geminiApiKey) }
    var serverUrl by remember { mutableStateOf(prefs.backendUrl) }
    var familyName by remember { mutableStateOf("Gia đình của tôi") }
    var inviteCode by remember { mutableStateOf(prefs.inviteCode) }
    var familyId by remember { mutableStateOf(prefs.familyId) }
    var deviceId by remember { mutableStateOf(prefs.deviceId) }
    var childDeviceId by remember { mutableStateOf(prefs.targetChildDeviceId) }
    var role by remember { mutableStateOf(prefs.role) }
    var feedbackMsg by remember { mutableStateOf("") }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("🛡️ Khiên Chống Lừa Đảo & Giác Quan Thứ 6", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Khiên Chống Lừa Đảo 24/7", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Tự quét tin nhắn Zalo/SMS đến (VNeID giả, đòi OTP, link lạ) và báo động đỏ bằng giọng nói (đã chặn: ${liveState.scamAlertsCount}).",
                            fontSize = 12.sp,
                            color = Color(0xFF475569)
                        )
                    }
                    Switch(
                        checked = liveState.scamShieldEnabled,
                        onCheckedChange = { onToggleScamShield(it) }
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Giác Quan Thứ 6 (Ánh sáng & Nhiệt độ)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Tự nhắc bật đèn pin khi trời quá tối và cảnh báo khi điện thoại quá nóng (>42°C).",
                            fontSize = 12.sp,
                            color = Color(0xFF475569)
                        )
                    }
                    Switch(
                        checked = liveState.sixthSenseEnabled,
                        onCheckedChange = { onToggleSixthSense(it) }
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tự động đọc to thông báo đến", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Đọc tên ứng dụng & nội dung tin nhắn khi đang lái xe hoặc bận tay.",
                            fontSize = 12.sp,
                            color = Color(0xFF475569)
                        )
                    }
                    Switch(
                        checked = liveState.autoReadNotifications,
                        onCheckedChange = { onToggleAutoReadNotif(it) }
                    )
                }

                OutlinedButton(
                    onClick = onOpenNotificationAccess,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cấp quyền Đọc Thông Báo & Chống Lừa Đảo cho Lumi")
                }
            }
        }

        Text("🧠 Trí tuệ Gemini AI (Mắt Thần & Hội đồng)", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Text(
                    text = "Nhập Gemini API Key (miễn phí tại aistudio.google.com) để mở khóa Mắt Thần AI Camera, Hội đồng 3 Chuyên gia và trò chuyện siêu tự nhiên.",
                    fontSize = 12.sp,
                    color = Color(0xFF475569)
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Gemini API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        prefs.geminiApiKey = apiKey
                        feedbackMsg = if (apiKey.isBlank()) "Đã xóa Gemini API Key." else "Đã lưu Gemini API Key! Mắt Thần AI & Hội đồng đã sẵn sàng!"
                    }
                ) {
                    Text("Lưu API Key")
                }
            }
        }

        Text("👨‍👧 Mạng lưới Linh vật Gia đình (Bố/Mẹ ↔ Con)", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Text(
                    text = relayStatus,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (relayConnected) Color(0xFF15803D) else Color(0xFF64748B)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = role == FamilyRole.PARENT,
                        onClick = {
                            role = FamilyRole.PARENT
                            prefs.role = FamilyRole.PARENT
                            deviceId = "dev_parent_01"
                            prefs.deviceId = deviceId
                        },
                        label = { Text("👨 Máy Bố/Mẹ") }
                    )
                    FilterChip(
                        selected = role == FamilyRole.CHILD,
                        onClick = {
                            role = FamilyRole.CHILD
                            prefs.role = FamilyRole.CHILD
                            deviceId = "dev_child_01"
                            prefs.deviceId = deviceId
                        },
                        label = { Text("🧒 Máy Con") }
                    )
                }

                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("Family Relay Server URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (role == FamilyRole.PARENT) {
                    OutlinedTextField(
                        value = familyName,
                        onValueChange = { familyName = it },
                        label = { Text("Tên gia đình") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            prefs.backendUrl = serverUrl
                            scope.launch {
                                feedbackMsg = "Đang tạo nhóm gia đình..."
                                val created = relayClient.createFamily(serverUrl, familyName)
                                created.onSuccess { info ->
                                    familyId = info.familyId
                                    inviteCode = info.inviteCode
                                    prefs.familyId = info.familyId
                                    prefs.inviteCode = info.inviteCode
                                    val joined = relayClient.joinFamily(
                                        serverUrl,
                                        info.inviteCode,
                                        deviceId,
                                        FamilyRole.PARENT,
                                        "Máy Phụ huynh"
                                    )
                                    joined.onSuccess {
                                        feedbackMsg = "Tạo thành công! Mã mời cho máy Con: ${info.inviteCode}"
                                        onConnectRelay()
                                    }.onFailure { e ->
                                        feedbackMsg = "Đã tạo mã ${info.inviteCode} nhưng lỗi join: ${e.message}"
                                    }
                                }.onFailure { e ->
                                    feedbackMsg = "Không kết nối được Server: ${e.message}"
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("1. Tạo gia đình & lấy Mã mời 6 ký tự")
                    }
                }

                OutlinedTextField(
                    value = inviteCode,
                    onValueChange = { inviteCode = it.uppercase() },
                    label = { Text("Mã mời 6 ký tự (nhập trên máy Con)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = deviceId,
                    onValueChange = { deviceId = it },
                    label = { Text("Device ID máy này") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (role == FamilyRole.PARENT) {
                    OutlinedTextField(
                        value = childDeviceId,
                        onValueChange = { childDeviceId = it },
                        label = { Text("Device ID máy Con cần gọi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            prefs.backendUrl = serverUrl
                            prefs.inviteCode = inviteCode
                            prefs.deviceId = deviceId
                            prefs.targetChildDeviceId = childDeviceId
                            scope.launch {
                                if (inviteCode.isNotBlank()) {
                                    feedbackMsg = "Đang ghép đôi với mã $inviteCode..."
                                    val res = relayClient.joinFamily(
                                        serverUrl,
                                        inviteCode,
                                        deviceId,
                                        role,
                                        if (role == FamilyRole.PARENT) "Máy Phụ huynh" else "Máy Con"
                                    )
                                    res.onSuccess { joined ->
                                        familyId = joined.familyId
                                        prefs.familyId = joined.familyId
                                        feedbackMsg = "Ghép đôi thành công vào gia đình ${joined.familyId}!"
                                        onConnectRelay()
                                    }.onFailure { e ->
                                        feedbackMsg = "Lỗi ghép đôi: ${e.message}"
                                    }
                                } else if (familyId.isNotBlank()) {
                                    prefs.familyId = familyId
                                    onConnectRelay()
                                } else {
                                    feedbackMsg = "Vui lòng bấm Tạo gia đình hoặc nhập Mã mời 6 ký tự."
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Ghép đôi & Kết nối")
                    }

                    if (relayConnected) {
                        OutlinedButton(onClick = onDisconnectRelay) {
                            Text("Ngắt")
                        }
                    }
                }

                if (role == FamilyRole.PARENT) {
                    Text("Lệnh siêu tốc tới Linh vật Máy Con:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Button(
                        onClick = {
                            onRemoteFamilySkill(
                                "device.location.ensure",
                                "Bố/Mẹ nhờ linh vật kiểm tra và bật định vị GPS trên máy con nhé!"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("📍 Kiểm tra & Bật định vị máy con")
                    }
                    Button(
                        onClick = {
                            onRemoteFamilySkill(
                                "device.find.ring",
                                "Bố/Mẹ đang tìm điện thoại của con nè!"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🔔 Đổ chuông lớn tìm máy con")
                    }
                    Button(
                        onClick = {
                            onRemoteFamilySkill(
                                "automation.routine",
                                "Chế độ đi ngủ — Bố/Mẹ nhắc con nghỉ ngơi đi ngủ sớm nhé!"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🌙 Nhắc máy con vào Chế độ đi ngủ")
                    }
                }

                if (feedbackMsg.isNotBlank()) {
                    Text(
                        text = feedbackMsg,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
