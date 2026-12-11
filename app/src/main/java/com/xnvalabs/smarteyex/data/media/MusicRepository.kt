package com.xnvalabs.smarteyex.data.media

import android.app.PendingIntent
import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.KeyEvent
import com.xnvalabs.smarteyex.data.voice.AppLinks
import com.xnvalabs.smarteyex.data.voice.MusicControl
import com.xnvalabs.smarteyex.data.voice.MusicControlResult
import com.xnvalabs.smarteyex.data.voice.MusicPlanner
import com.xnvalabs.smarteyex.data.voice.MusicRoute
import com.xnvalabs.smarteyex.data.voice.MusicStart
import com.xnvalabs.smarteyex.service.AssistantNotifier
import com.xnvalabs.smarteyex.service.SmartEyeXNotificationListener

/**
 * Perintah musik dari suara. Tidak ada pengambilan audio dari situs mana pun dan tidak ada pemutar di dalam aplikasi; yang memutar adalah
 * aplikasi musik milik pengguna (Spotify, YouTube Music, dan sebagainya), atau pengguna diarahkan ke hasil pencarian di situs resminya.
 *
 * Urutan jalur ([MusicPlanner.route]):
 * 1. Sesi media yang aktif dan mendukung "putar dari pencarian": dikirim lewat MediaController, tanpa membuka layar (bisa dari latar).
 *    Butuh akses notifikasi yang sudah diberikan untuk daftar sesi aktif (sama dengan layar Media).
 * 2. Intent MEDIA_PLAY_FROM_SEARCH ke aplikasi musik yang mendukungnya: langsung bila SmartEyeX sedang tampil, selain itu lewat notifikasi.
 * 3. Pencarian di web (hasil YouTube): langsung bila tampil, selain itu lewat notifikasi.
 *
 * Belum terbukti di perangkat: aplikasi musik mana yang menerima "putar dari pencarian" bervariasi. Lihat docs/ASSISTANT_FEATURES.md.
 */
object MusicRepository {
    private const val UNSTRUCTURED_FOCUS = "vnd.android.cursor.item/*"

    private fun sessions(context: Context): List<MediaController> {
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return emptyList()
        val component = ComponentName(context, SmartEyeXNotificationListener::class.java)
        // SecurityException bila akses notifikasi belum diberikan: anggap tidak ada sesi, jalur berikutnya yang dipakai
        return runCatching { manager.getActiveSessions(component) }.getOrDefault(emptyList())
    }

    private fun canSearch(c: MediaController): Boolean =
        ((c.playbackState?.actions ?: 0L) and PlaybackState.ACTION_PLAY_FROM_SEARCH) != 0L

    private fun appLabel(context: Context, packageName: String): String? = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    }.getOrNull()

    private fun searchIntent(query: String): Intent =
        Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, UNSTRUCTURED_FOCUS)
            .putExtra(SearchManager.QUERY, query)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Nama paket aplikasi yang menangani pencarian musik, atau null. Butuh elemen <queries> di manifest (visibilitas paket Android 11+). */
    private fun searchHandler(context: Context, intent: Intent): String? {
        val info = if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return info?.activityInfo?.packageName
    }

    private fun tapIntent(context: Context, intent: Intent): PendingIntent = PendingIntent.getActivity(
        context, AssistantNotifier.REQUEST_MUSIC, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun play(context: Context, query: String): MusicStart {
        val ctx = context.applicationContext
        return try {
            val session = sessions(ctx).firstOrNull { canSearch(it) }
            val intent = searchIntent(query)
            val handler = if (session == null) searchHandler(ctx, intent) else null
            when (val route = MusicPlanner.route(session != null, handler != null, AppLinks.foreground)) {
                MusicRoute.SESSION -> {
                    val extras = Bundle().also { it.putString(MediaStore.EXTRA_MEDIA_FOCUS, UNSTRUCTURED_FOCUS) }
                    session!!.transportControls.playFromSearch(query, extras)
                    MusicStart(route, appLabel(ctx, session.packageName))
                }
                MusicRoute.INTENT_NOW -> {
                    ctx.startActivity(intent.setPackage(handler))
                    MusicStart(route, appLabel(ctx, handler!!))
                }
                MusicRoute.INTENT_TAP -> {
                    val shown = AssistantNotifier.offer(
                        ctx, "Putar $query", "Ketuk untuk membuka aplikasi musik dan mencari lagunya.",
                        tapIntent(ctx, intent.setPackage(handler)),
                    )
                    MusicStart(if (shown) route else MusicRoute.NONE, appLabel(ctx, handler!!))
                }
                MusicRoute.WEB_NOW -> {
                    ctx.startActivity(webIntent(query))
                    MusicStart(route)
                }
                MusicRoute.WEB_TAP -> {
                    val shown = AssistantNotifier.offer(
                        ctx, "Cari $query", "Ketuk untuk melihat hasil pencarian lagunya.", tapIntent(ctx, webIntent(query)),
                    )
                    MusicStart(if (shown) route else MusicRoute.NONE)
                }
                MusicRoute.NONE -> MusicStart(MusicRoute.NONE)
            }
        } catch (e: Exception) {
            // ActivityNotFoundException, SecurityException, atau aplikasi lain menolak
            MusicStart(MusicRoute.NONE)
        }
    }

    private fun webIntent(query: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(MusicPlanner.searchUrl(query))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Jeda memilih sesi yang sedang memutar; perintah lain memakai sesi teratas. Tanpa sesi, hanya "lanjutkan" yang mencoba tombol media. */
    fun control(context: Context, control: MusicControl): MusicControlResult {
        val ctx = context.applicationContext
        val all = sessions(ctx)
        val session = if (control == MusicControl.PAUSE) {
            all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: all.firstOrNull()
        } else {
            all.firstOrNull()
        }
        if (session != null) {
            val t = session.transportControls
            when (control) {
                MusicControl.RESUME -> t.play()
                MusicControl.PAUSE -> t.pause()
                MusicControl.NEXT -> t.skipToNext()
                MusicControl.PREVIOUS -> t.skipToPrevious()
            }
            return MusicControlResult.SENT
        }
        if (control != MusicControl.RESUME) return MusicControlResult.NONE
        // Seperti tombol play di headset: sistem meneruskannya ke pemutar terakhir, yang boleh bangun dari latar belakang.
        val audio = ctx.getSystemService(AudioManager::class.java) ?: return MusicControlResult.NONE
        return runCatching {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
            MusicControlResult.MEDIA_KEY
        }.getOrDefault(MusicControlResult.NONE)
    }
}
