package com.sdvsync.mods

import java.io.File
import java.nio.file.Files
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertEquals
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
}
