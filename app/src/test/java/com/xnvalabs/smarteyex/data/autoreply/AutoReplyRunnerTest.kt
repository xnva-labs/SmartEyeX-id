package com.xnvalabs.smarteyex.data.autoreply

import com.xnvalabs.smarteyex.data.autoreply.Fx.MIN
import com.xnvalabs.smarteyex.data.autoreply.Fx.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReplyRunnerTest {
    private class FakeStore(var settings: AutoReplySettings) : AutoReplyRunner.Store {
        var ledger = AutoReplyLedger.EMPTY
        val logs = mutableListOf<AutoReplyLogEntry>()
        var saves = 0
        var onSave: (FakeStore) -> Unit = {}
        override fun settings() = settings
        override fun loadLedger() = ledger
        override fun saveLedger(ledger: AutoReplyLedger) {
            this.ledger = ledger
            saves++
            onSave(this)
        }
        override fun addLog(entry: AutoReplyLogEntry) {
            logs += entry
        }
    }

    private class QueueServer(responses: List<kotlin.Result<AutoReplyEngine.ServerReply>>) : AutoReplyEngine.Server {
        val requests = mutableListOf<AutoReplyEngine.Request>()
        private val queue = responses.toMutableList()
        override suspend fun reply(request: AutoReplyEngine.Request): kotlin.Result<AutoReplyEngine.ServerReply> {
            requests += request
            return if (queue.size > 1) queue.removeAt(0) else queue.first()
        }
    }

    private class FakeSender(var ok: Boolean = true) : AutoReplyEngine.Sender {
        val sent = mutableListOf<String>()
        override fun send(chatKey: String, text: String): Boolean {
            sent += text
            return ok
        }
    }

    private class FakeAlerts : AutoReplyEngine.Alerts {
        val alerts = mutableListOf<String>()
        override fun alertOwner(contactName: String, level: String) {
            alerts += "$contactName/$level"
        }
    }

    private fun ok(text: String = "Budi sedang rapat.") = kotlin.Result.success(AutoReplyEngine.ServerReply(text, false, "", false, false))
    private fun failure(retryable: Boolean) = kotlin.Result.failure<AutoReplyEngine.ServerReply>(AutoReplyEngine.ServerError("Tidak dapat terhubung ke server.", retryable))

    private val sender = FakeSender()
    private val alerts = FakeAlerts()
    private val pauses = mutableListOf<Long>()
    private val id = Fx.idOf("Rina")
    private val open = AutoReplyLimits(minGapPerContactMs = 0L, maxPerContactPerHour = 100, maxPerDay = 100)

    private fun message(i: Int) = Fx.chat(Fx.incoming("Lagi di mana? Aku mau tanya sesuatu ($i)", NOW - 5_000 + i * 100L))
    private val plain get() = message(0)

    private fun run(
        server: QueueServer,
        store: FakeStore,
        screen: Boolean = false,
        snapshot: (String) -> IncomingChat?,
    ): List<AutoReplyEngine.Outcome> = Fx.run {
        AutoReplyRunner(AutoReplyEngine(server, sender, alerts), store) { NOW }.run("k", snapshot, { screen }, { pauses += it })
    }

    @Test
    fun aMessageIsAnsweredOnceAndTheNextPassFindsNothingNew() {
        val server = QueueServer(listOf(ok()))
        val store = FakeStore(Fx.settings())
        val outcomes = run(server, store) { plain }
        assertEquals(listOf<AutoReplyEngine.Outcome>(AutoReplyEngine.Outcome.Sent(18, false), AutoReplyEngine.Outcome.Skipped(SkipReason.ALREADY_HANDLED)), outcomes)
        assertEquals(1, server.requests.size)
        assertEquals(1, sender.sent.size)
        assertEquals(NOW, store.ledger.lastReplyAt(id))
        assertEquals(listOf("terkirim"), store.logs.map { it.outcome })
        assertTrue(pauses.isEmpty())
    }

    @Test
    fun theLedgerIsSavedAfterEveryPassAndReadBackByTheNext() {
        // Pesan baru tiba saat putaran pertama berjalan; jeda 10 menit harus terbaca dari ledger yang baru saja disimpan.
        val chats = listOf(message(0), message(1))
        var calls = 0
        val store = FakeStore(Fx.settings())
        val outcomes = run(QueueServer(listOf(ok())), store) { chats[minOf(calls++, 1)] }
        assertEquals(AutoReplyEngine.Outcome.Skipped(SkipReason.TOO_SOON), outcomes[1])
        assertEquals(2, outcomes.size)
        assertEquals(2, store.saves)
        assertEquals(listOf("terkirim", "dilewati"), store.logs.map { it.outcome })
        assertEquals(1, sender.sent.size)
    }

    @Test
    fun aNewerMessageIsAnsweredToo_whenTheLimitsAllowIt() {
        var calls = 0
        val store = FakeStore(Fx.settings().copy(limits = open))
        val outcomes = run(QueueServer(listOf(ok())), store) { message(minOf(calls++, 1)) }
        assertEquals(3, outcomes.size)
        assertTrue(outcomes[0] is AutoReplyEngine.Outcome.Sent)
        assertTrue(outcomes[1] is AutoReplyEngine.Outcome.Sent)
        assertEquals(AutoReplyEngine.Outcome.Skipped(SkipReason.ALREADY_HANDLED), outcomes[2])
        assertEquals(2, sender.sent.size)
    }

    @Test
    fun passesAreCappedAtThree() {
        var calls = 0
        val server = QueueServer(listOf(ok()))
        val store = FakeStore(Fx.settings().copy(limits = open))
        val outcomes = run(server, store) { message(calls++) }
        assertEquals(AutoReplyRunner.MAX_PASSES, outcomes.size)
        assertEquals(3, AutoReplyRunner.MAX_PASSES)
        assertEquals(3, server.requests.size)
        assertEquals(3, calls)
    }

    @Test
    fun turningTheModeOffMidRunStopsBeforeTheNextPass() {
        var calls = 0
        val server = QueueServer(listOf(ok()))
        val store = FakeStore(Fx.settings().copy(limits = open))
        store.onSave = { it.settings = it.settings.copy(enabled = false) }
        val outcomes = run(server, store) { message(calls++) }
        assertEquals(1, outcomes.size)
        assertEquals(1, server.requests.size)
        assertEquals(1, calls)
    }

    @Test
    fun theSavedLedgerDropsEntriesThatNoLongerMatter() {
        val day = AutoReplyLedger.DAY_MS
        val oldId = Fx.idOf("Lama")
        val store = FakeStore(Fx.settings())
        store.ledger = AutoReplyLedger.EMPTY.withReply(oldId, NOW - 3 * day).withHandled(oldId, NOW - 8 * day).withCrisis(oldId, NOW - 2 * day)
        run(QueueServer(listOf(ok())), store) { plain }
        assertEquals(0, store.ledger.repliesSince(oldId, 0L))
        assertEquals(0L, store.ledger.handledMark(oldId))
        assertEquals(0L, store.ledger.lastCrisisAt(oldId))
        assertEquals(NOW, store.ledger.lastReplyAt(id))
        assertTrue(store.ledger.serialize().lines().none { it.contains(oldId) })
    }

    @Test
    fun anExpiredModeDoesNothingAtAll() {
        var calls = 0
        val server = QueueServer(listOf(ok()))
        val store = FakeStore(Fx.settings().copy(expiresAtMs = NOW - 1))
        val outcomes = run(server, store) { calls++; plain }
        assertTrue(outcomes.isEmpty())
        assertEquals(0, calls)
        assertTrue(server.requests.isEmpty())
        assertEquals(0, store.saves)
    }

    @Test
    fun aNotificationThatIsGoneEndsTheRun() {
        var calls = 0
        val server = QueueServer(listOf(ok()))
        val store = FakeStore(Fx.settings().copy(limits = open))
        val outcomes = run(server, store) { if (calls++ == 0) plain else null }
        assertEquals(1, outcomes.size)
        assertEquals(2, calls)
        assertEquals(1, server.requests.size)
    }

    @Test
    fun aTransientServerFailureIsRetriedOnceAfterAPause() {
        val server = QueueServer(listOf(failure(retryable = true), ok()))
        val store = FakeStore(Fx.settings())
        val outcomes = run(server, store) { plain }
        assertEquals(AutoReplyEngine.Outcome.ServerFailed("Tidak dapat terhubung ke server.", true), outcomes[0])
        assertTrue(outcomes[1] is AutoReplyEngine.Outcome.Sent)
        assertEquals(listOf(AutoReplyRunner.RETRY_DELAY_MS), pauses)
        assertEquals(15_000L, AutoReplyRunner.RETRY_DELAY_MS)
        assertEquals(2, server.requests.size)
        assertEquals(listOf("gagal", "terkirim"), store.logs.map { it.outcome })
        assertEquals(1, sender.sent.size)
    }

    @Test
    fun aFailureThatKeepsHappeningIsRetriedOnlyOnce() {
        val server = QueueServer(listOf(failure(retryable = true)))
        val store = FakeStore(Fx.settings())
        val outcomes = run(server, store) { plain }
        assertEquals(2, outcomes.size)
        assertEquals(2, server.requests.size)
        assertEquals(1, pauses.size)
        assertTrue(sender.sent.isEmpty())
        assertEquals(0L, store.ledger.handledMark(id))
    }

    @Test
    fun aFailureThatCannotImproveIsNotRetried() {
        val server = QueueServer(listOf(failure(retryable = false)))
        val outcomes = run(server, FakeStore(Fx.settings())) { plain }
        assertEquals(1, outcomes.size)
        assertEquals(1, server.requests.size)
        assertTrue(pauses.isEmpty())
    }

    @Test
    fun aSendFailureIsNotRetriedBecauseThatWouldSpendQuotaAgain() {
        sender.ok = false
        val server = QueueServer(listOf(ok()))
        val outcomes = run(server, FakeStore(Fx.settings())) { plain }
        assertEquals(listOf<AutoReplyEngine.Outcome>(AutoReplyEngine.Outcome.SendFailed), outcomes)
        assertEquals(1, server.requests.size)
        assertTrue(pauses.isEmpty())
    }

    @Test
    fun skippedMessagesEndTheRunWithoutTheServer() {
        val server = QueueServer(listOf(ok()))
        val store = FakeStore(Fx.settings())
        val outcomes = run(server, store) { Fx.chat(Fx.incoming("halo semua"), group = true) }
        assertEquals(listOf<AutoReplyEngine.Outcome>(AutoReplyEngine.Outcome.Skipped(SkipReason.GROUP)), outcomes)
        assertTrue(server.requests.isEmpty())
        assertTrue(store.logs.isEmpty())
    }

    @Test
    fun theScreenStateIsPassedToThePolicy() {
        val server = QueueServer(listOf(ok()))
        val outcomes = run(server, FakeStore(Fx.settings()), screen = true) { plain }
        assertEquals(listOf<AutoReplyEngine.Outcome>(AutoReplyEngine.Outcome.Skipped(SkipReason.SCREEN_ON)), outcomes)
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun aCrisisAlertsOnceEvenThoughTheRunLoopsAgain() {
        val server = QueueServer(listOf(ok()))
        val store = FakeStore(Fx.settings())
        val outcomes = run(server, store) { Fx.chat(Fx.incoming("aku mau bunuh diri")) }
        assertEquals(AutoReplyEngine.Outcome.CrisisSent, outcomes[0])
        assertEquals(AutoReplyEngine.Outcome.Skipped(SkipReason.ALREADY_HANDLED), outcomes[1])
        assertEquals(listOf("Rina/high"), alerts.alerts)
        assertTrue(server.requests.isEmpty())
        assertEquals(NOW, store.ledger.lastCrisisAt(id))
    }

    @Test
    fun theSamePassDoesNotRepeatWhenAMessageWasHandledEarlierByAnotherRun() {
        // Dua putaran berurutan untuk notifikasi yang sama (peristiwa ganda): yang kedua tidak membalas lagi.
        val server = QueueServer(listOf(ok()))
        val store = FakeStore(Fx.settings())
        run(server, store) { plain }
        val second = run(server, store) { plain }
        assertEquals(listOf<AutoReplyEngine.Outcome>(AutoReplyEngine.Outcome.Skipped(SkipReason.ALREADY_HANDLED)), second)
        assertEquals(1, server.requests.size)
        assertEquals(1, sender.sent.size)
        assertEquals(10 * MIN, store.settings.limits.minGapPerContactMs)
    }
}
