package com.xnvalabs.smarteyex.data.autoreply

import com.xnvalabs.smarteyex.data.autoreply.Fx.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatNotificationParserTest {
    private fun raw(
        vararg messages: RawMessage,
        title: String? = "Rina",
        conversationTitle: String? = null,
        groupFlag: Boolean? = null,
        summary: Boolean = false,
        userName: String? = "Anda",
        userKey: String? = "user-key",
    ) = RawChat("com.whatsapp", "key-1", NOW - 1_000, title, conversationTitle, groupFlag, summary, userName, userKey, messages.toList())

    private fun msg(text: String?, sender: String? = "Rina", at: Long = NOW - 5_000, key: String? = "rina-key", media: String? = null) =
        RawMessage(sender, key, text, at, media)

    private fun parse(r: RawChat): IncomingChat = ChatNotificationParser.build(r) ?: throw AssertionError("notifikasi tidak terurai: " + r)

    @Test
    fun aOneToOneChatIsParsedWithSenderTitleAndTimes() {
        val chat = parse(raw(msg("Halo", at = NOW - 9_000), msg("Lagi di mana?", at = NOW - 5_000)))
        assertEquals("com.whatsapp", chat.packageName)
        assertEquals("key-1", chat.key)
        assertEquals("Rina", chat.title)
        assertEquals(listOf("Rina"), chat.senderNames)
        assertFalse(chat.isGroup)
        assertFalse(chat.isSummary)
        assertEquals(NOW - 1_000, chat.postedAtMs)
        assertEquals(listOf("Halo", "Lagi di mana?"), chat.lines.map { it.text })
        assertEquals(listOf(NOW - 9_000, NOW - 5_000), chat.lines.map { it.atMs })
        assertTrue(chat.lines.none { it.fromSelf })
    }

    @Test
    fun withoutAMessageListThereIsNothingToReplyTo() {
        assertNull(ChatNotificationParser.build(raw()))
    }

    @Test
    fun messagesWithoutASenderAreTheOwners() {
        val chat = parse(raw(msg("Halo"), msg("Sebentar ya", sender = null, key = null, at = NOW - 4_000), msg("Oke", at = NOW - 3_000)))
        assertEquals(listOf(false, true, false), chat.lines.map { it.fromSelf })
    }

    @Test
    fun theOwnerIsRecognisedByKeyByNameAndByCommonLabels() {
        val chat = parse(
            raw(
                msg("lewat kunci", sender = "Entah", key = "user-key"),
                msg("lewat nama", sender = "ANDA", key = null),
                msg("lewat label", sender = "You", key = null),
                msg("label indonesia", sender = "Saya", key = null),
                msg("dari kontak", sender = "Rina", key = "rina-key"),
                userName = "Anda",
            ),
        )
        assertEquals(listOf(true, true, true, true, false), chat.lines.map { it.fromSelf })
        assertEquals(listOf("Rina"), chat.senderNames)
    }

    @Test
    fun theUserNameFromThePlatformCountsEvenWhenItIsNotAGenericLabel() {
        val chat = parse(raw(msg("dari saya", sender = "Budi Santoso", key = null), msg("dari dia"), userName = "Budi Santoso", userKey = null))
        assertEquals(listOf(true, false), chat.lines.map { it.fromSelf })
    }

    @Test
    fun aPlatformGroupFlagWinsOverTheConversationTitle() {
        assertTrue(parse(raw(msg("x"), groupFlag = true)).isGroup)
        assertFalse(parse(raw(msg("x"), groupFlag = false, conversationTitle = "Grup Keluarga")).isGroup)
    }

    @Test
    fun withoutAFlagAConversationTitleMeansGroup() {
        assertTrue(parse(raw(msg("x"), groupFlag = null, conversationTitle = "Grup Keluarga")).isGroup)
        assertFalse(parse(raw(msg("x"), groupFlag = null, conversationTitle = null)).isGroup)
        assertFalse(parse(raw(msg("x"), groupFlag = null, conversationTitle = "   ")).isGroup)
    }

    @Test
    fun theSummaryFlagIsCarriedOver() {
        assertTrue(parse(raw(msg("x"), summary = true)).isSummary)
    }

    @Test
    fun mediaMessagesBecomeMediaLinesWhetherByTypeOrByPlaceholderText() {
        val chat = parse(
            raw(
                msg(null, media = "image/jpeg"),
                msg("", media = "audio/ogg"),
                msg("📷 Foto"),
                msg("Pesan suara (0:13)"),
                msg("teks biasa"),
            ),
        )
        assertEquals(listOf(true, true, true, true, false), chat.lines.map { it.hasMedia })
        assertEquals(listOf("", "", "", "", "teks biasa"), chat.lines.map { it.text })
    }

    @Test
    fun aMessageWithNeitherTextNorMediaIsKeptAsABlankLineForThePolicyToFilter() {
        val chat = parse(raw(msg(null), msg("Halo")))
        assertEquals(2, chat.lines.size)
        assertTrue(chat.lines[0].text.isBlank() && !chat.lines[0].hasMedia)
    }

    @Test
    fun textIsCleanedAndTitlesAreTrimmed() {
        val chat = parse(raw(msg("  Halo​ \n dunia  "), title = "  Rina \n (3 pesan)  "))
        assertEquals("Halo dunia", chat.lines.single().text)
        assertEquals("Rina (3 pesan)", chat.title)
    }

    @Test
    fun orderIsKeptAndOnlyTheLastTwentyFiveAreUsed() {
        val many = (1..40).map { msg("pesan $it", at = NOW - 100_000 + it) }
        val chat = parse(raw(*many.toTypedArray()))
        assertEquals(25, chat.lines.size)
        assertEquals("pesan 16", chat.lines.first().text)
        assertEquals("pesan 40", chat.lines.last().text)
    }

    @Test
    fun senderNamesAreDistinctAndExcludeTheOwner() {
        val chat = parse(raw(msg("a", sender = "Rina"), msg("b", sender = "Rina"), msg("c", sender = "Dina", key = "d"), msg("d", sender = null, key = null)))
        assertEquals(listOf("Rina", "Dina"), chat.senderNames)
    }

    @Test
    fun theResultFeedsThePolicyEndToEnd() {
        val chat = parse(raw(msg("Lagi di mana? Aku mau tanya sesuatu")))
        val d = AutoReplyPolicy.decide(Fx.settings(), chat, AutoReplyLedger.EMPTY, NOW, false)
        assertTrue(d.toString(), d is Decision.Reply)
        val group = parse(raw(msg("halo semua"), groupFlag = true))
        assertEquals(Decision.Skip(SkipReason.GROUP), AutoReplyPolicy.decide(Fx.settings(), group, AutoReplyLedger.EMPTY, NOW, false))
    }
}
