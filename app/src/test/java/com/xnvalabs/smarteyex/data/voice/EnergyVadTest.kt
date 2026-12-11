package com.xnvalabs.smarteyex.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class EnergyVadTest {
    private val rate = 16_000
    private val rnd = Random(7)

    private fun noise(samples: Int, amp: Int = 30) = ShortArray(samples) { (rnd.nextInt(-amp, amp + 1)).toShort() }

    private fun speech(samples: Int, amp: Double = 5000.0, f: Double = 180.0) = ShortArray(samples) { i ->
        (amp * sin(2 * PI * f * i / rate) * (0.6 + 0.4 * sin(2 * PI * 4 * i / rate))).toInt().toShort()
    }

    private fun run(vararg parts: ShortArray): List<ShortArray> {
        val all = ShortArray(parts.sumOf { it.size })
        var o = 0
        for (p in parts) {
            System.arraycopy(p, 0, all, o, p.size)
            o += p.size
        }
        val vad = EnergyVad()
        val out = ArrayList<ShortArray>()
        var i = 0
        while (i + EnergyVad.FRAME_SAMPLES <= all.size) {
            vad.push(all.copyOfRange(i, i + EnergyVad.FRAME_SAMPLES))?.let { out.add(it) }
            i += EnergyVad.FRAME_SAMPLES
        }
        return out
    }

    @Test fun oneBurstOfSpeechGivesOneSegmentWithoutLongSilence() {
        val segs = run(noise(rate), speech((1.5 * rate).toInt()), noise(rate))
        assertEquals(1, segs.size)
        val seconds = segs[0].size.toDouble() / rate
        assertTrue("panjang $seconds s", seconds in 1.5..2.6)
    }

    @Test fun twoBurstsFarApartGiveTwoSegments() {
        val segs = run(noise(rate), speech(rate), noise((1.5 * rate).toInt()), speech(rate), noise(rate))
        assertEquals(2, segs.size)
    }

    @Test fun shortPauseDoesNotSplitASentence() {
        val segs = run(noise(rate), speech(rate), noise((0.3 * rate).toInt()), speech(rate), noise(rate))
        assertEquals(1, segs.size)
    }

    @Test fun clickAndKnockAreIgnored() {
        assertTrue(run(noise(rate), speech(640), noise(2 * rate)).isEmpty())
    }

    @Test fun quietBackgroundTalkAndNoiseAreIgnored() {
        assertTrue(run(noise(rate), speech(rate, amp = 250.0), noise(rate)).isEmpty())
        assertTrue(run(noise(5 * rate, amp = 200)).isEmpty())
    }

    @Test fun veryLongSpeechIsCutAtTheMaximumLength() {
        val segs = run(noise(rate), speech(25 * rate), noise(rate))
        assertTrue(segs.size >= 2)
        assertTrue(segs[0].size <= 20 * rate + EnergyVad.FRAME_SAMPLES)
    }

    @Test fun resetDropsAPartialSegment() {
        val vad = EnergyVad()
        val s = speech(EnergyVad.FRAME_SAMPLES * 10)
        for (i in 0 until 10) vad.push(s.copyOfRange(i * EnergyVad.FRAME_SAMPLES, (i + 1) * EnergyVad.FRAME_SAMPLES))
        vad.reset()
        var got: ShortArray? = null
        val silence = noise(EnergyVad.FRAME_SAMPLES)
        for (i in 0 until 60) vad.push(silence)?.let { got = it }
        assertEquals(null, got)
    }

    @Test(expected = IllegalArgumentException::class) fun wrongFrameSizeIsRejected() {
        EnergyVad().push(ShortArray(100))
    }
}
