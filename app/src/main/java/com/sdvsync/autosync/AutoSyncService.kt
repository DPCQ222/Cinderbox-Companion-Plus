package com.sdvsync.autosync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.sdvsync.MainActivity
import com.sdvsync.R
import com.sdvsync.logging.AppLogger
import com.sdvsync.runtime.JunimoHostBridge
import com.sdvsync.saves.LocalSave
import com.sdvsync.sync.SyncEngine
import com.sdvsync.sync.SyncHistoryStore
import com.sdvsync.sync.SyncResult
import java.io.File
import kotlinx.coroutines.*
import org.koin.android.ext.android.inject

internal fun defaultSaveLastModified(save: LocalSave): Long = maxOf(
    File(save.directory, "SaveGameInfo").lastModified(),
    File(save.directory, save.folderName).lastModified(),
    save.directory.lastModified()
)

internal fun selectMostRecentSave(
    saves: List<LocalSave>,
    lastModifiedProvider: (LocalSave) -> Long = ::defaultSaveLastModified
): LocalSave? {
    if (saves.isEmpty()) return null
    val withTimestamps = saves.map { it to lastModifiedProvider(it) }
    val hasValidTimestamp = withTimestamps.any { it.second > 0L }
    return if (hasValidTimestamp) {
        withTimestamps.maxWithOrNull(
            compareBy<Pair<LocalSave, Long>> { it.second }
                .thenBy { it.first.metadata.daysPlayed }
        )?.first
    } else {
        saves.maxByOrNull { it.metadata.daysPlayed }
    }
}

/**
 * Foreground service for automatic save sync.
 * Root-only: monitors Stardew Valley process and syncs on game close.
 */
class AutoSyncService : Service() {

    companion object {
        private const val TAG = "AutoSyncService"
        private const val CHANNEL_ID = "auto_sync"
        private const val NOTIFICATION_ID = 1
        private const val EXTRA_USE_SHIZUKU = "use_shizuku"

        fun start(context: Context, useShizuku: Boolean = false) {
            val intent = Intent(context, AutoSyncService::class.java).apply {
                putExtra(EXTRA_USE_SHIZUKU, useShizuku)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AutoSyncService::class.java))
        }
    }

    private val syncEngine: SyncEngine by inject()
    private val saveFileManager: com.sdvsync.saves.SaveFileManager by inject()
    private val syncHistory: SyncHistoryStore by inject()
    private val configStore: AutoSyncConfigStore by inject()
    private val processMonitor = GameProcessMonitor()
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(
            NOTIFICATION_ID,
            buildNotification(getString(R.string.notification_auto_sync_monitoring))
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val useShizuku = intent?.getBooleanExtra(EXTRA_USE_SHIZUKU, false)
            ?: (configStore.load().triggerMode == AutoSyncTriggerMode.ON_GAME_CLOSE_SHIZUKU)
        val backend = if (useShizuku) ProcessMonitorBackend.SHIZUKU else ProcessMonitorBackend.ROOT
        processMonitor.stop()
        processMonitor.start(
            backend = backend,
            onGameStarted = {
                updateNotification(getString(R.string.notification_auto_sync_running))
                AppLogger.d(TAG, "Game started ($backend)")
            },
            onGameStopped = {
                updateNotification(getString(R.string.notification_auto_sync_game_closed))
                AppLogger.d(TAG, "Game stopped ($backend), triggering auto-push")
                serviceScope.launch { autoSync() }
            }
        )
        return START_STICKY
    }

    override fun onDestroy() {
        processMonitor.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

    private suspend fun autoSync() {
        try {
            if (JunimoHostBridge.isGameSessionActive) {
                AppLogger.i(TAG, "Auto-sync deferred: game session still active")
                return
            }

            // Sync all whitelisted saves sorted by most recently modified
            val config = configStore.load()
            val localSaves = config.filterWhitelistedSaves(saveFileManager.listLocalSaves())

            if (localSaves.isEmpty()) {
                updateNotification(getString(R.string.notification_auto_sync_no_saves))
                return
            }

            val orderedSaves = localSaves.sortedByDescending { defaultSaveLastModified(it) }
            var lastMessage = ""
            for (save in orderedSaves) {
                updateNotification(getString(R.string.notification_auto_sync_pushing, save.folderName))

                val result = syncEngine.pushSave(save.folderName) { message ->
                    updateNotification(message)
                }

                val message = when (result) {
                    is SyncResult.Success -> result.message
                    is SyncResult.Error -> if (result.category == com.sdvsync.sync.SyncErrorCategory.CLOUD_NEWER) {
                        getString(R.string.notification_auto_sync_cloud_newer_save, save.folderName)
                    } else {
                        getString(R.string.notification_auto_sync_error, result.message)
                    }
                    is SyncResult.NeedsConflictResolution -> getString(R.string.notification_auto_sync_conflict)
                }

                syncHistory.addEntry(
                    saveName = save.folderName,
                    direction = "push",
                    success = result is SyncResult.Success,
                    message = message
                )
                lastMessage = message
            }

            updateNotification(getString(R.string.notification_auto_sync_last_result, lastMessage))
        } catch (e: Exception) {
            AppLogger.e(TAG, "Auto-sync failed", e)
            updateNotification(
                getString(R.string.notification_auto_sync_failed, e.message ?: "Unknown error")
            )
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_sync),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_auto_sync_channel_desc)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_auto_sync_title))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val notification = buildNotification(text)
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification)
    }
}
