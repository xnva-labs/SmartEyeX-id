package com.xnvalabs.smarteyex.data.live

import kotlin.math.abs

/**
 * Penyaring perubahan adegan: membandingkan cuplikan keabuan 16x16 (256 byte) dua sampel kamera.
 * Murah (256 selisih), jadi bisa dijalankan tiap sampel tanpa memanggil model. Hanya bila pemandangan berubah
 * (atau heartbeat jatuh tempo) sebuah irisan dikirim, itulah "air yang lewat tanpa perlu didinginkan".
 */
object SceneChangeDetector {
    const val THUMB_SIDE = 16
    const val THUMB_SIZE = THUMB_SIDE * THUMB_SIDE

    private const val DARK_MEAN = 12.0
    private const val DARK_SPREAD = 30

    /**
     * Cuplikan keabuan [THUMB_SIDE]x[THUMB_SIDE] dari piksel ARGB_8888 ([argb], baris demi baris, [width]x[height]).
     * Tiap sel adalah rata-rata kecerahan (luma BT.601, bilangan bulat) dari kotak piksel yang menjadi bagiannya, jadi tidak
     * bergantung pada ukuran gambar. Murni dan tanpa alokasi besar; penyampel kamera memanggilnya dengan gambar kecil (64x64).
     */
    fun lumaThumb(argb: IntArray, width: Int, height: Int): ByteArray {
        require(width > 0 && height > 0) { "ukuran gambar tidak valid: ${width}x$height" }
        require(argb.size >= width * height) { "piksel kurang: ${argb.size} < ${width * height}" }
        val out = ByteArray(THUMB_SIZE)
        for (cy in 0 until THUMB_SIDE) {
            val y0 = cy * height / THUMB_SIDE
            val y1 = maxOf(y0 + 1, (cy + 1) * height / THUMB_SIDE).coerceAtMost(height)
            for (cx in 0 until THUMB_SIDE) {
                val x0 = cx * width / THUMB_SIDE
                val x1 = maxOf(x0 + 1, (cx + 1) * width / THUMB_SIDE).coerceAtMost(width)
                var sum = 0L
                var n = 0
                for (y in y0 until maxOf(y1, y0 + 1).coerceAtMost(height)) {
                    val row = y * width
                    for (x in x0 until x1) {
                        val p = argb[row + x]
                        val r = (p shr 16) and 0xFF
                        val g = (p shr 8) and 0xFF
                        val b = p and 0xFF
                        sum += (77 * r + 150 * g + 29 * b) shr 8
                        n++
                    }
                }
                out[cy * THUMB_SIDE + cx] = (if (n == 0) 0L else sum / n).toByte()
            }
        }
        return out
    }

    fun mean(thumb: ByteArray): Double {
        if (thumb.isEmpty()) return 0.0
        var sum = 0L
        for (b in thumb) sum += (b.toInt() and 0xFF)
        return sum.toDouble() / thumb.size
    }

    /**
     * Skor perubahan 0..1. Selisih rata-rata setelah rata-rata kecerahan masing-masing dibuang (supaya auto-exposure
     * tidak dianggap perubahan adegan), ditambah setengah dari selisih kecerahan rata-rata (lampu menyala atau mati tetap terdeteksi).
     * Ukuran yang tidak sama dianggap perubahan penuh (1.0).
     */
    fun score(a: ByteArray, b: ByteArray): Double {
        if (a.size != b.size || a.isEmpty()) return 1.0
        val ma = mean(a)
        val mb = mean(b)
        var diff = 0.0
        for (i in a.indices) {
            val da = (a[i].toInt() and 0xFF) - ma
            val db = (b[i].toInt() and 0xFF) - mb
            diff += abs(da - db)
        }
        val spatial = diff / (255.0 * a.size)
        val brightness = abs(ma - mb) / 255.0
        return (spatial + 0.5 * brightness).coerceIn(0.0, 1.0)
    }

    /** Gelap atau lensa tertutup: rata-rata sangat rendah dan hampir tanpa kontras. */
    fun isDark(thumb: ByteArray): Boolean {
        if (thumb.isEmpty()) return true
        var min = 255
        var max = 0
        for (b in thumb) {
            val v = b.toInt() and 0xFF
            if (v < min) min = v
            if (v > max) max = v
        }
        return mean(thumb) < DARK_MEAN && (max - min) < DARK_SPREAD
    }
}
