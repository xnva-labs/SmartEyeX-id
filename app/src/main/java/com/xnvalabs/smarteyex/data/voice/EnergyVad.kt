package com.xnvalabs.smarteyex.data.voice

import kotlin.math.sqrt

/**
 * Pendeteksi aktivitas suara (VAD) berbasis energi, berjalan sepenuhnya di perangkat (rencana v2, Fase 3).
 * Fungsinya memotong aliran mikrofon menjadi potongan ucapan, supaya hanya potongan yang berisi ucapan yang
 * diproses lebih lanjut. Diam dan derau latar tidak pernah diteruskan.
 *
 * Cara kerja: ambang = max([minAbsRms], lantai derau x [snrFactor]); lantai derau dilacak pelan-pelan saat tidak ada ucapan.
 * Ucapan dimulai setelah [onsetFrames] frame berturut-turut di atas ambang dan berakhir setelah [hangoverFrames] frame di
 * bawah ambang. Potongan yang total frame bersuaranya kurang dari [minVoicedFrames] (ketukan, klik) dibuang.
 * Potongan yang melebihi [maxSegmentFrames] dipotong paksa.
 *
 * Ini pendeteksi energi, bukan pengenal ucapan: TV atau orang lain yang berbicara juga lolos.
 */
class EnergyVad(
    private val frameSize: Int = FRAME_SAMPLES,
    private val onsetFrames: Int = 3,
    private val hangoverFrames: Int = 35,
    private val preRollFrames: Int = 15,
    private val minVoicedFrames: Int = 15,
    private val maxSegmentFrames: Int = 1000,
    private val minAbsRms: Float = 400f,
    private val snrFactor: Float = 3.0f,
) {
    companion object {
        const val FRAME_SAMPLES = 320 // 20 ms pada 16 kHz
        private const val INITIAL_NOISE = 150f
        private const val MIN_NOISE = 50f
        private const val MAX_NOISE = 3000f
        private const val TAIL_KEEP_FRAMES = 10 // sisakan 200 ms hening di akhir potongan
    }

    private var noise = INITIAL_NOISE
    private val ring = ArrayDeque<ShortArray>()
    private var aboveRun = 0
    private var inSpeech = false
    private val segment = ArrayList<ShortArray>()
    private var silenceRun = 0
    private var voicedFrames = 0

    /** Dibuang semua keadaan sementara (mis. setelah asisten selesai bicara) tanpa mengubah lantai derau. */
    fun reset() {
        ring.clear()
        aboveRun = 0
        inSpeech = false
        segment.clear()
        silenceRun = 0
        voicedFrames = 0
    }

    private fun rmsOf(frame: ShortArray): Float {
        var sum = 0.0
        for (s in frame) sum += s.toDouble() * s.toDouble()
        return sqrt(sum / frame.size).toFloat()
    }

    private fun threshold(): Float = maxOf(minAbsRms, noise * snrFactor)

    /** Beri tepat [frameSize] sampel. Mengembalikan PCM potongan ucapan yang selesai, atau null. */
    fun push(frame: ShortArray): ShortArray? {
        require(frame.size == frameSize) { "Frame harus $frameSize sampel." }
        val rms = rmsOf(frame)
        val above = rms >= threshold()
        if (!inSpeech) {
            if (!above) {
                noise = (noise * 0.95f + rms * 0.05f).coerceIn(MIN_NOISE, MAX_NOISE)
                aboveRun = 0
            } else {
                aboveRun++
            }
            ring.addLast(frame)
            while (ring.size > preRollFrames + onsetFrames) ring.removeFirst()
            if (aboveRun >= onsetFrames) {
                inSpeech = true
                segment.clear()
                segment.addAll(ring)
                ring.clear()
                silenceRun = 0
                voicedFrames = aboveRun
            }
            return null
        }
        segment.add(frame)
        if (rms >= threshold() * 0.7f) {
            silenceRun = 0
            if (above) voicedFrames++
        } else {
            silenceRun++
        }
        if (silenceRun >= hangoverFrames) return finish(trimTail = true)
        if (segment.size >= maxSegmentFrames) return finish(trimTail = false)
        return null
    }

    private fun finish(trimTail: Boolean): ShortArray? {
        val keep = if (trimTail) (segment.size - (silenceRun - TAIL_KEEP_FRAMES).coerceAtLeast(0)) else segment.size
        val voiced = voicedFrames
        val frames = segment.subList(0, keep.coerceAtLeast(0)).toList()
        inSpeech = false
        aboveRun = 0
        silenceRun = 0
        voicedFrames = 0
        segment.clear()
        ring.clear()
        if (voiced < minVoicedFrames) return null
        val out = ShortArray(frames.size * frameSize)
        var o = 0
        for (f in frames) {
            System.arraycopy(f, 0, out, o, frameSize)
            o += frameSize
        }
        return out
    }
}
