package com.sdvsync.ui

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SteamTransportPref(val id: String, val labelZh: String) {
    AUTO_WS_FIRST("auto_ws", "自动（优先 WebSocket）"),
    WS_ONLY("ws_only", "仅 WebSocket（推荐移动网络）"),
    TCP_FIRST("tcp_first", "优先 TCP 线路")
}

/**
 * Manages Standard (beginner-friendly) vs Expert (pro) UI mode,
 * Steam-free local mode, Steam transport line preference, and
 * optional external storage override when running inside the unified SMAPI APK.
 */
object AppModePreferences {
    private const val PREF_NAME = "junimo_app_mode"
    private const val KEY_EXPERT_MODE = "expert_mode"
    private const val KEY_USE_EXTERNAL_STORAGE = "use_external_storage_in_embedded"
    private const val KEY_LOCAL_ONLY_MODE = "local_only_mode"
    private const val KEY_STEAM_TRANSPORT = "steam_transport_pref"
    private const val KEY_LAST_GOOD_CM = "last_good_cm_endpoint"

    private val _expertMode = MutableStateFlow(false)
    val expertMode: StateFlow<Boolean> = _expertMode.asStateFlow()

    private val _useExternalStorageInEmbedded = MutableStateFlow(false)
    val useExternalStorageInEmbedded: StateFlow<Boolean> = _useExternalStorageInEmbedded.asStateFlow()

    private val _localOnlyMode = MutableStateFlow(false)
    val localOnlyMode: StateFlow<Boolean> = _localOnlyMode.asStateFlow()

    private val _steamTransportPref = MutableStateFlow(SteamTransportPref.AUTO_WS_FIRST)
    val steamTransportPref: StateFlow<SteamTransportPref> = _steamTransportPref.asStateFlow()

    @Volatile
    var lastGoodCmEndpoint: String? = null
        private set

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        _expertMode.value = prefs.getBoolean(KEY_EXPERT_MODE, false)
        _useExternalStorageInEmbedded.value = prefs.getBoolean(KEY_USE_EXTERNAL_STORAGE, false)
        _localOnlyMode.value = prefs.getBoolean(KEY_LOCAL_ONLY_MODE, false)
        val savedTransport = prefs.getString(KEY_STEAM_TRANSPORT, SteamTransportPref.AUTO_WS_FIRST.id)
        _steamTransportPref.value = SteamTransportPref.entries.firstOrNull { it.id == savedTransport }
            ?: SteamTransportPref.AUTO_WS_FIRST
        lastGoodCmEndpoint = prefs.getString(KEY_LAST_GOOD_CM, null)
    }

    fun setLocalOnlyMode(context: Context, enabled: Boolean) {
        _localOnlyMode.value = enabled
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_LOCAL_ONLY_MODE, enabled)
        }
    }

    fun setSteamTransportPref(context: Context, pref: SteamTransportPref) {
        _steamTransportPref.value = pref
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_STEAM_TRANSPORT, pref.id)
        }
    }

    fun recordLastGoodCmEndpoint(context: Context, endpoint: String?) {
        val clean = endpoint?.takeIf { it.isNotBlank() } ?: return
        lastGoodCmEndpoint = clean
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_LAST_GOOD_CM, clean)
        }
    }

    fun setExpertMode(context: Context, enabled: Boolean) {
        _expertMode.value = enabled
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_EXPERT_MODE, enabled)
            // When turning off Expert Mode, return to zero-permission embedded storage cleanly
            if (!enabled) {
                putBoolean(KEY_USE_EXTERNAL_STORAGE, false)
                _useExternalStorageInEmbedded.value = false
            }
        }
    }

    fun setUseExternalStorageInEmbedded(context: Context, enabled: Boolean) {
        _useExternalStorageInEmbedded.value = enabled
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_USE_EXTERNAL_STORAGE, enabled)
        }
    }
}
