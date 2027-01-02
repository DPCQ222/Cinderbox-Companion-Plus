package com.sdvsync.mods

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ModArchiveExtractorTest {
    @Test
    fun `detectFormatFromHeader recognizes zip, 7z, rar4, and rar5 magic bytes`() {
        assertEquals(
            ModArchiveFormat.ZIP,
            ModArchiveExtractor.detectFormatFromHeader(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        )
        assertEquals(
            ModArchiveFormat.SEVEN_Z,
            ModArchiveExtractor.detectFormatFromHeader(
                byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C)
            )
        )
        assertEquals(
            ModArchiveFormat.RAR4,
            ModArchiveExtractor.detectFormatFromHeader(
                byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00)
            )
        )
        assertEquals(
            ModArchiveFormat.RAR5,
            ModArchiveExtractor.detectFormatFromHeader(
                byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
            )
        )
        assertEquals(
            ModArchiveFormat.UNKNOWN,
            ModArchiveExtractor.detectFormatFromHeader(byteArrayOf(0x00, 0x01))
        )
    }

    @Test
    fun `extract handles 7z archives cleanly`() {
        val tempRoot = Files.createTempDirectory("mod-7z-test-").toFile()
        try {
            val archiveFile = File(tempRoot, "sample.7z")
            val payload = """{"Name":"Test","Version":"1.0.0","UniqueID":"Test.SevenZ"}""".toByteArray()
            SevenZOutputFile(archiveFile).use { out ->
                val entry = SevenZArchiveEntry().apply {
                    name = "TestMod/manifest.json"
                    size = payload.size.toLong()
                }
                out.putArchiveEntry(entry)
                out.write(payload)
                out.closeArchiveEntry()
            }

            val destDir = File(tempRoot, "out").apply { mkdirs() }
            ModArchiveExtractor.extract(archiveFile, destDir)

            val extracted = File(destDir, "TestMod/manifest.json")
            assertTrue(extracted.isFile)
            assertEquals(String(payload), extracted.readText())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `extract rejects unknown or corrupted archive format instead of falling back`() {
        val tempRoot = Files.createTempDirectory("mod-unknown-test-").toFile()
        try {
            val badFile = File(tempRoot, "not-an-archive.bin").apply {
                writeBytes(byteArrayOf(0x00, 0x11, 0x22, 0x33, 0x44))
            }
            val destDir = File(tempRoot, "out").apply { mkdirs() }
            assertThrows(IllegalArgumentException::class.java) {
                ModArchiveExtractor.extract(badFile, destDir)
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `extract blocks zip path traversal`() {
        val tempRoot = Files.createTempDirectory("mod-zipslip-test-").toFile()
        try {
            val zipFile = File(tempRoot, "evil.zip")
            ZipOutputStream(zipFile.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("../escaped.txt"))
                zos.write("boom".toByteArray())
                zos.closeEntry()
            }
            val destDir = File(tempRoot, "out").apply { mkdirs() }
            assertThrows(SecurityException::class.java) {
                ModArchiveExtractor.extract(zipFile, destDir)
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `extract blocks zip bomb exceeding max total bytes`() {
        val tempRoot = Files.createTempDirectory("mod-zipbomb-bytes-").toFile()
        try {
            val zipFile = File(tempRoot, "bomb.zip")
            ZipOutputStream(zipFile.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("TestMod/big.bin"))
                zos.write(ByteArray(4096) { 0x41 })
                zos.closeEntry()
            }
            val destDir = File(tempRoot, "out").apply { mkdirs() }
            val tightLimits = ArchiveExtractLimits(maxTotalBytes = 1024L, maxEntryBytes = 2048L, maxEntries = 10)
            assertThrows(SecurityException::class.java) {
                ModArchiveExtractor.extract(zipFile, destDir, tightLimits)
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `extract blocks archive exceeding max entry count`() {
        val tempRoot = Files.createTempDirectory("mod-zipbomb-count-").toFile()
        try {
            val zipFile = File(tempRoot, "many.zip")
            ZipOutputStream(zipFile.outputStream()).use { zos ->
                for (i in 1..6) {
                    zos.putNextEntry(ZipEntry("TestMod/file_$i.txt"))
                    zos.write("ok".toByteArray())
                    zos.closeEntry()
                }
            }
            val destDir = File(tempRoot, "out").apply { mkdirs() }
            val tightLimits = ArchiveExtractLimits(maxTotalBytes = 1024 * 1024L, maxEntryBytes = 1024L, maxEntries = 3)
            assertThrows(SecurityException::class.java) {
                ModArchiveExtractor.extract(zipFile, destDir, tightLimits)
            }
            // Verify failed extraction left ZERO partial files in destDir
            assertTrue(destDir.listFiles().orEmpty().isEmpty())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `bounded quota stream accumulates real deltas across multiple files for RAR and ZIP`() {
        val limits = ArchiveExtractLimits(maxTotalBytes = 1000L, maxEntryBytes = 700L, maxEntries = 10)
        val quota = ExtractionQuota(limits)

        // File 1: 600 bytes (under 700 entry limit and 1000 total limit)
        quota.recordEntry("Mod/file1.bin")
        BoundedQuotaOutputStream(java.io.ByteArrayOutputStream(), quota, "Mod/file1.bin").use { out ->
            out.write(ByteArray(300))
            out.write(ByteArray(300))
        }
        assertEquals(600L, quota.totalBytes)

        // File 2: 500 bytes (under 700 entry limit, but 600 + 500 = 1100 > 1000 total limit!)
        quota.recordEntry("Mod/file2.bin")
        assertThrows(SecurityException::class.java) {
            BoundedQuotaOutputStream(java.io.ByteArrayOutputStream(), quota, "Mod/file2.bin").use { out ->
                out.write(ByteArray(250))
                out.write(ByteArray(250))
            }
        }
    }

    @Test
    fun `rejects excessive nesting depth and path length`() {
        val tempRoot = Files.createTempDirectory("mod-depth-test-").toFile()
        try {
            val limits = ArchiveExtractLimits(maxPathLength = 40, maxNestingDepth = 3)
            assertThrows(SecurityException::class.java) {
                ModArchiveExtractor.resolveSafeTarget(tempRoot, "a/b/c/d/file.txt", limits)
            }
            assertThrows(SecurityException::class.java) {
                ModArchiveExtractor.resolveSafeTarget(
                    tempRoot,
                    "a/" + "x".repeat(50) + ".txt",
                    limits
                )
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
