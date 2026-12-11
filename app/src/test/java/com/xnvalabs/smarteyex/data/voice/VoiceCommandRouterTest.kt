package com.xnvalabs.smarteyex.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandRouterTest {
    private fun p(text: String, wake: String? = null) = VoiceCommandRouter.parse(text, wake)

    @Test
    fun playsASongByTitleOrArtist() {
        assertEquals(VoiceCommand.MusicPlay("pasto bila nanti"), p("Putar lagu Pasto Bila Nanti"))
        assertEquals(VoiceCommand.MusicPlay("hati hati di jalan"), p("puterin lagu yang berjudul hati hati di jalan dong"))
        assertEquals(VoiceCommand.MusicPlay("tulus monokrom"), p("Tolong mainkan musik Tulus Monokrom ya"))
        assertEquals(VoiceCommand.MusicPlay("tulus"), p("putar lagu dari tulus di spotify"))
        assertEquals(VoiceCommand.MusicPlay("despacito"), p("play song despacito"))
        assertEquals(VoiceCommand.MusicPlay("sheila on 7 dan"), p("setel lagu sheila on 7 dan lewat youtube music"))
    }

    @Test
    fun playWithoutAQueryMeansResume() {
        for (t in listOf("putar lagu", "putar musik", "putar lagu lagi", "lanjutkan musik", "terusin lagunya", "nyalakan musik dong", "resume music")) {
            assertEquals(t, VoiceCommand.MusicResume, p(t))
        }
    }

    @Test
    fun pauseNextAndPrevious() {
        for (t in listOf("jeda musik", "pause lagu", "stop musik dulu", "matikan musik", "berhenti memutar musik", "pause", "jeda dulu")) {
            assertEquals(t, VoiceCommand.MusicPause, p(t))
        }
        for (t in listOf("lagu berikutnya", "next", "ganti lagu", "skip lagu", "putar lagu berikutnya", "pindah ke lagu selanjutnya", "skip")) {
            assertEquals(t, VoiceCommand.MusicNext, p(t))
        }
        for (t in listOf("lagu sebelumnya", "putar lagu sebelumnya", "kembali ke lagu tadi", "previous", "putar lagu tadi")) {
            assertEquals(t, VoiceCommand.MusicPrevious, p(t))
        }
    }

    @Test
    fun volume() {
        for (t in listOf("naikkan volume", "besarin suara dong", "volume naik", "tolong kerasin suaranya")) assertEquals(t, VoiceCommand.VolumeUp, p(t))
        for (t in listOf("turunkan volume", "kecilin suara", "volume turun", "pelanin suaranya ya")) assertEquals(t, VoiceCommand.VolumeDown, p(t))
    }

    @Test
    fun autoReplyOnWithAndWithoutADuration() {
        assertEquals(VoiceCommand.AutoReplyOn(VoiceCommandRouter.DEFAULT_AUTOREPLY_MS), p("aktifkan balas otomatis"))
        assertEquals(VoiceCommand.AutoReplyOn(2 * 60 * 60_000L), p("nyalakan balas otomatis selama 2 jam"))
        assertEquals(VoiceCommand.AutoReplyOn(3 * 60 * 60_000L), p("tolong aktifkan mode balasan otomatis selama tiga jam"))
        assertEquals(VoiceCommand.AutoReplyOn(30 * 60_000L), p("aktifkan auto reply selama setengah jam"))
        assertEquals(VoiceCommand.AutoReplyOn(45 * 60_000L), p("aktifkan balas otomatis untuk 45 menit"))
        assertEquals(VoiceCommand.AutoReplyOn(60 * 60_000L), p("aktifkan balas otomatis selama sejam"))
    }

    @Test
    fun autoReplyDurationIsClampedAndUnreadableFallsBackToTheDefault() {
        assertEquals(VoiceCommand.AutoReplyOn(VoiceCommandRouter.MIN_AUTOREPLY_MS), p("aktifkan balas otomatis selama 5 menit"))
        assertEquals(VoiceCommand.AutoReplyOn(VoiceCommandRouter.MAX_AUTOREPLY_MS), p("aktifkan balas otomatis selama 48 jam"))
        assertEquals(VoiceCommand.AutoReplyOn(VoiceCommandRouter.DEFAULT_AUTOREPLY_MS), p("aktifkan balas otomatis selama beberapa saat"))
    }

    @Test
    fun autoReplyOff() {
        for (t in listOf("matikan balas otomatis", "nonaktifkan balasan otomatis", "tolong stop auto reply", "matiin mode balas otomatis dong")) {
            assertEquals(t, VoiceCommand.AutoReplyOff, p(t))
        }
    }

    @Test
    fun liveCamera() {
        for (t in listOf("buka kamera live", "nyalakan kamera realtime", "aktifkan kamera real time", "tolong buka kamera langsung")) assertEquals(t, VoiceCommand.LiveOpen, p(t))
        for (t in listOf("tutup kamera live", "matikan kamera realtime", "stop kamera live")) assertEquals(t, VoiceCommand.LiveClose, p(t))
    }

    @Test
    fun timeAndDate() {
        for (t in listOf("jam berapa", "Sekarang jam berapa?", "pukul berapa sekarang", "jam berapa sekarang dong")) assertEquals(t, VoiceCommand.TimeNow, p(t))
        for (t in listOf("hari apa", "hari ini hari apa", "tanggal berapa", "sekarang tanggal berapa")) assertEquals(t, VoiceCommand.DateToday, p(t))
    }

    @Test
    fun ordinaryConversationIsNeverACommand() {
        val chat = listOf(
            "putar balik aja", "aku suka lagu itu", "kamu lagi putar lagu apa", "jam berapa kita ketemu besok", "hari apa besok bisa ketemu",
            "matikan lampu", "tolong jelaskan cara kerja musik klasik", "kenapa lagu ini sedih banget", "aku mau cerita tentang musik",
            "balas otomatis itu apa", "gimana cara aktifkan balas otomatis", "kamera live itu bagus ya", "volume nya udah pas", "next week aku libur",
            "stop it", "putar kepala", "play store error", "lanjut besok aja", "putar lagu a", "putar lagu satu dua tiga empat lima enam tujuh delapan sembilan sepuluh",
            "", "   ",
        )
        for (t in chat) assertNull(t, p(t))
    }

    @Test
    fun anAlarmingSentenceThatMentionsMusicIsNotParsedAsAnythingElse() {
        // pemeriksaan krisis berjalan lebih dulu di PhoneVoiceAssistant, tapi pengurai pun tidak boleh menangkapnya
        assertNull(p("aku mau bunuh diri, putar lagu sedih"))
    }

    @Test
    fun wakeWordIsRequiredWhenSetAndIsStripped() {
        assertEquals(VoiceCommand.MusicPlay("tulus"), p("xnai putar lagu tulus", "xnai"))
        assertEquals(VoiceCommand.MusicPlay("tulus"), p("XNAI, putar lagu tulus", "xnai"))
        assertEquals(VoiceCommand.MusicPause, p("xnai jeda musik", "XNAI"))
        assertNull(p("putar lagu tulus", "xnai"))
        assertNull(p("xnaiku putar lagu tulus", "xnai"))
        assertNull(p("xnai", "xnai"))
        assertEquals(VoiceCommand.MusicPlay("tulus"), p("putar lagu tulus", ""))
        assertEquals(VoiceCommand.MusicPlay("tulus"), p("putar lagu tulus", null))
    }

    @Test
    fun cleanQueryRules() {
        assertEquals("tulus", VoiceCommandRouter.cleanQuery("dari tulus"))
        assertEquals("tulus", VoiceCommandRouter.cleanQuery("yang berjudul tulus lagi"))
        assertNull(VoiceCommandRouter.cleanQuery("lagi"))
        assertNull(VoiceCommandRouter.cleanQuery("a"))
        assertNull(VoiceCommandRouter.cleanQuery("satu dua tiga empat lima enam tujuh delapan sembilan"))
        assertEquals("a b", VoiceCommandRouter.cleanQuery("a b dong ya"))
    }

    @Test
    fun durationParsing() {
        assertEquals(2 * 60 * 60_000L, VoiceCommandRouter.duration("2 jam"))
        assertEquals(12 * 60 * 60_000L, VoiceCommandRouter.duration("dua belas jam"))
        assertEquals(15 * 60 * 60_000L / 60, VoiceCommandRouter.duration("lima belas menit"))
        assertEquals(VoiceCommandRouter.DEFAULT_AUTOREPLY_MS, VoiceCommandRouter.duration(""))
        assertEquals(VoiceCommandRouter.DEFAULT_AUTOREPLY_MS, VoiceCommandRouter.duration("xyz"))
    }

    @Test
    fun helpTextCoversEveryCommandFamily() {
        val text = VoiceCommandRouter.HELP.joinToString(" ") { it.first }.lowercase()
        for (k in listOf("putar lagu", "jeda musik", "lagu berikutnya", "volume", "balas otomatis", "kamera live", "jam berapa", "matikan mic")) assertTrue(k, k in text)
    }

    @Test
    fun theMicOffCommandIsStillOnlyHandledByVoiceCommands() {
        assertNull(p("matikan mic"))
        assertTrue(VoiceCommands.isMicOff("matikan mic"))
    }
}
