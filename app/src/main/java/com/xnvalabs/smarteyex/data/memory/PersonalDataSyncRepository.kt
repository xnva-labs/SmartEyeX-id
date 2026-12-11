package com.xnvalabs.smarteyex.data.memory

import com.xnvalabs.smarteyex.data.net.ApiClient
import com.xnvalabs.smarteyex.data.privacy.PrivacyRepository
import com.xnvalabs.smarteyex.data.reminder.ReminderRepository
import com.xnvalabs.smarteyex.data.session.SessionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/** Consent-aware, bidirectional synchronization for personal Memory and Reminder records. */
object PersonalDataSyncRepository {
    data class SyncSummary(val memoryApplied: Int, val remindersApplied: Int, val serverTime: Long)

    private val syncLock = Mutex()
    private var offsetAccountId: String? = null
    private var serverOffsetMs: Long = 0L
    private var lastServerTime: Long = 0L

    suspend fun refreshConsent() {
        val accountId = requirePersonalAccount()
        val privacy = ApiClient.call("GET", "/v1/personal/privacy")
        captureServerClock(accountId, privacy.optLong("server_time", System.currentTimeMillis()))
        val enabled = privacy.optBoolean("memory_sync", false)
        // Reflect authoritative server consent before checking local account binding.
        // If binding fails, keep the server's ON state visible so the user can still
        // explicitly opt out; syncAll() remains fail-closed and uploads nothing.
        PrivacyRepository.setMemorySyncEnabledLocal(enabled)
        if (enabled) {
            MemoryRepository.verifySyncAccount(accountId, ReminderRepository.syncAccountIds())
            MemoryRepository.bindSyncAccount(accountId, ReminderRepository.syncAccountIds())
        }
    }

    /** Server consent is written first. Local UI state changes only after the server confirms it. */
    suspend fun setConsent(enabled: Boolean): Result<SyncSummary?> = try {
        val accountId = requirePersonalAccount()
        val legacyAccounts = ReminderRepository.syncAccountIds()
        if (enabled) MemoryRepository.verifySyncAccount(accountId, legacyAccounts)
        val privacy = ApiClient.call("PUT", "/v1/personal/privacy", JSONObject().put("memory_sync", enabled))
        captureServerClock(accountId, privacy.optLong("server_time", System.currentTimeMillis()))
        val confirmed = privacy.optBoolean("memory_sync", false)
        if (confirmed && enabled) MemoryRepository.bindSyncAccount(accountId, legacyAccounts)
        PrivacyRepository.setMemorySyncEnabledLocal(confirmed)
        if (confirmed) Result.success(syncAll()) else Result.success(null)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun syncAll(): SyncSummary = syncLock.withLock {
        val accountId = requirePersonalAccount()
        if (!PrivacyRepository.settings.value.memorySyncEnabled) {
            throw ApiClient.ApiException(403, "memory_sync_disabled", "Sinkronisasi Memory dan Reminder belum diizinkan.")
        }
        MemoryRepository.bindSyncAccount(accountId, ReminderRepository.syncAccountIds())
        val memory = syncMemory(accountId, includeLiveRecords = PrivacyRepository.settings.value.memoryEnabled)
        val reminders = syncReminders(accountId)
        SyncSummary(memory, reminders, lastServerTime)
    }

    private suspend fun syncMemory(accountId: String, includeLiveRecords: Boolean): Int {
        // Turning local Memory OFF immediately stops uploads; queued deletion tombstones still propagate.
        val localItems = MemoryRepository.syncItems(includeLiveRecords)
        val sentIds = itemIds(localItems)
        val adjustedItems = adjustTimestamps(localItems, currentOffset(accountId))
        val response = ApiClient.call("POST", "/v1/personal/memory/sync",
            JSONObject().put("since", MemoryRepository.syncCursor(accountId)).put("items", adjustedItems))
        val offset = captureServerClock(accountId, response.optLong("server_time", System.currentTimeMillis()))
        MemoryRepository.applySync(response.optJSONArray("items") ?: JSONArray(),
            response.optLong("server_time", System.currentTimeMillis()), sentIds, accountId, offset)
        return response.optInt("applied", 0)
    }

    private suspend fun syncReminders(accountId: String): Int {
        val localItems = ReminderRepository.syncItems()
        val sentIds = itemIds(localItems)
        val adjustedItems = adjustTimestamps(localItems, currentOffset(accountId))
        val response = ApiClient.call("POST", "/v1/personal/reminders/sync",
            JSONObject().put("since", ReminderRepository.syncCursor(accountId)).put("items", adjustedItems))
        val offset = captureServerClock(accountId, response.optLong("server_time", System.currentTimeMillis()))
        ReminderRepository.applySync(response.optJSONArray("items") ?: JSONArray(),
            response.optLong("server_time", System.currentTimeMillis()), sentIds, accountId, offset)
        return response.optInt("applied", 0)
    }

    private fun adjustTimestamps(items: JSONArray, offset: Long): JSONArray {
        val adjusted = JSONArray()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            adjusted.put(JSONObject(item.toString()).put("updated_at", item.optLong("updated_at") + offset))
        }
        return adjusted
    }

    private fun captureServerClock(accountId: String, serverTime: Long): Long {
        val offset = serverTime - System.currentTimeMillis()
        offsetAccountId = accountId
        serverOffsetMs = offset
        lastServerTime = serverTime
        return offset
    }

    private fun currentOffset(accountId: String): Long = if (offsetAccountId == accountId) serverOffsetMs else 0L

    private fun requirePersonalAccount(): String {
        val info = SessionRepository.info
        if (info?.realm != SessionRepository.Realm.PERSONAL) {
            throw ApiClient.ApiException(403, "wrong_realm", "Masuk dengan akun Personal untuk menyinkronkan data.")
        }
        return info.id
    }

    private fun itemIds(items: JSONArray): Set<String> = buildSet {
        for (i in 0 until items.length()) {
            items.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }?.let(::add)
        }
    }
}
