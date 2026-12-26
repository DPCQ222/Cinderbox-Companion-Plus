package com.sdvsync.saves

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveValidatorTest {
    private val validator = SaveValidator()

    private fun validMainSaveBytes(): ByteArray = ("<SaveGame>" + "x".repeat(1200) + "</SaveGame>").toByteArray()

    private fun validInfoBytes(): ByteArray =
        ("<Farmer><name>Alex</name><farmName>Valley</farmName>" + "y".repeat(120) + "</Farmer>").toByteArray()

    private fun gzip(bytes: ByteArray): ByteArray = ByteArrayOutputStream().use { baos ->
        GZIPOutputStream(baos).use { it.write(bytes) }
        baos.toByteArray()
    }

    @Test
    fun `validateSaveData accepts valid plain and gzipped saves`() {
        assertTrue(validator.validateSaveData(validMainSaveBytes(), validInfoBytes()).valid)
        assertTrue(validator.validateSaveData(gzip(validMainSaveBytes()), gzip(validInfoBytes())).valid)
    }

    @Test
    fun `validateSaveData rejects truncated or missing closing tags`() {
        val tooSmall = "<SaveGame>short</SaveGame>".toByteArray()
        assertFalse(validator.validateSaveData(tooSmall, validInfoBytes()).valid)

        val unclosed = ("<SaveGame>" + "x".repeat(1200)).toByteArray()
        assertFalse(validator.validateSaveData(unclosed, validInfoBytes()).valid)

        assertFalse(validator.validateSaveData(validMainSaveBytes(), "<Farmer>broken".toByteArray()).valid)
        assertFalse(validator.validateSaveData(null, null).valid)
    }

    @Test
    fun `validateSaveFolder detects valid folder and in-progress temp files`() {
        val tempRoot = Files.createTempDirectory("save-validator-test-").toFile()
        try {
            val saveDir = File(tempRoot, "Farm_12345").apply { mkdirs() }
            File(saveDir, "Farm_12345").writeBytes(validMainSaveBytes())
            File(saveDir, "SaveGameInfo").writeBytes(validInfoBytes())

            assertTrue(validator.validateSaveFolder(saveDir).valid)

            File(saveDir, "Farm_12345_STARDEWVALLEYSAVETMP").writeText("tmp")
            val inProgress = validator.validateSaveFolder(saveDir)
            assertFalse(inProgress.valid)
            assertTrue(inProgress.errors.any { it.contains("in progress", ignoreCase = true) })
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
