package com.xnvalabs.smarteyex.data.voice

import android.content.Context
import android.media.AudioManager
import android.util.Base64
import com.xnvalabs.smarteyex.data.glasses.GlassesProtocol
import com.xnvalabs.smarteyex.data.glasses.PhoneTts
import com.xnvalabs.smarteyex.data.glasses.VoiceStyle
import com.xnvalabs.smarteyex.data.live.LiveVisionRepository
import com.xnvalabs.smarteyex.data.net.ApiClient
import com.xnvalabs.smarteyex.data.net.CloudGate
import com.xnvalabs.smarteyex.data.privacy.PrivacyRepository
import com.xnvalabs.smarteyex.data.xnai.CrisisGuard
import com.xnvalabs.smarteyex.data.xnai.XnaiMessage
import com.xnvalabs.smarteyex.data.xnai.XnaiRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Satu giliran percakapan suara lewat ponsel (mode HP, rencana v2 Fase 3): potongan ucapan, ucapan menjadi teks (STT di server),
 * jawaban XNAI, lalu suara balasan di speaker ponsel dengan nada dan tempo hasil kalibrasi pengguna.
 * Pemeriksaan krisis berjalan di XnaiRepository sebelum jaringan, jadi balasan krisis statis tetap dibacakan.
 *
 * Setelah transkripsi, [TurnPlanner] memutuskan: obrolan, perintah suara ([VoiceCommandRouter]), pertanyaan tentang kamera live, atau
 * diabaikan (musik sedang berbunyi dan ucapan itu bukan perintah). Ucapan krisis selalu ke obrolan.
 */
object PhoneVoiceAssistant {
    sealed class Outcome {
        data class Replied(val heard: String, val reply: String, val crisis: Boolean) : Outcome()
        data class MicOff(val heard: String) : Outcome()
        data object NothingHeard : Outcome()

        /** [fatal] true: layanan harus berhenti (izin dicabut), bukan sekadar gagal sekali. */
        data class Failed(val message: String, val fatal: Boolean) : Outcome()
    }

    private val history = ArrayList<XnaiMessage>()

    fun resetHistory() = history.clear()

    suspend fun handle(context: Context, pcm: ShortArray): Outcome {
        if (!PrivacyRepository.settings.value.microphoneEnabled) {
            return Outcome.Failed("Microphone OFF di Privacy Control, mic dimatikan.", fatal = true)
        }
        CloudGate.check()?.let { return Outcome.Failed("$it Mic dimatikan.", fatal = true) }

        val heard = try {
            val wav = GlassesProtocol.pcmToWav(pcm, VoiceProfileAnalyzer.SAMPLE_RATE)
            val body = JSONObject().put("audioBase64", Base64.encodeToString(wav, Base64.NO_WRAP)).put("language", "id")
            ApiClient.call("POST", "/v1/xnai/transcribe", body).getString("text").trim()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Outcome.Failed(ApiClient.describe(e), fatal = false)
        }
        if (heard.isEmpty()) return Outcome.NothingHeard
        if (VoiceCommands.isMicOff(heard)) return Outcome.MicOff(heard)

        val plan = TurnPlanner.plan(
            heard = heard,
            crisisLevel = CrisisGuard.assess(heard),
            liveSpeech = LiveVisionRepository.wantsSpeech(heard),
            commandsEnabled = AssistantSettings.commandsEnabled(context),
            wakeWord = AssistantSettings.wakeWord(context).ifEmpty { null },
            musicActive = context.getSystemService(AudioManager::class.java)?.isMusicActive == true,
        )
        when (plan) {
            TurnPlanner.Plan.Ignore -> return Outcome.NothingHeard
            TurnPlanner.Plan.LiveQuestion -> return answerLive(context, heard)
            is TurnPlanner.Plan.Run -> {
                val said = VoiceCommandExecutor.execute(plan.command, AndroidCommandHost(context))
                VoiceOutput.speak(context, said)
                return Outcome.Replied(heard, said, crisis = false)
            }
            TurnPlanner.Plan.Chat -> Unit
        }

        val reply = XnaiRepository.sendMessageDetailed(heard, history.toList(), "RELAX").getOrElse {
            return Outcome.Failed(it.message ?: "XNAI gagal menjawab.", fatal = false)
        }
        history.add(XnaiMessage("user", heard))
        history.add(XnaiMessage("assistant", reply.text))
        while (history.size > 12) history.removeAt(0)

        val style = VoiceProfileRepository.aiStyle() ?: VoiceStyle.DEFAULT
        val voice = withContext(Dispatchers.Main) { PhoneTts.synthesize(context.applicationContext, reply.text, style) }
        if (voice != null && voice.isNotEmpty()) PhoneSpeaker.play(voice)
        return Outcome.Replied(heard, reply.text, reply.crisis)
    }

    /**
     * Pertanyaan yang diucapkan saat kamera live aktif. Kegagalan dibacakan sebagai kalimat pendek dan dihitung sebagai giliran biasa
     * (bukan kegagalan beruntun yang mematikan mic): kamera live yang kehabisan kuota tidak boleh ikut mematikan mikrofon.
     * Jawaban dan pertanyaan ini tidak masuk riwayat obrolan; ingatannya ada di memori jangka pendek kamera live.
     */
    private suspend fun answerLive(context: Context, heard: String): Outcome {
        val result = LiveVisionRepository.ask(heard)
        val answer = result.getOrNull()
        val text = answer?.text ?: ("Kamera live belum bisa menjawab. " + (result.exceptionOrNull()?.message ?: "Coba lagi sebentar."))
        VoiceOutput.speak(context, text)
        return Outcome.Replied(heard, text, answer?.crisis == true)
    }
}
