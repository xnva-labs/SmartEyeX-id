package com.xnvalabs.smarteyex.data.voice

import android.content.Context
import com.xnvalabs.smarteyex.data.glasses.PhoneTts
import com.xnvalabs.smarteyex.data.glasses.VoiceStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Membacakan teks lewat TTS ponsel dengan nada dan tempo hasil kalibrasi pengguna (bila ada). Gagal diam-diam bila TTS tidak tersedia. */
object VoiceOutput {
    suspend fun speak(context: Context, text: String) {
        if (text.isBlank()) return
        val style = VoiceProfileRepository.aiStyle() ?: VoiceStyle.DEFAULT
        val voice = withContext(Dispatchers.Main) { PhoneTts.synthesize(context.applicationContext, text, style) }
        if (voice != null && voice.isNotEmpty()) PhoneSpeaker.play(voice)
    }
}
