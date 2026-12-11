package com.xnvalabs.smarteyex.data.voice

/**
 * Perintah suara yang dikenali dari hasil transkripsi saat mic ON (rencana v2, Fase 3).
 * Sengaja hanya satu perintah: mematikan mic. Mic yang sudah OFF tidak mendengarkan apa pun, jadi tidak ada
 * perintah suara untuk menyalakannya.
 */
object VoiceCommands {
    private val off = listOf(
        Regex("""\b(?:tolong\s+)?(?:matikan|matiin|matiken|nonaktifkan)\s+(?:mic|mik|mikrofon|microphone)\b"""),
        Regex("""\b(?:mic|mik|mikrofon|microphone)\s+(?:off|mati)\b(?!\s*(?:nya|ku|gue|aku))"""),
        Regex("""\b(?:berhenti|stop)\s+(?:dengerin|mendengarkan|dengar|mendengar|mendengerin)\b"""),
        Regex("""\bjangan\s+(?:dengerin|dengarkan|mendengarkan|dengar|mendengerin)\s*(?:aku|gue|gw|saya)?\b"""),
    )

    fun normalize(text: String): String =
        text.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()

    fun isMicOff(text: String): Boolean {
        val t = normalize(text)
        if (t.isEmpty() || t.split(" ").size > 8) return false // perintah pendek; kalimat panjang dianggap obrolan
        return off.any { it.containsMatchIn(t) }
    }
}
