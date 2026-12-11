package com.xnvalabs.smarteyex.data.glasses

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceStyleTest {
    @Test fun blankSenderGetsDefault() {
        assertEquals(VoiceStyle.DEFAULT, VoiceStyle.forSender(null))
        assertEquals(VoiceStyle.DEFAULT, VoiceStyle.forSender("   "))
    }

    @Test fun sameSenderIsStableAndCaseInsensitive() {
        assertEquals(VoiceStyle.forSender("Ibu"), VoiceStyle.forSender(" ibu "))
    }

    @Test fun valuesStayInRange() {
        for (name in listOf("Ibu", "Ayah", "Budi", "Grup Kantor", "WhatsApp", "x", "Dr. Sari", "客户")) {
            val s = VoiceStyle.forSender(name)
            assertTrue(name, s.pitch in 0.85f..1.2f)
            assertTrue(name, s.rate in 0.92f..1.08f)
        }
    }

    @Test fun differentSendersUsuallyDiffer() {
        val styles = listOf("Ibu", "Ayah", "Budi", "Sari", "Dina", "Rudi").map { VoiceStyle.forSender(it) }.toSet()
        assertTrue(styles.size >= 4)
    }
}
