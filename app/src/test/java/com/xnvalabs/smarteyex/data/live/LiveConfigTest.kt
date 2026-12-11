package com.xnvalabs.smarteyex.data.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveConfigTest {
    @Test
    fun hematIsTheDefaultForUnknownOrMissingNames() {
        assertSame(LiveConfig.HEMAT, LiveConfig.byName(null))
        assertSame(LiveConfig.HEMAT, LiveConfig.byName(""))
        assertSame(LiveConfig.HEMAT, LiveConfig.byName("ngawur"))
        assertSame(LiveConfig.PENUH, LiveConfig.byName("penuh"))
        assertSame(LiveConfig.SEIMBANG, LiveConfig.byName("SEIMBANG"))
    }

    @Test
    fun profilesGetFasterAndRicherInOrder() {
        val (a, b, c) = LiveConfig.ALL
        assertEquals(listOf("HEMAT", "SEIMBANG", "PENUH"), LiveConfig.ALL.map { it.name })
        assertTrue(a.sliceIntervalMs > b.sliceIntervalMs && b.sliceIntervalMs > c.sliceIntervalMs)
        assertTrue(a.framesPerSlice < b.framesPerSlice && b.framesPerSlice < c.framesPerSlice)
        assertTrue(a.sessionLimitMs < b.sessionLimitMs && b.sessionLimitMs < c.sessionLimitMs)
    }

    @Test
    fun valuesStayWithinWhatTheServerAccepts() {
        for (c in LiveConfig.ALL) {
            assertTrue(c.framesPerSlice in 1..3)
            assertTrue(c.askFrames in 1..3)
            assertTrue(c.sampleIntervalMs >= 500)
            assertTrue(c.maxSlices >= 1)
            assertTrue(c.changeThreshold in 0.01..0.3)
            assertTrue(c.heartbeatMs >= c.sliceIntervalMs)
        }
    }

    @Test
    fun maxSlicesIsSessionLengthOverSliceInterval() {
        assertEquals(30, LiveConfig.HEMAT.maxSlices)
        assertEquals(120, LiveConfig.SEIMBANG.maxSlices)
        assertEquals(900, LiveConfig.PENUH.maxSlices)
    }
}
