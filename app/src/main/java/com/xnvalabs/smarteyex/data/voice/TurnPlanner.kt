package com.xnvalabs.smarteyex.data.voice

import com.xnvalabs.smarteyex.data.xnai.CrisisGuard

/**
 * Memutuskan apa yang dilakukan dengan satu ucapan setelah ditranskripsi (mic ON). Urutan ini adalah kebijakan keselamatan dan
 * kenyamanan, sengaja dipisah dari Android supaya bisa diuji:
 *
 * 1. Ucapan krisis SELALU ke obrolan (balasan statis dan tombol bantuan), apa pun isinya: tidak pernah menjadi perintah, tidak pernah
 *    diabaikan karena musik, tidak pernah dialihkan ke kamera.
 * 2. Pertanyaan visual saat kamera live aktif dijawab dari gambar.
 * 3. Perintah suara (bila diizinkan di pengaturan).
 * 4. Musik sedang berbunyi: mikrofon ikut menangkap lagunya, jadi ucapan yang bukan perintah dan tidak diawali kata panggil
 *    diabaikan (tidak dikirim ke obrolan dan tidak dijawab). Tanpa ini asisten akan menjawab lirik lagu.
 * 5. Selain itu: obrolan biasa.
 */
object TurnPlanner {
    sealed class Plan {
        data object Chat : Plan()
        data object Ignore : Plan()
        data object LiveQuestion : Plan()
        data class Run(val command: VoiceCommand) : Plan()
    }

    fun plan(
        heard: String,
        crisisLevel: String,
        liveSpeech: Boolean,
        commandsEnabled: Boolean,
        wakeWord: String?,
        musicActive: Boolean,
    ): Plan {
        if (crisisLevel != CrisisGuard.LEVEL_NONE) return Plan.Chat
        if (liveSpeech) return Plan.LiveQuestion
        if (commandsEnabled) VoiceCommandRouter.parse(heard, wakeWord)?.let { return Plan.Run(it) }
        if (musicActive && !WakeWord.addressed(heard, wakeWord)) return Plan.Ignore
        return Plan.Chat
    }
}
