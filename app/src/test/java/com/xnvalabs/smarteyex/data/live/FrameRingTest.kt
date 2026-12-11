package com.xnvalabs.smarteyex.data.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class FrameRingTest {
    private fun f(at: Long) = LiveFrame(at, byteArrayOf(at.toByte()), ByteArray(256))
    private fun ats(l: List<LiveFrame>) = l.map { it.atMs }

    @Test
    fun keepsOnlyTheNewestFramesAndReturnsTheOneThatFellOut() {
        val ring = FrameRing(3)
        val frames = (1L..5L).map { f(it) }
        assertNull(ring.push(frames[0]))
        assertNull(ring.push(frames[1]))
        assertNull(ring.push(frames[2]))
        assertSame(frames[0], ring.push(frames[3]))
        assertSame(frames[1], ring.push(frames[4]))
        assertEquals(listOf(3L, 4L, 5L), ats(ring.all()))
        assertEquals(3, ring.size)
        assertSame(frames[4], ring.newest())
    }

    @Test
    fun afterReturnsOnlyFramesNewerThanTheMark() {
        val ring = FrameRing(3)
        listOf(1L, 2L, 3L).forEach { ring.push(f(it)) }
        assertEquals(listOf(3L), ats(ring.after(2L)))
        assertEquals(listOf(1L, 2L, 3L), ats(ring.after(Long.MIN_VALUE)))
        assertEquals(emptyList<Long>(), ats(ring.after(3L)))
    }

    @Test
    fun clearEmptiesTheRing() {
        val ring = FrameRing(3)
        ring.push(f(1))
        ring.clear()
        assertEquals(0, ring.size)
        assertNull(ring.newest())
    }

    @Test
    fun spreadAlwaysIncludesTheNewestAndKeepsOrder() {
        val src = (1L..5L).map { f(it) }
        assertEquals(listOf(5L), ats(FrameRing.spread(src, 1)))
        assertEquals(listOf(1L, 5L), ats(FrameRing.spread(src, 2)))
        assertEquals(listOf(1L, 3L, 5L), ats(FrameRing.spread(src, 3)))
        assertEquals(listOf(1L, 2L), ats(FrameRing.spread(src.take(2), 3)))
        assertEquals(emptyList<Long>(), ats(FrameRing.spread(src, 0)))
        assertEquals(emptyList<Long>(), ats(FrameRing.spread(emptyList(), 2)))
    }

    @Test
    fun spreadOfThreeFromThreeKeepsAll() {
        val src = (1L..3L).map { f(it) }
        assertEquals(listOf(1L, 2L, 3L), ats(FrameRing.spread(src, 3)))
        assertEquals(listOf(1L, 3L), ats(FrameRing.spread(src, 2)))
    }
}
