package com.sdvsync.mods

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModConfigEditorTest {
    @Test
    fun `formatJson pretty-prints valid JSON and rejects malformed input`() {
        val formatted = ModConfigEditor.formatJson("""{"Enabled":true,"Speed":2}""").getOrThrow()
        assertTrue(formatted.contains("\n"))
        assertNull(ModConfigEditor.validateJson(formatted))

        assertNotNull(ModConfigEditor.validateJson("{broken json"))
        assertNotNull(ModConfigEditor.validateJson(""))
    }

    @Test
    fun `saveConfig backs up existing file, rejects invalid JSON, and restores cleanly`() {
        val modDir = Files.createTempDirectory("mod-config-test-").toFile()
        try {
            val original = """{"Enabled":true}"""
            File(modDir, ModConfigEditor.CONFIG_FILENAME).writeText(original)
            assertFalse(ModConfigEditor.hasBackup(modDir))

            // Invalid JSON must fail without touching config.json
            assertTrue(ModConfigEditor.saveConfig(modDir, "{invalid").isFailure)
            assertEquals(original, ModConfigEditor.readConfig(modDir))

            // Valid save creates backup and updates config.json
            val updated = """{"Enabled":false}"""
            assertTrue(ModConfigEditor.saveConfig(modDir, updated).isSuccess)
            assertTrue(ModConfigEditor.hasBackup(modDir))
            assertEquals(updated, ModConfigEditor.readConfig(modDir))

            // Restore brings original back
            val restored = ModConfigEditor.restoreBackup(modDir).getOrThrow()
            assertEquals(original, restored)
            assertEquals(original, ModConfigEditor.readConfig(modDir))
        } finally {
            modDir.deleteRecursively()
        }
    }
}
