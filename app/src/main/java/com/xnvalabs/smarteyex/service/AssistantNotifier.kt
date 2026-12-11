package com.xnvalabs.smarteyex.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.xnvalabs.smarteyex.MainActivity
import com.xnvalabs.smarteyex.R
import com.xnvalabs.smarteyex.data.voice.AppLinks

/**
 * Notifikasi "ketuk untuk ..." untuk perintah suara yang tidak boleh dijalankan Android dari latar belakang (membuka aplikasi musik,
 * hasil pencarian web, layar Kamera Live). Ketukan pengguna pada notifikasi dikecualikan dari larangan itu. Hilang sendiri setelah 2 menit
 * supaya tidak menumpuk perintah usang.
 */
object AssistantNotifier {
    private const val CHANNEL = "smarteyex_assistant"
    private const val ID_OFFER = 4300
    private const val TIMEOUT_MS = 120_000L
    private const val REQUEST_OPEN_LIVE = 21
    const val REQUEST_MUSIC = 22

    /** [action] dibuat dengan FLAG_IMMUTABLE. Mengembalikan true bila notifikasi benar-benar dipasang. */
    fun offer(context: Context, title: String, text: String, action: PendingIntent): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Perintah suara", NotificationManager.IMPORTANCE_HIGH))
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(action)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setTimeoutAfter(TIMEOUT_MS)
            .build()
        return runCatching { NotificationManagerCompat.from(context).notify(ID_OFFER, notification) }.isSuccess
    }

    /** Intent yang membawa MainActivity ke depan tanpa membuat salinan baru, dengan permintaan membuka Kamera Live. */
    fun openLiveIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(AppLinks.EXTRA_OPEN_LIVE, true)

    fun offerLive(context: Context): Boolean {
        val action = PendingIntent.getActivity(
            context, REQUEST_OPEN_LIVE, openLiveIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return offer(context, "Buka Kamera Live", "Ketuk untuk membuka dan menyalakan kamera live.", action)
    }

    fun cancelOffer(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java).cancel(ID_OFFER) }
    }
}
