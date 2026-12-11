package com.xnvalabs.smarteyex.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import android.os.Build
import android.content.pm.PackageManager
import android.Manifest
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.xnvalabs.smarteyex.MainActivity
import com.xnvalabs.smarteyex.R
import com.xnvalabs.smarteyex.data.autoreply.AutoReplyRepository
import com.xnvalabs.smarteyex.data.reengage.ReEngagementRepository
import com.xnvalabs.smarteyex.data.reminder.ReminderRepository
import com.xnvalabs.smarteyex.data.voice.MicRepository

/**
 * Android clears all AlarmManager alarms on reboot (and on app update),
 * so without this every reminder would silently stop until the user
 * reopened the app. Re-arms every saved reminder on BOOT_COMPLETED and
 * MY_PACKAGE_REPLACED.
 *
 * Mikrofon: layanan mic TIDAK dimulai dari sini (Android 14+ melarangnya, dan kalau OFF ya tidak boleh menyala sendiri).
 * Bila mic sedang ON saat ponsel mati atau aplikasi diperbarui, hanya ditampilkan satu notifikasi "ketuk untuk menyalakan".
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            ReminderRepository.init(context)
            ReminderRepository.rescheduleAll()
            if (MicRepository.consumeWantedFlag(context)) notifyMicOff(context)
            ReEngagementRepository.init(context)
            if (ReEngagementRepository.enabled.value) ReEngagementRepository.schedule(context)
            AutoReplyRepository.restore(context)
        }
    }

    private fun notifyMicOff(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Mikrofon", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 2,
            Intent(context, MainActivity::class.java).putExtra(MicRepository.EXTRA_RESUME_MIC, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Mikrofon SmartEyeX mati")
            .setContentText("Mic mati setelah restart. Ketuk untuk menyalakan lagi.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        val hasNotificationPermission =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED

        if (hasNotificationPermission) {
            try {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            } catch (_: SecurityException) {
                // Izin notifikasi dapat dicabut oleh pengguna.
            }
        }
    }

    private companion object {
        const val CHANNEL = "smarteyex_mic_reboot"
        const val NOTIFICATION_ID = 4109
    }
}
