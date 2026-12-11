package com.xnvalabs.smarteyex.data.autoreply

import java.util.Locale

/**
 * Satu baris pada notifikasi percakapan. [fromSelf] true bila pengirimnya pemilik ponsel (termasuk balasan asisten sebelumnya).
 * Pesan yang hanya gambar, suara, stiker, atau berkas dicatat sebagai [hasMedia] dengan [text] kosong.
 */
data class ChatLine(
    val sender: String,
    val text: String,
    val atMs: Long,
    val fromSelf: Boolean,
    val hasMedia: Boolean = false,
) {
    companion object {
        /** Membuat baris dari teks mentah notifikasi: teks pengganti media ("Foto", "Pesan suara", ...) menjadi [hasMedia]. */
        fun of(sender: String, rawText: String, atMs: Long, fromSelf: Boolean): ChatLine {
            val clean = oneLine(rawText, 2000)
            return if (MediaText.isPlaceholder(clean)) ChatLine(sender, "", atMs, fromSelf, hasMedia = true)
            else ChatLine(sender, clean, atMs, fromSelf)
        }
    }
}

/** Satu notifikasi percakapan yang sudah dibaca menjadi data murni (tanpa objek Android). */
data class IncomingChat(
    val packageName: String,
    /** Kunci notifikasi, dipakai untuk membalas lewat RemoteInput pada notifikasi yang sama. */
    val key: String,
    val title: String,
    /** Nama pengirim yang tampil pada baris-baris pesan (untuk mencocokkan kontak pilihan bila judul berupa nama grup atau hitungan). */
    val senderNames: List<String>,
    val isGroup: Boolean,
    val isSummary: Boolean,
    val postedAtMs: Long,
    val lines: List<ChatLine>,
) {
    /** Waktu pesan terakhir yang bermakna (teks atau media); waktu notifikasi bila baris tidak membawa waktu. */
    fun markAtMs(): Long {
        val last = lines.lastOrNull { it.text.isNotBlank() || it.hasMedia } ?: return postedAtMs
        return if (last.atMs > 0) last.atMs else postedAtMs
    }
}

/** Teks pengganti yang dipasang aplikasi percakapan untuk pesan non-teks. */
object MediaText {
    private val label = Regex(
        "^(?:\\d+\\s+)?(?:photos?|foto|gambar|images?|videos?|voice\\s+messages?|pesan\\s+suara|audio|stickers?|stiker|gifs?|" +
            "documents?|dokumen|files?|berkas|contacts?|kontak|locations?|lokasi|live\\s+location|lokasi\\s+real\\s*time|polls?|polling)" +
            "(?:\\s+\\(?\\d+\\)?)?$",
    )

    fun isPlaceholder(text: String): Boolean {
        val t = text.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() || it.isWhitespace() || it == '(' || it == ')' }
            .replace(Regex("\\s+"), " ").trim()
        return t.isNotEmpty() && label.matches(t)
    }
}

/** Pesan yang menyangkut kode, sandi, atau uang: asisten tidak ikut campur (penipuan sering menyamar sebagai kontak). */
object SensitiveText {
    private const val SUFFIX = "(?:nya|ku|mu)?"
    private val patterns = listOf(
        Regex("\\b(?:otp|cvv|pin|passcode)$SUFFIX\\b", RegexOption.IGNORE_CASE),
        Regex("\\bkode\\s*(?:verifikasi|otp|rahasia|keamanan|login|sms)$SUFFIX\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(?:kata\\s*sandi|password|sandi)$SUFFIX\\b", RegexOption.IGNORE_CASE),
        Regex(
            "\\b(?:rekening|no\\.?\\s*rek|transfer|ditransfer|mentransfer|kirim(?:in)?\\s*uang|pinjam(?:in)?\\s*uang|minjam\\s*uang|utang|saldo|" +
                "tagihan|bayar(?:in)?|membayar|dibayar|pembayaran|top\\s*up|e-?wallet|gopay|ovo|shopeepay|qris|virtual\\s*account)$SUFFIX\\b",
            RegexOption.IGNORE_CASE,
        ),
        Regex("\\b(?:verification\\s+code|bank\\s+account|send\\s+(?:me\\s+)?money|wire\\s+transfer|loan)\\b", RegexOption.IGNORE_CASE),
    )

    fun matches(text: String): Boolean = patterns.any { it.containsMatchIn(text) }
}

/** Pesan yang tampak berasal dari balasan otomatis atau bot lain. Dua asisten yang saling membalas akan berputar tanpa henti. */
object AutoReplyDetector {
    private val marker = Regex("^\\s*[\\[(][^\\])]{0,120}[\\])]")
    private val markerWords = Regex("otomatis|automatic|auto[\\s-]?repl|asisten|\\bai\\b|\\bbot\\b", RegexOption.IGNORE_CASE)
    private val phrases = Regex(
        "(?:pesan|balasan|jawaban)\\s+otomatis|auto[\\s-]?repl(?:y|i)|automated\\s+(?:message|reply|response)|this\\s+is\\s+an\\s+automat|" +
            "asisten\\s+ai\\b|\\bai\\s+assistant\\b",
        RegexOption.IGNORE_CASE,
    )

    fun looksAutomated(text: String): Boolean {
        val m = marker.find(text)
        if (m != null && markerWords.containsMatchIn(m.value)) return true
        return phrases.containsMatchIn(text)
    }
}
