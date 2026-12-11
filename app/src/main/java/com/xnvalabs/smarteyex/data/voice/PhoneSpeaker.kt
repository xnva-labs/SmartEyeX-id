package com.xnvalabs.smarteyex.data.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * Memutar PCM 16 kHz mono lewat speaker ponsel. Ini keluaran suara untuk mode HP saja; saat kacamata terhubung,
 * jalur kacamata (GlassesRepository.speak) tetap memakai speaker tulang di kacamata (rencana v2, Fase G).
 */
object PhoneSpeaker {
    /** Selesai setelah suara habis diputar (atau dibatalkan). */
    suspend fun play(pcm: ShortArray, sampleRate: Int = VoiceProfileAnalyzer.SAMPLE_RATE) = withContext(Dispatchers.IO) {
        if (pcm.isEmpty()) return@withContext
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        } catch (e: Exception) {
            return@withContext
        }
        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            val deadline = System.currentTimeMillis() + pcm.size * 1000L / sampleRate + 2_000L
            while (isActive && track.playbackHeadPosition < pcm.size && System.currentTimeMillis() < deadline) delay(50)
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }
}
