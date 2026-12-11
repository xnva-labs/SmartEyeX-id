package com.xnvalabs.smarteyex.data.voice

import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Analisis suara sederhana di perangkat (rencana v2, Fase 2 dan 5): dari rekaman 16 kHz mono diambil
 * nada dasar (F0, median) dan perkiraan laju bicara (puncak energi per detik, pendekatan suku kata).
 * Rekaman tidak disimpan dan tidak dikirim; hanya dua angka ini yang disimpan (VoiceProfileRepository).
 *
 * Ini bukan model tiruan suara. Hasilnya hanya dipakai mengatur pitch dan rate mesin TTS ponsel.
 */
object VoiceProfileAnalyzer {
    const val SAMPLE_RATE = 16_000
    private const val FRAME = 640 // 40 ms
    private const val HOP = 320 // 20 ms
    private const val MIN_LAG = 40 // 400 Hz
    private const val MAX_LAG = 228 // ~70 Hz
    private const val MIN_PEAK_RMS = 300f // kira-kira -40 dBFS; di bawah ini dianggap tidak ada suara
    private const val MIN_VOICED_SECONDS = 0.5f
    private const val SECONDS_PER_HOP = HOP.toFloat() / SAMPLE_RATE

    data class Metrics(val f0Hz: Float, val syllablesPerSec: Float, val voicedSeconds: Float)

    /** Null bila rekaman terlalu pendek, terlalu pelan, atau hampir tidak ada bagian bersuara. */
    fun analyze(pcm: ShortArray): Metrics? {
        if (pcm.size < FRAME * 4) return null
        val frames = (pcm.size - FRAME) / HOP + 1
        val rms = FloatArray(frames)
        val energy = DoubleArray(frames)
        for (i in 0 until frames) {
            var sum = 0.0
            val off = i * HOP
            for (j in 0 until FRAME) {
                val v = pcm[off + j].toDouble()
                sum += v * v
            }
            energy[i] = sum
            rms[i] = sqrt(sum / FRAME).toFloat()
        }
        var peak = 0f
        for (v in rms) if (v > peak) peak = v
        if (peak < MIN_PEAK_RMS) return null
        val gate = peak * 0.15f

        val f0s = ArrayList<Float>()
        var active = 0
        val corr = DoubleArray(MAX_LAG + 1)
        for (i in 0 until frames) {
            if (rms[i] < gate) continue
            active++
            val off = i * HOP
            val r0 = energy[i]
            if (r0 <= 0.0) continue
            var best = 0.0
            var bestLag = 0
            for (lag in MIN_LAG..MAX_LAG) {
                var r = 0.0
                for (j in 0 until FRAME - lag) r += pcm[off + j].toDouble() * pcm[off + j + lag].toDouble()
                val n = r / r0
                corr[lag] = n
                if (n > best) {
                    best = n
                    bestLag = lag
                }
            }
            if (best <= 0.5 || bestLag == 0) continue
            // Hindari galat oktaf: bila separuh/sepertiga/seperempat lag hampir sama kuatnya, pakai yang lebih pendek.
            for (div in 2..4) {
                val cand = (bestLag.toFloat() / div).roundToInt()
                if (cand < MIN_LAG) break
                var localBest = 0.0
                var localLag = cand
                for (l in (cand - 1)..(cand + 1)) {
                    if (l in MIN_LAG..MAX_LAG && corr[l] > localBest) {
                        localBest = corr[l]
                        localLag = l
                    }
                }
                if (localBest > 0.85 * best) {
                    best = localBest
                    bestLag = localLag
                }
            }
            f0s.add(SAMPLE_RATE.toFloat() / bestLag)
        }
        val voicedSeconds = f0s.size * SECONDS_PER_HOP
        if (voicedSeconds < MIN_VOICED_SECONDS) return null
        f0s.sort()
        val f0 = f0s[f0s.size / 2]

        // Perkiraan suku kata: puncak envelope energi yang dihaluskan, minimal 120 ms antarpuncak.
        val smooth = FloatArray(frames)
        for (i in 0 until frames) {
            var s = 0f
            var c = 0
            for (k in (i - 1)..(i + 1)) {
                if (k in 0 until frames) {
                    s += rms[k]
                    c++
                }
            }
            smooth[i] = s / c
        }
        var peaks = 0
        var last = -1000
        for (i in 1 until frames - 1) {
            if (smooth[i] > smooth[i - 1] && smooth[i] >= smooth[i + 1] && smooth[i] > 0.35f * peak && i - last >= 6) {
                peaks++
                last = i
            }
        }
        val activeSeconds = (active * SECONDS_PER_HOP).coerceAtLeast(0.001f)
        return Metrics(f0Hz = f0, syllablesPerSec = peaks / activeSeconds, voicedSeconds = voicedSeconds)
    }

    /** Gabungkan beberapa rekaman: median F0 dan median laju bicara. */
    fun combine(list: List<Metrics>): Metrics? {
        if (list.isEmpty()) return null
        fun median(v: List<Float>): Float = v.sorted().let { it[it.size / 2] }
        return Metrics(
            f0Hz = median(list.map { it.f0Hz }),
            syllablesPerSec = median(list.map { it.syllablesPerSec }),
            voicedSeconds = list.sumOf { it.voicedSeconds.toDouble() }.toFloat(),
        )
    }

    private fun clamp(v: Float, lo: Float, hi: Float) = if (v < lo) lo else if (v > hi) hi else v

    /** Pitch dan rate TTS yang mendekati gaya bicara pengguna (pendekatan kasar, batas dijaga agar tetap wajar). */
    fun toStyle(m: Metrics): VoiceStyleValues = VoiceStyleValues(
        pitch = Math.round(clamp(m.f0Hz / REFERENCE_F0, 0.7f, 1.4f) * 100f) / 100f,
        rate = Math.round(clamp(m.syllablesPerSec / REFERENCE_SPS, 0.85f, 1.15f) * 100f) / 100f,
    )

    const val REFERENCE_F0 = 150f
    const val REFERENCE_SPS = 5.0f

    data class VoiceStyleValues(val pitch: Float, val rate: Float)

}
