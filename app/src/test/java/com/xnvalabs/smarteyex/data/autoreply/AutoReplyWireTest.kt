package com.xnvalabs.smarteyex.data.autoreply

import com.xnvalabs.smarteyex.data.autoreply.Fx.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReplyWireTest {
    private fun request(vararg lines: ChatLine) = AutoReplyEngine.Request("Rina", "Budi", "santai", "rapat", lines.toList())

    @Test
    fun linesCarryWhoAndText() {
        val out = AutoReplyWire.lines(request(Fx.incoming("Halo"), Fx.mine("Sedang rapat"), Fx.incoming("Oke ya")))
        assertEquals(
            listOf(
                AutoReplyWire.Line("contact", "Halo"),
                AutoReplyWire.Line("owner", "Sedang rapat"),
                AutoReplyWire.Line("contact", "Oke ya"),
            ),
            out,
        )
    }

    @Test
    fun mediaLinesGetAPlaceholderBecauseTheServerRejectsEmptyText() {
        val media = ChatLine("Rina", "", NOW, fromSelf = false, hasMedia = true)
        val out = AutoReplyWire.lines(request(Fx.incoming("Lihat ini"), media))
        assertEquals(AutoReplyWire.MEDIA_PLACEHOLDER, out.last().text)
        assertEquals("contact", out.last().who)
        assertTrue(out.all { it.text.isNotBlank() })
    }

    @Test
    fun blankLinesWithoutMediaAreDropped() {
        val out = AutoReplyWire.lines(request(ChatLine("Rina", "   ", NOW, false), Fx.incoming("Halo")))
        assertEquals(listOf(AutoReplyWire.Line("contact", "Halo")), out)
    }

    @Test
    fun atMostSixLinesAndSixHundredCharsEach() {
        val many = (1..10).map { Fx.incoming("pesan $it") }
        val out = AutoReplyWire.lines(request(*many.toTypedArray()))
        assertEquals(6, out.size)
        assertEquals("pesan 5", out.first().text)
        val long = AutoReplyWire.lines(request(Fx.incoming("x".repeat(2000))))
        assertEquals(600, long.single().text.length)
    }

    @Test
    fun theLastLineIsAlwaysFromTheContact() {
        // Server menolak permintaan yang baris terakhirnya dari pemilik; baris setelah pesan kontak terakhir dibuang.
        val out = AutoReplyWire.lines(request(Fx.incoming("Halo"), Fx.mine("Sebentar ya")))
        assertEquals(listOf(AutoReplyWire.Line("contact", "Halo")), out)
        assertTrue(AutoReplyWire.lines(request(Fx.mine("Halo"))).isEmpty())
        assertTrue(AutoReplyWire.lines(request()).isEmpty())
    }

    @Test
    fun whitespaceAndInvisibleCharactersAreCollapsed() {
        val out = AutoReplyWire.lines(request(Fx.incoming("Halo​   \n  dunia")))
        assertEquals("Halo dunia", out.single().text)
    }

    @Test
    fun replyFieldsAreCopiedAndNullsBecomeEmpty() {
        val r = AutoReplyWire.reply(null, true, null, false, true)
        assertEquals(AutoReplyEngine.ServerReply("", true, "", false, true), r)
        assertEquals("watch", AutoReplyWire.reply("x", true, "watch", false, false).crisisLevel)
    }

    @Test
    fun onlyTransientFailuresAreRetryable() {
        assertTrue(AutoReplyWire.retryable(0, "network"))
        assertTrue(AutoReplyWire.retryable(408, "http_408"))
        assertTrue(AutoReplyWire.retryable(500, "http_500"))
        assertTrue(AutoReplyWire.retryable(503, "http_503"))
        assertFalse(AutoReplyWire.retryable(0, "bad_response"))
        assertFalse(AutoReplyWire.retryable(0, "no_server"))
        assertFalse(AutoReplyWire.retryable(401, "not_logged_in"))
        assertFalse(AutoReplyWire.retryable(403, "cloud_processing_disabled"))
        assertFalse(AutoReplyWire.retryable(429, "quota_exceeded"))
        assertFalse(AutoReplyWire.retryable(400, "validation_error"))
        assertFalse(AutoReplyWire.retryable(200, "ok"))
    }
}
