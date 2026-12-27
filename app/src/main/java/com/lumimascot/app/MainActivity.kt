package com.lumimascot.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.RingtoneManager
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
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.lumimascot.app.brain.GeminiClient
import com.lumimascot.app.brain.MascotBrain
import com.lumimascot.app.brain.ProactiveCompanionEngine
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
import com.lumimascot.app.skills.LiveInterpreterSkill
import com.lumimascot.app.skills.MeetingSecretarySkill
import com.lumimascot.app.skills.NotificationDigestSkill
import com.lumimascot.app.skills.QuickNoteSkill
import com.lumimascot.app.skills.ReminderSkill
import com.lumimascot.app.skills.ScamShieldSkill
import com.lumimascot.app.skills.SmartDraftSkill
import com.lumimascot.app.skills.TimeCapsuleSkill
import com.lumimascot.app.skills.VisionEyeSkill
import com.lumimascot.app.skills.VolumeControlSkill
import com.lumimascot.app.skills.WebSearchSkill
import com.lumimascot.app.system.ClapFinderEngine
import com.lumimascot.app.system.LumiNotificationListenerService
import com.lumimascot.app.system.ShakeDetector
import com.lumimascot.app.system.SixthSenseMonitor
import com.lumimascot.app.ui.components.LumiExecutiveDeskStage
import com.lumimascot.app.ui.components.MascotAvatar
import com.lumimascot.app.ui.theme.LumiMascotTheme
import com.lumimascot.app.voice.VoiceManager
import kotlinx.coroutines.delay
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
    private lateinit var proactiveEngine: ProactiveCompanionEngine
    private var shakeDetector: ShakeDetector? = null
    private var sixthSenseMonitor: SixthSenseMonitor? = null
    private var clapFinderEngine: ClapFinderEngine? = null

    private val voiceEnabledState = mutableStateOf(true)
    private val partialSpeechState = mutableStateOf("")
    private val relayStatusState = mutableStateOf("Chưa kết nối Family Relay (đang dùng chế độ mô phỏng cục bộ)")
    private val relayConnectedState = mutableStateOf(false)
    private val liveMessages = mutableStateListOf<ChatBubble>()
    private val personalMemoriesState = mutableStateListOf<String>()

    private var pendingMicAction: String? = null // "voice" | "clap" | "live_dialogue"
    private var consecutiveSilentTimeouts = 0
    private var pendingVisionPrompt = "Hãy nhìn bức ảnh này, mô tả và giải thích hữu ích nhất bằng tiếng Việt."

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true
        if (micGranted) {
            when (pendingMicAction) {
                "voice" -> startVoiceCapture()
                "clap" -> enableClapFinderInternal(true)
                "live_dialogue" -> enableLiveDialogueInternal(true)
            }
        }
        pendingMicAction = null
    }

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
        personalMemoriesState.addAll(prefs.getPersonalMemories())

        MascotStateBus.restoreAffection(prefs.affectionScore)
        MascotStateBus.setAutoReadNotifications(prefs.autoReadNotifications)
        MascotStateBus.setScamShieldEnabled(prefs.scamShieldEnabled)
        MascotStateBus.setSixthSenseEnabled(prefs.sixthSenseEnabled)
        MascotStateBus.setClapFinderEnabled(prefs.clapFinderEnabled)
        MascotStateBus.setProactiveChatEnabled(prefs.proactiveChatEnabled)
        MascotStateBus.setGeminiConnected(prefs.geminiApiKey.isNotBlank())
        runCatching { MascotSuitStyle.valueOf(prefs.suitStyleName) }
            .onSuccess { MascotStateBus.restoreSuitStyle(it) }
        runCatching { MascotRenderMode.valueOf(prefs.renderModeName) }
            .onSuccess { MascotStateBus.restoreRenderMode(it) }

        voiceManager = VoiceManager(this)
        geminiClient = GeminiClient(apiKeyProvider = { prefs.geminiApiKey })

        // Khiên chống lừa đảo 24/7 trên mọi thông báo Zalo/SMS đến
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

        // Lắc điện thoại đánh thức Lumi
        shakeDetector = ShakeDetector(this) {
            val greet = "Ối! Sếp lắc nhẹ thôi kẻo đổ cốc cà phê trên bàn em! Sếp cần gì ạ?"
            MascotStateBus.updateMood(MascotMood.HAPPY, greet)
            voiceManager.speak(greet, MascotMood.HAPPY, voiceEnabledState.value)
        }

        // Giác quan thứ 6 (Ánh sáng môi trường + Nhiệt độ pin)
        sixthSenseMonitor = SixthSenseMonitor(this) { alertMsg, mood ->
            MascotStateBus.updateMood(mood, alertMsg)
            liveMessages.add(ChatBubble(isUser = false, text = "🔮 $alertMsg"))
            voiceManager.speak(alertMsg, mood, voiceEnabledState.value)
        }

        // Cảm biến VỖ TAY 2 CÁI TÌM MÁY RẢNH TAY (không cần chạm vào điện thoại!)
        clapFinderEngine = ClapFinderEngine(this, lifecycleScope) {
            triggerHandsFreeFoundAlert()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }

        val registry = SkillRegistry().apply {
            register(
                LiveInterpreterSkill(geminiClient) { translated, locale ->
                    voiceManager.speakInLocale(translated, locale, voiceEnabledState.value) {
                        scheduleNextLiveListenIfActive()
                    }
                }
            )
            register(MeetingSecretarySkill(geminiClient, prefs))
            register(SmartDraftSkill(geminiClient, prefs))
            register(VisionEyeSkill { prompt -> launchVisionEye(prompt) })
            register(CouncilOfMindsSkill(geminiClient))
            register(ScamShieldSkill(geminiClient))
            register(TimeCapsuleSkill(prefs))
            register(FindDeviceRingSkill(lifecycleScope))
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
            notesProvider = { prefs.getNotes() },
            personalMemoriesProvider = { prefs.getPersonalMemories() },
            onLearnedPersonalMemory = { newFact ->
                val updated = prefs.addPersonalMemory(newFact)
                personalMemoriesState.clear()
                personalMemoriesState.addAll(updated)
            }
        )

        // Động cơ Trí Tuệ Chủ Động: Lumi tự mở lời hỏi thăm sếp theo ngữ cảnh, không chờ sếp hỏi!
        proactiveEngine = ProactiveCompanionEngine(
            scope = lifecycleScope,
            brain = brain,
            onProactiveMessage = { question ->
                deliverProactiveQuestion(question)
            }
        )

        liveMessages.add(
            ChatBubble(
                isUser = false,
                text = "Xin chào sếp! Trợ lý Lumi v6.0 đã sẵn sàng GIAO TIẾP 2 CHIỀU CHỦ ĐỘNG 🎩🗣️\n" +
                    "• Bật nút '🗣️ Đàm thoại 2 chiều' để trò chuyện liên hoàn rảnh tay (em nói xong tự nghe tiếp).\n" +
                    "• Em cũng sẽ tự chủ động hỏi thăm & gợi chuyện thông minh khi sếp đang rảnh nhé!"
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
                    geminiClient = geminiClient,
                    relayClient = relayClient,
                    messages = liveMessages,
                    personalMemories = personalMemoriesState,
                    partialSpeech = partialSpeechState.value,
                    voiceEnabled = voiceEnabledState.value,
                    relayConnected = relayConnectedState.value,
                    relayStatus = relayStatusState.value,
                    onSendCommand = { executeUserCommand(it) },
                    onMicClick = { toggleVoiceListening() },
                    onToggleLiveDialogue = { toggleLiveDialogue() },
                    onTriggerProactiveNow = { proactiveEngine.triggerProactiveNow() },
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
                        proactiveEngine.recordUserActivity()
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
                    onToggleClapFinder = { enabled ->
                        requestToggleClapFinder(enabled)
                    },
                    onToggleProactiveChat = { enabled ->
                        prefs.proactiveChatEnabled = enabled
                        MascotStateBus.setProactiveChatEnabled(enabled)
                        if (enabled) proactiveEngine.start() else proactiveEngine.stop()
                    },
                    onApiKeyVerified = { reply ->
                        MascotStateBus.setGeminiConnected(true)
                        voiceManager.speak(reply, MascotMood.HAPPY, voiceEnabledState.value)
                    },
                    onClearMemories = {
                        prefs.clearPersonalMemories()
                        personalMemoriesState.clear()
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

    /**
     * Phản ứng RẢNH TAY khi nghe thấy 2 tiếng VỖ TAY liên tiếp:
     * Chớp đèn pin SOS + Đổ chuông + Lumi gọi to "Sếp ơi em ở ngay đây nè!"
     */
    private fun triggerHandsFreeFoundAlert() {
        val shout = "Sếp ơi! Em ở ngay đây nè! Nghe tiếng vỗ tay của sếp là em lên tiếng liền!"
        MascotStateBus.updateMood(MascotMood.ALERT, "👏 $shout")
        liveMessages.add(ChatBubble(isUser = false, text = "👏 [Tìm máy rảnh tay] $shout"))
        voiceManager.speak(shout, MascotMood.ALERT, enabled = true)

        lifecycleScope.launch {
            // Đổ chuông nhẹ 3.5 giây + nhấp nháy đèn pin 6 nhịp để dễ nhìn thấy trong bóng tối
            val ringtone = runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                RingtoneManager.getRingtone(applicationContext, uri)?.also { rt ->
                    rt.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .build()
                    rt.play()
                }
            }.getOrNull()

            repeat(6) { idx ->
                FlashlightSkill.setTorch(this@MainActivity, idx % 2 == 0)
                delay(380L)
            }
            FlashlightSkill.setTorch(this@MainActivity, false)
            delay(1000L)
            runCatching { ringtone?.stop() }
        }
    }

    private fun requestToggleClapFinder(enabled: Boolean) {
        if (!enabled) {
            enableClapFinderInternal(false)
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingMicAction = "clap"
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
        }
        enableClapFinderInternal(true)
    }

    private fun enableClapFinderInternal(enabled: Boolean) {
        prefs.clapFinderEnabled = enabled
        MascotStateBus.setClapFinderEnabled(enabled)
        if (enabled) {
            val started = clapFinderEngine?.start() == true
            if (started) {
                val msg = "👏 Đã bật Tìm máy Rảnh tay! Bất cứ khi nào quên máy ở đâu, sếp chỉ cần VỖ TAY 2 CÁI liên tiếp là em chớp đèn pin và gọi to ngay!"
                liveMessages.add(ChatBubble(isUser = false, text = msg))
                voiceManager.speak(msg, MascotMood.HAPPY, voiceEnabledState.value)
            }
        } else {
            clapFinderEngine?.stop()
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
        if (prefs.proactiveChatEnabled) proactiveEngine.start()
        if (prefs.clapFinderEnabled && !MascotStateBus.state.value.isListening) {
            clapFinderEngine?.start()
        }
    }

    override fun onPause() {
        super.onPause()
        shakeDetector?.stop()
        sixthSenseMonitor?.stop()
        proactiveEngine.stop()
        if (MascotStateBus.state.value.liveDialogueActive) {
            enableLiveDialogueInternal(false)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_AUTO_LISTEN, false)) {
            toggleVoiceListening()
        }
    }

    /**
     * Lumi CHỦ ĐỘNG mở lời hỏi chuyện sếp trước (không đợi sếp hỏi!).
     * Nếu đang bật chế độ Đàm thoại 2 chiều, nói xong Lumi tự mở micro nghe sếp trả lời!
     */
    private fun deliverProactiveQuestion(question: String) {
        liveMessages.add(ChatBubble(isUser = false, text = "💬 $question"))
        MascotStateBus.updateMood(MascotMood.HAPPY, "💬 $question")
        voiceManager.speak(question, MascotMood.HAPPY, voiceEnabledState.value) {
            scheduleNextLiveListenIfActive()
        }
    }

    private fun toggleLiveDialogue() {
        val currentlyActive = MascotStateBus.state.value.liveDialogueActive
        if (currentlyActive) {
            enableLiveDialogueInternal(false)
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingMicAction = "live_dialogue"
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
        }
        enableLiveDialogueInternal(true)
    }

    private fun enableLiveDialogueInternal(enabled: Boolean) {
        consecutiveSilentTimeouts = 0
        MascotStateBus.setLiveDialogueActive(enabled)
        if (enabled) {
            proactiveEngine.recordUserActivity()
            // Bật loa tự động để sếp nghe được cuộc trò chuyện 2 chiều
            if (!voiceEnabledState.value) {
                voiceEnabledState.value = true
                prefs.voiceReplyEnabled = true
            }
            // Lumi chủ động mở đầu cuộc trò chuyện bằng 1 câu hỏi thông minh rồi tự mở micro lắng nghe!
            proactiveEngine.triggerProactiveNow()
        } else {
            voiceManager.stopListening()
            partialSpeechState.value = ""
            MascotStateBus.updateMood(MascotMood.IDLE, "Đã dừng Đàm thoại 2 chiều. Cần gọi em cứ bấm Micro nhé!")
            if (prefs.clapFinderEnabled) clapFinderEngine?.start()
        }
    }

    private fun scheduleNextLiveListenIfActive() {
        if (!MascotStateBus.state.value.liveDialogueActive) return
        lifecycleScope.launch {
            delay(550L)
            if (MascotStateBus.state.value.liveDialogueActive && !MascotStateBus.state.value.isListening) {
                startVoiceCapture()
            }
        }
    }

    private fun executeUserCommand(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        proactiveEngine.recordUserActivity()
        consecutiveSilentTimeouts = 0
        liveMessages.add(ChatBubble(isUser = true, text = cleaned))
        MascotStateBus.updateMood(MascotMood.WORKING, "🧠 Đang suy nghĩ & lập kế hoạch...")

        lifecycleScope.launch {
            val result = brain.handleUserInput(this@MainActivity, cleaned)
            MascotStateBus.updateMood(result.mood, result.replyText)
            liveMessages.add(ChatBubble(isUser = false, text = result.replyText))

            if (result.metadata["stopLiveDialogue"] == "true") {
                MascotStateBus.setLiveDialogueActive(false)
            }

            if (result.metadata["spokenExternally"] != "true") {
                voiceManager.speak(result.replyText, result.mood, voiceEnabledState.value) {
                    scheduleNextLiveListenIfActive()
                }
            }
        }
    }

    private fun toggleVoiceListening() {
        proactiveEngine.recordUserActivity()
        if (MascotStateBus.state.value.isListening) {
            voiceManager.stopListening()
            partialSpeechState.value = ""
            if (prefs.clapFinderEnabled) clapFinderEngine?.start()
            return
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingMicAction = "voice"
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
        }

        startVoiceCapture()
    }

    private fun startVoiceCapture() {
        clapFinderEngine?.stop()
        partialSpeechState.value = if (MascotStateBus.state.value.liveDialogueActive) {
            "🗣️ Đàm thoại 2 chiều — Mời sếp nói..."
        } else {
            "Đang nghe sếp nói..."
        }
        voiceManager.startListening(
            onPartialResult = { partial ->
                partialSpeechState.value = partial
                MascotStateBus.setBubble("🎙️ $partial")
            },
            onFinalResult = { spoken ->
                partialSpeechState.value = ""
                if (prefs.clapFinderEnabled && !MascotStateBus.state.value.liveDialogueActive) {
                    clapFinderEngine?.start()
                }
                executeUserCommand(spoken)
            },
            onError = { errMsg ->
                partialSpeechState.value = ""
                val isSilentTimeout = errMsg == "NO_MATCH" || errMsg == "SPEECH_TIMEOUT"
                if (MascotStateBus.state.value.liveDialogueActive && isSilentTimeout) {
                    consecutiveSilentTimeouts++
                    if (consecutiveSilentTimeouts >= 2) {
                        enableLiveDialogueInternal(false)
                        liveMessages.add(
                            ChatBubble(
                                isUser = false,
                                text = "Em thấy sếp đang bận nên tạm dừng Đàm thoại 2 chiều nhé. Khi nào rảnh sếp bấm lại '🗣️ Đàm thoại 2 chiều' nha!"
                            )
                        )
                    } else {
                        scheduleNextLiveListenIfActive()
                    }
                    return@startListening
                }

                if (prefs.clapFinderEnabled) clapFinderEngine?.start()
                val displayErr = when (errMsg) {
                    "NO_MATCH" -> "Em chưa nghe rõ sếp nói gì, sếp thử lại nhé!"
                    "SPEECH_TIMEOUT" -> "Em chưa nghe thấy giọng nói nào."
                    else -> errMsg
                }
                MascotStateBus.updateMood(MascotMood.ALERT, displayErr)
                liveMessages.add(ChatBubble(isUser = false, text = displayErr))
            }
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        LumiNotificationListenerService.onLiveNotificationArrived = null
        if (::proactiveEngine.isInitialized) proactiveEngine.stop()
        shakeDetector?.stop()
        sixthSenseMonitor?.stop()
        clapFinderEngine?.stop()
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
    geminiClient: GeminiClient,
    relayClient: FamilyRelayClient,
    messages: List<ChatBubble>,
    personalMemories: List<String>,
    partialSpeech: String,
    voiceEnabled: Boolean,
    relayConnected: Boolean,
    relayStatus: String,
    onSendCommand: (String) -> Unit,
    onMicClick: () -> Unit,
    onToggleLiveDialogue: () -> Unit,
    onTriggerProactiveNow: () -> Unit,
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
    onToggleClapFinder: (Boolean) -> Unit,
    onToggleProactiveChat: (Boolean) -> Unit,
    onApiKeyVerified: (String) -> Unit,
    onClearMemories: () -> Unit,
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
                    icon = { Icon(Icons.Filled.SmartToy, contentDescription = "Văn phòng Lumi") },
                    label = { Text("Văn phòng AI") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Filled.AutoAwesome, contentDescription = "Siêu Năng Lực") },
                    label = { Text("Siêu Năng Lực") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Filled.FamilyRestroom, contentDescription = "AI & Gia đình") },
                    label = { Text("AI & Gia đình") }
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
                    onToggleLiveDialogue = onToggleLiveDialogue,
                    onTriggerProactiveNow = onTriggerProactiveNow,
                    onVisionEyeClick = onVisionEyeClick,
                    onToggleVoiceReply = onToggleVoiceReply,
                    onSelectSuit = onSelectSuit,
                    onSelectRenderMode = onSelectRenderMode,
                    onPetMascot = onPetMascot,
                    onToggleOverlay = onToggleOverlay,
                    hasOverlayPermission = hasOverlayPermission,
                    onOpenAiSetup = { selectedTab = 2 }
                )
                1 -> SkillsShowcaseTab(
                    onTrySkill = { command ->
                        selectedTab = 0
                        onSendCommand(command)
                    }
                )
                2 -> FamilyAndAiSettingsTab(
                    prefs = prefs,
                    geminiClient = geminiClient,
                    relayClient = relayClient,
                    personalMemories = personalMemories,
                    relayConnected = relayConnected,
                    relayStatus = relayStatus,
                    onOpenNotificationAccess = onOpenNotificationAccess,
                    onToggleAutoReadNotif = onToggleAutoReadNotif,
                    onToggleScamShield = onToggleScamShield,
                    onToggleSixthSense = onToggleSixthSense,
                    onToggleClapFinder = onToggleClapFinder,
                    onToggleProactiveChat = onToggleProactiveChat,
                    onApiKeyVerified = onApiKeyVerified,
                    onClearMemories = onClearMemories,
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
    onToggleLiveDialogue: () -> Unit,
    onTriggerProactiveNow: () -> Unit,
    onVisionEyeClick: () -> Unit,
    onToggleVoiceReply: (Boolean) -> Unit,
    onSelectSuit: (MascotSuitStyle) -> Unit,
    onSelectRenderMode: (MascotRenderMode) -> Unit,
    onPetMascot: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    hasOverlayPermission: () -> Boolean,
    onOpenAiSetup: () -> Unit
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
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                if (liveState.renderMode == MascotRenderMode.EXECUTIVE_DESK) {
                    val statusTag = when {
                        liveState.liveDialogueActive -> "🗣️ Đàm thoại 2 chiều"
                        liveState.focusRemainingSeconds > 0 -> {
                            val m = liveState.focusRemainingSeconds / 60
                            val s = liveState.focusRemainingSeconds % 60
                            String.format("🔥 %02d:%02d", m, s)
                        }
                        liveState.clapFinderEnabled -> "👏 Tìm máy: Bật"
                        liveState.geminiConnected -> "🧠 Gemini AI: Sẵn sàng"
                        else -> "⚠️ Chạm gắn AI Key"
                    }
                    LumiExecutiveDeskStage(
                        mood = liveState.mood,
                        suitStyle = liveState.suitStyle,
                        isListening = liveState.isListening,
                        isSpeaking = liveState.isSpeaking,
                        height = 190.dp,
                        statusBadge = statusTag,
                        onPet = onPetMascot
                    )
                } else {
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
                        Column(modifier = Modifier.padding(start = 10.dp).weight(1f)) {
                            Text("Lumi 3D v6.0", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text(
                                text = if (liveState.renderMode == MascotRenderMode.TRUE_360_3D) {
                                    "👆 Vuốt trực tiếp lên Lumi để xoay 360°!"
                                } else {
                                    "Chạm vào Lumi để vuốt ve nhé ✨"
                                },
                                fontSize = 12.sp,
                                color = Color(0xFF4F46E5)
                            )
                            Text(
                                text = "🌡️ ${liveState.batteryTempC}°C • 💡 ${liveState.ambientLux.toInt()} lux",
                                fontSize = 11.sp,
                                color = Color(0xFF475569)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Hàng điều khiển chính: Đàm thoại 2 chiều rảnh tay + Thả màn hình + AI Key + Loa
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onToggleLiveDialogue,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (liveState.liveDialogueActive) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1.15f)
                    ) {
                        Text(
                            if (liveState.liveDialogueActive) "🟢 Đang nói 2 chiều" else "🗣️ Đàm thoại 2 chiều",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (liveState.overlayActive) {
                                onToggleOverlay(false)
                            } else {
                                onToggleOverlay(true)
                                if (hasOverlayPermission()) MascotStateBus.setOverlayActive(true)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(if (liveState.overlayActive) "Thu về" else "Thả nổi", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenAiSetup,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            if (liveState.geminiConnected) "✅ AI" else "🔑 Key",
                            fontSize = 11.sp,
                            color = if (liveState.geminiConnected) Color(0xFF15803D) else Color(0xFFD97706)
                        )
                    }
                    IconButton(onClick = { onToggleVoiceReply(!voiceEnabled) }) {
                        Icon(
                            imageVector = if (voiceEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = "Bật/tắt giọng nói",
                            tint = if (voiceEnabled) MaterialTheme.colorScheme.primary else Color.Gray
                        )
                    }
                }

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
                                label = { Text(if (autoSpin360) "🔄 Tự xoay" else "✋ Vuốt tay", fontSize = 11.sp) }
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

        // Dải Siêu Năng Lực kỷ nguyên AI (gồm cả nút Lumi Chủ Động Hỏi Sếp ngay!)
        val quickPrompts = listOf(
            "⚡ Nhiệm vụ Đa bước" to "Tạo kế hoạch ôn tiếng Anh 15 phút cho con, lưu vào sổ tay, rồi đặt lịch nhắc sau 1 phút",
            "🌐 Phiên dịch Anh" to "Dịch sang tiếng Anh: Rất vui được gặp và hợp tác với bạn hôm nay",
            "✍️ Soạn & Copy Zalo" to "Viết giúp tôi tin nhắn từ chối khéo lời mời đi nhậu tối nay vì bận việc gia đình",
            "🏛️ Hội đồng 3 AI" to "Họp hội đồng về việc xây dựng thói quen đọc sách mỗi ngày cho trẻ nhỏ",
            "👁️ Mắt Thần AI" to "Mở mắt thần nhìn cái này",
            "🛡️ Quét Lừa Đảo" to "Kiểm tra lừa đảo: Công an gọi yêu cầu tải app VNeID file apk và gửi mã OTP"
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                AssistChip(
                    onClick = onTriggerProactiveNow,
                    label = { Text("💬 Lumi hỏi sếp", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                )
            }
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
                placeholder = { Text("Giao nhiệm vụ đa bước cho Lumi...") },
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
            SkillShowcaseItem("⚡", "Bộ Não Tự Chủ Đa Bước (MỚI)", "Giao 1 mục tiêu phức tạp -> Lumi tự chia nhỏ 2-4 bước và tự thực thi liên hoàn từ A đến Z", "Lập kế hoạch tập thể dục 15 phút mỗi sáng, lưu vào sổ tay và đặt lịch nhắc sau 1 phút"),
            SkillShowcaseItem("🌐", "Phiên Dịch Cabin 2 Chiều (MỚI)", "Dịch mượt sang Anh / Nhật / Hàn / Trung và PHÁT ÂM TRỰC TIẾP bằng giọng bản xứ", "Dịch sang tiếng Anh: Xin chào, tôi rất mong được hợp tác lâu dài với công ty bạn"),
            SkillShowcaseItem("🎙️", "Thư Ký Họp & Chốt Đầu Việc (MỚI)", "Nghe/đọc nội dung trao đổi dài -> tự rút ra 3 ý chính + danh sách đầu việc & lưu sổ tay", "Tóm tắt cuộc họp: Thứ 2 chốt báo giá khách hàng Nam, thứ 4 giao bản thiết kế, giao Minh phụ trách kiểm tra"),
            SkillShowcaseItem("✍️", "Soạn Thảo & Tự Copy Clipboard (MỚI)", "Soạn tin nhắn Zalo, email, đơn xin phép theo phong cách của sếp và copy sẵn để dán ngay", "Viết giúp tin nhắn xin phép cô giáo cho bé nghỉ học hôm nay vì hơi sốt nhẹ"),
            SkillShowcaseItem("🧠", "Trí Nhớ Tự Học Về Sếp (MỚI)", "Tự động trích xuất và nhớ mãi thông tin cá nhân/gia đình sếp nhắc tới để phục vụ chuẩn gu", "Tôi tên Minh, con trai tôi tên Bo 8 tuổi, hãy nhớ giúp tôi nhé"),
            SkillShowcaseItem("👁️", "Mắt Thần AI — Camera Vision", "Chụp bài tập của con, hóa đơn, nhãn thuốc, tài liệu tiếng Anh -> phân tích & đọc kết quả", "Mở mắt thần nhìn cái này"),
            SkillShowcaseItem("🏛️", "Hội Đồng 3 Chuyên Gia AI", "Phân thân thành Chiến lược gia + Tâm lý gia + Kẻ Phản biện tranh luận mọi quyết định khó", "Họp hội đồng về việc có nên đổi công việc mới lương cao hơn nhưng xa nhà"),
            SkillShowcaseItem("🛡️", "Khiên Chống Lừa Đảo 24/7", "Tự quét tin nhắn Zalo/SMS đến (VNeID giả, đòi OTP, link lạ) và báo động đỏ bằng giọng nói", "Kiểm tra lừa đảo: Bạn được tuyển cộng tác viên việc nhẹ lương cao, bấm link bit.ly nhận thưởng"),
            SkillShowcaseItem("⏳", "Hộp Thời Gian Ký Ức Gia Đình", "Niêm phong lời nhắn kèm ngày giờ gửi cho tương lai của bản thân và con cái", "Hộp thời gian: Chúc con trai luôn mạnh khỏe và học giỏi"),
            SkillShowcaseItem("📩", "Đọc Thông Báo Rảnh Tay", "Đọc tin nhắn Zalo/SMS đến khi đang lái xe hoặc bận tay", "Đọc thông báo mới"),
            SkillShowcaseItem("🔥", "Đồng Hồ Tập Trung Pomodoro", "Bám trực tiếp trên đầu linh vật nổi ở mọi ứng dụng và chúc mừng khi hết giờ", "Tập trung 25 phút"),
            SkillShowcaseItem("👨‍👧", "Mạng Lưới Linh Vật Gia Đình", "Kết nối máy Bố/Mẹ ↔ máy Con kiểm tra định vị GPS & tìm máy con từ xa", "Kết nối linh vật máy con kiểm tra định vị")
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text(
                text = "Siêu Năng Lực Kỷ Nguyên AI",
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
            Text(
                text = "Chạm bất kỳ thẻ nào để Trợ lý Lumi tự lập kế hoạch & thực thi ngay!",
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
    geminiClient: GeminiClient,
    relayClient: FamilyRelayClient,
    personalMemories: List<String>,
    relayConnected: Boolean,
    relayStatus: String,
    onOpenNotificationAccess: () -> Unit,
    onToggleAutoReadNotif: (Boolean) -> Unit,
    onToggleScamShield: (Boolean) -> Unit,
    onToggleSixthSense: (Boolean) -> Unit,
    onToggleClapFinder: (Boolean) -> Unit,
    onToggleProactiveChat: (Boolean) -> Unit,
    onApiKeyVerified: (String) -> Unit,
    onClearMemories: () -> Unit,
    onConnectRelay: () -> Unit,
    onDisconnectRelay: () -> Unit,
    onRemoteFamilySkill: (skillId: String, reason: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val liveState by MascotStateBus.state.collectAsState()

    // Khởi tạo từ prefs đã lưu và cập nhật phản hồi NGAY TRONG THẺ GEMINI
    var apiKeyInput by remember { mutableStateOf(prefs.geminiApiKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var savedKeyMasked by remember {
        mutableStateOf(maskApiKey(prefs.geminiApiKey))
    }
    var aiKeyFeedback by remember { mutableStateOf("") }
    var aiKeyIsError by remember { mutableStateOf(false) }
    var isTestingKey by remember { mutableStateOf(false) }

    var serverUrl by remember { mutableStateOf(prefs.backendUrl) }
    var familyName by remember { mutableStateOf("Gia đình của tôi") }
    var inviteCode by remember { mutableStateOf(prefs.inviteCode) }
    var familyId by remember { mutableStateOf(prefs.familyId) }
    var deviceId by remember { mutableStateOf(prefs.deviceId) }
    var childDeviceId by remember { mutableStateOf(prefs.targetChildDeviceId) }
    var role by remember { mutableStateOf(prefs.role) }
    var familyFeedback by remember { mutableStateOf("") }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // === 1. KẾT NỐI GOOGLE GEMINI AI (ĐẶT LÊN ĐẦU TIÊN + HIỂN THỊ TRẠNG THÁI LƯU RÕ RÀNG!) ===
        Text("🧠 Kết nối Não bộ Google Gemini AI", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Text(
                    text = if (savedKeyMasked.isNotBlank()) {
                        "✅ ĐÃ LƯU MÃ TRONG MÁY: $savedKeyMasked"
                    } else {
                        "⚠️ Chưa lưu Gemini API Key (đang chạy chế độ ngoại tuyến)"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (savedKeyMasked.isNotBlank()) Color(0xFF15803D) else Color(0xFFD97706),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (savedKeyMasked.isNotBlank()) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("Dán Google Gemini API Key (bắt đầu bằng AIza...)") },
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = "Hiện/Ẩn mã"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !isTestingKey,
                        onClick = {
                            val cleanKey = apiKeyInput.trim()
                            prefs.geminiApiKey = cleanKey
                            val verifiedFromDisk = prefs.geminiApiKey
                            savedKeyMasked = maskApiKey(verifiedFromDisk)
                            MascotStateBus.setGeminiConnected(verifiedFromDisk.isNotBlank())

                            if (verifiedFromDisk.isEmpty()) {
                                aiKeyIsError = false
                                aiKeyFeedback = "Đã xóa API Key khỏi máy."
                                return@Button
                            }

                            isTestingKey = true
                            aiKeyIsError = false
                            aiKeyFeedback = "💾 Đã lưu mã vào bộ nhớ máy! Đang gọi kiểm tra kết nối Google Gemini..."
                            scope.launch {
                                val res = geminiClient.testApiKey(verifiedFromDisk)
                                isTestingKey = false
                                res.onSuccess { reply ->
                                    aiKeyIsError = false
                                    aiKeyFeedback = "✅ LƯU & KẾT NỐI THÀNH CÔNG! Lumi nói: \"$reply\""
                                    onApiKeyVerified(reply)
                                }.onFailure { err ->
                                    aiKeyIsError = true
                                    aiKeyFeedback = "💾 Đã lưu mã nhưng Google báo lỗi khi gọi thử: ${err.message}"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isTestingKey) "Đang kiểm tra..." else "💾 Lưu & Kiểm tra AI ngay")
                    }

                    if (savedKeyMasked.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                apiKeyInput = ""
                                prefs.geminiApiKey = ""
                                savedKeyMasked = ""
                                MascotStateBus.setGeminiConnected(false)
                                aiKeyIsError = false
                                aiKeyFeedback = "Đã xóa API Key."
                            }
                        ) {
                            Text("Xóa")
                        }
                    }
                }

                if (aiKeyFeedback.isNotBlank()) {
                    Text(
                        text = aiKeyFeedback,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (aiKeyIsError) Color(0xFFDC2626) else Color(0xFF15803D)
                    )
                }
            }
        }

        // === 2. GIAO TIẾP CHỦ ĐỘNG, TÌM MÁY RẢNH TAY & KHIÊN BẢO VỆ ===
        Text("💬 Chủ Động Hỏi Chuyện & Khiên Bảo Vệ", fontWeight = FontWeight.Bold, fontSize = 18.sp)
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
                        Text("💬 Lumi chủ động bắt chuyện & hỏi thăm", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Khi sếp rảnh rỗi, Lumi tự quan sát thời gian, ký ức và ghi chú để chủ động mở lời hỏi chuyện thông minh.",
                            fontSize = 12.sp,
                            color = Color(0xFF475569)
                        )
                    }
                    Switch(
                        checked = liveState.proactiveChatEnabled,
                        onCheckedChange = { onToggleProactiveChat(it) }
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("👏 Vỗ tay 2 cái tìm máy (Rảnh tay)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Không cần chạm điện thoại! Vỗ tay 2 cái liên tiếp, Lumi tự chớp đèn pin + đổ chuông + gọi to vị trí.",
                            fontSize = 12.sp,
                            color = Color(0xFF475569)
                        )
                    }
                    Switch(
                        checked = liveState.clapFinderEnabled,
                        onCheckedChange = { onToggleClapFinder(it) }
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("🛡️ Khiên Chống Lừa Đảo 24/7", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Tự quét tin nhắn Zalo/SMS đến (VNeID giả, đòi OTP, link lạ) — đã chặn: ${liveState.scamAlertsCount}.",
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
                        Text("🔮 Giác Quan Thứ 6 (Ánh sáng & Nhiệt độ)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Tự nhắc bật đèn pin khi trời tối & cảnh báo máy quá nóng (>42°C).",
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
                        Text("📩 Tự động đọc to thông báo đến", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Đọc tin nhắn Zalo/SMS đến khi đang lái xe hoặc bận tay.",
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
                    Text("Cấp quyền Đọc Thông Báo & Chống Lừa Đảo")
                }
            }
        }

        // === 3. HỒ SƠ TRÍ NHỚ TỰ HỌC VỀ SẾP & GIA ĐÌNH ===
        Text("🧬 Hồ sơ Trí nhớ Tự học (${personalMemories.size})", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                if (personalMemories.isEmpty()) {
                    Text(
                        text = "Lumi sẽ tự động học tên, gia đình, sở thích của sếp trong lúc trò chuyện (khi đã gắn Gemini API Key) để phục vụ ngày càng thấu hiểu hơn.",
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                } else {
                    personalMemories.forEach { fact ->
                        Text(text = "• $fact", fontSize = 13.sp, color = Color(0xFF0F172A))
                    }
                    TextButton(onClick = onClearMemories) {
                        Text("Xóa hồ sơ trí nhớ")
                    }
                }
            }
        }

        // === 4. MẠNG LƯỚI LINH VẬT GIA ĐÌNH (BỐ/MẸ ↔ CON) ===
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
                                familyFeedback = "Đang tạo nhóm gia đình..."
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
                                        familyFeedback = "Tạo thành công! Mã mời cho máy Con: ${info.inviteCode}"
                                        onConnectRelay()
                                    }.onFailure { e ->
                                        familyFeedback = "Đã tạo mã ${info.inviteCode} nhưng lỗi join: ${e.message}"
                                    }
                                }.onFailure { e ->
                                    familyFeedback = "Không kết nối được Server: ${e.message}"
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
                                    familyFeedback = "Đang ghép đôi với mã $inviteCode..."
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
                                        familyFeedback = "Ghép đôi thành công vào gia đình ${joined.familyId}!"
                                        onConnectRelay()
                                    }.onFailure { e ->
                                        familyFeedback = "Lỗi ghép đôi: ${e.message}"
                                    }
                                } else if (familyId.isNotBlank()) {
                                    prefs.familyId = familyId
                                    onConnectRelay()
                                } else {
                                    familyFeedback = "Vui lòng bấm Tạo gia đình hoặc nhập Mã mời 6 ký tự."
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
                    Text("Điều khiển từ xa sang Linh vật Máy Con:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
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
                                "Bố/Mẹ đang gọi chuông tìm điện thoại của con nè!"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🔔 Đổ chuông lớn tìm máy con từ xa")
                    }
                }

                if (familyFeedback.isNotBlank()) {
                    Text(
                        text = familyFeedback,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

private fun maskApiKey(key: String): String {
    val clean = key.trim()
    if (clean.isEmpty()) return ""
    return if (clean.length <= 10) "****${clean.takeLast(3)}" else "${clean.take(6)}••••${clean.takeLast(4)}"
}
