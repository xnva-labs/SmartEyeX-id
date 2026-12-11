package com.xnvalabs.smarteyex.data.notifications

import android.content.Context

/** Non-sensitive local preferences controlling how SmartEyeX reacts to real notifications. */
object NotificationPreferencesRepository {
    private const val PREFS = "smarteyex_notification_preferences"
    private const val KEY_MODE = "mode"
    private const val KEY_PRIORITY = "priority_order"
    val availableApps = listOf("WhatsApp", "Telegram", "Instagram", "Gmail", "YouTube", "System")
    private val defaultPriority = listOf("WhatsApp", "Telegram", "Gmail")

    @Volatile private var initialized = false
    private lateinit var preferences: android.content.SharedPreferences

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        preferences = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        initialized = true
    }

    private fun requireInit() = check(initialized) { "NotificationPreferencesRepository.init(context) must be called first." }

    fun modeIndex(): Int {
        requireInit()
        return preferences.getInt(KEY_MODE, 0).coerceIn(0, 3)
    }

    fun setModeIndex(index: Int) {
        requireInit()
        require(index in 0..3)
        check(preferences.edit().putInt(KEY_MODE, index).commit()) { "Mode notifikasi gagal disimpan." }
    }

    fun priorityOrder(): List<String> {
        requireInit()
        val stored = preferences.getString(KEY_PRIORITY, null)
            ?.split('|')
            ?.filter { it in availableApps }
            .orEmpty()
        return (stored + defaultPriority + availableApps).distinct().take(3)
    }

    fun setPriorityOrder(order: List<String>) {
        requireInit()
        require(order.size == 3 && order.distinct().size == 3 && order.all { it in availableApps })
        check(preferences.edit().putString(KEY_PRIORITY, order.joinToString("|")).commit()) {
            "Urutan prioritas notifikasi gagal disimpan."
        }
    }
}
