package com.xnvalabs.smarteyex.data.voice

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import com.xnvalabs.smarteyex.data.glasses.VoiceStyle
import com.xnvalabs.smarteyex.data.security.SecureStore
import org.json.JSONObject

/**
 * Profil suara pengguna: hanya dua angka hasil [VoiceProfileAnalyzer] (nada dasar dan laju bicara),
 * disimpan terenkripsi (Android Keystore) di ponsel. Tidak ada rekaman yang disimpan, tidak ada yang dikirim ke server.
 * Dihapus lewat [clear] (Privacy Control).
 */
object VoiceProfileRepository {
    private const val PREFS = "smarteyex_voice_profile"
    private const val KEY = "profile"
    private const val AAD = "voice-profile"

    data class Profile(val f0Hz: Float, val syllablesPerSec: Float, val createdAt: Long)

    private lateinit var prefs: SharedPreferences
    private var initialized = false

    var profile = mutableStateOf<Profile?>(null)
        private set

    fun init(context: Context) {
        if (initialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        profile.value = runCatching {
            val blob = prefs.getString(KEY, null) ?: return@runCatching null
            val json = JSONObject(SecureStore.decrypt(blob, AAD) ?: return@runCatching null)
            Profile(json.getDouble("f0").toFloat(), json.getDouble("sps").toFloat(), json.optLong("at", 0L))
        }.getOrNull()
        initialized = true
    }

    fun save(metrics: VoiceProfileAnalyzer.Metrics) {
        val p = Profile(metrics.f0Hz, metrics.syllablesPerSec, System.currentTimeMillis())
        val json = JSONObject().put("f0", p.f0Hz.toDouble()).put("sps", p.syllablesPerSec.toDouble()).put("at", p.createdAt)
        check(prefs.edit().putString(KEY, SecureStore.encrypt(json.toString(), AAD)).commit()) { "Profil suara gagal disimpan." }
        profile.value = p
    }

    fun clear() {
        prefs.edit().remove(KEY).apply()
        profile.value = null
    }

    /** Gaya TTS untuk suara AI. Null bila pengguna belum kalibrasi. */
    fun aiStyle(): VoiceStyle? = profile.value?.let {
        val v = VoiceProfileAnalyzer.toStyle(VoiceProfileAnalyzer.Metrics(it.f0Hz, it.syllablesPerSec, 0f))
        VoiceStyle(v.pitch, v.rate)
    }
}
