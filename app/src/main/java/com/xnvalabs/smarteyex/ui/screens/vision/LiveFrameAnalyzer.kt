package com.xnvalabs.smarteyex.ui.screens.vision

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.xnvalabs.smarteyex.data.live.FrameGeometry
import com.xnvalabs.smarteyex.data.live.SceneChangeDetector
import java.io.ByteArrayOutputStream

/**
 * Penyampel Kamera Live (docs/LIVE_VISION.md): "air" yang mengalir dari kamera. Dipasang pada ImageAnalysis (RGBA_8888,
 * STRATEGY_KEEP_ONLY_LATEST), jadi frame yang tidak sempat diproses langsung gugur tanpa menumpuk.
 *
 * Tiap [intervalMs] satu frame diambil, ditegakkan (diputar sesuai sensor), diperkecil ([FrameGeometry]) lalu dihasilkan dua hal:
 * satu JPEG kecil untuk cincin frame di RAM, dan cuplikan keabuan 16x16 untuk penyaring perubahan adegan. Semuanya berupa
 * ByteArray di memori; tidak ada yang ditulis ke penyimpanan. Gagal mengolah satu frame (memori, format) cukup melaporkan
 * sampel kosong, mesin mengabaikannya dan sesi tidak jatuh.
 *
 * Berjalan di satu thread executor, jadi [lastAt] tidak butuh kunci. [ImageProxy] selalu ditutup, kalau tidak aliran kamera macet.
 */
class LiveFrameAnalyzer(
    private val intervalMs: Long,
    private val onSample: (thumb: ByteArray?, jpeg: ByteArray?) -> Unit,
) : ImageAnalysis.Analyzer {
    private var lastAt = Long.MIN_VALUE

    override fun analyze(image: ImageProxy) {
        try {
            val t = SystemClock.elapsedRealtime()
            if (lastAt != Long.MIN_VALUE && t - lastAt < intervalMs) return
            lastAt = t
            val sample = capture(image)
            onSample(sample.first, sample.second)
        } catch (e: Throwable) {
            onSample(null, null)
        } finally {
            image.close()
        }
    }

    /** (cuplikan 16x16, JPEG) dari satu frame. */
    private fun capture(image: ImageProxy): Pair<ByteArray, ByteArray> {
        val raw = image.toBitmap()
        val rotation = image.imageInfo.rotationDegrees
        var upright: Bitmap? = null
        var small: Bitmap? = null
        try {
            val (targetW, _) = FrameGeometry.scaledSize(raw.width, raw.height, rotation)
            val rotatedW = if (rotation % 180 == 0) raw.width else raw.height
            val scale = targetW.toFloat() / rotatedW
            val matrix = Matrix().apply {
                postRotate(rotation.toFloat())
                postScale(scale, scale)
            }
            val made = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            upright = made

            val jpeg = ByteArrayOutputStream(32 * 1024).also {
                made.compress(Bitmap.CompressFormat.JPEG, FrameGeometry.JPEG_QUALITY, it)
            }.toByteArray()

            val side = FrameGeometry.THUMB_SOURCE_SIDE
            val scaled = Bitmap.createScaledBitmap(made, side, side, true)
            small = scaled
            val pixels = IntArray(side * side)
            scaled.getPixels(pixels, 0, side, 0, 0, side, side)
            return SceneChangeDetector.lumaThumb(pixels, side, side) to jpeg
        } finally {
            if (small != null && small !== upright && small !== raw) small.recycle()
            if (upright != null && upright !== raw) upright.recycle()
            raw.recycle()
        }
    }
}
