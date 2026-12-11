package com.xnvalabs.smarteyex.data.voice

import java.net.URLEncoder

/** Cara perintah "putar lagu X" dijalankan. [NONE]: tidak ada jalan yang bisa dipakai. */
enum class MusicRoute {
    /** Dikirim langsung ke sesi media yang sedang aktif (bisa dari latar belakang, tanpa membuka layar). */
    SESSION,

    /** Aplikasi musik dibuka dengan pencarian (aplikasi SmartEyeX sedang tampil, jadi Android mengizinkan). */
    INTENT_NOW,

    /** Sama, tetapi lewat notifikasi yang harus diketuk (Android melarang aplikasi di latar membuka layar sendiri). */
    INTENT_TAP,

    /** Hasil pencarian di web dibuka sekarang. */
    WEB_NOW,

    /** Hasil pencarian di web lewat notifikasi yang harus diketuk. */
    WEB_TAP,
    NONE,
}

/**
 * Pilihan jalur pemutaran musik. Tidak ada pengambilan audio dari situs mana pun dan tidak ada pemutar di dalam aplikasi: lagu diputar oleh
 * aplikasi musik pengguna sendiri, atau pengguna diarahkan ke hasil pencarian di situs resminya.
 *
 * Android 10+ melarang aplikasi yang tidak sedang tampil memulai activity (foreground service pun bukan pengecualian), jadi dari latar
 * belakang hanya dua jalur yang benar-benar tanpa sentuhan: sesi media yang sudah aktif, dan tombol media. Selain itu butuh satu ketukan.
 */
object MusicPlanner {
    private const val MAX_QUERY = 80

    /** Judul atau artis aman untuk dikirim ke aplikasi lain: huruf, angka, dan sedikit tanda baca (' - & .); karakter lain jadi spasi; satu spasi; paling panjang 80 karakter. */
    fun safeQuery(raw: String): String {
        val sb = StringBuilder()
        for (ch in raw) sb.append(if (ch.isLetterOrDigit() || ch == '\'' || ch == '-' || ch == '&' || ch == '.') ch else ' ')
        return sb.toString().replace(Regex(" {2,}"), " ").trim().take(MAX_QUERY).trim()
    }

    fun route(sessionCanSearch: Boolean, hasSearchHandler: Boolean, appForeground: Boolean): MusicRoute = when {
        sessionCanSearch -> MusicRoute.SESSION
        hasSearchHandler -> if (appForeground) MusicRoute.INTENT_NOW else MusicRoute.INTENT_TAP
        else -> if (appForeground) MusicRoute.WEB_NOW else MusicRoute.WEB_TAP
    }

    fun searchUrl(query: String): String = "https://www.youtube.com/results?search_query=" + URLEncoder.encode(query, "UTF-8")
}
