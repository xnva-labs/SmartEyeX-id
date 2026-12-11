package com.xnvalabs.smarteyex.ui.screens.onboarding

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.xnvalabs.smarteyex.data.privacy.PrivacyRepository
import com.xnvalabs.smarteyex.data.voice.MicRecorder
import com.xnvalabs.smarteyex.data.voice.VoiceProfileAnalyzer
import com.xnvalabs.smarteyex.data.voice.VoiceProfileRepository
import com.xnvalabs.smarteyex.ui.theme.AccentOrange
import com.xnvalabs.smarteyex.ui.theme.LightBgWarm
import com.xnvalabs.smarteyex.ui.theme.LightSurface
import com.xnvalabs.smarteyex.ui.theme.TextMutedLight
import com.xnvalabs.smarteyex.ui.theme.TextPrimaryLight
import kotlinx.coroutines.launch

/** Kalimat latihan. Beragam bunyi vokal dan konsonan supaya nada dan tempo terukur; dipilih acak tiap sesi. */
val CALIBRATION_SENTENCES = listOf(
    "Hari ini cuaca cerah, aku mau jalan sebentar ke pasar.",
    "Tolong ingatkan aku nanti sore untuk menelepon ibu.",
    "Kemarin kami makan nasi goreng di dekat stasiun kota.",
    "Aku suka mendengarkan musik sambil membaca buku baru.",
    "Besok pagi ada rapat penting jam sembilan di kantor.",
    "Adik bermain bola di lapangan belakang rumah bersama teman.",
    "Terima kasih sudah membantu aku menyelesaikan tugas ini.",
    "Kalau hujan turun, kita tunggu saja di warung kopi.",
)

private const val SENTENCES_PER_SESSION = 3
private const val RECORD_SECONDS = 6

/**
 * Kalibrasi suara (rencana v2, Fase 2): pengguna membaca tiga kalimat acak; aplikasi mengukur nada dan tempo
 * bicara di ponsel, lalu menyimpan hanya dua angka (VoiceProfileRepository). Rekaman tidak disimpan dan tidak dikirim.
 * Hasilnya dipakai mengatur pitch dan rate suara balasan AI. Ini pendekatan, bukan tiruan suara persis.
 */
@Composable
fun VoiceCalibrationScreen(onDone: () -> Unit, onSkip: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sentences = remember { CALIBRATION_SENTENCES.shuffled().take(SENTENCES_PER_SESSION) }
    var index by remember { mutableStateOf(0) }
    val results = remember { mutableStateOf(listOf<VoiceProfileAnalyzer.Metrics>()) }
    var recording by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (!granted) message = "Izin mikrofon ditolak. Kamu bisa mengaktifkannya di pengaturan Android."
    }
    val micAllowed = PrivacyRepository.settings.value.microphoneEnabled

    fun record() {
        if (recording) return
        recording = true
        message = "Merekam… baca kalimatnya sekarang."
        scope.launch {
            val pcm = MicRecorder.recordPcm(RECORD_SECONDS)
            val m = pcm?.let { VoiceProfileAnalyzer.analyze(it) }
            recording = false
            if (m == null) {
                message = "Suaramu kurang terdengar. Coba lagi di tempat yang lebih tenang, dengan jarak lebih dekat."
                return@launch
            }
            results.value = results.value + m
            if (index + 1 >= sentences.size) {
                val combined = VoiceProfileAnalyzer.combine(results.value)
                if (combined == null) {
                    message = "Kalibrasi gagal. Coba ulangi."
                } else {
                    runCatching { VoiceProfileRepository.save(combined) }
                        .onSuccess { onDone() }
                        .onFailure { message = it.message ?: "Profil suara gagal disimpan." }
                }
            } else {
                index += 1
                message = null
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(LightBgWarm).padding(horizontal = 20.dp, vertical = 28.dp)) {
        Text("Kalibrasi suara", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "Baca ${sentences.size} kalimat agar AI bisa menyesuaikan nada dan tempo bicaranya dengan suaramu. " +
                "Rekaman diproses di ponsel, tidak disimpan, dan tidak dikirim ke server. Yang disimpan hanya dua angka (nada dan tempo), terenkripsi, dan bisa dihapus kapan saja.",
            fontSize = 12.sp,
            color = TextMutedLight,
        )
        Spacer(modifier = Modifier.height(16.dp))

        when {
            !micAllowed -> {
                Text("Mikrofon sedang OFF di Privacy Control.", fontSize = 13.sp, color = AccentOrange)
                Spacer(modifier = Modifier.height(8.dp))
                ActionButton("Nyalakan mikrofon") { PrivacyRepository.setMicrophoneEnabled(true) }
            }
            !hasPermission -> {
                Text("Aplikasi perlu izin mikrofon dari Android.", fontSize = 13.sp, color = TextPrimaryLight)
                Spacer(modifier = Modifier.height(8.dp))
                ActionButton("Izinkan mikrofon") { launcher.launch(Manifest.permission.RECORD_AUDIO) }
            }
            else -> {
                Text("Kalimat ${index + 1} dari ${sentences.size}", fontSize = 11.sp, color = TextMutedLight, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    sentences[index],
                    fontSize = 17.sp,
                    color = TextPrimaryLight,
                    modifier = Modifier.fillMaxWidth().background(LightSurface, RoundedCornerShape(14.dp)).padding(16.dp),
                )
                Spacer(modifier = Modifier.height(12.dp))
                ActionButton(if (recording) "Merekam…" else "Mulai rekam ($RECORD_SECONDS detik)") { record() }
            }
        }

        message?.let {
            Spacer(modifier = Modifier.height(10.dp))
            Text(it, fontSize = 12.sp, color = TextMutedLight)
        }
        if (onSkip != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Text("Lewati dulu", fontSize = 13.sp, color = AccentOrange, modifier = Modifier.clickable(enabled = !recording) { onSkip() })
        }
    }
}

@Composable
private fun ActionButton(label: String, onClick: () -> Unit) {
    Text(
        label,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        color = AccentOrange,
        modifier = Modifier
            .fillMaxWidth()
            .background(LightSurface, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(16.dp),
    )
}
