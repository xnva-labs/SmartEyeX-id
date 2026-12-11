package com.xnvalabs.smarteyex.data.autoreply

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import com.xnvalabs.smarteyex.data.net.CloudGate
import com.xnvalabs.smarteyex.data.notifications.NotificationRepository
import com.xnvalabs.smarteyex.service.AutoReplyControlReceiver
import com.xnvalabs.smarteyex.service.AutoReplyNotifier

/**
 * Pengaturan, catatan batas, dan riwayat balas otomatis. Semua tersimpan di ponsel ([SharedPreferences] pribadi aplikasi).
 * Tidak ada isi pesan siapa pun yang disimpan: hanya pengaturan pemilik, ID kontak ber-hash, waktu, dan baris riwayat singkat.
 *
 * Mode ini TIDAK menyala sendiri: [enable] hanya dipanggil dari tindakan pemilik (tombol di layar Asisten atau perintah suaranya),
 * dan selalu menolak bila penjelasan belum disetujui, akses notifikasi belum diberikan, izin cloud belum ada, atau tidak ada kontak.
 */
object AutoReplyRepository {
    private const val PREFS = "smarteyex_autoreply"
    private const val KEY_ACK = "ack"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_EXPIRES = "expires_at"
    private const val KEY_SCREEN_OFF = "only_screen_off"
    private const val KEY_SAVED = "allow_saved"
    private const val KEY_CONTACTS = "contacts"
    private const val KEY_OWNER = "owner"
    private const val KEY_STYLE = "style"
    private const val KEY_NOTE = "note"
    private const val KEY_DISCLOSURE = "disclosure"
    private const val KEY_LEDGER = "ledger"
    private const val KEY_LOG = "log"
    private const val EXPIRY_REQUEST_CODE = 78

    private lateinit var prefs: SharedPreferences
    @Volatile private var initialized = false

    val settings = mutableStateOf(AutoReplySettings())
    val log = mutableStateOf(emptyList<AutoReplyLogEntry>())

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        settings.value = AutoReplySettings(
            acknowledged = prefs.getBoolean(KEY_ACK, false),
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            expiresAtMs = prefs.getLong(KEY_EXPIRES, 0L),
            onlyWhenScreenOff = prefs.getBoolean(KEY_SCREEN_OFF, true),
            allowSavedContacts = prefs.getBoolean(KEY_SAVED, false),
            contacts = prefs.getString(KEY_CONTACTS, "").orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() },
            ownerName = prefs.getString(KEY_OWNER, "").orEmpty(),
            style = prefs.getString(KEY_STYLE, "").orEmpty(),
            note = prefs.getString(KEY_NOTE, "").orEmpty(),
            disclosure = prefs.getString(KEY_DISCLOSURE, DEFAULT_DISCLOSURE).orEmpty().ifBlank { DEFAULT_DISCLOSURE },
        )
        log.value = AutoReplyLog.parse(prefs.getString(KEY_LOG, null))
        initialized = true
    }

    fun current(): AutoReplySettings = settings.value

    @Synchronized
    fun update(transform: (AutoReplySettings) -> AutoReplySettings) {
        val s = transform(settings.value)
        settings.value = s
        prefs.edit()
            .putBoolean(KEY_ACK, s.acknowledged)
            .putBoolean(KEY_ENABLED, s.enabled)
            .putLong(KEY_EXPIRES, s.expiresAtMs)
            .putBoolean(KEY_SCREEN_OFF, s.onlyWhenScreenOff)
            .putBoolean(KEY_SAVED, s.allowSavedContacts)
            .putString(KEY_CONTACTS, s.contacts.joinToString("\n"))
            .putString(KEY_OWNER, oneLine(s.ownerName, 60))
            .putString(KEY_STYLE, oneLine(s.style, 120))
            .putString(KEY_NOTE, oneLine(s.note, 200))
            .putString(KEY_DISCLOSURE, oneLine(s.disclosure, 120))
            .apply()
    }

    fun acknowledge() = update { it.copy(acknowledged = true) }

    /**
     * Menyalakan mode ini. [durationMs] 0 berarti sampai dimatikan. Mengembalikan alasan penolakan (teks untuk pengguna) atau null bila berhasil.
     */
    fun enable(context: Context, durationMs: Long): String? {
        init(context)
        val s = settings.value
        if (!s.acknowledged) return "Baca dan setujui penjelasan balas otomatis dulu."
        if (!NotificationRepository.isAccessGranted(context)) return "Beri akses notifikasi untuk SmartEyeX dulu (menu Notification Listener)."
        if (!AutoReplyNotifier.canAlert(context)) {
            return "Izinkan notifikasi SmartEyeX dulu (termasuk saluran Peringatan balas otomatis). Bila kontak menulis hal yang berat, kamu diberi tahu lewat notifikasi, dan mode ini tidak boleh jalan tanpa itu."
        }
        CloudGate.check()?.let { return it }
        if (s.contacts.isEmpty() && !s.allowSavedContacts) return "Pilih minimal satu kontak yang boleh dibalas."
        val expires = if (durationMs > 0) System.currentTimeMillis() + durationMs else 0L
        update { it.copy(enabled = true, expiresAtMs = expires) }
        activate(context)
        return null
    }

    fun disable(context: Context) {
        init(context)
        update { it.copy(enabled = false, expiresAtMs = 0L) }
        AutoReplyNotifier.cancelActive(context)
        cancelExpiry(context)
    }

    /** Setelah ponsel dinyalakan ulang atau aplikasi diperbarui: pasang lagi notifikasi "aktif" dan alarm berhenti, atau matikan bila sudah lewat. */
    fun restore(context: Context) {
        init(context)
        val now = System.currentTimeMillis()
        val s = settings.value
        when {
            s.isActive(now) -> activate(context)
            s.enabled -> disable(context)
        }
    }

    private fun activate(context: Context) {
        AutoReplyNotifier.showActive(context, settings.value)
        val at = settings.value.expiresAtMs
        if (at > 0) scheduleExpiry(context, at) else cancelExpiry(context)
    }

    // ------------------------------------------------------------------ catatan batas dan riwayat
    fun loadLedger(): AutoReplyLedger = AutoReplyLedger.parse(prefs.getString(KEY_LEDGER, null))

    @Synchronized
    fun saveLedger(ledger: AutoReplyLedger) {
        prefs.edit().putString(KEY_LEDGER, ledger.serialize()).apply()
    }

    @Synchronized
    fun addLog(entry: AutoReplyLogEntry) {
        val next = AutoReplyLog.add(log.value, entry)
        if (next === log.value) return
        log.value = next
        prefs.edit().putString(KEY_LOG, AutoReplyLog.serialize(next)).apply()
    }

    @Synchronized
    fun clearLog() {
        log.value = emptyList()
        prefs.edit().remove(KEY_LOG).apply()
    }

    // --------------------------------------------------------------------------------- alarm
    private fun expiryIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context.applicationContext, EXPIRY_REQUEST_CODE,
        Intent(context.applicationContext, AutoReplyControlReceiver::class.java).setAction(AutoReplyControlReceiver.ACTION_EXPIRE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Alarm tidak tepat tanpa izin alarm eksak. Keselamatan tidak bergantung padanya: aturan menolak membalas setelah waktu habis. */
    private fun scheduleExpiry(context: Context, atMs: Long) {
        val alarms = context.applicationContext.getSystemService(AlarmManager::class.java) ?: return
        runCatching { alarms.setAndAllowWhileIdle(AlarmManager.RTC, atMs, expiryIntent(context)) }
    }

    private fun cancelExpiry(context: Context) {
        val alarms = context.applicationContext.getSystemService(AlarmManager::class.java) ?: return
        runCatching { alarms.cancel(expiryIntent(context)) }
    }
}
