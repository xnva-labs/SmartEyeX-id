package com.xnvalabs.smarteyex.service

import android.app.PendingIntent
import android.content.Context
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.xnvalabs.smarteyex.data.autoreply.AutoReplyEngine
import com.xnvalabs.smarteyex.data.autoreply.AutoReplyLedger
import com.xnvalabs.smarteyex.data.autoreply.AutoReplyLogEntry
import com.xnvalabs.smarteyex.data.autoreply.AutoReplyPolicy
import com.xnvalabs.smarteyex.data.autoreply.AutoReplyQueue
import com.xnvalabs.smarteyex.data.autoreply.AutoReplyRepository
import com.xnvalabs.smarteyex.data.autoreply.AutoReplyRunner
import com.xnvalabs.smarteyex.data.autoreply.AutoReplyServerClient
import com.xnvalabs.smarteyex.data.autoreply.ChatNotificationParser
import com.xnvalabs.smarteyex.data.notifications.NotificationRepository
import com.xnvalabs.smarteyex.data.notifications.ReplyResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Perekat Balas Otomatis WhatsApp (docs/ASSISTANT_FEATURES.md): menerima notifikasi dari [SmartEyeXNotificationListener], lalu
 * menyerahkannya ke [AutoReplyRunner]. Semua keputusan ada di lapisan murni yang diuji; di sini hanya Android: antrean, kunci CPU,
 * membaca notifikasi, mengirim lewat RemoteInput, dan peringatan ke pemilik.
 *
 *  - Hanya berjalan bila mode aktif (dinyalakan pemilik, belum kedaluwarsa) dan notifikasi dari aplikasi yang didukung.
 *  - Peristiwa untuk percakapan yang sama digabung ([AutoReplyQueue]); semua putaran berjalan satu per satu ([mutex]).
 *  - Kunci CPU parsial (batas waktu [WAKE_TIMEOUT_MS]) selama satu putaran, supaya panggilan server tidak terputus saat layar mati.
 *  - Tidak boleh pernah menjatuhkan layanan listener: semua galat ditangkap dan hanya nama jenisnya yang dicatat (tanpa isi pesan).
 */
object AutoReplyCoordinator {
    private const val WAKE_TAG = "smarteyex:autoreply"
    private const val WAKE_TIMEOUT_MS = 150_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val queue = AutoReplyQueue()

    /** Dipanggil dari onNotificationPosted (thread utama): hanya pekerjaan ringan di sini. */
    fun onPosted(service: NotificationListenerService, sbn: StatusBarNotification) {
        try {
            if (sbn.packageName !in AutoReplyPolicy.SUPPORTED_PACKAGES) return
            val context = service.applicationContext
            AutoReplyRepository.init(context)
            val settings = AutoReplyRepository.current()
            if (!settings.isActive(System.currentTimeMillis())) return
            // Layar sedang dipakai dan mode hanya untuk layar mati: tidak perlu membangunkan apa pun.
            if (settings.onlyWhenScreenOff && context.getSystemService(PowerManager::class.java)?.isInteractive == true) return
            val key = sbn.key
            if (!queue.offer(key)) return
            val lock = acquireWakeLock(context)
            scope.launch {
                try {
                    mutex.withLock {
                        queue.started(key)
                        process(service, context, key)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    unexpected(e)
                } finally {
                    release(lock)
                }
            }
        } catch (e: Throwable) {
            unexpected(e)
        }
    }

    private suspend fun process(service: NotificationListenerService, context: Context, key: String) {
        if (!AutoReplyNotifier.canAlert(context)) {
            // Peringatan krisis tidak bisa sampai ke pemilik: janji di teks bantuan tidak bisa ditepati, jadi tidak membalas apa pun.
            AutoReplyRepository.addLog(AutoReplyLogEntry(System.currentTimeMillis(), "-", "dilewati", "notifikasi SmartEyeX dimatikan; peringatan tidak bisa tampil"))
            return
        }
        var openChat: PendingIntent? = null
        val alerts = object : AutoReplyEngine.Alerts {
            override fun alertOwner(contactName: String, level: String) = AutoReplyNotifier.alertOwner(context, contactName, level, openChat)
        }
        val power = context.getSystemService(PowerManager::class.java)
        val runner = AutoReplyRunner(AutoReplyEngine(AutoReplyServerClient, ListenerSender, alerts), RepositoryStore) { System.currentTimeMillis() }
        runner.run(
            key = key,
            snapshot = { k ->
                // Keadaan notifikasi SAAT INI (bukan salinan dari saat peristiwa tiba): pesan baru bisa masuk selagi menunggu giliran.
                val current = runCatching { service.getActiveNotifications(arrayOf(k)) }.getOrNull()?.firstOrNull()
                if (current == null) {
                    null
                } else {
                    openChat = current.notification.contentIntent
                    ChatNotificationParser.build(ChatNotificationReader.read(current))
                }
            },
            screenInteractive = { power?.isInteractive == true },
            pause = { delay(it) },
        )
    }

    /** Pengiriman lewat aksi balas (RemoteInput) milik notifikasi WhatsApp itu sendiri, lewat jembatan yang sama dengan balasan manual. */
    private object ListenerSender : AutoReplyEngine.Sender {
        override fun send(chatKey: String, text: String): Boolean = NotificationRepository.sendReply(chatKey, text) == ReplyResult.SENT
    }

    private object RepositoryStore : AutoReplyRunner.Store {
        override fun settings() = AutoReplyRepository.current()
        override fun loadLedger(): AutoReplyLedger = AutoReplyRepository.loadLedger()
        override fun saveLedger(ledger: AutoReplyLedger) = AutoReplyRepository.saveLedger(ledger)
        override fun addLog(entry: AutoReplyLogEntry) = AutoReplyRepository.addLog(entry)
    }

    private fun acquireWakeLock(context: Context): PowerManager.WakeLock? = runCatching {
        context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_TAG).apply {
            setReferenceCounted(false)
            acquire(WAKE_TIMEOUT_MS)
        }
    }.getOrNull()

    private fun release(lock: PowerManager.WakeLock?) {
        runCatching { if (lock != null && lock.isHeld) lock.release() }
    }

    /** Hanya nama jenis galat yang dicatat: pesan galat bisa memuat potongan isi pesan. */
    private fun unexpected(e: Throwable) {
        runCatching {
            AutoReplyRepository.addLog(AutoReplyLogEntry(System.currentTimeMillis(), "-", "gagal", "galat tak terduga: " + e.javaClass.simpleName))
        }
    }
}
