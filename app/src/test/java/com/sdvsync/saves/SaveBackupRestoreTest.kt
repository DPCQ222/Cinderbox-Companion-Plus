package com.sdvsync.saves

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveBackupRestoreTest {
    @Test
    fun `restoreBackupAtomically replaces target files and leaves no temp directories`() {
        val root = Files.createTempDirectory("backup-restore-test-").toFile()
        try {
            val backupDir = File(root, "backup").apply { mkdirs() }
            File(backupDir, "SaveGameInfo").writeText("backup-info")
            File(backupDir, "Farm_1").writeText("backup-main")

            val targetDir = File(root, "Farm_1").apply { mkdirs() }
            File(targetDir, "SaveGameInfo").writeText("old-info")
            File(targetDir, "stale.tmp").writeText("stale")

            assertTrue(restoreBackupAtomically(backupDir, targetDir))
            assertEquals("backup-info", File(targetDir, "SaveGameInfo").readText())
            assertEquals("backup-main", File(targetDir, "Farm_1").readText())
            assertFalse(File(targetDir, "stale.tmp").exists())

            val leftoverTempDirs = root.listFiles()?.filter {
                it.name.startsWith(".restore-")
            }.orEmpty()
            assertTrue(leftoverTempDirs.isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `restoreBackupAtomically rejects empty or missing backup without touching target`() {
        val root = Files.createTempDirectory("backup-restore-empty-").toFile()
        try {
            val emptyBackup = File(root, "empty-backup").apply { mkdirs() }
            val targetDir = File(root, "Farm_1").apply { mkdirs() }
            File(targetDir, "SaveGameInfo").writeText("keep-me")

            assertFalse(restoreBackupAtomically(emptyBackup, targetDir))
            assertFalse(restoreBackupAtomically(File(root, "does-not-exist"), targetDir))
            assertEquals("keep-me", File(targetDir, "SaveGameInfo").readText())
        } finally {
            root.deleteRecursively()
        }
    }
}
