package com.xnvalabs.smarteyex.data.autoreply

import com.xnvalabs.smarteyex.data.xnai.CrisisGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReplyTextsTest {
    @Test
    fun crisisTextsFollowTheProtocol() {
        for (t in listOf(AutoReplyTexts.CRISIS_HIGH, AutoReplyTexts.CRISIS_WATCH)) {
            assertTrue(t, t.contains("AI"))
            assertTrue(t, t.contains("119"))
            assertTrue(t, t.contains("ekstensi 8"))
            assertTrue(t, t.contains("pemilik ponsel ini"))
            assertTrue(t, t.startsWith("Ini balasan otomatis"))
            assertFalse(t, t.lowercase().contains("wajar"))
            assertFalse(t, t.lowercase().contains("masuk akal"))
            assertTrue(t.length in 300..800)
            assertFalse(t.contains("$"))
            assertFalse(t.contains("\n"))
        }
        assertNotEquals(AutoReplyTexts.CRISIS_HIGH, AutoReplyTexts.CRISIS_WATCH)
        assertTrue(AutoReplyTexts.CRISIS_HIGH.contains("jauhkan dulu apa pun yang bisa melukaimu"))
    }

    @Test
    fun levelPicksTheText() {
        assertEquals(AutoReplyTexts.CRISIS_HIGH, AutoReplyTexts.crisisForContact(CrisisGuard.LEVEL_HIGH))
        assertEquals(AutoReplyTexts.CRISIS_WATCH, AutoReplyTexts.crisisForContact(CrisisGuard.LEVEL_WATCH))
        assertEquals(AutoReplyTexts.CRISIS_WATCH, AutoReplyTexts.crisisForContact("apa saja"))
    }

    @Test
    fun composePutsTheDisclosureFirst() {
        val s = AutoReplySettings(ownerName = "Budi")
        assertEquals("[Balasan otomatis dari asisten AI Budi]\nSedang rapat.", AutoReplyTexts.compose(s, "  Sedang rapat.  "))
    }

    @Test
    fun fallbackNamesTheOwnerOrAGenericPhrase() {
        assertEquals("Saat ini Budi tidak bisa membalas langsung. Pesanmu sudah diterima dan akan dibaca nanti.", AutoReplyTexts.fallback("Budi"))
        assertTrue(AutoReplyTexts.fallback("").contains("pemilik ponsel ini"))
        assertTrue(AutoReplyTexts.fallback("  Bu\ndi  ").contains("Bu di"))
    }

    @Test
    fun ourOwnCrisisTextsAreRecognisedAsAutomatedSoTwoPhonesNeverLoop() {
        assertTrue(AutoReplyDetector.looksAutomated(AutoReplyTexts.CRISIS_HIGH))
        assertTrue(AutoReplyDetector.looksAutomated(AutoReplyTexts.CRISIS_WATCH))
        assertTrue(AutoReplyDetector.looksAutomated(AutoReplyTexts.compose(AutoReplySettings(ownerName = "Budi"), "halo")))
    }
}
