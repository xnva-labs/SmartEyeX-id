package com.xnvalabs.smarteyex.data.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class WakeWordTest {
    @Test
    fun acceptsShortNormalWords() {
        assertEquals("asisten", WakeWord.sanitize("Asisten"))
        assertEquals("hei asisten", WakeWord.sanitize("Hei, Asisten!"))
        assertEquals("xnai 2", WakeWord.sanitize(" XNAI  2 "))
        assertEquals("abc", WakeWord.sanitize("abc"))
    }

    @Test
    fun rejectsTooShortTooLongOrTooManyWords() {
        assertEquals("", WakeWord.sanitize(""))
        assertEquals("", WakeWord.sanitize("   "))
        assertEquals("", WakeWord.sanitize("ai"))
        assertEquals("", WakeWord.sanitize("a b c"))
        assertEquals("", WakeWord.sanitize("x".repeat(WakeWord.MAX_LEN + 1)))
        assertEquals("x".repeat(WakeWord.MAX_LEN), WakeWord.sanitize("x".repeat(WakeWord.MAX_LEN)))
        assertEquals("", WakeWord.sanitize("!!!"))
    }

    @Test
    fun theSanitizedWordWorksWithTheRouter() {
        val w = WakeWord.sanitize("Asisten")
        assertEquals(VoiceCommand.MusicPause, VoiceCommandRouter.parse("asisten jeda musik", w))
        assertEquals(null, VoiceCommandRouter.parse("jeda musik", w))
    }
}
