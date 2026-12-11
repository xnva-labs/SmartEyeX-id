package com.xnvalabs.smarteyex.data.live

/**
 * Profil kecepatan Kamera Live (docs/LIVE_VISION.md). Semua waktu dalam milidetik.
 *
 * Profil mengatur seberapa sering irisan dikirim ke server dan berapa gambar per irisan, jadi langsung menentukan
 * biaya (kuota model gratis), baterai, dan seberapa "nyata" rasanya. HEMAT adalah bawaan.
 */
data class LiveConfig(
    val name: String,
    /** Jarak antar sampel kamera (cuplikan 16x16 untuk penyaring + satu JPEG kecil untuk cincin). */
    val sampleIntervalMs: Long,
    /** Jarak minimum antar irisan yang dikirim ke server. */
    val sliceIntervalMs: Long,
    /** Jumlah gambar per irisan (1 sampai 3), tertua ke terbaru, diambil dari cincin. */
    val framesPerSlice: Int,
    /** Jumlah gambar untuk satu pertanyaan (1 sampai 3). */
    val askFrames: Int,
    /** Lama satu sesi sebelum dijeda; pengguna bisa menekan Lanjutkan. */
    val sessionLimitMs: Long,
    /** Bila pemandangan tidak berubah, tetap kirim satu irisan tiap sekian ms (0 = tidak pernah). */
    val heartbeatMs: Long,
    /** Skor perubahan adegan (0..1) minimal agar irisan dikirim sebelum heartbeat. */
    val changeThreshold: Double,
) {
    /** Batas jumlah irisan per sesi; juga pembilang "irisan 3/30" di layar. */
    val maxSlices: Int get() = (sessionLimitMs / sliceIntervalMs).toInt().coerceAtLeast(1)

    companion object {
        val HEMAT = LiveConfig("HEMAT", 1_000, 20_000, 1, 2, 10 * 60_000L, 120_000, 0.08)
        val SEIMBANG = LiveConfig("SEIMBANG", 1_000, 10_000, 2, 3, 20 * 60_000L, 60_000, 0.06)
        val PENUH = LiveConfig("PENUH", 1_000, 4_000, 3, 3, 60 * 60_000L, 30_000, 0.05)
        val ALL = listOf(HEMAT, SEIMBANG, PENUH)

        fun byName(name: String?): LiveConfig = ALL.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: HEMAT
    }
}

/** Kondisi perangkat yang dibaca perekat tiap beberapa detik. [batteryPercent] -1 berarti tidak diketahui. */
data class LiveConditions(
    val batteryPercent: Int = -1,
    val charging: Boolean = false,
    val thermalSevere: Boolean = false,
    val powerSave: Boolean = false,
)

/** Kegagalan satu permintaan ke server, sudah dikelompokkan oleh perekat. */
data class LiveFailure(val kind: Kind, val message: String, val retryAfterMs: Long = 0) {
    enum class Kind {
        /** Jaringan putus, server sibuk, 5xx: coba lagi dengan jeda yang makin panjang. */
        TRANSIENT,

        /** Kuota harian habis: berhenti sampai besok. */
        QUOTA,

        /** Tidak akan membaik dengan mencoba lagi (belum login, consent mati, server belum dikonfigurasi): berhenti. */
        FATAL,
    }
}
