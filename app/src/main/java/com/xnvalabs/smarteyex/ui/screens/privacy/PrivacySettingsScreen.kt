package com.xnvalabs.smarteyex.ui.screens.privacy

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnvalabs.smarteyex.data.auth.AuthRepository
import com.xnvalabs.smarteyex.data.auth.BiometricAuth
import com.xnvalabs.smarteyex.data.reengage.ReEngagementRepository
import com.xnvalabs.smarteyex.data.voice.VoiceProfileRepository
import com.xnvalabs.smarteyex.data.memory.MemoryRepository
import com.xnvalabs.smarteyex.data.memory.PersonalDataSyncRepository
import com.xnvalabs.smarteyex.data.privacy.PrivacyRepository
import com.xnvalabs.smarteyex.ui.theme.AccentOrange
import com.xnvalabs.smarteyex.ui.theme.LightBgWarm
import com.xnvalabs.smarteyex.ui.theme.LightSurface
import com.xnvalabs.smarteyex.ui.theme.TextMutedLight
import com.xnvalabs.smarteyex.ui.theme.TextPrimaryLight

private data class ToggleRow(
    val label: String,
    val description: String,
    val checked: Boolean,
    val onToggle: (Boolean) -> Unit,
    val enabled: Boolean = true,
)

/**
 * Privacy Control Screen — Tahap 1 of the MVP build order (see
 * "Ringkasan Prioritas" sheet: Privacy → Memory → Backend XNAI → Camera).
 * Every toggle here maps 1:1 to a [PrivacyRepository] field; nothing else
 * in the app may touch camera/mic/memory/cloud/face-recognition data
 * without checking these first.
 *
 * "Hapus semua memori & reset izin" wipes [MemoryRepository] too, via
 * the onClearMemory hook (Tahap 2).
 *
 * User Authentication section (feature #26) added afterward: PIN is
 * fully optional (this feature is non-MVP) — [onSetPin] routes to
 * MainActivity's PinLockScreen in SETUP mode; removing an existing PIN
 * happens right here, same pattern as the memory wipe button, since it
 * needs no multi-step flow.
 *
 * [onBack] fires from the "‹" button. [onSetPin] fires from "Set PIN".
 */
@Composable
fun PrivacySettingsScreen(
    onBack: () -> Unit,
    onSetPin: () -> Unit,
    onOpenAccount: () -> Unit = {},
    onCalibrateVoice: () -> Unit = {},
) {
    val context = LocalContext.current
    var biometricOn by remember { mutableStateOf(AuthRepository.isBiometricEnabled()) }
    var biometricMessage by remember { mutableStateOf<String?>(null) }
    val voiceProfile = VoiceProfileRepository.profile.value
    val reEngageOn = ReEngagementRepository.enabled.value
    val settings = PrivacyRepository.settings.value
    val pinSet = AuthRepository.isPinSet()
    val scope = rememberCoroutineScope()
    var syncBusy by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf("") }
    var memoryWipeError by remember { mutableStateOf<String?>(null) }

    val rows = listOf(
        ToggleRow(
            label = "Camera",
            description = "Izinkan SmartEyeX mengakses kamera untuk computer vision & OCR.",
            checked = settings.cameraEnabled,
            onToggle = PrivacyRepository::setCameraEnabled,
        ),
        ToggleRow(
            label = "Microphone",
            description = "Izinkan SmartEyeX mendengar voice command & percakapan.",
            checked = settings.microphoneEnabled,
            onToggle = PrivacyRepository::setMicrophoneEnabled,
        ),
        ToggleRow(
            label = "Memory",
            description = "Izinkan SmartEyeX menyimpan memori pribadi (orang, catatan, jadwal).",
            checked = settings.memoryEnabled,
            onToggle = PrivacyRepository::setMemoryEnabled,
        ),
        ToggleRow(
            label = "Memory + Reminder Cloud Sync",
            description = "Sinkronisasi dua arah Memory dan Reminder pada akun Personal ini. Mematikan izin menghentikan sinkronisasi; data yang sudah tersimpan di server tetap ada sampai dihapus secara terpisah.",
            checked = settings.memorySyncEnabled,
            enabled = !syncBusy,
            onToggle = { enabled ->
                if (!syncBusy) scope.launch {
                    syncBusy = true
                    syncMessage = "Memperbarui izin sinkronisasi..."
                    val result = PersonalDataSyncRepository.setConsent(enabled)
                    syncMessage = result.fold(
                        onSuccess = { if (enabled) "Izin aktif. ${it?.memoryApplied ?: 0} memori dan ${it?.remindersApplied ?: 0} pengingat diperbarui." else "Sinkronisasi cloud dinonaktifkan. Data lokal tetap ada; salinan server tidak dihapus otomatis." },
                        onFailure = { "Gagal: ${it.message ?: "kesalahan tidak diketahui"}" },
                    )
                    syncBusy = false
                }
            },
        ),
        ToggleRow(
            label = "Cloud Processing",
            description = "Izinkan pertanyaan kompleks diproses lewat cloud AI, bukan cuma on-device.",
            checked = settings.cloudProcessingEnabled,
            onToggle = PrivacyRepository::setCloudProcessingEnabled,
        ),
        ToggleRow(
            label = "Face Recognition",
            description = "Izinkan SmartEyeX mengenali wajah orang yang sudah kamu daftarkan.",
            checked = settings.faceRecognitionEnabled,
            onToggle = PrivacyRepository::setFaceRecognitionEnabled,
        ),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LightBgWarm),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "‹",
                    fontSize = 26.sp,
                    color = TextPrimaryLight,
                    modifier = Modifier
                        .clickable { onBack() }
                        .padding(end = 12.dp),
                )
                Text("Privacy Control", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Semua OFF secara default. Kamu yang tentuin apa yang boleh SmartEyeX akses.",
                fontSize = 13.sp,
                color = TextMutedLight,
            )

            Spacer(modifier = Modifier.height(20.dp))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEach { row ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LightSurface, RoundedCornerShape(14.dp))
                            .padding(16.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(row.description, fontSize = 12.sp, color = TextMutedLight)
                        }
                        Switch(
                            checked = row.checked,
                            enabled = row.enabled,
                            onCheckedChange = row.onToggle,
                            colors = SwitchDefaults.colors(checkedTrackColor = AccentOrange),
                        )
                    }
                }
            }

            if (settings.memorySyncEnabled) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().background(LightSurface, RoundedCornerShape(14.dp)).padding(16.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sinkronisasi manual", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
                        Text(if (syncBusy) "Sedang menyinkronkan..." else "Coba ulang setelah perangkat kembali online.", fontSize = 12.sp, color = TextMutedLight)
                    }
                    Text(
                        "Sinkronkan",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentOrange,
                        modifier = Modifier.clickable(enabled = !syncBusy) {
                            scope.launch {
                                syncBusy = true
                                syncMessage = "Sinkronisasi berjalan..."
                                syncMessage = runCatching { PersonalDataSyncRepository.syncAll() }
                                    .fold({ "Selesai: ${it.memoryApplied} memori dan ${it.remindersApplied} pengingat." }, { "Gagal: ${it.message ?: "kesalahan tidak diketahui"}" })
                                syncBusy = false
                            }
                        }.padding(start = 8.dp),
                    )
                }
            }
            if (syncMessage.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(syncMessage, fontSize = 12.sp, color = TextMutedLight)
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text("USER AUTHENTICATION", fontSize = 11.sp, color = TextMutedLight, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LightSurface, RoundedCornerShape(14.dp))
                    .padding(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("PIN Lock", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
                    Text(
                        if (pinSet) "Aktif — app terkunci tiap dibuka" else "Belum diaktifkan",
                        fontSize = 12.sp,
                        color = TextMutedLight,
                    )
                }
                Text(
                    if (pinSet) "Hapus PIN" else "Set PIN",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentOrange,
                    modifier = Modifier.clickable {
                        if (pinSet) AuthRepository.clearPin() else onSetPin()
                    },
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LightSurface, RoundedCornerShape(14.dp))
                    .padding(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Kunci sidik jari", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
                    Text(
                        biometricMessage ?: if (biometricOn) "Aktif — sidik jari atau kunci layar saat app dibuka" else "Belum diaktifkan",
                        fontSize = 12.sp,
                        color = TextMutedLight,
                    )
                }
                Text(
                    if (biometricOn) "Matikan" else "Aktifkan",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentOrange,
                    modifier = Modifier.clickable {
                        if (biometricOn) {
                            AuthRepository.setBiometricEnabled(false)
                            biometricOn = false
                            biometricMessage = null
                        } else if (!BiometricAuth.isAvailable(context)) {
                            biometricMessage = "Atur sidik jari atau kunci layar di pengaturan Android dulu."
                        } else {
                            BiometricAuth.prompt(
                                context = context,
                                title = "Aktifkan kunci SmartEyeX",
                                subtitle = "Konfirmasi dengan sidik jari atau kunci layar",
                                onSuccess = {
                                    AuthRepository.setBiometricEnabled(true)
                                    biometricOn = true
                                    biometricMessage = null
                                },
                                onError = { biometricMessage = it },
                            )
                        }
                    },
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LightSurface, RoundedCornerShape(14.dp))
                    .padding(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Sapaan XNAI", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
                    Text(
                        if (reEngageOn) "Aktif — pesan singkat bila lama tidak dipakai (maks 1 per hari, tidak malam hari)" else "Mati — tidak ada pesan",
                        fontSize = 12.sp,
                        color = TextMutedLight,
                    )
                }
                Text(
                    if (reEngageOn) "Matikan" else "Aktifkan",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentOrange,
                    modifier = Modifier.clickable { ReEngagementRepository.setEnabled(context, !reEngageOn) },
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LightSurface, RoundedCornerShape(14.dp))
                    .padding(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Profil suara", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
                    Text(
                        if (voiceProfile != null) "Tersimpan di ponsel (nada dan tempo saja, tanpa rekaman)" else "Belum dikalibrasi",
                        fontSize = 12.sp,
                        color = TextMutedLight,
                    )
                }
                Text(
                    if (voiceProfile != null) "Ulangi" else "Kalibrasi",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentOrange,
                    modifier = Modifier.clickable { onCalibrateVoice() },
                )
                if (voiceProfile != null) {
                    Text(
                        "  Hapus",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentOrange,
                        modifier = Modifier.clickable { VoiceProfileRepository.clear() },
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LightSurface, RoundedCornerShape(14.dp))
                    .clickable { onOpenAccount() }
                    .padding(16.dp),
            ) {
                Text(
                    "Akun & Server (masuk, keluar, hapus akun)",
                    fontSize = 14.sp,
                    color = AccentOrange,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            memoryWipeError?.let {
                Text(it, fontSize = 12.sp, color = AccentOrange)
                Spacer(modifier = Modifier.height(8.dp))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LightSurface, RoundedCornerShape(14.dp))
                    .clickable {
                        memoryWipeError = null
                        runCatching {
                            PrivacyRepository.clearAllData(onClearMemory = MemoryRepository::deleteAll)
                        }.onFailure { memoryWipeError = it.message ?: "Data Memory tidak dapat dihapus dengan aman." }
                    }
                    .padding(16.dp),
            ) {
                Text(
                    "Hapus semua memori & reset izin",
                    fontSize = 14.sp,
                    color = AccentOrange,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
