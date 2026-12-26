package com.sdvsync.cache

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCacheManagerTest {

    @Test
    fun `cleanupStaleTempFiles deletes expired temp files while preserving fresh files and image cache`() {
        val cacheDir = Files.createTempDirectory("app_cache_test_").toFile()
        try {
            val now = 1_000_000_000L
            val maxAge = 60_000L

            val sharedLogs = File(cacheDir, AppCacheManager.SHARED_LOGS_DIR).apply { mkdirs() }
            val oldLog = File(sharedLogs, "sdvsync-diagnostic-old.log").apply {
                writeText("old log content")
                setLastModified(now - maxAge - 10_000L)
            }
            val freshLog = File(sharedLogs, "sdvsync-diagnostic-new.log").apply {
                writeText("fresh log")
                setLastModified(now - 5_000L)
            }

            val imageCache = File(cacheDir, AppCacheManager.COIL_IMAGE_CACHE_DIR).apply { mkdirs() }
            val cachedImg = File(imageCache, "banner.bin").apply {
                writeBytes(ByteArray(2048))
                setLastModified(now - maxAge - 100_000L)
            }

            val oldApk = File(cacheDir, "update.apk").apply {
                writeBytes(ByteArray(512))
                setLastModified(now - maxAge - 10_000L)
            }

            val freed = AppCacheManager.cleanupStaleTempFiles(cacheDir, nowMs = now, maxAgeMs = maxAge)

            assertFalse(oldLog.exists())
            assertFalse(oldApk.exists())
            assertTrue(freshLog.exists())
            assertTrue(cachedImg.exists())
            assertTrue(freed >= 512L)
        } finally {
            cacheDir.deleteRecursively()
        }
    }

    @Test
    fun `clearAllCache wipes cache contents while keeping root directory`() {
        val cacheDir = Files.createTempDirectory("app_cache_clear_").toFile()
        try {
            val sub = File(cacheDir, AppCacheManager.COIL_IMAGE_CACHE_DIR).apply { mkdirs() }
            File(sub, "img1.bin").writeBytes(ByteArray(1024))
            File(cacheDir, "loose.tmp").writeBytes(ByteArray(512))

            assertEquals(1536L, AppCacheManager.calculateCacheSizeBytes(cacheDir))
            val freed = AppCacheManager.clearAllCache(cacheDir)

            assertEquals(1536L, freed)
            assertTrue(cacheDir.exists())
            assertEquals(0L, AppCacheManager.calculateCacheSizeBytes(cacheDir))
        } finally {
            cacheDir.deleteRecursively()
        }
    }

    @Test
    fun `formatByteSize formats units cleanly`() {
        assertEquals("0 B", AppCacheManager.formatByteSize(0L))
        assertEquals("512 B", AppCacheManager.formatByteSize(512L))
        assertEquals("1.5 KB", AppCacheManager.formatByteSize(1536L))
        assertEquals("2.0 MB", AppCacheManager.formatByteSize(2L * 1024 * 1024))
    }
}
