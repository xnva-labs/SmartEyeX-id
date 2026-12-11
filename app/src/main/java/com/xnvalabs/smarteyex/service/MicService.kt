package com.xnvalabs.smarteyex.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.xnvalabs.smarteyex.MainActivity
import com.xnvalabs.smarteyex.R
import com.xnvalabs.smarteyex.data.net.CloudGate
import com.xnvalabs.smarteyex.data.privacy.PrivacyRepository
import com.xnvalabs.smarteyex.data.voice.EnergyVad
import com.xnvalabs.smarteyex.data.voice.MicRepository
import com.xnvalabs.smarteyex.data.voice.PhoneVoiceAssistant
import com.xnvalabs.smarteyex.data.voice.VoiceProfileAnalyzer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Mikrofon ON (rencana v2, Fase 3): foreground service bertipe microphone dengan notifikasi permanen dan tombol Matikan.
 * Mendengarkan terus lewat mikrofon ponsel; pendeteksi suara di perangkat ([EnergyVad]) memotong ucapan, dan hanya potongan
 * ucapan yang diproses oleh [PhoneVoiceAssistant]. Diam dan derau tidak pernah dikirim.
 *
 * Tidak dimulai otomatis (START_NOT_STICKY, tidak ada pemicu BOOT_COMPLETED). Selama asisten memproses dan berbicara,
 * mikrofon tetap dibaca tetapi tidak dianalisis, supaya suara asisten sendiri tidak dianggap ucapan pengguna.
 */
class MicService : Service() {
    companion object {
        const val ACTION_STOP = "com.xnvalabs.smarteyex.action.MIC_STOP"
        private const val CHANNEL = "smarteyex_mic"
        private const val NOTIFICATION_ID = 4108
        private const val TAIL_MS = 800L
        private const val MAX_CONSECUTIVE_FAILURES = 3

        @Volatile
        var running = false
            private set
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var readJob: Job? = null
    private var workJob: Job? = null
    private var guardJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        MicRepository.init(this)
        if (intent?.action == ACTION_STOP) {
            MicRepository.turnOff(this)
            stopSelf()
            return START_NOT_STICKY
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            MicRepository.fail("Izin mikrofon dicabut, mic tidak bisa menyala.")
            stopSelf()
            return START_NOT_STICKY
        }
        val started = runCatching {
            startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        }
        if (started.isFailure) {
            MicRepository.fail("Android menolak layanan mikrofon: ${started.exceptionOrNull()?.message ?: "tidak diketahui"}")
            stopSelf()
            return START_NOT_STICKY
        }
        if (readJob?.isActive != true) {
            running = true
            MicRepository.onServiceRunning()
            startListening()
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(): android.app.Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Mikrofon aktif", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getBroadcast(
            this, 1,
            Intent(this, MicControlReceiver::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Mikrofon SmartEyeX aktif")
            .setContentText("Mendengarkan. Ucapan dikirim ke server untuk diproses. Ketuk Matikan untuk berhenti.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Mendengarkan. Hanya potongan ucapan yang dikirim ke server untuk diproses. Ketuk Matikan untuk berhenti."))
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(R.drawable.ic_notification, "Matikan", stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    @SuppressLint("MissingPermission") // izin diperiksa di onStartCommand sebelum sampai ke sini
    private fun startListening() {
        val segments = Channel<ShortArray>(capacity = 2, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        val assistantBusy = AtomicBoolean(false)
        val mutedUntil = AtomicLong(0L)

        readJob = scope.launch(Dispatchers.IO) {
            val rate = VoiceProfileAnalyzer.SAMPLE_RATE
            val minBuffer = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuffer, rate),
                )
            } catch (e: Exception) {
                null
            }
            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder?.release()
                MicRepository.fail("Mikrofon tidak bisa dibuka (mungkin sedang dipakai aplikasi lain).")
                withContext(Dispatchers.Main) { stopSelf() }
                return@launch
            }
            val vad = EnergyVad()
            val frame = ShortArray(EnergyVad.FRAME_SAMPLES)
            try {
                recorder.startRecording()
                while (isActive) {
                    var n = 0
                    while (n < frame.size && isActive) {
                        val r = recorder.read(frame, n, frame.size - n)
                        if (r <= 0) {
                            MicRepository.fail("Pembacaan mikrofon terhenti.")
                            withContext(Dispatchers.Main) { stopSelf() }
                            return@launch
                        }
                        n += r
                    }
                    if (assistantBusy.get() || System.currentTimeMillis() < mutedUntil.get()) {
                        vad.reset()
                        continue
                    }
                    vad.push(frame.copyOf())?.let { segments.trySend(it) }
                }
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
            }
        }

        // Penjaga: bila izin Privacy Control dicabut atau sesi server hilang, mic langsung dimatikan, tidak menunggu ucapan berikutnya.
        guardJob = scope.launch {
            while (isActive) {
                delay(2_000L)
                val problem = if (!PrivacyRepository.settings.value.microphoneEnabled) {
                    "Microphone dimatikan di Privacy Control, mic ikut dimatikan."
                } else {
                    CloudGate.check()?.let { "$it Mic dimatikan." }
                }
                if (problem != null) {
                    withContext(Dispatchers.Main) {
                        MicRepository.turnOff(this@MicService, problem)
                        stopSelf()
                    }
                    return@launch
                }
            }
        }

        workJob = scope.launch {
            var failures = 0
            for (pcm in segments) {
                assistantBusy.set(true)
                try {
                    when (val out = PhoneVoiceAssistant.handle(this@MicService, pcm)) {
                        is PhoneVoiceAssistant.Outcome.Replied -> {
                            failures = 0
                            MicRepository.addLog("XNAI: ${out.reply}")
                            MicRepository.addLog("Kamu: ${out.heard}")
                        }
                        is PhoneVoiceAssistant.Outcome.MicOff -> {
                            withContext(Dispatchers.Main) {
                                MicRepository.turnOff(this@MicService, "Mic dimatikan dengan perintah suara.")
                                stopSelf()
                            }
                            return@launch
                        }
                        PhoneVoiceAssistant.Outcome.NothingHeard -> failures = 0
                        is PhoneVoiceAssistant.Outcome.Failed -> {
                            if (out.fatal || ++failures >= MAX_CONSECUTIVE_FAILURES) {
                                withContext(Dispatchers.Main) {
                                    MicRepository.turnOff(this@MicService, if (out.fatal) out.message else "Mic dimatikan karena gagal berulang: ${out.message}")
                                    stopSelf()
                                }
                                return@launch
                            }
                            MicRepository.addLog("Gagal: ${out.message}")
                        }
                    }
                } finally {
                    mutedUntil.set(System.currentTimeMillis() + TAIL_MS)
                    assistantBusy.set(false)
                }
            }
        }
    }

    override fun onDestroy() {
        running = false
        scope.cancel()
        MicRepository.onServiceStopped()
        super.onDestroy()
    }
}
