package com.sdvsync.mods

import android.content.Context
import com.sdvsync.cinderbox.CinderboxPaths
import com.sdvsync.logging.AppLogger
import com.sdvsync.mods.models.InstallResult
import com.sdvsync.mods.models.InstalledMod
import com.sdvsync.mods.models.ModManifest
import java.io.File
import java.nio.file.Files
import java.util.UUID

enum class ModInstallMode {
    NEW_INSTALL,
    UPGRADE,
    DOWNGRADE,
    OVERWRITE,
    UNIQUE_ID_CONFLICT
}

/**
 * Manages local mod files in the Mods/ directory with transactional directory replacement.
 * Existing mods are never deleted before the new mod is staged, verified, and live-verified.
 */
class ModFileManager(
    private val parser: ModManifestParser,
    private val modsDir: File = File(CinderboxPaths.MODS_DIR),
    private val cacheDirProvider: () -> File
) {
    internal var moveDirectory: (File, File) -> Boolean = { from, to ->
        runCatching {
            Files.move(from.toPath(), to.toPath())
            true
        }.getOrDefault(false)
    }

    constructor(
        context: Context,
        parser: ModManifestParser,
        modsDir: File = File(CinderboxPaths.MODS_DIR)
    ) : this(parser = parser, modsDir = modsDir, cacheDirProvider = { context.cacheDir })

    companion object {
        private const val TAG = "ModFileManager"
        private const val DISABLED_SUFFIX = ".disabled"
        internal const val INSTALL_STAGE_PREFIX = ".install-"
        internal const val BACKUP_PREFIX = ".backup-"
        internal const val BACKUP_SEP = "__junimo__"
    }

    fun isModsDirAccessible(): Boolean = modsDir.exists() && modsDir.isDirectory && modsDir.canRead()

    internal fun classifyInstallMode(
        incoming: ModManifest,
        existingByUniqueId: InstalledMod?,
        existingAtTargetFolder: InstalledMod?
    ): ModInstallMode {
        if (existingAtTargetFolder != null &&
            !existingAtTargetFolder.manifest.uniqueID.equals(incoming.uniqueID, ignoreCase = true)
        ) {
            return ModInstallMode.UNIQUE_ID_CONFLICT
        }
        if (existingByUniqueId == null) return ModInstallMode.NEW_INSTALL
        val cmp = compareModVersions(incoming.version, existingByUniqueId.manifest.version)
        return when {
            cmp == null || cmp == 0 -> ModInstallMode.OVERWRITE
            cmp > 0 -> ModInstallMode.UPGRADE
            else -> ModInstallMode.DOWNGRADE
        }
    }

    /**
     * Recover any interrupted mod replacement transactions left behind after a crash.
     * Restores `.backup-<folderName>__junimo__<uuid>` if `<folderName>` is missing,
     * and cleans up orphaned `.install-*` staging directories.
     */
    fun recoverIncompleteModInstalls(): List<String> {
        if (!modsDir.exists() || !modsDir.isDirectory) return emptyList()
        val restored = mutableListOf<String>()
        val children = modsDir.listFiles()?.filter { it.isDirectory }.orEmpty()

        for (dir in children) {
            if (dir.name.startsWith(BACKUP_PREFIX) && dir.name.contains(BACKUP_SEP)) {
                val origName = dir.name.removePrefix(BACKUP_PREFIX).substringBefore(BACKUP_SEP)
                if (origName.isBlank()) continue
                val target = File(modsDir, origName)
                if (!target.exists()) {
                    if (moveDirectory(dir, target)) {
                        AppLogger.w(TAG, "Recovered interrupted mod '$origName' from ${dir.name}")
                        restored.add(origName)
                    }
                }
            } else if (dir.name.startsWith(INSTALL_STAGE_PREFIX)) {
                dir.deleteRecursively()
            }
        }
        return restored
    }

    /**
     * Scan the Mods/ directory (including nested mod-pack folders like Stardew Valley Expanded)
     * and parse all installed mods.
     */
    fun listInstalledMods(): List<InstalledMod> {
        if (!modsDir.exists()) return emptyList()
        recoverIncompleteModInstalls()

        val found = mutableListOf<InstalledMod>()
        scanDirectory(modsDir, parentDisabled = false, results = found)
        return found.sortedBy { it.manifest.name.lowercase() }
    }

    private fun scanDirectory(dir: File, parentDisabled: Boolean, results: MutableList<InstalledMod>) {
        val children = dir.listFiles()?.filter { it.isDirectory } ?: return
        for (folder in children) {
            if (folder.name.startsWith(INSTALL_STAGE_PREFIX) || folder.name.startsWith(BACKUP_PREFIX)) {
                continue
            }

            val normalized = if (folder.name.endsWith(DISABLED_SUFFIX) &&
                !folder.name.startsWith(".") &&
                File(folder, "manifest.json").isFile
            ) {
                val target = File(dir, ".${folder.name.removeSuffix(DISABLED_SUFFIX)}")
                if (!target.exists() && folder.renameTo(target)) target else folder
            } else {
                folder
            }

            val isFolderDisabled = parentDisabled || normalized.name.startsWith(".")
            val manifestFile = File(normalized, "manifest.json")
            if (manifestFile.isFile) {
                parseMod(normalized, enabled = !isFolderDisabled)?.let { results.add(it) }
            } else {
                scanDirectory(normalized, parentDisabled = isFolderDisabled, results = results)
            }
        }
    }

    private fun parseMod(folder: File, enabled: Boolean = !folder.name.startsWith(".")): InstalledMod? {
        val manifestFile = File(folder, "manifest.json")
        if (!manifestFile.exists()) return null

        val manifest = try {
            parser.parse(manifestFile.readText())
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to read manifest in ${folder.name}", e)
            null
        } ?: return null

        val folderSize = folder.walk().filter { it.isFile }.sumOf { it.length() }
        val relativeFolderName = folder.relativeTo(modsDir).path.replace(File.separatorChar, '/')

        return InstalledMod(
            manifest = manifest,
            folderName = relativeFolderName,
            folderPath = folder.absolutePath,
            enabled = enabled,
            installedAt = manifestFile.lastModified(),
            fileSize = folderSize
        )
    }

    fun enableMod(folderName: String): Boolean {
        val file = File(modsDir, folderName)
        if (!file.name.startsWith(".")) return true
        val target = File(file.parentFile ?: modsDir, file.name.removePrefix("."))
        return renameModFile(file, target)
    }

    fun disableMod(folderName: String): Boolean {
        val file = File(modsDir, folderName)
        if (file.name.startsWith(".")) return true
        // SMAPI only skips folders whose names start with a dot.
        val target = File(file.parentFile ?: modsDir, ".${file.name}")
        return renameModFile(file, target)
    }

    private fun renameModFile(from: File, to: File): Boolean {
        if (to.exists()) return false
        return from.renameTo(to)
    }

    /**
     * Remove a mod by recursively deleting its folder.
     */
    fun removeMod(folderName: String): Boolean {
        val folder = File(modsDir, folderName)
        if (!folder.exists()) return true
        return folder.deleteRecursively().also {
            AppLogger.d(TAG, "Remove mod: $folderName: $it")
        }
    }

    private fun verifyModDirectoryIntegrity(dir: File, expectedManifest: ModManifest, expectedFileCount: Int): String? {
        if (!dir.isDirectory) return "Target mod directory does not exist"
        val manifestFile = File(dir, "manifest.json")
        if (!manifestFile.isFile) return "manifest.json missing in installed mod directory"
        val parsed = runCatching { parser.parse(manifestFile.readText()) }.getOrNull()
            ?: return "manifest.json is unreadable or invalid"
        if (!parsed.uniqueID.equals(expectedManifest.uniqueID, ignoreCase = true)) {
            return "Installed UniqueID mismatch: expected ${expectedManifest.uniqueID}, got ${parsed.uniqueID}"
        }
        val entryDll = expectedManifest.entryDll?.trim()
        if (!entryDll.isNullOrEmpty() && !File(dir, entryDll).isFile) {
            return "Required EntryDll '$entryDll' is missing"
        }
        val actualCount = dir.walk().filter { it.isFile }.count()
        if (actualCount < expectedFileCount) {
            return "Installed file count mismatch (expected >= $expectedFileCount, actual=$actualCount)"
        }
        return null
    }

    /**
     * Install a mod from a .zip, .7z, or .rar archive file using a transactional directory swap.
     */
    fun installFromZip(zipFile: File): InstallResult = installFromArchive(zipFile)

    fun installFromArchive(archiveFile: File): InstallResult {
        val tempDir = Files.createTempDirectory(cacheDirProvider().toPath(), "mod_extract_").toFile()
        try {
            tempDir.mkdirs()
            ModArchiveExtractor.extract(archiveFile, tempDir)

            val manifests = tempDir.walk()
                .filter { it.name.equals("manifest.json", ignoreCase = true) && it.isFile }
                .toList()

            if (manifests.isEmpty()) {
                return InstallResult.Error("No manifest.json found in archive")
            }

            val installed = mutableListOf<InstalledMod>()

            for (manifestFile in manifests) {
                val modFolder = manifestFile.parentFile ?: continue
                val manifest = parser.parse(manifestFile.readText())
                    ?: return InstallResult.Error("Invalid manifest.json in ${modFolder.name}")
                if (manifest.uniqueID.isBlank()) {
                    return InstallResult.Error("manifest.json is missing UniqueID in ${modFolder.name}")
                }
                val entryDll = manifest.entryDll?.trim()
                if (!entryDll.isNullOrEmpty() && !File(modFolder, entryDll).isFile) {
                    return InstallResult.Error("Mod '${manifest.name}' is missing required EntryDll '$entryDll'")
                }

                val targetName = modFolder.name.takeIf { it != tempDir.name }
                    ?: manifest.name.replace(Regex("[^a-zA-Z0-9._\\- ]"), "")

                require(targetName.isNotBlank() && targetName != "." && targetName != "..") {
                    "Invalid mod folder name"
                }

                val currentMods = listInstalledMods()
                val existingById = currentMods.firstOrNull {
                    it.manifest.uniqueID.equals(manifest.uniqueID, ignoreCase = true)
                }
                val targetDir = existingById?.let { File(it.folderPath) } ?: File(modsDir, targetName)
                val existingAtTarget = if (targetDir.exists()) parseMod(targetDir) else null

                val mode = classifyInstallMode(manifest, existingById, existingAtTarget)
                if (mode == ModInstallMode.UNIQUE_ID_CONFLICT ||
                    (targetDir.exists() && existingById == null)
                ) {
                    return InstallResult.Error(
                        "Directory conflict: '$targetName' is already used by a different mod"
                    )
                }

                Files.createDirectories(modsDir.toPath())
                val txId = UUID.randomUUID().toString().take(8)
                val staged = Files.createTempDirectory(modsDir.toPath(), INSTALL_STAGE_PREFIX).toFile()
                val backupDir = File(modsDir, "$BACKUP_PREFIX${targetDir.name}$BACKUP_SEP$txId")

                try {
                    check(modFolder.copyRecursively(staged, overwrite = true)) { "Could not stage mod files" }
                    val existingConfig = File(targetDir, "config.json")
                    if (existingConfig.isFile) {
                        existingConfig.copyTo(File(staged, "config.json"), overwrite = true)
                    }
                    val stagedFileCount = staged.walk().filter { it.isFile }.count()
                    val stageErr = verifyModDirectoryIntegrity(staged, manifest, stagedFileCount)
                    if (stageErr != null) {
                        return InstallResult.Error("Staged mod validation failed: $stageErr")
                    }

                    val hadExisting = targetDir.exists()
                    if (hadExisting && !moveDirectory(targetDir, backupDir)) {
                        return InstallResult.Error("Could not back up existing mod '${targetDir.name}'")
                    }

                    val swapped = moveDirectory(staged, targetDir)
                    val liveErr = if (swapped) {
                        verifyModDirectoryIntegrity(targetDir, manifest, stagedFileCount)
                    } else {
                        "Directory swap failed for '${targetDir.name}'"
                    }

                    if (!swapped || liveErr != null) {
                        AppLogger.e(TAG, "[mod-tx=$txId] Install failed ($liveErr); rolling back")
                        if (targetDir.exists()) targetDir.deleteRecursively()
                        if (hadExisting && backupDir.exists()) {
                            val restored = moveDirectory(backupDir, targetDir)
                            if (!restored) {
                                AppLogger.e(
                                    TAG,
                                    "[mod-tx=$txId] CRITICAL: Failed to restore mod backup ${backupDir.name}; retaining backup"
                                )
                            }
                        }
                        return InstallResult.Error("Mod install failed and rolled back: $liveErr")
                    }

                    // Live mod verified complete -> safe to remove backup
                    if (hadExisting && backupDir.exists()) {
                        backupDir.deleteRecursively()
                    }
                } finally {
                    if (staged.exists()) staged.deleteRecursively()
                }

                parseMod(targetDir)?.let { installed.add(it) }
                AppLogger.i(TAG, "Installed mod (${mode.name}): ${manifest.name} -> ${targetDir.name}")
            }

            return if (installed.isEmpty()) {
                InstallResult.Error("Failed to install any mods from archive")
            } else {
                InstallResult.Success(installed)
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to install from archive", e)
            return InstallResult.Error(e.message ?: "Unknown error")
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
