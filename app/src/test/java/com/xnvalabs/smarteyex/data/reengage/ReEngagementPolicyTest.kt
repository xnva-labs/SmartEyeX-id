package com.xnvalabs.smarteyex.data.reengage

import com.xnvalabs.smarteyex.data.reengage.ReEngagementPolicy.Decision
import com.xnvalabs.smarteyex.data.reengage.ReEngagementPolicy.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReEngagementPolicyTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val day = 24L * 60 * 60 * 1000

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0): Long =
        Calendar.getInstance(utc).apply { clear(); set(y, m - 1, d, h, min, 0) }.timeInMillis

    private val now = at(2026, 11, 10, 18, 30)
    private val base = State(enabled = true, lastOpenAt = now - 4 * day, sentAt = emptyList(), lastCrisisAt = 0L, consecutiveIgnored = 0)

    private fun decide(s: State = base, t: Long = now) = ReEngagementPolicy.decide(t, s, utc)

    @Test fun sendsAfterThreeInactiveDays() = assertEquals(Decision.SEND, decide())

    @Test fun doesNotSendWhenDisabled() = assertEquals(Decision.DISABLED, decide(base.copy(enabled = false)))

    @Test fun doesNotSendBeforeFirstOpen() = assertEquals(Decision.NEVER_OPENED, decide(base.copy(lastOpenAt = 0L)))

    @Test fun doesNotSendWhileRecentlyActive() {
        assertEquals(Decision.RECENT_ACTIVITY, decide(base.copy(lastOpenAt = now - 2 * day)))
        assertEquals(Decision.SEND, decide(base.copy(lastOpenAt = now - 3 * day)))
    }

    @Test fun neverSendsInQuietHours() {
        assertEquals(Decision.QUIET_HOURS, decide(t = at(2026, 11, 10, 22, 0)))
        assertEquals(Decision.QUIET_HOURS, decide(t = at(2026, 11, 10, 23, 59)))
        assertEquals(Decision.QUIET_HOURS, decide(t = at(2026, 11, 11, 3, 0)))
        assertEquals(Decision.QUIET_HOURS, decide(t = at(2026, 11, 11, 6, 59)))
        assertEquals(Decision.SEND, decide(t = at(2026, 11, 11, 7, 0)))
        assertEquals(Decision.SEND, decide(t = at(2026, 11, 10, 21, 59)))
    }

    @Test fun atMostOnePerDay() {
        assertEquals(Decision.DAILY_LIMIT, decide(base.copy(sentAt = listOf(at(2026, 11, 10, 9, 0)))))
        assertEquals(Decision.SEND, decide(base.copy(sentAt = listOf(at(2026, 11, 9, 18, 30)))))
    }

    @Test fun atMostThreePerWeek() {
        val three = listOf(at(2026, 11, 4, 18, 30), at(2026, 11, 6, 18, 30), at(2026, 11, 8, 18, 30))
        assertEquals(Decision.WEEKLY_LIMIT, decide(base.copy(sentAt = three)))
        val old = listOf(at(2026, 11, 1, 18, 30), at(2026, 11, 2, 18, 30), at(2026, 11, 3, 18, 30))
        assertEquals(Decision.SEND, decide(base.copy(sentAt = old)))
    }

    @Test fun stopsAfterThreeIgnoredMessages() {
        assertEquals(Decision.TOO_MANY_IGNORED, decide(base.copy(consecutiveIgnored = 3)))
        assertEquals(Decision.SEND, decide(base.copy(consecutiveIgnored = 2)))
    }

    @Test fun staysSilentForTwoWeeksAfterACrisisSignal() {
        assertEquals(Decision.CRISIS_COOLDOWN, decide(base.copy(lastCrisisAt = now - 13 * day)))
        assertEquals(Decision.SEND, decide(base.copy(lastCrisisAt = now - 15 * day)))
    }

    @Test fun nextCheckIsTheNextHalfPastSix() {
        assertEquals(at(2026, 11, 10, 18, 30), ReEngagementPolicy.nextCheck(at(2026, 11, 10, 9, 0), utc))
        assertEquals(at(2026, 11, 11, 18, 30), ReEngagementPolicy.nextCheck(at(2026, 11, 10, 18, 30), utc))
        assertEquals(at(2026, 11, 11, 18, 30), ReEngagementPolicy.nextCheck(at(2026, 11, 10, 23, 0), utc))
    }

    @Test fun templatesAreGentleAndNeverGuiltOrRomance() {
        val banned = listOf("kecewa", "sedih", "ninggalin", "tega", "sayang", "cinta", "pacar", "nyesel", "kenapa kamu nggak", "kok nggak", "terakhir kali", "jahat")
        for (t in ReEngagementPolicy.TEMPLATES) {
            assertTrue(t, t.length <= 120)
            for (b in banned) assertFalse("$t / $b", t.lowercase().contains(b))
        }
        assertTrue(ReEngagementPolicy.TEMPLATES.size >= 5)
    }

    @Test fun templateRotationWrapsAndHandlesNegative() {
        assertEquals(ReEngagementPolicy.TEMPLATES[0], ReEngagementPolicy.template(ReEngagementPolicy.TEMPLATES.size))
        assertTrue(ReEngagementPolicy.template(-1) in ReEngagementPolicy.TEMPLATES)
    }
}
