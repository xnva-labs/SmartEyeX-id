package com.xnvalabs.smarteyex.data.xnai

/**
 * Pemeriksa krisis di sisi HP (versi ringkas dari backend/xnva/xnai/safety.py).
 *
 * Tujuannya satu: pesan yang jelas berisiko tidak pernah berakhir sebagai "Cloud Processing belum
 * diizinkan" atau "tidak ada koneksi". Pemeriksa ini berjalan sebelum CloudGate dan sebelum jaringan,
 * dan tidak mengirim apa pun ke mana pun. Server tetap memeriksa dengan daftar yang lebih lengkap.
 *
 * Daftar ini sengaja lebih sempit dari server (hanya frasa yang jelas). Daftar server HARUS ditinjau
 * praktisi kesehatan jiwa sebelum rilis (docs/CRISIS_PROTOCOL.md); kalau daftar server berubah,
 * ubah juga di sini dan di CrisisGuardTest.
 */
object CrisisGuard {
    const val LEVEL_NONE = "none"
    const val LEVEL_WATCH = "watch"
    const val LEVEL_HIGH = "high"

    /** Nomor layanan. Operator wajib memverifikasi sebelum rilis. */
    const val DIAL_NUMBER = "119"
    const val DIAL_EXTENSION = "8"

    private val benign = Regex(
        "\\bmati\\s*(?:lampu|listrik|gaya|rasa|kutu|angin|batre|baterai|sinyal|mesin|total|ketawa|penasaran|bosan|suri|kipas|hp)\\b" +
            "|\\b(?:lampu|listrik|hp|ponsel|laptop|wifi|internet|sinyal|mesin|motor|mobil|kompor|tv|baterai|batre|jaringan|server|aplikasi|kipas|ac)" +
            "\\s+(?:udah\\s+|sudah\\s+|lagi\\s+|keburu\\s+)?(?:mati|padam)\\b" +
            "|\\b(?:matiin|mematikan|dimatikan|mati-matian|matian)\\b",
        RegexOption.IGNORE_CASE,
    )

    private const val WANT = "(?:pengen|pingin|pengin|ingin|mau|pgn|pgen|kepengen|kepingin|niat)"
    // "hidup" yang bukan keluhan gaya hidup ("hidup susah", "hidup sehat", dst.)
    private const val LIFE = "hidup\\b(?!\\s+(?:susah|miskin|sehat|boros|hemat|mewah|enak|nyaman|bahagia|sederhana|santai|bebas|mandiri))"
    private const val FILL = "(?:\\s+(?:banget|aja|deh|sih|rasanya|saja|udah|sudah))*\\s*"

    private val high = listOf(
        "bunuh\\s*diri", "membunuh\\s*diri", "\\bsuicid(?:e|al)\\b", "\\bkill\\s+myself\\b", "\\bend\\s+my\\s+life\\b",
        "(?:meng|nga)akhiri?(?:n)?\\s*hidup", "\\bakhiri(?:n)?\\s*hidup", "gantung\\s*diri",
        "(?:loncat|lompat|terjun)\\s*(?:dari|ke)\\s*(?:gedung|jembatan|atap|lantai|tebing|rooftop|balkon)",
        "\\boverdosis\\b", "\\boverdose\\b",
        "(?:meny|ny|me)ayat\\s*(?:nadi|tangan|pergelangan|lengan)", "(?:meng|ng)iris\\s*(?:nadi|tangan|pergelangan|lengan)",
        "\\bself[\\s\\-]?harm\\b",
        "(?:meny|ny|men)(?:akiti|akitin)\\s*diri",
        "$WANT$FILL" + "mati\\s*(?:malam\\s*ini|sekarang|hari\\s*ini|besok)",
    ).map { Regex(it, RegexOption.IGNORE_CASE) }

    private val watch = listOf(
        "$WANT$FILL" + "mati\\b",
        "(?:ga|gak|nggak|ngga|enggak|engga|tidak)\\s+(?:mau|kuat|sanggup)\\s+(?:lanjut\\s+)?$LIFE",
        "capek\\s+(?:banget\\s+)?(?:sama\\s+)?$LIFE",
        "lelah\\s+(?:dengan|sama)\\s+hidup",
        "hidup(?:ku|\\s+gue|\\s+aku)?\\s+(?:ga|gak|nggak|tidak)\\s+(?:ada\\s+gunanya|berarti)",
        "lebih\\s+baik\\s+(?:gue|aku|saya)\\s+mati",
        "pengen\\s+(?:menghilang|hilang)\\s+(?:selamanya|dari\\s+dunia)",
        "pengen\\s+tidur\\s+selamanya",
        "\\bi\\s+don'?t\\s+want\\s+to\\s+live\\b",
        "\\bwish\\s+i\\s+was\\s+dead\\b",
    ).map { Regex(it, RegexOption.IGNORE_CASE) }

    private fun normalize(text: String): String {
        val squeezed = text.lowercase().replace(Regex("(.)\\1{2,}"), "\$1")
        return benign.replace(squeezed, " ").replace(Regex("\\s+"), " ").trim()
    }

    fun assess(text: String): String {
        val t = normalize(text)
        if (t.isEmpty()) return LEVEL_NONE
        if (high.any { it.containsMatchIn(t) }) return LEVEL_HIGH
        if (watch.any { it.containsMatchIn(t) }) return LEVEL_WATCH
        return LEVEL_NONE
    }

    /** Balasan statis. Tidak pernah membenarkan keinginan mengakhiri hidup dan menyatakan bahwa XNAI adalah AI. */
    fun replyFor(level: String): String {
        val lead = if (level == LEVEL_HIGH) {
            "Aku serius dengerin kamu, dan aku khawatir sama keselamatanmu sekarang."
        } else {
            "Makasih udah cerita. Kedengarannya berat banget, dan aku peduli sama kamu."
        }
        return lead + "\n\nApa kamu aman sekarang, dan lagi sama siapa? Kalau ada risiko kamu menyakiti diri, " +
            "tolong hubungi orang terdekat yang bisa datang, atau telepon 119 lalu pilih ekstensi 8 (layanan konseling krisis, Kemenkes). " +
            "Kalau ada bahaya langsung, telepon 119 untuk darurat medis.\n\n" +
            "Aku AI, jadi aku tidak bisa mengecek keadaanmu atau memanggilkan bantuan. " +
            "Kamu layak ditemani orang sungguhan malam ini."
    }
}
