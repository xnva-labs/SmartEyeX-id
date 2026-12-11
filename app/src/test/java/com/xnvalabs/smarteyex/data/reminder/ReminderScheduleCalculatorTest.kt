package com.xnvalabs.smarteyex.data.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReminderScheduleCalculatorTest {
    private val utc = TimeZone.getTimeZone("UTC")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(utc).apply {
            set(year, month - 1, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun parts(epoch: Long): List<Int> = Calendar.getInstance(utc).apply { timeInMillis = epoch }.let {
        listOf(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH), it.get(Calendar.HOUR_OF_DAY), it.get(Calendar.MINUTE))
    }

    @Test fun dailyMovesToTomorrowWhenTodaysTimePassed() {
        val next = ReminderScheduleCalculator.nextDaily(at(2026, 11, 5, 10, 30), 10, 0, utc)
        assertEquals(listOf(2026, 11, 6, 10, 0), parts(next))
    }

    @Test fun oneOffKeepsOriginalDueDate() {
        val due = at(2026, 11, 6, 7, 0)
        assertEquals(due, ReminderScheduleCalculator.nextOccurrence(at(2026, 11, 5, 8, 0), 7, 0, "none", due, utc))
    }

    @Test fun weeklyUsesAnchorWeekdayAndAdvancesAfterFireTime() {
        val anchorMonday = at(2026, 11, 2, 8, 0)
        val next = ReminderScheduleCalculator.nextOccurrence(at(2026, 11, 2, 8, 1), 8, 0, "weekly", anchorMonday, utc)
        assertEquals(listOf(2026, 11, 9, 8, 0), parts(next))
    }

    @Test fun monthlyClampsDayThirtyOneToLastDayOfShortMonth() {
        val anchor = at(2026, 10, 31, 9, 0)
        val next = ReminderScheduleCalculator.nextOccurrence(at(2026, 11, 1, 8, 0), 9, 0, "monthly", anchor, utc)
        assertEquals(listOf(2026, 11, 30, 9, 0), parts(next))
    }

    @Test fun invalidInputIsRejected() {
        var rejected = false
        try { ReminderScheduleCalculator.nextDaily(at(2026, 11, 5, 8, 0), 24, 0, utc) }
        catch (_: IllegalArgumentException) { rejected = true }
        assertTrue(rejected)
    }

    // ---- Lead time (rencana v2, 1.4 / E6) ----

    @Test fun leadZeroMatchesNextOccurrence() {
        val now = at(2026, 11, 5, 10, 30)
        val p = ReminderScheduleCalculator.plan(now, 10, 0, "daily", 0L, 0, utc)
        assertEquals(at(2026, 11, 6, 10, 0), p.triggerAt)
        assertEquals(p.triggerAt, p.eventAt)
    }

    @Test fun dailyHMinusOneRemindsTheDayBefore() {
        val now = at(2026, 11, 5, 6, 0)
        val p = ReminderScheduleCalculator.plan(now, 7, 0, "daily", 0L, 1440, utc)
        assertEquals(listOf(2026, 11, 6, 7, 0), parts(p.eventAt))
        assertEquals(listOf(2026, 11, 5, 7, 0), parts(p.triggerAt))
    }

    @Test fun dailyHMinusOneSkipsAnEventWhoseHeadsUpAlreadyPassed() {
        val now = at(2026, 11, 5, 8, 0)
        val p = ReminderScheduleCalculator.plan(now, 7, 0, "daily", 0L, 1440, utc)
        assertEquals(listOf(2026, 11, 7, 7, 0), parts(p.eventAt))
        assertEquals(listOf(2026, 11, 6, 7, 0), parts(p.triggerAt))
        assertTrue(p.triggerAt > now)
    }

    @Test fun oneOffWithPassedHeadsUpFiresAtEventTime() {
        val now = at(2026, 11, 5, 10, 0)
        val event = at(2026, 11, 5, 15, 0)
        val p = ReminderScheduleCalculator.plan(now, 15, 0, "none", event, 1440, utc)
        assertEquals(event, p.triggerAt)
        assertEquals(event, p.eventAt)
    }

    @Test fun oneOffInThreeDaysFiresTheDayBefore() {
        val now = at(2026, 11, 5, 10, 0)
        val event = at(2026, 11, 8, 9, 0)
        val p = ReminderScheduleCalculator.plan(now, 9, 0, "none", event, 1440, utc)
        assertEquals(listOf(2026, 11, 7, 9, 0), parts(p.triggerAt))
        assertEquals(event, p.eventAt)
    }

    @Test fun oneOffInThePastFallsBackToAlmostNow() {
        val now = at(2026, 11, 5, 10, 0)
        val p = ReminderScheduleCalculator.plan(now, 9, 0, "none", at(2026, 11, 1, 9, 0), 60, utc)
        assertEquals(now + 1_000L, p.triggerAt)
    }

    @Test fun weeklyWithLeadSkipsThisWeeksEventWhenHeadsUpPassed() {
        val anchor = at(2026, 11, 5, 9, 0) // Kamis
        val now = at(2026, 11, 12, 8, 30) // Kamis berikutnya
        val p = ReminderScheduleCalculator.plan(now, 9, 0, "weekly", anchor, 60, utc)
        assertEquals(listOf(2026, 11, 19, 9, 0), parts(p.eventAt))
        assertEquals(listOf(2026, 11, 19, 8, 0), parts(p.triggerAt))
    }

    @Test fun planAlwaysTriggersInTheFuture() {
        val now = at(2026, 11, 5, 10, 30)
        for (lead in ReminderScheduleCalculator.LEAD_OPTIONS) {
            for (repeat in listOf("daily", "weekly", "monthly")) {
                val p = ReminderScheduleCalculator.plan(now, 10, 30, repeat, at(2026, 10, 1, 10, 30), lead, utc)
                assertTrue("$repeat/$lead", p.triggerAt > now)
                assertTrue("$repeat/$lead", p.eventAt >= p.triggerAt)
            }
        }
    }

    @Test(expected = IllegalArgumentException::class) fun invalidLeadIsRejected() {
        ReminderScheduleCalculator.plan(at(2026, 11, 5, 10, 0), 9, 0, "daily", 0L, 45, utc)
    }

    @Test fun leadTextDescribesHowFarTheEventIs() {
        val event = at(2026, 11, 6, 7, 0)
        assertEquals("besok jam 07.00", ReminderScheduleCalculator.leadText(event, at(2026, 11, 5, 7, 0), 7, 0, utc))
        assertEquals("3 hari lagi (07.00)", ReminderScheduleCalculator.leadText(event, at(2026, 11, 3, 7, 0), 7, 0, utc))
        assertEquals("1 jam lagi (07.00)", ReminderScheduleCalculator.leadText(event, at(2026, 11, 6, 6, 0), 7, 0, utc))
        assertEquals("30 menit lagi", ReminderScheduleCalculator.leadText(event, at(2026, 11, 6, 6, 30), 7, 0, utc))
        assertEquals("", ReminderScheduleCalculator.leadText(event, at(2026, 11, 6, 6, 58), 7, 0, utc))
    }
}
