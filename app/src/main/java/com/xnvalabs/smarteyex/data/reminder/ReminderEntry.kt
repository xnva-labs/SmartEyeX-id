package com.xnvalabs.smarteyex.data.reminder

import java.util.UUID

/** A locally scheduled reminder with a stable server identity and recurrence. */
data class ReminderEntry(
    val id: Int,
    val title: String,
    val hour: Int,
    val minute: Int,
    val remoteId: String = UUID.randomUUID().toString().replace("-", ""),
    val updatedAt: Long = System.currentTimeMillis(),
    val repeat: String = "daily",
    val dueAt: Long = 0L,
    val notes: String = "",
    /** Menit sebelum kejadian untuk mengingatkan (0 = tepat waktu, 1440 = H-1). Hanya disimpan di ponsel. */
    val leadMinutes: Int = 0,
)
