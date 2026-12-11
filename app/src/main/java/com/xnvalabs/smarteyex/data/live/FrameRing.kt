package com.xnvalabs.smarteyex.data.live

/** Satu sampel kamera di RAM: JPEG kecil untuk server dan cuplikan 16x16 untuk penyaring. [atMs] memakai jam monoton. */
class LiveFrame(val atMs: Long, val jpeg: ByteArray, val thumb: ByteArray)

/**
 * Cincin frame di RAM, kapasitas tetap (bawaan 3). Frame baru mendorong yang tertua keluar dan yang keluar langsung dibuang
 * ("ember"). Isi cincin adalah "beberapa detik terakhir" yang dipakai irisan dan pertanyaan. Tidak pernah ditulis ke penyimpanan;
 * [clear] dipanggil saat berhenti.
 */
class FrameRing(val capacity: Int = 3) {
    private val frames = ArrayDeque<LiveFrame>()

    val size: Int get() = frames.size

    /** Menambah frame; mengembalikan frame tertua yang tergeser keluar (atau null). */
    fun push(frame: LiveFrame): LiveFrame? {
        frames.addLast(frame)
        return if (frames.size > capacity) frames.removeFirst() else null
    }

    fun newest(): LiveFrame? = frames.lastOrNull()

    fun all(): List<LiveFrame> = frames.toList()

    /** Frame yang lebih baru dari [atMs] (belum pernah dikirim sebagai irisan). */
    fun after(atMs: Long): List<LiveFrame> = frames.filter { it.atMs > atMs }

    fun clear() = frames.clear()

    companion object {
        /**
         * Pilih paling banyak [n] frame dari [source] (tertua ke terbaru), tersebar merata dan selalu memuat yang terbaru.
         * n=1: hanya yang terbaru. n=2: tertua dan terbaru. n=3: tertua, tengah, terbaru.
         */
        fun spread(source: List<LiveFrame>, n: Int): List<LiveFrame> {
            if (n <= 0 || source.isEmpty()) return emptyList()
            if (source.size <= n) return source
            if (n == 1) return listOf(source.last())
            val last = source.size - 1
            val idx = (0 until n).map { k -> Math.round(k * last.toDouble() / (n - 1)).toInt() }.distinct()
            return idx.map { source[it] }
        }
    }
}
