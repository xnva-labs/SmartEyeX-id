package com.xnvalabs.smarteyex.data.live

/**
 * Mesin keputusan Kamera Live, murni Kotlin (tanpa Android, tanpa jaringan, jam datang dari pemanggil) supaya semua aturan
 * bisa diuji. Perekat ([LiveVisionRepository]) memberinya sampel kamera dan hasil jaringan, mesin menjawab "kirim apa sekarang".
 *
 * Gambaran air-selang-es-ember (docs/LIVE_VISION.md):
 * - air  = sampel kamera, mengalir terus (~1 per detik) ke [onSample];
 * - es   = model di server, hanya dipanggil bila pemandangan berubah atau heartbeat jatuh tempo ([tick]);
 * - ember= frame yang tergeser keluar dari [FrameRing] langsung dibuang; [stop] membuang semuanya;
 * - ingatan jangka pendek = ringkasan teks yang bertahan beberapa menit di [ShortTermMemory];
 * - pertanyaan baru ([ask]) menghentikan "pembuangan": frame terbaru di cincin dianalisis langsung, irisan berjalan dibatalkan.
 *
 * Tidak thread-safe; perekat membungkus semua panggilan dengan satu kunci.
 */
class LiveEngine(val cfg: LiveConfig) {
    enum class Status { OFF, WARMING, WATCHING, ANALYZING, ASKING, DARK, BACKOFF, SESSION_LIMIT, DAILY_LIMIT, DEVICE_STOP, ERROR }

    sealed class Action {
        object None : Action()

        /** Kirim satu irisan: [frames] tertua ke terbaru (JPEG), [memory] ringkasan jangka pendek (boleh kosong). */
        class SendSlice(val requestId: Int, val frames: List<ByteArray>, val memory: String) : Action()

        /** Kirim satu pertanyaan. [cancelRequestId] adalah permintaan berjalan yang harus dibatalkan (irisan atau pertanyaan lama). */
        class SendAsk(
            val requestId: Int,
            val frames: List<ByteArray>,
            val memory: String,
            val question: String,
            val cancelRequestId: Int?,
        ) : Action()

        /** Pertanyaan tidak bisa dijalankan; [reason] siap tampil. */
        class Unavailable(val reason: String) : Action()
    }

    /** Gambaran untuk layar. [captionAtMs] memakai jam yang sama dengan parameter nowMs. */
    data class Snapshot(
        val status: Status,
        val detail: String?,
        val caption: String?,
        val captionAtMs: Long,
        val slices: Int,
        val maxSlices: Int,
    )

    var status: Status = Status.OFF
        private set
    private var detail: String? = null
    var isRunning: Boolean = false
        private set

    private val ring = FrameRing(RING_CAPACITY)
    private val memory = ShortTermMemory()
    private var conditions = LiveConditions()

    private var sessionStartedAt = 0L
    private var nextSliceAt = 0L
    private var lastSliceAt = 0L
    private var lastSentThumb: ByteArray? = null
    private var lastSentFrameAt = Long.MIN_VALUE
    private var prevThumb: ByteArray? = null
    private var darkStreak = 0
    private var serverGapMs = 0L
    private var slices = 0
    private var caption: String? = null
    private var captionAt = 0L

    /** Keadaan sebelum irisan dikirim, untuk dikembalikan bila irisan gagal atau dibatalkan (perubahan adegan tidak boleh "habis terpakai"). */
    private class Pending(val id: Int, val thumb: ByteArray?, val frameAt: Long, val sliceAt: Long)

    private var pending: Pending? = null
    private var nextId = 0
    private var inFlightSlice: Int? = null
    private var inFlightAsk: Int? = null
    private var failures = 0
    private var backoffUntil = 0L

    // ------------------------------------------------------------------ siklus hidup

    fun start(nowMs: Long) {
        wipe()
        isRunning = true
        status = Status.WARMING
        sessionStartedAt = nowMs
        nextSliceAt = nowMs + WARMUP_MS
    }

    /** Berhenti dan buang semuanya: cincin, ingatan, keterangan, permintaan berjalan. */
    fun stop() {
        wipe()
        isRunning = false
        status = Status.OFF
        detail = null
    }

    private fun wipe() {
        ring.clear()
        memory.clear()
        caption = null
        captionAt = 0L
        lastSentThumb = null
        lastSentFrameAt = Long.MIN_VALUE
        prevThumb = null
        darkStreak = 0
        serverGapMs = 0L
        slices = 0
        inFlightSlice = null
        inFlightAsk = null
        pending = null
        failures = 0
        backoffUntil = 0L
        lastSliceAt = 0L
    }

    /** Pengguna menekan Lanjutkan setelah batas sesi. */
    fun extendSession(nowMs: Long) {
        if (!isRunning || status != Status.SESSION_LIMIT) return
        sessionStartedAt = nowMs
        slices = 0
        lastSentThumb = null
        nextSliceAt = nowMs + WARMUP_MS
        status = Status.WATCHING
        detail = null
    }

    fun setConditions(c: LiveConditions) {
        conditions = c
    }

    fun snapshot(): Snapshot = Snapshot(status, detail, caption, captionAt, slices, cfg.maxSlices)

    // ------------------------------------------------------------------ aliran sampel

    /** Satu sampel kamera. Sampel gagal (null) dan sampel saat dijeda diabaikan. */
    fun onSample(nowMs: Long, thumb: ByteArray?, jpeg: ByteArray?) {
        if (!isRunning || thumb == null || jpeg == null) return
        if (status in PAUSED) return
        if (SceneChangeDetector.isDark(thumb)) {
            darkStreak++
            if (darkStreak >= DARK_SAMPLES_TO_FLAG && inFlightAsk == null && inFlightSlice == null) {
                status = Status.DARK
                detail = "Gambar gelap atau kamera tertutup, tidak ada yang dikirim."
            }
            return
        }
        darkStreak = 0
        if (status == Status.DARK) {
            status = Status.WATCHING
            detail = null
        }
        prevThumb = thumb
        ring.push(LiveFrame(nowMs, jpeg, thumb))
        if (status == Status.WARMING) status = Status.WATCHING
    }

    // ------------------------------------------------------------------ keputusan

    /** Dipanggil perekat tiap ~250 ms. Mengembalikan irisan yang harus dikirim sekarang, atau [Action.None]. */
    fun tick(nowMs: Long): Action {
        if (!isRunning || status in TERMINAL) return Action.None
        if (conditions.thermalSevere) return halt(Status.DEVICE_STOP, "Ponsel terlalu panas. Kamera live dihentikan agar aman.")
        val pct = conditions.batteryPercent
        if (pct in 0 until LOW_BATTERY_STOP && !conditions.charging) {
            return halt(Status.DEVICE_STOP, "Baterai tinggal $pct%. Kamera live dihentikan untuk menghemat daya.")
        }
        if (status == Status.SESSION_LIMIT) return Action.None
        if (nowMs - sessionStartedAt >= cfg.sessionLimitMs || slices >= cfg.maxSlices) {
            status = Status.SESSION_LIMIT
            detail = "Sesi ${cfg.sessionLimitMs / 60_000} menit selesai. Tekan Lanjutkan sesi untuk meneruskan."
            return Action.None
        }
        if (inFlightAsk != null || inFlightSlice != null) return Action.None
        if (nowMs < backoffUntil) {
            status = Status.BACKOFF
            return Action.None
        }
        if (status == Status.BACKOFF) {
            status = Status.WATCHING
            detail = null
        }
        if (status == Status.DARK || status == Status.WARMING) return Action.None
        if (nowMs < nextSliceAt) return Action.None

        val fresh = ring.after(lastSentFrameAt)
        val newest = fresh.lastOrNull() ?: return Action.None
        val sent = lastSentThumb
        val changed = sent == null || SceneChangeDetector.score(sent, newest.thumb) >= cfg.changeThreshold
        val heartbeatDue = cfg.heartbeatMs > 0 && nowMs - lastSliceAt >= cfg.heartbeatMs
        if (!changed && !heartbeatDue) return Action.None

        val chosen = FrameRing.spread(fresh, cfg.framesPerSlice)
        val id = ++nextId
        inFlightSlice = id
        pending = Pending(id, lastSentThumb, lastSentFrameAt, lastSliceAt)
        lastSliceAt = nowMs
        lastSentThumb = newest.thumb
        lastSentFrameAt = newest.atMs
        nextSliceAt = nowMs + effectiveIntervalMs()
        status = Status.ANALYZING
        return Action.SendSlice(id, chosen.map { it.jpeg }, memory.summary(nowMs))
    }

    private fun effectiveIntervalMs(): Long {
        val slow = conditions.powerSave || (conditions.batteryPercent in 0..LOW_BATTERY_SLOW && !conditions.charging)
        val own = if (slow) cfg.sliceIntervalMs * 2 else cfg.sliceIntervalMs
        return maxOf(own, serverGapMs)
    }

    private fun halt(to: Status, why: String): Action {
        status = to
        detail = why
        ring.clear()
        inFlightSlice = null
        inFlightAsk = null
        pending = null
        return Action.None
    }

    /** Irisan berjalan batal atau gagal: kembalikan penanda "sudah dikirim" supaya adegan yang sama bisa dikirim ulang. */
    private fun rollbackPending(id: Int) {
        val p = pending ?: return
        if (p.id != id) return
        lastSentThumb = p.thumb
        lastSentFrameAt = p.frameAt
        lastSliceAt = p.sliceAt
        pending = null
    }

    // ------------------------------------------------------------------ hasil irisan

    /** Irisan berhasil. Mengembalikan false bila irisan itu sudah usang (dibatalkan oleh pertanyaan atau sesi sudah berhenti). */
    fun onSliceDone(requestId: Int, nowMs: Long, text: String, nextInMs: Long): Boolean {
        if (!isRunning || requestId != inFlightSlice) return false
        inFlightSlice = null
        pending = null
        failures = 0
        backoffUntil = 0L
        slices++
        val clean = ShortTermMemory.normalize(text)
        if (clean.isNotEmpty()) {
            if (ShortTermMemory.isNoChange(clean)) {
                if (caption != null) captionAt = nowMs
                memory.touch(nowMs)
            } else {
                caption = clean
                captionAt = nowMs
                memory.add(nowMs, clean)
            }
        }
        serverGapMs = nextInMs.coerceIn(0L, MAX_SERVER_GAP_MS)
        nextSliceAt = maxOf(nextSliceAt, lastSliceAt + effectiveIntervalMs())
        if (status == Status.ANALYZING) status = Status.WATCHING
        return true
    }

    /** Irisan atau pertanyaan gagal. Permintaan usang diabaikan. */
    fun onFailed(requestId: Int, nowMs: Long, failure: LiveFailure) {
        if (!isRunning) return
        val wasAsk = requestId == inFlightAsk
        when {
            requestId == inFlightSlice -> {
                inFlightSlice = null
                rollbackPending(requestId)
            }
            wasAsk -> inFlightAsk = null
            else -> return
        }
        when (failure.kind) {
            LiveFailure.Kind.QUOTA -> halt(Status.DAILY_LIMIT, failure.message)
            LiveFailure.Kind.FATAL -> halt(Status.ERROR, failure.message)
            LiveFailure.Kind.TRANSIENT -> {
                failures++
                if (failures >= MAX_FAILURES) {
                    halt(Status.ERROR, "Koneksi terus bermasalah, Kamera Live dihentikan. " + failure.message)
                } else {
                    val wait = maxOf(backoffMs(failures), failure.retryAfterMs.coerceAtMost(MAX_BACKOFF_MS))
                    backoffUntil = nowMs + wait
                    nextSliceAt = backoffUntil  // coba lagi begitu jeda habis (bukan menunggu satu interval penuh)
                    status = Status.BACKOFF
                    detail = failure.message + " Mencoba lagi dalam ${(wait + 999) / 1000} dtk."
                }
            }
        }
    }

    // ------------------------------------------------------------------ pertanyaan

    /** Pertanyaan tentang apa yang terlihat. Memakai frame terbaru di cincin (termasuk yang sudah dikirim sebagai irisan). */
    fun ask(nowMs: Long, question: String): Action {
        if (!isRunning || status == Status.OFF) return Action.Unavailable("Kamera Live belum menyala. Nyalakan dulu.")
        when (status) {
            Status.SESSION_LIMIT -> return Action.Unavailable("Sesi dijeda. Tekan Lanjutkan sesi dulu.")
            Status.DAILY_LIMIT -> return Action.Unavailable("Batas harian Kamera Live tercapai.")
            Status.DARK -> return Action.Unavailable("Gambar gelap atau kamera tertutup. Arahkan kamera ke tempat yang lebih terang.")
            Status.DEVICE_STOP, Status.ERROR -> return Action.Unavailable(detail ?: "Kamera Live berhenti.")
            else -> {}
        }
        val q = question.trim()
        if (q.isEmpty()) return Action.Unavailable("Pertanyaannya kosong.")
        val newest = ring.newest()
        if (newest == null || nowMs - newest.atMs > FRESH_MS) {
            return Action.Unavailable("Kamera belum menangkap gambar yang cukup baru. Tunggu sebentar lalu tanya lagi.")
        }
        val frames = FrameRing.spread(ring.all(), cfg.askFrames).map { it.jpeg }
        val cancel = inFlightSlice ?: inFlightAsk
        inFlightSlice?.let { rollbackPending(it) }
        inFlightSlice = null
        val id = ++nextId
        inFlightAsk = id
        status = Status.ASKING
        detail = null
        return Action.SendAsk(id, frames, memory.summary(nowMs), q, cancel)
    }

    /** Jawaban datang. false bila pertanyaan sudah digantikan atau sesi berhenti. Balasan krisis tidak masuk ingatan. */
    fun onAskDone(requestId: Int, nowMs: Long, question: String, text: String, crisis: Boolean, nextInMs: Long): Boolean {
        if (!isRunning || requestId != inFlightAsk) return false
        inFlightAsk = null
        failures = 0
        backoffUntil = 0L
        if (!crisis && text.isNotBlank()) {
            memory.add(nowMs, "Ditanya \"" + ShortTermMemory.normalize(question).take(80) + "\", dijawab: " + ShortTermMemory.normalize(text).take(160))
        }
        serverGapMs = nextInMs.coerceIn(0L, MAX_SERVER_GAP_MS)
        nextSliceAt = maxOf(nextSliceAt, nowMs + serverGapMs)
        if (status == Status.ASKING) status = Status.WATCHING
        return true
    }

    /** Permintaan dibatalkan tanpa kegagalan (coroutine dibatalkan). */
    fun onCancelled(requestId: Int) {
        if (requestId == inFlightSlice) {
            inFlightSlice = null
            rollbackPending(requestId)
            if (status == Status.ANALYZING) status = Status.WATCHING
        }
        if (requestId == inFlightAsk) {
            inFlightAsk = null
            if (status == Status.ASKING) status = Status.WATCHING
        }
    }

    companion object {
        const val RING_CAPACITY = 3
        const val WARMUP_MS = 1_500L
        const val FRESH_MS = 6_000L
        const val DARK_SAMPLES_TO_FLAG = 2
        const val LOW_BATTERY_STOP = 10
        const val LOW_BATTERY_SLOW = 20
        const val MAX_FAILURES = 6
        const val MAX_BACKOFF_MS = 60_000L
        const val MAX_SERVER_GAP_MS = 60_000L
        private val PAUSED = setOf(Status.SESSION_LIMIT, Status.DAILY_LIMIT, Status.DEVICE_STOP, Status.ERROR)
        private val TERMINAL = setOf(Status.DAILY_LIMIT, Status.DEVICE_STOP, Status.ERROR)

        /** 5, 10, 20, 40, 60, 60 ... detik. */
        fun backoffMs(failures: Int): Long = minOf(MAX_BACKOFF_MS, 5_000L shl (failures - 1).coerceIn(0, 6))
    }
}
