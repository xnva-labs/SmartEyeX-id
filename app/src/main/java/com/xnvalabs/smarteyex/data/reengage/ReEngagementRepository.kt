package com.xnvalabs.smarteyex.data.reengage

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import com.xnvalabs.smarteyex.service.ReEngagementReceiver
import org.json.JSONArray

/**
 * Status pesan "kangen" (rencana v2, Fase 4). Semua tersimpan di ponsel (waktu terakhir aplikasi dibuka, waktu pesan terkirim,
 * waktu sinyal krisis terakhir); tidak ada yang dikirim ke server. Aturan keputusan ada di [ReEngagementPolicy].
 * Dijadwalkan dengan alarm tidak tepat (tanpa izin alarm eksak) sekali sehari sekitar 18.30; penerima memutuskan kirim atau tidak.
 */
object ReEngagementRepository {
    private const val PREFS = "smarteyex_reengage"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LAST_OPEN = "last_open"
    private const val KEY_SENT = "sent_at"
    private const val KEY_SENT_TOTAL = "sent_total"
    private const val KEY_CRISIS = "last_crisis"
    private const val KEY_IGNORED = "ignored"
    private const val REQUEST_CODE = 77

    private lateinit var prefs: SharedPreferences
    private var initialized = false

    var enabled = mutableStateOf(true)
        private set

    fun init(context: Context) {
        if (initialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled.value = prefs.getBoolean(KEY_ENABLED, true)
        initialized = true
    }

    fun setEnabled(context: Context, value: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        enabled.value = value
        if (value) schedule(context) else cancel(context)
    }

    /** Aplikasi dibuka: menunda pesan dan menghapus hitungan "tidak dibuka". */
    fun noteAppOpened(context: Context) {
        prefs.edit().putLong(KEY_LAST_OPEN, System.currentTimeMillis()).putInt(KEY_IGNORED, 0).apply()
        if (enabled.value) schedule(context)
    }

    /** Ada sinyal krisis (deteksi di ponsel atau balasan krisis dari server): tidak ada pesan "kangen" selama 14 hari. */
    fun noteCrisis() {
        if (!initialized) return
        prefs.edit().putLong(KEY_CRISIS, System.currentTimeMillis()).apply()
    }

    private fun sentTimes(): List<Long> = runCatching {
        val arr = JSONArray(prefs.getString(KEY_SENT, "[]"))
        List(arr.length()) { arr.getLong(it) }
    }.getOrDefault(emptyList())

    fun state(): ReEngagementPolicy.State = ReEngagementPolicy.State(
        enabled = prefs.getBoolean(KEY_ENABLED, true),
        lastOpenAt = prefs.getLong(KEY_LAST_OPEN, 0L),
        sentAt = sentTimes(),
        lastCrisisAt = prefs.getLong(KEY_CRISIS, 0L),
        consecutiveIgnored = prefs.getInt(KEY_IGNORED, 0),
    )

    /** Teks pesan berikutnya, dan mencatat bahwa pesan dikirim. */
    fun takeMessage(now: Long): String {
        val total = prefs.getInt(KEY_SENT_TOTAL, 0)
        val recent = (sentTimes() + now).filter { now - it < 14L * 24 * 60 * 60 * 1000 }
        prefs.edit()
            .putString(KEY_SENT, JSONArray(recent).toString())
            .putInt(KEY_SENT_TOTAL, total + 1)
            .putInt(KEY_IGNORED, prefs.getInt(KEY_IGNORED, 0) + 1)
            .apply()
        return ReEngagementPolicy.template(total)
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context.applicationContext, REQUEST_CODE,
        Intent(context.applicationContext, ReEngagementReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Jadwalkan pemeriksaan berikutnya (18.30). Alarm tidak tepat: boleh bergeser, penerima tetap menjaga jam tenang. */
    fun schedule(context: Context) {
        val alarms = context.applicationContext.getSystemService(AlarmManager::class.java) ?: return
        runCatching {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC, ReEngagementPolicy.nextCheck(System.currentTimeMillis()), alarmIntent(context))
        }
    }

    fun cancel(context: Context) {
        val alarms = context.applicationContext.getSystemService(AlarmManager::class.java) ?: return
        runCatching { alarms.cancel(alarmIntent(context)) }
    }
}
