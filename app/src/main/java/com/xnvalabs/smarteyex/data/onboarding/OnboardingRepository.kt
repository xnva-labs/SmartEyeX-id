package com.xnvalabs.smarteyex.data.onboarding

import android.content.Context
import android.content.SharedPreferences

/** Menandai apakah onboarding awal (kunci biometrik, izin mikrofon, kalibrasi suara) sudah dilalui atau dilewati. */
object OnboardingRepository {
    private const val PREFS = "smarteyex_onboarding"
    private const val KEY_DONE = "done"
    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        if (!::prefs.isInitialized) prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    fun isDone(): Boolean = prefs.getBoolean(KEY_DONE, false)

    fun markDone() {
        prefs.edit().putBoolean(KEY_DONE, true).apply()
    }
}
