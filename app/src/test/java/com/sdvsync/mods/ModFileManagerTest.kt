package com.sdvsync.mods

import com.sdvsync.mods.models.InstallResult
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModFileManagerTest {

    @Test
    fun `listInstalledMods scans nested mod packs respects dot-disabled folders and toggles state`() {
        val root = Files.createTempDirectory("mod_fm_test_").toFile()
        val modsDir = File(root, "Mods").apply { mkdirs() }
        val cacheDir = File(root, "cache").apply { mkdirs() }
        try {
            // Nested mod pack (like Stardew Valley Expanded)
            val packRoot = File(modsDir, "SVE")
            val subModA = File(packRoot, "[CP] SVE").apply { mkdirs() }
            File(subModA, "manifest.json").writeText(
                """{"Name": "SVE Content", "Author": "Flash", "Version": "1.15.0", "UniqueID": "Flash.SVE.CP"}"""
            )

            // Disabled top-level mod
            val disabledMod = File(modsDir, ".TractorMod").apply { mkdirs() }
            File(disabledMod, "manifest.json").writeText(
                """{"Name": "Tractor Mod", "Author": "Pathoschild", "Version": "4.20.0", "UniqueID": "Pathoschild.TractorMod"}"""
            )

            val manager = ModFileManager(ModManifestParser(), modsDir) { cacheDir }
            val mods = manager.listInstalledMods()
            assertEquals(2, mods.size)

            val sve = mods.first { it.manifest.uniqueID == "Flash.SVE.CP" }
            val tractor = mods.first { it.manifest.uniqueID == "Pathoschild.TractorMod" }
            assertEquals("SVE/[CP] SVE", sve.folderName)
            assertTrue(sve.enabled)
            assertFalse(tractor.enabled)

            // Enable TractorMod and disable nested SVE sub-mod
            assertTrue(manager.enableMod(tractor.folderName))
            assertTrue(manager.disableMod(sve.folderName))

            val updated = manager.listInstalledMods()
            assertTrue(updated.first { it.manifest.uniqueID == "Pathoschild.TractorMod" }.enabled)
            assertFalse(updated.first { it.manifest.uniqueID == "Flash.SVE.CP" }.enabled)

            // Remove TractorMod
            assertTrue(manager.removeMod("TractorMod"))
            assertEquals(1, manager.listInstalledMods().size)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `installFromArchive extracts zip mod into mods directory`() {
        val root = Files.createTempDirectory("mod_install_test_").toFile()
        val modsDir = File(root, "Mods").apply { mkdirs() }
        val cacheDir = File(root, "cache").apply { mkdirs() }
        try {
            val zipFile = File(root, "sample-mod.zip")
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                zos.putNextEntry(ZipEntry("SampleMod/manifest.json"))
                zos.write(
                    """{"Name": "Sample Mod", "Author": "Tester", "Version": "1.0.0", "UniqueID": "Tester.SampleMod"}"""
                        .toByteArray()
                )
                zos.closeEntry()
            }

            val manager = ModFileManager(ModManifestParser(), modsDir) { cacheDir }
            val result = manager.installFromArchive(zipFile)

            assertTrue(result is InstallResult.Success)
            val installed = manager.listInstalledMods()
            assertEquals(1, installed.size)
            assertEquals("Tester.SampleMod", installed.first().manifest.uniqueID)
        } finally {
            root.deleteRecursively()
        }
    }
}
