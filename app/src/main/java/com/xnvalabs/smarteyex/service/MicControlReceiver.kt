package com.xnvalabs.smarteyex.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.xnvalabs.smarteyex.data.voice.MicRepository

/** Tombol "Matikan" di notifikasi mikrofon. Hanya bisa mematikan; tidak ada aksi yang menyalakan mic dari sini. */
class MicControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == MicService.ACTION_STOP) {
            MicRepository.init(context)
            MicRepository.turnOff(context)
        }
    }
}
