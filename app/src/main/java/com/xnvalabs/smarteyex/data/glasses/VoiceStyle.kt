package com.xnvalabs.smarteyex.data.glasses

/**
 * Nada dan kecepatan suara TTS. Dipakai supaya notifikasi dari pengirim berbeda terdengar berbeda
 * (rencana v2, 1.3). Ini hanya variasi pitch dan rate pada mesin TTS ponsel, bukan tiruan suara orang.
 * Pengirim yang sama selalu mendapat gaya yang sama.
 */
data class VoiceStyle(val pitch: Float, val rate: Float) {
    companion object {
        val DEFAULT = VoiceStyle(1.0f, 1.0f)
        const val PITCH_MIN = 0.85f
        const val PITCH_SPAN = 0.35f
        const val RATE_MIN = 0.92f
        const val RATE_SPAN = 0.16f

        fun forSender(sender: String?): VoiceStyle {
            val key = sender?.trim()?.lowercase().orEmpty()
            if (key.isEmpty()) return DEFAULT
            val h = key.hashCode()
            val p = (h and 0xFF) / 255f
            val r = ((h ushr 8) and 0xFF) / 255f
            return VoiceStyle(
                pitch = Math.round((PITCH_MIN + PITCH_SPAN * p) * 100f) / 100f,
                rate = Math.round((RATE_MIN + RATE_SPAN * r) * 100f) / 100f,
            )
        }
    }
}
