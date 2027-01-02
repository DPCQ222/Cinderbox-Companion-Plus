package com.sdvsync.saves

import com.sdvsync.fileaccess.FileAccessStrategy
import com.sdvsync.sync.verifySaveFilesMatch
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveTransactionTest {

    private class LocalDirStrategy(
        var failWriteFileName: String? = null,
        var failSwapRename: Boolean = false,
        var failRollbackRename: Boolean = false
    ) : FileAccessStrategy {
        override val name: String = "TestLocal"
        override suspend fun exists(file: File): Boolean = file.exists()
        override suspend fun listDirectories(dir: File): List<String>? =
            if (dir.isDirectory) dir.listFiles()?.filter { it.isDirectory }?.map { it.name } else null

        override suspend fun listFiles(dir: File): List<String>? =
            if (dir.isDirectory) dir.listFiles()?.filter { it.isFile }?.map { it.name } else null

        override suspend fun readFile(file: File): ByteArray? = if (file.isFile) file.readBytes() else null

        override suspend fun writeFile(file: File, data: ByteArray): Boolean {
            if (failWriteFileName != null && file.name == failWriteFileName) return false
            file.parentFile?.mkdirs()
            file.writeBytes(data)
            return true
        }

        override suspend fun deleteFile(file: File): Boolean =
            if (file.isDirectory) file.deleteRecursively() else file.delete()

        override suspend fun renameFile(from: File, to: File): Boolean {
            if (failSwapRename && from.name.contains(SaveFileManager.STAGE_MARKER)) return false
            if (failRollbackRename && from.name.contains(SaveFileManager.PREV_MARKER)) return false
            return from.renameTo(to)
        }

        override suspend fun mkdirs(dir: File): Boolean = dir.mkdirs() || dir.isDirectory
    }

    @Test
    fun `mid-write failure leaves existing save completely untouched and cleans staging`() = runBlocking {
        val root = Files.createTempDirectory("save-tx-midfail-").toFile()
        try {
            val strategy = LocalDirStrategy()
            val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

            val original = mapOf(
                "SaveGameInfo" to "<old-info/>".toByteArray(),
                "Farm_1" to "<old-main/>".toByteArray(),
                "Farm_1_old" to "<old-bak/>".toByteArray()
            )
            assertTrue(mgr.writeLocalSave("Farm_1", original))

            // Now fail on the 3rd file during replacement
            strategy.failWriteFileName = "Farm_1_old"
            val updated = mapOf(
                "SaveGameInfo" to "<new-info/>".toByteArray(),
                "Farm_1" to "<new-main/>".toByteArray(),
                "Farm_1_old" to "<new-bak/>".toByteArray()
            )
            assertFalse(mgr.writeLocalSave("Farm_1", updated))

            // Original save must be 100% intact with zero mixed files
            val after = mgr.readLocalSave("Farm_1")
            assertEquals(original.keys, after.keys)
            assertArrayEquals(original["SaveGameInfo"], after["SaveGameInfo"])
            assertArrayEquals(original["Farm_1"], after["Farm_1"])
            assertArrayEquals(original["Farm_1_old"], after["Farm_1_old"])

            // Staging dir must be cleaned up
            val leftovers = root.listFiles()?.filter { it.name.contains(SaveFileManager.STAGE_MARKER) }.orEmpty()
            assertTrue(leftovers.isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `directory swap failure rolls back original save automatically`() = runBlocking {
        val root = Files.createTempDirectory("save-tx-swapfail-").toFile()
        try {
            val strategy = LocalDirStrategy()
            val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

            val original = mapOf("SaveGameInfo" to "v1".toByteArray(), "Farm_1" to "body1".toByteArray())
            assertTrue(mgr.writeLocalSave("Farm_1", original))

            strategy.failSwapRename = true
            val updated = mapOf("SaveGameInfo" to "v2".toByteArray(), "Farm_1" to "body2".toByteArray())
            assertFalse(mgr.writeLocalSave("Farm_1", updated))

            val after = mgr.readLocalSave("Farm_1")
            assertArrayEquals("v1".toByteArray(), after["SaveGameInfo"])
            assertArrayEquals("body1".toByteArray(), after["Farm_1"])
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `rollback failure retains backup and restart recovery restores save idempotently`() = runBlocking {
        val root = Files.createTempDirectory("save-tx-recover-").toFile()
        try {
            val strategy = LocalDirStrategy()
            val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

            val original = mapOf("SaveGameInfo" to "v1".toByteArray(), "Farm_1" to "body1".toByteArray())
            assertTrue(mgr.writeLocalSave("Farm_1", original))

            // Both swap AND rollback fail -> target missing, .junimo_prev_* retained
            strategy.failSwapRename = true
            strategy.failRollbackRename = true
            val updated = mapOf("SaveGameInfo" to "v2".toByteArray(), "Farm_1" to "body2".toByteArray())
            assertFalse(mgr.writeLocalSave("Farm_1", updated))
            assertFalse(File(root, "Farm_1").exists())

            // Simulate app restart when filesystem recovers
            strategy.failSwapRename = false
            strategy.failRollbackRename = false
            val report1 = mgr.recoverIncompleteTransactions()
            assertEquals(listOf("Farm_1"), report1.restoredSaves)
            assertTrue(report1.failedRecoveries.isEmpty())

            val restored = mgr.readLocalSave("Farm_1")
            assertArrayEquals("v1".toByteArray(), restored["SaveGameInfo"])
            assertArrayEquals("body1".toByteArray(), restored["Farm_1"])

            // Repeated recovery must be a clean no-op
            val report2 = mgr.recoverIncompleteTransactions()
            assertTrue(report2.restoredSaves.isEmpty())
            assertTrue(report2.failedRecoveries.isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `concurrent writes to same save serialize without mixing files`() = runBlocking {
        val root = Files.createTempDirectory("save-tx-concurrent-").toFile()
        try {
            val strategy = LocalDirStrategy()
            val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

            val jobs = (1..6).map { i ->
                async {
                    mgr.writeLocalSave(
                        "Farm_1",
                        mapOf(
                            "SaveGameInfo" to "info-$i".toByteArray(),
                            "Farm_1" to "body-$i".toByteArray()
                        )
                    )
                }
            }
            assertTrue(jobs.awaitAll().all { it })

            val finalFiles = mgr.readLocalSave("Farm_1")
            val infoTag = String(finalFiles["SaveGameInfo"]!!).removePrefix("info-")
            val bodyTag = String(finalFiles["Farm_1"]!!).removePrefix("body-")
            assertEquals("Info and main save must come from the exact same transaction", infoTag, bodyTag)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `verifySaveFilesMatch strictly rejects empty, missing, extra, size-mismatch, and corrupted files`() {
        val expected = mapOf(
            "SaveGameInfo" to "hello".toByteArray(),
            "Farm_1" to "world123".toByteArray()
        )
        assertNull(verifySaveFilesMatch(expected, expected))
        assertNotNull(verifySaveFilesMatch(expected, emptyMap()))
        assertNotNull(verifySaveFilesMatch(expected, mapOf("SaveGameInfo" to "hello".toByteArray())))
        assertNotNull(
            verifySaveFilesMatch(
                expected,
                expected + ("ExtraFile" to "x".toByteArray())
            )
        )
        assertNotNull(
            verifySaveFilesMatch(
                expected,
                mapOf("SaveGameInfo" to "hello".toByteArray(), "Farm_1" to "world12".toByteArray())
            )
        )
        assertNotNull(
            verifySaveFilesMatch(
                expected,
                mapOf("SaveGameInfo" to "hello".toByteArray(), "Farm_1" to "world124".toByteArray())
            )
        )
    }
}
