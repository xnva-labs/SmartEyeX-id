package com.xnvalabs.smarteyex.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

private val JAKARTA: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")

private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int, tz: TimeZone = JAKARTA): Long =
    GregorianCalendar(tz).also { it.clear(); it.set(y, mo - 1, d, h, mi, 0) }.timeInMillis

/** Jumat 4 Desember 2026, 14.35 WIB. */
private val T0 = at(2026, 12, 4, 14, 35)

private class FakeHost : CommandHost {
    var now = T0
    var tz: TimeZone = JAKARTA
    val calls = ArrayList<String>()
    var start = MusicStart(MusicRoute.SESSION, "Spotify")
    var control = MusicControlResult.SENT
    var vol = VolumeResult(10, 15, true)
    var autoReplyOn = false
    var refusal: String? = null
    var live: LiveOpenResult = LiveOpenResult.Opened
    var liveWasActive = true
    var boom: RuntimeException? = null

    private fun check() {
        boom?.let { throw it }
    }

    override fun nowMs() = now
    override fun timeZone() = tz
    override fun musicPlay(query: String): MusicStart { check(); calls += "play:$query"; return start }
    override fun musicControl(control: MusicControl): MusicControlResult { check(); calls += "control:$control"; return this.control }
    override fun volume(up: Boolean): VolumeResult { check(); calls += "volume:${if (up) "up" else "down"}"; return vol }
    override fun autoReplyActive() = autoReplyOn
    override fun enableAutoReply(durationMs: Long): String? { check(); calls += "on:$durationMs"; return refusal }
    override fun disableAutoReply() { check(); calls += "off" }
    override fun openLive(): LiveOpenResult { check(); calls += "live:open"; return live }
    override fun closeLive(): Boolean { check(); calls += "live:close"; return liveWasActive }
}

class VoiceCommandExecutorTest {
    private fun run(c: VoiceCommand, host: FakeHost = FakeHost()) = VoiceCommandExecutor.execute(c, host)

    @Test
    fun playTextsFollowTheRoute() {
        val cases = listOf(
            MusicStart(MusicRoute.SESSION, "Spotify") to "Mencari pasto bila nanti di Spotify.",
            MusicStart(MusicRoute.SESSION, null) to "Mencari pasto bila nanti di aplikasi musik.",
            MusicStart(MusicRoute.SESSION, "  ") to "Mencari pasto bila nanti di aplikasi musik.",
            MusicStart(MusicRoute.INTENT_NOW, "YouTube Music") to "Membuka YouTube Music untuk pasto bila nanti.",
            MusicStart(MusicRoute.INTENT_TAP, null) to "Ketuk notifikasi SmartEyeX untuk memutar pasto bila nanti.",
            MusicStart(MusicRoute.WEB_NOW) to "Membuka hasil pencarian pasto bila nanti.",
            MusicStart(MusicRoute.WEB_TAP) to "Ketuk notifikasi SmartEyeX untuk mencari pasto bila nanti.",
        )
        for ((start, expected) in cases) {
            val host = FakeHost().also { it.start = start }
            assertEquals(expected, run(VoiceCommand.MusicPlay("pasto bila nanti"), host))
            assertEquals(listOf("play:pasto bila nanti"), host.calls)
        }
        assertTrue(run(VoiceCommand.MusicPlay("tulus"), FakeHost().also { it.start = MusicStart(MusicRoute.NONE) }).startsWith("Tidak ada aplikasi musik atau browser"))
    }

    @Test
    fun theQueryIsCleanedBeforeItLeavesTheApp() {
        val host = FakeHost()
        run(VoiceCommand.MusicPlay("tulus <b>x</b> \n http://evil.example/?a=1"), host)
        assertEquals(listOf("play:tulus b x b http evil.example a 1"), host.calls)
    }

    @Test
    fun anUnreadableTitleNeverReachesTheMusicApp() {
        val host = FakeHost()
        assertEquals("Judul lagunya belum jelas. Coba sebut lagi.", run(VoiceCommand.MusicPlay("!!"), host))
        assertEquals("Judul lagunya belum jelas. Coba sebut lagi.", run(VoiceCommand.MusicPlay("a"), host))
        assertTrue(host.calls.isEmpty())
    }

    @Test
    fun musicControlsTellTheTruthAboutWhatHappened() {
        val sent = mapOf(
            VoiceCommand.MusicResume to "Melanjutkan musik.",
            VoiceCommand.MusicPause to "Musik dijeda.",
            VoiceCommand.MusicNext to "Lagu berikutnya.",
            VoiceCommand.MusicPrevious to "Lagu sebelumnya.",
        )
        for ((cmd, text) in sent) assertEquals(text, run(cmd))
        for (cmd in sent.keys) {
            assertEquals(VoiceCommandExecutor.NO_MUSIC, run(cmd, FakeHost().also { it.control = MusicControlResult.NONE }))
            assertEquals("Mencoba melanjutkan musik terakhir.", run(cmd, FakeHost().also { it.control = MusicControlResult.MEDIA_KEY }))
        }
        val host = FakeHost()
        run(VoiceCommand.MusicPause, host)
        run(VoiceCommand.MusicNext, host)
        run(VoiceCommand.MusicPrevious, host)
        run(VoiceCommand.MusicResume, host)
        assertEquals(listOf("control:PAUSE", "control:NEXT", "control:PREVIOUS", "control:RESUME"), host.calls)
    }

    @Test
    fun volumeTexts() {
        assertEquals("Volume 10 dari 15.", run(VoiceCommand.VolumeUp))
        assertEquals("Volume 10 dari 15.", run(VoiceCommand.VolumeDown))
        assertEquals("Volume sudah paling keras.", run(VoiceCommand.VolumeUp, FakeHost().also { it.vol = VolumeResult(15, 15, false) }))
        assertEquals("Volume sudah paling pelan.", run(VoiceCommand.VolumeDown, FakeHost().also { it.vol = VolumeResult(0, 15, false) }))
        assertEquals("Volume 8 dari 15.", run(VoiceCommand.VolumeUp, FakeHost().also { it.vol = VolumeResult(8, 15, false) }))
        assertEquals("Volume tidak bisa diatur sekarang.", run(VoiceCommand.VolumeUp, FakeHost().also { it.vol = VolumeResult(0, 0, false) }))
        val host = FakeHost()
        run(VoiceCommand.VolumeUp, host)
        run(VoiceCommand.VolumeDown, host)
        assertEquals(listOf("volume:up", "volume:down"), host.calls)
    }

    @Test
    fun volumeSteps() {
        assertEquals(2, VolumeMath.step(15))
        assertEquals(3, VolumeMath.step(25))
        assertEquals(1, VolumeMath.step(7))
        assertEquals(1, VolumeMath.step(3))
        assertEquals(1, VolumeMath.step(0))
        assertEquals(10, VolumeMath.target(8, 15, true))
        assertEquals(15, VolumeMath.target(14, 15, true))
        assertEquals(6, VolumeMath.target(8, 15, false))
        assertEquals(0, VolumeMath.target(1, 15, false))
        assertEquals(0, VolumeMath.target(0, 15, false))
        assertEquals(0, VolumeMath.target(0, 0, true))
    }

    @Test
    fun autoReplyOnAnnouncesTheEndTime() {
        val host = FakeHost()
        assertEquals("Balas otomatis aktif sampai jam 4 lewat 35 menit sore.", run(VoiceCommand.AutoReplyOn(2 * 60 * 60_000L), host))
        assertEquals(listOf("on:7200000"), host.calls)
    }

    @Test
    fun autoReplyCrossingMidnightSaysTomorrow() {
        val host = FakeHost().also { it.now = at(2026, 12, 4, 22, 0) }
        assertEquals("Balas otomatis aktif sampai jam 2 dini hari tepat besok.", run(VoiceCommand.AutoReplyOn(4 * 60 * 60_000L), host))
        val sameDay = FakeHost().also { it.now = at(2026, 12, 4, 6, 0) }
        assertEquals("Balas otomatis aktif sampai jam 8 pagi tepat.", run(VoiceCommand.AutoReplyOn(2 * 60 * 60_000L), sameDay))
    }

    @Test
    fun autoReplyRefusalIsSpokenAsIs() {
        val host = FakeHost().also { it.refusal = "Baca dan setujui penjelasan balas otomatis dulu." }
        assertEquals("Baca dan setujui penjelasan balas otomatis dulu.", run(VoiceCommand.AutoReplyOn(VoiceCommandRouter.DEFAULT_AUTOREPLY_MS), host))
        assertFalse(run(VoiceCommand.AutoReplyOn(1), host).contains("aktif sampai"))
    }

    @Test
    fun autoReplyOffOnlyActsWhenItIsOn() {
        val on = FakeHost().also { it.autoReplyOn = true }
        assertEquals("Balas otomatis dimatikan.", run(VoiceCommand.AutoReplyOff, on))
        assertEquals(listOf("off"), on.calls)
        val off = FakeHost()
        assertEquals("Balas otomatis memang sedang mati.", run(VoiceCommand.AutoReplyOff, off))
        assertTrue(off.calls.isEmpty())
    }

    @Test
    fun liveCamera() {
        assertEquals("Membuka kamera live.", run(VoiceCommand.LiveOpen))
        assertEquals("Ketuk notifikasi SmartEyeX untuk membuka kamera live.", run(VoiceCommand.LiveOpen, FakeHost().also { it.live = LiveOpenResult.NeedsTap }))
        assertEquals("Camera OFF. Nyalakan di Privacy Control.", run(VoiceCommand.LiveOpen, FakeHost().also { it.live = LiveOpenResult.Refused("Camera OFF. Nyalakan di Privacy Control.") }))
        assertEquals("Kamera live dihentikan.", run(VoiceCommand.LiveClose))
        assertEquals("Kamera live memang sedang mati.", run(VoiceCommand.LiveClose, FakeHost().also { it.liveWasActive = false }))
    }

    @Test
    fun timeAndDateComeFromTheHostClock() {
        assertEquals("Sekarang jam 2 lewat 35 menit siang.", run(VoiceCommand.TimeNow))
        assertEquals("Hari ini Jumat, 4 Desember 2026.", run(VoiceCommand.DateToday))
        val utc = FakeHost().also { it.tz = TimeZone.getTimeZone("UTC"); it.now = at(2026, 12, 4, 17, 30, TimeZone.getTimeZone("UTC")) }
        assertEquals("Sekarang jam 5 lewat 30 menit sore.", run(VoiceCommand.TimeNow, utc))
        val wib = FakeHost().also { it.now = utc.now }
        assertEquals("Sekarang jam 12 lewat 30 menit malam.", run(VoiceCommand.TimeNow, wib))
        assertEquals("Hari ini Sabtu, 5 Desember 2026.", run(VoiceCommand.DateToday, wib))
    }

    @Test
    fun aFailingHostBecomesASentenceNotACrash() {
        val every = listOf(
            VoiceCommand.MusicPlay("tulus"), VoiceCommand.MusicResume, VoiceCommand.MusicPause, VoiceCommand.MusicNext, VoiceCommand.MusicPrevious,
            VoiceCommand.VolumeUp, VoiceCommand.VolumeDown, VoiceCommand.AutoReplyOn(VoiceCommandRouter.DEFAULT_AUTOREPLY_MS),
            VoiceCommand.LiveOpen, VoiceCommand.LiveClose,
        )
        for (c in every) {
            val host = FakeHost().also { it.boom = SecurityException("ditolak") }
            assertEquals(c.toString(), VoiceCommandExecutor.FAILED, run(c, host))
        }
        val offBoom = FakeHost().also { it.autoReplyOn = true; it.boom = IllegalStateException("x") }
        assertEquals(VoiceCommandExecutor.FAILED, run(VoiceCommand.AutoReplyOff, offBoom))
    }

    @Test
    fun everyCommandProducesASpokenSentence() {
        val every = listOf(
            VoiceCommand.MusicPlay("tulus"), VoiceCommand.MusicResume, VoiceCommand.MusicPause, VoiceCommand.MusicNext, VoiceCommand.MusicPrevious,
            VoiceCommand.VolumeUp, VoiceCommand.VolumeDown, VoiceCommand.AutoReplyOn(VoiceCommandRouter.DEFAULT_AUTOREPLY_MS), VoiceCommand.AutoReplyOff,
            VoiceCommand.LiveOpen, VoiceCommand.LiveClose, VoiceCommand.TimeNow, VoiceCommand.DateToday,
        )
        for (c in every) {
            val text = run(c)
            assertTrue(c.toString(), text.isNotBlank() && text.length < 140 && text.endsWith("."))
        }
    }

    @Test
    fun clockHelperIsUsedConsistently() {
        // pengaman: jam di T0 memang 14.35 WIB, sehingga semua teks di atas bertumpu pada dasar yang benar
        val c = GregorianCalendar(JAKARTA).also { it.timeInMillis = T0 }
        assertEquals(14, c.get(Calendar.HOUR_OF_DAY))
        assertEquals(35, c.get(Calendar.MINUTE))
        assertEquals(Calendar.FRIDAY, c.get(Calendar.DAY_OF_WEEK))
    }
}
