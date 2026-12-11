package com.xnvalabs.smarteyex.data.autoreply

/** Satu baris riwayat untuk pemilik: apa yang dilakukan asisten saat ponsel tidak dipegang. Tidak berisi isi pesan siapa pun. */
data class AutoReplyLogEntry(val atMs: Long, val contact: String, val outcome: String, val detail: String)

object AutoReplyLog {
    const val MAX = 50
    private const val DEDUPE_MS = 5 * 60_000L
    private const val SEP = '\u001F'

    /** Paling baru di depan. Entri yang sama persis dengan yang terakhir dalam 5 menit tidak ditambahkan lagi. */
    fun add(list: List<AutoReplyLogEntry>, entry: AutoReplyLogEntry): List<AutoReplyLogEntry> {
        val e = entry.copy(contact = clean(entry.contact, 80), detail = clean(entry.detail, 120))
        val head = list.firstOrNull()
        if (head != null && head.contact == e.contact && head.outcome == e.outcome && head.detail == e.detail && e.atMs - head.atMs < DEDUPE_MS) return list
        return (listOf(e) + list).take(MAX)
    }

    fun serialize(list: List<AutoReplyLogEntry>): String =
        list.joinToString("\n") { "${it.atMs}$SEP${clean(it.contact, 80)}$SEP${clean(it.outcome, 20)}$SEP${clean(it.detail, 120)}" }

    fun parse(text: String?): List<AutoReplyLogEntry> {
        if (text.isNullOrBlank()) return emptyList()
        return text.lineSequence().mapNotNull { line ->
            val p = line.split(SEP)
            val at = p.getOrNull(0)?.toLongOrNull()
            if (p.size == 4 && at != null) AutoReplyLogEntry(at, p[1], p[2], p[3]) else null
        }.take(MAX).toList()
    }

    private fun clean(s: String, max: Int): String = s.filter { it >= ' ' && it != SEP }.trim().take(max)
}
