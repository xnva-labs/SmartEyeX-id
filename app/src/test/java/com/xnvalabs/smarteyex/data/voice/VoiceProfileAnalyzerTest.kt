package com.xnvalabs.smarteyex.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class VoiceProfileAnalyzerTest {
    /** Suara sintetis: empat harmonik dari [f0] dengan "suku kata" [sps] kali per detik. */
    private fun synth(f0: Double, sps: Double, seconds: Double, amp: Double = 8000.0): ShortArray {
        val rate = VoiceProfileAnalyzer.SAMPLE_RATE
        return ShortArray((seconds * rate).toInt()) { n ->
            val t = n.toDouble() / rate
            val env = abs(sin(PI * sps * t))
            var v = 0.0
            for (k in 1..4) v += sin(2 * PI * f0 * k * t) / k
            (amp * env * v / 2).toInt().toShort()
        }
    }

    @Test fun lowVoiceIsEstimatedNearItsPitch() {
        val m = requireNotNull(VoiceProfileAnalyzer.analyze(synth(110.0, 5.0, 2.5)))
        assertEquals(110.0, m.f0Hz.toDouble(), 4.0)
    }

    @Test fun highVoiceIsEstimatedNearItsPitch() {
        val m = requireNotNull(VoiceProfileAnalyzer.analyze(synth(200.0, 5.0, 2.5)))
        assertEquals(200.0, m.f0Hz.toDouble(), 4.0)
        val m2 = requireNotNull(VoiceProfileAnalyzer.analyze(synth(300.0, 5.0, 2.5)))
        assertEquals(300.0, m2.f0Hz.toDouble(), 6.0)
    }

    @Test fun speechRateIsRoughlyTheEnvelopeRate() {
        val m = requireNotNull(VoiceProfileAnalyzer.analyze(synth(150.0, 5.0, 2.5)))
        assertTrue(m.syllablesPerSec in 4.0f..6.0f)
    }

    @Test fun silenceAndTooShortInputAreRejected() {
        assertNull(VoiceProfileAnalyzer.analyze(ShortArray(20_000)))
        assertNull(VoiceProfileAnalyzer.analyze(ShortArray(100)))
        assertNull(VoiceProfileAnalyzer.analyze(synth(150.0, 5.0, 0.5)))
    }

    @Test fun quietNoiseIsRejected() {
        assertNull(VoiceProfileAnalyzer.analyze(synth(150.0, 5.0, 2.5, amp = 200.0)))
    }

    @Test fun styleStaysWithinSafeBounds() {
        val low = VoiceProfileAnalyzer.toStyle(VoiceProfileAnalyzer.Metrics(60f, 2f, 3f))
        val high = VoiceProfileAnalyzer.toStyle(VoiceProfileAnalyzer.Metrics(500f, 12f, 3f))
        assertEquals(0.7f, low.pitch, 0.001f)
        assertEquals(0.85f, low.rate, 0.001f)
        assertEquals(1.4f, high.pitch, 0.001f)
        assertEquals(1.15f, high.rate, 0.001f)
    }

    @Test fun combineTakesMedians() {
        val c = requireNotNull(VoiceProfileAnalyzer.combine(listOf(
            VoiceProfileAnalyzer.Metrics(100f, 4f, 1f),
            VoiceProfileAnalyzer.Metrics(120f, 5f, 1f),
            VoiceProfileAnalyzer.Metrics(300f, 9f, 1f),
        )))
        assertEquals(120f, c.f0Hz, 0.001f)
        assertEquals(5f, c.syllablesPerSec, 0.001f)
        assertEquals(3f, c.voicedSeconds, 0.001f)
        assertNull(VoiceProfileAnalyzer.combine(emptyList()))
    }
}
