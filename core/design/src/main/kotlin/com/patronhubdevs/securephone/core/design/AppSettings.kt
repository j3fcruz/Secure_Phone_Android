package com.patronhubdevs.securephone.core.design

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED }

data class UiPrefs(val themeMode: ThemeMode, val dynamicColor: Boolean, val dialpadTones: Boolean)

/** Non-sensitive UI preferences (theme, tones, preferred SIM). Never holds user data. */
class AppSettings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
    private val _ui = MutableStateFlow(read())
    val ui: StateFlow<UiPrefs> = _ui.asStateFlow()

    private fun read() = UiPrefs(
        runCatching { ThemeMode.valueOf(prefs.getString("theme", ThemeMode.AMOLED.name)!!) }.getOrDefault(ThemeMode.AMOLED),
        prefs.getBoolean("dynamic", true),
        prefs.getBoolean("tones", false),
    )

    fun setThemeMode(m: ThemeMode) { prefs.edit().putString("theme", m.name).apply(); _ui.value = read() }
    fun setDynamicColor(v: Boolean) { prefs.edit().putBoolean("dynamic", v).apply(); _ui.value = read() }
    fun setDialpadTones(v: Boolean) { prefs.edit().putBoolean("tones", v).apply(); _ui.value = read() }

    /** "" = always ask; otherwise the flattened PhoneAccountHandle component+id chosen by the user. */
    var preferredSim: String
        get() = prefs.getString("sim", "") ?: ""
        set(v) { prefs.edit().putString("sim", v).apply() }
}
