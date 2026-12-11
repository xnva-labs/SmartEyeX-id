package com.xnvalabs.smarteyex.data.autoreply

import com.xnvalabs.smarteyex.data.xnai.CrisisGuard

/**
 * Satu putaran balas otomatis untuk satu notifikasi (murni: jaringan, pengiriman, dan peringatan masuk lewat antarmuka sehingga
 * seluruh urutan bisa diuji). Mesin tidak menyimpan keadaan: catatan batas ([AutoReplyLedger]) masuk dan keluar lewat [Result].
 *
 * Aturan yang ditegakkan di sini:
 *  - krisis: pemilik SELALU diberi tahu lebih dulu; teks bantuan statis ke kontak dikirim bila jeda krisis sudah lewat; tidak ada model;
 *  - balasan model diberi penanda "balasan otomatis" (tidak bisa dimatikan) dan dikirim sebagai balasan pada notifikasi yang sama;
 *  - kegagalan server atau pengiriman tidak menandai pesan sebagai ditangani (boleh dicoba lagi selama pesan belum terlalu lama);
 *  - riwayat tidak memuat isi pesan siapa pun, hanya hasil dan alasan singkat.
 */
class AutoReplyEngine(
    private val server: Server,
    private val sender: Sender,
    private val alerts: Alerts,
) {
    interface Server {
        suspend fun reply(request: Request): kotlin.Result<ServerReply>
    }

    /** Mengirim [text] sebagai balasan pada notifikasi [chatKey]. false bila gagal (notifikasi hilang, tidak ada kolom balasan). */
    interface Sender {
        fun send(chatKey: String, text: String): Boolean
    }

    interface Alerts {
        fun alertOwner(contactName: String, level: String)
    }

    data class Request(val contact: String, val owner: String, val style: String, val note: String, val lines: List<ChatLine>)

    /** Kegagalan memanggil server. [retryable]: gangguan sementara (jaringan putus, 5xx) yang layak dicoba sekali lagi beberapa detik kemudian. */
    class ServerError(message: String, val retryable: Boolean) : Exception(message)

    data class ServerReply(val text: String, val crisis: Boolean, val crisisLevel: String, val skip: Boolean, val fallback: Boolean)

    sealed class Outcome {
        data class Skipped(val reason: SkipReason) : Outcome()
        data class Sent(val chars: Int, val fallback: Boolean) : Outcome()
        object Silent : Outcome()
        object CrisisSent : Outcome()
        object CrisisAlertOnly : Outcome()
        data class ServerFailed(val detail: String, val retryable: Boolean = false) : Outcome()
        object SendFailed : Outcome()
    }

    data class Result(val outcome: Outcome, val ledger: AutoReplyLedger, val log: List<AutoReplyLogEntry>)

    suspend fun handle(settings: AutoReplySettings, chat: IncomingChat, ledger: AutoReplyLedger, nowMs: Long, screenInteractive: Boolean): Result =
        when (val d = AutoReplyPolicy.decide(settings, chat, ledger, nowMs, screenInteractive)) {
            is Decision.Skip -> skip(d, chat, ledger, nowMs)
            is Decision.Crisis -> crisis(settings, d.target, d.level, d.sendText, ledger, nowMs)
            is Decision.Reply -> reply(settings, d.target, ledger, nowMs)
        }

    private fun skip(d: Decision.Skip, chat: IncomingChat, ledger: AutoReplyLedger, nowMs: Long): Result {
        val r = d.reason
        var next = ledger
        if (r.consumes) {
            val key = ContactNames.key(chat.title)
            next = ledger.withHandled(AutoReplyLedger.contactId(chat.packageName, key), chat.markAtMs())
        }
        val log = if (r.logged) listOf(AutoReplyLogEntry(nowMs, ContactNames.display(chat.title), "dilewati", r.label)) else emptyList()
        return Result(Outcome.Skipped(r), next, log)
    }

    private fun crisis(settings: AutoReplySettings, t: Target, level: String, sendText: Boolean, ledger: AutoReplyLedger, nowMs: Long): Result {
        alerts.alertOwner(t.contactName, level)
        var next = ledger.withHandled(t.contactId, t.markAtMs)
        if (!sendText) {
            val log = AutoReplyLogEntry(nowMs, t.contactName, "krisis", "pemilik diberi tahu; teks bantuan sudah dikirim barusan")
            return Result(Outcome.CrisisAlertOnly, next, listOf(log))
        }
        val sent = sender.send(t.chatKey, AutoReplyTexts.compose(settings, AutoReplyTexts.crisisForContact(level)))
        return if (sent) {
            next = next.withCrisis(t.contactId, nowMs)
            Result(Outcome.CrisisSent, next, listOf(AutoReplyLogEntry(nowMs, t.contactName, "krisis", "pemilik diberi tahu; teks bantuan terkirim")))
        } else {
            Result(Outcome.CrisisAlertOnly, next, listOf(AutoReplyLogEntry(nowMs, t.contactName, "krisis", "pemilik diberi tahu; teks bantuan gagal terkirim")))
        }
    }

    private suspend fun reply(settings: AutoReplySettings, t: Target, ledger: AutoReplyLedger, nowMs: Long): Result {
        val request = Request(t.contactName, settings.ownerName, settings.style, settings.note, t.context)
        val got = server.reply(request)
        val sr = got.getOrNull()
        if (sr == null) {
            val error = got.exceptionOrNull()
            val why = oneLine(error?.message ?: "server tidak menjawab", 100)
            val retryable = (error as? ServerError)?.retryable == true
            return Result(Outcome.ServerFailed(why, retryable), ledger, listOf(AutoReplyLogEntry(nowMs, t.contactName, "gagal", "server: $why")))
        }
        if (sr.crisis) {
            val level = if (sr.crisisLevel == CrisisGuard.LEVEL_WATCH) CrisisGuard.LEVEL_WATCH else CrisisGuard.LEVEL_HIGH
            return crisis(settings, t, level, AutoReplyPolicy.crisisTextDue(ledger, t.contactId, nowMs, settings.limits), ledger, nowMs)
        }
        if (sr.skip) {
            val next = ledger.withHandled(t.contactId, t.markAtMs)
            return Result(Outcome.Silent, next, listOf(AutoReplyLogEntry(nowMs, t.contactName, "diam", "tidak perlu dibalas")))
        }
        val body = oneLine(sr.text, 1000)
        if (body.isBlank()) {
            return Result(Outcome.ServerFailed("balasan kosong"), ledger, listOf(AutoReplyLogEntry(nowMs, t.contactName, "gagal", "server: balasan kosong")))
        }
        val sent = sender.send(t.chatKey, AutoReplyTexts.compose(settings, body))
        if (!sent) {
            return Result(Outcome.SendFailed, ledger, listOf(AutoReplyLogEntry(nowMs, t.contactName, "gagal", "tidak bisa mengirim balasan")))
        }
        val next = ledger.withReply(t.contactId, nowMs).withHandled(t.contactId, t.markAtMs)
        val detail = if (sr.fallback) "balasan standar (${body.length} karakter)" else "membalas (${body.length} karakter)"
        return Result(Outcome.Sent(body.length, sr.fallback), next, listOf(AutoReplyLogEntry(nowMs, t.contactName, "terkirim", detail)))
    }
}
