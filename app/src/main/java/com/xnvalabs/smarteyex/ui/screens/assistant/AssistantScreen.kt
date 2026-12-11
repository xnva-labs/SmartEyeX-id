package com.xnvalabs.smarteyex.ui.screens.assistant

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.xnvalabs.smarteyex.data.autoreply.AutoReplyLimits
import com.xnvalabs.smarteyex.data.autoreply.AutoReplyRepository
import com.xnvalabs.smarteyex.data.autoreply.ContactNames
import com.xnvalabs.smarteyex.data.net.CloudGate
import com.xnvalabs.smarteyex.data.notifications.NotificationRepository
import com.xnvalabs.smarteyex.data.voice.AssistantSettings
import com.xnvalabs.smarteyex.data.voice.VoiceCommandRouter
import com.xnvalabs.smarteyex.ui.components.ErrorNote
import com.xnvalabs.smarteyex.ui.components.FormCard
import com.xnvalabs.smarteyex.ui.components.FormField
import com.xnvalabs.smarteyex.ui.components.FormHeader
import com.xnvalabs.smarteyex.ui.components.Pill
import com.xnvalabs.smarteyex.ui.components.PrimaryButton
import com.xnvalabs.smarteyex.ui.components.SecondaryButton
import com.xnvalabs.smarteyex.ui.components.SectionLabel
import com.xnvalabs.smarteyex.ui.theme.AccentOrange
import com.xnvalabs.smarteyex.ui.theme.LightBgWarm
import com.xnvalabs.smarteyex.ui.theme.TextMutedLight
import com.xnvalabs.smarteyex.ui.theme.TextPrimaryLight
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DURATION_HOURS = listOf(1, 4, 8, 0)

private fun hourMinute(ms: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))

private fun dayHourMinute(ms: Long): String = SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date(ms))

/**
 * Asisten: perintah suara (saat Mic ON) dan balas otomatis WhatsApp. Layar ini hanya tampilan dan tombol; semua keputusan ada di
 * [com.xnvalabs.smarteyex.data.voice.TurnPlanner], [com.xnvalabs.smarteyex.data.voice.VoiceCommandExecutor] dan
 * [com.xnvalabs.smarteyex.data.autoreply.AutoReplyPolicy], yang diuji tanpa Android.
 *
 * Balas otomatis tidak pernah menyala sendiri: penjelasan harus disetujui dulu, lalu pemilik memilih kontak dan durasi.
 */
@Composable
fun AssistantScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    AutoReplyRepository.init(context)

    Box(modifier = Modifier.fillMaxSize().background(LightBgWarm)) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FormHeader("Asisten", onBack)
            VoiceCommandsSection()
            AutoReplySection()
            Text(
                "AI bisa salah. Periksa riwayat di atas, dan matikan mode balas otomatis bila kamu tidak ingin ponsel membalas atas namamu.",
                fontSize = 11.sp,
                color = TextMutedLight,
            )
        }
    }
}

@Composable
private fun SwitchRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
            Spacer(modifier = Modifier.height(2.dp))
            Text(description, fontSize = 12.sp, color = TextMutedLight)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = AccentOrange),
        )
    }
}

@Composable
private fun VoiceCommandsSection() {
    val context = LocalContext.current
    var commandsOn by remember { mutableStateOf(AssistantSettings.commandsEnabled(context)) }
    var wakeSaved by remember { mutableStateOf(AssistantSettings.wakeWord(context)) }
    var wakeInput by remember { mutableStateOf(AssistantSettings.wakeWord(context)) }
    var wakeNote by remember { mutableStateOf<String?>(null) }

    SectionLabel("PERINTAH SUARA")
    FormCard {
        SwitchRow(
            title = "Perintah suara",
            description = "Berlaku saat Mic ON. Perintah dijalankan di ponsel; ucapan lain tetap menjadi obrolan dengan XNAI.",
            checked = commandsOn,
        ) { on ->
            commandsOn = on
            AssistantSettings.setCommandsEnabled(context, on)
        }

        FormField(label = "Kata panggil (opsional)", value = wakeInput, onChange = { wakeInput = it })
        SecondaryButton("Simpan kata panggil") {
            val saved = AssistantSettings.setWakeWord(context, wakeInput)
            wakeNote = if (saved.isEmpty() && wakeInput.isNotBlank()) {
                "Kata panggil ditolak: pakai 3 sampai 20 huruf atau angka, paling banyak dua kata."
            } else {
                null
            }
            wakeSaved = saved
            wakeInput = saved
        }
        ErrorNote(wakeNote)
        Text(
            if (wakeSaved.isEmpty()) {
                "Tanpa kata panggil, ucapan yang cocok dengan perintah langsung dijalankan. Bila diisi, perintah hanya dikenali bila " +
                    "diawali kata itu. Pilih kata yang mudah dituliskan oleh pengenal suara, misalnya \"asisten\"."
            } else {
                "Perintah hanya dikenali bila diawali \"$wakeSaved\"."
            },
            fontSize = 12.sp,
            color = TextMutedLight,
        )

        SectionLabel("CONTOH PERINTAH")
        VoiceCommandRouter.HELP.forEach { (phrase, what) ->
            Column {
                Text(phrase, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
                Text(what, fontSize = 12.sp, color = TextMutedLight)
            }
        }
        Text(
            "Musik diputar oleh aplikasi musikmu sendiri (Spotify, YouTube Music, dan sebagainya); SmartEyeX tidak mengunduh atau memutar audio. " +
                "Agar bisa dari latar belakang tanpa menyentuh layar, putar satu lagu dulu supaya aplikasi musiknya aktif dan beri akses notifikasi. " +
                "Bila tidak, kamu akan mendapat notifikasi untuk diketuk.",
            fontSize = 12.sp,
            color = TextMutedLight,
        )
        Text(
            "Saat musik berbunyi, mikrofon ikut menangkapnya. Karena itu asisten hanya menanggapi perintah (atau ucapan yang diawali kata panggil), " +
                "tidak menjawab lirik lagu. Pakai earphone bila ingin berbicara dengan XNAI sambil mendengarkan musik.",
            fontSize = 12.sp,
            color = TextMutedLight,
        )
    }
}

@Composable
private fun AutoReplySection() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasAccess by remember { mutableStateOf(NotificationRepository.isAccessGranted(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) hasAccess = NotificationRepository.isAccessGranted(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            now = System.currentTimeMillis()
        }
    }

    val settings = AutoReplyRepository.settings.value
    val log = AutoReplyRepository.log.value
    val active = settings.isActive(now)
    var durationHours by remember { mutableStateOf(4) }
    var error by remember { mutableStateOf<String?>(null) }
    var contactInput by remember { mutableStateOf("") }
    var batteryNote by remember { mutableStateOf<String?>(null) }

    SectionLabel("BALAS OTOMATIS WHATSAPP")
    FormCard {
        if (!settings.acknowledged) {
            val lim = AutoReplyLimits()
            Text("Sebelum menyalakan, ketahui hal ini", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
            listOf(
                "Saat mode ini aktif dan layar ponsel mati, XNAI membalas pesan WhatsApp dari kontak yang kamu pilih, atas namamu.",
                "Isi pesan dari kontak itu dikirim ke server XNAI dan penyedia model AI untuk membuat balasan. Server tidak menyimpannya.",
                "Setiap balasan diawali penanda bahwa itu balasan otomatis dari asisten AI.",
                "AI bisa salah. Balasan dibatasi: jeda ${lim.minGapPerContactMs / 60_000} menit per kontak, paling banyak " +
                    "${lim.maxPerContactPerHour} per jam per kontak dan ${lim.maxPerDay} per hari. Pesan tentang kode, sandi, atau uang tidak dibalas.",
                "Grup, ringkasan notifikasi, dan pesan yang hanya gambar, suara, atau berkas tidak dibalas.",
                "Mode ini mati sendiri sesuai durasi yang kamu pilih. Ada notifikasi saat aktif, dan kamu bisa mematikannya kapan saja, termasuk dengan suara.",
                "Bila kontak menulis hal yang terdengar sangat berat, asisten hanya mengirim teks bantuan yang tetap dan memberi tahu kamu.",
                "WhatsApp bisa membatasi otomatisasi seperti ini. Risikonya ada padamu.",
            ).forEach { line -> Text("• $line", fontSize = 12.sp, color = TextMutedLight) }
            PrimaryButton("Saya mengerti dan setuju") { AutoReplyRepository.acknowledge() }
            return@FormCard
        }

        Text(
            when {
                active && settings.expiresAtMs > 0L -> "AKTIF sampai ${hourMinute(settings.expiresAtMs)}"
                active -> "AKTIF sampai kamu matikan"
                else -> "MATI"
            },
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) AccentOrange else TextPrimaryLight,
        )

        if (active) {
            SecondaryButton("Matikan balas otomatis") {
                AutoReplyRepository.disable(context)
                error = null
            }
        } else {
            SectionLabel("DURASI")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DURATION_HOURS.forEach { h ->
                    Pill(if (h == 0) "Sampai dimatikan" else "$h jam", durationHours == h) { durationHours = h }
                }
            }
            PrimaryButton("Aktifkan balas otomatis") {
                error = AutoReplyRepository.enable(context, durationHours * 60 * 60_000L)
            }
        }
        ErrorNote(error)

        if (!hasAccess) {
            Text("Akses notifikasi untuk SmartEyeX belum diberikan. Tanpa itu pesan WhatsApp tidak terbaca.", fontSize = 12.sp, color = AccentOrange)
            SecondaryButton("Beri akses notifikasi") {
                try {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                } catch (_: ActivityNotFoundException) {
                    error = "Pengaturan akses notifikasi tidak bisa dibuka di perangkat ini."
                }
            }
        }
        CloudGate.check()?.let { Text(it, fontSize = 12.sp, color = AccentOrange) }

        SectionLabel("KONTAK YANG BOLEH DIBALAS")
        if (settings.contacts.isEmpty()) {
            Text("Belum ada. Pilih dari pengirim terbaru di bawah, atau ketik nama persis seperti tampil di WhatsApp.", fontSize = 12.sp, color = TextMutedLight)
        }
        settings.contacts.forEach { name ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(name, fontSize = 14.sp, color = TextPrimaryLight, modifier = Modifier.weight(1f))
                Text(
                    "Hapus",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentOrange,
                    modifier = Modifier.clickable { AutoReplyRepository.update { it.withoutContact(name) } }.padding(start = 12.dp),
                )
            }
        }

        val chosen = settings.contacts.map { ContactNames.key(it) }.toSet()
        val recent = NotificationRepository.notifications.value
            .filter { it.app.startsWith("WhatsApp", ignoreCase = true) }
            .map { ContactNames.display(it.sender) }
            .filter { it.isNotEmpty() && ContactNames.key(it) !in chosen }
            .distinctBy { ContactNames.key(it) }
            .take(6)
        if (recent.isNotEmpty()) {
            SectionLabel("PENGIRIM TERBARU (ketuk untuk menambah)")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.forEach { name -> Pill(name, false) { AutoReplyRepository.update { it.withContact(name) } } }
            }
        }

        FormField(label = "Nama kontak (persis seperti di WhatsApp)", value = contactInput, onChange = { contactInput = it })
        SecondaryButton("Tambah kontak") {
            AutoReplyRepository.update { it.withContact(contactInput) }
            contactInput = ""
        }
        Text(
            "Kontak yang belum kamu simpan tampil sebagai nomor telepon dan tidak dibalas, kecuali kamu menambahkan nomor itu sendiri. " +
                "Nama di notifikasi bisa diubah pengirimnya, jadi pilih hanya orang yang kamu percaya.",
            fontSize = 12.sp,
            color = TextMutedLight,
        )

        SwitchRow(
            title = "Hanya saat layar mati",
            description = "Bila kamu sedang memegang ponsel, kamu membalas sendiri.",
            checked = settings.onlyWhenScreenOff,
        ) { on -> AutoReplyRepository.update { it.copy(onlyWhenScreenOff = on) } }

        SwitchRow(
            title = "Balas semua kontak tersimpan",
            description = "Awas: membalas siapa pun yang tersimpan di kontakmu, bukan hanya yang dipilih di atas. Grup tetap tidak dibalas.",
            checked = settings.allowSavedContacts,
        ) { on -> AutoReplyRepository.update { it.copy(allowSavedContacts = on) } }

        SectionLabel("ISI BALASAN")
        FormField(
            label = "Namamu (dipakai pada penanda dan agar AI tahu atas nama siapa)",
            value = settings.ownerName,
            onChange = { v -> AutoReplyRepository.update { it.copy(ownerName = v) } },
        )
        FormField(
            label = "Gaya bicara (opsional, contoh: santai dan singkat)",
            value = settings.style,
            onChange = { v -> AutoReplyRepository.update { it.copy(style = v) } },
        )
        FormField(
            label = "Catatan untuk AI (opsional, contoh: aku sedang menyetir, nanti kubalas)",
            value = settings.note,
            onChange = { v -> AutoReplyRepository.update { it.copy(note = v) } },
        )
        FormField(
            label = "Penanda di awal tiap balasan ({nama} diganti namamu)",
            value = settings.disclosure,
            onChange = { v -> AutoReplyRepository.update { it.copy(disclosure = v) } },
        )
        Text(
            "Yang akan terkirim: ${settings.disclosureText()}\nPenanda harus menyebut \"otomatis\", \"AI\", \"bot\", atau \"asisten\"; kalau tidak, teks bawaan dipakai. Penanda selalu dikirim.",
            fontSize = 12.sp,
            color = TextMutedLight,
        )

        SectionLabel("AGAR BERJALAN SAAT LAYAR MATI")
        Text(
            "Hemat baterai Android bisa menunda pesan saat layar mati. Buka pengaturannya lalu pilih SmartEyeX: Tidak dibatasi. " +
                "Belum terbukti di semua merek ponsel; coba dulu dengan satu kontak.",
            fontSize = 12.sp,
            color = TextMutedLight,
        )
        SecondaryButton("Buka pengaturan hemat baterai") {
            try {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                batteryNote = null
            } catch (_: ActivityNotFoundException) {
                batteryNote = "Pengaturan hemat baterai tidak bisa dibuka di perangkat ini. Cari manual di Pengaturan > Aplikasi > SmartEyeX > Baterai."
            }
        }
        ErrorNote(batteryNote)

        SectionLabel("RIWAYAT")
        if (log.isEmpty()) {
            Text("Belum ada. Riwayat tidak berisi isi pesan siapa pun.", fontSize = 12.sp, color = TextMutedLight)
        }
        log.take(10).forEach { e ->
            Text(
                "${dayHourMinute(e.atMs)} · ${e.contact} · ${e.outcome}" + if (e.detail.isNotBlank()) ": ${e.detail}" else "",
                fontSize = 12.sp,
                color = TextPrimaryLight,
            )
        }
        if (log.isNotEmpty()) {
            Text(
                "Hapus riwayat",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = AccentOrange,
                modifier = Modifier.clickable { AutoReplyRepository.clearLog() },
            )
        }
    }
}
