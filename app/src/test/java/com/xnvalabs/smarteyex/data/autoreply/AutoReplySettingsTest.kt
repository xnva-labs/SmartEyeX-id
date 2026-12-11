package com.xnvalabs.smarteyex.data.autoreply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReplySettingsTest {
    private val now = Fx.NOW

    @Test
    fun defaultsDoNothing() {
        val s = AutoReplySettings()
        assertFalse(s.isActive(now))
        assertFalse(s.acknowledged)
        assertFalse(s.enabled)
        assertTrue(s.onlyWhenScreenOff)
        assertFalse(s.allowSavedContacts)
        assertTrue(s.contacts.isEmpty())
    }

    @Test
    fun activeNeedsBothAcknowledgementAndSwitch() {
        assertTrue(AutoReplySettings(acknowledged = true, enabled = true).isActive(now))
        assertFalse(AutoReplySettings(acknowledged = false, enabled = true).isActive(now))
        assertFalse(AutoReplySettings(acknowledged = true, enabled = false).isActive(now))
    }

    @Test
    fun expiryEndsTheModeAndZeroMeansNever() {
        val s = AutoReplySettings(acknowledged = true, enabled = true, expiresAtMs = now + 1_000)
        assertTrue(s.isActive(now))
        assertTrue(s.isActive(now + 999))
        assertFalse(s.isActive(now + 1_000))
        assertTrue(s.isExpired(now + 1_000))
        assertFalse(s.isExpired(now))
        val forever = s.copy(expiresAtMs = 0)
        assertTrue(forever.isActive(now + 100 * 24 * 3_600_000L))
        assertFalse(forever.isExpired(now + 100 * 24 * 3_600_000L))
        assertFalse(AutoReplySettings(enabled = false, expiresAtMs = 5).isExpired(now))
    }

    @Test
    fun defaultDisclosureNamesTheOwnerOrAGenericPhrase() {
        assertEquals("[Balasan otomatis dari asisten AI Budi]", AutoReplySettings(ownerName = "Budi").disclosureText())
        assertEquals("[Balasan otomatis dari asisten AI pemilik ponsel]", AutoReplySettings().disclosureText())
    }

    @Test
    fun customDisclosureIsKeptWhenItStillSaysItIsAutomatic() {
        val s = AutoReplySettings(ownerName = "Budi", disclosure = "[Auto-reply: asisten {nama}, sedang rapat]")
        assertEquals("[Auto-reply: asisten Budi, sedang rapat]", s.disclosureText())
    }

    @Test
    fun customDisclosureThatHidesTheAutomationFallsBackToTheDefault() {
        val hide = AutoReplySettings(ownerName = "Budi", disclosure = "Halo, ini Budi")
        assertEquals("[Balasan otomatis dari asisten AI Budi]", hide.disclosureText())
        val tooShort = AutoReplySettings(ownerName = "Budi", disclosure = "bot ku")
        assertEquals("[Balasan otomatis dari asisten AI Budi]", tooShort.disclosureText())
        val blank = AutoReplySettings(ownerName = "Budi", disclosure = "   ")
        assertEquals("[Balasan otomatis dari asisten AI Budi]", blank.disclosureText())
    }

    @Test
    fun disclosureIsCappedAndOneLine() {
        val long = AutoReplySettings(ownerName = "Budi", disclosure = "Balasan otomatis " + "x".repeat(300))
        assertTrue(long.disclosureText().length <= 120)
        val multi = AutoReplySettings(ownerName = "Budi", disclosure = "Balasan\n\notomatis dari asisten")
        assertFalse(multi.disclosureText().contains('\n'))
    }

    @Test
    fun onlyChosenContactsAreAllowedByDefault() {
        val s = AutoReplySettings(contacts = listOf("Rina"))
        assertTrue(s.allows("Rina"))
        assertTrue(s.allows("rina"))
        assertTrue(s.allows("Rina (3 pesan)"))
        assertTrue(s.allows("~Rina"))
        assertFalse(s.allows("Andi"))
        assertFalse(s.allows(""))
    }

    @Test
    fun senderNamesCanMatchWhenTheTitleIsNotTheName() {
        val s = AutoReplySettings(contacts = listOf("Rina"))
        assertTrue(s.allows("2 pesan baru dari 2 chat", listOf("Rina")))
        assertFalse(s.allows("2 pesan baru dari 2 chat", listOf("Andi")))
    }

    @Test
    fun savedContactsModeAllowsNamesButNeverPhoneNumbers() {
        val s = AutoReplySettings(allowSavedContacts = true)
        assertTrue(s.allows("Andi"))
        assertFalse(s.allows("+62 812-3456-7890"))
        assertFalse(s.allows("0812 3456 7890"))
        assertFalse(s.allows(""))
        // nomor yang dipilih satu per satu tetap boleh
        assertTrue(s.copy(contacts = listOf("+62 812-3456-7890")).allows("+62 812-3456-7890"))
    }

    @Test
    fun addingAndRemovingContactsIsCaseInsensitiveAndDeduplicated() {
        var s = AutoReplySettings()
        s = s.withContact("  Rina  ").withContact("rina").withContact("~RINA").withContact("Andi").withContact("   ")
        assertEquals(listOf("Rina", "Andi"), s.contacts)
        s = s.withoutContact("RINA")
        assertEquals(listOf("Andi"), s.contacts)
        assertEquals(s, s.withoutContact("tidak ada"))
    }

    @Test
    fun contactNamesDisplayAndKey() {
        assertEquals("Rina", ContactNames.display("Rina (3 messages)"))
        assertEquals("Rina", ContactNames.display("Rina (2 pesan baru)"))
        assertEquals("Rina", ContactNames.display("Rina (1 message)"))
        assertEquals("Rina Maharani", ContactNames.display("  Rina​   Maharani ‮"))
        assertEquals("rina", ContactNames.key("~Rina"))
        assertEquals("rina", ContactNames.key("RINA (4 pesan)"))
        assertEquals("", ContactNames.key("   "))
        assertEquals(80, ContactNames.display("a".repeat(200)).length)
    }

    @Test
    fun phoneNumberTitlesAreRecognised() {
        assertTrue(ContactNames.looksLikePhoneNumber("+62 812-3456-7890"))
        assertTrue(ContactNames.looksLikePhoneNumber("081234567890"))
        assertTrue(ContactNames.looksLikePhoneNumber("(021) 555-1234"))
        assertFalse(ContactNames.looksLikePhoneNumber("Rina"))
        assertFalse(ContactNames.looksLikePhoneNumber("Kantor 021"))
        assertFalse(ContactNames.looksLikePhoneNumber(""))
        assertFalse(ContactNames.looksLikePhoneNumber("Rina 081234567890"))
    }

    @Test
    fun oneLineRemovesInvisibleCharactersAndCaps() {
        assertEquals("a b", oneLine("a\n\n​b", 10))
        assertEquals("abc", oneLine("abcdef", 3))
    }

    @Test
    fun defaultLimitsAreStrict() {
        val l = AutoReplyLimits()
        assertEquals(10 * Fx.MIN, l.minGapPerContactMs)
        assertEquals(3, l.maxPerContactPerHour)
        assertEquals(40, l.maxPerDay)
        assertEquals(10 * Fx.MIN, l.maxMessageAgeMs)
        assertEquals(30 * Fx.MIN, l.crisisGapMs)
    }
}
