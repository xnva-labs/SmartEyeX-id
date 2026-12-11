package com.xnvalabs.smarteyex.data.autoreply

import java.security.MessageDigest

/**
 * Catatan batas balas otomatis: kapan terakhir membalas tiap kontak, pesan terakhir yang sudah ditangani, dan kapan balasan krisis
 * terakhir. Kontak dicatat dengan ID ber-hash; tidak ada nama atau isi pesan. Tak dapat diubah: tiap perubahan menghasilkan catatan baru.
 */
class AutoReplyLedger private constructor(
    private val replies: Map<String, List<Long>>,
    private val handled: Map<String, Long>,
    private val crisis: Map<String, Long>,
) {
    fun lastReplyAt(contactId: String): Long = replies[contactId]?.maxOrNull() ?: 0L

    fun repliesSince(contactId: String, sinceMs: Long): Int = replies[contactId]?.count { it >= sinceMs } ?: 0

    fun totalSince(sinceMs: Long): Int = replies.values.sumOf { list -> list.count { it >= sinceMs } }

    /** Waktu pesan terakhir yang sudah ditangani untuk kontak ini (0 bila belum ada). */
    fun handledMark(contactId: String): Long = handled[contactId] ?: 0L

    fun lastCrisisAt(contactId: String): Long = crisis[contactId] ?: 0L

    fun withReply(contactId: String, nowMs: Long): AutoReplyLedger =
        AutoReplyLedger(replies + (contactId to ((replies[contactId] ?: emptyList()) + nowMs).takeLast(MAX_TIMES)), handled, crisis)

    fun withCrisis(contactId: String, nowMs: Long): AutoReplyLedger = AutoReplyLedger(replies, handled, crisis + (contactId to nowMs))

    /** Tandai pesan sampai [markMs] sudah ditangani. Tidak pernah mundur. */
    fun withHandled(contactId: String, markMs: Long): AutoReplyLedger {
        if (markMs <= handledMark(contactId)) return this
        return AutoReplyLedger(replies, handled + (contactId to markMs), crisis)
    }

    /** Buang catatan yang sudah tidak berpengaruh pada batas (lebih tua dari 24 jam, atau kontak yang terlalu banyak). */
    fun pruned(nowMs: Long): AutoReplyLedger {
        val cutoff = nowMs - DAY_MS
        val r = replies.mapValues { (_, v) -> v.filter { it >= cutoff } }.filterValues { it.isNotEmpty() }
        val c = crisis.filterValues { it >= cutoff }
        // Tanda "ditangani" bertahan lebih lama (7 hari) supaya notifikasi yang diposting ulang tidak dibalas dua kali.
        val h = handled.filterValues { it >= nowMs - 7 * DAY_MS }
        return AutoReplyLedger(r, capped(h), c)
    }

    private fun capped(map: Map<String, Long>): Map<String, Long> =
        if (map.size <= MAX_CONTACTS) map else map.entries.sortedByDescending { it.value }.take(MAX_CONTACTS).associate { it.key to it.value }

    fun serialize(): String {
        val sb = StringBuilder()
        for ((id, list) in replies) sb.append("R|").append(id).append('|').append(list.joinToString(",")).append('\n')
        for ((id, mark) in handled) sb.append("H|").append(id).append('|').append(mark).append('\n')
        for ((id, at) in crisis) sb.append("C|").append(id).append('|').append(at).append('\n')
        return sb.toString()
    }

    override fun equals(other: Any?): Boolean =
        other is AutoReplyLedger && replies == other.replies && handled == other.handled && crisis == other.crisis

    override fun hashCode(): Int = 31 * (31 * replies.hashCode() + handled.hashCode()) + crisis.hashCode()

    companion object {
        const val DAY_MS = 24 * 60 * 60_000L
        private const val MAX_TIMES = 60
        private const val MAX_CONTACTS = 200
        private val HEX = Regex("^[0-9a-f]{8,64}$")

        val EMPTY = AutoReplyLedger(emptyMap(), emptyMap(), emptyMap())

        /** Pengenal kontak: SHA-256 dari "paket|kunci nama", dipotong 16 heksadesimal. Tidak memuat nama. */
        fun contactId(packageName: String, contactKey: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest("$packageName|$contactKey".toByteArray(Charsets.UTF_8))
            return digest.take(8).joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        }

        /** Membaca hasil [serialize]; baris yang rusak dilewati, tidak pernah melempar. */
        fun parse(text: String?): AutoReplyLedger {
            if (text.isNullOrBlank()) return EMPTY
            val replies = LinkedHashMap<String, List<Long>>()
            val handled = LinkedHashMap<String, Long>()
            val crisis = LinkedHashMap<String, Long>()
            for (line in text.lineSequence()) {
                val p = line.split('|')
                if (p.size != 3 || !HEX.matches(p[1])) continue
                when (p[0]) {
                    "R" -> {
                        val times = p[2].split(',').mapNotNull { it.trim().toLongOrNull() }.filter { it > 0 }
                        if (times.isNotEmpty()) replies[p[1]] = times.takeLast(MAX_TIMES)
                    }
                    "H" -> p[2].toLongOrNull()?.takeIf { it > 0 }?.let { handled[p[1]] = it }
                    "C" -> p[2].toLongOrNull()?.takeIf { it > 0 }?.let { crisis[p[1]] = it }
                }
            }
            return AutoReplyLedger(replies, handled, crisis)
        }
    }
}
