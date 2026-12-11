package com.xnvalabs.smarteyex.data.autoreply

import java.util.Locale

const val DEFAULT_DISCLOSURE = "[Balasan otomatis dari asisten AI {nama}]"

/** Batas yang menjaga balasan otomatis tidak menjadi spam atau loop. Nilai awal sengaja ketat. */
data class AutoReplyLimits(
    /** Jeda minimum antar balasan ke kontak yang sama. */
    val minGapPerContactMs: Long = 10 * 60_000L,
    val maxPerContactPerHour: Int = 3,
    /** Jumlah balasan (semua kontak) dalam 24 jam terakhir. */
    val maxPerDay: Int = 40,
    /** Pesan yang lebih tua dari ini tidak dibalas (mis. notifikasi lama yang diposting ulang). */
    val maxMessageAgeMs: Long = 10 * 60_000L,
    /** Jeda minimum antar balasan krisis statis ke kontak yang sama; peringatan ke pemilik tetap dikirim tiap pesan baru. */
    val crisisGapMs: Long = 30 * 60_000L,
    val burstMaxLines: Int = 3,
    val contextMaxLines: Int = 6,
    val maxLineChars: Int = 600,
)

/** Nama kontak pada notifikasi: dibersihkan dan dinormalkan untuk dicocokkan dengan daftar yang dipilih pemilik. */
object ContactNames {
    private val invisible = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2064\\uFEFF]")
    private val spaces = Regex("\\s+")

    /** WhatsApp menambah hitungan pada judul bila ada beberapa pesan belum dibaca: "Rina (3 messages)", "Rina (3 pesan)". */
    private val countSuffix = Regex("\\s*\\(\\d{1,3}\\s*(?:new\\s+)?(?:messages?|pesan(?:\\s+baru)?)\\)\\s*$", RegexOption.IGNORE_CASE)

    /** Nama untuk ditampilkan: tanpa karakter tak terlihat, tanpa hitungan pesan, satu baris. */
    fun display(raw: String): String {
        val t = spaces.replace(invisible.replace(raw, ""), " ").trim()
        return countSuffix.replace(t, "").trim().take(80)
    }

    /** Kunci pencocokan: huruf kecil, tanpa awalan "~" (nama push WhatsApp untuk nomor yang belum disimpan). */
    fun key(raw: String): String = display(raw).trimStart('~', ' ').lowercase(Locale.ROOT).take(60).trim()

    /** Judul yang berupa nomor telepon: kontak yang belum disimpan. */
    fun looksLikePhoneNumber(raw: String): Boolean {
        val t = display(raw)
        if (t.isEmpty()) return false
        val digits = t.count { it.isDigit() }
        return digits >= 6 && t.all { it.isDigit() || it in "+-().:" || it.isWhitespace() }
    }
}

/** Pengaturan balas otomatis. Semua nilai awal berarti "tidak melakukan apa pun". */
data class AutoReplySettings(
    /** Pemilik sudah membaca dan menyetujui penjelasan (pesan kontak dikirim ke server model, balasan terkirim atas nama pemilik). */
    val acknowledged: Boolean = false,
    val enabled: Boolean = false,
    /** 0 = sampai dimatikan; selain itu waktu (epoch ms) mode ini mati sendiri. */
    val expiresAtMs: Long = 0L,
    /** Hanya membalas bila layar mati: pemilik yang sedang memakai ponsel membalas sendiri. */
    val onlyWhenScreenOff: Boolean = true,
    /** Boleh membalas semua kontak tersimpan (judul notifikasi bukan nomor telepon), selain yang dipilih satu per satu. */
    val allowSavedContacts: Boolean = false,
    /** Kontak yang dipilih satu per satu (nama seperti tampil di notifikasi). */
    val contacts: List<String> = emptyList(),
    val ownerName: String = "",
    val style: String = "",
    val note: String = "",
    val disclosure: String = DEFAULT_DISCLOSURE,
    val limits: AutoReplyLimits = AutoReplyLimits(),
) {
    fun isActive(nowMs: Long): Boolean = acknowledged && enabled && (expiresAtMs == 0L || nowMs < expiresAtMs)

    fun isExpired(nowMs: Long): Boolean = enabled && expiresAtMs in 1..nowMs

    private fun contactKeys(): Set<String> = contacts.map { ContactNames.key(it) }.filter { it.isNotEmpty() }.toSet()

    /** Kontak ini boleh dibalas: dipilih satu per satu, atau (bila diizinkan) kontak tersimpan. */
    fun allows(title: String, senderNames: List<String> = emptyList()): Boolean {
        val keys = contactKeys()
        if ((listOf(title) + senderNames).any { ContactNames.key(it) in keys }) return true
        return allowSavedContacts && ContactNames.key(title).isNotEmpty() && !ContactNames.looksLikePhoneNumber(title)
    }

    fun withContact(raw: String): AutoReplySettings {
        val name = ContactNames.display(raw)
        if (name.isEmpty() || ContactNames.key(name) in contactKeys()) return this
        return copy(contacts = contacts + name)
    }

    fun withoutContact(raw: String): AutoReplySettings {
        val k = ContactNames.key(raw)
        return copy(contacts = contacts.filter { ContactNames.key(it) != k })
    }

    /**
     * Penanda di awal setiap balasan. Boleh disunting pemilik, tapi harus tetap menyatakan bahwa ini balasan otomatis atau dari
     * asisten/AI; kalau tidak, dipakai teks bawaan.
     */
    fun disclosureText(): String {
        val name = oneLine(ownerName, 60).ifBlank { "pemilik ponsel" }
        val own = oneLine(oneLine(disclosure, 400).replace("{nama}", name), 120)
        val ok = own.length >= 10 && IDENTIFIES.containsMatchIn(own)
        return if (ok) own else DEFAULT_DISCLOSURE.replace("{nama}", name)
    }

    private companion object {
        val IDENTIFIES = Regex("\\b(?:otomatis|automatic|auto|ai|bot|asisten)\\b", RegexOption.IGNORE_CASE)
    }
}

/** Satu baris, tanpa karakter tak terlihat, dipotong. */
internal fun oneLine(raw: String, max: Int): String =
    Regex("\\s+").replace(Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2064\\uFEFF]").replace(raw, ""), " ").trim().take(max)
