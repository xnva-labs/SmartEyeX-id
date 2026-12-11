package com.xnvalabs.smarteyex.data.autoreply

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

/** Bahan tes bersama: pengaturan, percakapan, dan penjalan fungsi suspend yang tidak benar-benar menunggu. */
internal object Fx {
    const val NOW = 1_800_000_000_000L
    const val MIN = 60_000L

    fun settings(vararg contacts: String = arrayOf("Rina")): AutoReplySettings = AutoReplySettings(
        acknowledged = true,
        enabled = true,
        contacts = contacts.toList(),
        ownerName = "Budi",
        style = "santai dan singkat",
        note = "Sedang rapat sampai jam 17.00",
    )

    fun incoming(text: String, atMs: Long = NOW - 5_000, sender: String = "Rina"): ChatLine = ChatLine.of(sender, text, atMs, fromSelf = false)

    fun mine(text: String, atMs: Long = NOW - 60_000): ChatLine = ChatLine.of("Saya", text, atMs, fromSelf = true)

    fun chat(
        vararg lines: ChatLine,
        title: String = "Rina",
        pkg: String = "com.whatsapp",
        key: String = "0|com.whatsapp|1|null|10001",
        group: Boolean = false,
        summary: Boolean = false,
        posted: Long = NOW - 4_000,
        senders: List<String> = emptyList(),
    ): IncomingChat = IncomingChat(pkg, key, title, senders, group, summary, posted, lines.toList())

    fun idOf(title: String = "Rina", pkg: String = "com.whatsapp"): String = AutoReplyLedger.contactId(pkg, ContactNames.key(title))

    fun <T> run(block: suspend () -> T): T {
        var result: Result<T>? = null
        block.startCoroutine(Continuation(EmptyCoroutineContext) { result = it })
        return checkNotNull(result) { "fungsi suspend menunggu; fake harus langsung menjawab" }.getOrThrow()
    }
}
