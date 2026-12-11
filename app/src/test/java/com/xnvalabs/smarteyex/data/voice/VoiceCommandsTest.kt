package com.xnvalabs.smarteyex.data.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandsTest {
    @Test fun recognisesShortMicOffCommands() {
        for (t in listOf("matikan mic", "Matikan mic.", "tolong matiin mikrofon", "mic off", "mikrofon mati", "berhenti dengerin", "stop mendengarkan", "jangan dengerin aku")) {
            assertTrue(t, VoiceCommands.isMicOff(t))
        }
    }

    @Test fun ordinaryConversationIsNotACommand() {
        for (t in listOf("", "halo apa kabar", "mic hp aku mati nya kemarin", "tolong ingatkan aku besok jam tujuh", "aku capek, tolong jangan bahas itu dulu ya",
            "matikan lampu kamar", "kemarin mic di kantor mati semua waktu rapat besar", "mic aku mati")) {
            assertFalse(t, VoiceCommands.isMicOff(t))
        }
    }
}
