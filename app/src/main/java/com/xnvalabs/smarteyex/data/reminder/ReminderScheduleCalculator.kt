package com.xnvalabs.smarteyex.data.reminder

import java.util.Calendar
import java.util.TimeZone

/** Pure date/time calculation shared by AlarmManager scheduling and JVM regression tests. */
object ReminderScheduleCalculator {
    fun nextDaily(nowMillis: Long, hour: Int, minute: Int, timeZone: TimeZone = TimeZone.getDefault()): Long {
        require(hour in 0..23 && minute in 0..59)
        val now = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val target = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (!target.after(now)) target.add(Calendar.DAY_OF_YEAR, 1)
        return target.timeInMillis
    }

    fun nextOccurrence(
        nowMillis: Long,
        hour: Int,
        minute: Int,
        repeat: String,
        anchorMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Long {
        require(hour in 0..23 && minute in 0..59)
        require(repeat in setOf("none", "daily", "weekly", "monthly"))
        if (repeat == "none") return anchorMillis.takeIf { it > nowMillis } ?: (nowMillis + 1_000L)
        if (repeat == "daily") return nextDaily(nowMillis, hour, minute, timeZone)

        val now = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val anchor = Calendar.getInstance(timeZone).apply {
            timeInMillis = anchorMillis.takeIf { it > 0L } ?: nowMillis
        }
        val target = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        when (repeat) {
            "weekly" -> {
                val delta = (anchor.get(Calendar.DAY_OF_WEEK) - target.get(Calendar.DAY_OF_WEEK) + 7) % 7
                target.add(Calendar.DAY_OF_YEAR, delta)
                if (!target.after(now)) target.add(Calendar.DAY_OF_YEAR, 7)
            }
            "monthly" -> {
                val day = anchor.get(Calendar.DAY_OF_MONTH)
                target.set(Calendar.DAY_OF_MONTH, minOf(day, target.getActualMaximum(Calendar.DAY_OF_MONTH)))
                if (!target.after(now)) {
                    target.add(Calendar.MONTH, 1)
                    target.set(Calendar.DAY_OF_MONTH, minOf(day, target.getActualMaximum(Calendar.DAY_OF_MONTH)))
                }
            }
        }
        return target.timeInMillis
    }

    /** Pilihan lead time yang diizinkan, dalam menit. 1440 = H-1. */
    val LEAD_OPTIONS = listOf(0, 60, 180, 1440)

    /** [triggerAt] kapan alarm berbunyi; [eventAt] kapan kejadian yang diingatkan terjadi. Sama bila lead 0. */
    data class Plan(val triggerAt: Long, val eventAt: Long)

    /**
     * Jadwal berikutnya dengan lead time. Alarm selalu berbunyi di masa depan: kejadian berulang dicari
     * yang pengingatnya (kejadian dikurangi lead) masih setelah sekarang. Untuk pengingat sekali yang waktu
     * pengingatnya sudah lewat tetapi kejadiannya belum, alarm berbunyi tepat pada waktu kejadian
     * (supaya membuat pengingat untuk nanti sore dengan H-1 tidak langsung berbunyi).
     */
    fun plan(
        nowMillis: Long,
        hour: Int,
        minute: Int,
        repeat: String,
        anchorMillis: Long,
        leadMinutes: Int,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Plan {
        require(leadMinutes in LEAD_OPTIONS) { "Lead time tidak valid." }
        val lead = leadMinutes * 60_000L
        if (leadMinutes == 0) {
            val t = nextOccurrence(nowMillis, hour, minute, repeat, anchorMillis, timeZone)
            return Plan(t, t)
        }
        if (repeat == "none") {
            val event = anchorMillis.takeIf { it > nowMillis } ?: return nextOccurrence(nowMillis, hour, minute, repeat, anchorMillis, timeZone).let { Plan(it, it) }
            val head = event - lead
            return if (head > nowMillis) Plan(head, event) else Plan(event, event)
        }
        val event = nextOccurrence(nowMillis + lead, hour, minute, repeat, anchorMillis, timeZone)
        return Plan(event - lead, event)
    }

    /** Teks tambahan untuk notifikasi pengingat dini. Kosong bila ini sudah waktunya (selisih 5 menit atau kurang). */
    fun leadText(eventAt: Long, nowMillis: Long, hour: Int, minute: Int, timeZone: TimeZone = TimeZone.getDefault()): String {
        val minutes = (eventAt - nowMillis) / 60_000L
        if (minutes <= 5L) return ""
        val clock = "%02d.%02d".format(hour, minute)
        if (minutes < 60L) return "$minutes menit lagi"
        val today = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val event = Calendar.getInstance(timeZone).apply { timeInMillis = eventAt }
        val dayDelta = dayNumber(event) - dayNumber(today)
        return when {
            dayDelta <= 0L -> "${minutes / 60} jam lagi ($clock)"
            dayDelta == 1L -> "besok jam $clock"
            else -> "$dayDelta hari lagi ($clock)"
        }
    }

    private fun dayNumber(c: Calendar): Long =
        (c.timeInMillis + c.get(Calendar.ZONE_OFFSET) + c.get(Calendar.DST_OFFSET)) / 86_400_000L
}
