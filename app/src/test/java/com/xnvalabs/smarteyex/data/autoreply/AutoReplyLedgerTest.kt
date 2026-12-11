package com.xnvalabs.smarteyex.data.autoreply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReplyLedgerTest {
    private val now = Fx.NOW
    private val hour = 60 * Fx.MIN
    private val a = Fx.idOf("Rina")
    private val b = Fx.idOf("Andi")

    @Test
    fun contactIdIsStableHashedAndHidesTheName() {
        assertEquals(a, AutoReplyLedger.contactId("com.whatsapp", "rina"))
        assertEquals(16, a.length)
        assertTrue(a.all { it in "0123456789abcdef" })
        assertFalse(a.contains("rina"))
        assertNotEquals(a, b)
        assertNotEquals(a, AutoReplyLedger.contactId("com.whatsapp.w4b", "rina"))
    }

    @Test
    fun emptyLedgerKnowsNothing() {
        val l = AutoReplyLedger.EMPTY
        assertEquals(0L, l.lastReplyAt(a))
        assertEquals(0, l.repliesSince(a, 0))
        assertEquals(0, l.totalSince(0))
        assertEquals(0L, l.handledMark(a))
        assertEquals(0L, l.lastCrisisAt(a))
    }

    @Test
    fun repliesAreCountedPerContactAndInTotal() {
        val l = AutoReplyLedger.EMPTY.withReply(a, now - 90 * Fx.MIN).withReply(a, now - 30 * Fx.MIN).withReply(b, now - 5 * Fx.MIN)
        assertEquals(now - 30 * Fx.MIN, l.lastReplyAt(a))
        assertEquals(1, l.repliesSince(a, now - hour))
        assertEquals(2, l.repliesSince(a, now - 2 * hour))
        assertEquals(1, l.repliesSince(b, now - hour))
        assertEquals(2, l.totalSince(now - hour))
        assertEquals(3, l.totalSince(now - 2 * hour))
    }

    @Test
    fun handledMarkNeverGoesBackwards() {
        val l = AutoReplyLedger.EMPTY.withHandled(a, 500).withHandled(a, 300)
        assertEquals(500L, l.handledMark(a))
        assertEquals(700L, l.withHandled(a, 700).handledMark(a))
        assertEquals(0L, l.handledMark(b))
        assertTrue(l === l.withHandled(a, 400))
    }

    @Test
    fun crisisTimeIsPerContact() {
        val l = AutoReplyLedger.EMPTY.withCrisis(a, now)
        assertEquals(now, l.lastCrisisAt(a))
        assertEquals(0L, l.lastCrisisAt(b))
    }

    @Test
    fun theLedgerIsImmutable() {
        val base = AutoReplyLedger.EMPTY
        val changed = base.withReply(a, now).withHandled(a, now).withCrisis(a, now)
        assertEquals(AutoReplyLedger.EMPTY, base)
        assertNotEquals(base, changed)
    }

    @Test
    fun pruningDropsOldRepliesAndCrisisButKeepsHandledMarksForAWeek() {
        val day = AutoReplyLedger.DAY_MS
        val l = AutoReplyLedger.EMPTY
            .withReply(a, now - 25 * hour).withReply(a, now - hour).withReply(b, now - 30 * hour)
            .withCrisis(a, now - 26 * hour).withCrisis(b, now - hour)
            .withHandled(a, now - 3 * day).withHandled(b, now - 8 * day)
            .pruned(now)
        assertEquals(1, l.repliesSince(a, 0))
        assertEquals(0, l.repliesSince(b, 0))
        assertEquals(0L, l.lastCrisisAt(a))
        assertEquals(now - hour, l.lastCrisisAt(b))
        assertEquals(now - 3 * day, l.handledMark(a))
        assertEquals(0L, l.handledMark(b))
    }

    @Test
    fun replyTimesPerContactAreCapped() {
        var l = AutoReplyLedger.EMPTY
        for (i in 1..100) l = l.withReply(a, now - i)
        assertTrue(l.repliesSince(a, 0) <= 60)
    }

    @Test
    fun contactsAreCappedKeepingTheMostRecent() {
        var l = AutoReplyLedger.EMPTY
        for (i in 1..260) l = l.withHandled("%016x".format(i), now + i)
        val pruned = l.pruned(now + 300)
        assertEquals(0L, pruned.handledMark("%016x".format(1)))
        assertEquals(now + 260, pruned.handledMark("%016x".format(260)))
    }

    @Test
    fun serializeParseRoundTrips() {
        val l = AutoReplyLedger.EMPTY.withReply(a, 1_000).withReply(a, 2_000).withReply(b, 3_000).withHandled(a, 4_000).withCrisis(b, 5_000)
        val back = AutoReplyLedger.parse(l.serialize())
        assertEquals(l, back)
        assertEquals(2_000L, back.lastReplyAt(a))
        assertEquals(4_000L, back.handledMark(a))
        assertEquals(5_000L, back.lastCrisisAt(b))
    }

    @Test
    fun serializedFormHoldsNoNames() {
        val text = AutoReplyLedger.EMPTY.withReply(Fx.idOf("Rina"), 1_000).serialize()
        assertFalse(text.lowercase().contains("rina"))
        assertFalse(text.contains("whatsapp"))
    }

    @Test
    fun parseToleratesGarbage() {
        assertEquals(AutoReplyLedger.EMPTY, AutoReplyLedger.parse(null))
        assertEquals(AutoReplyLedger.EMPTY, AutoReplyLedger.parse("   "))
        val junk = "X|zz|1\nR|nothex!!|5\nR|$a|abc\nH|$a|-5\nC|$a|\nbukan|baris\nR|$a|1000,xx,2000"
        val l = AutoReplyLedger.parse(junk)
        assertEquals(2_000L, l.lastReplyAt(a))
        assertEquals(0L, l.handledMark(a))
        assertEquals(0L, l.lastCrisisAt(a))
    }
}
