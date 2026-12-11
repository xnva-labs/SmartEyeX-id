package com.xnvalabs.smarteyex.data.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameGeometryTest {
    @Test
    fun landscapeSensorRotatedToPortraitSwapsSidesAndShrinks() {
        // Sensor 640x480 diputar 90 derajat menjadi 480x640, lalu diperkecil ke sisi terpanjang 448.
        val (w, h) = FrameGeometry.scaledSize(640, 480, 90)
        assertEquals(336, w)
        assertEquals(448, h)
    }

    @Test
    fun noRotationKeepsOrientation() {
        val (w, h) = FrameGeometry.scaledSize(640, 480, 0)
        assertEquals(448, w)
        assertEquals(336, h)
        assertEquals(448 to 336, FrameGeometry.scaledSize(640, 480, 180))
        assertEquals(336 to 448, FrameGeometry.scaledSize(640, 480, 270))
    }

    @Test
    fun smallImagesAreNeverEnlarged() {
        assertEquals(320 to 240, FrameGeometry.scaledSize(320, 240, 0))
        assertEquals(240 to 320, FrameGeometry.scaledSize(320, 240, 90))
        assertEquals(448 to 300, FrameGeometry.scaledSize(448, 300, 0))
    }

    @Test
    fun oddRotationValuesAreNormalised() {
        assertEquals(FrameGeometry.scaledSize(640, 480, 90), FrameGeometry.scaledSize(640, 480, 450))
        assertEquals(FrameGeometry.scaledSize(640, 480, 270), FrameGeometry.scaledSize(640, 480, -90))
    }

    @Test
    fun extremeAspectRatioKeepsAtLeastOnePixel() {
        val (w, h) = FrameGeometry.scaledSize(4000, 2, 0)
        assertEquals(448, w)
        assertTrue(h >= 1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyImage() {
        FrameGeometry.scaledSize(0, 480, 0)
    }

    @Test
    fun jpegIsSmallEnoughToSendThreePerSlice() {
        // Batas server: 2.5 juta karakter base64 per gambar. Gambar 448 px q60 jauh di bawahnya, tapi anggaran harus tetap masuk akal.
        assertTrue(FrameGeometry.MAX_SIDE <= 640)
        assertTrue(FrameGeometry.JPEG_QUALITY in 40..80)
    }
}
