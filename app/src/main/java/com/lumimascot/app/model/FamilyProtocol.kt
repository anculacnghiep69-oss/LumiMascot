package com.lumimascot.app.model

import java.util.UUID

enum class FamilyRole {
    PARENT,
    CHILD
}

enum class CommandStatus {
    PENDING,
    DELIVERED,
    PROMPTED_ONE_TAP,
    SUCCESS,
    FAILED
}

/**
 * Gói lệnh gửi giữa 2 linh vật trong cùng một gia đình
 * (ví dụ: Linh vật máy Phụ huynh -> Linh vật máy Con).
 */
data class MascotCommand(
    val commandId: String = "cmd_${UUID.randomUUID().toString().take(8)}",
    val familyId: String,
    val fromDeviceId: String,
    val toDeviceId: String,
    val senderRole: FamilyRole,
    val skillId: String,
    val payload: Map<String, String> = emptyMap(),
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val expiresAtEpochMs: Long = System.currentTimeMillis() + 5 * 60_000L
)

/**
 * Gói phản hồi từ linh vật nhận lệnh gửi về linh vật phát lệnh.
 */
data class MascotCommandAck(
    val commandId: String,
    val fromDeviceId: String,
    val status: CommandStatus,
    val message: String,
    val data: Map<String, String> = emptyMap(),
    val respondedAtEpochMs: Long = System.currentTimeMillis()
)
