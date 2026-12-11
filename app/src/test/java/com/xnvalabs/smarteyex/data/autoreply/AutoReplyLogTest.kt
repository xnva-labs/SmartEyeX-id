package com.xnvalabs.smarteyex.data.autoreply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReplyLogTest {
    private fun e(at: Long, contact: String = "Rina", outcome: String = "terkirim", detail: String = "membalas") = AutoReplyLogEntry(at, contact, outcome, detail)

    @Test
    fun newestEntryComesFirst() {
        val list = AutoReplyLog.add(AutoReplyLog.add(emptyList(), e(1_000, detail = "a")), e(2_000, detail = "b"))
        assertEquals(listOf("b", "a"), list.map { it.detail })
    }

    @Test
    fun identicalEntryWithinFiveMinutesIsNotRepeated() {
        val first = AutoReplyLog.add(emptyList(), e(0))
        assertEquals(first, AutoReplyLog.add(first, e(4 * 60_000)))
        assertEquals(2, AutoReplyLog.add(first, e(5 * 60_000)).size)
    }

    @Test
    fun differentContactOutcomeOrDetailIsKept() {
        val first = AutoReplyLog.add(emptyList(), e(0))
        assertEquals(2, AutoReplyLog.add(first, e(1_000, contact = "Andi")).size)
        assertEquals(2, AutoReplyLog.add(first, e(1_000, outcome = "gagal")).size)
        assertEquals(2, AutoReplyLog.add(first, e(1_000, detail = "lain")).size)
    }

    @Test
    fun listIsCapped() {
        var list = emptyList<AutoReplyLogEntry>()
        for (i in 0 until 80) list = AutoReplyLog.add(list, e(i * 10 * 60_000L, detail = "d$i"))
        assertEquals(AutoReplyLog.MAX, list.size)
        assertEquals("d79", list.first().detail)
    }

    @Test
    fun entriesAreCleanedAndTruncated() {
        val list = AutoReplyLog.add(emptyList(), AutoReplyLogEntry(0, "Ri\u001Fna\n" + "x".repeat(200), "terkirim", "a\u001Fb" + "y".repeat(300)))
        assertFalse(list[0].contact.contains('\u001F'))
        assertFalse(list[0].contact.contains('\n'))
        assertTrue(list[0].contact.length <= 80)
        assertTrue(list[0].detail.length <= 120)
    }

    @Test
    fun serializeParseRoundTrips() {
        val list = listOf(e(2_000, detail = "b"), e(1_000, contact = "Andi", outcome = "gagal", detail = "a"))
        assertEquals(list, AutoReplyLog.parse(AutoReplyLog.serialize(list)))
    }

    @Test
    fun parseSkipsCorruptLinesAndHandlesEmptyInput() {
        assertTrue(AutoReplyLog.parse(null).isEmpty())
        assertTrue(AutoReplyLog.parse("  ").isEmpty())
        val text = "bukan angka\u001Fa\u001Fb\u001Fc\ntidak lengkap\n" + AutoReplyLog.serialize(listOf(e(5)))
        assertEquals(listOf(e(5)), AutoReplyLog.parse(text))
    }

    @Test
    fun logNeverNeedsMessageText() {
        // Antarmuka riwayat hanya memuat waktu, nama kontak, hasil, dan alasan singkat.
        val fields = AutoReplyLogEntry::class.java.declaredFields
            .filter { !it.isSynthetic && !java.lang.reflect.Modifier.isStatic(it.modifiers) }
            .map { it.name }
            .toSet()
        assertEquals(setOf("atMs", "contact", "outcome", "detail"), fields)
    }
}
