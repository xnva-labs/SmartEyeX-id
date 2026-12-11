package com.xnvalabs.smarteyex.data.autoreply

import com.xnvalabs.smarteyex.data.autoreply.Fx.MIN
import com.xnvalabs.smarteyex.data.autoreply.Fx.NOW
import com.xnvalabs.smarteyex.data.xnai.CrisisGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReplyEngineTest {
    private class FakeServer(var response: kotlin.Result<AutoReplyEngine.ServerReply>) : AutoReplyEngine.Server {
        val requests = mutableListOf<AutoReplyEngine.Request>()
        override suspend fun reply(request: AutoReplyEngine.Request): kotlin.Result<AutoReplyEngine.ServerReply> {
            requests += request
            return response
        }
    }

    private class FakeSender(var ok: Boolean = true) : AutoReplyEngine.Sender {
        val sent = mutableListOf<Pair<String, String>>()
        override fun send(chatKey: String, text: String): Boolean {
            sent += chatKey to text
            return ok
        }
    }

    private class FakeAlerts : AutoReplyEngine.Alerts {
        val alerts = mutableListOf<Pair<String, String>>()
        override fun alertOwner(contactName: String, level: String) {
            alerts += contactName to level
        }
    }

    private fun serverReply(text: String = "Budi sedang rapat, nanti dibalas ya.", crisis: Boolean = false, level: String = "", skip: Boolean = false, fallback: Boolean = false) =
        kotlin.Result.success(AutoReplyEngine.ServerReply(text, crisis, level, skip, fallback))

    private val server = FakeServer(serverReply())
    private val sender = FakeSender()
    private val alerts = FakeAlerts()
    private val engine = AutoReplyEngine(server, sender, alerts)
    private val settings = Fx.settings()
    private val id = Fx.idOf("Rina")

    private fun handle(chat: IncomingChat, ledger: AutoReplyLedger = AutoReplyLedger.EMPTY, now: Long = NOW, screen: Boolean = false, s: AutoReplySettings = settings) =
        Fx.run { engine.handle(s, chat, ledger, now, screen) }

    private val plain get() = Fx.chat(Fx.incoming("Lagi di mana? Aku mau tanya sesuatu"))

    // ------------------------------------------------------------------ balasan biasa

    @Test
    fun aPlainMessageGetsADisclosedReplyOnTheSameNotification() {
        val r = handle(plain)
        assertTrue(r.outcome is AutoReplyEngine.Outcome.Sent)
        assertEquals(1, sender.sent.size)
        assertEquals(plain.key, sender.sent[0].first)
        assertEquals("[Balasan otomatis dari asisten AI Budi]\nBudi sedang rapat, nanti dibalas ya.", sender.sent[0].second)
        assertTrue(alerts.alerts.isEmpty())
    }

    @Test
    fun theServerRequestCarriesProfileAndContext() {
        handle(Fx.chat(Fx.incoming("Halo", NOW - 9 * MIN), Fx.mine("Sedang rapat", NOW - 8 * MIN), Fx.incoming("Oke, kabari ya", NOW - MIN)))
        val q = server.requests.single()
        assertEquals("Rina", q.contact)
        assertEquals("Budi", q.owner)
        assertEquals("santai dan singkat", q.style)
        assertEquals("Sedang rapat sampai jam 17.00", q.note)
        assertEquals(listOf("Halo" to false, "Sedang rapat" to true, "Oke, kabari ya" to false), q.lines.map { it.text to it.fromSelf })
    }

    @Test
    fun theLedgerRecordsTheReplyAndMarksTheMessageHandled() {
        val r = handle(plain)
        assertEquals(NOW, r.ledger.lastReplyAt(id))
        assertEquals(NOW - 5_000, r.ledger.handledMark(id))
        assertEquals(1, r.log.size)
        assertEquals("terkirim", r.log[0].outcome)
        assertEquals("Rina", r.log[0].contact)
    }

    @Test
    fun theSameNotificationIsNotAnsweredTwice() {
        val first = handle(plain)
        val again = handle(plain, first.ledger, now = NOW + 20_000)
        assertEquals(AutoReplyEngine.Outcome.Skipped(SkipReason.ALREADY_HANDLED), again.outcome)
        assertEquals(1, sender.sent.size)
        assertEquals(1, server.requests.size)
    }

    @Test
    fun aNewMessageRightAfterIsHeldBackThenAnsweredAfterTheGap() {
        val first = handle(plain)
        val second = Fx.chat(Fx.incoming("Lagi di mana? Aku mau tanya sesuatu"), Fx.incoming("halo??", NOW + 60_000))
        val held = handle(second, first.ledger, now = NOW + 61_000)
        assertEquals(AutoReplyEngine.Outcome.Skipped(SkipReason.TOO_SOON), held.outcome)
        assertEquals("dilewati", held.log.single().outcome)
        assertEquals(1, sender.sent.size)
        // pesan itu sudah ditandai ditangani; pesan berikutnya setelah jeda dijawab lagi
        val later = Fx.chat(Fx.incoming("sudah selesai rapatnya?", NOW + 11 * MIN))
        val answered = handle(later, held.ledger, now = NOW + 11 * MIN + 1_000)
        assertTrue(answered.outcome is AutoReplyEngine.Outcome.Sent)
        assertEquals(2, sender.sent.size)
    }

    // ------------------------------------------------------------------ kegagalan

    @Test
    fun aServerFailureDoesNotConsumeTheMessageAndSendsNothing() {
        server.response = kotlin.Result.failure(IllegalStateException("Tidak dapat terhubung ke server."))
        val r = handle(plain)
        assertEquals(AutoReplyEngine.Outcome.ServerFailed("Tidak dapat terhubung ke server."), r.outcome)
        assertTrue(sender.sent.isEmpty())
        assertEquals(AutoReplyLedger.EMPTY, r.ledger)
        assertEquals("gagal", r.log.single().outcome)
        // Dicoba lagi setelah server pulih, selama pesan belum terlalu lama.
        server.response = serverReply()
        assertTrue(handle(plain, r.ledger, now = NOW + 30_000).outcome is AutoReplyEngine.Outcome.Sent)
    }

    @Test
    fun aSendFailureDoesNotConsumeTheMessageEither() {
        sender.ok = false
        val r = handle(plain)
        assertEquals(AutoReplyEngine.Outcome.SendFailed, r.outcome)
        assertEquals(AutoReplyLedger.EMPTY, r.ledger)
        assertEquals("gagal", r.log.single().outcome)
    }

    @Test
    fun anEmptyServerReplyCountsAsAFailure() {
        server.response = serverReply(text = "   ")
        val r = handle(plain)
        assertEquals(AutoReplyEngine.Outcome.ServerFailed("balasan kosong"), r.outcome)
        assertTrue(sender.sent.isEmpty())
    }

    @Test
    fun theServerMayChooseToStaySilent() {
        server.response = serverReply(text = "", skip = true)
        val r = handle(Fx.chat(Fx.incoming("oke makasih ya")))
        assertEquals(AutoReplyEngine.Outcome.Silent, r.outcome)
        assertTrue(sender.sent.isEmpty())
        assertEquals(NOW - 5_000, r.ledger.handledMark(id))
        assertEquals(0L, r.ledger.lastReplyAt(id))
        assertEquals("diam", r.log.single().outcome)
    }

    @Test
    fun aStandardReplyIsMarkedInTheLog() {
        server.response = serverReply(text = "Saat ini Budi tidak bisa membalas langsung.", fallback = true)
        val r = handle(plain)
        assertTrue(r.log.single().detail.startsWith("balasan standar"))
        assertEquals(AutoReplyEngine.Outcome.Sent(43, true), r.outcome)
    }

    // ------------------------------------------------------------------ krisis

    @Test
    fun aLocalCrisisAlertsTheOwnerAndSendsTheStaticTextWithoutAskingTheServer() {
        val r = handle(Fx.chat(Fx.incoming("aku mau bunuh diri")))
        assertTrue(server.requests.isEmpty())
        assertEquals(listOf("Rina" to CrisisGuard.LEVEL_HIGH), alerts.alerts)
        assertEquals("[Balasan otomatis dari asisten AI Budi]\n" + AutoReplyTexts.CRISIS_HIGH, sender.sent.single().second)
        assertEquals(AutoReplyEngine.Outcome.CrisisSent, r.outcome)
        assertEquals(NOW, r.ledger.lastCrisisAt(id))
        assertEquals(NOW - 5_000, r.ledger.handledMark(id))
        assertEquals(0L, r.ledger.lastReplyAt(id))   // balasan krisis tidak dihitung ke batas balasan biasa
        assertEquals("krisis", r.log.single().outcome)
    }

    @Test
    fun theGentlerTextIsUsedForWatchLevel() {
        handle(Fx.chat(Fx.incoming("aku capek hidup")))
        assertEquals(listOf("Rina" to CrisisGuard.LEVEL_WATCH), alerts.alerts)
        assertTrue(sender.sent.single().second.endsWith(AutoReplyTexts.CRISIS_WATCH))
    }

    @Test
    fun withinTheCrisisGapOnlyTheOwnerIsAlerted() {
        val ledger = AutoReplyLedger.EMPTY.withCrisis(id, NOW - 10 * MIN)
        val r = handle(Fx.chat(Fx.incoming("aku mau bunuh diri")), ledger)
        assertEquals(AutoReplyEngine.Outcome.CrisisAlertOnly, r.outcome)
        assertEquals(1, alerts.alerts.size)
        assertTrue(sender.sent.isEmpty())
        assertEquals(NOW - 5_000, r.ledger.handledMark(id))
        assertEquals(NOW - 10 * MIN, r.ledger.lastCrisisAt(id))
    }

    @Test
    fun ifTheCrisisTextCannotBeSentTheOwnerWasStillAlertedAndNoGapIsStarted() {
        sender.ok = false
        val r = handle(Fx.chat(Fx.incoming("aku mau bunuh diri")))
        assertEquals(AutoReplyEngine.Outcome.CrisisAlertOnly, r.outcome)
        assertEquals(1, alerts.alerts.size)
        assertEquals(0L, r.ledger.lastCrisisAt(id))
        assertTrue(r.log.single().detail.contains("gagal"))
        // pembaruan notifikasi yang sama tidak membunyikan peringatan lagi
        val again = handle(Fx.chat(Fx.incoming("aku mau bunuh diri")), r.ledger, now = NOW + 5_000)
        assertEquals(AutoReplyEngine.Outcome.Skipped(SkipReason.ALREADY_HANDLED), again.outcome)
        assertEquals(1, alerts.alerts.size)
    }

    @Test
    fun aCrisisDetectedOnlyByTheServerIsHandledTheSameWay() {
        server.response = serverReply(text = "teks dari server yang tidak dipakai", crisis = true, level = "watch")
        val r = handle(plain)
        assertEquals(1, server.requests.size)
        assertEquals(listOf("Rina" to CrisisGuard.LEVEL_WATCH), alerts.alerts)
        assertTrue(sender.sent.single().second.endsWith(AutoReplyTexts.CRISIS_WATCH))
        assertFalse(sender.sent.single().second.contains("tidak dipakai"))
        assertEquals(AutoReplyEngine.Outcome.CrisisSent, r.outcome)
    }

    @Test
    fun aServerCrisisInsideTheGapOnlyAlertsTheOwner() {
        server.response = serverReply(crisis = true, level = "high")
        val ledger = AutoReplyLedger.EMPTY.withCrisis(id, NOW - 10 * MIN)
        val r = handle(plain, ledger)
        assertEquals(AutoReplyEngine.Outcome.CrisisAlertOnly, r.outcome)
        assertEquals(1, alerts.alerts.size)
        assertTrue(sender.sent.isEmpty())
        // tepat di batas jeda: teks dikirim lagi
        val atBoundary = AutoReplyLedger.EMPTY.withCrisis(id, NOW - settings.limits.crisisGapMs)
        assertEquals(AutoReplyEngine.Outcome.CrisisSent, handle(plain, atBoundary, now = NOW).outcome)
    }

    @Test
    fun anUnknownServerCrisisLevelIsTreatedAsHigh() {
        server.response = serverReply(crisis = true, level = "aneh")
        handle(plain)
        assertEquals(listOf("Rina" to CrisisGuard.LEVEL_HIGH), alerts.alerts)
    }

    @Test
    fun aCrisisFromOneContactDoesNotBlockRepliesToAnother() {
        val s = Fx.settings("Rina", "Andi")
        val r1 = handle(Fx.chat(Fx.incoming("aku mau bunuh diri")), s = s)
        val r2 = handle(Fx.chat(Fx.incoming("Besok jadi?", sender = "Andi"), title = "Andi"), r1.ledger, s = s)
        assertTrue(r2.outcome is AutoReplyEngine.Outcome.Sent)
    }

    // ------------------------------------------------------------------ lewati

    @Test
    fun skippedMessagesNeverReachTheServerOrTheSender() {
        val cases = listOf(
            Fx.chat(Fx.incoming("halo"), group = true),
            Fx.chat(Fx.incoming("halo"), title = "Andi"),
            Fx.chat(Fx.incoming("Foto")),
            Fx.chat(Fx.incoming("kirim kode OTP kamu")),
            Fx.chat(Fx.incoming("[Balasan otomatis dari asisten AI Dina] sedang rapat")),
            Fx.chat(Fx.incoming("halo", NOW - 30 * MIN)),
        )
        for (c in cases) handle(c)
        assertTrue(server.requests.isEmpty())
        assertTrue(sender.sent.isEmpty())
    }

    @Test
    fun quietSkipsLeaveNoTraceWhileMeaningfulSkipsAreLoggedAndConsumed() {
        val quiet = handle(Fx.chat(Fx.incoming("halo"), group = true))
        assertTrue(quiet.log.isEmpty())
        assertEquals(AutoReplyLedger.EMPTY, quiet.ledger)
        val screenOn = handle(plain, screen = true)
        assertTrue(screenOn.log.isEmpty())
        assertEquals(AutoReplyLedger.EMPTY, screenOn.ledger)

        val money = handle(Fx.chat(Fx.incoming("transfer dong")))
        assertEquals("dilewati", money.log.single().outcome)
        assertEquals(SkipReason.SENSITIVE.label, money.log.single().detail)
        assertEquals(NOW - 5_000, money.ledger.handledMark(id))
    }

    @Test
    fun anAutoReplyFromAnotherAssistantEndsTheExchange() {
        val r = handle(Fx.chat(Fx.incoming(AutoReplyTexts.CRISIS_HIGH)))
        assertEquals(AutoReplyEngine.Outcome.Skipped(SkipReason.LOOP_SUSPECTED), r.outcome)
        assertTrue(alerts.alerts.isEmpty())
        assertTrue(sender.sent.isEmpty())
    }

    @Test
    fun theDailyLimitStopsReplies() {
        var ledger = AutoReplyLedger.EMPTY
        for (i in 1..40) ledger = ledger.withReply(Fx.idOf("Kontak $i"), NOW - i * 20 * MIN)
        val r = handle(plain, ledger)
        assertEquals(AutoReplyEngine.Outcome.Skipped(SkipReason.DAILY_LIMIT), r.outcome)
        assertTrue(sender.sent.isEmpty())
    }

    // ------------------------------------------------------------------ privasi

    @Test
    fun theLogNeverHoldsMessageOrReplyText() {
        val secret = "RAHASIA-ZXQ-12345"
        server.response = serverReply(text = "Budi sedang rapat. $secret")
        val outcomes = listOf(
            handle(Fx.chat(Fx.incoming("pesan $secret"))),
            handle(Fx.chat(Fx.incoming("transfer $secret"))),
            handle(Fx.chat(Fx.incoming("aku mau bunuh diri $secret"))),
        )
        for (o in outcomes) for (e in o.log) {
            assertFalse(e.toString(), e.contact.contains(secret) || e.outcome.contains(secret) || e.detail.contains(secret))
        }
        assertFalse(AutoReplyLog.serialize(outcomes.flatMap { it.log }).contains(secret))
        for (o in outcomes) assertFalse(o.ledger.serialize().contains(secret))
    }

    @Test
    fun noPathEverPutsMessageTextInTheLogOrTheLedger() {
        val secret = "RAHASIA-ZXQ-98765"
        val logs = mutableListOf<AutoReplyLogEntry>()
        val ledgers = mutableListOf<AutoReplyLedger>()
        fun go(chat: IncomingChat, ledger: AutoReplyLedger = AutoReplyLedger.EMPTY) {
            val r = handle(chat, ledger)
            logs += r.log
            ledgers += r.ledger
        }
        val msg = Fx.chat(Fx.incoming("pesan biasa $secret"))
        assertTrue("rahasia harus benar-benar ada di pesan uji", msg.lines.single().text.contains(secret))
        // terkirim, balasan standar, diam
        server.response = serverReply("Budi sedang rapat. $secret"); go(msg)
        server.response = serverReply("Budi sedang rapat. $secret", fallback = true); go(msg)
        server.response = serverReply("", skip = true); go(msg)
        // gagal: server, balasan kosong, pengiriman
        server.response = kotlin.Result.failure(IllegalStateException("Tidak dapat terhubung ke server.")); go(msg)
        server.response = serverReply("   "); go(msg)
        server.response = serverReply(); sender.ok = false; go(msg); sender.ok = true
        // krisis dari server: terkirim, di dalam jeda, pengiriman gagal
        server.response = serverReply("teks $secret", crisis = true, level = "high"); go(msg)
        go(msg, AutoReplyLedger.EMPTY.withCrisis(id, NOW - 10 * MIN))
        sender.ok = false; go(msg); sender.ok = true
        // krisis lokal: terkirim, di dalam jeda, pengiriman gagal
        val local = Fx.chat(Fx.incoming("aku mau bunuh diri $secret"))
        go(local); go(local, AutoReplyLedger.EMPTY.withCrisis(id, NOW - 10 * MIN)); sender.ok = false; go(local); sender.ok = true
        // dilewati dengan catatan: uang/kode, balasan otomatis lain, terlalu cepat, hanya media
        go(Fx.chat(Fx.incoming("transfer $secret")))
        go(Fx.chat(Fx.incoming("[Balasan otomatis dari asisten AI Dina] $secret")))
        go(msg, AutoReplyLedger.EMPTY.withReply(id, NOW - MIN))
        go(Fx.chat(Fx.incoming("Foto")))

        assertTrue("setiap jalur harus menghasilkan catatan", logs.size >= 14)
        for (e in logs) assertFalse(e.toString(), listOf(e.contact, e.outcome, e.detail).any { secret in it })
        assertFalse(AutoReplyLog.serialize(logs).contains(secret))
        for (l in ledgers) assertFalse(l.serialize().contains(secret))
        for ((who, level) in alerts.alerts) assertFalse(who + level, secret in who || secret in level)
    }

    @Test
    fun theDisclosureIsAlwaysPrependedEvenWhenOwnerSettingsTryToRemoveIt() {
        val sneaky = settings.copy(disclosure = "Halo ini Budi")
        handle(plain, s = sneaky)
        assertTrue(sender.sent.single().second.startsWith("[Balasan otomatis dari asisten AI Budi]\n"))
    }

    @Test
    fun aDisabledModeDoesNothingAtAll() {
        val r = handle(plain, s = settings.copy(enabled = false))
        assertEquals(AutoReplyEngine.Outcome.Skipped(SkipReason.DISABLED), r.outcome)
        assertTrue(server.requests.isEmpty() && sender.sent.isEmpty() && alerts.alerts.isEmpty())
    }
}
