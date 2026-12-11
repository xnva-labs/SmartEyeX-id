package com.xnvalabs.smarteyex.data.autoreply

import com.xnvalabs.smarteyex.data.autoreply.Fx.MIN
import com.xnvalabs.smarteyex.data.autoreply.Fx.NOW
import com.xnvalabs.smarteyex.data.xnai.CrisisGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReplyPolicyTest {
    private fun decide(
        chat: IncomingChat,
        settings: AutoReplySettings = Fx.settings(),
        ledger: AutoReplyLedger = AutoReplyLedger.EMPTY,
        screen: Boolean = false,
    ): Decision = AutoReplyPolicy.decide(settings, chat, ledger, NOW, screen)

    private fun skip(d: Decision): SkipReason = (d as? Decision.Skip ?: throw AssertionError("bukan Skip: $d")).reason

    private val plain get() = Fx.chat(Fx.incoming("Lagi di mana? Aku mau tanya sesuatu"))

    // ------------------------------------------------------------------ jalur biasa

    @Test
    fun repliesToAPlainMessageFromAChosenContact() {
        val d = decide(plain) as Decision.Reply
        assertEquals("Rina", d.target.contactName)
        assertEquals(NOW - 5_000, d.target.markAtMs)
        assertEquals(plain.key, d.target.chatKey)
        assertEquals(Fx.idOf("Rina"), d.target.contactId)
        assertEquals(listOf("Lagi di mana? Aku mau tanya sesuatu"), d.target.context.map { it.text })
    }

    @Test
    fun businessWhatsAppIsSupportedToo() {
        assertTrue(decide(Fx.chat(Fx.incoming("halo"), pkg = "com.whatsapp.w4b")) is Decision.Reply)
    }

    @Test
    fun contextKeepsTheLastSixLinesTruncatedAndInOrder() {
        val lines = (1..9).map { Fx.incoming("pesan-$it " + "x".repeat(700), NOW - (20 - it) * 1_000L) }
        val d = decide(Fx.chat(*lines.toTypedArray())) as Decision.Reply
        assertEquals(6, d.target.context.size)
        assertTrue(d.target.context.first().text.startsWith("pesan-4"))
        assertTrue(d.target.context.last().text.startsWith("pesan-9"))
        assertTrue(d.target.context.all { it.text.length <= 600 })
    }

    @Test
    fun ownerLinesStayInTheContextWithTheirFlag() {
        val d = decide(Fx.chat(Fx.incoming("a", NOW - 9 * MIN), Fx.mine("balasan asisten", NOW - 8 * MIN), Fx.incoming("b", NOW - 2 * MIN))) as Decision.Reply
        assertEquals(listOf(false, true, false), d.target.context.map { it.fromSelf })
    }

    // ------------------------------------------------------------------ syarat dasar

    @Test
    fun disabledOrNotAcknowledgedDoesNothing() {
        assertEquals(SkipReason.DISABLED, skip(decide(plain, Fx.settings().copy(enabled = false))))
        assertEquals(SkipReason.DISABLED, skip(decide(plain, Fx.settings().copy(acknowledged = false))))
    }

    @Test
    fun expiredModeDoesNothing() {
        assertEquals(SkipReason.EXPIRED, skip(decide(plain, Fx.settings().copy(expiresAtMs = NOW - 1))))
        assertTrue(decide(plain, Fx.settings().copy(expiresAtMs = NOW + 1)) is Decision.Reply)
    }

    @Test
    fun unsupportedAppsSummariesAndGroupsAreSkipped() {
        assertEquals(SkipReason.UNSUPPORTED_APP, skip(decide(Fx.chat(Fx.incoming("halo"), pkg = "org.telegram.messenger"))))
        assertEquals(SkipReason.SUMMARY, skip(decide(Fx.chat(Fx.incoming("halo"), summary = true))))
        assertEquals(SkipReason.GROUP, skip(decide(Fx.chat(Fx.incoming("halo"), group = true))))
    }

    @Test
    fun noMessageOrOwnLastMessageIsSkipped() {
        assertEquals(SkipReason.NO_MESSAGE, skip(decide(Fx.chat())))
        assertEquals(SkipReason.NO_MESSAGE, skip(decide(Fx.chat(ChatLine("Rina", "  ", NOW, false)))))
        assertEquals(SkipReason.SELF_MESSAGE, skip(decide(Fx.chat(Fx.incoming("halo", NOW - 2 * MIN), Fx.mine("sudah dibalas", NOW - MIN)))))
    }

    @Test
    fun onlyChosenContactsAreAnswered() {
        assertEquals(SkipReason.NOT_ALLOWED, skip(decide(Fx.chat(Fx.incoming("halo"), title = "Andi"))))
        assertEquals(SkipReason.NOT_ALLOWED, skip(decide(Fx.chat(Fx.incoming("halo"), title = "  "))))
        assertEquals(SkipReason.NOT_ALLOWED, skip(decide(Fx.chat(Fx.incoming("halo"), title = "+62 812-3456-7890"))))
    }

    @Test
    fun savedContactsModeAnswersNamesButNotUnsavedNumbers() {
        val s = Fx.settings().copy(allowSavedContacts = true)
        assertTrue(decide(Fx.chat(Fx.incoming("halo"), title = "Andi"), s) is Decision.Reply)
        assertEquals(SkipReason.NOT_ALLOWED, skip(decide(Fx.chat(Fx.incoming("halo"), title = "+62 812-3456-7890"), s)))
    }

    @Test
    fun titleWithUnreadCountStillMatches() {
        assertTrue(decide(Fx.chat(Fx.incoming("halo"), title = "Rina (3 pesan)")) is Decision.Reply)
    }

    @Test
    fun screenOnIsSkippedWithoutConsumingTheMessage() {
        val r = skip(decide(plain, screen = true))
        assertEquals(SkipReason.SCREEN_ON, r)
        assertFalse(r.consumes)
        assertFalse(r.logged)
        assertTrue(decide(plain, Fx.settings().copy(onlyWhenScreenOff = false), screen = true) is Decision.Reply)
    }

    // ------------------------------------------------------------------ usia dan duplikat

    @Test
    fun oldMessagesAreNotAnswered() {
        assertEquals(SkipReason.TOO_OLD, skip(decide(Fx.chat(Fx.incoming("halo", NOW - 11 * MIN)))))
        assertTrue(decide(Fx.chat(Fx.incoming("halo", NOW - 10 * MIN))) is Decision.Reply)
    }

    @Test
    fun alreadyHandledMessagesAreNotAnsweredTwice() {
        val chat = Fx.chat(Fx.incoming("halo", NOW - 3 * MIN))
        val ledger = AutoReplyLedger.EMPTY.withHandled(Fx.idOf("Rina"), NOW - 3 * MIN)
        assertEquals(SkipReason.ALREADY_HANDLED, skip(decide(chat, ledger = ledger)))
        val newer = Fx.chat(Fx.incoming("halo", NOW - 3 * MIN), Fx.incoming("masih di situ?", NOW - MIN))
        assertTrue(decide(newer, ledger = ledger) is Decision.Reply)
    }

    @Test
    fun timeFallsBackToThePostedTimeWhenLinesHaveNone() {
        val chat = Fx.chat(Fx.incoming("halo", 0), posted = NOW - 30 * MIN)
        assertEquals(SkipReason.TOO_OLD, skip(decide(chat)))
        assertEquals(NOW - MIN, (decide(Fx.chat(Fx.incoming("halo", 0), posted = NOW - MIN)) as Decision.Reply).target.markAtMs)
    }

    // ------------------------------------------------------------------ isi pesan

    @Test
    fun mediaOnlyMessagesAreConsumedAndLogged() {
        val r = skip(decide(Fx.chat(Fx.incoming("📷 Photo"), Fx.incoming("Pesan suara"))))
        assertEquals(SkipReason.MEDIA_ONLY, r)
        assertTrue(r.consumes)
        assertTrue(r.logged)
    }

    @Test
    fun textBeforeMediaStillGetsAnAnswer() {
        assertTrue(decide(Fx.chat(Fx.incoming("Lihat ini ya", NOW - 9_000), Fx.incoming("📷 Photo", NOW - 5_000))) is Decision.Reply)
    }

    @Test
    fun codeAndMoneyTopicsAreNotEngaged() {
        for (t in listOf("tolong kirim kode OTP kamu", "transfer dong 500rb", "minta password wifi")) {
            val r = skip(decide(Fx.chat(Fx.incoming(t))))
            assertEquals(t, SkipReason.SENSITIVE, r)
            assertTrue(r.consumes && r.logged)
        }
    }

    @Test
    fun anotherAutoReplyIsNeverAnswered() {
        val r = skip(decide(Fx.chat(Fx.incoming("[Balasan otomatis dari asisten AI Dina] Dina sedang rapat."))))
        assertEquals(SkipReason.LOOP_SUSPECTED, r)
        assertTrue(r.consumes && r.logged)
    }

    // ------------------------------------------------------------------ krisis

    @Test
    fun highCrisisMessageIsHandledAsCrisisWithTheOwnerAlerted() {
        val d = decide(Fx.chat(Fx.incoming("aku mau bunuh diri"))) as Decision.Crisis
        assertEquals(CrisisGuard.LEVEL_HIGH, d.level)
        assertTrue(d.sendText)
        assertEquals("Rina", d.target.contactName)
    }

    @Test
    fun watchLevelIsDetectedToo() {
        val d = decide(Fx.chat(Fx.incoming("aku capek hidup"))) as Decision.Crisis
        assertEquals(CrisisGuard.LEVEL_WATCH, d.level)
    }

    @Test
    fun theHighestLevelAmongUnansweredLinesWins() {
        val d = decide(Fx.chat(Fx.incoming("aku capek hidup", NOW - 9_000), Fx.incoming("aku mau bunuh diri", NOW - 5_000))) as Decision.Crisis
        assertEquals(CrisisGuard.LEVEL_HIGH, d.level)
    }

    @Test
    fun crisisIsFoundEvenWhenLaterMessagesPushItOutOfTheBurstWindow() {
        val lines = listOf("aku mau bunuh diri", "halo?", "kok diem", "woi", "bales dong").mapIndexed { i, t -> Fx.incoming(t, NOW - (10 - i) * 1_000L) }
        assertTrue(decide(Fx.chat(*lines.toTypedArray())) is Decision.Crisis)
    }

    @Test
    fun anAnsweredCrisisLineDoesNotRetrigger() {
        val chat = Fx.chat(Fx.incoming("aku mau bunuh diri", NOW - 9 * MIN), Fx.mine(AutoReplyTexts.CRISIS_HIGH, NOW - 8 * MIN), Fx.incoming("makasih ya", NOW - MIN))
        assertTrue(decide(chat) is Decision.Reply)
    }

    @Test
    fun crisisBypassesReplyLimits() {
        val id = Fx.idOf("Rina")
        val tooSoon = AutoReplyLedger.EMPTY.withReply(id, NOW - MIN)
        assertTrue(decide(Fx.chat(Fx.incoming("aku mau bunuh diri")), ledger = tooSoon) is Decision.Crisis)
        var full = AutoReplyLedger.EMPTY
        for (i in 1..40) full = full.withReply(Fx.idOf("Kontak $i"), NOW - i * MIN)
        assertTrue(decide(Fx.chat(Fx.incoming("aku mau bunuh diri")), ledger = full) is Decision.Crisis)
        val hourly = AutoReplyLedger.EMPTY.withReply(id, NOW - 50 * MIN).withReply(id, NOW - 40 * MIN).withReply(id, NOW - 30 * MIN)
        assertTrue(decide(Fx.chat(Fx.incoming("aku mau bunuh diri")), ledger = hourly) is Decision.Crisis)
    }

    @Test
    fun crisisBeatsTheMoneyFilter() {
        assertTrue(decide(Fx.chat(Fx.incoming("aku mau bunuh diri, utangku banyak dan tidak bisa bayar"))) is Decision.Crisis)
    }

    @Test
    fun crisisTextIsSentOnlyAfterTheCrisisGap() {
        val id = Fx.idOf("Rina")
        val recent = AutoReplyLedger.EMPTY.withCrisis(id, NOW - 10 * MIN)
        val d1 = decide(Fx.chat(Fx.incoming("aku mau bunuh diri")), ledger = recent) as Decision.Crisis
        assertFalse(d1.sendText)
        val old = AutoReplyLedger.EMPTY.withCrisis(id, NOW - 31 * MIN)
        val d2 = decide(Fx.chat(Fx.incoming("aku mau bunuh diri")), ledger = old) as Decision.Crisis
        assertTrue(d2.sendText)
    }

    @Test
    fun theCrisisGapBoundaryIsInclusive() {
        val id = Fx.idOf("Rina")
        val gap = Fx.settings().limits.crisisGapMs
        assertEquals(30 * MIN, gap)
        val exactly = AutoReplyLedger.EMPTY.withCrisis(id, NOW - gap)
        assertTrue((decide(Fx.chat(Fx.incoming("aku mau bunuh diri")), ledger = exactly) as Decision.Crisis).sendText)
        val justInside = AutoReplyLedger.EMPTY.withCrisis(id, NOW - gap + 1)
        assertFalse((decide(Fx.chat(Fx.incoming("aku mau bunuh diri")), ledger = justInside) as Decision.Crisis).sendText)
        assertTrue(AutoReplyPolicy.crisisTextDue(AutoReplyLedger.EMPTY, id, NOW, Fx.settings().limits))
        assertTrue(AutoReplyPolicy.crisisTextDue(exactly, id, NOW, Fx.settings().limits))
        assertFalse(AutoReplyPolicy.crisisTextDue(justInside, id, NOW, Fx.settings().limits))
    }

    @Test
    fun anotherAssistantsCrisisTextDoesNotStartALoop() {
        // Dua ponsel dengan fitur ini saling menulis teks krisis; tanpa pengaman keduanya berbalas tanpa henti.
        for (text in listOf(AutoReplyTexts.CRISIS_HIGH, AutoReplyTexts.CRISIS_WATCH, "[Balasan otomatis dari asisten AI Dina]\n" + AutoReplyTexts.CRISIS_HIGH)) {
            assertEquals(SkipReason.LOOP_SUSPECTED, skip(decide(Fx.chat(Fx.incoming(text)))))
        }
    }

    @Test
    fun crisisStillRespectsTheBasicConditions() {
        val crisis = Fx.chat(Fx.incoming("aku mau bunuh diri"))
        assertEquals(SkipReason.DISABLED, skip(decide(crisis, Fx.settings().copy(enabled = false))))
        assertEquals(SkipReason.NOT_ALLOWED, skip(decide(Fx.chat(Fx.incoming("aku mau bunuh diri"), title = "Andi"))))
        assertEquals(SkipReason.GROUP, skip(decide(Fx.chat(Fx.incoming("aku mau bunuh diri"), group = true))))
        assertEquals(SkipReason.SCREEN_ON, skip(decide(crisis, screen = true)))
    }

    // ------------------------------------------------------------------ batas

    @Test
    fun aSecondReplyWithinTheGapIsHeldBack() {
        val id = Fx.idOf("Rina")
        val ledger = AutoReplyLedger.EMPTY.withReply(id, NOW - 9 * MIN)
        val r = skip(decide(plain, ledger = ledger))
        assertEquals(SkipReason.TOO_SOON, r)
        assertTrue(r.consumes && r.logged)
        assertTrue(decide(plain, ledger = AutoReplyLedger.EMPTY.withReply(id, NOW - 10 * MIN)) is Decision.Reply)
    }

    @Test
    fun theHourlyLimitPerContactApplies() {
        val id = Fx.idOf("Rina")
        val ledger = AutoReplyLedger.EMPTY.withReply(id, NOW - 55 * MIN).withReply(id, NOW - 40 * MIN).withReply(id, NOW - 25 * MIN)
        assertEquals(SkipReason.CONTACT_LIMIT, skip(decide(plain, ledger = ledger)))
        val older = AutoReplyLedger.EMPTY.withReply(id, NOW - 75 * MIN).withReply(id, NOW - 65 * MIN).withReply(id, NOW - 61 * MIN)
        assertTrue(decide(plain, ledger = older) is Decision.Reply)
    }

    @Test
    fun theDailyLimitCoversAllContacts() {
        var ledger = AutoReplyLedger.EMPTY
        for (i in 1..40) ledger = ledger.withReply(Fx.idOf("Kontak $i"), NOW - i * 20 * MIN)
        assertEquals(SkipReason.DAILY_LIMIT, skip(decide(plain, ledger = ledger)))
        val under = AutoReplyLedger.EMPTY.let { l -> (1..39).fold(l) { acc, i -> acc.withReply(Fx.idOf("Kontak $i"), NOW - i * 20 * MIN) } }
        assertTrue(decide(plain, ledger = under) is Decision.Reply)
    }

    @Test
    fun limitsCanBeTightenedInSettings() {
        val s = Fx.settings().copy(limits = AutoReplyLimits(maxPerDay = 1))
        val ledger = AutoReplyLedger.EMPTY.withReply(Fx.idOf("Andi"), NOW - 2 * 60 * MIN)
        assertEquals(SkipReason.DAILY_LIMIT, skip(decide(plain, s, ledger)))
    }

    // ------------------------------------------------------------------ bentuk alasan

    @Test
    fun everyReasonHasALabelAndOnlyLoggedReasonsConsume() {
        for (r in SkipReason.values()) {
            assertTrue(r.name, r.label.isNotBlank())
            if (r.logged) assertTrue("${r.name}: yang dicatat harus menandai pesan ditangani", r.consumes)
        }
        assertEquals(setOf(SkipReason.MEDIA_ONLY, SkipReason.SENSITIVE, SkipReason.LOOP_SUSPECTED, SkipReason.TOO_SOON, SkipReason.CONTACT_LIMIT, SkipReason.DAILY_LIMIT),
            SkipReason.values().filter { it.consumes }.toSet())
    }

    @Test
    fun crisisLevelOfTextsPicksTheHighest() {
        assertEquals(CrisisGuard.LEVEL_NONE, AutoReplyPolicy.crisisLevel(listOf("halo", "lagi apa")))
        assertEquals(CrisisGuard.LEVEL_WATCH, AutoReplyPolicy.crisisLevel(listOf("halo", "aku capek hidup")))
        assertEquals(CrisisGuard.LEVEL_HIGH, AutoReplyPolicy.crisisLevel(listOf("aku capek hidup", "aku mau bunuh diri", "halo")))
        assertEquals(CrisisGuard.LEVEL_NONE, AutoReplyPolicy.crisisLevel(emptyList()))
    }
}
