package com.xnvalabs.smarteyex.data.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** Merekam mikrofon ponsel 16 kHz mono. Pemanggil wajib sudah memegang izin RECORD_AUDIO dan izin Privacy Control. */
object MicRecorder {
    @SuppressLint("MissingPermission")
    suspend fun recordPcm(seconds: Int): ShortArray? = withContext(Dispatchers.IO) {
        val rate = VoiceProfileAnalyzer.SAMPLE_RATE
        val minBuffer = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return@withContext null
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuffer, rate),
            )
        } catch (e: Exception) {
            return@withContext null
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return@withContext null
        }
        val out = ShortArray(rate * seconds)
        var n = 0
        try {
            recorder.startRecording()
            while (n < out.size && isActive) {
                val read = recorder.read(out, n, out.size - n)
                if (read <= 0) break
                n += read
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
        out.copyOf(n)
    }
}
