package com.sdvsync.saves

import com.sdvsync.cinderbox.CinderboxPaths
import com.sdvsync.fileaccess.EmbeddedAppStorageAccess
import com.sdvsync.fileaccess.FileAccessStrategy
import com.sdvsync.logging.AppLogger
import java.io.File
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

enum class SaveTransactionPhase {
    PREPARING,
    STAGED,
    BACKED_UP,
    REPLACING,
    VERIFYING,
    COMMITTED,
    ROLLING_BACK,
    ROLLED_BACK,
    RECOVERY_REQUIRED
}

data class SaveTransactionJournal(
    val txId: String,
    val createdAtIso: String,
    val operationType: String,
    val saveFolderName: String,
    val stagingDirName: String,
    val backupDirName: String,
    val expectedHashes: Map<String, String>,
    val expectedSizes: Map<String, Int>,
    val backupHashes: Map<String, String>,
    val phase: SaveTransactionPhase,
    val lastError: String? = null
) {
    fun toJsonBytes(): ByteArray {
        val obj = JSONObject().apply {
            put("txId", txId)
            put("createdAtIso", createdAtIso)
            put("operationType", operationType)
            put("saveFolderName", saveFolderName)
            put("stagingDirName", stagingDirName)
            put("backupDirName", backupDirName)
            put("phase", phase.name)
            if (lastError != null) put("lastError", lastError)
            put("expectedHashes", JSONObject(expectedHashes))
            put("expectedSizes", JSONObject(expectedSizes))
            put("backupHashes", JSONObject(backupHashes))
        }
        return obj.toString(2).toByteArray(Charsets.UTF_8)
    }

    companion object {
        fun fromJsonBytes(bytes: ByteArray): SaveTransactionJournal? = runCatching {
            val obj = JSONObject(String(bytes, Charsets.UTF_8))
            fun readStringMap(key: String): Map<String, String> {
                val m = linkedMapOf<String, String>()
                val sub = obj.optJSONObject(key) ?: return m
                val keys = sub.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    m[k] = sub.optString(k, "")
                }
                return m
            }

            fun readIntMap(key: String): Map<String, Int> {
                val m = linkedMapOf<String, Int>()
                val sub = obj.optJSONObject(key) ?: return m
                val keys = sub.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    m[k] = sub.optInt(k, -1)
                }
                return m
            }
            SaveTransactionJournal(
                txId = obj.getString("txId"),
                createdAtIso = obj.optString("createdAtIso", ""),
                operationType = obj.optString("operationType", "WRITE_LOCAL_SAVE"),
                saveFolderName = obj.getString("saveFolderName"),
                stagingDirName = obj.getString("stagingDirName"),
                backupDirName = obj.getString("backupDirName"),
                expectedHashes = readStringMap("expectedHashes"),
                expectedSizes = readIntMap("expectedSizes"),
                backupHashes = readStringMap("backupHashes"),
                phase = SaveTransactionPhase.valueOf(obj.getString("phase")),
                lastError = obj.optString("lastError", "").takeIf { it.isNotBlank() }
            )
        }.getOrNull()
    }
}

data class TransactionRecoveryReport(
    val restoredSaves: List<String> = emptyList(),
    val finalizedCommits: List<String> = emptyList(),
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
        internal const val JOURNAL_PREFIX = ".junimo_tx_"
        internal const val JOURNAL_SUFFIX = ".json"
        private val saveWriteLocks = ConcurrentHashMap<String, Mutex>()
    }

    /** True when SAF points to a staging directory instead of the game folder. */
    val isStaging: Boolean
        get() = resolveLocation().let { (strategy, basePath) ->
            strategy !is EmbeddedAppStorageAccess &&
                basePath != SDV_SAVE_PATH &&
                basePath != CINDERBOX_SAVE_PATH
        }

    private fun journalFileFor(savesRoot: File, saveFolderName: String): File =
        File(savesRoot, "$JOURNAL_PREFIX$saveFolderName$JOURNAL_SUFFIX")

    private suspend fun verifyDirectoryMatches(
        fileAccess: FileAccessStrategy,
        dir: File,
        expectedHashes: Map<String, String>,
        expectedSizes: Map<String, Int>? = null
    ): String? {
        if (expectedHashes.isEmpty()) return "Expected file hash map is empty"
        if (!fileAccess.exists(dir)) return "Directory does not exist: ${dir.name}"
        val actualNames = fileAccess.listFiles(dir)?.toSet()
            ?: return "Unable to list files in ${dir.name}"
        if (actualNames != expectedHashes.keys) {
            val missing = expectedHashes.keys - actualNames
            val extra = actualNames - expectedHashes.keys
            return "File set mismatch in ${dir.name} (missing=${missing.joinToString()}, extra=${extra.joinToString()})"
        }
        for ((name, expectedSha) in expectedHashes) {
            val bytes = fileAccess.readFile(File(dir, name))
                ?: return "Unable to read file $name in ${dir.name}"
            val expectedSize = expectedSizes?.get(name)
            if (expectedSize != null && expectedSize >= 0 && bytes.size != expectedSize) {
                return "Size mismatch for $name in ${dir.name} (expected=$expectedSize, actual=${bytes.size})"
            }
            val actualSha = SaveIntegrityUtil.sha256Hex(bytes)
            if (actualSha.isBlank() || actualSha != expectedSha) {
                return "SHA-256 mismatch for $name in ${dir.name}"
            }
        }
        return null
    }

    private suspend fun snapshotDirectoryHashes(fileAccess: FileAccessStrategy, dir: File): Map<String, String> {
        val names = fileAccess.listFiles(dir) ?: return emptyMap()
        val hashes = linkedMapOf<String, String>()
        for (name in names) {
            if (name.endsWith(".sdvsync_tmp")) continue
            val bytes = fileAccess.readFile(File(dir, name)) ?: return emptyMap()
            hashes[name] = SaveIntegrityUtil.sha256Hex(bytes)
        }
        return hashes
    }

    /**
     * Detect and safely recover incomplete save replacement transactions persisted in
     * `.junimo_tx_<save>.json` journals (or legacy orphan `.junimo_prev_*` directories).
     * Never deletes backup data unless the live target is verified complete.
     */
    suspend fun recoverIncompleteTransactions(): TransactionRecoveryReport {
        val (fileAccess, basePath) = resolveLocation()
        val savesDir = File(basePath)
        val restored = mutableListOf<String>()
        val finalized = mutableListOf<String>()
        val cleaned = mutableListOf<String>()
        val failed = mutableListOf<String>()

        // 1. Recover journaled transactions first
        val rootFiles = fileAccess.listFiles(savesDir).orEmpty()
        val journalNames = rootFiles.filter { it.startsWith(JOURNAL_PREFIX) && it.endsWith(JOURNAL_SUFFIX) }
        val handledDirs = mutableSetOf<String>()

        for (jName in journalNames) {
            val jFile = File(savesDir, jName)
            val jBytes = fileAccess.readFile(jFile) ?: continue
            val journal = SaveTransactionJournal.fromJsonBytes(jBytes)
            if (journal == null) {
                // Unrecognizable journal: do NOT auto-delete unknown artifacts
                AppLogger.w(TAG, "Unrecognized transaction journal $jName; retaining for manual inspection")
                failed.add(jName)
                continue
            }

            handledDirs.add(journal.stagingDirName)
            handledDirs.add(journal.backupDirName)

            val lock = saveWriteLocks.computeIfAbsent(journal.saveFolderName) { Mutex() }
            lock.withLock {
                val targetDir = File(savesDir, journal.saveFolderName)
                val stageDir = File(savesDir, journal.stagingDirName)
                val prevDir = File(savesDir, journal.backupDirName)

                when (journal.phase) {
                    SaveTransactionPhase.COMMITTED -> {
                        // Commit was already verified; finish cleanup of stale backup/staging/journal
                        if (fileAccess.exists(prevDir) && fileAccess.deleteFile(prevDir)) {
                            cleaned.add(prevDir.name)
                        }
                        if (fileAccess.exists(stageDir) && fileAccess.deleteFile(stageDir)) {
                            cleaned.add(stageDir.name)
                        }
                        fileAccess.deleteFile(jFile)
                        finalized.add(journal.saveFolderName)
                    }

                    SaveTransactionPhase.PREPARING, SaveTransactionPhase.STAGED, SaveTransactionPhase.ROLLED_BACK -> {
                        // Live save was never replaced or already rolled back cleanly
                        if (fileAccess.exists(stageDir) && fileAccess.deleteFile(stageDir)) {
                            cleaned.add(stageDir.name)
                        }
                        fileAccess.deleteFile(jFile)
                    }

                    SaveTransactionPhase.BACKED_UP,
                    SaveTransactionPhase.REPLACING,
                    SaveTransactionPhase.VERIFYING,
                    SaveTransactionPhase.ROLLING_BACK,
                    SaveTransactionPhase.RECOVERY_REQUIRED -> {
                        // First check if live target already contains the complete new save
                        val liveMatchesNew = verifyDirectoryMatches(
                            fileAccess,
                            targetDir,
                            journal.expectedHashes,
                            journal.expectedSizes
                        ) == null
                        if (liveMatchesNew && journal.phase != SaveTransactionPhase.ROLLING_BACK) {
                            if (fileAccess.exists(prevDir) && fileAccess.deleteFile(prevDir)) {
                                cleaned.add(prevDir.name)
                            }
                            if (fileAccess.exists(stageDir) && fileAccess.deleteFile(stageDir)) {
                                cleaned.add(stageDir.name)
                            }
                            fileAccess.deleteFile(jFile)
                            finalized.add(journal.saveFolderName)
                            AppLogger.i(
                                TAG,
                                "[tx=${journal.txId}] Finalized already-verified live save '${journal.saveFolderName}'"
                            )
                            return@withLock
                        }

                        // Otherwise restore from backup after verifying backup integrity
                        if (fileAccess.exists(prevDir)) {
                            val backupOk = journal.backupHashes.isEmpty() ||
                                verifyDirectoryMatches(fileAccess, prevDir, journal.backupHashes) == null
                            if (!backupOk) {
                                AppLogger.e(
                                    TAG,
                                    "[tx=${journal.txId}] Backup integrity check failed for '${journal.saveFolderName}'; retaining all dirs"
                                )
                                failed.add(journal.saveFolderName)
                                return@withLock
                            }

                            // Remove incomplete/corrupt live target if present before restoring verified backup
                            if (fileAccess.exists(targetDir)) {
                                if (!fileAccess.deleteFile(targetDir)) {
                                    failed.add(journal.saveFolderName)
                                    return@withLock
                                }
                            }
                            if (fileAccess.renameFile(prevDir, targetDir)) {
                                val restoredOk = journal.backupHashes.isEmpty() ||
                                    verifyDirectoryMatches(fileAccess, targetDir, journal.backupHashes) == null
                                if (restoredOk) {
                                    if (fileAccess.exists(stageDir) && fileAccess.deleteFile(stageDir)) {
                                        cleaned.add(stageDir.name)
                                    }
                                    fileAccess.deleteFile(jFile)
                                    restored.add(journal.saveFolderName)
                                    AppLogger.w(
                                        TAG,
                                        "[tx=${journal.txId}] Recovered save '${journal.saveFolderName}' from verified backup"
                                    )
                                } else {
                                    failed.add(journal.saveFolderName)
                                }
                            } else {
                                failed.add(journal.saveFolderName)
                            }
                        } else if (!fileAccess.exists(targetDir)) {
                            // Neither target nor backup exists
                            failed.add(journal.saveFolderName)
                        } else {
                            // Target exists, no backup; retain staging if unsure
                            failed.add(journal.saveFolderName)
                        }
                    }
                }
            }
        }

        // 2. Backwards-compatible recovery for legacy unjournaled .junimo_prev_* directories
        val dirs = fileAccess.listDirectories(savesDir).orEmpty()
        val prevDirs = dirs
            .filter { it.startsWith(".") && it.contains(PREV_MARKER) && it !in handledDirs }
            .sortedDescending()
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
                        AppLogger.w(TAG, "Recovered legacy interrupted save '$saveName' from $prevName")
                        restored.add(saveName)
                    } else {
                        failed.add(saveName)
                    }
                }
            }
        }

        return TransactionRecoveryReport(
            restoredSaves = restored,
            finalizedCommits = finalized,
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
     * Journaled transactional multi-file save replacement with post-swap live verification:
     * PREPARING -> STAGED -> BACKED_UP -> REPLACING -> VERIFYING -> COMMITTED (only then delete backup).
     * Any failure during swap or post-swap verification rolls back to the verified backup.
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
            val stagingDirName = ".$saveFolderName$STAGE_MARKER$txId"
            val prevDirName = ".$saveFolderName$PREV_MARKER$txId"
            val stagingDir = File(savesRoot, stagingDirName)
            val prevDir = File(savesRoot, prevDirName)
            val journalFile = journalFileFor(savesRoot, saveFolderName)

            val expectedHashes = LinkedHashMap<String, String>(files.size)
            val expectedSizes = LinkedHashMap<String, Int>(files.size)
            for ((name, bytes) in files) {
                expectedHashes[name] = SaveIntegrityUtil.sha256Hex(bytes)
                expectedSizes[name] = bytes.size
            }

            var journal = SaveTransactionJournal(
                txId = txId,
                createdAtIso = Instant.now().toString(),
                operationType = "WRITE_LOCAL_SAVE",
                saveFolderName = saveFolderName,
                stagingDirName = stagingDirName,
                backupDirName = prevDirName,
                expectedHashes = expectedHashes,
                expectedSizes = expectedSizes,
                backupHashes = emptyMap(),
                phase = SaveTransactionPhase.PREPARING
            )

            suspend fun persistPhase(
                phase: SaveTransactionPhase,
                backupHashes: Map<String, String>? = null,
                error: String? = null
            ) {
                journal = journal.copy(
                    phase = phase,
                    backupHashes = backupHashes ?: journal.backupHashes,
                    lastError = error
                )
                fileAccess.writeFile(journalFile, journal.toJsonBytes())
            }

            suspend fun rollbackFromBackup(hadExisting: Boolean, reason: String): Boolean {
                persistPhase(SaveTransactionPhase.ROLLING_BACK, error = reason)
                if (!hadExisting) {
                    if (fileAccess.exists(targetDir)) fileAccess.deleteFile(targetDir)
                    if (fileAccess.exists(stagingDir)) fileAccess.deleteFile(stagingDir)
                    persistPhase(SaveTransactionPhase.ROLLED_BACK, error = reason)
                    fileAccess.deleteFile(journalFile)
                    return true
                }

                // Remove incomplete live target if present before restoring backup
                if (fileAccess.exists(targetDir) && !fileAccess.deleteFile(targetDir)) {
                    persistPhase(SaveTransactionPhase.RECOVERY_REQUIRED, error = "Failed to remove bad target: $reason")
                    return false
                }
                if (!fileAccess.renameFile(prevDir, targetDir)) {
                    persistPhase(SaveTransactionPhase.RECOVERY_REQUIRED, error = "Rollback rename failed: $reason")
                    return false
                }
                val restoreErr = if (journal.backupHashes.isNotEmpty()) {
                    verifyDirectoryMatches(fileAccess, targetDir, journal.backupHashes)
                } else {
                    null
                }
                if (restoreErr != null) {
                    persistPhase(
                        SaveTransactionPhase.RECOVERY_REQUIRED,
                        error = "Rollback verification failed ($restoreErr): $reason"
                    )
                    return false
                }
                if (fileAccess.exists(stagingDir)) fileAccess.deleteFile(stagingDir)
                persistPhase(SaveTransactionPhase.ROLLED_BACK, error = reason)
                fileAccess.deleteFile(journalFile)
                AppLogger.w(TAG, "[tx=$txId] Verified rollback succeeded for '$saveFolderName'")
                return true
            }

            try {
                fileAccess.mkdirs(savesRoot)
                persistPhase(SaveTransactionPhase.PREPARING)

                if (!fileAccess.mkdirs(stagingDir) && !fileAccess.exists(stagingDir)) {
                    AppLogger.e(TAG, "[tx=$txId] Failed to create staging dir for $saveFolderName")
                    fileAccess.deleteFile(journalFile)
                    return@withLock false
                }

                // Write every file into isolated staging directory
                for ((filename, data) in files) {
                    if (!fileAccess.writeFile(File(stagingDir, filename), data)) {
                        AppLogger.e(TAG, "[tx=$txId] Staging write failed for $filename (${data.size}B); aborting")
                        fileAccess.deleteFile(stagingDir)
                        fileAccess.deleteFile(journalFile)
                        return@withLock false
                    }
                }

                // Verify staging completeness (file set, sizes, SHA-256)
                val stageErr = verifyDirectoryMatches(fileAccess, stagingDir, expectedHashes, expectedSizes)
                if (stageErr != null) {
                    AppLogger.e(TAG, "[tx=$txId] Staging verification failed: $stageErr")
                    fileAccess.deleteFile(stagingDir)
                    fileAccess.deleteFile(journalFile)
                    return@withLock false
                }
                persistPhase(SaveTransactionPhase.STAGED)

                // Preserve recoverable copy of existing live save directory
                val hadExisting = fileAccess.exists(targetDir)
                if (hadExisting) {
                    val existingHashes = snapshotDirectoryHashes(fileAccess, targetDir)
                    if (!fileAccess.renameFile(targetDir, prevDir)) {
                        AppLogger.e(TAG, "[tx=$txId] Failed to move existing save '$saveFolderName' to backup")
                        fileAccess.deleteFile(stagingDir)
                        fileAccess.deleteFile(journalFile)
                        return@withLock false
                    }
                    persistPhase(SaveTransactionPhase.BACKED_UP, backupHashes = existingHashes)
                }

                // Promote verified staging directory to live target
                persistPhase(SaveTransactionPhase.REPLACING)
                if (!fileAccess.renameFile(stagingDir, targetDir)) {
                    AppLogger.e(TAG, "[tx=$txId] Swap staging -> '$saveFolderName' failed; rolling back")
                    rollbackFromBackup(hadExisting, "Directory swap failed")
                    return@withLock false
                }

                // CRITICAL: Re-read and verify the LIVE target directory BEFORE committing or deleting backup!
                persistPhase(SaveTransactionPhase.VERIFYING)
                val liveErr = verifyDirectoryMatches(fileAccess, targetDir, expectedHashes, expectedSizes)
                if (liveErr != null) {
                    AppLogger.e(TAG, "[tx=$txId] Final live directory verification failed: $liveErr; rolling back")
                    rollbackFromBackup(hadExisting, "Final live verification failed: $liveErr")
                    return@withLock false
                }

                // Live target verified 100% complete -> mark COMMITTED, then delete backup & journal
                persistPhase(SaveTransactionPhase.COMMITTED)
                if (hadExisting && fileAccess.exists(prevDir)) {
                    if (!fileAccess.deleteFile(prevDir)) {
                        AppLogger.w(TAG, "[tx=$txId] Committed live save, deferred backup cleanup for ${prevDir.name}")
                    }
                }
                fileAccess.deleteFile(journalFile)

                AppLogger.i(
                    TAG,
                    "[tx=$txId] Transactional save write verified & committed for $saveFolderName (${files.size} files)"
                )
                true
            } catch (e: Exception) {
                AppLogger.e(TAG, "[tx=$txId] Transactional save write threw exception for $saveFolderName", e)
                runCatching {
                    val hadBackup = fileAccess.exists(prevDir)
                    if (hadBackup) {
                        rollbackFromBackup(hadExisting = true, reason = "Exception: ${e.message}")
                    } else {
                        if (fileAccess.exists(stagingDir)) fileAccess.deleteFile(stagingDir)
                        fileAccess.deleteFile(journalFile)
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
