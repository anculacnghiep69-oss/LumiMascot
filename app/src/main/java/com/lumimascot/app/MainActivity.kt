package com.lumimascot.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.network.FamilyRelayClient
import com.lumimascot.app.overlay.MascotOverlayService
import com.lumimascot.app.skills.DeviceStatusSkill
import com.lumimascot.app.skills.EnsureLocationSkill
import com.lumimascot.app.skills.FamilyPingSkill
import com.lumimascot.app.skills.ReminderSkill
import com.lumimascot.app.ui.components.MascotAvatar
import com.lumimascot.app.ui.theme.LumiMascotTheme
import kotlinx.coroutines.launch

data class ChatBubble(val isUser: Boolean, val text: String)

class MainActivity : ComponentActivity() {

    private lateinit var prefs: LumiPreferences
    private lateinit var relayClient: FamilyRelayClient

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Cập nhật trạng thái tự động khi người dùng quay lại */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = LumiPreferences(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val registry = SkillRegistry().apply {
            register(ReminderSkill())
            register(DeviceStatusSkill())
            register(EnsureLocationSkill())
        }

        val geminiClient = GeminiClient(apiKeyProvider = { prefs.geminiApiKey })
        val brain = MascotBrain(registry = registry, geminiClient = geminiClient)

        val relayStatusState = mutableStateOf("Chưa kết nối Family Relay (đang dùng chế độ mô phỏng cục bộ)")
        val relayConnectedState = mutableStateOf(false)
        val liveMessages = mutableStateListOf(
            ChatBubble(
                isUser = false,
                text = "Xin chào! Mình là Lumi — linh vật trợ lý của bạn. Bạn có thể thả mình ra màn hình, nhập Gemini API Key hoặc kết nối Family Relay trong mục Cài đặt nhé!"
            )
        )

        relayClient = FamilyRelayClient(
            scope = lifecycleScope,
            onStatusChanged = { connected, msg ->
                relayConnectedState.value = connected
                relayStatusState.value = msg
            },
            onIncomingCommand = { cmd ->
                liveMessages.add(
                    ChatBubble(
                        isUser = false,
                        text = "[Linh vật gia đình] Nhận lệnh '${cmd.skillId}' từ ${cmd.fromDeviceId}..."
                    )
                )
                brain.handleRemoteCommand(this, cmd, prefs.deviceId)
            },
            onAckReceived = { ack ->
                liveMessages.add(
                    ChatBubble(
                        isUser = false,
                        text = "[Phản hồi từ ${ack.fromDeviceId}] (${ack.status}): ${ack.message}"
                    )
                )
            }
        )

        // FamilyPingSkill ưu tiên gửi qua FamilyRelayClient thật nếu đã kết nối; nếu chưa thì mô phỏng cục bộ
        registry.register(
            FamilyPingSkill { command ->
                val targetCmd = command.copy(
                    familyId = prefs.familyId.ifBlank { command.familyId },
                    fromDeviceId = prefs.deviceId,
                    toDeviceId = prefs.targetChildDeviceId
                )
                if (relayClient.isConnected && relayClient.sendCommand(targetCmd)) {
                    "Đã gửi lệnh [${targetCmd.commandId}] qua Family Relay tới linh vật máy con (${targetCmd.toDeviceId}). Đang chờ phản hồi..."
                } else {
                    val simulatedAck = brain.handleRemoteCommand(
                        context = this,
                        command = targetCmd,
                        currentDeviceId = targetCmd.toDeviceId
                    )
                    "[Mô phỏng cục bộ] Đã gửi lệnh [${targetCmd.commandId}] tới ${targetCmd.toDeviceId} → Phản hồi [${simulatedAck.status}]: ${simulatedAck.message}"
                }
            }
        )

        setContent {
            LumiMascotTheme {
                LumiDashboardScreen(
                    brain = brain,
                    prefs = prefs,
                    messages = liveMessages,
                    relayConnected = relayConnectedState.value,
                    relayStatus = relayStatusState.value,
                    onConnectRelay = {
                        relayClient.connect(prefs.backendUrl, prefs.familyId, prefs.deviceId)
                    },
                    onDisconnectRelay = { relayClient.disconnect() },
                    onToggleOverlay = { start ->
                        if (start) startMascotOverlay() else stopMascotOverlay()
                    },
                    hasOverlayPermission = { Settings.canDrawOverlays(this) }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::relayClient.isInitialized) {
            relayClient.disconnect()
        }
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LumiDashboardScreen(
    brain: MascotBrain,
    prefs: LumiPreferences,
    messages: MutableList<ChatBubble>,
    relayConnected: Boolean,
    relayStatus: String,
    onConnectRelay: () -> Unit,
    onDisconnectRelay: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    hasOverlayPermission: () -> Boolean
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var currentMood by remember { mutableStateOf(MascotMood.HAPPY) }
    var overlayRunning by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var inputText by remember { mutableStateOf("") }

    fun sendCommand(text: String) {
        if (text.isBlank()) return
        messages.add(ChatBubble(isUser = true, text = text))
        currentMood = MascotMood.WORKING
        scope.launch {
            val result = brain.handleUserInput(context, text)
            currentMood = result.mood
            messages.add(ChatBubble(isUser = false, text = result.replyText))
        }
    }

    if (showSettings) {
        SettingsDialog(
            prefs = prefs,
            relayConnected = relayConnected,
            onDismiss = { showSettings = false },
            onSaveAndConnect = {
                showSettings = false
                if (prefs.familyId.isNotBlank()) onConnectRelay()
            },
            onDisconnect = {
                onDisconnectRelay()
                showSettings = false
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MascotAvatar(mood = currentMood, size = 80.dp)
                        Column(modifier = Modifier.padding(start = 14.dp).weight(1f)) {
                            Text(
                                text = "LumiMascot AI",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                            Text(
                                text = "Tâm trạng: ${currentMood.labelVi}",
                                color = Color(0xFF475569),
                                fontSize = 13.sp
                            )
                            Text(
                                text = relayStatus,
                                color = if (relayConnected) Color(0xFF15803D) else Color(0xFF64748B),
                                fontSize = 11.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onToggleOverlay(true)
                                if (hasOverlayPermission()) overlayRunning = true
                            }
                        ) {
                            Text(if (overlayRunning) "Đang nổi" else "Thả ra màn hình")
                        }
                        if (overlayRunning) {
                            OutlinedButton(
                                onClick = {
                                    onToggleOverlay(false)
                                    overlayRunning = false
                                }
                            ) {
                                Text("Thu về")
                            }
                        }
                        OutlinedButton(onClick = { showSettings = true }) {
                            Text("Cài đặt AI")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Thử nhanh kỹ năng (Skill Registry)",
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = Color(0xFF334155)
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AssistChip(
                    onClick = { sendCommand("Nhắc uống nước sau 1 phút") },
                    label = { Text("Nhắc việc 1p") }
                )
                AssistChip(
                    onClick = { sendCommand("Kiểm tra pin và định vị") },
                    label = { Text("Kiểm tra máy") }
                )
                AssistChip(
                    onClick = { sendCommand("Bật định vị GPS") },
                    label = { Text("Bật định vị") }
                )
                AssistChip(
                    onClick = { sendCommand("Kết nối linh vật máy con kiểm tra định vị") },
                    label = { Text("Gọi linh vật máy con") }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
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
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Nhắn cho Lumi (vd: nhắc họp sau 5 phút)...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val toSend = inputText
                        inputText = ""
                        sendCommand(toSend)
                    }
                ) {
                    Text("Gửi")
                }
            }
        }
    }
}

@Composable
private fun SettingsDialog(
    prefs: LumiPreferences,
    relayConnected: Boolean,
    onDismiss: () -> Unit,
    onSaveAndConnect: () -> Unit,
    onDisconnect: () -> Unit
) {
    var apiKey by remember { mutableStateOf(prefs.geminiApiKey) }
    var serverUrl by remember { mutableStateOf(prefs.backendUrl) }
    var familyId by remember { mutableStateOf(prefs.familyId) }
    var deviceId by remember { mutableStateOf(prefs.deviceId) }
    var childDeviceId by remember { mutableStateOf(prefs.targetChildDeviceId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cài đặt Gemini AI & Family Relay") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Gemini API Key (tùy chọn)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("Family Relay URL") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = familyId,
                    onValueChange = { familyId = it },
                    label = { Text("Family ID (vd: fam_xxxx)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = deviceId,
                    onValueChange = { deviceId = it },
                    label = { Text("Device ID máy này") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = childDeviceId,
                    onValueChange = { childDeviceId = it },
                    label = { Text("Device ID máy con") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    prefs.geminiApiKey = apiKey
                    prefs.backendUrl = serverUrl
                    prefs.familyId = familyId
                    prefs.deviceId = deviceId
                    prefs.targetChildDeviceId = childDeviceId
                    onSaveAndConnect()
                }
            ) {
                Text("Lưu & Kết nối")
            }
        },
        dismissButton = {
            Row {
                if (relayConnected) {
                    TextButton(onClick = onDisconnect) { Text("Ngắt Relay") }
                }
                TextButton(onClick = onDismiss) { Text("Đóng") }
            }
        }
    )
}
