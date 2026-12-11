package com.xnvalabs.smarteyex.data.voice

import androidx.compose.runtime.mutableStateOf

/**
 * Status tampil aplikasi dan permintaan navigasi dari luar layar (perintah suara, ketukan notifikasi).
 *
 * [foreground] menentukan apa yang boleh dilakukan perintah suara: Android 10+ melarang aplikasi yang tidak sedang tampil membuka layar
 * sendiri (foreground service tidak mengubah itu), jadi dari latar belakang hasilnya berupa notifikasi yang harus diketuk.
 */
object AppLinks {
    const val EXTRA_OPEN_LIVE = "smarteyex_open_live"

    /** True dari onResume sampai onPause MainActivity. */
    @Volatile
    var foreground = false

    /**
     * Waktu (epoch ms) permintaan membuka Kamera Live, 0 = tidak ada. Dikonsumsi layar utama hanya setelah pengguna lolos kunci dan
     * onboarding, dan hanya bila masih segar ([LiveOpenRequest.isFresh]).
     */
    val openLiveAt = mutableStateOf(0L)

    fun requestOpenLive() {
        openLiveAt.value = System.currentTimeMillis()
    }
}
