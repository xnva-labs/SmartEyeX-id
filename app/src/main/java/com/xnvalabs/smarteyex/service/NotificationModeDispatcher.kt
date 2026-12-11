package com.xnvalabs.smarteyex.service

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager
import com.xnvalabs.smarteyex.data.glasses.GlassesRepository
import com.xnvalabs.smarteyex.data.notifications.NotificationPreferencesRepository
import com.xnvalabs.smarteyex.data.notifications.NotificationRepository
import com.xnvalabs.smarteyex.data.notifications.TextCard

/** Executes the selected SmartEyeX notification mode for a newly posted notification. */
object NotificationModeDispatcher {
    fun dispatch(context: Context, sender: String, message: String) {
        val mode = NotificationPreferencesRepository.modeIndex()
        NotificationRepository.modeStatus.value = when (mode) {
            0 -> if (vibrate(context)) "Notifikasi baru: getar ponsel." else "Mode Getar tidak tersedia pada perangkat ini."
            1 -> {
                val accepted = GlassesRepository.announceNotification(listOf(sender, message).filter { it.isNotBlank() }.joinToString(". "), sender)
                // Speaker tidak tersedia: tampilkan teksnya sebagai kartu supaya pesan tidak hilang begitu saja.
                NotificationRepository.textCard.value =
                    if (accepted) null else TextCard(sender, message, "Kacamata belum terhubung atau sedang sibuk, jadi pesan ini tidak dibacakan.")
                if (accepted) "Perintah Speak diterima dan dijadwalkan ke kacamata." else "Mode Speak tidak aktif: hubungkan dan autentikasi kacamata, atau tunggu tindakan sebelumnya selesai."
            }
            2 -> {
                val accepted = GlassesRepository.signalNotification()
                if (accepted) "Perintah nada diterima dan dijadwalkan ke speaker kacamata." else "Mode Dering tidak aktif: hubungkan dan autentikasi kacamata, atau tunggu tindakan sebelumnya selesai."
            }
            else -> "Mode Senyap: tidak ada sinyal tambahan dari SmartEyeX."
        }
    }

    private fun vibrate(context: Context): Boolean {
        return try {
            val manager = context.getSystemService(VibratorManager::class.java) ?: return false
            val vibrator = manager.defaultVibrator
            if (!vibrator.hasVibrator()) return false
            vibrator.vibrate(VibrationEffect.createOneShot(180L, VibrationEffect.DEFAULT_AMPLITUDE))
            true
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }
}
