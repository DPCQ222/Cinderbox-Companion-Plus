package com.sdvsync.autosync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.sdvsync.logging.AppLogger
import java.util.concurrent.TimeUnit

/**
 * Coordinates all auto-sync triggers (WorkManager periodic, Root process monitor,
 * and future triggers like Shizuku or FileObserver) from a single [AutoSyncConfig].
 */
class AutoSyncScheduler(private val context: Context, private val configStore: AutoSyncConfigStore) {
    companion object {
        private const val TAG = "AutoSyncScheduler"
        const val PERIODIC_WORK_NAME = "sdvsync_periodic_auto_sync"
    }

    fun getConfig(): AutoSyncConfig = configStore.load()

    fun updateConfig(config: AutoSyncConfig) {
        configStore.save(config)
        applyConfig(config)
    }

    fun applyConfig(config: AutoSyncConfig = configStore.load()) {
        val workManager = WorkManager.getInstance(context)
        when (config.triggerMode) {
            AutoSyncTriggerMode.MANUAL -> {
                workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
                AutoSyncService.stop(context)
                AppLogger.i(TAG, "Auto-sync set to MANUAL (all background triggers stopped)")
            }

            AutoSyncTriggerMode.PERIODIC_BACKGROUND -> {
                AutoSyncService.stop(context)
                val networkType = if (config.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(networkType)
                    .build()
                val request = PeriodicWorkRequestBuilder<PeriodicAutoSyncWorker>(
                    config.normalizedIntervalMinutes(),
                    TimeUnit.MINUTES
                )
                    .setConstraints(constraints)
                    .build()
                workManager.enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
                AppLogger.i(
                    TAG,
                    "Scheduled periodic auto-sync every ${config.normalizedIntervalMinutes()}m " +
                        "(wifiOnly=${config.wifiOnly})"
                )
            }

            AutoSyncTriggerMode.ON_GAME_CLOSE_ROOT -> {
                workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
                AutoSyncService.start(context, useShizuku = false)
                AppLogger.i(TAG, "Started root game-close AutoSyncService")
            }

            AutoSyncTriggerMode.ON_GAME_CLOSE_SHIZUKU -> {
                workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
                AutoSyncService.start(context, useShizuku = true)
                AppLogger.i(TAG, "Started Shizuku game-close AutoSyncService")
            }
        }
    }
}
