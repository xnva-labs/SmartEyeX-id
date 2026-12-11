package com.xnvalabs.smarteyex.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.Manifest
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.xnvalabs.smarteyex.MainActivity
import com.xnvalabs.smarteyex.R
import com.xnvalabs.smarteyex.data.autoreply.AutoReplySettings
import com.xnvalabs.smarteyex.data.xnai.CrisisGuard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Notifikasi balas otomatis: penanda "mode aktif" yang terus terlihat (dengan tombol Matikan) dan peringatan untuk pemilik. */
object AutoReplyNotifier {
    private const val CHANNEL_ACTIVE = "smarteyex_autoreply"
    private const val CHANNEL_ALERT = "smarteyex_autoreply_alert"
    private const val ID_ACTIVE = 4120
    private const val ID_ALERT_BASE = 4200

    private fun open(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 5, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun canNotify(context: Context): Boolean {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) return false

        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun alertChannel(context: Context): NotificationManager? {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return null
        // Idempotent: tidak menimpa pilihan pengguna atas saluran yang sudah ada.
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ALERT, "Peringatan balas otomatis", NotificationManager.IMPORTANCE_HIGH))
        return nm
    }

    /**
     * Apakah peringatan untuk pemilik BISA tampil: notifikasi aplikasi tidak diblokir, dan saluran peringatan tidak dimatikan.
     * Teks bantuan ke kontak menjanjikan bahwa pemilik ponsel diberi tahu; bila janji itu tidak bisa ditepati, mode ini tidak boleh
     * menyala atau berjalan ([com.xnvalabs.smarteyex.data.autoreply.AutoReplyRepository.enable], [AutoReplyCoordinator]).
     */
    fun canAlert(context: Context): Boolean {
        if (!canNotify(context)) return false
        val nm = alertChannel(context) ?: return false
        return nm.getNotificationChannel(CHANNEL_ALERT)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun showActive(context: Context, settings: AutoReplySettings) {
        if (!canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ACTIVE, "Balas otomatis aktif", NotificationManager.IMPORTANCE_LOW))
        val off = PendingIntent.getBroadcast(
            context, 11,
            Intent(context, AutoReplyControlReceiver::class.java).setAction(AutoReplyControlReceiver.ACTION_DISABLE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val until = if (settings.expiresAtMs > 0) {
            "Sampai " + SimpleDateFormat("HH:mm", Locale("id", "ID")).format(Date(settings.expiresAtMs)) + "."
        } else {
            "Sampai kamu matikan."
        }
        val whenText = if (settings.onlyWhenScreenOff) " saat layar mati" else ""
        val text = "$until Asisten AI membalas kontak pilihanmu atas namamu$whenText, dengan penanda otomatis. Ketuk Matikan untuk berhenti."
        val notification = NotificationCompat.Builder(context, CHANNEL_ACTIVE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Balas otomatis aktif")
            .setContentText(until)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setContentIntent(open(context))
            .addAction(R.drawable.ic_notification, "Matikan", off)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ID_ACTIVE, notification)
        } catch (_: SecurityException) {
            // Izin notifikasi mungkin dicabut ketika proses sedang berjalan.
        }
    }

    fun cancelActive(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java).cancel(ID_ACTIVE) }
    }

    /**
     * Kontak mengirim pesan yang terdengar berat. Tanpa isi pesan. Di layar kunci hanya tampil versi umum tanpa nama kontak:
     * nama dan sifat pesannya tidak perlu terbaca orang yang kebetulan melihat layar. [openChat] membuka percakapan aslinya bila ada.
     * Nada penting: pemilik sebaiknya membaca dan menghubungi kontak itu secepatnya.
     */
    fun alertOwner(context: Context, contact: String, level: String, openChat: PendingIntent?) {
        if (!canNotify(context)) return
        val nm = alertChannel(context) ?: return
        if (nm.getNotificationChannel(CHANNEL_ALERT)?.importance == NotificationManager.IMPORTANCE_NONE) return
        val urgent = level == CrisisGuard.LEVEL_HIGH
        val title = "$contact mengirim pesan yang terdengar berat"
        val text = (if (urgent) "Segera baca dan hubungi dia. " else "Baca dan hubungi dia hari ini. ") +
            "Asisten hanya bisa mengirim teks bantuan yang tetap, dan ia AI yang tidak bisa mengecek keadaannya. Buka percakapannya untuk melihat apakah teks itu terkirim."
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Ada pesan yang perlu kamu baca segera")
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openChat ?: open(context))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(
                ID_ALERT_BASE + (contact.hashCode() and 0xFF),
                notification,
            )
        } catch (_: SecurityException) {
            // Izin notifikasi mungkin dicabut ketika proses sedang berjalan.
        }
    }
}
