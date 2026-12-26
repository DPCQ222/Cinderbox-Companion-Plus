package com.sdvsync.mods

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModProfileBundleTest {

    @Test
    fun `export and import aligns enabled mods restores config and reports missing mods`() {
        val root = Files.createTempDirectory("profile_bundle_test_").toFile()
        val modsDir = File(root, "Mods").apply { mkdirs() }
        val cacheDir = File(root, "cache").apply { mkdirs() }
        try {
            val modA = File(modsDir, "ModA").apply { mkdirs() }
            File(modA, "manifest.json").writeText(
                """{"Name": "Mod A", "Author": "Dev", "Version": "1.0.0", "UniqueID": "Dev.ModA", "UpdateKeys": ["Nexus:1001"]}"""
            )
            File(modA, "config.json").writeText("""{"Turbo": true}""")

            val modB = File(modsDir, ".ModB").apply { mkdirs() }
            File(modB, "manifest.json").writeText(
                """{"Name": "Mod B", "Author": "Dev", "Version": "2.0.0", "UniqueID": "Dev.ModB"}"""
            )

            val fm = ModFileManager(ModManifestParser(), modsDir) { cacheDir }
            val exported = ModProfileBundleManager.exportCurrentSetup("Co-op Pack", fm.listInstalledMods())

            val parsed = ModProfileBundleManager.parseBundle(exported).getOrThrow()
            assertEquals("Co-op Pack", parsed.profileName)
            assertEquals(1, parsed.mods.size)
            assertEquals("1001", parsed.mods.first().nexusModId)
            assertTrue(parsed.mods.first().configJson?.contains("Turbo") == true)

            // Modify local state: disable ModA, enable ModB, overwrite ModA config, add a missing mod to bundle
            fm.disableMod("ModA")
            fm.enableMod(".ModB")
            File(modsDir, ".ModA/config.json").writeText("""{"Turbo": false}""")

            val bundleWithMissing = parsed.copy(
                mods = parsed.mods + ProfileBundleModEntry(
                    uniqueID = "Pathoschild.ContentPatcher",
                    name = "Content Patcher",
                    version = "2.0.0",
                    nexusModId = "1915"
                )
            )
            val summary = ModProfileBundleManager.applyBundle(bundleWithMissing, fm)

            assertEquals(1, summary.enabledCount)
            assertEquals(1, summary.disabledCount)
            assertEquals(1, summary.configsRestored)
            assertEquals(1, summary.missingMods.size)
            assertEquals("1915", summary.missingMods.first().nexusModId)

            val after = fm.listInstalledMods()
            assertTrue(after.first { it.manifest.uniqueID == "Dev.ModA" }.enabled)
            assertFalse(after.first { it.manifest.uniqueID == "Dev.ModB" }.enabled)
            assertTrue(File(modsDir, "ModA/config.json").readText().contains("true"))
        } finally {
            root.deleteRecursively()
        }
    }
}
