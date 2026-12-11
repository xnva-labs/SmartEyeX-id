package com.xnvalabs.smarteyex.data.live

/**
 * Hitungan ukuran sampel kamera (murni, supaya bisa diuji). Gambar dari sensor diputar ke tegak lalu diperkecil agar sisi
 * terpanjangnya paling besar [MAX_SIDE] px: cukup untuk model gambar membaca adegan dan teks besar, tetapi tiap JPEG tetap
 * kecil (puluhan KB) sehingga irisan yang dikirim ringan dan cincin di RAM hanya beberapa ratus KB.
 */
object FrameGeometry {
    const val MAX_SIDE = 448
    const val THUMB_SOURCE_SIDE = 64
    const val JPEG_QUALITY = 60

    /** Ukuran (lebar, tinggi) hasil setelah diputar [rotationDegrees] (kelipatan 90) dan diperkecil; tidak pernah diperbesar. */
    fun scaledSize(srcWidth: Int, srcHeight: Int, rotationDegrees: Int, maxSide: Int = MAX_SIDE): Pair<Int, Int> {
        require(srcWidth > 0 && srcHeight > 0) { "ukuran gambar tidak valid: ${srcWidth}x$srcHeight" }
        require(maxSide > 0) { "maxSide harus positif" }
        val turned = ((rotationDegrees % 360) + 360) % 360
        val (w, h) = if (turned == 90 || turned == 270) srcHeight to srcWidth else srcWidth to srcHeight
        val longest = maxOf(w, h)
        if (longest <= maxSide) return w to h
        val scale = maxSide.toDouble() / longest
        return maxOf(1, Math.round(w * scale).toInt()) to maxOf(1, Math.round(h * scale).toInt())
    }
}
