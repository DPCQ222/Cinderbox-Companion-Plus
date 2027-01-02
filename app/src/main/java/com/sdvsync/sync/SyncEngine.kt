package com.sdvsync.sync

import android.content.Context
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.sdvsync.R
import com.sdvsync.logging.AppLogger
import com.sdvsync.runtime.JunimoHostBridge
import com.sdvsync.saves.SaveBackupManager
import com.sdvsync.saves.SaveFileManager
import com.sdvsync.saves.SaveIntegrityUtil
import com.sdvsync.saves.SaveMetadata
import com.sdvsync.saves.SaveMetadataParser
import com.sdvsync.saves.SaveValidator
import com.sdvsync.saves.SnapshotOperationType
import com.sdvsync.saves.computeCombinedSaveHash
import com.sdvsync.steam.SteamCloudService
import com.sdvsync.widget.WidgetUpdateWorker
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class SyncErrorCategory {
    NO_CLOUD_FILES,
    INVALID_DOWNLOAD,
    WRITE_FAILED,
    NETWORK_ERROR,
    NO_LOCAL_FILES,
    SAVE_IN_PROGRESS,
    INVALID_LOCAL,
    BACKUP_FAILED,
    LOCAL_NEWER,
    CLOUD_NEWER,
    UNKNOWN
}

sealed class SyncResult {
    data class Success(val message: String, val warning: String? = null) : SyncResult()
    data class Error(val message: String, val category: SyncErrorCategory = SyncErrorCategory.UNKNOWN) : SyncResult()
    data class NeedsConflictResolution(val comparison: SyncComparison) : SyncResult()
}

class SyncEngine(
    private val context: Context,
    private val cloudService: SteamCloudService,
    private val saveFileManager: SaveFileManager,
    private val saveValidator: SaveValidator,
    private val backupManager: SaveBackupManager,
    private val metadataParser: SaveMetadataParser,
    private val conflictResolver: ConflictResolver
) {
    companion object {
        private const val TAG = "SyncEngine"
        private val saveLocks = ConcurrentHashMap<String, Mutex>()
    }

    private suspend fun <T> withSaveLock(saveFolderName: String, block: suspend () -> T): T {
        val mutex = saveLocks.computeIfAbsent(saveFolderName) { Mutex() }
        return mutex.withLock { block() }
    }

    private fun computeBytesHash(files: Map<String, ByteArray>): String {
        val perFile = files.mapValues { (_, bytes) -> SaveIntegrityUtil.sha256Hex(bytes) }
        return computeCombinedSaveHash(perFile)
    }

    /**
     * Strict post-write integrity verification:
     * ensures non-empty file set, exact filename set match, exact file sizes, and per-file + combined SHA-256.
     */
    internal fun verifyWrittenSaveIntegrity(
        expectedFiles: Map<String, ByteArray>,
        actualFiles: Map<String, ByteArray>
    ): String? = verifySaveFilesMatch(expectedFiles, actualFiles)

    /**
     * Save a dedicated conflict-resolution snapshot of the current local save.
     */
    suspend fun createConflictCopy(saveFolderName: String): Boolean = withSaveLock(saveFolderName) {
        val localFiles = saveFileManager.readLocalSave(saveFolderName)
        if (localFiles.isEmpty()) return@withSaveLock false
        backupManager.backupSaveData(saveFolderName, localFiles, SnapshotOperationType.CONFLICT_COPY)
        true
    }

    /**
     * Pull a save from Steam Cloud to a local device.
     */
    suspend fun pullSave(
        saveFolderName: String,
        force: Boolean = false,
        onProgress: ((String) -> Unit)? = null
    ): SyncResult = withSaveLock(saveFolderName) {
        if (JunimoHostBridge.isGameSessionActive) {
            return@withSaveLock SyncResult.Error(
                context.getString(R.string.sync_error_save_in_progress),
                SyncErrorCategory.SAVE_IN_PROGRESS
            )
        }
        try {
            onProgress?.invoke(context.getString(R.string.sync_progress_downloading))

            // Download save files from the cloud
            val cloudFiles = cloudService.downloadSave(saveFolderName) { downloaded, total ->
                onProgress?.invoke(context.getString(R.string.sync_progress_downloading_file, downloaded, total))
            }

            if (cloudFiles.isEmpty()) {
                return@withSaveLock SyncResult.Error(
                    context.getString(R.string.sync_error_no_cloud_files, saveFolderName),
                    SyncErrorCategory.NO_CLOUD_FILES
                )
            }

            AppLogger.d(TAG, "pullSave: downloaded ${cloudFiles.size} files: ${cloudFiles.keys}")

            // Parse cloud metadata
            val cloudInfoData = cloudFiles["SaveGameInfo"]
            AppLogger.d(TAG, "pullSave: SaveGameInfo data size=${cloudInfoData?.size ?: 0}")
            val cloudMeta = cloudInfoData?.let { metadataParser.parseFromBytes(it) }
            AppLogger.d(TAG, "pullSave: cloudMeta=$cloudMeta")

            // Validate downloaded data
            val mainSaveData = cloudFiles[saveFolderName]
            AppLogger.d(TAG, "pullSave: main save data key='$saveFolderName', size=${mainSaveData?.size ?: 0}")
            val validation = saveValidator.validateSaveData(mainSaveData, cloudInfoData)
            AppLogger.d(TAG, "pullSave: validation=${validation.valid}, errors=${validation.errors}")
            if (!validation.valid) {
                return@withSaveLock SyncResult.Error(
                    context.getString(R.string.sync_error_invalid_download, validation.errors.joinToString(", ")),
                    SyncErrorCategory.INVALID_DOWNLOAD
                )
            }

            if (!force) {
                // Check local save for conflicts using unified conservative 3-way hash baseline
                val localSaves = saveFileManager.listLocalSaves()
                val localSave = localSaves.find { it.folderName == saveFolderName }
                val localMeta = localSave?.metadata
                val existingLocalFiles = saveFileManager.readLocalSave(saveFolderName)
                val localHash = if (existingLocalFiles.isNotEmpty()) computeBytesHash(existingLocalFiles) else null
                val cloudHash = computeBytesHash(cloudFiles)
                val baselineHash = backupManager.getSyncBaselineHash(saveFolderName)

                if (existingLocalFiles.isNotEmpty() || localMeta != null) {
                    val threeWay = decideThreeWaySyncDirection(
                        localHash = localHash,
                        cloudHash = cloudHash,
                        baselineHash = baselineHash,
                        cloudMeta = cloudMeta,
                        localMeta = localMeta
                    )
                    val comparison = conflictResolver.compare(cloudMeta, localMeta).copy(direction = threeWay)
                    if (threeWay == SyncDirection.CONFLICT) {
                        return@withSaveLock SyncResult.NeedsConflictResolution(comparison)
                    }
                    if (threeWay == SyncDirection.PUSH) {
                        return@withSaveLock SyncResult.Error(
                            context.getString(R.string.sync_error_local_newer),
                            SyncErrorCategory.LOCAL_NEWER
                        )
                    }
                    if (threeWay == SyncDirection.SKIP) {
                        return@withSaveLock SyncResult.Success(context.getString(R.string.sync_already_in_sync))
                    }
                }
            }

            // Check version compatibility (warn but don't block)
            val localSaves = saveFileManager.listLocalSaves()
            val existingLocal = localSaves.find { it.folderName == saveFolderName }
            val versionWarning = if (cloudMeta != null) {
                conflictResolver.checkVersionCompatibility(
                    cloudMeta.gameVersion,
                    existingLocal?.metadata?.gameVersion
                )
            } else {
                null
            }

            // Backup existing local save with versioned snapshot metadata
            onProgress?.invoke(context.getString(R.string.sync_progress_backing_up))
            val localFiles = saveFileManager.readLocalSave(saveFolderName)
            if (localFiles.isNotEmpty()) {
                backupManager.backupSaveData(saveFolderName, localFiles, SnapshotOperationType.PRE_PULL)
            }

            // Write to the device
            onProgress?.invoke(context.getString(R.string.sync_progress_writing))
            val writeSuccess = saveFileManager.writeLocalSave(saveFolderName, cloudFiles)
            if (!writeSuccess) {
                return@withSaveLock SyncResult.Error(
                    context.getString(R.string.sync_error_write_failed),
                    SyncErrorCategory.WRITE_FAILED
                )
            }

            // Strict post-write integrity verification: exact file set, sizes, and per-file + combined SHA-256
            val verifiedLocal = try {
                saveFileManager.readLocalSave(saveFolderName)
            } catch (e: Exception) {
                AppLogger.e(TAG, "pullSave post-write re-read failed for $saveFolderName", e)
                return@withSaveLock SyncResult.Error(
                    context.getString(R.string.sync_error_write_failed),
                    SyncErrorCategory.WRITE_FAILED
                )
            }
            val integrityError = verifyWrittenSaveIntegrity(cloudFiles, verifiedLocal)
            if (integrityError != null) {
                AppLogger.e(TAG, "pullSave post-write integrity check failed for $saveFolderName: $integrityError")
                return@withSaveLock SyncResult.Error(
                    context.getString(R.string.sync_error_write_failed),
                    SyncErrorCategory.WRITE_FAILED
                )
            }
            val expectedHash = computeBytesHash(cloudFiles)
            backupManager.saveSyncBaselineHash(saveFolderName, expectedHash)

            val dayInfo = cloudMeta?.let { formatDisplayDate(it) }
            val successMsg = if (dayInfo != null) {
                context.getString(R.string.sync_pull_success_with_day, dayInfo)
            } else {
                context.getString(R.string.sync_pull_success)
            }
            enqueueWidgetUpdate()
            SyncResult.Success(successMsg, warning = versionWarning)
        } catch (e: Exception) {
            AppLogger.e(TAG, "Pull failed for $saveFolderName", e)
            SyncResult.Error(
                context.getString(R.string.sync_error_pull_failed, e.message ?: "Unknown error"),
                categorizeException(e)
            )
        }
    }

    /**
     * Push a save from local device to Steam Cloud.
     * Always backs up the existing cloud save before overwriting.
     */
    suspend fun pushSave(
        saveFolderName: String,
        force: Boolean = false,
        onProgress: ((String) -> Unit)? = null
    ): SyncResult = withSaveLock(saveFolderName) {
        if (JunimoHostBridge.isGameSessionActive) {
            return@withSaveLock SyncResult.Error(
                context.getString(R.string.sync_error_save_in_progress),
                SyncErrorCategory.SAVE_IN_PROGRESS
            )
        }
        try {
            onProgress?.invoke(context.getString(R.string.sync_progress_reading))

            // Step 1: Read and validate local save files
            val localFiles = saveFileManager.readLocalSave(saveFolderName)
            if (localFiles.isEmpty()) {
                return@withSaveLock SyncResult.Error(
                    context.getString(R.string.sync_error_no_local_files, saveFolderName),
                    SyncErrorCategory.NO_LOCAL_FILES
                )
            }

            // Check for in-progress saves (temp files from game still writing)
            val tempFiles = localFiles.keys.filter { it.contains("_STARDEWVALLEYSAVETMP") }
            if (tempFiles.isNotEmpty()) {
                return@withSaveLock SyncResult.Error(
                    context.getString(R.string.sync_error_save_in_progress),
                    SyncErrorCategory.SAVE_IN_PROGRESS
                )
            }

            val localInfoData = localFiles["SaveGameInfo"]
            val localMeta = localInfoData?.let { metadataParser.parseFromBytes(it) }

            val mainSaveData = localFiles[saveFolderName]
            val validation = saveValidator.validateSaveData(mainSaveData, localInfoData)
            if (!validation.valid) {
                return@withSaveLock SyncResult.Error(
                    context.getString(R.string.sync_error_invalid_local, validation.errors.joinToString(", ")),
                    SyncErrorCategory.INVALID_LOCAL
                )
            }

            // Step 2: Check cloud state (always — we need to know if there's something to back up)
            onProgress?.invoke(context.getString(R.string.sync_progress_checking_cloud))
            val cloudSaves = cloudService.listCloudSaves()
            val cloudFileList = cloudSaves[saveFolderName]

            // Step 3: Download existing cloud files once for unified 3-way conflict check AND pre-push backup
            val existingCloudFiles = mutableMapOf<String, ByteArray>()
            if (cloudFileList != null && cloudFileList.isNotEmpty()) {
                try {
                    onProgress?.invoke(context.getString(R.string.sync_progress_backing_up_cloud))
                    cloudFileList.forEachIndexed { index, file ->
                        onProgress?.invoke(
                            context.getString(
                                R.string.sync_progress_backing_up_cloud_file,
                                index + 1,
                                cloudFileList.size
                            )
                        )
                        existingCloudFiles[file.baseName] = cloudService.downloadFile(file.fullPath)
                    }
                } catch (e: Exception) {
                    AppLogger.e(TAG, "pushSave: cloud fetch for conflict/backup failed for $saveFolderName", e)
                    return@withSaveLock SyncResult.Error(
                        context.getString(R.string.sync_error_backup_failed, e.message ?: "Unknown error"),
                        SyncErrorCategory.BACKUP_FAILED
                    )
                }
            }

            // Unified 3-way conflict check (same decision engine as pullSave)
            if (!force && existingCloudFiles.isNotEmpty()) {
                val cloudInfoData = existingCloudFiles["SaveGameInfo"]
                val cloudMeta = cloudInfoData?.let { metadataParser.parseFromBytes(it) }
                val localHash = computeBytesHash(localFiles)
                val cloudHash = computeBytesHash(existingCloudFiles)
                val baselineHash = backupManager.getSyncBaselineHash(saveFolderName)

                val threeWay = decideThreeWaySyncDirection(
                    localHash = localHash,
                    cloudHash = cloudHash,
                    baselineHash = baselineHash,
                    cloudMeta = cloudMeta,
                    localMeta = localMeta
                )
                val comparison = conflictResolver.compare(cloudMeta, localMeta).copy(direction = threeWay)
                if (threeWay == SyncDirection.CONFLICT) {
                    return@withSaveLock SyncResult.NeedsConflictResolution(comparison)
                }
                if (threeWay == SyncDirection.PULL) {
                    return@withSaveLock SyncResult.Error(
                        context.getString(R.string.sync_error_cloud_newer),
                        SyncErrorCategory.CLOUD_NEWER
                    )
                }
                if (threeWay == SyncDirection.SKIP) {
                    return@withSaveLock SyncResult.Success(context.getString(R.string.sync_already_in_sync))
                }
            }

            // Step 4: Back up existing cloud save before overwriting
            if (existingCloudFiles.isNotEmpty()) {
                try {
                    backupManager.backupSaveData(saveFolderName, existingCloudFiles, SnapshotOperationType.PRE_PUSH)
                    AppLogger.d(TAG, "pushSave: backed up ${existingCloudFiles.size} cloud files for $saveFolderName")
                } catch (e: Exception) {
                    AppLogger.e(TAG, "pushSave: cloud backup failed for $saveFolderName, aborting push", e)
                    return@withSaveLock SyncResult.Error(
                        context.getString(R.string.sync_error_backup_failed, e.message ?: "Unknown error"),
                        SyncErrorCategory.BACKUP_FAILED
                    )
                }
            }

            // Step 5: Upload local files to cloud
            onProgress?.invoke(context.getString(R.string.sync_progress_uploading))
            cloudService.uploadSave(saveFolderName, localFiles) { uploaded, total ->
                onProgress?.invoke(context.getString(R.string.sync_progress_uploading_file, uploaded, total))
            }
            backupManager.saveSyncBaselineHash(saveFolderName, computeBytesHash(localFiles))

            val dayInfo = localMeta?.let { formatDisplayDate(it) }
            enqueueWidgetUpdate()
            if (dayInfo != null) {
                SyncResult.Success(context.getString(R.string.sync_push_success_with_day, dayInfo))
            } else {
                SyncResult.Success(context.getString(R.string.sync_push_success))
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Push failed for $saveFolderName", e)
            SyncResult.Error(
                context.getString(R.string.sync_error_push_failed, e.message ?: "Unknown error"),
                categorizeException(e)
            )
        }
    }

    private fun categorizeException(e: Exception): SyncErrorCategory {
        val root = e.cause ?: e
        return when {
            root is java.net.UnknownHostException -> SyncErrorCategory.NETWORK_ERROR
            root is java.net.SocketTimeoutException -> SyncErrorCategory.NETWORK_ERROR
            root is java.net.ConnectException -> SyncErrorCategory.NETWORK_ERROR
            root is javax.net.ssl.SSLException -> SyncErrorCategory.NETWORK_ERROR
            root is java.net.ProtocolException -> SyncErrorCategory.NETWORK_ERROR
            e.message?.contains("Unable to resolve host", ignoreCase = true) == true -> SyncErrorCategory.NETWORK_ERROR
            e.message?.contains("timeout", ignoreCase = true) == true -> SyncErrorCategory.NETWORK_ERROR
            else -> SyncErrorCategory.UNKNOWN
        }
    }

    private fun enqueueWidgetUpdate() {
        try {
            val request = OneTimeWorkRequestBuilder<WidgetUpdateWorker>().build()
            WorkManager.getInstance(context).enqueue(request)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Widget update failed (non-critical)", e)
        }
    }

    private fun formatDisplayDate(meta: SaveMetadata): String {
        val seasonName = when (meta.season) {
            0 -> context.getString(R.string.save_season_spring)
            1 -> context.getString(R.string.save_season_summer)
            2 -> context.getString(R.string.save_season_fall)
            3 -> context.getString(R.string.save_season_winter)
            else -> context.getString(R.string.save_season_unknown)
        }
        return context.getString(R.string.save_display_date, seasonName, meta.dayOfMonth, meta.year)
    }
}

/**
 * Pure verification helper checking exact file set, per-file byte size, per-file SHA-256,
 * and combined SHA-256. Empty hashes, missing files, or extra files are always rejected.
 */
internal fun verifySaveFilesMatch(expectedFiles: Map<String, ByteArray>, actualFiles: Map<String, ByteArray>): String? {
    if (expectedFiles.isEmpty()) return "Expected save file set is empty"
    if (actualFiles.isEmpty()) return "Re-read local save returned empty file set"

    val missing = expectedFiles.keys - actualFiles.keys
    if (missing.isNotEmpty()) {
        return "Missing written save files: ${missing.sorted().joinToString()}"
    }
    val extra = actualFiles.keys - expectedFiles.keys
    if (extra.isNotEmpty()) {
        return "Unexpected leftover save files: ${extra.sorted().joinToString()}"
    }

    val expectedHashes = LinkedHashMap<String, String>(expectedFiles.size)
    val actualHashes = LinkedHashMap<String, String>(actualFiles.size)
    for ((name, expectedBytes) in expectedFiles) {
        val actualBytes = actualFiles[name] ?: return "Missing written file: $name"
        if (actualBytes.size != expectedBytes.size) {
            return "File size mismatch for $name (expected=${expectedBytes.size}, actual=${actualBytes.size})"
        }
        val expSha = SaveIntegrityUtil.sha256Hex(expectedBytes)
        val actSha = SaveIntegrityUtil.sha256Hex(actualBytes)
        if (expSha.isBlank() || actSha.isBlank() || actSha != expSha) {
            return "SHA-256 mismatch for $name"
        }
        expectedHashes[name] = expSha
        actualHashes[name] = actSha
    }

    val expCombined = computeCombinedSaveHash(expectedHashes)
    val actCombined = computeCombinedSaveHash(actualHashes)
    if (expCombined.isBlank() || actCombined.isBlank() || actCombined != expCombined) {
        return "Combined save SHA-256 verification failed"
    }
    return null
}
