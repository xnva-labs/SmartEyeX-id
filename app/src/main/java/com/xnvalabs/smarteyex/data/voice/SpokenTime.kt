package com.xnvalabs.smarteyex.data.voice

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/**
 * Jam dan tanggal untuk dibacakan (bahasa Indonesia), dihitung dari jam ponsel tanpa internet. Nama hari dan bulan ditulis di sini
 * supaya hasilnya sama di semua perangkat dan tidak bergantung pada data locale. Jam ditulis "jam 2 lewat 35 menit siang", bukan
 * "14.35", karena mesin suara bisa membaca "14.35" sebagai bilangan desimal.
 */
object SpokenTime {
    private val DAYS = arrayOf("Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")
    private val MONTHS = arrayOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember",
    )

    private fun calendar(ms: Long, tz: TimeZone): Calendar = GregorianCalendar(tz).also { it.timeInMillis = ms }

    /** "jam 2 lewat 35 menit siang", "jam 7 pagi tepat". Bagian hari: pagi 4-10, siang 11-14, sore 15-17, malam 18-24, dini hari 1-3. */
    fun clock(ms: Long, tz: TimeZone): String {
        val c = calendar(ms, tz)
        val h = c.get(Calendar.HOUR_OF_DAY)
        val m = c.get(Calendar.MINUTE)
        val h12 = if (h % 12 == 0) 12 else h % 12
        val part = when (h) {
            in 4..10 -> "pagi"
            in 11..14 -> "siang"
            in 15..17 -> "sore"
            in 1..3 -> "dini hari"
            else -> "malam"
        }
        return if (m == 0) "jam $h12 $part tepat" else "jam $h12 lewat $m menit $part"
    }

    fun time(ms: Long, tz: TimeZone): String = "Sekarang ${clock(ms, tz)}."

    fun date(ms: Long, tz: TimeZone): String {
        val c = calendar(ms, tz)
        val day = DAYS[c.get(Calendar.DAY_OF_WEEK) - 1]
        return "Hari ini $day, ${c.get(Calendar.DAY_OF_MONTH)} ${MONTHS[c.get(Calendar.MONTH)]} ${c.get(Calendar.YEAR)}."
    }

    /** Dua waktu jatuh pada tanggal kalender yang sama di zona waktu [tz]. */
    fun sameDay(a: Long, b: Long, tz: TimeZone): Boolean {
        val x = calendar(a, tz)
        val y = calendar(b, tz)
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
    }
}
