package com.btassistant.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val hexDisplay: Boolean = false,
    val hexSend: Boolean = false,
    val appendCrlf: Boolean = false,
    val showTimestamp: Boolean = true,
    val autoScroll: Boolean = true,
    val filterBondedOnly: Boolean = false,
    val autoReconnect: Boolean = false,
    val bleScanDurationSec: Int = 15,
    val darkTheme: Boolean = false,
)

class SettingsStore private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("bt_assistant_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(prefs.load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    companion object {
        @Volatile
        private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore =
            instance ?: synchronized(this) {
                instance ?: SettingsStore(context).also { instance = it }
            }

        private fun SharedPreferences.load(): AppSettings = AppSettings(
            hexDisplay = getBoolean("hex_display", false),
            hexSend = getBoolean("hex_send", false),
            appendCrlf = getBoolean("append_crlf", false),
            showTimestamp = getBoolean("show_timestamp", true),
            autoScroll = getBoolean("auto_scroll", true),
            filterBondedOnly = getBoolean("filter_bonded_only", false),
            autoReconnect = getBoolean("auto_reconnect", false),
            bleScanDurationSec = getInt("ble_scan_duration", 15),
            darkTheme = getBoolean("dark_theme", false),
        )
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putBoolean("hex_display", next.hexDisplay)
            .putBoolean("hex_send", next.hexSend)
            .putBoolean("append_crlf", next.appendCrlf)
            .putBoolean("show_timestamp", next.showTimestamp)
            .putBoolean("auto_scroll", next.autoScroll)
            .putBoolean("filter_bonded_only", next.filterBondedOnly)
            .putBoolean("auto_reconnect", next.autoReconnect)
            .putInt("ble_scan_duration", next.bleScanDurationSec)
            .putBoolean("dark_theme", next.darkTheme)
            .apply()
        _settings.value = next
    }
}
