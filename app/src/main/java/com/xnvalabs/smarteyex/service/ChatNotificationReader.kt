package com.xnvalabs.smarteyex.service

import android.app.Notification
import android.app.Person
import android.os.Bundle
import android.service.notification.StatusBarNotification
import com.xnvalabs.smarteyex.data.autoreply.RawChat
import com.xnvalabs.smarteyex.data.autoreply.RawMessage

/**
 * Membaca extras notifikasi bergaya percakapan (Notification.MessagingStyle) menjadi [RawChat]; penguraian dan keputusannya ada di
 * lapisan murni ([com.xnvalabs.smarteyex.data.autoreply.ChatNotificationParser]) supaya bisa diuji. Hanya membaca: tidak ada yang disimpan.
 *
 * Kunci per pesan mengikuti Notification.MessagingStyle.Message.toBundle (platform dan androidx memakai kunci yang sama):
 * "text", "time", "sender", "sender_person" (Person, atau Bundle dari androidx), "type" (MIME lampiran).
 */
object ChatNotificationReader {
    private const val KEY_TEXT = "text"
    private const val KEY_TIME = "time"
    private const val KEY_SENDER = "sender"
    private const val KEY_SENDER_PERSON = "sender_person"
    private const val KEY_TYPE = "type"
    private const val KEY_PERSON_NAME = "name"
    private const val KEY_PERSON_KEY = "key"

    fun read(sbn: StatusBarNotification): RawChat {
        val n = sbn.notification
        val extras: Bundle = n.extras ?: Bundle.EMPTY
        val (userName, userKey) = person(extras.valueOf(Notification.EXTRA_MESSAGING_PERSON))
        return RawChat(
            packageName = sbn.packageName,
            key = sbn.key,
            postedAtMs = sbn.postTime,
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
            groupFlag = if (extras.containsKey(Notification.EXTRA_IS_GROUP_CONVERSATION)) extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION) else null,
            isSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
            userName = userName,
            userKey = userKey,
            messages = messages(extras),
        )
    }

    @Suppress("DEPRECATION")
    private fun messages(extras: Bundle): List<RawMessage> {
        val items = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return emptyList()
        return items.mapNotNull { item ->
            val b = item as? Bundle ?: return@mapNotNull null
            val (personName, personKey) = person(b.valueOf(KEY_SENDER_PERSON))
            RawMessage(
                senderName = personName ?: b.getCharSequence(KEY_SENDER)?.toString(),
                senderKey = personKey,
                text = b.getCharSequence(KEY_TEXT)?.toString(),
                timeMs = b.getLong(KEY_TIME),
                mediaType = b.getString(KEY_TYPE),
            )
        }
    }

    /** (nama, kunci) dari Person platform atau dari Bundle androidx. */
    private fun person(value: Any?): Pair<String?, String?> = when (value) {
        is Person -> value.name?.toString() to value.key
        is Bundle -> value.getCharSequence(KEY_PERSON_NAME)?.toString() to value.getString(KEY_PERSON_KEY)
        else -> null to null
    }

    @Suppress("DEPRECATION")
    private fun Bundle.valueOf(key: String): Any? = get(key)
}
