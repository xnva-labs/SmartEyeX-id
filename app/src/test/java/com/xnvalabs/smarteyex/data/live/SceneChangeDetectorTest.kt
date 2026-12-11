package com.xnvalabs.smarteyex.data.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneChangeDetectorTest {
    private fun pattern(seed: Int) = ByteArray(256) { i -> (((i * 7 + seed * 31) % 200) + 30).toByte() }

    @Test
    fun identicalThumbsScoreZero() {
        assertEquals(0.0, SceneChangeDetector.score(pattern(1), pattern(1)), 1e-9)
    }

    @Test
    fun differentSceneScoresWellAboveEveryProfileThreshold() {
        val s = SceneChangeDetector.score(pattern(1), pattern(4))
        assertTrue("skor $s", s > 0.15)
        assertTrue(s <= 1.0)
        for (c in LiveConfig.ALL) assertTrue(s > c.changeThreshold)
    }

    @Test
    fun uniformExposureShiftStaysBelowEveryThreshold() {
        val a = pattern(2)
        val brighter = ByteArray(256) { i -> ((a[i].toInt() and 0xFF) + 10).toByte() }
        val s = SceneChangeDetector.score(a, brighter)
        assertTrue("skor $s", s < 0.03)
        for (c in LiveConfig.ALL) assertTrue(s < c.changeThreshold)
    }

    @Test
    fun lightsGoingOffIsStillAChange() {
        val bright = ByteArray(256) { 200.toByte() }
        val dim = ByteArray(256) { 60.toByte() }
        assertTrue(SceneChangeDetector.score(bright, dim) > LiveConfig.PENUH.changeThreshold)
    }

    @Test
    fun differentSizesCountAsFullChange() {
        assertEquals(1.0, SceneChangeDetector.score(ByteArray(256), ByteArray(100)), 0.0)
        assertEquals(1.0, SceneChangeDetector.score(ByteArray(0), ByteArray(0)), 0.0)
    }

    @Test
    fun darkMeansLowMeanAndLittleContrast() {
        assertTrue(SceneChangeDetector.isDark(ByteArray(256)))
        assertTrue(SceneChangeDetector.isDark(ByteArray(256) { 8.toByte() }))
        assertFalse(SceneChangeDetector.isDark(pattern(3)))
        assertFalse(SceneChangeDetector.isDark(ByteArray(256) { 120.toByte() }))
        assertTrue(SceneChangeDetector.isDark(ByteArray(0)))
    }

    @Test
    fun darkRoomWithABrightLampIsNotDark() {
        val t = ByteArray(256) { 3.toByte() }
        for (i in 0 until 12) t[i] = 250.toByte()
        assertFalse(SceneChangeDetector.isDark(t))
    }

    // ------------------------------------------------------------------ lumaThumb

    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun lumaThumbHasFixedSizeWhateverTheImageSize() {
        for ((w, h) in listOf(64 to 64, 640 to 480, 17 to 33, 5 to 5, 16 to 16, 1 to 1)) {
            val t = SceneChangeDetector.lumaThumb(IntArray(w * h) { argb(10, 20, 30) }, w, h)
            assertEquals("$w x $h", 256, t.size)
        }
    }

    @Test
    fun lumaWeightsFollowTheEyesSensitivity() {
        fun luma(r: Int, g: Int, b: Int) = SceneChangeDetector.lumaThumb(IntArray(64 * 64) { argb(r, g, b) }, 64, 64)[0].toInt() and 0xFF
        assertEquals(255, luma(255, 255, 255))
        assertEquals(0, luma(0, 0, 0))
        assertTrue(luma(0, 255, 0) > luma(255, 0, 0))
        assertTrue(luma(255, 0, 0) > luma(0, 0, 255))
        assertEquals(76, luma(255, 0, 0))
        assertEquals(149, luma(0, 255, 0))
        assertEquals(28, luma(0, 0, 255))
    }

    @Test
    fun lumaThumbKeepsTheSpatialLayout() {
        // Separuh kiri hitam, separuh kanan putih.
        val w = 64
        val h = 64
        val px = IntArray(w * h) { i -> if (i % w < w / 2) argb(0, 0, 0) else argb(255, 255, 255) }
        val t = SceneChangeDetector.lumaThumb(px, w, h)
        for (cy in 0 until 16) {
            for (cx in 0 until 16) {
                val v = t[cy * 16 + cx].toInt() and 0xFF
                if (cx < 8) assertEquals("kiri $cx,$cy", 0, v) else assertEquals("kanan $cx,$cy", 255, v)
            }
        }
    }

    @Test
    fun lumaThumbAveragesWithinEachCell() {
        // Papan catur piksel per piksel (hitam/putih) harus menjadi abu-abu sekitar 127 di setiap sel.
        val px = IntArray(64 * 64) { i -> if ((i % 64 + i / 64) % 2 == 0) argb(0, 0, 0) else argb(255, 255, 255) }
        val t = SceneChangeDetector.lumaThumb(px, 64, 64)
        for (v in t) assertTrue("nilai ${v.toInt() and 0xFF}", (v.toInt() and 0xFF) in 120..135)
    }

    @Test
    fun lumaThumbIgnoresAlphaAndMatchesTheDetectors() {
        val opaque = SceneChangeDetector.lumaThumb(IntArray(64 * 64) { argb(200, 100, 50) }, 64, 64)
        val clear = SceneChangeDetector.lumaThumb(IntArray(64 * 64) { (0x00 shl 24) or (200 shl 16) or (100 shl 8) or 50 }, 64, 64)
        assertTrue(opaque.contentEquals(clear))
        assertEquals(0.0, SceneChangeDetector.score(opaque, clear), 0.0)
        assertFalse(SceneChangeDetector.isDark(opaque))
        assertTrue(SceneChangeDetector.isDark(SceneChangeDetector.lumaThumb(IntArray(64 * 64) { argb(2, 2, 2) }, 64, 64)))
    }

    @Test
    fun tinyImagesStillFillEveryCell() {
        val t = SceneChangeDetector.lumaThumb(intArrayOf(argb(255, 255, 255)), 1, 1)
        for (v in t) assertEquals(255, v.toInt() and 0xFF)
    }

    @Test(expected = IllegalArgumentException::class)
    fun lumaThumbRejectsTooFewPixels() {
        SceneChangeDetector.lumaThumb(IntArray(10), 64, 64)
    }

    @Test(expected = IllegalArgumentException::class)
    fun lumaThumbRejectsEmptyImage() {
        SceneChangeDetector.lumaThumb(IntArray(0), 0, 0)
    }
}
