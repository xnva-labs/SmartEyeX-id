package com.xnvalabs.smarteyex.data.autoreply

/**
 * Pengelompokan peristiwa: notifikasi percakapan yang sama bisa diperbarui puluhan kali dalam sedetik. Satu putaran yang MENUNGGU giliran
 * sudah cukup, sebab saat mulai ia membaca keadaan notifikasi terbaru. Peristiwa yang tiba saat putaran sedang berjalan boleh antre satu lagi
 * (bisa jadi itu pesan yang lebih baru).
 */
class AutoReplyQueue {
    private val waiting = HashSet<String>()

    /** true: panggil [started] saat giliran tiba. false: sudah ada putaran yang menunggu untuk kunci ini. */
    @Synchronized
    fun offer(key: String): Boolean = waiting.add(key)

    /** Putaran untuk [key] dimulai: peristiwa berikutnya boleh antre lagi. Panggil sebelum membaca keadaan notifikasi. */
    @Synchronized
    fun started(key: String) {
        waiting.remove(key)
    }

    @Synchronized
    fun size(): Int = waiting.size
}
