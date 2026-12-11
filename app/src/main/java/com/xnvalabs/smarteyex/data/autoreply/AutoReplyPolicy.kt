package com.xnvalabs.smarteyex.data.autoreply

import com.xnvalabs.smarteyex.data.xnai.CrisisGuard

/**
 * Alasan sebuah notifikasi tidak dibalas. [consumes] true: pesan ditandai sudah ditangani supaya pembaruan notifikasi berikutnya tidak
 * mengevaluasi (dan mencatat) hal yang sama lagi. [logged] true: tampil di riwayat pemilik; alasan "biasa" (layar menyala, grup,
 * bukan kontak pilihan) tidak dicatat supaya riwayat tidak penuh.
 */
enum class SkipReason(val label: String, val consumes: Boolean, val logged: Boolean) {
    DISABLED("balas otomatis mati", false, false),
    EXPIRED("masa aktif habis", false, false),
    UNSUPPORTED_APP("aplikasi tidak didukung", false, false),
    SUMMARY("ringkasan notifikasi", false, false),
    GROUP("percakapan grup", false, false),
    NO_MESSAGE("tidak ada pesan", false, false),
    SELF_MESSAGE("pesan terakhir dari kamu sendiri", false, false),
    NOT_ALLOWED("bukan kontak yang dipilih", false, false),
    SCREEN_ON("layar sedang menyala", false, false),
    TOO_OLD("pesan sudah lama", false, false),
    ALREADY_HANDLED("sudah ditangani", false, false),
    MEDIA_ONLY("hanya gambar, suara, atau berkas", true, true),
    SENSITIVE("menyangkut kode, sandi, atau uang", true, true),
    LOOP_SUSPECTED("tampak balasan otomatis lain", true, true),
    TOO_SOON("baru saja dibalas", true, true),
    CONTACT_LIMIT("batas per jam untuk kontak ini", true, true),
    DAILY_LIMIT("batas harian tercapai", true, true),
}

/** Kontak dan konteks yang akan dibalas. */
data class Target(
    val contactId: String,
    val contactName: String,
    /** Waktu pesan terakhir: penanda "sudah ditangani". */
    val markAtMs: Long,
    val chatKey: String,
    /** Paling banyak contextMaxLines baris terakhir, urut waktu, tiap baris dipotong maxLineChars. */
    val context: List<ChatLine>,
)

sealed class Decision {
    data class Skip(val reason: SkipReason) : Decision()

    /** Minta balasan ke server. */
    data class Reply(val target: Target) : Decision()

    /** Pesan kontak bernada krisis: pemilik selalu diberi tahu; teks bantuan statis dikirim ke kontak bila [sendText]. */
    data class Crisis(val target: Target, val level: String, val sendText: Boolean) : Decision()
}

/**
 * Kebijakan balas otomatis (murni, tanpa Android): menentukan apakah satu notifikasi percakapan dibalas, dilewati, atau diperlakukan
 * sebagai krisis. Urutan pemeriksaan penting:
 *  1. syarat dasar (aktif, aplikasi didukung, bukan ringkasan/grup, pesan terakhir dari kontak, kontak dipilih, layar mati);
 *  2. pesan sudah lama atau sudah ditangani;
 *  3. pesan yang tampak balasan otomatis lain, SEBELUM krisis: dua asisten tidak boleh saling memicu teks krisis tanpa henti;
 *  4. krisis, SEBELUM batas dan filter uang: teks bantuan tidak boleh tertahan oleh batas jumlah balasan;
 *  5. hanya media, soal uang/kode/sandi, lalu batas jeda, per jam, dan harian.
 */
object AutoReplyPolicy {
    val SUPPORTED_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")
    private const val HOUR_MS = 60 * 60_000L
    private const val DAY_MS = 24 * HOUR_MS

    fun decide(settings: AutoReplySettings, chat: IncomingChat, ledger: AutoReplyLedger, nowMs: Long, screenInteractive: Boolean): Decision {
        if (!settings.acknowledged || !settings.enabled) return Decision.Skip(SkipReason.DISABLED)
        if (!settings.isActive(nowMs)) return Decision.Skip(SkipReason.EXPIRED)
        if (chat.packageName !in SUPPORTED_PACKAGES) return Decision.Skip(SkipReason.UNSUPPORTED_APP)
        if (chat.isSummary) return Decision.Skip(SkipReason.SUMMARY)
        if (chat.isGroup) return Decision.Skip(SkipReason.GROUP)
        val lines = chat.lines.filter { it.text.isNotBlank() || it.hasMedia }
        val last = lines.lastOrNull() ?: return Decision.Skip(SkipReason.NO_MESSAGE)
        if (last.fromSelf) return Decision.Skip(SkipReason.SELF_MESSAGE)
        val contactKey = ContactNames.key(chat.title)
        if (contactKey.isEmpty() || !settings.allows(chat.title, chat.senderNames)) return Decision.Skip(SkipReason.NOT_ALLOWED)
        if (settings.onlyWhenScreenOff && screenInteractive) return Decision.Skip(SkipReason.SCREEN_ON)

        val lim = settings.limits
        val markAt = if (last.atMs > 0) last.atMs else chat.postedAtMs
        val target = Target(
            contactId = AutoReplyLedger.contactId(chat.packageName, contactKey),
            contactName = ContactNames.display(chat.title),
            markAtMs = markAt,
            chatKey = chat.key,
            context = lines.takeLast(lim.contextMaxLines).map { it.copy(text = it.text.take(lim.maxLineChars)) },
        )
        if (nowMs - markAt > lim.maxMessageAgeMs) return Decision.Skip(SkipReason.TOO_OLD)
        if (markAt <= ledger.handledMark(target.contactId)) return Decision.Skip(SkipReason.ALREADY_HANDLED)

        // Pesan kontak yang belum dijawab: baris setelah baris terakhir dari pemilik/asisten. Krisis diperiksa pada seluruh jendela konteks
        // (jaring lebar, demi keselamatan); pesan terakhir yang beruntun ([AutoReplyLimits.burstMaxLines]) dipakai untuk pemeriksaan lain.
        val unanswered = lines.takeLastWhile { !it.fromSelf }.takeLast(lim.contextMaxLines)
        val wide = unanswered.map { it.text }.filter { it.isNotBlank() }
        val burst = unanswered.takeLast(lim.burstMaxLines).map { it.text }.filter { it.isNotBlank() }

        if (burst.any { AutoReplyDetector.looksAutomated(it) }) return Decision.Skip(SkipReason.LOOP_SUSPECTED)

        val level = crisisLevel(wide)
        if (level != CrisisGuard.LEVEL_NONE) {
            return Decision.Crisis(target, level, crisisTextDue(ledger, target.contactId, nowMs, lim))
        }

        if (wide.isEmpty()) return Decision.Skip(SkipReason.MEDIA_ONLY)
        if (burst.any { SensitiveText.matches(it) }) return Decision.Skip(SkipReason.SENSITIVE)

        val lastReply = ledger.lastReplyAt(target.contactId)
        if (lastReply > 0 && nowMs - lastReply < lim.minGapPerContactMs) return Decision.Skip(SkipReason.TOO_SOON)
        if (ledger.repliesSince(target.contactId, nowMs - HOUR_MS) >= lim.maxPerContactPerHour) return Decision.Skip(SkipReason.CONTACT_LIMIT)
        if (ledger.totalSince(nowMs - DAY_MS) >= lim.maxPerDay) return Decision.Skip(SkipReason.DAILY_LIMIT)
        return Decision.Reply(target)
    }

    /**
     * Teks bantuan statis ke kontak dikirim bila belum pernah, atau jeda krisis ([AutoReplyLimits.crisisGapMs]) sudah lewat; batas itu
     * inklusif. Peringatan ke pemilik tidak bergantung pada ini: selalu dikirim. Dipakai oleh jalur krisis lokal (kebijakan) dan jalur
     * krisis dari server (mesin) supaya keduanya tidak bisa berbeda.
     */
    fun crisisTextDue(ledger: AutoReplyLedger, contactId: String, nowMs: Long, limits: AutoReplyLimits): Boolean {
        val last = ledger.lastCrisisAt(contactId)
        return last == 0L || nowMs - last >= limits.crisisGapMs
    }

    /** Tingkat krisis tertinggi di antara [texts]. */
    fun crisisLevel(texts: List<String>): String {
        var level = CrisisGuard.LEVEL_NONE
        for (t in texts) {
            when (CrisisGuard.assess(t)) {
                CrisisGuard.LEVEL_HIGH -> return CrisisGuard.LEVEL_HIGH
                CrisisGuard.LEVEL_WATCH -> level = CrisisGuard.LEVEL_WATCH
            }
        }
        return level
    }
}
