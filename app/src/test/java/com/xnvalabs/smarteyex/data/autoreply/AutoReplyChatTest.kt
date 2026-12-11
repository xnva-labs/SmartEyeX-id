package com.xnvalabs.smarteyex.data.autoreply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReplyChatTest {
    @Test
    fun mediaPlaceholdersAreRecognisedInEnglishAndIndonesian() {
        for (t in listOf(
            "Photo", "📷 Photo", "Foto", "📷 Foto", "Pesan suara", "🎤 Voice message", "Voice message (0:12)",
            "Video", "🎥 Video", "Sticker", "Stiker", "GIF", "Document", "Dokumen", "Audio", "Contact", "Kontak", "Location", "Lokasi",
            "Live location", "3 photos", "2 foto", "Foto (2)", "Polling", "Poll", "Berkas",
        )) assertTrue(t, MediaText.isPlaceholder(t))
    }

    @Test
    fun realTextIsNotMistakenForMedia() {
        for (t in listOf("foto kemarin bagus ya", "Halo", "Kirim foto dong", "lokasi kamu di mana?", "", "   ", "😀", "ok", "Photographer")) {
            assertFalse(t, MediaText.isPlaceholder(t))
        }
    }

    @Test
    fun chatLineOfTurnsPlaceholdersIntoMediaAndCleansText() {
        val m = ChatLine.of("Rina", "📷 Photo", 10, false)
        assertTrue(m.hasMedia)
        assertEquals("", m.text)
        val t = ChatLine.of("Rina", "  Halo\n\n​  apa kabar  ", 10, false)
        assertFalse(t.hasMedia)
        assertEquals("Halo apa kabar", t.text)
        assertEquals(2000, ChatLine.of("Rina", "x".repeat(5000), 1, false).text.length)
    }

    @Test
    fun markAtUsesTheLastMeaningfulLine() {
        val chat = Fx.chat(Fx.incoming("a", 100), Fx.incoming("b", 200), ChatLine("Rina", "", 300, false, hasMedia = false), posted = 999)
        assertEquals(200L, chat.markAtMs())
        val media = Fx.chat(Fx.incoming("a", 100), ChatLine.of("Rina", "Foto", 300, false), posted = 999)
        assertEquals(300L, media.markAtMs())
    }

    @Test
    fun markAtFallsBackToPostedTimeWhenLinesCarryNoTime() {
        assertEquals(999L, Fx.chat(Fx.incoming("a", 0), posted = 999).markAtMs())
        assertEquals(999L, Fx.chat(posted = 999).markAtMs())
    }

    @Test
    fun sensitiveTextCoversCodesPasswordsAndMoney() {
        for (t in listOf(
            "tolong kirim kode OTP kamu", "kode verifikasinya berapa", "kasih tau password dong", "kata sandinya apa", "PIN ATM kamu",
            "transfer dong 500rb", "minta nomor rekening", "pinjam uang dulu ya", "kirim uang sekarang", "bayarin ya", "saldo gopay kamu berapa",
            "top up ovo", "send me money", "your verification code", "tagihannya belum dibayar", "otpnya",
        )) assertTrue(t, SensitiveText.matches(t))
    }

    @Test
    fun ordinaryMessagesAreNotSensitive() {
        for (t in listOf("Lagi di mana?", "Besok jadi rapat jam 9?", "makasih ya", "pinjam buku kemarin udah dibalikin?", "aku pindah kantor", "pintu kamu kebuka")) {
            assertFalse(t, SensitiveText.matches(t))
        }
    }

    @Test
    fun otherAssistantsAndBotsAreDetected() {
        for (t in listOf(
            "[Balasan otomatis dari asisten AI Dina] Dina sedang rapat.", "(Auto-reply) Saya sedang cuti", "Ini pesan otomatis, mohon tunggu",
            "Terima kasih, ini balasan otomatis.", "This is an automated message", "Automated response: we will reply soon", "auto reply: sedang di luar",
            AutoReplyTexts.CRISIS_HIGH, AutoReplyTexts.CRISIS_WATCH, "[Bot] halo",
        )) assertTrue(t, AutoReplyDetector.looksAutomated(t))
    }

    @Test
    fun humanMessagesAreNotTakenForBots() {
        for (t in listOf("Lagi di mana?", "[foto] ini yang kemarin", "(besok) jadi gak?", "aku otw ya", "baca dulu deh, bukan otomatis kok? hehe jadinya gimana", "Sudah makan?")) {
            // catatan: kalimat dengan kata "otomatis" di tengah tanpa frasa "pesan/balasan otomatis" lolos
            assertFalse(t, AutoReplyDetector.looksAutomated(t))
        }
    }
}
