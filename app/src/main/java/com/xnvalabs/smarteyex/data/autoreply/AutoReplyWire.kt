package com.xnvalabs.smarteyex.data.autoreply

/**
 * Bentuk data ke dan dari server (POST /v1/xnai/autoreply), tanpa JSON supaya bisa diuji murni. Aturan server (docs/openapi.yaml):
 * paling banyak 6 baris, tiap teks 1 sampai 600 karakter, baris terakhir harus dari kontak.
 */
object AutoReplyWire {
    const val MAX_LINES = 6
    const val MAX_LINE_CHARS = 600

    /** Pengganti teks untuk baris yang hanya berisi gambar, suara, atau berkas: server menolak teks kosong. */
    const val MEDIA_PLACEHOLDER = "[lampiran: gambar, suara, atau berkas]"

    const val WHO_CONTACT = "contact"
    const val WHO_OWNER = "owner"

    data class Line(val who: String, val text: String)

    fun lines(request: AutoReplyEngine.Request): List<Line> {
        val mapped = request.lines.mapNotNull { l ->
            val text = if (l.text.isBlank() && l.hasMedia) MEDIA_PLACEHOLDER else oneLine(l.text, MAX_LINE_CHARS)
            if (text.isBlank()) null else Line(if (l.fromSelf) WHO_OWNER else WHO_CONTACT, text)
        }.takeLast(MAX_LINES)
        val lastContact = mapped.indexOfLast { it.who == WHO_CONTACT }
        return if (lastContact < 0) emptyList() else mapped.subList(0, lastContact + 1)
    }

    fun reply(text: String?, crisis: Boolean, crisisLevel: String?, skip: Boolean, fallback: Boolean): AutoReplyEngine.ServerReply =
        AutoReplyEngine.ServerReply(text.orEmpty(), crisis, crisisLevel.orEmpty(), skip, fallback)

    /** Hanya gangguan sementara yang dicoba lagi: jaringan putus, batas waktu, atau galat server. Sisanya (izin, kuota, sesi) tidak membaik dalam hitungan detik. */
    fun retryable(status: Int, code: String): Boolean = (status == 0 && code == "network") || status == 408 || status in 500..599
}
