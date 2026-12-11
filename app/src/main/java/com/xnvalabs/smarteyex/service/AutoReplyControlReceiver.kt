package com.xnvalabs.smarteyex.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.xnvalabs.smarteyex.data.autoreply.AutoReplyRepository

/** Tombol "Matikan" pada notifikasi mode aktif, dan alarm berhenti otomatis. Hanya bisa mematikan; tidak ada aksi yang menyalakan dari sini. */
class AutoReplyControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AutoReplyRepository.init(context)
        when (intent.action) {
            ACTION_DISABLE -> AutoReplyRepository.disable(context)
            // alarm tidak tepat boleh tiba sedikit lebih awal; toleransi lima detik
            ACTION_EXPIRE -> {
                val s = AutoReplyRepository.current()
                if (s.enabled && s.expiresAtMs in 1..(System.currentTimeMillis() + 5_000)) AutoReplyRepository.disable(context)
            }
        }
    }

    companion object {
        const val ACTION_DISABLE = "com.xnvalabs.smarteyex.AUTOREPLY_DISABLE"
        const val ACTION_EXPIRE = "com.xnvalabs.smarteyex.AUTOREPLY_EXPIRE"
    }
}
