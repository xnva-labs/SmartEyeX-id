package com.xnvalabs.smarteyex.data.voice

import android.content.Context

/** Pengaturan perintah suara. Tersimpan di ponsel saja. Dibaca ulang tiap ucapan, jadi perubahan di layar Asisten langsung berlaku. */
object AssistantSettings {
    private const val PREFS = "smarteyex_assistant"
    private const val KEY_COMMANDS = "commands_enabled"
    private const val KEY_WAKE = "wake_word"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Bawaan menyala: perintah hanya dikenali saat mic ON, yang sudah tindakan sadar pengguna. */
    fun commandsEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_COMMANDS, true)

    fun setCommandsEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_COMMANDS, on).apply()
    }

    /** Kata panggil; kosong berarti tidak dipakai (bawaan). */
    fun wakeWord(context: Context): String = WakeWord.sanitize(prefs(context).getString(KEY_WAKE, "").orEmpty())

    /** Menyimpan kata panggil setelah dibersihkan; mengembalikan nilai yang tersimpan (kosong bila ditolak). */
    fun setWakeWord(context: Context, raw: String): String {
        val clean = WakeWord.sanitize(raw)
        prefs(context).edit().putString(KEY_WAKE, clean).apply()
        return clean
    }
}
