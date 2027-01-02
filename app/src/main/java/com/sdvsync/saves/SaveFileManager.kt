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

sealed class DirectorySnapshotResult {
    data class Success(val hashes: Map<String, String>, val sizes: Map<String, Int>) : DirectorySnapshotResult()
    data object EmptyDirectory : DirectorySnapshotResult()
    data class Failed(val reason: String) : DirectorySnapshotResult()
}

data class SaveTransactionJournal(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val txId: String,
    val createdAtIso: String,
    val operationType: String,
    val saveFolderName: String,
    val stagingDirName: String,
    val backupDirName: String,
    val expectedHashes: Map<String, String>,
    val expectedSizes: Map<String, Int>,
    val backupExpected: Boolean = false,
    val backupHashes: Map<String, String> = emptyMap(),
    val backupSizes: Map<String, Int> = emptyMap(),
    val phase: SaveTransactionPhase,
    val lastError: String? = null
) {
    private fun canonicalPayloadJson(): JSONObject = JSONObject().apply {
        put("schemaVersion", schemaVersion)
        put("txId", txId)
        put("createdAtIso", createdAtIso)
        put("operationType", operationType)
        put("saveFolderName", saveFolderName)
        put("stagingDirName", stagingDirName)
        put("backupDirName", backupDirName)
        put("backupExpected", backupExpected)
        put("phase", phase.name)
        if (lastError != null) put("lastError", lastError)
        put("expectedHashes", JSONObject(expectedHashes.toSortedMap()))
        put("expectedSizes", JSONObject(expectedSizes.toSortedMap()))
        put("backupHashes", JSONObject(backupHashes.toSortedMap()))
        put("backupSizes", JSONObject(backupSizes.toSortedMap()))
    }

    fun toJsonBytes(): ByteArray {
        val payload = canonicalPayloadJson()
        val payloadStr = payload.toString()
        val checksum = SaveIntegrityUtil.sha256Hex(payloadStr.toByteArray(Charsets.UTF_8))
        val envelope = JSONObject().apply {
            put("schemaVersion", schemaVersion)
            put("checksumSha256", checksum)
            put("payload", payloadStr)
        }
        return envelope.toString(2).toByteArray(Charsets.UTF_8)
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 2

        fun fromJsonBytes(bytes: ByteArray): SaveTransactionJournal? = runCatching {
            if (bytes.isEmpty()) return null
            val root = JSONObject(String(bytes, Charsets.UTF_8))

            // Schema v2 envelope with mandatory SHA-256 self-checksum verification
            val obj = if (root.has("payload") && root.has("checksumSha256")) {
                val payloadStr = root.getString("payload")
                val expectedSha = root.getString("checksumSha256")
                val actualSha = SaveIntegrityUtil.sha256Hex(payloadStr.toByteArray(Charsets.UTF_8))
                if (expectedSha.isBlank() || actualSha != expectedSha) {
                    return null
                }
                JSONObject(payloadStr)
            } else {
                // Backwards-compatible v1 un-enveloped journal
                root
            }

            fun readStringMap(key: String): Map<String, String> {
                val m = linkedMapOf<String, String>()
                val sub = obj.optJSONObject(key) ?: return m
                val keys = sub.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = sub.optString(k, "")
                    if (v.isBlank()) return emptyMap()
                    m[k] = v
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

            val txId = obj.getString("txId").takeIf { it.isNotBlank() } ?: return null
            val saveFolderName = obj.getString("saveFolderName").takeIf { it.isNotBlank() } ?: return null
            val stagingDirName = obj.getString("stagingDirName").takeIf { it.isNotBlank() } ?: return null
            val backupDirName = obj.getString("backupDirName").takeIf { it.isNotBlank() } ?: return null
            val expectedHashes = readStringMap("expectedHashes")
            if (expectedHashes.isEmpty()) return null
            val backupHashes = readStringMap("backupHashes")
            val backupExpected = if (obj.has("backupExpected")) {
                obj.getBoolean("backupExpected")
            } else {
                backupHashes.isNotEmpty()
            }

            SaveTransactionJournal(
                schemaVersion = obj.optInt("schemaVersion", 1),
                txId = txId,
                createdAtIso = obj.optString("createdAtIso", ""),
                operationType = obj.optString("operationType", "WRITE_LOCAL_SAVE"),
                saveFolderName = saveFolderName,
                stagingDirName = stagingDirName,
                backupDirName = backupDirName,
                expectedHashes = expectedHashes,
                expectedSizes = readIntMap("expectedSizes"),
                backupExpected = backupExpected,
                backupHashes = backupHashes,
                backupSizes = readIntMap("backupSizes"),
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
        internal const val JOURNAL_TMP_SUFFIX = ".json.tmp"
        internal const val JOURNAL_BAK_SUFFIX = ".json.bak"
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

    private fun journalTmpFileFor(savesRoot: File, saveFolderName: String): File =
        File(savesRoot, "$JOURNAL_PREFIX$saveFolderName$JOURNAL_TMP_SUFFIX")

    private fun journalBakFileFor(savesRoot: File, saveFolderName: String): File =
        File(savesRoot, "$JOURNAL_PREFIX$saveFolderName$JOURNAL_BAK_SUFFIX")

    /**
     * Safe journal write:
     * 1. Write full self-checksummed JSON to `.tmp`
     * 2. Re-read and verify `.tmp` parses back to the exact expected journal & phase
     * 3. Promote `.tmp` -> main journal (preserving old journal as `.bak` if direct overwrite rename fails)
     * 4. Re-read main journal and verify it persisted cleanly
     * Returns true ONLY if the new journal is confirmed durable and readable on storage.
     */
    private suspend fun writeJournalSafely(
        fileAccess: FileAccessStrategy,
        savesRoot: File,
        journal: SaveTransactionJournal
    ): Boolean {
        val mainFile = journalFileFor(savesRoot, journal.saveFolderName)
        val tmpFile = journalTmpFileFor(savesRoot, journal.saveFolderName)
        val bakFile = journalBakFileFor(savesRoot, journal.saveFolderName)
        val bytes = journal.toJsonBytes()

        if (!fileAccess.writeFile(tmpFile, bytes)) {
            AppLogger.e(TAG, "[tx=${journal.txId}] Failed to write temp journal for ${journal.phase}")
            return false
        }
        val verifyTmp = fileAccess.readFile(tmpFile)?.let { SaveTransactionJournal.fromJsonBytes(it) }
        if (verifyTmp == null || verifyTmp.txId != journal.txId || verifyTmp.phase != journal.phase) {
            AppLogger.e(TAG, "[tx=${journal.txId}] Temp journal read-back verification failed for ${journal.phase}")
            fileAccess.deleteFile(tmpFile)
            return false
        }

        // Fast path: direct rename works on POSIX when target doesn't exist or supports atomic overwrite
        var promoted = fileAccess.renameFile(tmpFile, mainFile)
        if (!promoted) {
            // Safe swap path for filesystems (e.g. Windows / SAF) where rename cannot overwrite existing file
            val hadMain = fileAccess.exists(mainFile)
            if (hadMain) {
                if (fileAccess.exists(bakFile)) fileAccess.deleteFile(bakFile)
                if (!fileAccess.renameFile(mainFile, bakFile)) {
                    AppLogger.e(TAG, "[tx=${journal.txId}] Could not back up previous journal before update")
                    fileAccess.deleteFile(tmpFile)
                    return false
                }
            }
            promoted = fileAccess.renameFile(tmpFile, mainFile)
            if (!promoted) {
                // Restore previous journal so we never lose state
                if (hadMain && fileAccess.exists(bakFile)) {
                    fileAccess.renameFile(bakFile, mainFile)
                }
                fileAccess.deleteFile(tmpFile)
                return false
            }
            if (hadMain && fileAccess.exists(bakFile)) {
                fileAccess.deleteFile(bakFile)
            }
        }

        val verifiedMain = fileAccess.readFile(mainFile)?.let { SaveTransactionJournal.fromJsonBytes(it) }
        if (verifiedMain == null || verifiedMain.txId != journal.txId || verifiedMain.phase != journal.phase) {
            AppLogger.e(TAG, "[tx=${journal.txId}] Persisted main journal verification failed for ${journal.phase}")
            return false
        }
        return true
    }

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
            if (expectedSha.isBlank()) return "Expected SHA-256 is blank for $name"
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

    /**
     * Explicit tri-state directory snapshot: never conflates read failures with an empty directory.
     */
    internal suspend fun snapshotDirectory(fileAccess: FileAccessStrategy, dir: File): DirectorySnapshotResult {
        if (!fileAccess.exists(dir)) {
            return DirectorySnapshotResult.Failed("Directory does not exist: ${dir.name}")
        }
        val names = fileAccess.listFiles(dir)
            ?: return DirectorySnapshotResult.Failed("Unable to list directory: ${dir.name}")
        val regularNames = names.filterNot { it.endsWith(".sdvsync_tmp") }
        if (regularNames.isEmpty()) {
            return DirectorySnapshotResult.EmptyDirectory
        }
        val hashes = linkedMapOf<String, String>()
        val sizes = linkedMapOf<String, Int>()
        for (name in regularNames) {
            val bytes = fileAccess.readFile(File(dir, name))
                ?: return DirectorySnapshotResult.Failed("Unable to read existing file '$name' in ${dir.name}")
            val sha = SaveIntegrityUtil.sha256Hex(bytes)
            if (sha.isBlank()) {
                return DirectorySnapshotResult.Failed("Blank SHA-256 computed for '$name'")
            }
            hashes[name] = sha
            sizes[name] = bytes.size
        }
        return DirectorySnapshotResult.Success(hashes = hashes, sizes = sizes)
    }

    private suspend fun verifyBackupMatchesJournal(
        fileAccess: FileAccessStrategy,
        dir: File,
        journal: SaveTransactionJournal
    ): String? {
        if (!journal.backupExpected) {
            // Original directory was genuinely empty (or did not exist)
            return if (fileAccess.exists(dir)) null else "Backup directory missing: ${dir.name}"
        }
        if (journal.backupHashes.isEmpty()) {
            return "Journal requires backup verification but backupHashes is empty"
        }
        return verifyDirectoryMatches(
            fileAccess = fileAccess,
            dir = dir,
            expectedHashes = journal.backupHashes,
            expectedSizes = journal.backupSizes.takeIf { it.isNotEmpty() }
        )
    }

    /**
     * Detect and safely recover incomplete save replacement transactions persisted in
     * `.junimo_tx_<save>.json` journals (with `.bak`/`.tmp` fallback) or legacy `.junimo_prev_*` dirs.
     * Rules:
     * - Never blindly delete backup or staging when disk state disagrees with the journal.
     * - Never delete backup unless live target is verified complete AND COMMITTED is durable.
     * - On unrecoverable corruption, retain all data and report in `failedRecoveries`.
     */
    suspend fun recoverIncompleteTransactions(): TransactionRecoveryReport {
        val (fileAccess, basePath) = resolveLocation()
        val savesDir = File(basePath)
        val restored = mutableListOf<String>()
        val finalized = mutableListOf<String>()
        val cleaned = mutableListOf<String>()
        val failed = mutableListOf<String>()

        val rootFiles = fileAccess.listFiles(savesDir).orEmpty()
        // Collect all saves that have a main, .bak, or .tmp journal artifact
        val saveNamesWithJournals = rootFiles
            .filter { it.startsWith(JOURNAL_PREFIX) }
            .mapNotNull { name ->
                when {
                    name.endsWith(JOURNAL_TMP_SUFFIX) ->
                        name.removePrefix(JOURNAL_PREFIX).removeSuffix(JOURNAL_TMP_SUFFIX)
                    name.endsWith(JOURNAL_BAK_SUFFIX) ->
                        name.removePrefix(JOURNAL_PREFIX).removeSuffix(JOURNAL_BAK_SUFFIX)
                    name.endsWith(JOURNAL_SUFFIX) ->
                        name.removePrefix(JOURNAL_PREFIX).removeSuffix(JOURNAL_SUFFIX)
                    else -> null
                }?.takeIf { it.isNotBlank() }
            }
            .distinct()

        val handledDirs = mutableSetOf<String>()

        for (saveName in saveNamesWithJournals) {
            val jFile = journalFileFor(savesDir, saveName)
            val jBak = journalBakFileFor(savesDir, saveName)
            val jTmp = journalTmpFileFor(savesDir, saveName)

            val mainJournal = if (fileAccess.exists(jFile)) {
                fileAccess.readFile(jFile)?.let { SaveTransactionJournal.fromJsonBytes(it) }
            } else {
                null
            }
            val bakJournal = if (mainJournal == null && fileAccess.exists(jBak)) {
                fileAccess.readFile(jBak)?.let { SaveTransactionJournal.fromJsonBytes(it) }
            } else {
                null
            }

            // If main journal is missing/corrupt and there's no valid .bak, never auto-delete anything!
            val journal = mainJournal ?: bakJournal
            if (journal == null) {
                if (fileAccess.exists(jFile) || fileAccess.exists(jBak)) {
                    AppLogger.e(TAG, "Corrupted transaction journal for '$saveName'; retaining all data")
                    failed.add(saveName)
                } else if (fileAccess.exists(jTmp)) {
                    // Only a stale .tmp exists with no main/bak -> check if backup dir exists before cleaning
                    val dirs = fileAccess.listDirectories(savesDir).orEmpty()
                    val hasRelatedPrev = dirs.any { it.startsWith(".$saveName$PREV_MARKER") }
                    if (!hasRelatedPrev && fileAccess.deleteFile(jTmp)) {
                        cleaned.add(jTmp.name)
                    } else if (hasRelatedPrev) {
                        failed.add(saveName)
                    }
                }
                continue
            }

            handledDirs.add(journal.stagingDirName)
            handledDirs.add(journal.backupDirName)

            val lock = saveWriteLocks.computeIfAbsent(journal.saveFolderName) { Mutex() }
            lock.withLock {
                val targetDir = File(savesDir, journal.saveFolderName)
                val stageDir = File(savesDir, journal.stagingDirName)
                val prevDir = File(savesDir, journal.backupDirName)

                // Clean leftover .tmp/.bak journal helper files once valid journal is loaded
                if (fileAccess.exists(jTmp)) fileAccess.deleteFile(jTmp)
                if (mainJournal != null && fileAccess.exists(jBak)) fileAccess.deleteFile(jBak)

                when (journal.phase) {
                    SaveTransactionPhase.COMMITTED -> {
                        // Even in COMMITTED, verify live target before deleting backup!
                        val liveErr = verifyDirectoryMatches(
                            fileAccess,
                            targetDir,
                            journal.expectedHashes,
                            journal.expectedSizes
                        )
                        if (liveErr != null) {
                            AppLogger.e(
                                TAG,
                                "[tx=${journal.txId}] Journal says COMMITTED but live target failed verification ($liveErr); retaining all data"
                            )
                            failed.add(journal.saveFolderName)
                            return@withLock
                        }
                        if (fileAccess.exists(prevDir) && fileAccess.deleteFile(prevDir)) {
                            cleaned.add(prevDir.name)
                        }
                        if (fileAccess.exists(stageDir) && fileAccess.deleteFile(stageDir)) {
                            cleaned.add(stageDir.name)
                        }
                        fileAccess.deleteFile(jFile)
                        fileAccess.deleteFile(jBak)
                        finalized.add(journal.saveFolderName)
                    }

                    SaveTransactionPhase.PREPARING, SaveTransactionPhase.STAGED -> {
                        // Consistency check: backup dir should NOT exist in PREPARING/STAGED
                        if (fileAccess.exists(prevDir)) {
                            AppLogger.e(
                                TAG,
                                "[tx=${journal.txId}] Inconsistent state: phase=${journal.phase} but backup ${prevDir.name} exists; retaining all data"
                            )
                            failed.add(journal.saveFolderName)
                            return@withLock
                        }
                        if (fileAccess.exists(stageDir) && fileAccess.deleteFile(stageDir)) {
                            cleaned.add(stageDir.name)
                        }
                        fileAccess.deleteFile(jFile)
                        fileAccess.deleteFile(jBak)
                    }

                    SaveTransactionPhase.ROLLED_BACK -> {
                        val liveMatchesBackup = !journal.backupExpected ||
                            verifyBackupMatchesJournal(fileAccess, targetDir, journal) == null
                        if (fileAccess.exists(prevDir) || !liveMatchesBackup) {
                            AppLogger.e(
                                TAG,
                                "[tx=${journal.txId}] Inconsistent ROLLED_BACK state for '${journal.saveFolderName}'; retaining all data"
                            )
                            failed.add(journal.saveFolderName)
                            return@withLock
                        }
                        if (fileAccess.exists(stageDir) && fileAccess.deleteFile(stageDir)) {
                            cleaned.add(stageDir.name)
                        }
                        fileAccess.deleteFile(jFile)
                        fileAccess.deleteFile(jBak)
                    }

                    SaveTransactionPhase.BACKED_UP,
                    SaveTransactionPhase.REPLACING,
                    SaveTransactionPhase.VERIFYING,
                    SaveTransactionPhase.ROLLING_BACK,
                    SaveTransactionPhase.RECOVERY_REQUIRED -> {
                        // Check if live target already contains the verified new save (when not explicitly rolling back)
                        val liveMatchesNew = verifyDirectoryMatches(
                            fileAccess,
                            targetDir,
                            journal.expectedHashes,
                            journal.expectedSizes
                        ) == null
                        if (liveMatchesNew && journal.phase != SaveTransactionPhase.ROLLING_BACK) {
                            val committedJournal = journal.copy(
                                phase = SaveTransactionPhase.COMMITTED,
                                lastError = null
                            )
                            if (!writeJournalSafely(fileAccess, savesDir, committedJournal)) {
                                AppLogger.e(
                                    TAG,
                                    "[tx=${journal.txId}] Live target valid during recovery, but failed to persist COMMITTED; retaining backup"
                                )
                                failed.add(journal.saveFolderName)
                                return@withLock
                            }
                            if (fileAccess.exists(prevDir) && fileAccess.deleteFile(prevDir)) {
                                cleaned.add(prevDir.name)
                            }
                            if (fileAccess.exists(stageDir) && fileAccess.deleteFile(stageDir)) {
                                cleaned.add(stageDir.name)
                            }
                            fileAccess.deleteFile(jFile)
                            fileAccess.deleteFile(jBak)
                            finalized.add(journal.saveFolderName)
                            AppLogger.i(
                                TAG,
                                "[tx=${journal.txId}] Finalized verified live save '${journal.saveFolderName}' during recovery"
                            )
                            return@withLock
                        }

                        // Otherwise restore from backup after strict backup integrity verification
                        if (fileAccess.exists(prevDir)) {
                            val backupErr = verifyBackupMatchesJournal(fileAccess, prevDir, journal)
                            if (backupErr != null) {
                                AppLogger.e(
                                    TAG,
                                    "[tx=${journal.txId}] Backup verification failed ($backupErr); retaining all data"
                                )
                                failed.add(journal.saveFolderName)
                                return@withLock
                            }

                            if (fileAccess.exists(targetDir) && !fileAccess.deleteFile(targetDir)) {
                                AppLogger.e(
                                    TAG,
                                    "[tx=${journal.txId}] Could not remove incomplete live target '${journal.saveFolderName}'; retaining backup"
                                )
                                failed.add(journal.saveFolderName)
                                return@withLock
                            }

                            if (!fileAccess.renameFile(prevDir, targetDir)) {
                                AppLogger.e(
                                    TAG,
                                    "[tx=${journal.txId}] Failed to rename backup back to '${journal.saveFolderName}'"
                                )
                                failed.add(journal.saveFolderName)
                                return@withLock
                            }

                            val restoredErr = verifyBackupMatchesJournal(fileAccess, targetDir, journal)
                            if (restoredErr != null) {
                                AppLogger.e(
                                    TAG,
                                    "[tx=${journal.txId}] Post-recovery verification failed ($restoredErr); retaining staging/journal"
                                )
                                failed.add(journal.saveFolderName)
                                return@withLock
                            }

                            if (fileAccess.exists(stageDir) && fileAccess.deleteFile(stageDir)) {
                                cleaned.add(stageDir.name)
                            }
                            fileAccess.deleteFile(jFile)
                            fileAccess.deleteFile(jBak)
                            restored.add(journal.saveFolderName)
                            AppLogger.w(
                                TAG,
                                "[tx=${journal.txId}] Recovered save '${journal.saveFolderName}' from verified backup"
                            )
                        } else if (!journal.backupExpected && !fileAccess.exists(targetDir)) {
                            // Fresh install transaction interrupted before swap; no prior save existed
                            if (fileAccess.exists(stageDir) && fileAccess.deleteFile(stageDir)) {
                                cleaned.add(stageDir.name)
                            }
                            fileAccess.deleteFile(jFile)
                            fileAccess.deleteFile(jBak)
                        } else {
                            // Ambiguous state (backup missing) -> retain everything
                            AppLogger.e(
                                TAG,
                                "[tx=${journal.txId}] Backup missing during ${journal.phase} recovery for '${journal.saveFolderName}'; retaining artifacts"
                            )
                            failed.add(journal.saveFolderName)
                        }
                    }
                }
            }
        }

        // 2. Backwards-compatible recovery for legacy unjournaled .junimo_prev_* directories
        // Only when no journal exists for that save AND target dir is absent (never blindly delete if both exist)
        val dirs = fileAccess.listDirectories(savesDir).orEmpty()
        val prevDirs = dirs
            .filter { it.startsWith(".") && it.contains(PREV_MARKER) && it !in handledDirs }
            .sortedDescending()
        for (prevName in prevDirs) {
            val saveName = prevName.removePrefix(".").substringBefore(PREV_MARKER)
            if (saveName.isBlank() || saveName in saveNamesWithJournals) continue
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
     * Fail-safe journaled transactional multi-file save replacement:
     * - Every phase transition MUST persist its self-checksummed journal before proceeding.
     * - Existing save snapshot failures abort BEFORE touching the live directory.
     * - Live directory is fully re-read and verified (file set, sizes, SHA-256) BEFORE COMMITTED is persisted.
     * - Old backup is deleted ONLY AFTER both live verification AND COMMITTED journal persistence succeed.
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
                backupExpected = false,
                backupHashes = emptyMap(),
                backupSizes = emptyMap(),
                phase = SaveTransactionPhase.PREPARING
            )

            suspend fun persistPhase(
                phase: SaveTransactionPhase,
                backupExpected: Boolean? = null,
                backupHashes: Map<String, String>? = null,
                backupSizes: Map<String, Int>? = null,
                error: String? = null
            ): Boolean {
                val next = journal.copy(
                    phase = phase,
                    backupExpected = backupExpected ?: journal.backupExpected,
                    backupHashes = backupHashes ?: journal.backupHashes,
                    backupSizes = backupSizes ?: journal.backupSizes,
                    lastError = error
                )
                val persisted = writeJournalSafely(fileAccess, savesRoot, next)
                if (persisted) {
                    journal = next
                }
                return persisted
            }

            suspend fun rollbackFromBackup(hadExisting: Boolean, reason: String): Boolean {
                persistPhase(SaveTransactionPhase.ROLLING_BACK, error = reason)
                if (!hadExisting) {
                    if (fileAccess.exists(targetDir)) fileAccess.deleteFile(targetDir)
                    if (fileAccess.exists(stagingDir)) fileAccess.deleteFile(stagingDir)
                    if (persistPhase(SaveTransactionPhase.ROLLED_BACK, error = reason)) {
                        fileAccess.deleteFile(journalFile)
                    }
                    return true
                }

                // Verify backup is intact BEFORE deleting any live target or attempting restore
                val backupErr = verifyBackupMatchesJournal(fileAccess, prevDir, journal)
                if (backupErr != null) {
                    persistPhase(
                        SaveTransactionPhase.RECOVERY_REQUIRED,
                        error = "Backup verification failed before rollback ($backupErr): $reason"
                    )
                    return false
                }

                if (fileAccess.exists(targetDir) && !fileAccess.deleteFile(targetDir)) {
                    persistPhase(SaveTransactionPhase.RECOVERY_REQUIRED, error = "Failed to remove bad target: $reason")
                    return false
                }
                if (!fileAccess.renameFile(prevDir, targetDir)) {
                    persistPhase(SaveTransactionPhase.RECOVERY_REQUIRED, error = "Rollback rename failed: $reason")
                    return false
                }

                val restoreErr = verifyBackupMatchesJournal(fileAccess, targetDir, journal)
                if (restoreErr != null) {
                    persistPhase(
                        SaveTransactionPhase.RECOVERY_REQUIRED,
                        error = "Post-rollback verification failed ($restoreErr): $reason"
                    )
                    return false
                }

                // Only delete staging & journal AFTER restored save is verified complete
                if (fileAccess.exists(stagingDir)) fileAccess.deleteFile(stagingDir)
                if (persistPhase(SaveTransactionPhase.ROLLED_BACK, error = reason)) {
                    fileAccess.deleteFile(journalFile)
                }
                AppLogger.w(TAG, "[tx=$txId] Verified rollback succeeded for '$saveFolderName'")
                return true
            }

            try {
                if (!fileAccess.mkdirs(savesRoot) && !fileAccess.exists(savesRoot)) {
                    AppLogger.e(TAG, "[tx=$txId] Saves root directory unavailable")
                    return@withLock false
                }

                // Fail-safe: refuse to begin if initial journal cannot be durably persisted
                if (!persistPhase(SaveTransactionPhase.PREPARING)) {
                    AppLogger.e(TAG, "[tx=$txId] Initial PREPARING journal persistence failed; aborting")
                    return@withLock false
                }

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

                if (!persistPhase(SaveTransactionPhase.STAGED)) {
                    AppLogger.e(TAG, "[tx=$txId] STAGED journal persistence failed; aborting before touching live save")
                    fileAccess.deleteFile(stagingDir)
                    fileAccess.deleteFile(journalFile)
                    return@withLock false
                }

                // Preserve recoverable copy of existing live save directory
                val hadExisting = fileAccess.exists(targetDir)
                if (hadExisting) {
                    // Snapshot existing live directory BEFORE any destructive move; abort on read failure!
                    val existingHashes: Map<String, String>
                    val existingSizes: Map<String, Int>
                    val backupExpected: Boolean
                    when (val snap = snapshotDirectory(fileAccess, targetDir)) {
                        is DirectorySnapshotResult.Failed -> {
                            AppLogger.e(
                                TAG,
                                "[tx=$txId] Existing save snapshot failed (${snap.reason}); aborting before moving live save"
                            )
                            fileAccess.deleteFile(stagingDir)
                            fileAccess.deleteFile(journalFile)
                            return@withLock false
                        }
                        DirectorySnapshotResult.EmptyDirectory -> {
                            existingHashes = emptyMap()
                            existingSizes = emptyMap()
                            backupExpected = false
                        }
                        is DirectorySnapshotResult.Success -> {
                            existingHashes = snap.hashes
                            existingSizes = snap.sizes
                            backupExpected = true
                        }
                    }

                    // Persist backup expectation in STAGED before moving live dir, so crash mid-move knows backup hashes
                    if (!persistPhase(
                            SaveTransactionPhase.STAGED,
                            backupExpected = backupExpected,
                            backupHashes = existingHashes,
                            backupSizes = existingSizes
                        )
                    ) {
                        AppLogger.e(TAG, "[tx=$txId] Failed to persist backup snapshot hashes; aborting safely")
                        fileAccess.deleteFile(stagingDir)
                        return@withLock false
                    }

                    if (!fileAccess.renameFile(targetDir, prevDir)) {
                        AppLogger.e(TAG, "[tx=$txId] Failed to move existing save '$saveFolderName' to backup")
                        fileAccess.deleteFile(stagingDir)
                        fileAccess.deleteFile(journalFile)
                        return@withLock false
                    }

                    if (!persistPhase(
                            SaveTransactionPhase.BACKED_UP,
                            backupExpected = backupExpected,
                            backupHashes = existingHashes,
                            backupSizes = existingSizes
                        )
                    ) {
                        AppLogger.e(TAG, "[tx=$txId] BACKED_UP journal persistence failed; rolling back live save")
                        rollbackFromBackup(hadExisting = true, reason = "BACKED_UP journal persistence failed")
                        return@withLock false
                    }
                }

                // Promote verified staging directory to live target
                if (!persistPhase(SaveTransactionPhase.REPLACING)) {
                    AppLogger.e(TAG, "[tx=$txId] REPLACING journal persistence failed; rolling back")
                    rollbackFromBackup(hadExisting, "REPLACING journal persistence failed")
                    return@withLock false
                }
                if (!fileAccess.renameFile(stagingDir, targetDir)) {
                    AppLogger.e(TAG, "[tx=$txId] Swap staging -> '$saveFolderName' failed; rolling back")
                    rollbackFromBackup(hadExisting, "Directory swap failed")
                    return@withLock false
                }

                // CRITICAL: Re-read and verify the LIVE target directory BEFORE committing or deleting backup!
                if (!persistPhase(SaveTransactionPhase.VERIFYING)) {
                    AppLogger.e(TAG, "[tx=$txId] VERIFYING journal persistence failed; rolling back")
                    rollbackFromBackup(hadExisting, "VERIFYING journal persistence failed")
                    return@withLock false
                }
                val liveErr = verifyDirectoryMatches(fileAccess, targetDir, expectedHashes, expectedSizes)
                if (liveErr != null) {
                    AppLogger.e(TAG, "[tx=$txId] Final live directory verification failed: $liveErr; rolling back")
                    rollbackFromBackup(hadExisting, "Final live verification failed: $liveErr")
                    return@withLock false
                }

                // Live target verified 100% complete -> MUST persist COMMITTED before deleting backup!
                if (!persistPhase(SaveTransactionPhase.COMMITTED)) {
                    AppLogger.e(
                        TAG,
                        "[tx=$txId] COMMITTED journal persistence failed; retaining backup and rolling back"
                    )
                    rollbackFromBackup(hadExisting, "COMMITTED journal persistence failed")
                    return@withLock false
                }

                // ONLY after both live verification AND durable COMMITTED journal succeed, delete old backup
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
