package com.xnvalabs.smarteyex.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.GregorianCalendar
import java.util.TimeZone

class SpokenTimeTest {
    private val jakarta: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int, tz: TimeZone = jakarta): Long =
        GregorianCalendar(tz).also { it.clear(); it.set(y, mo - 1, d, h, mi, 0) }.timeInMillis

    private fun clock(h: Int, mi: Int) = SpokenTime.clock(at(2026, 12, 4, h, mi), jakarta)

    @Test
    fun partsOfTheDayAtTheirBoundaries() {
        assertEquals("jam 12 malam tepat", clock(0, 0))
        assertEquals("jam 12 lewat 30 menit malam", clock(0, 30))
        assertEquals("jam 1 lewat 5 menit dini hari", clock(1, 5))
        assertEquals("jam 3 lewat 59 menit dini hari", clock(3, 59))
        assertEquals("jam 4 pagi tepat", clock(4, 0))
        assertEquals("jam 7 pagi tepat", clock(7, 0))
        assertEquals("jam 10 lewat 59 menit pagi", clock(10, 59))
        assertEquals("jam 11 siang tepat", clock(11, 0))
        assertEquals("jam 12 siang tepat", clock(12, 0))
        assertEquals("jam 2 lewat 35 menit siang", clock(14, 35))
        assertEquals("jam 2 lewat 59 menit siang", clock(14, 59))
        assertEquals("jam 3 sore tepat", clock(15, 0))
        assertEquals("jam 5 lewat 59 menit sore", clock(17, 59))
        assertEquals("jam 6 malam tepat", clock(18, 0))
        assertEquals("jam 11 lewat 59 menit malam", clock(23, 59))
    }

    @Test
    fun noDecimalTimeThatASpeechEngineCouldMisread() {
        for (h in 0..23) for (m in listOf(0, 5, 30, 59)) {
            val t = clock(h, m)
            assertFalse(t, t.contains('.') || t.contains(':'))
        }
    }

    @Test
    fun timeSentence() {
        assertEquals("Sekarang jam 2 lewat 35 menit siang.", SpokenTime.time(at(2026, 12, 4, 14, 35), jakarta))
    }

    @Test
    fun dateNamesAreIndonesianAndCorrect() {
        assertEquals("Hari ini Jumat, 4 Desember 2026.", SpokenTime.date(at(2026, 12, 4, 14, 35), jakarta))
        assertEquals("Hari ini Kamis, 1 Januari 2026.", SpokenTime.date(at(2026, 1, 1, 0, 0), jakarta))
        assertEquals("Hari ini Senin, 17 Agustus 2026.", SpokenTime.date(at(2026, 8, 17, 9, 0), jakarta))
        assertEquals("Hari ini Sabtu, 5 Desember 2026.", SpokenTime.date(at(2026, 12, 5, 9, 0), jakarta))
        assertEquals("Hari ini Minggu, 6 Desember 2026.", SpokenTime.date(at(2026, 12, 6, 9, 0), jakarta))
        assertEquals("Hari ini Selasa, 29 Februari 2028.", SpokenTime.date(at(2028, 2, 29, 9, 0), jakarta))
        val months = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
        for ((i, name) in months.withIndex()) assertTrue(name, SpokenTime.date(at(2026, i + 1, 10, 9, 0), jakarta).contains(" $name "))
        val days = setOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
        val seen = (1..7).map { SpokenTime.date(at(2026, 12, it, 9, 0), jakarta).removePrefix("Hari ini ").substringBefore(',') }.toSet()
        assertEquals(days, seen)
    }

    @Test
    fun theSameInstantReadsDifferentlyPerZone() {
        val utc = TimeZone.getTimeZone("UTC")
        val instant = at(2026, 12, 4, 17, 30, utc)
        assertEquals("jam 5 lewat 30 menit sore", SpokenTime.clock(instant, utc))
        assertEquals("jam 12 lewat 30 menit malam", SpokenTime.clock(instant, jakarta))
        assertEquals("Hari ini Jumat, 4 Desember 2026.", SpokenTime.date(instant, utc))
        assertEquals("Hari ini Sabtu, 5 Desember 2026.", SpokenTime.date(instant, jakarta))
    }

    @Test
    fun sameDay() {
        assertTrue(SpokenTime.sameDay(at(2026, 12, 4, 0, 1), at(2026, 12, 4, 23, 59), jakarta))
        assertFalse(SpokenTime.sameDay(at(2026, 12, 4, 23, 59), at(2026, 12, 5, 0, 1), jakarta))
        assertFalse(SpokenTime.sameDay(at(2026, 12, 31, 12, 0), at(2027, 1, 1, 12, 0), jakarta))
        assertFalse(SpokenTime.sameDay(at(2026, 12, 4, 12, 0), at(2027, 12, 4, 12, 0), jakarta))
    }
}
