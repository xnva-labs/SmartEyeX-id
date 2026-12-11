package com.xnvalabs.smarteyex.service

import android.app.RemoteInput
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.xnvalabs.smarteyex.data.notifications.NotificationRepository
import com.xnvalabs.smarteyex.data.notifications.NotificationPreferencesRepository
import com.xnvalabs.smarteyex.data.notifications.ReplyResult

private val KNOWN_APP_LABELS = mapOf(
    "com.whatsapp" to "WhatsApp",
    "org.telegram.messenger" to "Telegram",
    "com.instagram.android" to "Instagram",
    "com.google.android.gm" to "Gmail",
    "com.google.android.youtube" to "YouTube",
)

/**
 * Captures real notifications in memory and supports explicit replies through an app-provided
 * RemoteInput action. SmartEyeX never guesses a reply target and never sends a manually composed reply
 * without a user tap. The one explicit, documented exception is the opt-in "Balas otomatis" mode
 * (data/autoreply, docs/ASSISTANT_FEATURES.md): the owner enables it with consent for chosen contacts only,
 * for a limited time, with a visible notification, an AI disclosure on every reply and hard limits.
 */
class SmartEyeXNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationPreferencesRepository.init(this)
        NotificationRepository.replyHandler = ::sendReply
    }

    override fun onListenerDisconnected() {
        NotificationRepository.replyHandler = null
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        NotificationRepository.replyHandler = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName || sbn.isOngoing ||
            (sbn.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY) != 0) return
        AutoReplyCoordinator.onPosted(this, sbn)
        val extras = sbn.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty().trim()
        val text = extras.getCharSequence("android.text")?.toString().orEmpty().trim()
        val message = text.ifBlank { title }
        if (message.isBlank()) return

        val appLabel = KNOWN_APP_LABELS[sbn.packageName] ?: runCatching {
            val pm = packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault(sbn.packageName)

        if (NotificationRepository.push(appLabel, title, message, sbn.key)) {
            NotificationModeDispatcher.dispatch(this, title, message)
        }
    }

    private fun sendReply(notificationKey: String, reply: String): ReplyResult {
        val notification = runCatching { activeNotifications?.firstOrNull { it.key == notificationKey } }.getOrNull()
            ?: return ReplyResult.NOTIFICATION_EXPIRED
        val actions = notification.notification.actions ?: return ReplyResult.NO_REPLY_ACTION
        val action = actions.firstOrNull { candidate ->
            candidate.remoteInputs?.any { it.allowFreeFormInput } == true
        } ?: return ReplyResult.NO_REPLY_ACTION
        val input = action.remoteInputs?.firstOrNull { it.allowFreeFormInput }
            ?: return ReplyResult.NO_REPLY_ACTION
        val pendingIntent = action.actionIntent ?: return ReplyResult.NO_REPLY_ACTION

        return runCatching {
            val fillIn = Intent()
            val results = android.os.Bundle().apply {
                putCharSequence(input.resultKey, reply)
            }
            RemoteInput.addResultsToIntent(arrayOf(input), fillIn, results)
            pendingIntent.send(this, 0, fillIn)
            ReplyResult.SENT
        }.getOrElse { ReplyResult.SEND_FAILED }
    }
}
