package com.sdvsync.mods

import android.content.Context
import com.sdvsync.cinderbox.CinderboxPaths
import com.sdvsync.logging.AppLogger
import com.sdvsync.mods.models.InstallResult
import com.sdvsync.mods.models.InstalledMod
import java.io.File
import java.nio.file.Files
import java.util.UUID

/**
 * Manages local mod files in the Mods/ directory.
 * Uses direct java.io.File access (Mods/ is on shared storage, not inside /Android/data/).
 */
class ModFileManager(
    private val parser: ModManifestParser,
    private val modsDir: File = File(CinderboxPaths.MODS_DIR),
    private val cacheDirProvider: () -> File
) {
    constructor(
        context: Context,
        parser: ModManifestParser,
        modsDir: File = File(CinderboxPaths.MODS_DIR)
    ) : this(parser = parser, modsDir = modsDir, cacheDirProvider = { context.cacheDir })
    companion object {
        private const val TAG = "ModFileManager"
        private const val DISABLED_SUFFIX = ".disabled"
    }

    fun isModsDirAccessible(): Boolean = modsDir.exists() && modsDir.isDirectory && modsDir.canRead()

    /**
     * Scan the Mods/ directory (including nested mod-pack folders like Stardew Valley Expanded)
     * and parse all installed mods.
     */
    fun listInstalledMods(): List<InstalledMod> {
        if (!modsDir.exists()) return emptyList()

        val found = mutableListOf<InstalledMod>()
        scanDirectory(modsDir, parentDisabled = false, results = found)
        return found.sortedBy { it.manifest.name.lowercase() }
    }

    private fun scanDirectory(dir: File, parentDisabled: Boolean, results: MutableList<InstalledMod>) {
        val children = dir.listFiles()?.filter { it.isDirectory } ?: return
        for (folder in children) {
            if (folder.name.startsWith(".install-") || folder.name.startsWith(".backup-")) {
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

    /**
     * Install a mod from a .zip, .7z, or .rar archive file.
     * Handles single-mod, nested-folder, and multi-mod archives.
     */
    fun installFromZip(zipFile: File): InstallResult = installFromArchive(zipFile)

    fun installFromArchive(archiveFile: File): InstallResult {
        val tempDir = Files.createTempDirectory(cacheDirProvider().toPath(), "mod_extract_").toFile()
        try {
            // Extract archive to temp directory
            tempDir.mkdirs()
            ModArchiveExtractor.extract(archiveFile, tempDir)

            // Find all manifest.json files
            val manifests = tempDir.walk()
                .filter { it.name.equals("manifest.json", ignoreCase = true) && it.isFile }
                .toList()

            if (manifests.isEmpty()) {
                return InstallResult.Error("No manifest.json found in archive")
            }

            val installed = mutableListOf<InstalledMod>()

            for (manifestFile in manifests) {
                val modFolder = manifestFile.parentFile ?: continue
                val manifest = parser.parse(manifestFile.readText()) ?: continue

                // Determine the target folder name
                val targetName = modFolder.name.takeIf { it != tempDir.name }
                    ?: manifest.name.replace(Regex("[^a-zA-Z0-9._\\- ]"), "")

                require(targetName.isNotBlank() && targetName != "." && targetName != "..") {
                    "Invalid mod folder name"
                }
                val existing = listInstalledMods().firstOrNull { it.manifest.uniqueID == manifest.uniqueID }
                val targetDir = existing?.let { File(it.folderPath) } ?: File(modsDir, targetName)
                check(!targetDir.exists() || existing != null) { "A different mod already uses $targetName" }
                Files.createDirectories(modsDir.toPath())
                val staged = Files.createTempDirectory(modsDir.toPath(), ".install-").toFile()
                val previous = File(modsDir, ".backup-${UUID.randomUUID()}")
                try {
                    check(modFolder.copyRecursively(staged, overwrite = true)) { "Could not stage mod files" }
                    val config = File(targetDir, "config.json")
                    if (config.isFile) config.copyTo(File(staged, "config.json"), overwrite = true)
                    if (targetDir.exists()) Files.move(targetDir.toPath(), previous.toPath())
                    try {
                        Files.move(staged.toPath(), targetDir.toPath())
                    } catch (e: Exception) {
                        if (previous.exists()) Files.move(previous.toPath(), targetDir.toPath())
                        throw e
                    }
                    previous.deleteRecursively()
                } finally {
                    staged.deleteRecursively()
                }

                parseMod(targetDir)?.let { installed.add(it) }
                AppLogger.d(TAG, "Installed mod: ${manifest.name} to ${targetDir.name}")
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
