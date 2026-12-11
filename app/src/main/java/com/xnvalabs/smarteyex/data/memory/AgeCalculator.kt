package com.xnvalabs.smarteyex.data.memory

import java.util.Calendar
import java.util.TimeZone

/**
 * Menghitung umur dari isian BirthInfo (teks bebas, rencana v2 1.6). Mengenali:
 * 17/08/1995, 17-8-1995, 17.08.1995, 1995-08-17, "17 Agustus 1995", dan hanya tahun ("1995").
 * Mengembalikan null bila tidak bisa dibaca, hasil tidak masuk akal, atau tanggalnya di masa depan.
 */
object AgeCalculator {
    private val months = mapOf(
        "januari" to 1, "jan" to 1, "februari" to 2, "feb" to 2, "pebruari" to 2, "maret" to 3, "mar" to 3,
        "april" to 4, "apr" to 4, "mei" to 5, "juni" to 6, "jun" to 6, "juli" to 7, "jul" to 7,
        "agustus" to 8, "agu" to 8, "agt" to 8, "ags" to 8, "september" to 9, "sep" to 9, "sept" to 9,
        "oktober" to 10, "okt" to 10, "november" to 11, "nov" to 11, "nopember" to 11, "desember" to 12, "des" to 12,
        "january" to 1, "february" to 2, "march" to 3, "may" to 5, "june" to 6, "july" to 7, "august" to 8,
        "october" to 10, "december" to 12, "aug" to 8, "oct" to 10, "dec" to 12,
    )

    private val dmy = Regex("""(?<!\d)(\d{1,2})\s*[/.\-]\s*(\d{1,2})\s*[/.\-]\s*(\d{4})(?!\d)""")
    private val ymd = Regex("""(?<!\d)(\d{4})\s*[/.\-]\s*(\d{1,2})\s*[/.\-]\s*(\d{1,2})(?!\d)""")
    private val dMonthY = Regex("""(?<!\d)(\d{1,2})\s+([A-Za-z]{3,10})\s+(\d{4})(?!\d)""")
    private val yearOnly = Regex("""^\D*((?:19|20)\d{2})\D*$""")

    fun ageYears(text: String, nowMillis: Long = System.currentTimeMillis(), timeZone: TimeZone = TimeZone.getDefault()): Int? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val now = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val ny = now.get(Calendar.YEAR)
        val nm = now.get(Calendar.MONTH) + 1
        val nd = now.get(Calendar.DAY_OF_MONTH)

        fun fromDate(y: Int, m: Int, d: Int): Int? {
            if (m !in 1..12 || d !in 1..31) return null
            val probe = Calendar.getInstance(timeZone).apply {
                clear(); set(y, m - 1, 1)
            }
            if (d > probe.getActualMaximum(Calendar.DAY_OF_MONTH)) return null
            var age = ny - y
            if (nm < m || (nm == m && nd < d)) age--
            return age.takeIf { it in 0..120 }
        }

        ymd.find(t)?.let { r -> return fromDate(r.groupValues[1].toInt(), r.groupValues[2].toInt(), r.groupValues[3].toInt()) }
        dmy.find(t)?.let { r -> return fromDate(r.groupValues[3].toInt(), r.groupValues[2].toInt(), r.groupValues[1].toInt()) }
        dMonthY.find(t)?.let { r ->
            val m = months[r.groupValues[2].lowercase()] ?: return null
            return fromDate(r.groupValues[3].toInt(), m, r.groupValues[1].toInt())
        }
        yearOnly.find(t)?.let { r ->
            // Hanya tahun: umur paling mungkin, tanpa tahu apakah ulang tahun sudah lewat.
            return (ny - r.groupValues[1].toInt() - 1).takeIf { it in 0..120 }
        }
        return null
    }
}
