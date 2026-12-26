package com.lumimascot.app.model

import java.util.UUID

data class ReminderItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val triggerAtMillis: Long,
    val isDone: Boolean = false
)
