package com.xnvalabs.smarteyex.data.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveOpenRequestTest {
    private val t0 = 1_800_000_000_000L

    @Test
    fun freshWithinTwoMinutesInclusive() {
        assertTrue(LiveOpenRequest.isFresh(t0, t0))
        assertTrue(LiveOpenRequest.isFresh(t0, t0 + 119_000))
        assertTrue(LiveOpenRequest.isFresh(t0, t0 + LiveOpenRequest.TTL_MS))
    }

    @Test
    fun staleAfterTwoMinutes() {
        assertFalse(LiveOpenRequest.isFresh(t0, t0 + LiveOpenRequest.TTL_MS + 1))
        assertFalse(LiveOpenRequest.isFresh(t0, t0 + 10 * 60_000L))
    }

    @Test
    fun noRequestOrClockGoingBackwardsIsNeverFresh() {
        assertFalse(LiveOpenRequest.isFresh(0L, t0))
        assertFalse(LiveOpenRequest.isFresh(-5L, t0))
        assertFalse(LiveOpenRequest.isFresh(t0 + 1, t0))
    }
}
