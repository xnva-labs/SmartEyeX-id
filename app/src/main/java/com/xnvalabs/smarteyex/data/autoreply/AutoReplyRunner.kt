package com.xnvalabs.smarteyex.data.autoreply

/**
 * Menjalankan [AutoReplyEngine] untuk satu notifikasi percakapan, sampai [MAX_PASSES] putaran (murni; Android hanya menyediakan
 * [Store], [snapshot], dan [pause]):
 *  - tiap putaran membaca keadaan notifikasi SAAT INI dan pengaturan SAAT INI (dimatikan atau kedaluwarsa di tengah jalan = berhenti);
 *  - catatan batas dan riwayat disimpan setelah SETIAP putaran, sebelum putaran berikutnya (catatan yang sudah tidak berpengaruh dibuang);
 *  - setelah membalas atau memberi peringatan, putaran berikutnya memeriksa apakah ada pesan yang lebih baru (kalau tidak ada, kebijakan
 *    menjawab "sudah ditangani" tanpa efek samping);
 *  - gangguan server yang sementara dicoba sekali lagi setelah [RETRY_DELAY_MS] (ponsel di saku sering baru mendapat jaringan beberapa
 *    detik kemudian); gagal kirim tidak diulang karena balasan model sudah dibuat dan diulang berarti memakai kuota lagi.
 */
class AutoReplyRunner(
    private val engine: AutoReplyEngine,
    private val store: Store,
    private val clock: () -> Long,
) {
    interface Store {
        fun settings(): AutoReplySettings
        fun loadLedger(): AutoReplyLedger
        fun saveLedger(ledger: AutoReplyLedger)
        fun addLog(entry: AutoReplyLogEntry)
    }

    suspend fun run(
        key: String,
        snapshot: (String) -> IncomingChat?,
        screenInteractive: () -> Boolean,
        pause: suspend (Long) -> Unit,
    ): List<AutoReplyEngine.Outcome> {
        val outcomes = ArrayList<AutoReplyEngine.Outcome>()
        var retried = false
        for (pass in 1..MAX_PASSES) {
            val settings = store.settings()
            val now = clock()
            if (!settings.isActive(now)) break
            val chat = snapshot(key) ?: break
            val result = engine.handle(settings, chat, store.loadLedger(), now, screenInteractive())
            store.saveLedger(result.ledger.pruned(now))
            for (entry in result.log) store.addLog(entry)
            outcomes += result.outcome
            when (val o = result.outcome) {
                is AutoReplyEngine.Outcome.Skipped, is AutoReplyEngine.Outcome.SendFailed -> return outcomes
                is AutoReplyEngine.Outcome.ServerFailed -> {
                    if (!o.retryable || retried || pass == MAX_PASSES) return outcomes
                    retried = true
                    pause(RETRY_DELAY_MS)
                }
                else -> Unit // Sent, Silent, CrisisSent, CrisisAlertOnly: periksa pesan yang lebih baru
            }
        }
        return outcomes
    }

    companion object {
        const val MAX_PASSES = 3
        const val RETRY_DELAY_MS = 15_000L
    }
}
