package com.xnvalabs.smarteyex.data.autoreply

import java.util.Locale

/** Satu pesan pada notifikasi bergaya percakapan, apa adanya dari Android (belum dibersihkan). */
data class RawMessage(
    /** Nama pengirim; null bila notifikasi tidak menyebut pengirim (artinya pemilik ponsel sendiri). */
    val senderName: String?,
    /** Kunci stabil pengirim (Person.key) bila ada. */
    val senderKey: String?,
    val text: String?,
    val timeMs: Long,
    /** Tipe MIME lampiran (gambar, suara, ...) bila pesan membawa berkas. */
    val mediaType: String? = null,
)

/**
 * Isi notifikasi percakapan yang dibaca dari extras Android ([com.xnvalabs.smarteyex.service.ChatNotificationReader]), tanpa objek Android.
 * [groupFlag] null berarti platform tidak menyatakan apa pun.
 */
data class RawChat(
    val packageName: String,
    val key: String,
    val postedAtMs: Long,
    val title: String?,
    val conversationTitle: String?,
    val groupFlag: Boolean?,
    val isSummary: Boolean,
    val userName: String?,
    val userKey: String?,
    val messages: List<RawMessage>,
)

/**
 * Mengubah [RawChat] menjadi [IncomingChat] untuk kebijakan balas otomatis.
 *
 * Tanpa daftar pesan bergaya percakapan (waktu tiap pesan tidak diketahui) hasilnya null: tanpa waktu pesan, pembaruan notifikasi yang
 * sama tidak bisa dibedakan dari pesan baru dan kontak bisa dibalas dua kali. Lebih baik tidak membalas daripada membalas ganda.
 * Pesan tanpa pengirim dianggap dari pemilik ponsel (aturan MessagingStyle Android).
 */
object ChatNotificationParser {
    const val MAX_MESSAGES = 25

    private val selfLabels = setOf("you", "anda", "kamu", "saya", "me", "aku")

    fun build(raw: RawChat): IncomingChat? {
        if (raw.messages.isEmpty()) return null
        val lines = raw.messages.takeLast(MAX_MESSAGES).map { m -> line(m, raw) }
        val senderNames = lines.filter { !it.fromSelf }.map { it.sender }.filter { it.isNotBlank() }.distinct()
        // Bendera eksplisit dari platform menang; tanpa bendera, judul percakapan menandakan grup.
        val isGroup = raw.groupFlag ?: !raw.conversationTitle.isNullOrBlank()
        return IncomingChat(
            packageName = raw.packageName,
            key = raw.key,
            title = oneLine(raw.title.orEmpty(), 160),
            senderNames = senderNames,
            isGroup = isGroup,
            isSummary = raw.isSummary,
            postedAtMs = raw.postedAtMs,
            lines = lines,
        )
    }

    private fun line(m: RawMessage, raw: RawChat): ChatLine {
        val self = isSelf(m, raw)
        val sender = oneLine(m.senderName.orEmpty(), 80)
        val text = m.text.orEmpty()
        return if (text.isBlank() && !m.mediaType.isNullOrBlank()) ChatLine(sender, "", m.timeMs, self, hasMedia = true)
        else ChatLine.of(sender, text, m.timeMs, self)
    }

    private fun isSelf(m: RawMessage, raw: RawChat): Boolean {
        val name = m.senderName?.trim().orEmpty()
        val key = m.senderKey?.trim().orEmpty()
        if (name.isEmpty() && key.isEmpty()) return true
        if (key.isNotEmpty() && key == raw.userKey?.trim()) return true
        val user = raw.userName?.trim().orEmpty()
        if (name.isNotEmpty() && user.isNotEmpty() && name.equals(user, ignoreCase = true)) return true
        return name.lowercase(Locale.ROOT) in selfLabels
    }
}
