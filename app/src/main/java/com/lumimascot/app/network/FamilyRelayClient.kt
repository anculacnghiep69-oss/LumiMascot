package com.lumimascot.app.network

import com.lumimascot.app.model.CommandStatus
import com.lumimascot.app.model.FamilyRole
import com.lumimascot.app.model.MascotCommand
import com.lumimascot.app.model.MascotCommandAck
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class CreatedFamilyInfo(
    val familyId: String,
    val name: String,
    val inviteCode: String
)

data class JoinedFamilyInfo(
    val familyId: String,
    val deviceId: String,
    val role: FamilyRole
)

/**
 * Client kết nối Android với LumiMascot Family Relay Server (REST Pairing + WebSocket Realtime).
 */
class FamilyRelayClient(
    private val scope: CoroutineScope,
    private val onStatusChanged: (connected: Boolean, statusMessage: String) -> Unit,
    private val onIncomingCommand: suspend (MascotCommand) -> MascotCommandAck,
    private val onAckReceived: (MascotCommandAck) -> Unit
) {
    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private var webSocket: WebSocket? = null
    @Volatile
    var isConnected: Boolean = false
        private set

    /**
     * Tạo nhóm gia đình mới ngay trong App và nhận Mã mời 6 ký tự.
     */
    suspend fun createFamily(httpBaseUrl: String, familyName: String): Result<CreatedFamilyInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = httpBaseUrl.trim().trimEnd('/')
                val body = JSONObject().put("name", familyName.ifBlank { "Gia đình Lumi" })
                val req = Request.Builder()
                    .url("$base/api/families")
                    .post(body.toString().toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) error("HTTP ${res.code}: $raw")
                    val json = JSONObject(raw)
                    CreatedFamilyInfo(
                        familyId = json.getString("familyId"),
                        name = json.optString("name", familyName),
                        inviteCode = json.getString("inviteCode")
                    )
                }
            }
        }

    /**
     * Ghép thiết bị vào nhóm gia đình bằng Mã mời 6 ký tự (hoặc Family ID).
     */
    suspend fun joinFamily(
        httpBaseUrl: String,
        inviteCode: String,
        deviceId: String,
        role: FamilyRole,
        displayName: String
    ): Result<JoinedFamilyInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val base = httpBaseUrl.trim().trimEnd('/')
            val body = JSONObject()
                .put("inviteCode", inviteCode.trim().uppercase())
                .put("deviceId", deviceId.trim())
                .put("role", role.name)
                .put("displayName", displayName)
            val req = Request.Builder()
                .url("$base/api/families/join")
                .post(body.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("HTTP ${res.code}: $raw")
                val json = JSONObject(raw)
                val deviceObj = json.getJSONObject("device")
                JoinedFamilyInfo(
                    familyId = json.getString("familyId"),
                    deviceId = deviceObj.getString("deviceId"),
                    role = if (deviceObj.optString("role") == "PARENT") FamilyRole.PARENT else FamilyRole.CHILD
                )
            }
        }
    }

    fun connect(httpBaseUrl: String, familyId: String, deviceId: String) {
        disconnect()
        if (httpBaseUrl.isBlank() || familyId.isBlank() || deviceId.isBlank()) {
            onStatusChanged(false, "Vui lòng nhập đầy đủ Server URL, Family ID và Device ID.")
            return
        }

        val wsBase = httpBaseUrl
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")
            .trimEnd('/')
        val wsUrl = "$wsBase/ws?familyId=$familyId&deviceId=$deviceId"

        val request = Request.Builder().url(wsUrl).build()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                isConnected = true
                onStatusChanged(true, "Đã kết nối Family Relay ($deviceId)")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isConnected = false
                onStatusChanged(false, "Mất kết nối Family Relay: ${t.message}")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isConnected = false
                onStatusChanged(false, "Đã ngắt kết nối Family Relay")
            }
        })
    }

    fun sendCommand(command: MascotCommand): Boolean {
        val ws = webSocket ?: return false
        if (!isConnected) return false

        val payloadJson = JSONObject()
        command.payload.forEach { (k, v) -> payloadJson.put(k, v) }

        val cmdJson = JSONObject()
            .put("commandId", command.commandId)
            .put("toDeviceId", command.toDeviceId)
            .put("skillId", command.skillId)
            .put("payload", payloadJson)
            .put("createdAtEpochMs", command.createdAtEpochMs)
            .put("expiresAtEpochMs", command.expiresAtEpochMs)

        val envelope = JSONObject()
            .put("type", "MASCOT_COMMAND")
            .put("command", cmdJson)

        return ws.send(envelope.toString())
    }

    fun disconnect() {
        isConnected = false
        webSocket?.close(1000, "Client disconnect")
        webSocket = null
    }

    private fun handleMessage(raw: String) {
        try {
            val root = JSONObject(raw)
            when (root.optString("type")) {
                "MASCOT_COMMAND" -> {
                    val cmdObj = root.getJSONObject("command")
                    val payloadObj = cmdObj.optJSONObject("payload") ?: JSONObject()
                    val payloadMap = mutableMapOf<String, String>()
                    val keys = payloadObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        payloadMap[k] = payloadObj.optString(k)
                    }

                    val cmd = MascotCommand(
                        commandId = cmdObj.optString("commandId"),
                        familyId = cmdObj.optString("familyId"),
                        fromDeviceId = cmdObj.optString("fromDeviceId"),
                        toDeviceId = cmdObj.optString("toDeviceId"),
                        senderRole = if (cmdObj.optString("senderRole") == "PARENT") FamilyRole.PARENT else FamilyRole.CHILD,
                        skillId = cmdObj.optString("skillId"),
                        payload = payloadMap,
                        createdAtEpochMs = cmdObj.optLong("createdAtEpochMs", System.currentTimeMillis()),
                        expiresAtEpochMs = cmdObj.optLong("expiresAtEpochMs", System.currentTimeMillis() + 60_000L)
                    )

                    scope.launch(Dispatchers.Main) {
                        val ack = onIncomingCommand(cmd)
                        sendAck(ack)
                    }
                }

                "MASCOT_COMMAND_ACK" -> {
                    val ackObj = root.getJSONObject("ack")
                    val status = runCatching { CommandStatus.valueOf(ackObj.optString("status")) }
                        .getOrDefault(CommandStatus.SUCCESS)
                    val ack = MascotCommandAck(
                        commandId = ackObj.optString("commandId"),
                        fromDeviceId = ackObj.optString("fromDeviceId"),
                        status = status,
                        message = ackObj.optString("message")
                    )
                    scope.launch(Dispatchers.Main) {
                        onAckReceived(ack)
                    }
                }
            }
        } catch (_: Exception) {
            // Bỏ qua frame không đúng định dạng JSON
        }
    }

    private fun sendAck(ack: MascotCommandAck) {
        val dataJson = JSONObject()
        ack.data.forEach { (k, v) -> dataJson.put(k, v) }
        val envelope = JSONObject()
            .put("type", "MASCOT_COMMAND_ACK")
            .put(
                "ack",
                JSONObject()
                    .put("commandId", ack.commandId)
                    .put("status", ack.status.name)
                    .put("message", ack.message)
                    .put("data", dataJson)
            )
        webSocket?.send(envelope.toString())
    }
}
