package com.xnvalabs.smarteyex.data.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import com.xnvalabs.smarteyex.service.ReminderReceiver
import com.xnvalabs.smarteyex.data.security.SecureStore
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

/** AlarmManager-backed reminders with stable cloud IDs and deletion tombstones. */
object ReminderRepository {
    private const val PREFS_NAME = "smarteyex_reminders"
    private const val KEY_ENTRIES = "entries"
    private const val KEY_NEXT_ID = "next_id"
    private const val KEY_TOMBSTONES = "sync_tombstones"
    private const val AAD_ENTRIES = "reminder-entries"
    private const val AAD_TOMBSTONES = "reminder-tombstones"

    private lateinit var prefs: SharedPreferences
    private lateinit var appContext: Context
    private var initialized = false
    private var initializing = false
    private var storageWritable = true

    var reminders = mutableStateOf(emptyList<ReminderEntry>())
        private set
    var storageError = mutableStateOf<String?>(null)
        private set
    var alarmError = mutableStateOf<String?>(null)
        private set
    /** Set by MainActivity; foreground local edits sync only after server consent is enabled. */
    var onChanged: (() -> Unit)? = null

    fun init(context: Context) {
        if (initialized) return
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var loaded = emptyList<ReminderEntry>()
        initializing = true
        try {
            loaded = load()
            val tombstones = loadTombstones()
            // A single forward migration encrypts legacy plaintext records and tombstones in place.
            persist(loaded)
            writeTombstones(tombstones)
        } catch (e: Exception) {
            // Preserve the original preference blobs. Never replace unreadable encrypted data with an empty list.
            markStorageUnavailable()
            reminders.value = loaded
        } finally {
            initialized = true
            initializing = false
        }
    }

    fun add(title: String, hour: Int, minute: Int, repeat: String = "daily", leadMinutes: Int = 0) {
        requireStorage()
        require(title.isNotBlank() && title.length <= 160) { "Judul Reminder harus 1–160 karakter." }
        require(hour in 0..23 && minute in 0..59) { "Waktu Reminder tidak valid." }
        require(repeat in setOf("none", "daily", "weekly", "monthly")) { "Pola pengulangan Reminder tidak valid." }
        require(leadMinutes in ReminderScheduleCalculator.LEAD_OPTIONS) { "Lead time Reminder tidak valid." }
        alarmError.value = null
        val id = prefs.getInt(KEY_NEXT_ID, 1)
        val entry = ReminderEntry(
            id = id, title = title.trim(), hour = hour, minute = minute,
            repeat = repeat, dueAt = nextDailyTrigger(hour, minute), leadMinutes = leadMinutes,
        )
        persist(reminders.value + entry)
        if (!prefs.edit().putInt(KEY_NEXT_ID, id + 1).commit()) {
            markStorageUnavailable()
            throw IllegalStateException("Counter Reminder gagal disimpan.")
        }
        clearTombstone(entry.remoteId)
        schedule(entry)
        onChanged?.invoke()
    }

    fun remove(id: Int) {
        requireStorage()
        val entry = reminders.value.firstOrNull { it.id == id } ?: return
        recordTombstone(entry)
        cancelAlarm(id)
        persist(reminders.value.filterNot { it.id == id })
        onChanged?.invoke()
    }

    /** Called after a notification is delivered. One-off reminders become tombstones; recurring alarms re-arm. */
    fun onAlarmFired(id: Int) {
        if (!storageWritable) return
        val entry = reminders.value.firstOrNull { it.id == id } ?: return
        runCatching { if (entry.repeat == "none") remove(id) else schedule(entry) }
            .onFailure { alarmError.value = "Pemrosesan alarm gagal: ${it.message ?: it.javaClass.simpleName}." }
    }

    /** Backward-compatible receiver hook. */
    fun rescheduleNextDay(id: Int) = onAlarmFired(id)

    fun rescheduleAll() {
        if (!storageWritable) return
        alarmError.value = null
        reminders.value.forEach { schedule(it) }
    }

    fun find(id: Int): ReminderEntry? = if (storageWritable) reminders.value.firstOrNull { it.id == id } else null

    private fun schedule(entry: ReminderEntry): Boolean {
        val plan = planFor(entry)
        val triggerAt = plan.triggerAt
        if (triggerAt <= 0L) {
            alarmError.value = "Waktu alarm tidak valid untuk Reminder ${entry.id}."
            return false
        }
        return try {
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pendingIntent = pendingIntentFor(entry, plan.eventAt)
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                // Inexact idle-safe delivery remains available when exact-alarm special access is off.
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
            true
        } catch (e: Exception) {
            alarmError.value = "Reminder tersimpan, tetapi penjadwalan alarm gagal: ${e.message ?: e.javaClass.simpleName}."
            false
        }
    }

    private fun cancelAlarm(id: Int) {
        runCatching {
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.cancel(pendingIntentFor(ReminderEntry(id, "", 0, 0)))
        }.onFailure { alarmError.value = "Alarm lama tidak dapat dibatalkan: ${it.message ?: it.javaClass.simpleName}." }
    }

    private fun pendingIntentFor(entry: ReminderEntry, eventAt: Long = 0L): PendingIntent {
        // Only the opaque local ID is stored in AlarmManager's PendingIntent. Reminder text
        // remains in the AES-GCM encrypted app store and is loaded by ReminderReceiver at fire time.
        val intent = Intent(appContext, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_ID, entry.id)
            putExtra(ReminderReceiver.EXTRA_EVENT_AT, eventAt)
        }
        return PendingIntent.getBroadcast(appContext, entry.id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun nextDailyTrigger(hour: Int, minute: Int): Long =
        ReminderScheduleCalculator.nextDaily(System.currentTimeMillis(), hour, minute)

    private fun planFor(entry: ReminderEntry): ReminderScheduleCalculator.Plan = ReminderScheduleCalculator.plan(
        nowMillis = System.currentTimeMillis(),
        hour = entry.hour,
        minute = entry.minute,
        repeat = entry.repeat,
        anchorMillis = entry.dueAt,
        leadMinutes = entry.leadMinutes,
    )

    /** Waktu kejadian berikutnya (bukan waktu alarm), yang dikirim ke server sebagai due_at. */
    private fun nextTriggerMillis(entry: ReminderEntry): Long = planFor(entry).eventAt

    private fun persist(next: List<ReminderEntry>) {
        requireStorage()
        val array = JSONArray()
        next.forEach { r ->
            array.put(JSONObject().apply {
                put("id", r.id); put("title", r.title); put("hour", r.hour); put("minute", r.minute)
                put("remote_id", r.remoteId); put("updated_at", r.updatedAt); put("repeat", r.repeat)
                put("due_at", r.dueAt); put("notes", r.notes); put("lead_minutes", r.leadMinutes)
            })
        }
        try {
            val encrypted = SecureStore.encrypt(array.toString(), AAD_ENTRIES)
            check(prefs.edit().putString(KEY_ENTRIES, encrypted).commit()) { "Gagal menyimpan Reminder terenkripsi." }
            reminders.value = next
        } catch (e: Exception) {
            markStorageUnavailable()
            throw e
        }
    }

    private fun readBlob(key: String, aad: String, defaultValue: String): String {
        val stored = prefs.getString(key, null) ?: return defaultValue
        if (!stored.startsWith(SecureStore.PREFIX)) return stored // legacy plaintext; migrated by init()
        return try {
            SecureStore.decrypt(stored, aad)
                ?: throw IllegalStateException("Data Reminder terenkripsi tidak dapat diverifikasi.")
        } catch (e: Exception) {
            markStorageUnavailable()
            throw e
        }
    }

    private fun load(): List<ReminderEntry> {
        val raw = readBlob(KEY_ENTRIES, AAD_ENTRIES, "[]")
        val array = JSONArray(raw)
        return (0 until array.length()).map { i ->
            val obj = array.getJSONObject(i)
            val hour = obj.getInt("hour")
            val minute = obj.getInt("minute")
            require(hour in 0..23 && minute in 0..59) { "Data waktu Reminder tidak valid." }
            val due = obj.optLong("due_at", 0L).takeIf { it > 0L } ?: nextDailyTrigger(hour, minute)
            ReminderEntry(
                id = obj.getInt("id"), title = obj.getString("title"), hour = hour, minute = minute,
                remoteId = obj.optString("remote_id").takeIf { it.matches(Regex("[A-Za-z0-9_-]{8,64}")) }
                    ?: UUID.randomUUID().toString().replace("-", ""),
                updatedAt = obj.optLong("updated_at", System.currentTimeMillis()),
                repeat = obj.optString("repeat", "daily").takeIf { it in setOf("none", "daily", "weekly", "monthly") } ?: "daily",
                dueAt = due, notes = obj.optString("notes"),
                leadMinutes = obj.optInt("lead_minutes", 0).takeIf { it in ReminderScheduleCalculator.LEAD_OPTIONS } ?: 0,
            )
        }
    }

    private fun recordTombstone(entry: ReminderEntry) {
        val current = loadTombstones().filterNot { it.optString("id") == entry.remoteId }
        val deleted = JSONObject().apply {
            put("id", entry.remoteId); put("title", entry.title); put("notes", entry.notes)
            put("due_at", entry.dueAt.takeIf { it > 0L } ?: nextTriggerMillis(entry))
            put("repeat", entry.repeat); put("updated_at", System.currentTimeMillis()); put("deleted", true)
        }
        writeTombstones(current + deleted)
    }

    private fun loadTombstones(): List<JSONObject> {
        val raw = readBlob(KEY_TOMBSTONES, AAD_TOMBSTONES, "[]")
        val array = JSONArray(raw)
        return (0 until array.length()).map { array.getJSONObject(it) }
    }

    private fun writeTombstones(items: List<JSONObject>) {
        requireStorage()
        val array = JSONArray(); items.forEach(array::put)
        try {
            val encrypted = SecureStore.encrypt(array.toString(), AAD_TOMBSTONES)
            check(prefs.edit().putString(KEY_TOMBSTONES, encrypted).commit()) { "Gagal menyimpan tombstone Reminder terenkripsi." }
        } catch (e: Exception) {
            markStorageUnavailable()
            throw e
        }
    }

    private fun markStorageUnavailable() {
        storageWritable = false
        storageError.value = "Penyimpanan Reminder tidak dapat diverifikasi atau ditulis. Data yang tersimpan dipertahankan; operasi tulis dan sinkronisasi dihentikan."
    }

    private fun requireStorage() {
        check(initialized || initializing) { "ReminderRepository.init(context) must be called first" }
        check(storageWritable) { storageError.value ?: "Penyimpanan Reminder tidak tersedia." }
    }

    private fun clearTombstone(id: String) {
        writeTombstones(loadTombstones().filterNot { it.optString("id") == id })
    }

    /** Includes all local reminders and deletion tombstones for last-write-wins server reconciliation. */
    fun syncItems(): JSONArray {
        requireStorage()
        val result = JSONArray()
        reminders.value.forEach { entry ->
            val due = if (entry.repeat == "none" || entry.repeat == "weekly" || entry.repeat == "monthly") entry.dueAt else nextTriggerMillis(entry)
            result.put(JSONObject().apply {
                put("id", entry.remoteId); put("title", entry.title); put("notes", entry.notes)
                put("due_at", due); put("repeat", entry.repeat); put("updated_at", entry.updatedAt); put("deleted", false)
            })
        }
        loadTombstones().forEach(result::put)
        return result
    }

    /** Merge server results, assigning stable local AlarmManager request IDs to new cloud reminders. */
    fun applySync(items: JSONArray, serverTime: Long, sentIds: Set<String>, accountId: String, serverOffsetMs: Long = 0L) {
        requireStorage()
        val current = reminders.value.associateBy { it.remoteId }.toMutableMap()
        var nextId = prefs.getInt(KEY_NEXT_ID, 1)
        val cancelIds = mutableListOf<Int>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val remoteId = item.optString("id")
            if (remoteId.isBlank()) continue
            val updatedAt = item.optLong("updated_at", 0L) - serverOffsetMs
            val local = current[remoteId]
            if (local != null && local.updatedAt > updatedAt) continue
            if (item.optBoolean("deleted")) {
                local?.let { cancelIds += it.id }
                current.remove(remoteId)
            } else {
                val dueAt = item.optLong("due_at", 0L)
                if (dueAt <= 0L) continue
                val calendar = Calendar.getInstance().apply { timeInMillis = dueAt }
                val repeat = item.optString("repeat", "none").takeIf { it in setOf("none", "daily", "weekly", "monthly") } ?: "none"
                val id = local?.id ?: nextId++
                current[remoteId] = ReminderEntry(
                    id = id, title = item.optString("title"), hour = calendar.get(Calendar.HOUR_OF_DAY),
                    minute = calendar.get(Calendar.MINUTE), remoteId = remoteId, updatedAt = updatedAt,
                    repeat = repeat, dueAt = dueAt, notes = item.optString("notes"),
                    leadMinutes = local?.leadMinutes ?: 0,
                )
            }
        }
        cancelIds.forEach(::cancelAlarm)
        persist(current.values.sortedBy { it.hour * 60 + it.minute })
        current.values.forEach(::schedule)
        prefs.edit().putInt(KEY_NEXT_ID, nextId)
            .putLong("reminder_sync_cursor_$accountId", serverTime).apply()
        writeTombstones(loadTombstones().filterNot { it.optString("id") in sentIds })
    }

    fun syncCursor(accountId: String): Long = prefs.getLong("reminder_sync_cursor_$accountId", 0L)

    fun syncAccountIds(): Set<String> {
        requireStorage()
        return prefs.all.keys.mapNotNull { key ->
            key.takeIf { it.startsWith("reminder_sync_cursor_") }?.removePrefix("reminder_sync_cursor_")
                ?.takeIf { it.isNotBlank() && prefs.getLong(key, 0L) > 0L }
        }.toSet()
    }
}
