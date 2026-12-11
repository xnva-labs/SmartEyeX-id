package com.xnvalabs.smarteyex.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicPlannerTest {
    @Test
    fun routeTable() {
        // sesi yang bisa mencari selalu menang (tanpa sentuhan dan tanpa membuka layar)
        for (handler in listOf(true, false)) for (fg in listOf(true, false)) {
            assertEquals(MusicRoute.SESSION, MusicPlanner.route(true, handler, fg))
        }
        assertEquals(MusicRoute.INTENT_NOW, MusicPlanner.route(false, true, true))
        assertEquals(MusicRoute.INTENT_TAP, MusicPlanner.route(false, true, false))
        assertEquals(MusicRoute.WEB_NOW, MusicPlanner.route(false, false, true))
        assertEquals(MusicRoute.WEB_TAP, MusicPlanner.route(false, false, false))
    }

    @Test
    fun anAppInTheBackgroundNeverTriesToOpenAScreenByItself() {
        for (session in listOf(true, false)) for (handler in listOf(true, false)) {
            val r = MusicPlanner.route(session, handler, appForeground = false)
            assertFalse(r.toString(), r == MusicRoute.INTENT_NOW || r == MusicRoute.WEB_NOW)
        }
    }

    @Test
    fun searchUrlIsEncoded() {
        assertEquals("https://www.youtube.com/results?search_query=pasto+bila+nanti", MusicPlanner.searchUrl("pasto bila nanti"))
        assertEquals("https://www.youtube.com/results?search_query=a%26b%3Dc", MusicPlanner.searchUrl("a&b=c"))
        assertEquals("https://www.youtube.com/results?search_query=caf%C3%A9", MusicPlanner.searchUrl("café"))
        assertTrue(MusicPlanner.searchUrl("x y").startsWith("https://www.youtube.com/"))
    }

    @Test
    fun safeQuery() {
        assertEquals("Pasto Bila-Nanti", MusicPlanner.safeQuery("  Pasto   Bila-Nanti  "))
        assertEquals("AC DC", MusicPlanner.safeQuery("AC/DC"))
        assertEquals("b x b", MusicPlanner.safeQuery("<b>x</b>"))
        assertEquals("a b c", MusicPlanner.safeQuery("a\nb\u0000c"))
        assertEquals("don't stop", MusicPlanner.safeQuery("don't stop"))
        assertEquals("café", MusicPlanner.safeQuery("café"))
        assertEquals("", MusicPlanner.safeQuery("!!! ???"))
        assertEquals("", MusicPlanner.safeQuery(""))
        assertEquals(80, MusicPlanner.safeQuery("x".repeat(200)).length)
        assertEquals("tulus", MusicPlanner.safeQuery("tulus 😀"))
    }
}
