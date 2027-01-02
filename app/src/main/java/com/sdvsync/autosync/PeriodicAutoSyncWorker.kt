package com.sdvsync.autosync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sdvsync.MainActivity
import com.sdvsync.R
import com.sdvsync.logging.AppLogger
import com.sdvsync.runtime.JunimoHostBridge
import com.sdvsync.saves.SaveFileManager
import com.sdvsync.steam.SteamAuthenticator
import com.sdvsync.steam.SteamClientManager
import com.sdvsync.sync.SyncEngine
import com.sdvsync.sync.SyncErrorCategory
import com.sdvsync.sync.SyncHistoryStore
import com.sdvsync.sync.SyncResult
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * WorkManager worker for non-root periodic incremental save upload.
 * Never overwrites on conflict; instead notifies the user to resolve manually.
 */
class PeriodicAutoSyncWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params),
    KoinComponent {

    companion object {
        private const val TAG = "PeriodicAutoSyncWorker"
        private const val CHANNEL_ID = "auto_sync"
        private const val CONFLICT_NOTIFICATION_ID = 42
        private const val LOGIN_WAIT_TIMEOUT_MS = 25_000L
    }

    private val configStore: AutoSyncConfigStore by inject()
    private val clientManager: SteamClientManager by inject()
    private val authenticator: SteamAuthenticator by inject()
    private val saveFileManager: SaveFileManager by inject()
    private val syncEngine: SyncEngine by inject()
    private val syncHistory: SyncHistoryStore by inject()

    override suspend fun doWork(): Result {
        val config = configStore.load()
        if (config.triggerMode != AutoSyncTriggerMode.PERIODIC_BACKGROUND) {
            return Result.success()
        }

        if (!authenticator.hasSavedSession && !clientManager.isLoggedIn) {
            AppLogger.d(TAG, "Skipping periodic auto-sync: no saved Steam session")
            return Result.success()
        }

        if (!clientManager.isLoggedIn) {
            authenticator.loginWithSavedSession()
            if (!clientManager.awaitLoggedIn(LOGIN_WAIT_TIMEOUT_MS)) {
                AppLogger.w(TAG, "Periodic auto-sync could not connect to Steam; will retry")
                return Result.retry()
            }
        }

        if (JunimoHostBridge.isGameSessionActive) {
            AppLogger.i(TAG, "Skipping periodic auto-sync: game session is active")
            return Result.success()
        }

        val localSaves = try {
            config.filterWhitelistedSaves(saveFileManager.listLocalSaves())
        } catch (e: Exception) {
            AppLogger.e(TAG, "Periodic auto-sync failed to list local saves", e)
            return Result.success()
        }

        if (localSaves.isEmpty()) return Result.success()

        // Sync every whitelisted save (sorted newest first) rather than only the single latest save
        val orderedSaves = localSaves.sortedByDescending { defaultSaveLastModified(it) }
        var shouldRetry = false
        for (save in orderedSaves) {
            when (val result = syncEngine.pushSave(save.folderName, force = false)) {
                is SyncResult.Success -> {
                    syncHistory.addEntry(save.folderName, "push", true, result.message)
                    AppLogger.i(TAG, "Periodic auto-sync finished for ${save.folderName}: ${result.message}")
                }

                is SyncResult.NeedsConflictResolution -> {
                    val msg = applicationContext.getString(R.string.notification_auto_sync_conflict)
                    syncHistory.addEntry(save.folderName, "push", false, msg)
                    notifyUser(
                        applicationContext.getString(
                            R.string.notification_auto_sync_conflict_save,
                            save.folderName
                        )
                    )
                }

                is SyncResult.Error -> {
                    if (result.category == SyncErrorCategory.CLOUD_NEWER) {
                        notifyUser(
                            applicationContext.getString(
                                R.string.notification_auto_sync_cloud_newer_save,
                                save.folderName
                            )
                        )
                    }
                    syncHistory.addEntry(save.folderName, "push", false, result.message)
                    if (result.category == SyncErrorCategory.NETWORK_ERROR) {
                        shouldRetry = true
                    }
                }
            }
        }
        return if (shouldRetry) Result.retry() else Result.success()
    }

    private fun notifyUser(bodyText: String) {
        try {
            val manager = applicationContext.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    applicationContext.getString(R.string.notification_channel_sync),
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                manager.createNotificationChannel(channel)
            }
            val pendingIntent = PendingIntent.getActivity(
                applicationContext,
                CONFLICT_NOTIFICATION_ID,
                Intent(applicationContext, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                .setContentTitle(applicationContext.getString(R.string.notification_auto_sync_title))
                .setContentText(bodyText)
                .setSmallIcon(android.R.drawable.ic_popup_sync)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()
            manager.notify(CONFLICT_NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed to post auto-sync notification", e)
        }
    }
}
