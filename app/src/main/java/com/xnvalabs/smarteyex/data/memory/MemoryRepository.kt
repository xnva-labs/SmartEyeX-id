package com.xnvalabs.smarteyex.data.memory

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import com.xnvalabs.smarteyex.data.privacy.PrivacyRepository
import com.xnvalabs.smarteyex.data.security.SecureStore
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Local-first personal memory store with encrypted persistence and cloud-sync tombstones. */
object MemoryRepository {
    private const val PREFS_NAME = "smarteyex_memory"
    private const val KEY_ENTRIES = "entries"
    private const val KEY_TOMBSTONES = "sync_tombstones"
    private const val AAD = "memory-entries"
    private const val TOMBSTONE_AAD = "memory-tombstones"
    private const val KEY_SYNC_OWNER = "sync_owner_account"
    private const val SYNC_OWNER_AAD = "memory-sync-owner"

    private lateinit var prefs: SharedPreferences
    private var initialized = false
    private var initializing = false
    private var storageWritable = true

    var entries = mutableStateOf(emptyList<MemoryEntry>())
        private set
    var storageError = mutableStateOf<String?>(null)
        private set
    /** Set by MainActivity; local edits are synchronized only after server consent is enabled. */
    var onChanged: (() -> Unit)? = null

    fun init(context: Context) {
        if (initialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var loaded = emptyList<MemoryEntry>()
        initializing = true
        try {
            loaded = load()
            // Tombstones are security-critical: validate before permitting any later write/sync.
            loadTombstones()
            entries.value = loaded
        } catch (e: Exception) {
            markStorageUnavailable()
            // Keep any already-decoded records visible; never replace an unreadable blob with [].
            entries.value = loaded
        } finally {
            initialized = true
            initializing = false
        }
    }

    fun addEntry(type: MemoryType, title: String, content: String) {
        requireStorage()
        if (!memoryAllowed()) return
        val entry = MemoryEntry(UUID.randomUUID().toString(), type, title, content, System.currentTimeMillis())
        clearTombstone(entry.id)
        persist(entries.value + entry)
        onChanged?.invoke()
    }

    fun upsertProfileField(label: String, content: String) {
        requireStorage()
        if (!memoryAllowed()) return
        val existing = entries.value.firstOrNull { it.type == MemoryType.PROFILE && it.title == label }
        val without = entries.value.filterNot { it.type == MemoryType.PROFILE && it.title == label }
        if (content.isBlank()) {
            existing?.let { recordTombstone(it) }
            persist(without)
            onChanged?.invoke()
            return
        }
        val entry = MemoryEntry(
            id = existing?.id ?: UUID.randomUUID().toString(),
            type = MemoryType.PROFILE,
            title = label,
            content = content,
            timestamp = System.currentTimeMillis(),
        )
        clearTombstone(entry.id)
        persist(without + entry)
        onChanged?.invoke()
    }

    fun getProfileValue(label: String): String? =
        entries.value.firstOrNull { it.type == MemoryType.PROFILE && it.title == label }?.content

    fun deleteEntry(id: String) {
        requireStorage()
        val removed = entries.value.firstOrNull { it.id == id }
        removed?.let { recordTombstone(it) }
        persist(entries.value.filterNot { it.id == id })
        onChanged?.invoke()
    }

    fun deleteByType(type: MemoryType) {
        requireStorage()
        entries.value.filter { it.type == type }.forEach(::recordTombstone)
        persist(entries.value.filterNot { it.type == type })
        onChanged?.invoke()
    }

    /** Retains encrypted tombstones so a later sync propagates local deletions to the server. */
    fun deleteAll() {
        requireStorage()
        entries.value.forEach(::recordTombstone)
        persist(emptyList())
        onChanged?.invoke()
    }

    private fun memoryAllowed(): Boolean {
        requireStorage()
        return PrivacyRepository.settings.value.memoryEnabled
    }

    private fun persist(next: List<MemoryEntry>) {
        requireStorage()
        val array = JSONArray()
        next.forEach { entry -> array.put(entryJson(entry)) }
        try {
            val encrypted = SecureStore.encrypt(array.toString(), AAD)
            check(prefs.edit().putString(KEY_ENTRIES, encrypted).commit()) { "Gagal menyimpan Memory terenkripsi." }
            entries.value = next
        } catch (e: Exception) {
            markStorageUnavailable()
            throw e
        }
    }

    private fun markStorageUnavailable() {
        storageWritable = false
        storageError.value = "Penyimpanan Memory tidak dapat diverifikasi atau ditulis. Data lama dipertahankan; perubahan dan sinkronisasi dihentikan untuk mencegah kehilangan data."
    }

    private fun requireStorage() {
        check(initialized || initializing) { "MemoryRepository.init(context) must be called first" }
        check(storageWritable) { storageError.value ?: "Penyimpanan Memory tidak tersedia." }
    }

    private fun entryJson(entry: MemoryEntry) = JSONObject().apply {
        put("id", entry.id); put("type", entry.type.name); put("title", entry.title)
        put("content", entry.content); put("timestamp", entry.timestamp)
    }

    private fun recordTombstone(entry: MemoryEntry) {
        requireStorage()
        val current = loadTombstones().filterNot { it.optString("id") == entry.id }
        val tombstone = JSONObject().apply {
            put("id", entry.id); put("type", entry.type.name); put("title", ""); put("content", "")
            put("updated_at", System.currentTimeMillis()); put("deleted", true)
        }
        writeTombstones(current + tombstone)
    }

    private fun clearTombstone(id: String) {
        requireStorage()
        writeTombstones(loadTombstones().filterNot { it.optString("id") == id })
    }

    private fun loadTombstones(): List<JSONObject> {
        try {
            val stored = prefs.getString(KEY_TOMBSTONES, null) ?: return emptyList()
            val encrypted = stored.startsWith(SecureStore.PREFIX)
            val raw = if (encrypted) {
                SecureStore.decrypt(stored, TOMBSTONE_AAD)
                    ?: throw IllegalStateException("Tombstone Memory terenkripsi tidak dapat diverifikasi.")
            } else {
                stored
            }
            val items = try {
                val array = JSONArray(raw)
                (0 until array.length()).map { array.getJSONObject(it) }
            } catch (e: Exception) {
                throw IllegalStateException("Format tombstone Memory tidak valid.", e)
            }
            if (!encrypted) {
                val migrated = SecureStore.encrypt(raw, TOMBSTONE_AAD)
                check(prefs.edit().putString(KEY_TOMBSTONES, migrated).commit()) {
                    "Migrasi tombstone Memory terenkripsi gagal."
                }
            }
            return items
        } catch (e: Exception) {
            markStorageUnavailable()
            throw e
        }
    }

    private fun writeTombstones(items: List<JSONObject>) {
        requireStorage()
        val array = JSONArray()
        items.forEach(array::put)
        try {
            val encrypted = SecureStore.encrypt(array.toString(), TOMBSTONE_AAD)
            check(prefs.edit().putString(KEY_TOMBSTONES, encrypted).commit()) { "Gagal menyimpan tombstone Memory terenkripsi." }
        } catch (e: Exception) {
            markStorageUnavailable()
            throw e
        }
    }

    /** Snapshot contains live records and deletion tombstones for the server's last-write-wins merge. */
    fun syncItems(includeLiveRecords: Boolean = true): JSONArray {
        requireStorage()
        val result = JSONArray()
        if (includeLiveRecords) {
            entries.value.forEach { entry ->
                result.put(entryJson(entry).apply { put("updated_at", entry.timestamp); put("deleted", false) })
            }
        }
        loadTombstones().forEach(result::put)
        return result
    }

    /** Merge server changes without generating fresh tombstones or recursive sync callbacks. */
    fun applySync(items: JSONArray, serverTime: Long, sentIds: Set<String>, accountId: String, serverOffsetMs: Long = 0L) {
        requireStorage()
        val merged = entries.value.associateBy { it.id }.toMutableMap()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val id = item.optString("id")
            if (id.isBlank()) continue
            val updatedAt = item.optLong("updated_at", 0L) - serverOffsetMs
            val local = merged[id]
            if (local != null && local.timestamp > updatedAt) continue
            if (item.optBoolean("deleted")) {
                merged.remove(id)
            } else {
                val type = runCatching { MemoryType.valueOf(item.getString("type")) }.getOrNull() ?: continue
                merged[id] = MemoryEntry(id, type, item.optString("title"), item.optString("content"), updatedAt)
            }
        }
        persist(merged.values.sortedByDescending { it.timestamp })
        writeTombstones(loadTombstones().filterNot { it.optString("id") in sentIds })
        prefs.edit().putLong(cursorKey(accountId), serverTime).apply()
    }

    fun syncCursor(accountId: String): Long = prefs.getLong(cursorKey(accountId), 0L)

    /** Prevents local records from one signed-in identity being uploaded to another account. */
    @Synchronized
    fun verifySyncAccount(accountId: String, otherRepositoryAccounts: Set<String> = emptySet()) {
        requireStorage()
        val stored = prefs.getString(KEY_SYNC_OWNER, null)
        val owner = if (stored == null) null else SecureStore.decrypt(stored, SYNC_OWNER_AAD)
            ?: throw IllegalStateException("Identitas pemilik sinkronisasi lokal tidak dapat diverifikasi. Sinkronisasi dihentikan demi keamanan.")
        val legacyAccounts = (prefs.all.keys.mapNotNull { key ->
            key.takeIf { it.startsWith("memory_sync_cursor_") }?.removePrefix("memory_sync_cursor_")
                ?.takeIf { it.isNotBlank() && prefs.getLong(key, 0L) > 0L }
        } + otherRepositoryAccounts).toSet()
        val effectiveOwner = owner ?: when (legacyAccounts.size) {
            0 -> null
            1 -> legacyAccounts.first()
            else -> throw IllegalStateException("Riwayat sinkronisasi perangkat menunjukkan beberapa akun. Sinkronisasi diblokir sampai pemilik data ditetapkan secara eksplisit.")
        }
        if (effectiveOwner != null && effectiveOwner != accountId) {
            throw IllegalStateException("Data lokal perangkat ini sudah terikat ke akun Personal lain. Sinkronisasi lintas akun diblokir; data lokal tidak dihapus.")
        }
        if (owner == null && effectiveOwner != null) {
            prefs.edit().putString(KEY_SYNC_OWNER, SecureStore.encrypt(effectiveOwner, SYNC_OWNER_AAD)).commit()
        }
    }

    @Synchronized
    fun bindSyncAccount(accountId: String, otherRepositoryAccounts: Set<String> = emptySet()) {
        requireStorage()
        verifySyncAccount(accountId, otherRepositoryAccounts)
        if (prefs.getString(KEY_SYNC_OWNER, null) == null) {
            val committed = prefs.edit().putString(KEY_SYNC_OWNER, SecureStore.encrypt(accountId, SYNC_OWNER_AAD)).commit()
            check(committed) { "Gagal menyimpan pengikatan akun sinkronisasi." }
        }
    }

    private fun cursorKey(accountId: String) = "memory_sync_cursor_$accountId"

    private fun load(): List<MemoryEntry> {
        val stored = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        val legacy = !stored.startsWith(SecureStore.PREFIX)
        val raw = if (legacy) stored else SecureStore.decrypt(stored, AAD)
            ?: throw IllegalStateException("Data Memory terenkripsi tidak dapat diverifikasi.")
        val loaded = try {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                MemoryEntry(obj.getString("id"), MemoryType.valueOf(obj.getString("type")),
                    obj.getString("title"), obj.getString("content"), obj.getLong("timestamp"))
            }
        } catch (e: Exception) {
            throw IllegalStateException("Format data Memory tidak valid.", e)
        }
        if (legacy) {
            val encrypted = SecureStore.encrypt(raw, AAD)
            check(prefs.edit().putString(KEY_ENTRIES, encrypted).commit()) { "Migrasi Memory terenkripsi gagal." }
        }
        return loaded
    }
}
