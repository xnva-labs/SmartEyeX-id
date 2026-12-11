package com.xnvalabs.smarteyex.data.autoreply

import com.xnvalabs.smarteyex.data.xnai.CrisisGuard

/**
 * Teks balas otomatis yang disusun di ponsel. Teks krisis untuk kontak adalah SALINAN dari backend/xnva/xnai/safety.py
 * (THIRD_PARTY_HIGH dan THIRD_PARTY_WATCH) dan harus persis sama: ada tes backend yang membandingkannya. Daftar pola krisis dan teks ini
 * HARUS ditinjau praktisi kesehatan jiwa sebelum dipakai nyata (docs/CRISIS_PROTOCOL.md).
 */
object AutoReplyTexts {
    const val CRISIS_HIGH = "Ini balasan otomatis dari asisten AI milik pemilik ponsel ini. Pesanmu terdengar berat sekali dan aku menganggapnya serius. Aku AI, jadi aku tidak bisa mengecek keadaanmu dan tidak bisa memanggilkan bantuan. Kalau kamu sedang berpikir untuk mengakhiri hidup atau menyakiti dirimu, tolong jauhkan dulu apa pun yang bisa melukaimu, lalu hubungi bantuan sekarang: telepon 119 lalu tekan ekstensi 8 untuk konseling krisis Healing119.id, atau telepon 119 untuk darurat medis. Minta juga orang di dekatmu untuk menemanimu sekarang. Pemilik ponsel ini akan diberi tahu agar membaca pesanmu secepatnya."

    const val CRISIS_WATCH = "Ini balasan otomatis dari asisten AI milik pemilik ponsel ini. Terima kasih sudah bercerita; kedengarannya kamu sedang menanggung sesuatu yang berat. Aku AI dan tidak bisa mengecek keadaanmu, jadi tolong kabari orang yang kamu percaya hari ini. Kalau perasaanmu makin berat atau kamu berpikir untuk menyakiti dirimu, telepon 119 lalu tekan ekstensi 8 untuk konseling krisis Healing119.id, atau hubungi layanan darurat setempat. Pemilik ponsel ini akan diberi tahu agar membaca pesanmu."

    /** Balasan standar bila model tidak dipakai atau keluarannya ditolak; sama dengan backend (autoreply.fallback_text). */
    fun fallback(ownerName: String): String {
        val name = oneLine(ownerName, 60).ifBlank { "pemilik ponsel ini" }
        return "Saat ini $name tidak bisa membalas langsung. Pesanmu sudah diterima dan akan dibaca nanti."
    }

    /** Teks bantuan statis untuk kontak yang pesannya bernada krisis. Tidak melewati model. */
    fun crisisForContact(level: String): String = if (level == CrisisGuard.LEVEL_HIGH) CRISIS_HIGH else CRISIS_WATCH

    /** Balasan akhir: penanda "balasan otomatis" milik pemilik di awal, lalu isi. Penanda tidak bisa dimatikan. */
    fun compose(settings: AutoReplySettings, body: String): String = settings.disclosureText() + "\n" + body.trim()
}
