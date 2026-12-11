package com.xnvalabs.smarteyex.data.voice

import android.content.Context
import android.media.AudioManager
import com.xnvalabs.smarteyex.data.autoreply.AutoReplyRepository
import com.xnvalabs.smarteyex.data.live.LiveVisionRepository
import com.xnvalabs.smarteyex.data.media.MusicRepository
import com.xnvalabs.smarteyex.service.AssistantNotifier
import java.util.TimeZone

/** Pelaksana perintah suara di Android. Semua keputusan dan kalimat ada di [VoiceCommandExecutor]; di sini hanya pemanggilan sistem. */
class AndroidCommandHost(context: Context) : CommandHost {
    private val context: Context = context.applicationContext

    override fun nowMs(): Long = System.currentTimeMillis()

    override fun timeZone(): TimeZone = TimeZone.getDefault()

    override fun musicPlay(query: String): MusicStart = MusicRepository.play(context, query)

    override fun musicControl(control: MusicControl): MusicControlResult = MusicRepository.control(context, control)

    override fun volume(up: Boolean): VolumeResult {
        val audio = context.getSystemService(AudioManager::class.java) ?: return VolumeResult(0, 0, false)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val before = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val target = VolumeMath.target(before, max, up)
        if (target != before) audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        val after = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        return VolumeResult(after, max, after != before)
    }

    override fun autoReplyActive(): Boolean {
        AutoReplyRepository.init(context)
        return AutoReplyRepository.current().isActive(System.currentTimeMillis())
    }

    override fun enableAutoReply(durationMs: Long): String? = AutoReplyRepository.enable(context, durationMs)

    override fun disableAutoReply() = AutoReplyRepository.disable(context)

    /** Gerbang Camera ON dan Cloud ON dicek lebih dulu; layar sendiri hanya dibuka bila SmartEyeX sedang tampil, selain itu lewat ketukan. */
    override fun openLive(): LiveOpenResult {
        LiveVisionRepository.init(context)
        LiveVisionRepository.precondition()?.let { return LiveOpenResult.Refused(it) }
        if (AppLinks.foreground) {
            AppLinks.requestOpenLive()
            return LiveOpenResult.Opened
        }
        return if (AssistantNotifier.offerLive(context)) LiveOpenResult.NeedsTap else LiveOpenResult.Refused("Izinkan notifikasi SmartEyeX supaya kamera live bisa dibuka dari suara.")
    }

    override fun closeLive(): Boolean {
        LiveVisionRepository.init(context)
        if (!LiveVisionRepository.active.value) return false
        LiveVisionRepository.stop()
        return true
    }
}
