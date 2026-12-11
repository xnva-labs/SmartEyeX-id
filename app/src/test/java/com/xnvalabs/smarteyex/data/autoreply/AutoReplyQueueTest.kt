package com.xnvalabs.smarteyex.data.autoreply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReplyQueueTest {
    @Test
    fun aSecondOfferForTheSameKeyIsCoalescedUntilTheRunStarts() {
        val q = AutoReplyQueue()
        assertTrue(q.offer("a"))
        assertFalse(q.offer("a"))
        assertFalse(q.offer("a"))
        assertEquals(1, q.size())
        q.started("a")
        assertTrue(q.offer("a"))
    }

    @Test
    fun keysAreIndependent() {
        val q = AutoReplyQueue()
        assertTrue(q.offer("a"))
        assertTrue(q.offer("b"))
        q.started("a")
        assertFalse(q.offer("b"))
        assertTrue(q.offer("a"))
        assertEquals(2, q.size())
    }

    @Test
    fun startingAKeyThatWasNeverQueuedIsHarmless() {
        val q = AutoReplyQueue()
        q.started("x")
        assertEquals(0, q.size())
        assertTrue(q.offer("x"))
    }
}
