package com.xnvalabs.smarteyex.data.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortTermMemoryTest {
    private val min = 60_000L

    @Test
    fun emptyMemoryHasEmptySummary() {
        assertEquals("", ShortTermMemory().summary(0))
    }

    @Test
    fun summaryListsNotesOldestFirstWithAges() {
        val m = ShortTermMemory()
        m.add(0, "Meja kerja dengan laptop.")
        m.add(30_000, "Seseorang masuk ruangan.")
        val lines = m.summary(90_000).split("\n")
        assertEquals(2, lines.size)
        assertEquals("- (1 mnt lalu) Meja kerja dengan laptop.", lines[0])
        assertEquals("- (60 dtk lalu) Seseorang masuk ruangan.".replace("60 dtk", "1 mnt"), lines[1])
    }

    @Test
    fun agesUnderAMinuteAreInSeconds() {
        val m = ShortTermMemory()
        m.add(1_000, "A")
        assertEquals("- (4 dtk lalu) A", m.summary(5_000))
    }

    @Test
    fun blankNotesAreIgnoredAndWhitespaceIsCollapsed() {
        val m = ShortTermMemory()
        m.add(0, "   ")
        m.add(0, "")
        assertEquals(0, m.size(0))
        m.add(0, "  dua   spasi \n baris ")
        assertEquals("- (0 dtk lalu) dua spasi baris", m.summary(0))
    }

    @Test
    fun sameAsLastNoteOnlyRefreshesItsTime() {
        val m = ShortTermMemory()
        m.add(0, "Lorong kosong.")
        m.add(20_000, "lorong kosong.")
        assertEquals(1, m.size(20_000))
        assertEquals("- (0 dtk lalu) Lorong kosong.", m.summary(20_000))
    }

    @Test
    fun touchRefreshesTheLastNote() {
        val m = ShortTermMemory()
        m.add(0, "A")
        m.add(1_000, "B")
        m.touch(50_000)
        val s = m.summary(50_000).split("\n")
        assertEquals("- (50 dtk lalu) A", s[0])
        assertEquals("- (0 dtk lalu) B", s[1])
    }

    @Test
    fun notesExpireAfterTheTtl() {
        val m = ShortTermMemory()
        m.add(0, "lama")
        m.add(9 * min, "baru")
        assertEquals(2, m.size(9 * min + 1))
        assertEquals(1, m.size(10 * min + 1))
        assertTrue(m.summary(10 * min + 1).contains("baru"))
        assertFalse(m.summary(10 * min + 1).contains("lama"))
        assertEquals("", m.summary(30 * min))
    }

    @Test
    fun keepsAtMostMaxItemsDroppingTheOldest() {
        val m = ShortTermMemory(maxItems = 3)
        for (i in 1..5) m.add(i * 1000L, "catatan $i")
        val s = m.summary(6_000)
        assertFalse(s.contains("catatan 1"))
        assertFalse(s.contains("catatan 2"))
        assertTrue(s.contains("catatan 3") && s.contains("catatan 5"))
    }

    @Test
    fun summaryNeverExceedsTheCapAndDropsOldestFirst() {
        val m = ShortTermMemory(maxChars = 120)
        for (i in 1..6) m.add(i * 1000L, "x".repeat(40) + i)
        val s = m.summary(7_000)
        assertTrue("panjang ${s.length}", s.length <= 120)
        assertTrue(s.contains("x".repeat(40) + "6"))
        assertFalse(s.contains("x".repeat(40) + "1"))
    }

    @Test
    fun longNotesAreTruncated() {
        val m = ShortTermMemory()
        m.add(0, "y".repeat(1000))
        assertTrue(m.summary(0).length < ShortTermMemory.MAX_ITEM_CHARS + 40)
    }

    @Test
    fun noChangeRepliesAreRecognized() {
        assertTrue(ShortTermMemory.isNoChange("Tidak ada perubahan berarti."))
        assertTrue(ShortTermMemory.isNoChange("  tidak ada perubahan berarti "))
        assertTrue(ShortTermMemory.isNoChange("Tidak ada perubahan."))
        assertFalse(ShortTermMemory.isNoChange("Ada perubahan: orang masuk."))
        assertFalse(ShortTermMemory.isNoChange("Meja tanpa perubahan"))
    }

    @Test
    fun clearForgetsEverything() {
        val m = ShortTermMemory()
        m.add(0, "A")
        m.clear()
        assertEquals("", m.summary(0))
    }

    @Test
    fun clockGoingBackwardsDropsFutureNotes() {
        val m = ShortTermMemory()
        m.add(10_000, "A")
        assertEquals(0, m.size(5_000))
    }
}
