package com.sdvsync.runtime

import android.content.Context
import com.sdvsync.cinderbox.CinderboxPaths
import com.sdvsync.logging.AppLogger
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LegacyImportSummary(
    val importedSaves: Int,
    val skippedSaves: Int,
    val importedMods: Int,
    val skippedMods: Int
)

/**
 * Safely copies saves and mods from legacy Cinderbox directories
 * (`/storage/emulated/0/StardewValley/...`) into the unified Junimo Box
 * embedded storage (`/Android/data/com.sdvsync.plus/files/`).
 *
 * Strictly read-only on source directories: never modifies or deletes legacy files.
 */
object LegacyCinderboxImporter {
    private const val TAG = "LegacyCinderboxImporter"

    suspend fun importLegacySavesAndMods(context: Context): LegacyImportSummary = withContext(Dispatchers.IO) {
        val targetSavesDir = JunimoHostBridge.savesDir(context)
            ?: throw IllegalStateException("无法定位工坊内置存档目录")
        val targetModsDir = JunimoHostBridge.modsDir(context)
            ?: throw IllegalStateException("无法定位工坊内置模组目录")

        targetSavesDir.mkdirs()
        targetModsDir.mkdirs()

        var importedSaves = 0
        var skippedSaves = 0
        val saveSources = listOf(
            File(CinderboxPaths.SAVES_DIR),
            File(CinderboxPaths.LEGACY_SAVES_DIR)
        ).filter { it.isDirectory && it.canRead() }

        for (srcRoot in saveSources) {
            srcRoot.listFiles()?.filter { it.isDirectory && File(it, "SaveGameInfo").isFile }?.forEach { saveDir ->
                val dest = File(targetSavesDir, saveDir.name)
                if (dest.exists()) {
                    skippedSaves++
                } else if (copyDirSafe(saveDir, dest)) {
                    importedSaves++
                }
            }
        }

        var importedMods = 0
        var skippedMods = 0
        val modSources = listOf(
            File(CinderboxPaths.MODS_DIR),
            File(CinderboxPaths.LEGACY_MODS_DIR)
        ).filter { it.isDirectory && it.canRead() }

        for (srcRoot in modSources) {
            srcRoot.listFiles()?.filter { it.isDirectory }?.forEach { modDir ->
                val dest = File(targetModsDir, modDir.name)
                if (dest.exists()) {
                    skippedMods++
                } else if (copyDirSafe(modDir, dest)) {
                    importedMods++
                }
            }
        }

        LegacyImportSummary(
            importedSaves = importedSaves,
            skippedSaves = skippedSaves,
            importedMods = importedMods,
            skippedMods = skippedMods
        )
    }

    private fun copyDirSafe(src: File, dst: File): Boolean = try {
        src.copyRecursively(dst, overwrite = false)
    } catch (e: Exception) {
        AppLogger.w(TAG, "Failed to copy ${src.name}", e)
        dst.deleteRecursively()
        false
    }
}
