package com.xnvalabs.smarteyex.data.live

import android.content.Context
import android.content.SharedPreferences
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import android.util.Base64
import androidx.compose.runtime.mutableStateOf
import com.xnvalabs.smarteyex.data.net.ApiClient
import com.xnvalabs.smarteyex.data.net.CloudGate
import com.xnvalabs.smarteyex.data.privacy.PrivacyRepository
import com.xnvalabs.smarteyex.data.reengage.ReEngagementRepository
import com.xnvalabs.smarteyex.data.xnai.CrisisGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Jawaban atas pertanyaan tentang gambar. [crisis] true berarti balasan krisis statis (tampilkan tombol bantuan). */
data class LiveAnswer(val text: String, val crisis: Boolean)

/** Gambaran mesin untuk layar. [captionAtMs] memakai jam monoton SystemClock.elapsedRealtime(). */
data class LiveUiState(
    val status: LiveEngine.Status = LiveEngine.Status.OFF,
    val detail: String? = null,
    val caption: String? = null,
    val captionAtMs: Long = 0L,
    val slices: Int = 0,
    val maxSlices: Int = 0,
    val profile: String = LiveConfig.HEMAT.name,
)

/**
 * Perekat kamera live (docs/LIVE_VISION.md): menjalankan [LiveEngine] dengan coroutine dan jaringan, memegang status untuk layar,
 * dan menjadi pintu tunggal untuk pertanyaan (ketikan di layar maupun suara lewat PhoneVoiceAssistant).
 *
 * Aturan yang ditegakkan di sini:
 * - Camera ON dan Cloud Processing ON harus lolos sebelum sesi mulai, sebelum tiap pertanyaan, dan terus dicek selama sesi
 *   ([precondition]); dicabut di tengah sesi berarti sesi berhenti seketika.
 * - Pertanyaan diperiksa [CrisisGuard] lebih dulu, sebelum gerbang cloud dan jaringan; balasannya statis dan tidak mengirim gambar.
 * - Frame dan ingatan hanya di RAM. Tidak ada kode di sini yang menulis ke penyimpanan.
 * - Berhenti (tombol, layar ditinggalkan, kondisi panas atau baterai, galat fatal, kuota harian) membuang semuanya.
 *
 * Tiap sesi punya [LiveEngine] sendiri dan semua coroutine sesi memegang mesin sesinya, bukan [engine] global: pekerjaan lama
 * yang masih berakhir setelah sesi baru mulai (berhenti lalu mulai cepat) tidak bisa menyentuh mesin sesi baru.
 */
object LiveVisionRepository {
    private const val PREFS = "smarteyex_live"
    private const val KEY_PROFILE = "profile"
    private const val SLICE_TIMEOUT_MS = 45_000
    private const val ASK_TIMEOUT_MS = 60_000
    private const val TICK_MS = 250L
    private const val CONDITIONS_EVERY_MS = 5_000L
    private const val PATH = "/v1/xnai/vision/live"
    private const val MAX_QUESTION_CHARS = 500
    private val TERMINAL = setOf(LiveEngine.Status.DAILY_LIMIT, LiveEngine.Status.DEVICE_STOP, LiveEngine.Status.ERROR)

    val state = mutableStateOf(LiveUiState())

    /** Jawaban pertanyaan terakhir; dikosongkan saat berhenti. */
    val answer = mutableStateOf<LiveAnswer?>(null)
    val asking = mutableStateOf(false)

    /** True selama sesi berjalan. */
    val active = mutableStateOf(false)

    private val lock = Any()
    private var engine = LiveEngine(LiveConfig.HEMAT)
    private val jobs = ConcurrentHashMap<Int, Job>()
    private val askCount = AtomicInteger(0)

    @Volatile
    private var scope: CoroutineScope? = null
    private var appContext: Context? = null
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        state.value = LiveUiState(profile = profile)
    }

    /** Profil kecepatan terpilih (HEMAT, SEIMBANG, PENUH); berlaku pada sesi berikutnya. */
    var profile: String
        get() = LiveConfig.byName(prefs?.getString(KEY_PROFILE, null)).name
        set(value) {
            prefs?.edit()?.putString(KEY_PROFILE, LiveConfig.byName(value).name)?.apply()
            if (!active.value) state.value = state.value.copy(profile = profile)
        }

    private fun now(): Long = SystemClock.elapsedRealtime()

    /** Alasan penolakan, atau null bila kamera live boleh dipakai. */
    fun precondition(): String? {
        if (!PrivacyRepository.settings.value.cameraEnabled) return "Camera OFF. Nyalakan di Privacy Control."
        CloudGate.check()?.let { return it }
        return null
    }

    /** Mulai sesi. Mengembalikan pesan galat, atau null bila berhasil. Kamera sendiri dipasang oleh layar. */
    fun start(): String? {
        precondition()?.let { return it }
        val ctx = appContext ?: return "Kamera live belum siap."
        val eng = synchronized(lock) {
            if (engine.isRunning) return null
            LiveEngine(LiveConfig.byName(profile)).also { e ->
                e.start(now())
                e.setConditions(readConditions(ctx))
                engine = e
            }
        }
        answer.value = null
        active.value = true
        val sc = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = sc
        sc.launch { loop(eng) }
        publish(eng)
        return null
    }

    /** Berhenti dan buang semuanya (ingatan, frame, jawaban). Aman dipanggil berulang. */
    fun stop() {
        val eng = synchronized(lock) { engine }
        release(eng)
        state.value = LiveUiState(profile = profile)
    }

    /** Pengguna menekan Lanjutkan setelah batas sesi. */
    fun extendSession() {
        val eng = synchronized(lock) { engine.also { it.extendSession(now()) } }
        publish(eng)
    }

    /** Dipanggil penyampel kamera (thread kamera) untuk tiap sampel. */
    fun onSample(thumb: ByteArray?, jpeg: ByteArray?) {
        synchronized(lock) { engine.onSample(now(), thumb, jpeg) }
    }

    /** Interval sampel yang diminta profil sesi ini (ms). */
    fun sampleIntervalMs(): Long = synchronized(lock) { engine.cfg.sampleIntervalMs }

    /** Jalur suara: ucapan bernada pertanyaan visual dialihkan ke sini hanya bila sesi aktif. */
    fun wantsSpeech(text: String): Boolean = active.value && VisualQuestion.isVisual(text)

    /**
     * Tanya tentang apa yang terlihat. Pemeriksaan krisis berjalan lebih dulu (tanpa jaringan). Mengembalikan jawaban atau galat siap tampil.
     * Pertanyaan yang digantikan pertanyaan baru, atau sesi yang berhenti di tengah jalan, menghasilkan kegagalan.
     */
    suspend fun ask(question: String): Result<LiveAnswer> {
        val level = CrisisGuard.assess(question)
        if (level != CrisisGuard.LEVEL_NONE) {
            ReEngagementRepository.noteCrisis()
            val reply = LiveAnswer(CrisisGuard.replyFor(level), crisis = true)
            answer.value = reply
            return Result.success(reply)
        }
        precondition()?.let { return Result.failure(IllegalStateException(it)) }
        val (eng, action) = synchronized(lock) {
            val e = engine
            e to e.ask(now(), question)
        }
        val send = when (action) {
            is LiveEngine.Action.SendAsk -> action
            is LiveEngine.Action.Unavailable -> return Result.failure(IllegalStateException(action.reason))
            else -> return Result.failure(IllegalStateException("Pertanyaan tidak bisa dijalankan sekarang."))
        }
        send.cancelRequestId?.let { jobs.remove(it)?.cancel() }
        asking.value = askCount.incrementAndGet() > 0
        publish(eng)
        return try {
            val reply = post(send.frames, send.memory, send.question)
            val ok = synchronized(lock) { eng.onAskDone(send.requestId, now(), send.question, reply.text, reply.crisis, reply.nextInMs) }
            if (!ok) {
                Result.failure(
                    IllegalStateException(
                        if (active.value) "Pertanyaan digantikan oleh pertanyaan baru." else "Kamera Live berhenti sebelum jawaban datang.",
                    ),
                )
            } else if (reply.text.isBlank()) {
                Result.failure(IllegalStateException("Tidak ada jawaban dari model gambar."))
            } else {
                if (reply.crisis) ReEngagementRepository.noteCrisis()
                val a = LiveAnswer(reply.text, reply.crisis)
                answer.value = a
                Result.success(a)
            }
        } catch (e: CancellationException) {
            synchronized(lock) { eng.onCancelled(send.requestId) }
            throw e
        } catch (e: Exception) {
            report(eng, send.requestId, e)
            Result.failure(IllegalStateException(describe(e)))
        } finally {
            asking.value = askCount.decrementAndGet() > 0
            publish(eng)
        }
    }

    // ------------------------------------------------------------------ loop sesi

    private suspend fun loop(eng: LiveEngine) {
        var lastConditionsAt = 0L
        while (currentCoroutineContext().isActive) {
            val t = now()
            val ctx = appContext
            if (ctx != null && t - lastConditionsAt >= CONDITIONS_EVERY_MS) {
                lastConditionsAt = t
                val c = readConditions(ctx)
                synchronized(lock) { eng.setConditions(c) }
            }
            // Camera OFF atau Cloud Processing OFF di tengah sesi: berhenti seketika, sama seperti tombol Berhenti.
            val reason = precondition()
            if (reason != null) {
                finish(eng, LiveEngine.Status.DEVICE_STOP, reason)
                return
            }
            val action = synchronized(lock) { eng.tick(t) }
            if (action is LiveEngine.Action.SendSlice) launchSlice(eng, action)
            val snap = synchronized(lock) { eng.snapshot() }
            if (snap.status in TERMINAL) {
                finish(eng, snap.status, snap.detail)
                return
            }
            publish(eng, snap)
            delay(TICK_MS)
        }
    }

    /**
     * Kirim satu irisan di coroutine sendiri. Dimulai LAZY setelah terdaftar di [jobs] supaya pekerjaan yang selesai sangat cepat
     * tidak sempat menghapus dirinya sebelum didaftarkan (yang meninggalkan entri basi).
     */
    private fun launchSlice(eng: LiveEngine, a: LiveEngine.Action.SendSlice) {
        val sc = scope ?: return
        val job = sc.launch(start = CoroutineStart.LAZY) {
            try {
                val reply = post(a.frames, a.memory, null)
                synchronized(lock) { eng.onSliceDone(a.requestId, now(), reply.text, reply.nextInMs) }
            } catch (e: CancellationException) {
                synchronized(lock) { eng.onCancelled(a.requestId) }
                throw e
            } catch (e: Exception) {
                report(eng, a.requestId, e)
            } finally {
                jobs.remove(a.requestId)
                publish(eng)
            }
        }
        jobs[a.requestId] = job
        job.start()
    }

    // ------------------------------------------------------------------ jaringan

    private class Reply(val text: String, val crisis: Boolean, val nextInMs: Long)

    /** [question] null berarti irisan rutin. Gambar dikirim sebagai base64 tanpa pembungkus baris; tidak ada yang ditulis ke disk. */
    private suspend fun post(frames: List<ByteArray>, memory: String, question: String?): Reply {
        val arr = JSONArray()
        for (f in frames) arr.put(Base64.encodeToString(f, Base64.NO_WRAP))
        val body = JSONObject().put("frames", arr)
        if (memory.isNotBlank()) body.put("memory", memory)
        if (!question.isNullOrBlank()) body.put("question", question.take(MAX_QUESTION_CHARS))
        val timeout = if (question != null) ASK_TIMEOUT_MS else SLICE_TIMEOUT_MS
        val res = ApiClient.call("POST", PATH, body, timeoutMs = timeout)
        return Reply(res.optString("reply", ""), res.optBoolean("crisis", false), res.optLong("nextInMs", 0L))
    }

    /** Teruskan kegagalan ke mesin (jeda, hentikan, atau tandai galat) sesuai pengelompokan [LiveFailures]. */
    private fun report(eng: LiveEngine, requestId: Int, e: Throwable) {
        val text = describe(e)
        val failure = if (e is ApiClient.ApiException) {
            LiveFailures.classify(e.status, e.code, text)
        } else {
            LiveFailure(LiveFailure.Kind.TRANSIENT, text)
        }
        synchronized(lock) { eng.onFailed(requestId, now(), failure) }
    }

    private fun describe(e: Throwable): String = ApiClient.describe(e)

    // ------------------------------------------------------------------ penutupan sesi

    /**
     * Berhenti karena sebab selain tombol (batas harian, panas, baterai, galat, izin dicabut): semuanya dibuang, tetapi alasan
     * tetap tampil di layar sampai pengguna memulai lagi atau menutup layar ([stop] mengembalikan ke OFF).
     */
    private fun finish(eng: LiveEngine, status: LiveEngine.Status, detail: String?) {
        if (!release(eng)) return
        state.value = LiveUiState(status = status, detail = detail, profile = profile)
    }

    /**
     * Lepaskan sesi [eng] bila itu masih sesi yang berjalan: mesin dihentikan (cincin, ingatan, keterangan dibuang), pekerjaan
     * jaringan dibatalkan, jawaban dikosongkan. false bila sesi itu sudah digantikan atau sudah berhenti.
     */
    private fun release(eng: LiveEngine): Boolean {
        synchronized(lock) {
            if (engine !== eng || !eng.isRunning) return false
            eng.stop()
        }
        active.value = false
        asking.value = false
        answer.value = null
        val sc = scope
        scope = null
        jobs.clear()
        sc?.cancel()
        return true
    }

    private fun publish(eng: LiveEngine, snap: LiveEngine.Snapshot? = null) {
        // Hanya sesi yang sedang berjalan yang boleh menulis status; pekerjaan lama tidak boleh menimpa OFF atau alasan berhenti.
        val s = synchronized(lock) {
            if (engine !== eng || !eng.isRunning) return
            snap ?: eng.snapshot()
        }
        if (!active.value) return
        state.value = LiveUiState(s.status, s.detail, s.caption, s.captionAtMs, s.slices, s.maxSlices, profile)
    }

    private fun readConditions(ctx: Context): LiveConditions {
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        // 0 dan nilai di luar 1..100 dianggap tidak diketahui (sebagian emulator melaporkan 0), supaya tidak salah menghentikan sesi.
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 1..100 } ?: -1
        val severe = pm != null && pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
        return LiveConditions(
            batteryPercent = pct,
            charging = bm?.isCharging ?: false,
            thermalSevere = severe,
            powerSave = pm?.isPowerSaveMode ?: false,
        )
    }
}
