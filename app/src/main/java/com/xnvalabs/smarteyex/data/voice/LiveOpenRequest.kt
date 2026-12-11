package com.xnvalabs.smarteyex.data.voice

/**
 * Permintaan "buka kamera live" dari suara atau ketukan notifikasi hanya berlaku sebentar. Bila pengguna baru membuka kunci aplikasi
 * beberapa menit kemudian, kamera tidak boleh menyala sendiri karena ucapan lama yang tidak lagi relevan.
 */
object LiveOpenRequest {
    const val TTL_MS = 2 * 60_000L

    /** [requestedAtMs] 0 berarti tidak ada permintaan. Waktu mundur (jam diubah) dianggap tidak segar. */
    fun isFresh(requestedAtMs: Long, nowMs: Long): Boolean = requestedAtMs > 0L && nowMs - requestedAtMs in 0..TTL_MS
}
