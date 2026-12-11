package com.xnvalabs.smarteyex.data.voice

/** Perintah suara yang dikenali dari hasil transkripsi saat mic ON. Mematikan mic ditangani terpisah oleh [VoiceCommands.isMicOff]. */
sealed class VoiceCommand {
    data class MusicPlay(val query: String) : VoiceCommand()
    data object MusicResume : VoiceCommand()
    data object MusicPause : VoiceCommand()
    data object MusicNext : VoiceCommand()
    data object MusicPrevious : VoiceCommand()
    data object VolumeUp : VoiceCommand()
    data object VolumeDown : VoiceCommand()
    data class AutoReplyOn(val durationMs: Long) : VoiceCommand()
    data object AutoReplyOff : VoiceCommand()
    data object LiveOpen : VoiceCommand()
    data object LiveClose : VoiceCommand()
    data object TimeNow : VoiceCommand()
    data object DateToday : VoiceCommand()
}

/**
 * Pengurai perintah suara. Murni: teks masuk, perintah keluar. Sengaja KETAT: seluruh ucapan harus berbentuk perintah pendek
 * (kata kerja + objek, tanpa kalimat lain di depan atau belakang), karena saat mic ON semua ucapan lain diteruskan ke obrolan
 * dan perintah yang salah kenal lebih merugikan daripada perintah yang tidak dikenali. "Putar balik aja" bukan perintah musik;
 * "putar lagu X" ya. Pemeriksaan krisis berjalan SEBELUM pengurai ini (lihat PhoneVoiceAssistant).
 */
object VoiceCommandRouter {
    const val DEFAULT_AUTOREPLY_MS = 2 * 60 * 60_000L
    const val MIN_AUTOREPLY_MS = 15 * 60_000L
    const val MAX_AUTOREPLY_MS = 12 * 60 * 60_000L
    private const val MAX_WORDS = 14
    private const val MAX_QUERY_WORDS = 8

    /** Contoh ucapan untuk layar Asisten. */
    val HELP: List<Pair<String, String>> = listOf(
        "Putar lagu <judul atau artis>" to "Memutar lewat aplikasi musik di ponsel",
        "Jeda musik / Lanjutkan musik" to "Mengatur pemutaran yang sedang berjalan",
        "Lagu berikutnya / Lagu sebelumnya" to "Pindah lagu",
        "Naikkan volume / Turunkan volume" to "Volume suara ponsel",
        "Aktifkan balas otomatis selama 2 jam" to "Menyalakan balas otomatis WhatsApp (tanpa durasi: 2 jam)",
        "Matikan balas otomatis" to "Mematikan balas otomatis",
        "Buka kamera live / Tutup kamera live" to "Membuka dan menyalakan Kamera Live (dari latar belakang butuh satu ketukan notifikasi), atau menghentikannya",
        "Jam berapa? / Hari apa?" to "Dijawab dari jam ponsel, tanpa internet",
        "Matikan mic" to "Mematikan mikrofon",
    )

    private const val PRE = "(?:(?:tolong|coba|bisa|ayo|yuk|hei|hai|oke|ok|eh)\\s+)*"
    private const val POST = "(?:\\s+(?:dong|ya|yah|deh|sih|nih|please|plis|dulu|aja|saja|sekarang))*"
    private const val MUSIC = "(?:lagu|musik|lagunya|musiknya|song|music|track)"
    private const val PLAY = "(?:putar|putarkan|putarin|puterin|puter|mainkan|mainin|setel|setelkan|setelin|play)"
    private const val AR = "(?:balas(?:an)?\\s+otomatis|auto\\s*reply|auto\\s*balas)"
    private const val CAM = "(?:kamera|camera)\\s+(?:live|langsung|realtime|real\\s*time)"

    private fun r(body: String) = Regex("^$PRE$body$POST$")

    private val next = listOf(
        r("(?:(?:lagu|musik)\\s+)?(?:berikutnya|selanjutnya|next)"),
        r("(?:ganti|skip|lewati|lewatin|pindah|next|loncat)\\s+(?:ke\\s+)?$MUSIC(?:\\s+(?:berikutnya|selanjutnya|lain|lainnya|yang\\s+lain|baru))?"),
        // "putar lagu" saja berarti melanjutkan; hanya "putar lagu berikutnya" yang berarti pindah
        r("$PLAY\\s+(?:ke\\s+)?$MUSIC\\s+(?:berikutnya|selanjutnya|lain|lainnya|yang\\s+lain|baru)"),
        r("skip"),
    )
    private val previous = listOf(
        r("(?:(?:$PLAY|kembali\\s+ke|balik\\s+ke|ulang)\\s+)?$MUSIC\\s+(?:sebelumnya|tadi|sebelum\\s+ini)"),
        r("(?:previous|prev|sebelumnya)"),
    )
    private val pause = listOf(
        r("(?:jeda|jedakan|pause|hentikan|berhenti|stop|setop|matikan|matiin|diamkan|tahan)\\s+(?:memutar\\s+)?$MUSIC"),
        r("(?:pause|jeda)"),
    )
    private val resume = listOf(
        r("(?:$PLAY|lanjut|lanjutkan|lanjutin|terusin|teruskan|resume|nyalakan|nyalain|hidupkan)\\s+(?:lagi\\s+)?$MUSIC(?:\\s+lagi)?"),
    )
    private val play = r("$PLAY\\s+(?:lagu|musik|song|music)\\s+(.+?)")
    private val volumeUp = listOf(
        r("(?:naikkan|naikin|naikan|besarkan|besarin|gedein|keraskan|kerasin|tambah|tambahkan|tambahin)\\s+(?:suara|volume|volumenya|suaranya)"),
        r("(?:volume|suara)\\s+(?:naik|up|besar|keras)"),
    )
    private val volumeDown = listOf(
        r("(?:turunkan|turunin|kecilkan|kecilin|pelankan|pelanin|kurangi|kurangin)\\s+(?:suara|volume|volumenya|suaranya)"),
        r("(?:volume|suara)\\s+(?:turun|down|kecil|pelan)"),
    )
    private val autoReplyOn = r("(?:aktifkan|aktifin|nyalakan|nyalain|hidupkan|hidupin|mulai|jalankan)\\s+(?:mode\\s+)?$AR(?:\\s+(?:selama|untuk)\\s+(.+?))?")
    private val autoReplyOff = r("(?:matikan|matiin|nonaktifkan|hentikan|berhenti|stop|setop|akhiri)\\s+(?:mode\\s+)?$AR")
    private val liveOpen = r("(?:buka|bukain|bukakan|nyalakan|nyalain|aktifkan|mulai|hidupkan|jalankan)\\s+(?:mode\\s+)?$CAM")
    private val liveClose = r("(?:tutup|matikan|matiin|hentikan|berhenti|stop|nonaktifkan|akhiri)\\s+(?:mode\\s+)?$CAM")
    private val time = r("(?:sekarang\\s+)?(?:jam|pukul)\\s+berapa(?:\\s+sekarang)?")
    private val date = r("(?:sekarang\\s+)?(?:hari\\s+ini\\s+)?(?:hari\\s+apa|tanggal\\s+berapa)(?:\\s+sekarang)?")

    private val queryLead = Regex("^(?:yang\\s+)?(?:berjudul|judul|dari|oleh|nya)\\s+|^yang\\s+")
    private val queryTail = Regex("\\s+(?:di|dari|lewat|pakai|pake|via)\\s+(?:youtube\\s+music|you\\s*tube|youtube|spotify|yt)$")
    private val vague = setOf("berikutnya", "selanjutnya", "sebelumnya", "tadi", "lagi", "ini", "itu", "apa", "aja", "saja", "dong", "ya")

    /**
     * @param wakeWord bila tidak kosong, ucapan harus diawali kata ini (mis. "xnai") untuk dikenali sebagai perintah; kata itu dibuang.
     * @return perintah, atau null bila ucapan ini obrolan biasa.
     */
    fun parse(raw: String, wakeWord: String? = null): VoiceCommand? {
        var t = VoiceCommands.normalize(raw)
        if (!wakeWord.isNullOrBlank()) {
            val w = VoiceCommands.normalize(wakeWord)
            if (w.isNotEmpty()) {
                if (t != w && !t.startsWith("$w ")) return null
                t = t.removePrefix(w).trim()
            }
        }
        if (t.isEmpty() || t.split(' ').size > MAX_WORDS) return null

        if (next.any { it.matches(t) }) return VoiceCommand.MusicNext
        if (previous.any { it.matches(t) }) return VoiceCommand.MusicPrevious
        if (pause.any { it.matches(t) }) return VoiceCommand.MusicPause
        if (resume.any { it.matches(t) }) return VoiceCommand.MusicResume
        play.matchEntire(t)?.let { m -> cleanQuery(m.groupValues[1])?.let { return VoiceCommand.MusicPlay(it) } }
        if (volumeUp.any { it.matches(t) }) return VoiceCommand.VolumeUp
        if (volumeDown.any { it.matches(t) }) return VoiceCommand.VolumeDown
        autoReplyOn.matchEntire(t)?.let { m -> return VoiceCommand.AutoReplyOn(duration(m.groupValues[1])) }
        if (autoReplyOff.matches(t)) return VoiceCommand.AutoReplyOff
        if (liveOpen.matches(t)) return VoiceCommand.LiveOpen
        if (liveClose.matches(t)) return VoiceCommand.LiveClose
        if (time.matches(t)) return VoiceCommand.TimeNow
        if (date.matches(t)) return VoiceCommand.DateToday
        return null
    }

    /** Judul atau artis: tanpa awalan "yang berjudul", tanpa petunjuk aplikasi di akhir, 2 karakter sampai 8 kata. */
    internal fun cleanQuery(raw: String): String? {
        var q = raw.trim()
        q = queryTail.replace(q, "").trim()
        q = queryLead.replace(q, "").trim()
        // sisa kata pengisi di ujung ("... dong ya") dibuang
        val words = q.split(' ').filter { it.isNotEmpty() }.toMutableList()
        while (words.isNotEmpty() && words.last() in vague) words.removeAt(words.size - 1)
        if (words.isEmpty() || words.size > MAX_QUERY_WORDS) return null
        val out = words.joinToString(" ")
        return if (out.length < 2 || out in vague) null else out
    }

    private val words = mapOf(
        "satu" to 1, "dua" to 2, "tiga" to 3, "empat" to 4, "lima" to 5, "enam" to 6, "tujuh" to 7, "delapan" to 8,
        "sembilan" to 9, "sepuluh" to 10, "sebelas" to 11, "dua belas" to 12, "lima belas" to 15, "dua puluh" to 20,
        "tiga puluh" to 30, "empat puluh lima" to 45,
    )

    /** "2 jam", "dua jam", "setengah jam", "sejam", "45 menit". Tidak terbaca atau di luar batas: 2 jam (bawaan) atau dijepit ke 15 menit sampai 12 jam. */
    internal fun duration(phrase: String): Long {
        val p = phrase.trim()
        if (p.isEmpty()) return DEFAULT_AUTOREPLY_MS
        val ms = when {
            Regex("^setengah\\s+jam$").matches(p) -> 30 * 60_000L
            p == "sejam" -> 60 * 60_000L
            else -> {
                val m = Regex("^(\\d{1,3}|[a-z]+(?: [a-z]+){0,2})\\s*(jam|menit)$").matchEntire(p) ?: return DEFAULT_AUTOREPLY_MS
                val n = m.groupValues[1].toIntOrNull() ?: words[m.groupValues[1]] ?: return DEFAULT_AUTOREPLY_MS
                n * (if (m.groupValues[2] == "jam") 60 * 60_000L else 60_000L)
            }
        }
        return ms.coerceIn(MIN_AUTOREPLY_MS, MAX_AUTOREPLY_MS)
    }
}

