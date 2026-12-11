package com.xnvalabs.smarteyex.data.voice

import com.xnvalabs.smarteyex.data.xnai.CrisisGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnPlannerTest {
    private val none = CrisisGuard.LEVEL_NONE

    private fun plan(
        heard: String,
        crisis: String = none,
        live: Boolean = false,
        commands: Boolean = true,
        wake: String? = null,
        music: Boolean = false,
    ) = TurnPlanner.plan(heard, crisis, live, commands, wake, music)

    @Test
    fun plainSpeechIsChat() {
        assertEquals(TurnPlanner.Plan.Chat, plan("apa kabar hari ini"))
    }

    @Test
    fun commandsRunWhenEnabled() {
        assertEquals(TurnPlanner.Plan.Run(VoiceCommand.MusicPlay("tulus")), plan("putar lagu tulus"))
        assertEquals(TurnPlanner.Plan.Run(VoiceCommand.TimeNow), plan("jam berapa"))
    }

    @Test
    fun commandsDisabledFallBackToChat() {
        assertEquals(TurnPlanner.Plan.Chat, plan("putar lagu tulus", commands = false))
        assertEquals(TurnPlanner.Plan.Chat, plan("jam berapa", commands = false))
    }

    @Test
    fun crisisAlwaysWinsEvenWhenTheTextLooksLikeACommandOrMusicIsPlaying() {
        for (level in listOf(CrisisGuard.LEVEL_WATCH, CrisisGuard.LEVEL_HIGH)) {
            assertEquals(TurnPlanner.Plan.Chat, plan("putar lagu sedih", crisis = level))
            assertEquals(TurnPlanner.Plan.Chat, plan("putar lagu sedih", crisis = level, music = true))
            assertEquals(TurnPlanner.Plan.Chat, plan("apa itu", crisis = level, live = true))
            assertEquals(TurnPlanner.Plan.Chat, plan("aku lelah", crisis = level, music = true, wake = "asisten"))
        }
    }

    @Test
    fun theRealCrisisGuardIsWiredBeforeCommands() {
        val heard = "aku mau bunuh diri, putar lagu sedih"
        val level = CrisisGuard.assess(heard)
        assertTrue(level != CrisisGuard.LEVEL_NONE)
        assertEquals(TurnPlanner.Plan.Chat, plan(heard, crisis = level, music = true))
        assertEquals(none, CrisisGuard.assess("putar lagu tulus"))
    }

    @Test
    fun visualQuestionsGoToTheCameraWhileItIsLive() {
        assertEquals(TurnPlanner.Plan.LiveQuestion, plan("ini apa", live = true))
        assertEquals(TurnPlanner.Plan.LiveQuestion, plan("ini apa", live = true, music = true))
        assertEquals(TurnPlanner.Plan.LiveQuestion, plan("ini apa", live = true, commands = false))
    }

    @Test
    fun whileMusicPlaysOnlyCommandsAndAddressedSpeechGetThrough() {
        assertEquals(TurnPlanner.Plan.Ignore, plan("lirik lagu yang lagi diputar", music = true))
        assertEquals(TurnPlanner.Plan.Ignore, plan("apa kabar hari ini", music = true))
        assertEquals(TurnPlanner.Plan.Run(VoiceCommand.MusicPause), plan("jeda musik", music = true))
        assertEquals(TurnPlanner.Plan.Run(VoiceCommand.VolumeDown), plan("kecilkan volume", music = true))
        assertEquals(TurnPlanner.Plan.Chat, plan("asisten apa kabar", music = true, wake = "asisten"))
        assertEquals(TurnPlanner.Plan.Ignore, plan("apa kabar", music = true, wake = "asisten"))
        assertEquals(TurnPlanner.Plan.Ignore, plan("asistenku apa kabar", music = true, wake = "asisten"))
    }

    @Test
    fun theSameSpeechIsChatWhenNoMusicPlays() {
        assertEquals(TurnPlanner.Plan.Chat, plan("lirik lagu yang lagi diputar", music = false))
        assertEquals(TurnPlanner.Plan.Chat, plan("apa kabar", music = false, wake = "asisten"))
    }

    @Test
    fun commandsDisabledStillIgnoresMusicNoise() {
        assertEquals(TurnPlanner.Plan.Ignore, plan("jeda musik", commands = false, music = true))
        assertEquals(TurnPlanner.Plan.Chat, plan("asisten jeda musik", commands = false, music = true, wake = "asisten"))
    }

    @Test
    fun wakeWordGatesCommandsOnly() {
        assertEquals(TurnPlanner.Plan.Chat, plan("jeda musik", wake = "asisten"))
        assertEquals(TurnPlanner.Plan.Run(VoiceCommand.MusicPause), plan("asisten jeda musik", wake = "asisten"))
        assertEquals(TurnPlanner.Plan.Chat, plan("asisten apa kabar", wake = "asisten"))
    }

    @Test
    fun addressedHelper() {
        assertTrue(WakeWord.addressed("Asisten, putar lagu", "asisten"))
        assertTrue(WakeWord.addressed("asisten", "Asisten"))
        assertFalse(WakeWord.addressed("asistenku putar lagu", "asisten"))
        assertFalse(WakeWord.addressed("putar lagu", "asisten"))
        assertFalse(WakeWord.addressed("putar lagu", null))
        assertFalse(WakeWord.addressed("putar lagu", ""))
        assertFalse(WakeWord.addressed("putar lagu", "   "))
    }
}
