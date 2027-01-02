package com.sdvsync.saves

import android.content.Context
import android.os.Build
import com.sdvsync.logging.AppLogger
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import org.json.JSONObject

enum class SnapshotOperationType {
    PRE_PULL,
    PRE_PUSH,
    MANUAL,
    CONFLICT_COPY,
    RESTORE_GUARD
}

data class SaveSnapshotMetadata(
    val snapshotId: String,
    val saveFolderName: String,
    val createdAtIso: String,
    val combinedSha256: String,
    val totalBytes: Long,
    val fileCount: Int,
    val deviceModel: String,
    val operationType: SnapshotOperationType,
    val parentSnapshotId: String? = null
)

internal fun computeCombinedSaveHash(fileHashes: Map<String, String>): String {
    if (fileHashes.isEmpty()) return ""
    val canonical = fileHashes.entries
        .sortedBy { it.key }
        .joinToString("\n") { "${it.key}=${it.value}" }
    return SaveIntegrityUtil.sha256Hex(canonical.toByteArray(Charsets.UTF_8))
}

internal fun restoreBackupAtomically(backupDir: File, targetDir: File): Boolean {
    if (!backupDir.exists() || !backupDir.isDirectory) return false
    val integrity = SaveIntegrityUtil.verifyBackupDirectory(backupDir)
    if (!integrity.valid) {
        AppLogger.e(
            "BackupManager",
            "Refusing to restore backup ${backupDir.name}: SHA-256 verification failed (${integrity.mismatches.joinToString()})"
        )
        return false
    }
    val sourceFiles = backupDir.listFiles()
        ?.filter {
            it.isFile &&
                it.name != SaveIntegrityUtil.MANIFEST_FILENAME &&
                it.name != SaveBackupManager.SNAPSHOT_META_FILENAME
        }
        .orEmpty()
    if (sourceFiles.isEmpty()) return false

    val parentDir = targetDir.parentFile ?: return false
    Files.createDirectories(parentDir.toPath())

    val stagingDir = Files.createTempDirectory(parentDir.toPath(), ".restore-stage-").toFile()
    val previousDir = File(parentDir, ".restore-prev-${UUID.randomUUID()}")

    return try {
        for (file in sourceFiles) {
            file.copyTo(File(stagingDir, file.name), overwrite = true)
        }

        val hadTarget = targetDir.exists()
        if (hadTarget) {
            Files.move(targetDir.toPath(), previousDir.toPath())
        }
        try {
            Files.move(stagingDir.toPath(), targetDir.toPath())
        } catch (e: Exception) {
            if (hadTarget && previousDir.exists()) {
                runCatching { Files.move(previousDir.toPath(), targetDir.toPath()) }
            }
            throw e
        }
        if (previousDir.exists()) {
            previousDir.deleteRecursively()
        }
        true
    } catch (e: Exception) {
        AppLogger.e("BackupManager", "Atomic backup restore failed for ${targetDir.name}", e)
        false
    } finally {
        if (stagingDir.exists()) {
            stagingDir.deleteRecursively()
        }
    }
}

class SaveBackupManager(private val context: Context) {

    companion object {
        private const val TAG = "BackupManager"
        const val DEFAULT_MAX_BACKUPS = 7
        const val MIN_MAX_BACKUPS = 1
        const val MAX_MAX_BACKUPS = 20
        private const val PREF_NAME = "backup_prefs"
        private const val KEY_MAX_BACKUPS = "max_backups"
        private const val KEY_BASELINE_PREFIX = "sync_baseline_"
        const val SNAPSHOT_META_FILENAME = ".junimo_snapshot.json"
        private val DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSSSSSSSS")
    }

    var maxBackups: Int = DEFAULT_MAX_BACKUPS
        private set

    init {
        maxBackups = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_MAX_BACKUPS, DEFAULT_MAX_BACKUPS)
    }

    private val backupRoot: File
        get() = File(context.filesDir, "backups").also { it.mkdirs() }

    /**
     * Update the max backup count and immediately prune all save folders.
     */
    fun setMaxBackupsAndPrune(count: Int) {
        maxBackups = count.coerceIn(MIN_MAX_BACKUPS, MAX_MAX_BACKUPS)
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_MAX_BACKUPS, maxBackups).apply()
        pruneAllSaves()
    }

    /**
     * Prune backups across all save folders to the current maxBackups limit.
     */
    fun pruneAllSaves() {
        backupRoot.listFiles()?.filter { it.isDirectory }?.forEach { saveDir ->
            pruneBackups(saveDir.name)
        }
    }

    /**
     * Create a backup of a local save folder.
     * Returns the backup directory path.
     */
    fun backupSave(saveDir: File, operationType: SnapshotOperationType = SnapshotOperationType.MANUAL): File? {
        if (!saveDir.exists() || !saveDir.isDirectory) return null

        AppLogger.d(TAG, "backupSave: starting backup of ${saveDir.name} ($operationType)")
        val parentId = listSnapshots(saveDir.name).firstOrNull()?.snapshotId
        val backupDir = createBackupDirectory(saveDir.name)

        try {
            val hashes = linkedMapOf<String, String>()
            var totalBytes = 0L
            saveDir.listFiles()?.forEach { file ->
                if (file.isFile &&
                    file.name != SaveIntegrityUtil.MANIFEST_FILENAME &&
                    file.name != SNAPSHOT_META_FILENAME
                ) {
                    val dest = File(backupDir, file.name)
                    file.copyTo(dest, overwrite = true)
                    hashes[file.name] = SaveIntegrityUtil.sha256Hex(dest)
                    totalBytes += dest.length()
                }
            }
            SaveIntegrityUtil.writeManifest(backupDir, hashes)
            writeSnapshotMetadata(
                backupDir = backupDir,
                saveFolderName = saveDir.name,
                hashes = hashes,
                totalBytes = totalBytes,
                operationType = operationType,
                parentSnapshotId = parentId
            )
        } catch (e: Exception) {
            AppLogger.e(TAG, "backupSave: failed for ${saveDir.name}", e)
            backupDir.deleteRecursively()
            throw e
        }

        pruneBackups(saveDir.name)
        AppLogger.d(TAG, "backupSave: completed at ${backupDir.absolutePath}")
        return backupDir
    }

    /**
     * Create a backup from in-memory save data.
     * Cleans up partial writes on failure.
     */
    fun backupSaveData(
        saveFolderName: String,
        files: Map<String, ByteArray>,
        operationType: SnapshotOperationType = SnapshotOperationType.MANUAL
    ): File {
        AppLogger.d(TAG, "backupSaveData: starting backup of $saveFolderName (${files.size} files, $operationType)")
        require(files.isNotEmpty()) { "Cannot back up an empty save" }
        val parentId = listSnapshots(saveFolderName).firstOrNull()?.snapshotId
        val backupDir = createBackupDirectory(saveFolderName)

        try {
            val hashes = linkedMapOf<String, String>()
            var totalBytes = 0L
            for ((filename, data) in files) {
                File(backupDir, filename).writeBytes(data)
                hashes[filename] = SaveIntegrityUtil.sha256Hex(data)
                totalBytes += data.size
            }
            SaveIntegrityUtil.writeManifest(backupDir, hashes)
            writeSnapshotMetadata(
                backupDir = backupDir,
                saveFolderName = saveFolderName,
                hashes = hashes,
                totalBytes = totalBytes,
                operationType = operationType,
                parentSnapshotId = parentId
            )
        } catch (e: Exception) {
            AppLogger.e(TAG, "backupSaveData: failed for $saveFolderName", e)
            backupDir.deleteRecursively()
            throw e
        }

        pruneBackups(saveFolderName)
        AppLogger.d(TAG, "backupSaveData: completed at ${backupDir.absolutePath}")
        return backupDir
    }

    fun listSnapshots(saveFolderName: String): List<SaveSnapshotMetadata> = listBackups(saveFolderName).mapNotNull {
        readSnapshotMetadata(it)
    }

    fun getSyncBaselineHash(saveFolderName: String): String? = context.getSharedPreferences(
        PREF_NAME,
        Context.MODE_PRIVATE
    ).getString(KEY_BASELINE_PREFIX + saveFolderName, null)

    fun saveSyncBaselineHash(saveFolderName: String, combinedHash: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_BASELINE_PREFIX + saveFolderName, combinedHash).apply()
    }

    private fun writeSnapshotMetadata(
        backupDir: File,
        saveFolderName: String,
        hashes: Map<String, String>,
        totalBytes: Long,
        operationType: SnapshotOperationType,
        parentSnapshotId: String?
    ) {
        val device = runCatching { "${Build.MANUFACTURER} ${Build.MODEL}".trim() }.getOrDefault("Android")
        val json = JSONObject().apply {
            put("snapshotId", backupDir.name)
            put("saveFolderName", saveFolderName)
            put("createdAtIso", Instant.now().toString())
            put("combinedSha256", computeCombinedSaveHash(hashes))
            put("totalBytes", totalBytes)
            put("fileCount", hashes.size)
            put("deviceModel", device.ifBlank { "Android" })
            put("operationType", operationType.name)
            if (parentSnapshotId != null) put("parentSnapshotId", parentSnapshotId)
        }
        File(backupDir, SNAPSHOT_META_FILENAME).writeText(json.toString(2), Charsets.UTF_8)
    }

    private fun readSnapshotMetadata(backupDir: File): SaveSnapshotMetadata? {
        val metaFile = File(backupDir, SNAPSHOT_META_FILENAME)
        if (!metaFile.isFile) return null
        return runCatching {
            val obj = JSONObject(metaFile.readText(Charsets.UTF_8))
            val op = runCatching {
                SnapshotOperationType.valueOf(obj.optString("operationType", "MANUAL"))
            }.getOrDefault(SnapshotOperationType.MANUAL)
            SaveSnapshotMetadata(
                snapshotId = obj.optString("snapshotId", backupDir.name),
                saveFolderName = obj.optString("saveFolderName", backupDir.parentFile?.name.orEmpty()),
                createdAtIso = obj.optString("createdAtIso", ""),
                combinedSha256 = obj.optString("combinedSha256", ""),
                totalBytes = obj.optLong("totalBytes", 0L),
                fileCount = obj.optInt("fileCount", 0),
                deviceModel = obj.optString("deviceModel", "Android"),
                operationType = op,
                parentSnapshotId = obj.optString("parentSnapshotId", "").takeIf { it.isNotBlank() }
            )
        }.getOrNull()
    }

    private fun createBackupDirectory(saveFolderName: String): File {
        val directory = File(backupRoot, saveFolderName)
        Files.createDirectories(directory.toPath())
        val timestamp = LocalDateTime.now().format(DATE_FORMAT)
        return Files.createTempDirectory(directory.toPath(), "$timestamp-").toFile()
    }

    /**
     * List available backups for a save, newest first.
     */
    fun listBackups(saveFolderName: String): List<File> {
        val saveBackupDir = File(backupRoot, saveFolderName)
        if (!saveBackupDir.exists()) return emptyList()

        return saveBackupDir.listFiles()
            ?.filter { it.isDirectory }
            ?.sortedByDescending { it.name }
            ?: emptyList()
    }

    /**
     * Restore a backup to a target directory atomically with rollback on failure.
     */
    fun restoreBackup(backupDir: File, targetDir: File): Boolean = restoreBackupAtomically(backupDir, targetDir)

    private fun pruneBackups(saveFolderName: String) {
        val backups = listBackups(saveFolderName)
        if (backups.size > maxBackups) {
            val toPrune = backups.drop(maxBackups)
            AppLogger.d(TAG, "pruneBackups($saveFolderName): removing ${toPrune.size} old backups")
            toPrune.forEach { dir -> dir.deleteRecursively() }
        }
    }
}
