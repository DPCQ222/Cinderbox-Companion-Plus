package com.sdvsync.autosync

import android.content.Context
import com.sdvsync.saves.LocalSave

/**
 * Trigger mechanism for automatic save sync.
 */
enum class AutoSyncTriggerMode {
    MANUAL,
    PERIODIC_BACKGROUND,
    ON_GAME_CLOSE_ROOT,
    ON_GAME_CLOSE_SHIZUKU
}

/**
 * Sync direction policy for auto-sync runs.
 * PUSH_ONLY_NOTIFY_CLOUD_NEWER: auto-pushes local changes, notifies user when cloud is newer
 * without silently overwriting local saves.
 */
enum class AutoSyncDirectionPolicy {
    PUSH_ONLY
}

data class AutoSyncConfig(
    val triggerMode: AutoSyncTriggerMode = AutoSyncTriggerMode.MANUAL,
    val intervalMinutes: Long = DEFAULT_INTERVAL_MINUTES,
    val wifiOnly: Boolean = true,
    val directionPolicy: AutoSyncDirectionPolicy = AutoSyncDirectionPolicy.PUSH_ONLY,
    val whitelistedSaves: Set<String> = emptySet(),
    val launchCinderboxAfterSync: Boolean = false
) {
    companion object {
        const val MIN_INTERVAL_MINUTES = 15L
        const val DEFAULT_INTERVAL_MINUTES = 30L
        val SUPPORTED_INTERVALS_MINUTES = listOf(15L, 30L, 60L)
    }

    val isEnabled: Boolean
        get() = triggerMode != AutoSyncTriggerMode.MANUAL

    fun normalizedIntervalMinutes(): Long = intervalMinutes.coerceAtLeast(MIN_INTERVAL_MINUTES)

    /**
     * Returns saves eligible for auto-sync. An empty whitelist means all saves are eligible.
     */
    fun filterWhitelistedSaves(saves: List<LocalSave>): List<LocalSave> {
        if (whitelistedSaves.isEmpty()) return saves
        return saves.filter { it.folderName in whitelistedSaves }
    }
}

internal fun parseAutoSyncTriggerMode(raw: String?): AutoSyncTriggerMode = raw?.let {
    runCatching { AutoSyncTriggerMode.valueOf(it) }.getOrNull()
} ?: AutoSyncTriggerMode.MANUAL

internal fun parseAutoSyncDirectionPolicy(raw: String?): AutoSyncDirectionPolicy = raw?.let {
    runCatching { AutoSyncDirectionPolicy.valueOf(it) }.getOrNull()
} ?: AutoSyncDirectionPolicy.PUSH_ONLY

class AutoSyncConfigStore(context: Context) {
    companion object {
        private const val PREFS_NAME = "auto_sync_config"
        private const val KEY_TRIGGER_MODE = "trigger_mode"
        private const val KEY_INTERVAL_MINUTES = "interval_minutes"
        private const val KEY_WIFI_ONLY = "wifi_only"
        private const val KEY_DIRECTION_POLICY = "direction_policy"
        private const val KEY_WHITELISTED_SAVES = "whitelisted_saves"
        private const val KEY_LAUNCH_AFTER_SYNC = "launch_cinderbox_after_sync"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AutoSyncConfig = AutoSyncConfig(
        triggerMode = parseAutoSyncTriggerMode(prefs.getString(KEY_TRIGGER_MODE, null)),
        intervalMinutes = prefs.getLong(KEY_INTERVAL_MINUTES, AutoSyncConfig.DEFAULT_INTERVAL_MINUTES)
            .coerceAtLeast(AutoSyncConfig.MIN_INTERVAL_MINUTES),
        wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, true),
        directionPolicy = parseAutoSyncDirectionPolicy(prefs.getString(KEY_DIRECTION_POLICY, null)),
        whitelistedSaves = prefs.getStringSet(KEY_WHITELISTED_SAVES, emptySet()).orEmpty().toSet(),
        launchCinderboxAfterSync = prefs.getBoolean(KEY_LAUNCH_AFTER_SYNC, false)
    )

    fun save(config: AutoSyncConfig) {
        prefs.edit()
            .putString(KEY_TRIGGER_MODE, config.triggerMode.name)
            .putLong(KEY_INTERVAL_MINUTES, config.normalizedIntervalMinutes())
            .putBoolean(KEY_WIFI_ONLY, config.wifiOnly)
            .putString(KEY_DIRECTION_POLICY, config.directionPolicy.name)
            .putStringSet(KEY_WHITELISTED_SAVES, config.whitelistedSaves.toSet())
            .putBoolean(KEY_LAUNCH_AFTER_SYNC, config.launchCinderboxAfterSync)
            .apply()
    }
}
