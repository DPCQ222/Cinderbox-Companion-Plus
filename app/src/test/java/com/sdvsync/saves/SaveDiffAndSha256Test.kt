package com.sdvsync.saves

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveDiffAndSha256Test {

    @Test
    fun `sha256 manifest verifies intact backup and rejects tampered file`() {
        val dir = Files.createTempDirectory("sdv-sha256-test").toFile()
        val target = Files.createTempDirectory("sdv-restore-target").toFile()
        try {
            val f1 = File(dir, "SaveGameInfo").apply { writeText("<Farmer><name>Sakura</name></Farmer>") }
            val f2 = File(dir, "Sakura_12345").apply { writeText("<SaveGame />") }
            val hashes = mapOf(
                f1.name to SaveIntegrityUtil.sha256Hex(f1),
                f2.name to SaveIntegrityUtil.sha256Hex(f2)
            )
            SaveIntegrityUtil.writeManifest(dir, hashes)

            val ok = SaveIntegrityUtil.verifyBackupDirectory(dir)
            assertTrue(ok.valid)
            assertTrue(ok.hasManifest)
            assertEquals(2, ok.verifiedFiles)

            // Restore succeeds and does not copy manifest.sha256 into target
            assertTrue(restoreBackupAtomically(dir, target))
            assertTrue(File(target, "SaveGameInfo").exists())
            assertFalse(File(target, SaveIntegrityUtil.MANIFEST_FILENAME).exists())

            // Tamper with f2 -> verification & restore must fail
            f2.writeText("<SaveGame corrupted=\"true\" />")
            val bad = SaveIntegrityUtil.verifyBackupDirectory(dir)
            assertFalse(bad.valid)
            assertTrue(bad.mismatches.any { it.contains("Sakura_12345") })
            assertFalse(restoreBackupAtomically(dir, target))
        } finally {
            dir.deleteRecursively()
            target.deleteRecursively()
        }
    }

    @Test
    fun `diff analyzer detects cloud ahead, local ahead, in sync, and conflict`() {
        val base = SaveMetadata(
            farmerName = "Sakura",
            farmName = "Starlight",
            dayOfMonth = 7,
            season = 1,
            year = 2,
            gameVersion = "1.6.15",
            millisecondsPlayed = 3_600_000L * 50,
            uniqueId = "123",
            money = 12000
        )

        val syncReport = SaveDiffAnalyzer.analyze(base, base)
        assertEquals(SaveDiffVerdict.IN_SYNC, syncReport.verdict)
        assertEquals(0, syncReport.dayDelta)

        val localAhead = SaveDiffAnalyzer.analyze(base, base.copy(dayOfMonth = 10, money = 18000))
        assertEquals(SaveDiffVerdict.LOCAL_AHEAD, localAhead.verdict)
        assertEquals(3, localAhead.dayDelta)
        assertEquals(6000, localAhead.moneyDelta)

        val cloudAhead = SaveDiffAnalyzer.analyze(base.copy(dayOfMonth = 12), base)
        assertEquals(SaveDiffVerdict.CLOUD_AHEAD, cloudAhead.verdict)
        assertEquals(-5, cloudAhead.dayDelta)

        val conflict = SaveDiffAnalyzer.analyze(base, base.copy(money = 99999))
        assertEquals(SaveDiffVerdict.CONFLICT, conflict.verdict)
    }
}
