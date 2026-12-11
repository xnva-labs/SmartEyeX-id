package com.xnvalabs.smarteyex.data.notifications

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationManagerCompat

/** One real Android notification captured by SmartEyeXNotificationListener. */
data class RawNotification(
    val app: String,
    val sender: String,
    val msg: String,
    val timestamp: Long,
    val key: String,
)

/** Kartu teks untuk notifikasi yang seharusnya dibacakan tetapi speaker kacamata tidak tersedia (rencana v2, 1.7). */
data class TextCard(val sender: String, val message: String, val reason: String)

enum class ReplyResult { SENT, SERVICE_UNAVAILABLE, NOTIFICATION_EXPIRED, NO_REPLY_ACTION, SEND_FAILED }

/**
 * Bridge between NotificationListenerService and the Compose screen.
 * Notification content is kept in memory only; reply sending is delegated back to the live
 * listener service so the original app's PendingIntent and RemoteInput are never persisted.
 */
object NotificationRepository {
    private const val MAX_KEPT = 30

    var notifications = mutableStateOf(emptyList<RawNotification>())
        private set
    var modeStatus = mutableStateOf<String?>(null)
    var textCard = mutableStateOf<TextCard?>(null)

    @Volatile
    var replyHandler: ((notificationKey: String, reply: String) -> ReplyResult)? = null

    fun push(app: String, sender: String, msg: String, key: String): Boolean {
        if (key.isBlank() || msg.isBlank()) return false
        val isNew = notifications.value.none { it.key == key }
        notifications.value = (listOf(RawNotification(app, sender, msg, System.currentTimeMillis(), key)) + notifications.value)
            .distinctBy { it.key }
            .take(MAX_KEPT)
        return isNew
    }

    fun sendReply(notificationKey: String, reply: String): ReplyResult {
        if (reply.isBlank()) return ReplyResult.SEND_FAILED
        return replyHandler?.invoke(notificationKey, reply.trim()) ?: ReplyResult.SERVICE_UNAVAILABLE
    }

    /** Whether the user has granted Android's system notification-listener access. */
    fun isAccessGranted(context: Context): Boolean =
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
}
