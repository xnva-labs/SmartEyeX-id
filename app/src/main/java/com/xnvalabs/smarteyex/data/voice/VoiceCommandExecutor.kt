package com.xnvalabs.smarteyex.data.voice

import java.util.TimeZone

enum class MusicControl { RESUME, PAUSE, NEXT, PREVIOUS }

/** SENT: dikirim ke sesi media aktif. MEDIA_KEY: tidak ada sesi, tombol media dikirim ke pemutar terakhir (hanya untuk melanjutkan). NONE: tidak ada yang bisa dikendalikan. */
enum class MusicControlResult { SENT, MEDIA_KEY, NONE }

/** [appLabel] nama aplikasi yang menerima perintah, bila diketahui. */
data class MusicStart(val route: MusicRoute, val appLabel: String? = null)

data class VolumeResult(val level: Int, val max: Int, val changed: Boolean)

sealed class LiveOpenResult {
    /** Layar Kamera Live diminta tampil sekarang. */
    data object Opened : LiveOpenResult()

    /** Aplikasi tidak sedang tampil: notifikasi yang harus diketuk sudah dipasang. */
    data object NeedsTap : LiveOpenResult()
    data class Refused(val reason: String) : LiveOpenResult()
}

/** Batas antara logika perintah suara dan Android. Implementasi Android ada di AndroidCommandHost; tes memakai tiruan. */
interface CommandHost {
    fun nowMs(): Long
    fun timeZone(): TimeZone
    fun musicPlay(query: String): MusicStart
    fun musicControl(control: MusicControl): MusicControlResult
    fun volume(up: Boolean): VolumeResult
    fun autoReplyActive(): Boolean

    /** Mengembalikan alasan penolakan (siap dibacakan) atau null bila berhasil. */
    fun enableAutoReply(durationMs: Long): String?
    fun disableAutoReply()
    fun openLive(): LiveOpenResult

    /** True bila sesi live memang sedang berjalan dan sekarang dihentikan. */
    fun closeLive(): Boolean
}

/** Langkah volume: sekitar sepertujuh dari rentang, minimal 1 (15 -> 2, 25 -> 3). */
object VolumeMath {
    fun step(max: Int): Int = (max / 7).coerceAtLeast(1)

    fun target(current: Int, max: Int, up: Boolean): Int = (current + (if (up) step(max) else -step(max))).coerceIn(0, max.coerceAtLeast(0))
}

/**
 * Menjalankan [VoiceCommand] lewat [CommandHost] dan menghasilkan kalimat jawaban singkat untuk dibacakan. Tidak ada perintah yang
 * melempar galat ke pemanggil: kegagalan menjadi kalimat [FAILED], supaya loop mikrofon tidak berhenti karena satu perintah.
 * Jawaban sengaja jujur tentang apa yang BELUM pasti: "Mencari X di Spotify", bukan "Memutar X", karena aplikasi lain yang memutuskan.
 */
object VoiceCommandExecutor {
    const val FAILED = "Perintah itu gagal dijalankan. Coba lagi sebentar."
    const val NO_MUSIC = "Tidak ada musik yang sedang diputar."

    fun execute(command: VoiceCommand, host: CommandHost): String = try {
        run(command, host)
    } catch (e: Exception) {
        FAILED
    }

    private fun run(command: VoiceCommand, host: CommandHost): String = when (command) {
        is VoiceCommand.MusicPlay -> play(command.query, host)
        VoiceCommand.MusicResume -> control(MusicControl.RESUME, host)
        VoiceCommand.MusicPause -> control(MusicControl.PAUSE, host)
        VoiceCommand.MusicNext -> control(MusicControl.NEXT, host)
        VoiceCommand.MusicPrevious -> control(MusicControl.PREVIOUS, host)
        VoiceCommand.VolumeUp -> volume(true, host)
        VoiceCommand.VolumeDown -> volume(false, host)
        is VoiceCommand.AutoReplyOn -> autoReplyOn(command.durationMs, host)
        VoiceCommand.AutoReplyOff -> if (host.autoReplyActive()) {
            host.disableAutoReply()
            "Balas otomatis dimatikan."
        } else {
            "Balas otomatis memang sedang mati."
        }
        VoiceCommand.LiveOpen -> when (val r = host.openLive()) {
            LiveOpenResult.Opened -> "Membuka kamera live."
            LiveOpenResult.NeedsTap -> "Ketuk notifikasi SmartEyeX untuk membuka kamera live."
            is LiveOpenResult.Refused -> r.reason
        }
        VoiceCommand.LiveClose -> if (host.closeLive()) "Kamera live dihentikan." else "Kamera live memang sedang mati."
        VoiceCommand.TimeNow -> SpokenTime.time(host.nowMs(), host.timeZone())
        VoiceCommand.DateToday -> SpokenTime.date(host.nowMs(), host.timeZone())
    }

    private fun play(rawQuery: String, host: CommandHost): String {
        val q = MusicPlanner.safeQuery(rawQuery)
        if (q.length < 2) return "Judul lagunya belum jelas. Coba sebut lagi."
        val start = host.musicPlay(q)
        val who = MusicPlanner.safeQuery(start.appLabel.orEmpty()).ifEmpty { "aplikasi musik" }
        return when (start.route) {
            MusicRoute.SESSION -> "Mencari $q di $who."
            MusicRoute.INTENT_NOW -> "Membuka $who untuk $q."
            MusicRoute.INTENT_TAP -> "Ketuk notifikasi SmartEyeX untuk memutar $q."
            MusicRoute.WEB_NOW -> "Membuka hasil pencarian $q."
            MusicRoute.WEB_TAP -> "Ketuk notifikasi SmartEyeX untuk mencari $q."
            MusicRoute.NONE -> "Tidak ada aplikasi musik atau browser yang bisa dibuka. Pasang aplikasi musik dulu."
        }
    }

    private fun control(c: MusicControl, host: CommandHost): String {
        val r = host.musicControl(c)
        if (r == MusicControlResult.NONE) return NO_MUSIC
        if (r == MusicControlResult.MEDIA_KEY) return "Mencoba melanjutkan musik terakhir."
        return when (c) {
            MusicControl.RESUME -> "Melanjutkan musik."
            MusicControl.PAUSE -> "Musik dijeda."
            MusicControl.NEXT -> "Lagu berikutnya."
            MusicControl.PREVIOUS -> "Lagu sebelumnya."
        }
    }

    private fun volume(up: Boolean, host: CommandHost): String {
        val r = host.volume(up)
        return when {
            r.max <= 0 -> "Volume tidak bisa diatur sekarang."
            !r.changed && up && r.level >= r.max -> "Volume sudah paling keras."
            !r.changed && !up && r.level <= 0 -> "Volume sudah paling pelan."
            else -> "Volume ${r.level} dari ${r.max}."
        }
    }

    private fun autoReplyOn(durationMs: Long, host: CommandHost): String {
        host.enableAutoReply(durationMs)?.let { return it }
        val now = host.nowMs()
        val until = now + durationMs
        val tz = host.timeZone()
        val tomorrow = if (SpokenTime.sameDay(now, until, tz)) "" else " besok"
        return "Balas otomatis aktif sampai ${SpokenTime.clock(until, tz)}$tomorrow."
    }
}
