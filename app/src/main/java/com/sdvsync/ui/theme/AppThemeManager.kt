package com.sdvsync.ui.theme

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode(val storageValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromStorage(raw: String?): AppThemeMode =
            entries.firstOrNull { it.storageValue.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

/**
 * Manages persisted light/dark/system theme preference with reactive [StateFlow]
 * so switching themes in Settings updates the entire UI immediately without Activity restart.
 */
object AppThemeManager {
    private const val PREFS_NAME = "app_theme_prefs"
    private const val KEY_THEME_MODE = "theme_mode"

    private val _themeMode = MutableStateFlow(AppThemeMode.SYSTEM)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _themeMode.value = AppThemeMode.fromStorage(prefs.getString(KEY_THEME_MODE, null))
    }

    fun getThemeMode(context: Context): AppThemeMode {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val mode = AppThemeMode.fromStorage(prefs.getString(KEY_THEME_MODE, null))
        if (_themeMode.value != mode) {
            _themeMode.value = mode
        }
        return mode
    }

    fun setThemeMode(context: Context, mode: AppThemeMode) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.storageValue)
            .apply()
        _themeMode.value = mode
    }
}
