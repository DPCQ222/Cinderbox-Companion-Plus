package com.sdvsync.saves

import com.sdvsync.cinderbox.CinderboxPaths
import com.sdvsync.fileaccess.EmbeddedAppStorageAccess
import com.sdvsync.fileaccess.FileAccessStrategy
import com.sdvsync.logging.AppLogger
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class TransactionRecoveryReport(
    val restoredSaves: List<String> = emptyList(),
    val cleanedArtifacts: List<String> = emptyList(),
    val failedRecoveries: List<String> = emptyList()
)

class SaveFileManager(private val metadataParser: SaveMetadataParser, private val resolveLocation: () -> SaveLocation) {
    companion object {
        private const val TAG = "SaveFileManager"
        const val SDV_SAVE_PATH =
            "/storage/emulated/0/Android/data/com.chucklefish.stardewvalley/files/Saves"
        const val CINDERBOX_SAVE_PATH = CinderboxPaths.SAVES_DIR
        internal const val STAGE_MARKER = ".junimo_stage_"
        internal const val PREV_MARKER = ".junimo_prev_"
        private val saveWriteLocks = ConcurrentHashMap<String, Mutex>()
    }

    /** True when SAF points to a staging directory instead of the game folder. */
    val isStaging: Boolean
        get() = resolveLocation().let { (strategy, basePath) ->
            strategy !is EmbeddedAppStorageAccess &&
                basePath != SDV_SAVE_PATH &&
                basePath != CINDERBOX_SAVE_PATH
        }

    /**
     * Detect and safely recover incomplete save replacement transactions left behind
     * by process termination or I/O failures.
     * - If a backup (.<save>.junimo_prev_<tx>) exists and <save> is missing, restore it.
     * - If <save> already exists, clean up stale staging/backup artifacts.
     */
    suspend fun recoverIncompleteTransactions(): TransactionRecoveryReport {
        val (fileAccess, basePath) = resolveLocation()
        val savesDir = File(basePath)
        val dirs = fileAccess.listDirectories(savesDir) ?: return TransactionRecoveryReport()

        val restored = mutableListOf<String>()
        val cleaned = mutableListOf<String>()
        val failed = mutableListOf<String>()

        // 1. Recover any orphaned backup directory whose target save is missing
        val prevDirs = dirs.filter { it.startsWith(".") && it.contains(PREV_MARKER) }.sortedDescending()
        for (prevName in prevDirs) {
            val saveName = prevName.removePrefix(".").substringBefore(PREV_MARKER)
            if (saveName.isBlank()) continue
            val lock = saveWriteLocks.computeIfAbsent(saveName) { Mutex() }
            lock.withLock {
                val prevFile = File(savesDir, prevName)
                val targetFile = File(savesDir, saveName)
                if (!fileAccess.exists(prevFile)) return@withLock
                if (!fileAccess.exists(targetFile)) {
                    if (fileAccess.renameFile(prevFile, targetFile)) {
                        AppLogger.w(TAG, "Recovered interrupted save '$saveName' from $prevName")
                        restored.add(saveName)
                    } else {
                        AppLogger.e(TAG, "Failed to recover interrupted save '$saveName' from $prevName")
                        failed.add(saveName)
                    }
                } else {
                    if (fileAccess.deleteFile(prevFile)) {
                        cleaned.add(prevName)
                    }
                }
            }
        }

        // 2. Clean up orphaned staging directories (never promoted to live)
        val stageDirs = dirs.filter { it.startsWith(".") && it.contains(STAGE_MARKER) }
        for (stageName in stageDirs) {
            val stageFile = File(savesDir, stageName)
            if (fileAccess.exists(stageFile) && fileAccess.deleteFile(stageFile)) {
                cleaned.add(stageName)
            }
        }

        return TransactionRecoveryReport(
            restoredSaves = restored,
            cleanedArtifacts = cleaned,
            failedRecoveries = failed
        )
    }

    /**
     * List all local saves with their metadata.
     * Automatically recovers any interrupted transactions first.
     */
    suspend fun listLocalSaves(): List<LocalSave> {
        recoverIncompleteTransactions()
        val (fileAccess, basePath) = resolveLocation()
        val savesDir = File(basePath)
        val folders = fileAccess.listDirectories(savesDir) ?: return emptyList()
        AppLogger.d(TAG, "listLocalSaves: found ${folders.size} folders in $basePath")

        return folders
            .filterNot { it.startsWith(".") && (it.contains(STAGE_MARKER) || it.contains(PREV_MARKER)) }
            .mapNotNull { folderName ->
                val saveDir = File(savesDir, folderName)
                val infoFile = File(saveDir, "SaveGameInfo")

                val infoData = fileAccess.readFile(infoFile) ?: return@mapNotNull null
                val metadata = metadataParser.parseFromBytes(infoData) ?: return@mapNotNull null

                LocalSave(
                    folderName = folderName,
                    metadata = metadata,
                    directory = saveDir
                )
            }
    }

    /**
     * Read all files for a specific local save.
     * Returns map of filename -> bytes.
     */
    suspend fun readLocalSave(saveFolderName: String): Map<String, ByteArray> {
        requireSafeName(saveFolderName)
        val (fileAccess, basePath) = resolveLocation()
        val saveDir = File(basePath, saveFolderName)
        val files = fileAccess.listFiles(saveDir) ?: run {
            check(!fileAccess.exists(saveDir)) { "Cannot read save folder: $saveFolderName" }
            return emptyMap()
        }

        val result = mutableMapOf<String, ByteArray>()
        for (filename in files) {
            requireSafeName(filename)
            if (filename.endsWith(".sdvsync_tmp")) continue
            result[filename] = checkNotNull(fileAccess.readFile(File(saveDir, filename))) {
                "Cannot read save file: $filename"
            }
        }
        AppLogger.d(TAG, "readLocalSave($saveFolderName): read ${result.size}/${files.size} files")
        return result
    }

    /**
     * Transactional multi-file save replacement:
     * 1. Acquire per-save lock
     * 2. Write complete file set into isolated staging directory
     * 3. Re-read & verify staging file count, names, sizes, and SHA-256
     * 4. Preserve existing live save directory as recoverable backup
     * 5. Swap staging directory into live target
     * 6. Roll back to backup if swap fails
     * 7. Clean up backup only after live target is verified active
     */
    suspend fun writeLocalSave(saveFolderName: String, files: Map<String, ByteArray>): Boolean {
        requireSafeName(saveFolderName)
        files.keys.forEach(::requireSafeName)
        require(files.isNotEmpty()) { "No save files to write" }

        val lock = saveWriteLocks.computeIfAbsent(saveFolderName) { Mutex() }
        return lock.withLock {
            val txId = UUID.randomUUID().toString().take(8)
            val (fileAccess, basePath) = resolveLocation()
            val savesRoot = File(basePath)
            val targetDir = File(savesRoot, saveFolderName)
            val stagingDir = File(savesRoot, ".$saveFolderName$STAGE_MARKER$txId")
            val prevDir = File(savesRoot, ".$saveFolderName$PREV_MARKER$txId")

            try {
                fileAccess.mkdirs(savesRoot)
                if (!fileAccess.mkdirs(stagingDir) && !fileAccess.exists(stagingDir)) {
                    AppLogger.e(TAG, "[tx=$txId] Failed to create staging dir for $saveFolderName")
                    return@withLock false
                }

                // Step 2: Write every file into isolated staging directory
                val expectedHashes = LinkedHashMap<String, String>(files.size)
                for ((filename, data) in files) {
                    val stagedFile = File(stagingDir, filename)
                    if (!fileAccess.writeFile(stagedFile, data)) {
                        AppLogger.e(TAG, "[tx=$txId] Staging write failed for $filename (${data.size}B); aborting")
                        fileAccess.deleteFile(stagingDir)
                        return@withLock false
                    }
                    expectedHashes[filename] = SaveIntegrityUtil.sha256Hex(data)
                }

                // Step 3: Verify staging completeness (file set, sizes, and SHA-256)
                val stagedNames = fileAccess.listFiles(stagingDir)?.toSet()
                if (stagedNames == null || stagedNames != files.keys) {
                    AppLogger.e(
                        TAG,
                        "[tx=$txId] Staging file set mismatch for $saveFolderName " +
                            "(expected=${files.size}, actual=${stagedNames?.size ?: -1})"
                    )
                    fileAccess.deleteFile(stagingDir)
                    return@withLock false
                }
                for ((filename, expectedBytes) in files) {
                    val readBack = fileAccess.readFile(File(stagingDir, filename))
                    if (readBack == null ||
                        readBack.size != expectedBytes.size ||
                        SaveIntegrityUtil.sha256Hex(readBack) != expectedHashes[filename]
                    ) {
                        AppLogger.e(TAG, "[tx=$txId] Staging SHA-256/size verification failed for $filename")
                        fileAccess.deleteFile(stagingDir)
                        return@withLock false
                    }
                }

                // Step 4: Preserve recoverable copy of existing save directory
                val hadExisting = fileAccess.exists(targetDir)
                if (hadExisting) {
                    if (!fileAccess.renameFile(targetDir, prevDir)) {
                        AppLogger.e(
                            TAG,
                            "[tx=$txId] Failed to move existing save '$saveFolderName' to backup; leaving live save untouched"
                        )
                        fileAccess.deleteFile(stagingDir)
                        return@withLock false
                    }
                }

                // Step 5: Promote verified staging directory to live target
                if (!fileAccess.renameFile(stagingDir, targetDir)) {
                    AppLogger.e(TAG, "[tx=$txId] Failed to swap staging into '$saveFolderName'; rolling back")
                    if (hadExisting) {
                        val rolledBack = fileAccess.renameFile(prevDir, targetDir)
                        if (rolledBack) {
                            AppLogger.w(TAG, "[tx=$txId] Rollback succeeded for '$saveFolderName'")
                        } else {
                            AppLogger.e(
                                TAG,
                                "[tx=$txId] CRITICAL: Rollback failed for '$saveFolderName'; backup retained at ${prevDir.name}"
                            )
                        }
                    }
                    fileAccess.deleteFile(stagingDir)
                    return@withLock false
                }

                // Step 6: Only after live target is in place, clean up old backup
                if (hadExisting && fileAccess.exists(prevDir)) {
                    if (!fileAccess.deleteFile(prevDir)) {
                        AppLogger.w(
                            TAG,
                            "[tx=$txId] Live swap succeeded but failed to delete old backup ${prevDir.name}"
                        )
                    }
                }

                AppLogger.i(
                    TAG,
                    "[tx=$txId] Transactional save write succeeded for $saveFolderName (${files.size} files)"
                )
                true
            } catch (e: Exception) {
                AppLogger.e(TAG, "[tx=$txId] Transactional save write threw exception for $saveFolderName", e)
                runCatching {
                    if (fileAccess.exists(prevDir) && !fileAccess.exists(targetDir)) {
                        fileAccess.renameFile(prevDir, targetDir)
                    }
                }
                runCatching {
                    if (fileAccess.exists(stagingDir)) {
                        fileAccess.deleteFile(stagingDir)
                    }
                }
                false
            }
        }
    }

    /**
     * Check if save directory exists and is accessible.
     */
    suspend fun isSaveDirectoryAccessible(): Boolean {
        val (fileAccess, basePath) = resolveLocation()
        return fileAccess.exists(File(basePath))
    }

    internal fun requireSafeName(name: String) {
        require(
            name.isNotBlank() &&
                name != "." &&
                name != ".." &&
                '/' !in name &&
                '\\' !in name &&
                '\u0000' !in name
        ) { "Invalid save file name" }
    }
}

data class LocalSave(val folderName: String, val metadata: SaveMetadata, val directory: File)

data class SaveLocation(val fileAccess: FileAccessStrategy, val basePath: String)
