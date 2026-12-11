package com.xnvalabs.smarteyex.data.live

/**
 * Ingatan jangka pendek kamera live: ringkasan beberapa detik/menit terakhir, hanya di RAM, kedaluwarsa sendiri (bawaan 10 menit).
 * Berisi catatan teks (bukan gambar). Dikirim ke server sebagai konteks agar catatan berikutnya hanya menyebut perubahan,
 * dan agar pertanyaan lanjutan ("dan yang di sebelahnya?") punya konteks. Dibuang saat sesi berhenti.
 */
class ShortTermMemory(
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val maxItems: Int = 12,
    private val maxChars: Int = MAX_SUMMARY_CHARS,
) {
    private class Item(var atMs: Long, val text: String)

    private val items = ArrayList<Item>()

    fun size(nowMs: Long): Int {
        purge(nowMs)
        return items.size
    }

    /** Menambah catatan. Teks kosong diabaikan; teks yang sama dengan catatan terakhir hanya menyegarkan waktunya. */
    fun add(nowMs: Long, text: String) {
        val clean = normalize(text)
        if (clean.isEmpty()) return
        purge(nowMs)
        val last = items.lastOrNull()
        if (last != null && last.text.equals(clean, ignoreCase = true)) {
            last.atMs = nowMs
            return
        }
        items.add(Item(nowMs, clean))
        while (items.size > maxItems) items.removeAt(0)
    }

    /** Menyegarkan waktu catatan terakhir (adegan tidak berubah). */
    fun touch(nowMs: Long) {
        purge(nowMs)
        items.lastOrNull()?.atMs = nowMs
    }

    /** Ringkasan untuk dikirim ke server, tertua ke terbaru, paling banyak [maxChars] (yang tertua dibuang dulu). Kosong bila belum ada. */
    fun summary(nowMs: Long): String {
        purge(nowMs)
        val lines = ArrayList<String>()
        var used = 0
        for (item in items.asReversed()) {
            val line = "- (" + age(nowMs - item.atMs) + ") " + item.text
            val cost = line.length + 1
            if (used + cost > maxChars) break
            lines.add(line)
            used += cost
        }
        return lines.asReversed().joinToString("\n")
    }

    fun clear() = items.clear()

    private fun purge(nowMs: Long) {
        items.removeAll { nowMs - it.atMs > ttlMs || nowMs < it.atMs }
    }

    companion object {
        const val DEFAULT_TTL_MS = 10 * 60_000L
        const val MAX_SUMMARY_CHARS = 1_400
        const val MAX_ITEM_CHARS = 300

        fun normalize(text: String): String = text.replace(Regex("\\s+"), " ").trim().take(MAX_ITEM_CHARS)

        fun age(ms: Long): String {
            val s = (ms / 1000).coerceAtLeast(0)
            return if (s < 60) "$s dtk lalu" else "${s / 60} mnt lalu"
        }

        /** Catatan "tidak ada perubahan" dari model tidak ditambahkan sebagai ingatan baru. */
        fun isNoChange(text: String): Boolean = normalize(text).lowercase().trimEnd('.', '!', ' ').startsWith("tidak ada perubahan")
    }
}
