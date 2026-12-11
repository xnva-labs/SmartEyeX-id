package com.xnvalabs.smarteyex.data.live

/**
 * Mengenali ucapan yang bertanya tentang apa yang sedang terlihat kamera ("ini apa?", "ada apa di depan saya?",
 * "tulisannya apa?"). Hanya dipakai saat sesi Kamera Live aktif ([LiveVisionRepository.wantsSpeech]); di luar itu ucapan
 * yang sama diperlakukan sebagai percakapan biasa.
 *
 * Sengaja konservatif: pertanyaan pengetahuan umum ("apa itu fotosintesis") dan perintah ("buka kamera", "putar lagu") bukan
 * pertanyaan visual. Salah mengarahkan ke kamera memboroskan kuota; salah melewatkan hanya membuat pengguna mengetik pertanyaannya.
 */
object VisualQuestion {
    private val COMMAND_START = Regex(
        "^(?:tolong\\s+|coba\\s+|bisa\\s+)?(?:buka|tutup|matikan|nyalakan|hidupkan|aktifkan|nonaktifkan|putar|setel|stel|ganti|skip|lewati|" +
            "jeda|hentikan|berhenti|lanjut|lanjutkan|naikkan|turunkan|besarkan|kecilkan|cari|catat|ingatkan|set|tambah|hapus)\\b",
    )

    private val POSITIVE = listOf(
        // "apa yang kamu lihat", "apa yang terlihat", "siapa yang kelihatan"
        Regex("\\b(?:apa|siapa|berapa)\\b.*\\b(?:lihat|liat|kelihatan|keliatan|terlihat|keliatannya|tampak|terbaca)\\b"),
        // "kamu lihat apa", "lu bisa lihat ini"
        Regex("\\b(?:kamu|kau|lu|lo|anda)\\s+(?:bisa\\s+|dapat\\s+|lagi\\s+)?(?:lihat|liat)\\b"),
        // "ini apa", "itu benda apa", "apa ini", "apa itu" hanya bila ucapannya pendek
        Regex("^(?:(?:tolong|coba)\\s+)?(?:ini|itu)\\s+(?:benda\\s+|barang\\s+|makanan\\s+|minuman\\s+|buah\\s+|hewan\\s+|tanaman\\s+|tulisan\\s+|warna\\s+)?apa(?:\\s+(?:ya|sih|dong|nih))?$"),
        Regex("^(?:(?:tolong|coba)\\s+)?apa\\s+(?:ini|itu)(?:\\s+(?:ya|sih|dong|nih))?$"),
        // "ada apa di depan saya", "di sekitar saya ada apa", "ada tangga di depan"
        Regex("\\bada\\b.*\\b(?:depan|sekitar|samping|sebelah|belakang|sini|situ)\\b"),
        Regex("\\b(?:depan|sekitar|samping|sebelah)\\b.*\\bada\\b"),
        // membaca teks di depan kamera
        Regex("\\b(?:baca|bacain|bacakan)\\b.*\\b(?:tulisan|teks|papan|label|plang|rambu|menu|nomor|harga|kemasan|tanda)\\b"),
        Regex("\\b(?:tulisan|tulisannya|teks|labelnya|plang|papan)\\b.*\\b(?:apa|bunyi|isinya)\\b"),
        Regex("\\bbertuliskan\\s+apa\\b"),
        // meminta deskripsi
        Regex("\\b(?:jelaskan|deskripsikan|gambarkan|ceritakan)\\b.*\\b(?:yang\\s+(?:kamu\\s+)?(?:lihat|terlihat)|gambar|pemandangan|suasana|sekitar)\\b"),
        // warna dan jumlah di depan kamera
        Regex("\\bwarna(?:nya)?\\s+apa\\b"),
        Regex("\\bada\\s+berapa\\b.*\\b(?:di|disini|depan|situ|sini)\\b"),
        // keselamatan lingkungan
        Regex("\\b(?:aman|bahaya)\\b.*\\b(?:nyebrang|menyeberang|seberang|lewat|maju|jalan)\\b"),
        Regex("\\b(?:ada|apakah\\s+ada)\\b.*\\b(?:mobil|motor|kendaraan|tangga|lubang|penghalang|halangan|orang)\\b"),
    )

    fun normalize(text: String): String =
        text.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    fun isVisual(text: String): Boolean {
        val t = normalize(text)
        if (t.isEmpty() || t.length > 160) return false
        if (COMMAND_START.containsMatchIn(t)) return false
        return POSITIVE.any { it.containsMatchIn(t) }
    }
}
