package com.xnvalabs.smarteyex.data.live

/**
 * Mengelompokkan galat jaringan Kamera Live menjadi [LiveFailure] (murni, supaya aturannya bisa diuji tanpa Android).
 * Masukan berasal dari ApiClient.ApiException: status HTTP (0 = tidak sampai ke server) dan kode galat dari server.
 *
 * - TRANSIENT: akan membaik sendiri (jaringan, server sibuk, 5xx, pembatas per menit): coba lagi dengan jeda makin panjang.
 * - QUOTA: kuota harian atau bulanan habis: berhenti, mencoba lagi tidak ada gunanya sampai besok.
 * - FATAL: tidak membaik dengan mencoba lagi (belum masuk, consent mati, kebijakan, server belum dikonfigurasi, permintaan ditolak).
 */
object LiveFailures {
    private val FATAL_CODES = setOf(
        "no_server", "not_logged_in", "session_expired", "invalid_token", "token_expired",
        "cloud_processing_disabled", "disabled_by_policy", "wrong_realm",
        "xnai_not_configured", "stt_not_configured", "validation_error",
    )
    private val TRANSIENT_CODES = setOf("network", "bad_response", "rate_limited", "xnai_unreachable", "xnai_timeout")

    /** [message] adalah teks siap tampil (ApiClient.describe), dipakai apa adanya. */
    fun classify(status: Int, code: String, message: String): LiveFailure {
        val kind = when {
            code == "quota_exceeded" -> LiveFailure.Kind.QUOTA
            code in FATAL_CODES -> LiveFailure.Kind.FATAL
            code in TRANSIENT_CODES -> LiveFailure.Kind.TRANSIENT
            status == 0 -> LiveFailure.Kind.TRANSIENT       // tidak sampai ke server
            status == 408 || status == 425 || status == 429 -> LiveFailure.Kind.TRANSIENT
            status >= 500 -> LiveFailure.Kind.TRANSIENT
            else -> LiveFailure.Kind.FATAL                  // 400/401/403/404/405/413/422 dan sejenisnya
        }
        return LiveFailure(kind, message)
    }
}
