package com.xnvalabs.smarteyex.data.auth

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal

/**
 * Sidik jari atau biometrik kuat dengan cadangan kunci layar perangkat (rencana v2, Fase 2).
 * Memakai API bawaan Android (BiometricPrompt, minSdk 31), jadi tidak butuh pustaka tambahan.
 * Pengenalan dilakukan sepenuhnya oleh sistem Android; aplikasi hanya menerima "berhasil" atau "gagal"
 * dan tidak pernah melihat atau menyimpan data biometrik.
 */
object BiometricAuth {
    private const val AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun isAvailable(context: Context): Boolean {
        val manager = context.getSystemService(BiometricManager::class.java) ?: return false
        return manager.canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }

    /** Menampilkan dialog sistem. [onError] dipanggil saat dibatalkan atau gagal; [onSuccess] hanya bila sistem memastikan pengguna. */
    fun prompt(
        context: Context,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val prompt = try {
            BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build()
        } catch (e: Exception) {
            onError("Autentikasi perangkat tidak tersedia: ${e.message ?: e.javaClass.simpleName}")
            return
        }
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                onError(errString?.toString() ?: "Autentikasi dibatalkan.")
            }
        }
        try {
            prompt.authenticate(CancellationSignal(), context.mainExecutor, callback)
        } catch (e: Exception) {
            onError("Autentikasi gagal dimulai: ${e.message ?: e.javaClass.simpleName}")
        }
    }
}
