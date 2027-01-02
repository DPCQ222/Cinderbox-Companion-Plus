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
        override val name: String = "TestLocal",
        var failWriteFileName: String? = null,
        var failJournalWritePredicate: ((SaveTransactionPhase?) -> Boolean)? = null,
        var failReadFilePredicate: ((File) -> Boolean)? = null,
        var failSwapRename: Boolean = false,
        var failRollbackRename: Boolean = false,
        var failOverwriteRename: Boolean = false, // simulates SAF / Windows where rename cannot overwrite existing file
        var corruptLiveFileAfterSwap: String? = null,
        var deleteLiveFileAfterSwap: String? = null
    ) : FileAccessStrategy {
        override suspend fun exists(file: File): Boolean = file.exists()
        override suspend fun listDirectories(dir: File): List<String>? =
            if (dir.isDirectory) dir.listFiles()?.filter { it.isDirectory }?.map { it.name } else null

        override suspend fun listFiles(dir: File): List<String>? =
            if (dir.isDirectory) dir.listFiles()?.filter { it.isFile }?.map { it.name } else null

        override suspend fun readFile(file: File): ByteArray? {
            if (failReadFilePredicate?.invoke(file) == true) return null
            return if (file.isFile) file.readBytes() else null
        }

        override suspend fun writeFile(file: File, data: ByteArray): Boolean {
            if (failWriteFileName != null && file.name == failWriteFileName) return false
            if (file.name.startsWith(SaveFileManager.JOURNAL_PREFIX)) {
                val parsedPhase = SaveTransactionJournal.fromJsonBytes(data)?.phase
                if (failJournalWritePredicate?.invoke(parsedPhase) == true) return false
            }
            file.parentFile?.mkdirs()
            file.writeBytes(data)
            return true
        }

        override suspend fun deleteFile(file: File): Boolean =
            if (file.isDirectory) file.deleteRecursively() else file.delete()

        override suspend fun renameFile(from: File, to: File): Boolean {
            if (failOverwriteRename && to.exists()) return false
            if (failSwapRename && from.name.contains(SaveFileManager.STAGE_MARKER)) return false
            if (failRollbackRename && from.name.contains(SaveFileManager.PREV_MARKER)) return false
            val ok = from.renameTo(to)
            if (ok && from.name.contains(SaveFileManager.STAGE_MARKER)) {
                corruptLiveFileAfterSwap?.let { targetName ->
                    val f = File(to, targetName)
                    if (f.exists()) f.writeBytes("CORRUPTED".toByteArray())
                }
                deleteLiveFileAfterSwap?.let { targetName ->
                    File(to, targetName).delete()
                }
            }
            return ok
        }

        override suspend fun mkdirs(dir: File): Boolean = dir.mkdirs() || dir.isDirectory
    }

    @Test
    fun `initial journal write failure aborts immediately without touching live save`() = runBlocking {
        val root = Files.createTempDirectory("save-tx-jfail1-").toFile()
        try {
            val strategy = LocalDirStrategy()
            val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

            val original = mapOf("SaveGameInfo" to "v1".toByteArray(), "Farm_1" to "body1".toByteArray())
            assertTrue(mgr.writeLocalSave("Farm_1", original))

            strategy.failJournalWritePredicate = { it == SaveTransactionPhase.PREPARING }
            val updated = mapOf("SaveGameInfo" to "v2".toByteArray(), "Farm_1" to "body2".toByteArray())
            assertFalse(mgr.writeLocalSave("Farm_1", updated))

            assertArrayEquals("v1".toByteArray(), mgr.readLocalSave("Farm_1")["SaveGameInfo"])
            assertTrue(root.listFiles()?.none { it.name.contains(SaveFileManager.STAGE_MARKER) } == true)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `phase journal update failure at STAGED or COMMITTED stops destructive action and preserves original save`() =
        runBlocking {
            val root = Files.createTempDirectory("save-tx-jfail2-").toFile()
            try {
                val strategy = LocalDirStrategy()
                val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

                val original = mapOf("SaveGameInfo" to "v1".toByteArray(), "Farm_1" to "body1".toByteArray())
                assertTrue(mgr.writeLocalSave("Farm_1", original))

                // Fail at STAGED -> must abort before moving live save
                strategy.failJournalWritePredicate = { it == SaveTransactionPhase.STAGED }
                val updated = mapOf("SaveGameInfo" to "v2".toByteArray(), "Farm_1" to "body2".toByteArray())
                assertFalse(mgr.writeLocalSave("Farm_1", updated))
                assertArrayEquals("v1".toByteArray(), mgr.readLocalSave("Farm_1")["SaveGameInfo"])

                // Fail at COMMITTED -> must NOT delete backup; rolls back cleanly to v1
                strategy.failJournalWritePredicate = { it == SaveTransactionPhase.COMMITTED }
                assertFalse(mgr.writeLocalSave("Farm_1", updated))
                assertArrayEquals("v1".toByteArray(), mgr.readLocalSave("Farm_1")["SaveGameInfo"])
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun `existing save snapshot read failure aborts BEFORE moving live save`() = runBlocking {
        val root = Files.createTempDirectory("save-tx-snapfail-").toFile()
        try {
            val strategy = LocalDirStrategy()
            val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

            val original = mapOf("SaveGameInfo" to "v1".toByteArray(), "Farm_1" to "body1".toByteArray())
            assertTrue(mgr.writeLocalSave("Farm_1", original))

            // Fail reading Farm_1 inside live targetDir during snapshot
            strategy.failReadFilePredicate = { f -> f.parentFile?.name == "Farm_1" && f.name == "Farm_1" }
            val updated = mapOf("SaveGameInfo" to "v2".toByteArray(), "Farm_1" to "body2".toByteArray())
            assertFalse(mgr.writeLocalSave("Farm_1", updated))

            // Live save was NEVER moved or overwritten
            strategy.failReadFilePredicate = null
            assertArrayEquals("v1".toByteArray(), mgr.readLocalSave("Farm_1")["SaveGameInfo"])
            assertArrayEquals("body1".toByteArray(), mgr.readLocalSave("Farm_1")["Farm_1"])
            assertTrue(root.listFiles()?.none { it.name.contains(SaveFileManager.PREV_MARKER) } == true)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `recovery refuses to overwrite or delete when backup has missing file or hash mismatch`() = runBlocking {
        val root = Files.createTempDirectory("save-tx-badbak-").toFile()
        try {
            val strategy = LocalDirStrategy()
            val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

            val prevDir = File(root, ".Farm_1${SaveFileManager.PREV_MARKER}badbak01").apply { mkdirs() }
            File(prevDir, "SaveGameInfo").writeBytes("v1-info".toByteArray())
            // Missing "Farm_1" in backup!
            val journal = SaveTransactionJournal(
                txId = "badbak01",
                createdAtIso = "2027-01-02T00:00:00Z",
                operationType = "WRITE_LOCAL_SAVE",
                saveFolderName = "Farm_1",
                stagingDirName = ".Farm_1${SaveFileManager.STAGE_MARKER}badbak01",
                backupDirName = prevDir.name,
                expectedHashes = mapOf("SaveGameInfo" to SaveIntegrityUtil.sha256Hex("v2".toByteArray())),
                expectedSizes = mapOf("SaveGameInfo" to 2),
                backupExpected = true,
                backupHashes = mapOf(
                    "SaveGameInfo" to SaveIntegrityUtil.sha256Hex("v1-info".toByteArray()),
                    "Farm_1" to SaveIntegrityUtil.sha256Hex("v1-body".toByteArray())
                ),
                backupSizes = mapOf("SaveGameInfo" to 7, "Farm_1" to 7),
                phase = SaveTransactionPhase.REPLACING
            )
            val jFile = File(root, "${SaveFileManager.JOURNAL_PREFIX}Farm_1${SaveFileManager.JOURNAL_SUFFIX}")
            jFile.writeBytes(journal.toJsonBytes())

            val reportMissing = mgr.recoverIncompleteTransactions()
            assertEquals(listOf("Farm_1"), reportMissing.failedRecoveries)
            assertTrue("Backup must be retained on missing file", prevDir.exists())
            assertTrue("Journal must be retained on failed recovery", jFile.exists())

            // Now add Farm_1 with wrong content (hash mismatch!)
            File(prevDir, "Farm_1").writeBytes("CORRUPT".toByteArray())
            val reportCorrupt = mgr.recoverIncompleteTransactions()
            assertEquals(listOf("Farm_1"), reportCorrupt.failedRecoveries)
            assertTrue("Backup must be retained on hash mismatch", prevDir.exists())
            assertTrue("Journal must be retained on hash mismatch", jFile.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `crash during ROLLING_BACK with both live and backup dirs present completes verified rollback on restart`() =
        runBlocking {
            val root = Files.createTempDirectory("save-tx-rbcrash-").toFile()
            try {
                val strategy = LocalDirStrategy()
                val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

                // Both incomplete live dir AND valid backup dir exist when process died during ROLLING_BACK
                val liveDir = File(root, "Farm_1").apply { mkdirs() }
                File(liveDir, "SaveGameInfo").writeBytes("partial-bad".toByteArray())

                val prevDir = File(root, ".Farm_1${SaveFileManager.PREV_MARKER}rb123456").apply { mkdirs() }
                File(prevDir, "SaveGameInfo").writeBytes("v1-info".toByteArray())
                File(prevDir, "Farm_1").writeBytes("v1-body".toByteArray())

                val stageDir = File(root, ".Farm_1${SaveFileManager.STAGE_MARKER}rb123456").apply { mkdirs() }
                File(stageDir, "SaveGameInfo").writeBytes("v2-info".toByteArray())

                val journal = SaveTransactionJournal(
                    txId = "rb123456",
                    createdAtIso = "2027-01-02T00:00:00Z",
                    operationType = "WRITE_LOCAL_SAVE",
                    saveFolderName = "Farm_1",
                    stagingDirName = stageDir.name,
                    backupDirName = prevDir.name,
                    expectedHashes = mapOf("SaveGameInfo" to SaveIntegrityUtil.sha256Hex("v2-info".toByteArray())),
                    expectedSizes = mapOf("SaveGameInfo" to 7),
                    backupExpected = true,
                    backupHashes = mapOf(
                        "SaveGameInfo" to SaveIntegrityUtil.sha256Hex("v1-info".toByteArray()),
                        "Farm_1" to SaveIntegrityUtil.sha256Hex("v1-body".toByteArray())
                    ),
                    backupSizes = mapOf("SaveGameInfo" to 7, "Farm_1" to 7),
                    phase = SaveTransactionPhase.ROLLING_BACK
                )
                val jFile = File(root, "${SaveFileManager.JOURNAL_PREFIX}Farm_1${SaveFileManager.JOURNAL_SUFFIX}")
                jFile.writeBytes(journal.toJsonBytes())

                val report = mgr.recoverIncompleteTransactions()
                assertEquals(listOf("Farm_1"), report.restoredSaves)
                assertTrue(report.failedRecoveries.isEmpty())
                assertFalse(stageDir.exists())
                assertFalse(jFile.exists())
                assertArrayEquals("v1-info".toByteArray(), mgr.readLocalSave("Farm_1")["SaveGameInfo"])
                assertArrayEquals("v1-body".toByteArray(), mgr.readLocalSave("Farm_1")["Farm_1"])
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun `corrupted journal retains all save and backup artifacts and reports failed recovery`() = runBlocking {
        val root = Files.createTempDirectory("save-tx-corruptj-").toFile()
        try {
            val strategy = LocalDirStrategy()
            val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

            val liveDir = File(root, "Farm_1").apply { mkdirs() }
            File(liveDir, "SaveGameInfo").writeBytes("v1".toByteArray())
            val prevDir = File(root, ".Farm_1${SaveFileManager.PREV_MARKER}deadbeef").apply { mkdirs() }
            File(prevDir, "SaveGameInfo").writeBytes("v0".toByteArray())
            val jFile = File(root, "${SaveFileManager.JOURNAL_PREFIX}Farm_1${SaveFileManager.JOURNAL_SUFFIX}")
            jFile.writeText("""{"schemaVersion":2,"checksumSha256":"WRONG","payload":"{\"txId\":\"x\"}"}""")

            val report = mgr.recoverIncompleteTransactions()
            assertEquals(listOf("Farm_1"), report.failedRecoveries)
            assertTrue("Live dir must be preserved", liveDir.exists())
            assertTrue("Backup dir must be preserved", prevDir.exists())
            assertTrue("Corrupt journal must be preserved for inspection", jFile.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `SAF-like non-overwriting rename succeeds cleanly and fails safely when write fails`() = runBlocking {
        val root = Files.createTempDirectory("save-tx-saf-").toFile()
        try {
            // Simulate SAF where renameFile cannot overwrite an existing file with the same name
            val strategy = LocalDirStrategy(name = "SAF", failOverwriteRename = true)
            val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

            val original = mapOf("SaveGameInfo" to "v1".toByteArray(), "Farm_1" to "body1".toByteArray())
            assertTrue(mgr.writeLocalSave("Farm_1", original))

            val updated = mapOf("SaveGameInfo" to "v2".toByteArray(), "Farm_1" to "body2".toByteArray())
            assertTrue(mgr.writeLocalSave("Farm_1", updated))
            assertArrayEquals("v2".toByteArray(), mgr.readLocalSave("Farm_1")["SaveGameInfo"])

            // Now simulate SAF failure mid-staging write -> never falsely reports success
            strategy.failWriteFileName = "Farm_1"
            val v3 = mapOf("SaveGameInfo" to "v3".toByteArray(), "Farm_1" to "body3".toByteArray())
            assertFalse(mgr.writeLocalSave("Farm_1", v3))
            assertArrayEquals("v2".toByteArray(), mgr.readLocalSave("Farm_1")["SaveGameInfo"])
        } finally {
            root.deleteRecursively()
        }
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

            strategy.failWriteFileName = "Farm_1_old"
            val updated = mapOf(
                "SaveGameInfo" to "<new-info/>".toByteArray(),
                "Farm_1" to "<new-main/>".toByteArray(),
                "Farm_1_old" to "<new-bak/>".toByteArray()
            )
            assertFalse(mgr.writeLocalSave("Farm_1", updated))

            val after = mgr.readLocalSave("Farm_1")
            assertEquals(original.keys, after.keys)
            assertArrayEquals(original["SaveGameInfo"], after["SaveGameInfo"])
            assertArrayEquals(original["Farm_1"], after["Farm_1"])
            assertArrayEquals(original["Farm_1_old"], after["Farm_1_old"])
            assertTrue(root.listFiles()?.none { it.name.contains(SaveFileManager.STAGE_MARKER) } == true)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `post-swap live SHA-256 mismatch rolls back to verified original save`() = runBlocking {
        val root = Files.createTempDirectory("save-tx-livecorrupt-").toFile()
        try {
            val strategy = LocalDirStrategy()
            val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

            val original = mapOf("SaveGameInfo" to "v1-info".toByteArray(), "Farm_1" to "v1-body".toByteArray())
            assertTrue(mgr.writeLocalSave("Farm_1", original))

            strategy.corruptLiveFileAfterSwap = "Farm_1"
            val updated = mapOf("SaveGameInfo" to "v2-info".toByteArray(), "Farm_1" to "v2-body".toByteArray())
            assertFalse(mgr.writeLocalSave("Farm_1", updated))

            val after = mgr.readLocalSave("Farm_1")
            assertArrayEquals("v1-info".toByteArray(), after["SaveGameInfo"])
            assertArrayEquals("v1-body".toByteArray(), after["Farm_1"])
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `post-swap missing file in live dir rolls back to verified original save`() = runBlocking {
        val root = Files.createTempDirectory("save-tx-livemissing-").toFile()
        try {
            val strategy = LocalDirStrategy()
            val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

            val original = mapOf("SaveGameInfo" to "v1-info".toByteArray(), "Farm_1" to "v1-body".toByteArray())
            assertTrue(mgr.writeLocalSave("Farm_1", original))

            strategy.deleteLiveFileAfterSwap = "Farm_1"
            val updated = mapOf("SaveGameInfo" to "v2-info".toByteArray(), "Farm_1" to "v2-body".toByteArray())
            assertFalse(mgr.writeLocalSave("Farm_1", updated))

            val after = mgr.readLocalSave("Farm_1")
            assertArrayEquals("v1-info".toByteArray(), after["SaveGameInfo"])
            assertArrayEquals("v1-body".toByteArray(), after["Farm_1"])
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
    fun `rollback failure persists RECOVERY_REQUIRED journal and restart recovery restores idempotently`() =
        runBlocking {
            val root = Files.createTempDirectory("save-tx-recover-").toFile()
            try {
                val strategy = LocalDirStrategy()
                val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

                val original = mapOf("SaveGameInfo" to "v1".toByteArray(), "Farm_1" to "body1".toByteArray())
                assertTrue(mgr.writeLocalSave("Farm_1", original))

                strategy.failSwapRename = true
                strategy.failRollbackRename = true
                val updated = mapOf("SaveGameInfo" to "v2".toByteArray(), "Farm_1" to "body2".toByteArray())
                assertFalse(mgr.writeLocalSave("Farm_1", updated))
                assertFalse(File(root, "Farm_1").exists())

                val journalFile = File(root, "${SaveFileManager.JOURNAL_PREFIX}Farm_1${SaveFileManager.JOURNAL_SUFFIX}")
                assertTrue(journalFile.isFile)
                val parsed = SaveTransactionJournal.fromJsonBytes(journalFile.readBytes())
                assertEquals(SaveTransactionPhase.RECOVERY_REQUIRED, parsed?.phase)

                // Simulate app restart when filesystem recovers
                strategy.failSwapRename = false
                strategy.failRollbackRename = false
                val report1 = mgr.recoverIncompleteTransactions()
                assertEquals(listOf("Farm_1"), report1.restoredSaves)
                assertTrue(report1.failedRecoveries.isEmpty())
                assertFalse(journalFile.exists())

                val restored = mgr.readLocalSave("Farm_1")
                assertArrayEquals("v1".toByteArray(), restored["SaveGameInfo"])
                assertArrayEquals("body1".toByteArray(), restored["Farm_1"])

                val report2 = mgr.recoverIncompleteTransactions()
                assertTrue(report2.restoredSaves.isEmpty())
                assertTrue(report2.failedRecoveries.isEmpty())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun `crash during COMMITTED cleanup finalizes cleanly on restart without losing new save`() = runBlocking {
        val root = Files.createTempDirectory("save-tx-committed-").toFile()
        try {
            val strategy = LocalDirStrategy()
            val mgr = SaveFileManager(SaveMetadataParser()) { SaveLocation(strategy, root.absolutePath) }

            val liveDir = File(root, "Farm_1").apply { mkdirs() }
            File(liveDir, "SaveGameInfo").writeBytes("new-info".toByteArray())
            val staleBackup = File(root, ".Farm_1${SaveFileManager.PREV_MARKER}abcd1234").apply { mkdirs() }
            File(staleBackup, "SaveGameInfo").writeBytes("old-info".toByteArray())

            val journal = SaveTransactionJournal(
                txId = "abcd1234",
                createdAtIso = "2027-01-02T00:00:00Z",
                operationType = "WRITE_LOCAL_SAVE",
                saveFolderName = "Farm_1",
                stagingDirName = ".Farm_1${SaveFileManager.STAGE_MARKER}abcd1234",
                backupDirName = staleBackup.name,
                expectedHashes = mapOf("SaveGameInfo" to SaveIntegrityUtil.sha256Hex("new-info".toByteArray())),
                expectedSizes = mapOf("SaveGameInfo" to 8),
                backupExpected = true,
                backupHashes = mapOf("SaveGameInfo" to SaveIntegrityUtil.sha256Hex("old-info".toByteArray())),
                backupSizes = mapOf("SaveGameInfo" to 8),
                phase = SaveTransactionPhase.COMMITTED
            )
            val jFile = File(root, "${SaveFileManager.JOURNAL_PREFIX}Farm_1${SaveFileManager.JOURNAL_SUFFIX}")
            jFile.writeBytes(journal.toJsonBytes())

            val report = mgr.recoverIncompleteTransactions()
            assertEquals(listOf("Farm_1"), report.finalizedCommits)
            assertFalse(staleBackup.exists())
            assertFalse(jFile.exists())
            assertArrayEquals("new-info".toByteArray(), mgr.readLocalSave("Farm_1")["SaveGameInfo"])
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
        assertNotNull(verifySaveFilesMatch(expected, expected + ("ExtraFile" to "x".toByteArray())))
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
