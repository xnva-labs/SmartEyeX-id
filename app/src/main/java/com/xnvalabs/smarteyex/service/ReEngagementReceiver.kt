package com.xnvalabs.smarteyex.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.xnvalabs.smarteyex.MainActivity
import com.xnvalabs.smarteyex.R
import com.xnvalabs.smarteyex.data.reengage.ReEngagementPolicy
import com.xnvalabs.smarteyex.data.reengage.ReEngagementRepository

/**
 * Pemeriksaan harian pesan "kangen". Memutuskan lewat [ReEngagementPolicy]; hanya bila keputusannya SEND dan notifikasi diizinkan
 * sebuah notifikasi teks lokal ditampilkan. Selalu menjadwalkan pemeriksaan berikutnya.
 */
class ReEngagementReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReEngagementRepository.init(context)
        val now = System.currentTimeMillis()
        val decision = ReEngagementPolicy.decide(now, ReEngagementRepository.state())
        if (decision == ReEngagementPolicy.Decision.SEND && NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            val text = ReEngagementRepository.takeMessage(now)
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Sapaan XNAI", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(
                context, 3, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("XNAI")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification) }
        }
        if (decision != ReEngagementPolicy.Decision.DISABLED) ReEngagementRepository.schedule(context)
    }

    private companion object {
        const val CHANNEL = "smarteyex_companion"
        const val NOTIFICATION_ID = 4110
    }
}
