package com.xnvalabs.smarteyex.data.reengage

import java.util.Calendar
import java.util.TimeZone

/**
 * Aturan pesan "kangen" saat aplikasi lama tidak dipakai (rencana v2, Fase 4; keputusan pengguna: seperti Duolingo, bentuk teks).
 * Logika murni tanpa Android supaya bisa diuji. Semua keputusan dibuat di ponsel; tidak ada data yang dikirim ke server.
 *
 * Aturan keselamatan dan etika:
 * - paling banyak 1 pesan per hari dan 3 per minggu, tidak pernah di jam tenang 22.00 sampai 07.00;
 * - berhenti setelah 3 pesan berturut-turut tidak dibuka (sampai aplikasi dibuka lagi);
 * - tidak mengirim apa pun selama 14 hari setelah ada sinyal krisis (pengguna yang sedang rapuh tidak perlu "dikejar");
 * - bisa dimatikan pengguna kapan saja; templat tanpa rasa bersalah, tanpa desakan, tanpa peran pasangan.
 */
object ReEngagementPolicy {
    const val INACTIVE_DAYS = 3
    const val QUIET_START_HOUR = 22
    const val QUIET_END_HOUR = 7
    const val MAX_PER_DAY = 1
    const val MAX_PER_WEEK = 3
    const val MAX_IGNORED = 3
    const val CRISIS_COOLDOWN_DAYS = 14
    const val SEND_HOUR = 18
    const val SEND_MINUTE = 30

    private const val DAY_MS = 24L * 60 * 60 * 1000

    data class State(
        val enabled: Boolean,
        val lastOpenAt: Long,
        val sentAt: List<Long>,
        val lastCrisisAt: Long,
        val consecutiveIgnored: Int,
    )

    enum class Decision { SEND, DISABLED, NEVER_OPENED, RECENT_ACTIVITY, QUIET_HOURS, DAILY_LIMIT, WEEKLY_LIMIT, TOO_MANY_IGNORED, CRISIS_COOLDOWN }

    fun decide(now: Long, state: State, tz: TimeZone = TimeZone.getDefault()): Decision {
        if (!state.enabled) return Decision.DISABLED
        if (state.lastOpenAt <= 0L) return Decision.NEVER_OPENED
        if (state.lastCrisisAt > 0L && now - state.lastCrisisAt < CRISIS_COOLDOWN_DAYS * DAY_MS) return Decision.CRISIS_COOLDOWN
        if (now - state.lastOpenAt < INACTIVE_DAYS * DAY_MS) return Decision.RECENT_ACTIVITY
        if (isQuietHour(now, tz)) return Decision.QUIET_HOURS
        if (state.consecutiveIgnored >= MAX_IGNORED) return Decision.TOO_MANY_IGNORED
        if (state.sentAt.count { sameDay(it, now, tz) } >= MAX_PER_DAY) return Decision.DAILY_LIMIT
        if (state.sentAt.count { now - it in 0 until 7 * DAY_MS } >= MAX_PER_WEEK) return Decision.WEEKLY_LIMIT
        return Decision.SEND
    }

    fun isQuietHour(now: Long, tz: TimeZone = TimeZone.getDefault()): Boolean {
        val h = Calendar.getInstance(tz).apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
        return h >= QUIET_START_HOUR || h < QUIET_END_HOUR
    }

    private fun sameDay(a: Long, b: Long, tz: TimeZone): Boolean {
        val ca = Calendar.getInstance(tz).apply { timeInMillis = a }
        val cb = Calendar.getInstance(tz).apply { timeInMillis = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }

    /** Waktu pemeriksaan berikutnya: 18.30 waktu setempat, hari ini bila belum lewat, kalau sudah lewat besok. */
    fun nextCheck(now: Long, tz: TimeZone = TimeZone.getDefault()): Long {
        val c = Calendar.getInstance(tz).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, SEND_HOUR)
            set(Calendar.MINUTE, SEND_MINUTE)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= now) c.add(Calendar.DAY_OF_MONTH, 1)
        return c.timeInMillis
    }

    /**
     * Templat pesan. Nada santai dan hangat, tanpa menyalahkan dan tanpa desakan. "Kangen ngobrol" dipakai ringan dan bercanda,
     * sesuai keputusan pengguna; tidak ada klaim penderitaan atau ketergantungan. Harus ditinjau bersama protokol krisis sebelum rilis.
     */
    val TEMPLATES: List<String> = listOf(
        "Udah beberapa hari nih. Kabarmu gimana? Kalau mau, cerita sebentar aja.",
        "Kangen ngobrol nih. Mampir bentar yuk, nggak harus lama.",
        "Lagi ada yang pengen dicatat atau diingat? Aku bantu kapan pun kamu siap.",
        "Santai aja, nggak ada yang ketinggalan. Kalau pengen ngobrol, aku di sini.",
        "Hari ini ada kejadian seru atau yang bikin penat? Boleh cerita, boleh juga nggak.",
        "Mau aku ingetin sesuatu buat besok? Tinggal bilang aja.",
    )

    fun template(sentCount: Int): String = TEMPLATES[Math.floorMod(sentCount, TEMPLATES.size)]
}
