package com.xnvalabs.smarteyex.data.live

import com.xnvalabs.smarteyex.data.live.LiveEngine.Action
import com.xnvalabs.smarteyex.data.live.LiveEngine.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveEngineTest {
    private fun pattern(seed: Int) = ByteArray(256) { i -> (((i * 7 + seed * 31) % 200) + 30).toByte() }
    private fun jpeg(tag: Int) = byteArrayOf(tag.toByte(), 9, 9)
    private fun tags(frames: List<ByteArray>) = frames.map { it[0].toInt() }
    private val dark = ByteArray(256)

    private fun started(cfg: LiveConfig = LiveConfig.HEMAT): LiveEngine = LiveEngine(cfg).also { it.start(0) }
    private fun LiveEngine.sample(at: Long, seed: Int, tag: Int = seed) = onSample(at, pattern(seed), jpeg(tag))
    private fun none(a: Action) = assertSame(Action.None, a)

    /** Mesin HEMAT yang sudah mengirim irisan pertama (id dikembalikan) pada t=1500 dan menerima balasannya pada t=2000. */
    private fun withFirstSliceDone(text: String = "Meja kerja dengan laptop."): LiveEngine {
        val e = started()
        e.sample(1000, 1)
        val a = e.tick(1500) as Action.SendSlice
        assertTrue(e.onSliceDone(a.requestId, 2000, text, 0))
        return e
    }

    // ------------------------------------------------------------------ irisan pertama

    @Test
    fun firstSliceWaitsForWarmupThenSendsTheNewestFrame() {
        val e = started()
        assertEquals(Status.WARMING, e.status)
        none(e.tick(0))
        e.sample(1000, 1)
        assertEquals(Status.WATCHING, e.status)
        none(e.tick(1000))
        val a = e.tick(1500) as Action.SendSlice
        assertEquals(listOf(1), tags(a.frames))
        assertEquals("", a.memory)
        assertEquals(Status.ANALYZING, e.status)
        none(e.tick(1600))
    }

    @Test
    fun noFrameMeansNoSlice() {
        val e = started()
        none(e.tick(5000))
        none(e.tick(60_000))
    }

    @Test
    fun failedSamplesAreIgnored() {
        val e = started()
        e.onSample(1000, null, jpeg(1))
        e.onSample(1000, pattern(1), null)
        assertEquals(Status.WARMING, e.status)
        none(e.tick(5000))
    }

    @Test
    fun samplesBeforeStartAreIgnored() {
        val e = LiveEngine(LiveConfig.HEMAT)
        e.sample(1000, 1)
        none(e.tick(5000))
        assertFalse(e.isRunning)
        assertEquals(Status.OFF, e.status)
    }

    // ------------------------------------------------------------------ irisan berikutnya

    @Test
    fun sliceReplyBecomesCaptionAndMemoryAndSpacesTheNextSlice() {
        val e = withFirstSliceDone()
        val s = e.snapshot()
        assertEquals("Meja kerja dengan laptop.", s.caption)
        assertEquals(2000, s.captionAtMs)
        assertEquals(1, s.slices)
        assertEquals(30, s.maxSlices)
        assertEquals(Status.WATCHING, s.status)

        e.sample(3000, 2)
        none(e.tick(3000))
        none(e.tick(21_499))
        e.sample(21_000, 3)
        val b = e.tick(21_500) as Action.SendSlice
        assertTrue(b.memory.contains("Meja kerja dengan laptop."))
        assertTrue(b.memory.contains("dtk lalu"))
        assertEquals(listOf(3), tags(b.frames))
    }

    @Test
    fun staticSceneSendsNothingUntilTheHeartbeat() {
        val e = withFirstSliceDone()
        var t = 3000L
        while (t < 121_000L) {
            e.sample(t, 1)
            none(e.tick(t))
            t += 1000
        }
        e.sample(121_000, 1)
        assertTrue(e.tick(121_500) is Action.SendSlice)
    }

    @Test
    fun smallExposureDriftIsNotASceneChange() {
        val e = withFirstSliceDone()
        val a = pattern(1)
        val brighter = ByteArray(256) { i -> ((a[i].toInt() and 0xFF) + 8).toByte() }
        e.onSample(30_000, brighter, jpeg(2))
        none(e.tick(30_000))
    }

    @Test
    fun heartbeatDoesNotSendAnEmptySliceWhenTheCameraStalled() {
        val e = withFirstSliceDone()
        none(e.tick(200_000))
    }

    @Test
    fun noChangeReplyKeepsTheCaptionAndRefreshesItsAge() {
        val e = withFirstSliceDone()
        e.sample(21_000, 4)
        val b = e.tick(21_500) as Action.SendSlice
        assertTrue(e.onSliceDone(b.requestId, 22_000, "Tidak ada perubahan berarti.", 0))
        val s = e.snapshot()
        assertEquals("Meja kerja dengan laptop.", s.caption)
        assertEquals(22_000, s.captionAtMs)
        e.sample(41_000, 6)
        val c = e.tick(41_500) as Action.SendSlice
        assertEquals(1, c.memory.lines().size)
        assertTrue(c.memory.contains("(19 dtk lalu)"))
    }

    @Test
    fun blankReplyChangesNothing() {
        val e = withFirstSliceDone()
        e.sample(21_000, 4)
        val b = e.tick(21_500) as Action.SendSlice
        assertTrue(e.onSliceDone(b.requestId, 22_000, "   ", 0))
        assertEquals("Meja kerja dengan laptop.", e.snapshot().caption)
        assertEquals(2, e.snapshot().slices)
    }

    // ------------------------------------------------------------------ gelap

    @Test
    fun darkFramesAreNotBufferedAndFlagTheStatus() {
        val e = started()
        e.onSample(1000, dark, jpeg(0))
        assertEquals(Status.WARMING, e.status)
        e.onSample(2000, dark, jpeg(0))
        assertEquals(Status.DARK, e.status)
        assertNotNull(e.snapshot().detail)
        none(e.tick(30_000))
        e.sample(31_000, 1)
        assertEquals(Status.WATCHING, e.status)
        assertNull(e.snapshot().detail)
        val a = e.tick(31_000) as Action.SendSlice
        assertEquals(listOf(1), tags(a.frames))
    }

    @Test
    fun oneDarkBlinkDoesNotFlagDark() {
        val e = started()
        e.sample(1000, 1)
        e.onSample(2000, dark, jpeg(0))
        e.sample(3000, 2)
        assertEquals(Status.WATCHING, e.status)
    }

    // ------------------------------------------------------------------ profil

    @Test
    fun seimbangSendsOldestAndNewestUnsentFramesAndNeverResendsOldOnes() {
        val e = started(LiveConfig.SEIMBANG)
        e.sample(1000, 1)
        e.sample(2000, 2)
        e.sample(3000, 3)
        val a = e.tick(3000) as Action.SendSlice
        assertEquals(listOf(1, 3), tags(a.frames))
        assertTrue(e.onSliceDone(a.requestId, 3500, "A", 0))
        for (t in 4000L..13_000L step 1000L) e.sample(t, (t / 1000).toInt())
        val b = e.tick(13_000) as Action.SendSlice
        assertEquals(listOf(11, 13), tags(b.frames))
    }

    @Test
    fun penuhSendsThreeFramesSpreadOverTheRing() {
        val e = started(LiveConfig.PENUH)
        e.sample(1000, 1)
        e.sample(2000, 2)
        e.sample(3000, 3)
        val a = e.tick(3000) as Action.SendSlice
        assertEquals(listOf(1, 2, 3), tags(a.frames))
    }

    @Test
    fun ringNeverHoldsMoreThanThreeFrames() {
        val e = started(LiveConfig.PENUH)
        for (i in 1..10) e.sample(i * 1000L, i)
        val a = e.tick(10_000) as Action.SendSlice
        assertEquals(listOf(8, 9, 10), tags(a.frames))
    }

    // ------------------------------------------------------------------ pertanyaan

    @Test
    fun askUsesRingFramesEvenIfAlreadySentAndCancelsTheRunningSlice() {
        val e = started()
        e.sample(1000, 1)
        e.sample(2000, 2)
        e.sample(3000, 3)
        val slice = e.tick(3000) as Action.SendSlice
        assertEquals(listOf(3), tags(slice.frames))
        val ask = e.ask(3500, "ini apa?") as Action.SendAsk
        assertEquals(listOf(1, 3), tags(ask.frames))
        assertEquals(slice.requestId, ask.cancelRequestId)
        assertEquals("ini apa?", ask.question)
        assertEquals(Status.ASKING, e.status)
        assertFalse(e.onSliceDone(slice.requestId, 4000, "usang", 0))
        assertNull(e.snapshot().caption)
        assertTrue(e.onAskDone(ask.requestId, 4500, "ini apa?", "Sebuah cangkir putih.", false, 0))
        assertEquals(Status.WATCHING, e.status)
        assertNull(e.snapshot().caption)
        // irisan yang dibatalkan tidak "menghabiskan" perubahan adegan: dikirim ulang begitu jadwalnya tiba
        e.sample(23_000, 9)
        val next = e.tick(23_000) as Action.SendSlice
        assertTrue(next.memory.contains("Ditanya \"ini apa?\", dijawab: Sebuah cangkir putih."))
    }

    @Test
    fun cancelledSliceIsRetriedWithTheSameSceneWhenItsTurnComes() {
        val e = started()
        e.sample(1000, 1)
        val slice = e.tick(1500) as Action.SendSlice
        e.onCancelled(slice.requestId)
        assertEquals(Status.WATCHING, e.status)
        // tidak ada frame baru, tetapi irisan belum pernah selesai: frame yang sama dikirim lagi
        val again = e.tick(21_500) as Action.SendSlice
        assertEquals(listOf(1), tags(again.frames))
    }

    @Test
    fun newQuestionSupersedesTheOlderOne() {
        val e = started()
        e.sample(1000, 1)
        val a1 = e.ask(1500, "ini apa?") as Action.SendAsk
        val a2 = e.ask(2000, "dan yang itu?") as Action.SendAsk
        assertEquals(a1.requestId, a2.cancelRequestId)
        assertFalse(e.onAskDone(a1.requestId, 2500, "ini apa?", "x", false, 0))
        assertTrue(e.onAskDone(a2.requestId, 2600, "dan yang itu?", "y", false, 0))
    }

    @Test
    fun crisisAnswersAndBlankAnswersDoNotEnterMemory() {
        val e = started()
        e.sample(1000, 1)
        val a = e.ask(1500, "ini apa?") as Action.SendAsk
        assertTrue(e.onAskDone(a.requestId, 2000, "ini apa?", "Teks krisis statis", true, 0))
        val b = e.ask(2500, "lagi?") as Action.SendAsk
        assertTrue(e.onAskDone(b.requestId, 3000, "lagi?", "  ", false, 0))
        e.sample(30_000, 7)
        val s = e.tick(30_000) as Action.SendSlice
        assertEquals("", s.memory)
    }

    @Test
    fun askIsRefusedWithAReadableReasonWhenItCannotRun() {
        fun reason(a: Action) = (a as Action.Unavailable).reason

        assertTrue(reason(LiveEngine(LiveConfig.HEMAT).ask(0, "x")).contains("belum menyala"))

        val empty = started()
        assertTrue(reason(empty.ask(1000, "ini apa?")).contains("belum menangkap"))

        val stale = started()
        stale.sample(1000, 1)
        assertTrue(reason(stale.ask(8000, "ini apa?")).contains("cukup baru"))

        val blank = started()
        blank.sample(1000, 1)
        assertTrue(reason(blank.ask(1500, "   ")).contains("kosong"))

        val dim = started()
        dim.onSample(1000, dark, jpeg(0))
        dim.onSample(2000, dark, jpeg(0))
        assertTrue(reason(dim.ask(2500, "ini apa?")).contains("gelap"))
    }

    @Test
    fun askWorksWhileBackingOffBecauseTheNetworkMayBeBackAlready() {
        val e = started()
        e.sample(1000, 1)
        val a = e.tick(1500) as Action.SendSlice
        e.onFailed(a.requestId, 2000, LiveFailure(LiveFailure.Kind.TRANSIENT, "Koneksi putus."))
        assertEquals(Status.BACKOFF, e.status)
        e.sample(2500, 2)
        assertTrue(e.ask(3000, "ini apa?") is Action.SendAsk)
    }

    // ------------------------------------------------------------------ batas sesi

    @Test
    fun sessionPausesAtTheLimitAndExtendResumes() {
        val e = started()
        e.sample(1000, 1)
        none(e.tick(600_000))
        assertEquals(Status.SESSION_LIMIT, e.status)
        assertTrue(e.snapshot().detail!!.contains("10 menit"))
        e.sample(600_500, 2)
        none(e.tick(601_000))
        assertTrue((e.ask(601_000, "ini apa?") as Action.Unavailable).reason.contains("dijeda"))

        e.extendSession(610_000)
        assertEquals(Status.WATCHING, e.status)
        assertEquals(0, e.snapshot().slices)
        e.sample(611_000, 3)
        assertTrue(e.tick(611_500) is Action.SendSlice)
    }

    @Test
    fun extendDoesNothingWhenNotPaused() {
        val e = withFirstSliceDone()
        e.extendSession(5000)
        assertEquals(1, e.snapshot().slices)
    }

    @Test
    fun sliceCountAlsoPausesTheSession() {
        val cfg = LiveConfig.HEMAT.copy(name = "UJI", sessionLimitMs = 60_000)
        assertEquals(3, cfg.maxSlices)
        val e = started(cfg)
        var t = 1000L
        for (k in 1..3) {
            e.sample(t, k)
            val a = e.tick(t + 500) as Action.SendSlice
            assertTrue(e.onSliceDone(a.requestId, t + 1000, "Catatan $k", 0))
            t += 20_000
        }
        none(e.tick(t))
        assertEquals(Status.SESSION_LIMIT, e.status)
    }

    // ------------------------------------------------------------------ kegagalan

    @Test
    fun transientFailuresBackOffExponentiallyThenGiveUp() {
        val e = started()
        e.sample(1000, 1)
        var a = e.tick(1500) as Action.SendSlice
        val waits = listOf(5_000L, 10_000L, 20_000L, 40_000L, 60_000L)
        var t = 2000L
        for (w in waits) {
            e.onFailed(a.requestId, t, LiveFailure(LiveFailure.Kind.TRANSIENT, "Koneksi putus."))
            assertEquals(Status.BACKOFF, e.status)
            assertTrue(e.snapshot().detail!!.contains("Koneksi putus."))
            assertTrue(e.snapshot().detail!!.contains("${w / 1000} dtk"))
            none(e.tick(t + w - 1))
            e.sample(t + w - 500, 1)
            a = e.tick(t + w) as Action.SendSlice
            t += w + 100
        }
        e.onFailed(a.requestId, t, LiveFailure(LiveFailure.Kind.TRANSIENT, "Koneksi putus."))
        assertEquals(Status.ERROR, e.status)
        assertTrue(e.snapshot().detail!!.contains("dihentikan"))
        none(e.tick(t + 100_000))
    }

    @Test
    fun aSuccessResetsTheFailureCounter() {
        val e = started()
        e.sample(1000, 1)
        val a = e.tick(1500) as Action.SendSlice
        e.onFailed(a.requestId, 2000, LiveFailure(LiveFailure.Kind.TRANSIENT, "x"))
        e.onFailed(999, 2001, LiveFailure(LiveFailure.Kind.TRANSIENT, "usang"))
        val b = e.tick(7000) as Action.SendSlice
        assertTrue(e.onSliceDone(b.requestId, 7500, "Pulih.", 0))
        e.sample(40_000, 5)
        val c = e.tick(40_000) as Action.SendSlice
        e.onFailed(c.requestId, 40_100, LiveFailure(LiveFailure.Kind.TRANSIENT, "x"))
        assertTrue(e.snapshot().detail!!.contains("5 dtk"))
    }

    @Test
    fun failedSliceIsRetriedWithoutWaitingAFullIntervalAndWithoutLosingTheScene() {
        val e = started()
        e.sample(1000, 1)
        val a = e.tick(1500) as Action.SendSlice
        e.onFailed(a.requestId, 2000, LiveFailure(LiveFailure.Kind.TRANSIENT, "Koneksi putus."))
        val retry = e.tick(7000) as Action.SendSlice
        assertEquals(listOf(1), tags(retry.frames))
    }

    @Test
    fun serverRetryAfterStretchesTheBackoff() {
        val e = started()
        e.sample(1000, 1)
        val a = e.tick(1500) as Action.SendSlice
        e.onFailed(a.requestId, 2000, LiveFailure(LiveFailure.Kind.TRANSIENT, "Sibuk.", retryAfterMs = 30_000))
        none(e.tick(31_999))
        e.sample(31_500, 2)
        assertTrue(e.tick(32_000) is Action.SendSlice)
    }

    @Test
    fun quotaFailureStopsForTheDayAndFatalFailureStops() {
        val q = started()
        q.sample(1000, 1)
        val a = q.tick(1500) as Action.SendSlice
        q.onFailed(a.requestId, 2000, LiveFailure(LiveFailure.Kind.QUOTA, "Batas harian Kamera Live tercapai."))
        assertEquals(Status.DAILY_LIMIT, q.status)
        none(q.tick(100_000))
        assertTrue((q.ask(100_000, "ini apa?") as Action.Unavailable).reason.contains("Batas harian"))

        val f = started()
        f.sample(1000, 1)
        val b = f.tick(1500) as Action.SendSlice
        f.onFailed(b.requestId, 2000, LiveFailure(LiveFailure.Kind.FATAL, "Server belum dikonfigurasi."))
        assertEquals(Status.ERROR, f.status)
        assertEquals("Server belum dikonfigurasi.", f.snapshot().detail)
        none(f.tick(100_000))
        assertTrue((f.ask(100_000, "x") as Action.Unavailable).reason.contains("Server belum dikonfigurasi."))
    }

    @Test
    fun staleResultsAreIgnored() {
        val e = started()
        e.sample(1000, 1)
        assertFalse(e.onSliceDone(42, 2000, "x", 0))
        assertFalse(e.onAskDone(42, 2000, "q", "x", false, 0))
        e.onFailed(42, 2000, LiveFailure(LiveFailure.Kind.FATAL, "x"))
        e.onCancelled(42)
        assertEquals(Status.WATCHING, e.status)
    }

    // ------------------------------------------------------------------ perangkat

    @Test
    fun overheatingStopsEverythingAndDropsTheFrames() {
        val e = started()
        e.sample(1000, 1)
        e.setConditions(LiveConditions(batteryPercent = 80, thermalSevere = true))
        none(e.tick(1500))
        assertEquals(Status.DEVICE_STOP, e.status)
        assertTrue(e.snapshot().detail!!.contains("panas"))
        e.sample(2000, 2)
        none(e.tick(30_000))
        assertTrue(e.ask(30_000, "x") is Action.Unavailable)
    }

    @Test
    fun veryLowBatteryStopsUnlessCharging() {
        val low = started()
        low.sample(1000, 1)
        low.setConditions(LiveConditions(batteryPercent = 9))
        none(low.tick(1500))
        assertEquals(Status.DEVICE_STOP, low.status)
        assertTrue(low.snapshot().detail!!.contains("9%"))

        val charging = started()
        charging.sample(1000, 1)
        charging.setConditions(LiveConditions(batteryPercent = 9, charging = true))
        assertTrue(charging.tick(1500) is Action.SendSlice)

        val unknown = started()
        unknown.sample(1000, 1)
        unknown.setConditions(LiveConditions(batteryPercent = -1))
        assertTrue(unknown.tick(1500) is Action.SendSlice)
    }

    @Test
    fun lowBatteryOrPowerSaveDoublesTheSliceInterval() {
        for (c in listOf(LiveConditions(batteryPercent = 15), LiveConditions(batteryPercent = 80, powerSave = true))) {
            val e = started()
            e.setConditions(c)
            e.sample(1000, 1)
            val a = e.tick(1500) as Action.SendSlice
            assertTrue(e.onSliceDone(a.requestId, 2000, "A", 0))
            e.sample(21_000, 2)
            none(e.tick(21_500))
            e.sample(41_000, 3)
            assertTrue(e.tick(41_500) is Action.SendSlice)
        }
    }

    @Test
    fun lowBatteryWhileChargingKeepsTheNormalInterval() {
        val e = started()
        e.setConditions(LiveConditions(batteryPercent = 15, charging = true))
        e.sample(1000, 1)
        val a = e.tick(1500) as Action.SendSlice
        assertTrue(e.onSliceDone(a.requestId, 2000, "A", 0))
        e.sample(21_000, 2)
        assertTrue(e.tick(21_500) is Action.SendSlice)
    }

    // ------------------------------------------------------------------ pacing server

    @Test
    fun serverSpacingHintRaisesTheIntervalAndIsCapped() {
        val e = started()
        e.sample(1000, 1)
        val a = e.tick(1500) as Action.SendSlice
        assertTrue(e.onSliceDone(a.requestId, 2000, "A", 30_000))
        e.sample(21_000, 2)
        none(e.tick(21_500))
        none(e.tick(31_499))
        e.sample(31_000, 3)
        val b = e.tick(31_500) as Action.SendSlice
        assertTrue(e.onSliceDone(b.requestId, 32_000, "B", 10_000_000))
        e.sample(60_000, 4)
        none(e.tick(31_500 + 59_999))
        e.sample(91_000, 5)
        assertTrue(e.tick(31_500 + 60_000) is Action.SendSlice)
    }

    @Test
    fun aQuestionAlsoCountsTowardsTheServerSpacing() {
        val e = withFirstSliceDone()
        e.sample(10_000, 2)
        val ask = e.ask(10_000, "ini apa?") as Action.SendAsk
        assertTrue(e.onAskDone(ask.requestId, 11_000, "ini apa?", "Sebuah cangkir.", false, 30_000))
        e.sample(21_000, 3)
        none(e.tick(21_500))
        e.sample(41_000, 4)
        assertTrue(e.tick(41_000) is Action.SendSlice)
    }

    // ------------------------------------------------------------------ berhenti

    @Test
    fun stopWipesEverything() {
        val e = withFirstSliceDone()
        e.sample(3000, 2)
        e.stop()
        assertFalse(e.isRunning)
        assertEquals(Status.OFF, e.status)
        val s = e.snapshot()
        assertNull(s.caption)
        assertEquals(0, s.slices)
        assertTrue((e.ask(4000, "ini apa?") as Action.Unavailable).reason.contains("belum menyala"))
        assertFalse(e.onSliceDone(1, 5000, "x", 0))
        e.sample(5000, 3)
        none(e.tick(30_000))
    }

    @Test
    fun restartAfterStopStartsClean() {
        val e = withFirstSliceDone()
        e.stop()
        e.start(100_000)
        assertEquals(Status.WARMING, e.status)
        assertNull(e.snapshot().caption)
        e.sample(101_000, 1)
        val a = e.tick(101_500) as Action.SendSlice
        assertEquals("", a.memory)
    }

    @Test
    fun backoffMathIsCappedAtOneMinute() {
        assertEquals(5_000L, LiveEngine.backoffMs(1))
        assertEquals(10_000L, LiveEngine.backoffMs(2))
        assertEquals(40_000L, LiveEngine.backoffMs(4))
        assertEquals(60_000L, LiveEngine.backoffMs(5))
        assertEquals(60_000L, LiveEngine.backoffMs(40))
    }
}
