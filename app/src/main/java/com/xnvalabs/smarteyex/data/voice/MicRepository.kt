package com.xnvalabs.smarteyex.data.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.xnvalabs.smarteyex.data.net.CloudGate
import com.xnvalabs.smarteyex.data.privacy.PrivacyRepository
import com.xnvalabs.smarteyex.service.MicService

/**
 * Tombol mic ON/OFF (rencana v2, Fase 3; keputusan pengguna: "kalau sudah ON mic menyala terus, kalau OFF tidak pernah menyala").
 *
 * - ON berarti [MicService] (foreground service bertipe microphone) berjalan dan mendengarkan terus sampai dimatikan.
 * - OFF berarti tidak ada yang mendengarkan, tanpa kata panggil dan tanpa pemicu otomatis apa pun.
 * - Mic TIDAK menyala sendiri setelah restart ponsel atau setelah proses dihentikan sistem. Setelah restart, pengguna hanya
 *   mendapat notifikasi "Ketuk untuk menyalakan"; Android 14+ juga melarang layanan mic dimulai dari BOOT_COMPLETED.
 * - Dimatikan dari notifikasi (tombol Matikan), dari tombol di aplikasi, dengan perintah suara "matikan mic", atau otomatis
 *   bila izin dicabut.
 */
object MicRepository {
    const val EXTRA_RESUME_MIC = "smarteyex_resume_mic"
    private const val PREFS = "smarteyex_mic"
    private const val KEY_WANTED = "wanted_on"
    private const val LOG_LIMIT = 20

    private lateinit var prefs: SharedPreferences
    private var initialized = false

    /** Nyata: true hanya selama [MicService] benar-benar berjalan di proses ini. */
    var isOn = mutableStateOf(false)
        private set
    var message = mutableStateOf<String?>(null)
        private set

    /** Pengguna mengetuk notifikasi "nyalakan lagi" setelah restart: UI diminta menawarkan penyalaan. */
    var resumeRequested = mutableStateOf(false)

    /** Transkrip percakapan sesi ini; hanya di memori dan dikosongkan saat mic OFF. */
    val log = mutableStateListOf<String>()

    fun init(context: Context) {
        if (initialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        initialized = true
        // Proses baru berarti layanan tidak berjalan. Bila terakhir pengguna menyalakannya, jangan menyalakan sendiri.
        if (prefs.getBoolean(KEY_WANTED, false) && !MicService.running) {
            message.value = "Mic mati karena aplikasi dihentikan. Nyalakan lagi bila perlu."
            prefs.edit().putBoolean(KEY_WANTED, false).apply()
        }
    }

    /** Dipakai BootReceiver: apakah mic sedang ON saat ponsel dimatikan. Setelah dibaca, penanda dihapus. */
    fun consumeWantedFlag(context: Context): Boolean {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val was = p.getBoolean(KEY_WANTED, false)
        if (was) p.edit().putBoolean(KEY_WANTED, false).apply()
        return was
    }

    private fun hasMicPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Pengaturan yang harus sudah benar sebelum meminta izin Android: Privacy Control dan server. */
    fun settingsError(): String? {
        if (!PrivacyRepository.settings.value.microphoneEnabled) return "Microphone OFF di Privacy Control. Nyalakan dulu di sana."
        CloudGate.check()?.let { return "$it Mic butuh server untuk mengenali ucapan." }
        return null
    }

    /** Izin Android yang masih kurang. Notifikasi wajib agar tombol Matikan selalu terlihat. */
    fun missingPermissions(context: Context): List<String> = buildList {
        if (!hasMicPermission(context)) add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** Syarat menyalakan. Mengembalikan alasan penolakan, atau null bila boleh. */
    fun preconditionError(context: Context): String? {
        settingsError()?.let { return it }
        if (!hasMicPermission(context)) return "Izin mikrofon dari Android belum diberikan."
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return "Izinkan notifikasi dulu supaya kamu selalu bisa mematikan mic dari notifikasi."
        }
        return null
    }

    /** Dipanggil dari UI yang sedang tampil di layar. Mengembalikan pesan galat, atau null bila layanan dimulai. */
    fun requestOn(context: Context): String? {
        preconditionError(context)?.let {
            message.value = it
            return it
        }
        val app = context.applicationContext
        return try {
            ContextCompat.startForegroundService(app, Intent(app, MicService::class.java))
            prefs.edit().putBoolean(KEY_WANTED, true).apply()
            message.value = null
            resumeRequested.value = false
            null
        } catch (e: Exception) {
            val msg = "Mic gagal dinyalakan: ${e.message ?: e.javaClass.simpleName}"
            message.value = msg
            msg
        }
    }

    fun turnOff(context: Context, reason: String? = null) {
        val app = context.applicationContext
        prefs.edit().putBoolean(KEY_WANTED, false).apply()
        if (reason != null) message.value = reason
        runCatching { app.stopService(Intent(app, MicService::class.java)) }
        // Status sebenarnya diperbarui oleh MicService.onDestroy; ini untuk kasus layanan memang sudah tidak ada.
        if (!MicService.running) onServiceStopped()
    }

    internal fun onServiceRunning() {
        isOn.value = true
        message.value = null
    }

    internal fun onServiceStopped() {
        isOn.value = false
        PhoneVoiceAssistant.resetHistory()
        log.clear()
    }

    internal fun fail(message: String) {
        this.message.value = message
        if (initialized) prefs.edit().putBoolean(KEY_WANTED, false).apply()
    }

    internal fun addLog(line: String) {
        log.add(0, line)
        while (log.size > LOG_LIMIT) log.removeAt(log.size - 1)
    }
}
