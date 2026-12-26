package com.sdvsync.cache

import com.sdvsync.logging.AppLogger
import java.io.File
import java.util.Locale

/**
 * Manages application cache sizing and safe cleanup of temporary files
 * (exported diagnostic logs, image cache, APK/mod download staging files).
 */
object AppCacheManager {

    private const val TAG = "AppCacheManager"
    const val COIL_IMAGE_CACHE_DIR = "coil_image_cache"
    const val SHARED_LOGS_DIR = "shared_logs"
    private const val DEFAULT_MAX_TEMP_AGE_MS = 24L * 60 * 60 * 1000

    private val STALE_TEMP_DIRS = setOf(
        SHARED_LOGS_DIR,
        "mod_downloads",
        "mod_temp",
        "apk_updates"
    )

    fun calculateCacheSizeBytes(cacheDir: File): Long {
        if (!cacheDir.exists()) return 0L
        return directorySizeBytes(cacheDir)
    }

    /**
     * Deletes expired temporary files on app startup without wiping the active image cache.
     * Returns total bytes reclaimed.
     */
    fun cleanupStaleTempFiles(
        cacheDir: File,
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = DEFAULT_MAX_TEMP_AGE_MS
    ): Long {
        if (!cacheDir.exists()) return 0L
        val cutoff = nowMs - maxAgeMs
        var freed = 0L

        for (dirName in STALE_TEMP_DIRS) {
            val dir = File(cacheDir, dirName)
            if (dir.exists() && dir.isDirectory) {
                freed += deleteExpiredChildren(dir, cutoff)
            }
        }

        // Also clean expired loose temporary files directly under cacheDir
        cacheDir.listFiles()?.forEach { child ->
            val isTempArtifact = child.name.endsWith(".tmp") || child.name.endsWith(".apk")
            if (child.isFile && child.lastModified() < cutoff && isTempArtifact) {
                val len = child.length()
                if (child.delete()) {
                    freed += len
                }
            }
        }

        if (freed > 0L) {
            AppLogger.d(TAG, "Cleaned up ${formatByteSize(freed)} of stale temporary cache files")
        }
        return freed
    }

    /**
     * Clears all files and subdirectories inside [cacheDir] while preserving [cacheDir] itself.
     * Returns total bytes reclaimed.
     */
    fun clearAllCache(cacheDir: File): Long {
        if (!cacheDir.exists()) return 0L
        var freed = 0L
        cacheDir.listFiles()?.forEach { child ->
            val size = directorySizeBytes(child)
            if (child.deleteRecursively()) {
                freed += size
            }
        }
        AppLogger.i(TAG, "Cleared application cache (${formatByteSize(freed)})")
        return freed
    }

    fun formatByteSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }

    private fun directorySizeBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        var total = 0L
        file.listFiles()?.forEach { child ->
            total += directorySizeBytes(child)
        }
        return total
    }

    private fun deleteExpiredChildren(dir: File, cutoffMs: Long): Long {
        var freed = 0L
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                freed += deleteExpiredChildren(child, cutoffMs)
                if (child.listFiles().isNullOrEmpty() && child.lastModified() < cutoffMs) {
                    child.delete()
                }
            } else if (child.lastModified() < cutoffMs) {
                val len = child.length()
                if (child.delete()) {
                    freed += len
                }
            }
        }
        return freed
    }
}
