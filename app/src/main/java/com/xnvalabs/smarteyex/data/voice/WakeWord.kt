package com.xnvalabs.smarteyex.data.voice

/**
 * Kata panggil opsional untuk perintah suara (bawaan: tidak ada). Bila diisi, ucapan baru dianggap perintah kalau diawali kata ini
 * ("asisten, putar lagu ..."); tanpa kata itu ucapan diteruskan ke obrolan. Pengenalan kata dilakukan SETELAH transkripsi, jadi ini
 * bukan deteksi di perangkat: mikrofon tetap memotong ucapan dan mengirimnya seperti biasa. Pilih kata yang mudah ditranskripsi.
 */
object WakeWord {
    const val MIN_LEN = 3
    const val MAX_LEN = 20

    /** True bila ucapan diawali kata panggil (kata utuh, bukan awalan kata lain). Tanpa kata panggil: selalu false. */
    fun addressed(raw: String, wakeWord: String?): Boolean {
        if (wakeWord.isNullOrBlank()) return false
        val w = VoiceCommands.normalize(wakeWord)
        if (w.isEmpty()) return false
        val t = VoiceCommands.normalize(raw)
        return t == w || t.startsWith("$w ")
    }

    /** Huruf kecil, huruf dan angka saja, satu atau dua kata, 3 sampai 20 karakter. Selain itu: kosong (dimatikan). */
    fun sanitize(raw: String): String {
        val t = VoiceCommands.normalize(raw)
        if (t.length < MIN_LEN || t.length > MAX_LEN) return ""
        if (t.split(' ').size > 2) return ""
        return t
    }
}
