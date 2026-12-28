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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.style.TextDecoration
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
import com.lumimascot.app.model.TaskPriority
import com.lumimascot.app.model.WorkTask
import com.lumimascot.app.network.FamilyRelayClient
import com.lumimascot.app.overlay.MascotOverlayService
import com.lumimascot.app.skills.AppLauncherSkill
import com.lumimascot.app.skills.CalendarScheduleSkill
import com.lumimascot.app.skills.CommunicationSkill
import com.lumimascot.app.skills.DeviceStatusSkill
import com.lumimascot.app.skills.EnsureLocationSkill
import com.lumimascot.app.skills.FamilyPingSkill
import com.lumimascot.app.skills.FlashlightSkill
import com.lumimascot.app.skills.FocusTimerSkill
import com.lumimascot.app.skills.LiveInterpreterSkill
import com.lumimascot.app.skills.MeetingSecretarySkill
import com.lumimascot.app.skills.QuickNoteSkill
import com.lumimascot.app.skills.ReminderSkill
import com.lumimascot.app.skills.SmartDraftSkill
import com.lumimascot.app.skills.VisionEyeSkill
import com.lumimascot.app.skills.WebSearchSkill
import com.lumimascot.app.skills.WorkTaskSkill
import com.lumimascot.app.ui.components.LumiExecutiveDeskStage
import com.lumimascot.app.ui.components.MascotAvatar
import com.lumimascot.app.ui.theme.LumiMascotTheme
import com.lumimascot.app.voice.LumiVoicePersona
import com.lumimascot.app.voice.VoiceEngineMode
import com.lumimascot.app.voice.VoiceManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

data class ChatBubble(val isUser: Boolean, val text: String)

class MainActivity : ComponentActivity() {

    private lateinit var prefs: LumiPreferences
    private lateinit var relayClient: FamilyRelayClient
    private lateinit var voiceManager: VoiceManager
    private lateinit var geminiClient: GeminiClient
    private lateinit var brain: MascotBrain
    private lateinit var proactiveEngine: ProactiveCompanionEngine

    private val voiceEnabledState = mutableStateOf(true)
    private val partialSpeechState = mutableStateOf("")
    private val selectedTabState = mutableIntStateOf(0)
    private val relayStatusState = mutableStateOf("Chưa kết nối Family Relay")
    private val relayConnectedState = mutableStateOf(false)

    private val liveMessages = mutableStateListOf<ChatBubble>()
    private val workTasksState = mutableStateListOf<WorkTask>()
    private val savedNotesState = mutableStateListOf<String>()

    private var pendingMicAction: String? = null // "voice" | "live_dialogue"
    private var consecutiveSilentTimeouts = 0
    private var pendingVisionPrompt = "Hãy đọc văn bản/tài liệu trong ảnh này, tóm tắt các ý chính và trích xuất các đầu việc cần làm."

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true
        if (micGranted) {
            when (pendingMicAction) {
                "voice" -> startVoiceCapture()
                "live_dialogue" -> enableLiveDialogueInternal(true)
            }
        }
        pendingMicAction = null
    }

    private val visionCameraLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap == null) {
            MascotStateBus.updateMood(MascotMood.IDLE, "Đã hủy quét tài liệu.")
            return@registerForActivityResult
        }
        analyzeCapturedPhoto(bitmap, pendingVisionPrompt)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = LumiPreferences(this)
        voiceEnabledState.value = prefs.voiceReplyEnabled
        refreshTasksAndNotesFromDisk()

        MascotStateBus.setProactiveChatEnabled(prefs.proactiveChatEnabled)
        MascotStateBus.setGeminiConnected(
            prefs.geminiApiKey.isNotBlank() && !prefs.geminiApiKey.startsWith("AQ.") && !prefs.geminiApiKey.startsWith("ya29.")
        )
        runCatching { MascotSuitStyle.valueOf(prefs.suitStyleName) }
            .onSuccess { MascotStateBus.restoreSuitStyle(it) }
        runCatching { MascotRenderMode.valueOf(prefs.renderModeName) }
            .onSuccess { MascotStateBus.restoreRenderMode(it) }

        voiceManager = VoiceManager(this, prefs)
        geminiClient = GeminiClient(apiKeyProvider = { prefs.geminiApiKey })

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }

        // Bộ 14 kỹ năng CHUYÊN XỬ LÝ CÔNG VIỆC (đã loại bỏ hoàn toàn các tính năng rườm rà!)
        val registry = SkillRegistry().apply {
            register(
                WorkTaskSkill(prefs) { updatedTasks ->
                    workTasksState.clear()
                    workTasksState.addAll(updatedTasks)
                }
            )
            register(CalendarScheduleSkill())
            register(
                ReminderSkill { _, _ ->
                    refreshTasksAndNotesFromDisk()
                }
            )
            register(MeetingSecretarySkill(geminiClient, prefs))
            register(SmartDraftSkill(geminiClient, prefs))
            register(
                LiveInterpreterSkill(geminiClient) { translated, locale ->
                    voiceManager.speakInLocale(translated, locale, voiceEnabledState.value) {
                        scheduleNextLiveListenIfActive()
                    }
                }
            )
            register(VisionEyeSkill { prompt -> launchVisionEye(prompt) })
            register(
                FocusTimerSkill(scope = lifecycleScope) { finishedTask ->
                    val msg = "Đã hoàn thành phiên làm việc tập trung ($finishedTask)!"
                    liveMessages.add(ChatBubble(isUser = false, text = "✅ $msg"))
                    voiceManager.speak(msg, MascotMood.HAPPY, voiceEnabledState.value)
                }
            )
            register(QuickNoteSkill(prefs))
            register(WebSearchSkill())
            register(CommunicationSkill())
            register(AppLauncherSkill())
            register(FlashlightSkill())
            register(DeviceStatusSkill())
            register(EnsureLocationSkill())
        }

        brain = MascotBrain(
            registry = registry,
            geminiClient = geminiClient,
            tasksProvider = { prefs.getTasks() },
            notesProvider = { prefs.getNotes() },
            personalMemoriesProvider = { prefs.getPersonalMemories() }
        )

        proactiveEngine = ProactiveCompanionEngine(
            scope = lifecycleScope,
            brain = brain,
            onProactiveMessage = { briefing ->
                deliverProactiveBriefing(briefing)
            }
        )

        val pendingCount = workTasksState.count { !it.done }
        liveMessages.add(
            ChatBubble(
                isUser = false,
                text = "Trợ lý Điều hành Công việc Lumi v1.0 sẵn sàng (hiện có $pendingCount đầu việc đang chờ).\n" +
                    "• Giao việc trực tiếp: Thêm/hoàn thành đầu việc, Đặt lịch họp Google Calendar, Hẹn giờ nhắc.\n" +
                    "• Xử lý văn bản AI: Soạn email/tin nhắn tự copy, Tóm tắt biên bản họp, Dịch thuật, Quét tài liệu qua Camera."
            )
        )

        relayClient = FamilyRelayClient(
            scope = lifecycleScope,
            onStatusChanged = { connected, msg ->
                relayConnectedState.value = connected
                relayStatusState.value = msg
            },
            onIncomingCommand = { cmd ->
                val ack = brain.handleRemoteCommand(this, cmd, prefs.deviceId)
                liveMessages.add(ChatBubble(isUser = false, text = "[Lệnh từ ${cmd.fromDeviceId}]: ${ack.message}"))
                MascotStateBus.updateMood(MascotMood.ALERT, ack.message)
                voiceManager.speak(ack.message, MascotMood.ALERT, voiceEnabledState.value)
                ack
            },
            onAckReceived = { ack ->
                val ackText = "[Phản hồi từ ${ack.fromDeviceId}]: ${ack.message}"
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

        intent?.getIntExtra(EXTRA_OPEN_TAB, -1)?.takeIf { it in 0..2 }?.let {
            selectedTabState.intValue = it
        }

        setContent {
            LumiMascotTheme {
                LumiWorkAppRoot(
                    prefs = prefs,
                    geminiClient = geminiClient,
                    relayClient = relayClient,
                    selectedTab = selectedTabState.intValue,
                    onSelectTab = { selectedTabState.intValue = it },
                    messages = liveMessages,
                    tasks = workTasksState,
                    notes = savedNotesState,
                    partialSpeech = partialSpeechState.value,
                    voiceEnabled = voiceEnabledState.value,
                    relayConnected = relayConnectedState.value,
                    relayStatus = relayStatusState.value,
                    onSendCommand = { executeUserCommand(it) },
                    onMicClick = { toggleVoiceListening() },
                    onToggleLiveDialogue = { toggleLiveDialogue() },
                    onVisionEyeClick = {
                        launchVisionEye("Hãy đọc toàn bộ văn bản/số liệu trong ảnh này, tóm tắt rõ ràng và rút ra các việc cần làm.")
                    },
                    onToggleVoiceReply = { enabled ->
                        voiceEnabledState.value = enabled
                        prefs.voiceReplyEnabled = enabled
                        if (!enabled) voiceManager.stopSpeaking()
                    },
                    onSelectSuit = { style ->
                        prefs.suitStyleName = style.name
                        MascotStateBus.setSuitStyle(style)
                    },
                    onSelectRenderMode = { mode ->
                        prefs.renderModeName = mode.name
                        MascotStateBus.setRenderMode(mode)
                    },
                    onToggleOverlay = { start ->
                        if (start) startMascotOverlay() else stopMascotOverlay()
                    },
                    hasOverlayPermission = { Settings.canDrawOverlays(this) },
                    onAddManualTask = { title, prio, due ->
                        prefs.addTask(title, prio, due)
                        refreshTasksAndNotesFromDisk()
                    },
                    onToggleTaskDone = { taskId ->
                        prefs.toggleTaskDone(taskId)
                        refreshTasksAndNotesFromDisk()
                    },
                    onClearDoneTasks = {
                        prefs.deleteCompletedTasks()
                        refreshTasksAndNotesFromDisk()
                    },
                    onClearNotes = {
                        prefs.clearNotes()
                        refreshTasksAndNotesFromDisk()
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
                    onPreviewVoice = {
                        voiceManager.speak(
                            text = "Xin chào! Giọng nói của Lumi đã được nâng cấp mượt mà, tự nhiên và sẵn sàng xử lý công việc cùng bạn.",
                            mood = MascotMood.HAPPY,
                            enabled = true
                        )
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
                        }
                    }
                )
            }
        }

        if (intent?.getBooleanExtra(EXTRA_AUTO_LISTEN, false) == true) {
            toggleVoiceListening()
        }
    }

    private fun refreshTasksAndNotesFromDisk() {
        val loadedTasks = prefs.getTasks()
        workTasksState.clear()
        workTasksState.addAll(loadedTasks)
        MascotStateBus.setPendingTasksCount(loadedTasks.count { !it.done })

        val loadedNotes = prefs.getNotes()
        savedNotesState.clear()
        savedNotesState.addAll(loadedNotes)
    }

    override fun onResume() {
        super.onResume()
        refreshTasksAndNotesFromDisk()
        if (prefs.proactiveChatEnabled) proactiveEngine.start()
    }

    override fun onPause() {
        super.onPause()
        proactiveEngine.stop()
        if (MascotStateBus.state.value.liveDialogueActive) {
            enableLiveDialogueInternal(false)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getIntExtra(EXTRA_OPEN_TAB, -1).takeIf { it in 0..2 }?.let {
            selectedTabState.intValue = it
        }
        if (intent.getBooleanExtra(EXTRA_AUTO_LISTEN, false)) {
            toggleVoiceListening()
        }
    }

    private fun deliverProactiveBriefing(briefing: String) {
        liveMessages.add(ChatBubble(isUser = false, text = "📋 $briefing"))
        MascotStateBus.updateMood(MascotMood.WORKING, briefing)
        voiceManager.speak(briefing, MascotMood.HAPPY, voiceEnabledState.value) {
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
            if (!voiceEnabledState.value) {
                voiceEnabledState.value = true
                prefs.voiceReplyEnabled = true
            }
            proactiveEngine.triggerProactiveNow()
        } else {
            voiceManager.stopListening()
            partialSpeechState.value = ""
            MascotStateBus.updateMood(MascotMood.IDLE, "Đã tắt đàm thoại liên tục.")
        }
    }

    private fun scheduleNextLiveListenIfActive() {
        if (!MascotStateBus.state.value.liveDialogueActive) return
        lifecycleScope.launch {
            delay(500L)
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
        MascotStateBus.updateMood(MascotMood.WORKING, "Đang xử lý công việc...")

        lifecycleScope.launch {
            val result = brain.handleUserInput(this@MainActivity, cleaned)
            refreshTasksAndNotesFromDisk()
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
        partialSpeechState.value = if (MascotStateBus.state.value.liveDialogueActive) {
            "🗣️ Đàm thoại công việc — Mời bạn nói..."
        } else {
            "Đang nghe yêu cầu..."
        }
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
                val isSilentTimeout = errMsg == "NO_MATCH" || errMsg == "SPEECH_TIMEOUT"
                if (MascotStateBus.state.value.liveDialogueActive && isSilentTimeout) {
                    consecutiveSilentTimeouts++
                    if (consecutiveSilentTimeouts >= 2) {
                        enableLiveDialogueInternal(false)
                    } else {
                        scheduleNextLiveListenIfActive()
                    }
                    return@startListening
                }

                val displayErr = when (errMsg) {
                    "NO_MATCH" -> "Chưa nghe rõ câu lệnh, vui lòng nói lại."
                    "SPEECH_TIMEOUT" -> "Không nhận được âm thanh từ micro."
                    else -> errMsg
                }
                MascotStateBus.updateMood(MascotMood.ALERT, displayErr)
                liveMessages.add(ChatBubble(isUser = false, text = displayErr))
            }
        )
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
            "Đã gửi lệnh [${targetCmd.skillId}] tới thiết bị (${targetCmd.toDeviceId})."
        } else {
            val simulatedAck = brain.handleRemoteCommand(
                context = this,
                command = targetCmd,
                currentDeviceId = targetCmd.toDeviceId
            )
            "[Chế độ cục bộ] Kết quả: ${simulatedAck.message}"
        }
    }

    private fun launchVisionEye(prompt: String) {
        pendingVisionPrompt = prompt
        runCatching {
            visionCameraLauncher.launch(null)
        }.onFailure { err ->
            val msg = "Không mở được camera (${err.message})."
            liveMessages.add(ChatBubble(isUser = false, text = msg))
            MascotStateBus.updateMood(MascotMood.ALERT, msg)
        }
    }

    private fun analyzeCapturedPhoto(bitmap: Bitmap, prompt: String) {
        liveMessages.add(ChatBubble(isUser = true, text = "📷 [Quét tài liệu qua Camera]"))
        MascotStateBus.updateMood(MascotMood.WORKING, "Đang đọc và trích xuất nội dung tài liệu...")

        lifecycleScope.launch {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
            val base64 = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)

            val res = geminiClient.analyzeImage(base64, prompt)
            res.onSuccess { answer ->
                prefs.addNote("[Quét tài liệu] ${answer.replace('\n', ' ').take(200)}")
                refreshTasksAndNotesFromDisk()
                val full = "📄 Kết quả trích xuất tài liệu (đã lưu Sổ tay):\n$answer"
                liveMessages.add(ChatBubble(isUser = false, text = full))
                MascotStateBus.updateMood(MascotMood.HAPPY, answer)
                voiceManager.speak(answer, MascotMood.HAPPY, voiceEnabledState.value)
            }.onFailure { err ->
                val msg = "⚠️ ${err.message}"
                liveMessages.add(ChatBubble(isUser = false, text = msg))
                MascotStateBus.updateMood(MascotMood.ALERT, msg)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::proactiveEngine.isInitialized) proactiveEngine.stop()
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
        const val EXTRA_OPEN_TAB = "extra_open_tab"
    }
}

@Composable
private fun LumiWorkAppRoot(
    prefs: LumiPreferences,
    geminiClient: GeminiClient,
    relayClient: FamilyRelayClient,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    messages: List<ChatBubble>,
    tasks: List<WorkTask>,
    notes: List<String>,
    partialSpeech: String,
    voiceEnabled: Boolean,
    relayConnected: Boolean,
    relayStatus: String,
    onSendCommand: (String) -> Unit,
    onMicClick: () -> Unit,
    onToggleLiveDialogue: () -> Unit,
    onVisionEyeClick: () -> Unit,
    onToggleVoiceReply: (Boolean) -> Unit,
    onSelectSuit: (MascotSuitStyle) -> Unit,
    onSelectRenderMode: (MascotRenderMode) -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    hasOverlayPermission: () -> Boolean,
    onAddManualTask: (String, TaskPriority, String) -> Unit,
    onToggleTaskDone: (String) -> Unit,
    onClearDoneTasks: () -> Unit,
    onClearNotes: () -> Unit,
    onToggleProactiveChat: (Boolean) -> Unit,
    onApiKeyVerified: (String) -> Unit,
    onPreviewVoice: () -> Unit,
    onConnectRelay: () -> Unit,
    onDisconnectRelay: () -> Unit,
    onRemoteFamilySkill: (skillId: String, reason: String) -> Unit
) {
    val pendingCount = tasks.count { !it.done }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { onSelectTab(0) },
                    icon = { Icon(Icons.Filled.SmartToy, contentDescription = "Trợ lý") },
                    label = { Text("Trợ lý AI") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { onSelectTab(1) },
                    icon = { Icon(Icons.Filled.Checklist, contentDescription = "Công việc") },
                    label = { Text(if (pendingCount > 0) "Công việc ($pendingCount)" else "Công việc") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { onSelectTab(2) },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = "Cài đặt") },
                    label = { Text("Cài đặt AI") }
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
                0 -> AssistantWorkTab(
                    messages = messages,
                    partialSpeech = partialSpeech,
                    voiceEnabled = voiceEnabled,
                    onSendCommand = onSendCommand,
                    onMicClick = onMicClick,
                    onToggleLiveDialogue = onToggleLiveDialogue,
                    onVisionEyeClick = onVisionEyeClick,
                    onToggleVoiceReply = onToggleVoiceReply,
                    onToggleOverlay = onToggleOverlay,
                    hasOverlayPermission = hasOverlayPermission,
                    onOpenAiSetup = { onSelectTab(2) },
                    onOpenTasksTab = { onSelectTab(1) }
                )
                1 -> WorkTasksAndNotesTab(
                    tasks = tasks,
                    notes = notes,
                    onAddManualTask = onAddManualTask,
                    onToggleTaskDone = onToggleTaskDone,
                    onClearDoneTasks = onClearDoneTasks,
                    onClearNotes = onClearNotes,
                    onAskAiPlan = { prompt ->
                        onSelectTab(0)
                        onSendCommand(prompt)
                    }
                )
                2 -> SettingsAndFamilyTab(
                    prefs = prefs,
                    geminiClient = geminiClient,
                    relayClient = relayClient,
                    relayConnected = relayConnected,
                    relayStatus = relayStatus,
                    onSelectSuit = onSelectSuit,
                    onSelectRenderMode = onSelectRenderMode,
                    onToggleProactiveChat = onToggleProactiveChat,
                    onApiKeyVerified = onApiKeyVerified,
                    onPreviewVoice = onPreviewVoice,
                    onConnectRelay = onConnectRelay,
                    onDisconnectRelay = onDisconnectRelay,
                    onRemoteFamilySkill = { skillId, reason ->
                        onSelectTab(0)
                        onRemoteFamilySkill(skillId, reason)
                    }
                )
            }
        }
    }
}

@Composable
private fun AssistantWorkTab(
    messages: List<ChatBubble>,
    partialSpeech: String,
    voiceEnabled: Boolean,
    onSendCommand: (String) -> Unit,
    onMicClick: () -> Unit,
    onToggleLiveDialogue: () -> Unit,
    onVisionEyeClick: () -> Unit,
    onToggleVoiceReply: (Boolean) -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    hasOverlayPermission: () -> Boolean,
    onOpenAiSetup: () -> Unit,
    onOpenTasksTab: () -> Unit
) {
    val liveState by MascotStateBus.state.collectAsState()
    val listState = rememberLazyListState()
    var inputText by remember { mutableStateOf("") }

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
        // Sân khấu Trợ lý làm việc tinh gọn
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                val statusTag = when {
                    liveState.liveDialogueActive -> "🗣️ Đàm thoại 2 chiều"
                    liveState.focusRemainingSeconds > 0 -> {
                        val m = liveState.focusRemainingSeconds / 60
                        val s = liveState.focusRemainingSeconds % 60
                        String.format("⏱️ %02d:%02d", m, s)
                    }
                    liveState.pendingTasksCount > 0 -> "📋 ${liveState.pendingTasksCount} việc cần làm"
                    liveState.geminiConnected -> "✅ Gemini AI sẵn sàng"
                    else -> "⚠️ Cần gắn AIza Key"
                }

                if (liveState.renderMode == MascotRenderMode.EXECUTIVE_DESK) {
                    LumiExecutiveDeskStage(
                        mood = liveState.mood,
                        suitStyle = liveState.suitStyle,
                        isListening = liveState.isListening,
                        isSpeaking = liveState.isSpeaking,
                        height = 178.dp,
                        statusBadge = statusTag,
                        onPet = onOpenTasksTab
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MascotAvatar(
                            mood = liveState.mood,
                            size = 108.dp,
                            isListening = liveState.isListening,
                            isSpeaking = liveState.isSpeaking,
                            suitStyle = liveState.suitStyle
                        )
                        Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                            Text("Trợ lý Công việc Lumi", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text(statusTag, fontSize = 13.sp, color = Color(0xFF4F46E5), fontWeight = FontWeight.Medium)
                            Text(
                                text = liveState.bubbleText,
                                fontSize = 12.sp,
                                color = Color(0xFF475569),
                                maxLines = 2
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Thanh công cụ điều hành gọn gàng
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
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Text(
                            if (liveState.liveDialogueActive) "🟢 Đang đàm thoại" else "🗣️ Đàm thoại 2 chiều",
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
                            color = if (liveState.geminiConnected) Color(0xFF15803D) else Color(0xFFDC2626)
                        )
                    }
                    IconButton(onClick = { onToggleVoiceReply(!voiceEnabled) }) {
                        Icon(
                            imageVector = if (voiceEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = "Loa",
                            tint = if (voiceEnabled) MaterialTheme.colorScheme.primary else Color.Gray
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Các thao tác công việc cốt lõi 1 chạm
        val workActions = listOf(
            "➕ Thêm việc mẫu" to "Thêm việc khẩn: Gửi báo cáo tiến độ trước 17h hôm nay",
            "📅 Đặt lịch họp" to "Đặt lịch họp với khách hàng lúc 9 giờ sáng mai",
            "⏰ Nhắc sau 15p" to "Nhắc tôi kiểm tra email sau 15 phút",
            "✍️ Soạn Email/Zalo" to "Soạn giúp email gửi đối tác xác nhận lịch họp vào 9h sáng mai",
            "📋 Tóm tắt biên bản" to "Tóm tắt cuộc họp: Chốt ngân sách quý mới, giao Nam gửi bảng giá trước thứ 5, thứ 6 nghiệm thu",
            "🌐 Dịch sang Anh" to "Dịch sang tiếng Anh: Tôi gửi anh bản kế hoạch chi tiết, rất mong nhận được phản hồi sớm",
            "⏱️ Tập trung 25p" to "Tập trung 25 phút xử lý công việc"
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(workActions) { (label, cmd) ->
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

        // Thanh nhập lệnh công việc: Micro + Quét Tài Liệu Camera + Nhập chữ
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
                    contentDescription = "Giao việc giọng nói",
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
                    contentDescription = "Quét tài liệu Camera",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Giao việc, đặt lịch, soạn email...") },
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
private fun WorkTasksAndNotesTab(
    tasks: List<WorkTask>,
    notes: List<String>,
    onAddManualTask: (String, TaskPriority, String) -> Unit,
    onToggleTaskDone: (String) -> Unit,
    onClearDoneTasks: () -> Unit,
    onClearNotes: () -> Unit,
    onAskAiPlan: (String) -> Unit
) {
    var newTaskTitle by remember { mutableStateOf("") }
    var newTaskDue by remember { mutableStateOf("") }
    var selectedPriority by remember { mutableStateOf(TaskPriority.MEDIUM) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("📋 Bảng Quản lý Công việc", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                if (tasks.any { it.done }) {
                    TextButton(onClick = onClearDoneTasks) {
                        Text("Dọn việc đã xong")
                    }
                }
            }
        }

        // Khung thêm đầu việc trực tiếp
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    OutlinedTextField(
                        value = newTaskTitle,
                        onValueChange = { newTaskTitle = it },
                        label = { Text("Tên đầu việc cần làm...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newTaskDue,
                            onValueChange = { newTaskDue = it },
                            label = { Text("Hạn (vd: 16h hôm nay)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (newTaskTitle.isNotBlank()) {
                                    onAddManualTask(newTaskTitle, selectedPriority, newTaskDue)
                                    newTaskTitle = ""
                                    newTaskDue = ""
                                }
                            },
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Text("Thêm")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TaskPriority.entries.forEach { prio ->
                            FilterChip(
                                selected = selectedPriority == prio,
                                onClick = { selectedPriority = prio },
                                label = { Text("${prio.badge} ${prio.labelVi}", fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }
        }

        if (tasks.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F5F9)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Chưa có đầu việc nào.", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Bạn có thể thêm ở trên hoặc nói với Lumi: \"Thêm việc khẩn duyệt báo giá lúc 15h\".",
                            fontSize = 12.sp,
                            color = Color(0xFF475569)
                        )
                    }
                }
            }
        } else {
            items(tasks, key = { it.id }) { task ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (task.done) Color(0xFFF8FAFC) else MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = if (task.done) 0.dp else 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleTaskDone(task.id) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(
                            imageVector = if (task.done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                            contentDescription = "Hoàn thành",
                            tint = if (task.done) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
                        )
                        Column(
                            modifier = Modifier
                                .padding(start = 10.dp)
                                .weight(1f)
                        ) {
                            Text(
                                text = "${task.priority.badge} ${task.title}",
                                fontWeight = if (task.done) FontWeight.Normal else FontWeight.SemiBold,
                                fontSize = 14.sp,
                                textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                                color = if (task.done) Color(0xFF94A3B8) else Color(0xFF0F172A)
                            )
                            if (task.dueLabel.isNotBlank()) {
                                Text(
                                    text = "Hạn: ${task.dueLabel}",
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                        if (!task.done) {
                            TextButton(
                                onClick = {
                                    onAskAiPlan("Hãy chia nhỏ các bước thực hiện cụ thể cho công việc: ${task.title}")
                                }
                            ) {
                                Text("AI lập bước", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        // Phần Sổ tay & Biên bản cuộc họp
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("📝 Sổ tay & Biên bản họp (${notes.size})", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                if (notes.isNotEmpty()) {
                    TextButton(onClick = onClearNotes) {
                        Text("Xóa hết")
                    }
                }
            }
        }

        if (notes.isEmpty()) {
            item {
                Text(
                    text = "Các ghi chú, biên bản cuộc họp và kết quả quét tài liệu Camera sẽ tự động lưu tại đây.",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
            }
        } else {
            items(notes) { note ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = note,
                        fontSize = 13.sp,
                        color = Color(0xFF0F172A),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsAndFamilyTab(
    prefs: LumiPreferences,
    geminiClient: GeminiClient,
    relayClient: FamilyRelayClient,
    relayConnected: Boolean,
    relayStatus: String,
    onSelectSuit: (MascotSuitStyle) -> Unit,
    onSelectRenderMode: (MascotRenderMode) -> Unit,
    onToggleProactiveChat: (Boolean) -> Unit,
    onApiKeyVerified: (String) -> Unit,
    onPreviewVoice: () -> Unit,
    onConnectRelay: () -> Unit,
    onDisconnectRelay: () -> Unit,
    onRemoteFamilySkill: (skillId: String, reason: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val liveState by MascotStateBus.state.collectAsState()

    var apiKeyInput by remember { mutableStateOf(prefs.geminiApiKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var savedKeyMasked by remember { mutableStateOf(maskApiKey(prefs.geminiApiKey)) }
    var aiKeyFeedback by remember {
        mutableStateOf(geminiClient.validateKeyFormat(prefs.geminiApiKey)?.takeIf { it != "NO_API_KEY" }.orEmpty())
    }
    var aiKeyIsError by remember {
        mutableStateOf(aiKeyFeedback.isNotBlank())
    }
    var isTestingKey by remember { mutableStateOf(false) }

    var voiceEngineMode by remember {
        mutableStateOf(
            runCatching { VoiceEngineMode.valueOf(prefs.voiceEngineModeName) }
                .getOrDefault(VoiceEngineMode.GEMINI_NEURAL)
        )
    }
    var selectedPersona by remember {
        mutableStateOf(LumiVoicePersona.fromId(prefs.voicePersonaId))
    }
    var voiceSpeed by remember {
        mutableFloatStateOf(prefs.voiceSpeed)
    }

    var serverUrl by remember { mutableStateOf(prefs.backendUrl) }
    var familyName by remember { mutableStateOf("Gia đình của tôi") }
    var inviteCode by remember { mutableStateOf(prefs.inviteCode) }
    var familyId by remember { mutableStateOf(prefs.familyId) }
    var deviceId by remember { mutableStateOf(prefs.deviceId) }
    var childDeviceId by remember { mutableStateOf(prefs.targetChildDeviceId) }
    var role by remember { mutableStateOf(prefs.role) }
    var familyFeedback by remember { mutableStateOf("") }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // === 1. CẤU HÌNH GOOGLE GEMINI API KEY ===
        Text("🔑 Kết nối Google Gemini AI", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                val isTokenMistake = apiKeyInput.trim().startsWith("AQ.") || apiKeyInput.trim().startsWith("ya29.")
                Text(
                    text = when {
                        isTokenMistake -> "❌ Mã đang bắt đầu bằng 'AQ.' / 'ya29.' (không phải Gemini API Key!). Hãy lấy mã bắt đầu bằng 'AIzaSy...' tại aistudio.google.com/apikey"
                        savedKeyMasked.isNotBlank() -> "✅ Đã lưu API Key: $savedKeyMasked"
                        else -> "⚠️ Chưa có Gemini API Key (lấy miễn phí tại aistudio.google.com/apikey — mã bắt đầu bằng AIzaSy...)"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        isTokenMistake -> Color(0xFFDC2626)
                        savedKeyMasked.isNotBlank() -> Color(0xFF15803D)
                        else -> Color(0xFFD97706)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            when {
                                isTokenMistake -> Color(0xFFFEE2E2)
                                savedKeyMasked.isNotBlank() -> Color(0xFFDCFCE7)
                                else -> Color(0xFFFEF3C7)
                            },
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("Gemini API Key (AIzaSy...)") },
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
                            val formatError = geminiClient.validateKeyFormat(cleanKey)
                            if (formatError != null && formatError != "NO_API_KEY") {
                                aiKeyIsError = true
                                aiKeyFeedback = formatError
                                MascotStateBus.setGeminiConnected(false)
                                return@Button
                            }

                            prefs.geminiApiKey = cleanKey
                            val verifiedFromDisk = prefs.geminiApiKey
                            savedKeyMasked = maskApiKey(verifiedFromDisk)

                            if (verifiedFromDisk.isEmpty()) {
                                MascotStateBus.setGeminiConnected(false)
                                aiKeyIsError = false
                                aiKeyFeedback = "Đã xóa API Key."
                                return@Button
                            }

                            isTestingKey = true
                            aiKeyIsError = false
                            aiKeyFeedback = "Đang kiểm tra kết nối với máy chủ Google Gemini..."
                            scope.launch {
                                val res = geminiClient.testApiKey(verifiedFromDisk)
                                isTestingKey = false
                                res.onSuccess { reply ->
                                    aiKeyIsError = false
                                    aiKeyFeedback = "✅ Kết nối thành công: $reply"
                                    onApiKeyVerified(reply)
                                }.onFailure { err ->
                                    MascotStateBus.setGeminiConnected(false)
                                    aiKeyIsError = true
                                    aiKeyFeedback = "❌ Lỗi: ${err.message}"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isTestingKey) "Đang kiểm tra..." else "Lưu & Kiểm tra kết nối")
                    }

                    if (apiKeyInput.isNotBlank() || savedKeyMasked.isNotBlank()) {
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

        // === 2. GIỌNG NÓI & ĐỘ MƯỢT ÂM THANH ===
        Text("🎙️ Giọng nói & Độ mượt âm thanh", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Text("Công nghệ giọng đọc:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    VoiceEngineMode.entries.forEach { mode ->
                        FilterChip(
                            selected = voiceEngineMode == mode,
                            onClick = {
                                voiceEngineMode = mode
                                prefs.voiceEngineModeName = mode.name
                            },
                            label = { Text(mode.labelVi, fontSize = 12.sp) }
                        )
                    }
                }
                Text(
                    text = voiceEngineMode.descVi,
                    fontSize = 12.sp,
                    color = Color(0xFF475569)
                )

                Text("Chất giọng Trợ lý:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LumiVoicePersona.entries) { persona ->
                        FilterChip(
                            selected = selectedPersona == persona,
                            onClick = {
                                selectedPersona = persona
                                prefs.voicePersonaId = persona.voiceId
                            },
                            label = { Text(persona.labelVi, fontSize = 12.sp) }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = String.format("Tốc độ nói: %.2fx", voiceSpeed),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (kotlin.math.abs(voiceSpeed - 1.0f) > 0.01f) {
                        TextButton(
                            onClick = {
                                voiceSpeed = 1.0f
                                prefs.voiceSpeed = 1.0f
                            }
                        ) {
                            Text("Về chuẩn 1.00x", fontSize = 12.sp)
                        }
                    }
                }

                Slider(
                    value = voiceSpeed,
                    onValueChange = { newVal ->
                        val rounded = (kotlin.math.round(newVal * 20f) / 20f).coerceIn(0.85f, 1.25f)
                        voiceSpeed = rounded
                        prefs.voiceSpeed = rounded
                    },
                    valueRange = 0.85f..1.25f
                )

                Button(
                    onClick = onPreviewVoice,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("🔊 Nghe thử giọng Lumi ngay")
                }
            }
        }

        // === 2. GIAO DIỆN TRỢ LÝ & CHẾ ĐỘ LÀM VIỆC ===
        Text("🖥️ Giao diện & Nhắc việc", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Text("Chế độ hiển thị:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MascotRenderMode.entries.forEach { mode ->
                        FilterChip(
                            selected = liveState.renderMode == mode,
                            onClick = { onSelectRenderMode(mode) },
                            label = { Text(mode.labelVi, fontSize = 12.sp) }
                        )
                    }
                }

                Text("Trang phục Trợ lý:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MascotSuitStyle.entries) { style ->
                        FilterChip(
                            selected = liveState.suitStyle == style,
                            onClick = { onSelectSuit(style) },
                            label = { Text(style.labelVi, fontSize = 12.sp) }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Nhắc tiến độ công việc định kỳ", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Khi bật, Lumi sẽ nhắc nhẹ các đầu việc chưa xong sau mỗi 3 phút rảnh rỗi.",
                            fontSize = 12.sp,
                            color = Color(0xFF475569)
                        )
                    }
                    Switch(
                        checked = liveState.proactiveChatEnabled,
                        onCheckedChange = { onToggleProactiveChat(it) }
                    )
                }
            }
        }

        // === 3. KẾT NỐI THIẾT BỊ GIA ĐÌNH (TÙY CHỌN) ===
        Text("👨‍👧 Kết nối Thiết bị Gia đình (Tùy chọn)", fontWeight = FontWeight.Bold, fontSize = 18.sp)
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = familyName,
                            onValueChange = { familyName = it },
                            label = { Text("Tên nhóm") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                prefs.backendUrl = serverUrl
                                scope.launch {
                                    val created = relayClient.createFamily(serverUrl, familyName)
                                    created.onSuccess { info ->
                                        familyId = info.familyId
                                        inviteCode = info.inviteCode
                                        prefs.familyId = info.familyId
                                        prefs.inviteCode = info.inviteCode
                                        relayClient.joinFamily(serverUrl, info.inviteCode, deviceId, FamilyRole.PARENT, "Máy Phụ huynh")
                                        familyFeedback = "Mã mời máy con: ${info.inviteCode}"
                                        onConnectRelay()
                                    }.onFailure { e ->
                                        familyFeedback = "Lỗi Server: ${e.message}"
                                    }
                                }
                            },
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Text("Tạo mã")
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = inviteCode,
                        onValueChange = { inviteCode = it.uppercase() },
                        label = { Text("Mã mời 6 ký tự") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            prefs.backendUrl = serverUrl
                            prefs.inviteCode = inviteCode
                            prefs.deviceId = deviceId
                            prefs.targetChildDeviceId = childDeviceId
                            scope.launch {
                                if (inviteCode.isNotBlank()) {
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
                                        familyFeedback = "Đã kết nối nhóm ${joined.familyId}"
                                        onConnectRelay()
                                    }.onFailure { e ->
                                        familyFeedback = "Lỗi ghép đôi: ${e.message}"
                                    }
                                } else if (familyId.isNotBlank()) {
                                    onConnectRelay()
                                }
                            }
                        },
                        modifier = Modifier.align(Alignment.CenterVertically)
                    ) {
                        Text("Kết nối")
                    }
                    if (relayConnected) {
                        OutlinedButton(
                            onClick = onDisconnectRelay,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Text("Ngắt")
                        }
                    }
                }

                if (role == FamilyRole.PARENT) {
                    Button(
                        onClick = {
                            onRemoteFamilySkill(
                                "device.location.ensure",
                                "Bố/Mẹ yêu cầu kiểm tra định vị GPS trên máy con."
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("📍 Kiểm tra & yêu cầu bật Định vị máy con")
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
