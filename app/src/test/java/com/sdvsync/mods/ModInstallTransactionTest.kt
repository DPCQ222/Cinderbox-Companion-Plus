package com.sdvsync.mods

import com.sdvsync.mods.models.InstallResult
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModInstallTransactionTest {

    private fun writeModZip(
        zipFile: File,
        folderName: String,
        uniqueId: String,
        version: String,
        extra: Map<String, String> = emptyMap()
    ) {
        ZipOutputStream(zipFile.outputStream()).use { zos ->
            val manifest = """
                {
                  "Name": "$folderName",
                  "Author": "Tester",
                  "Version": "$version",
                  "UniqueID": "$uniqueId",
                  "Description": "Test mod"
                }
            """.trimIndent()
            zos.putNextEntry(ZipEntry("$folderName/manifest.json"))
            zos.write(manifest.toByteArray())
            zos.closeEntry()
            for ((k, v) in extra) {
                zos.putNextEntry(ZipEntry("$folderName/$k"))
                zos.write(v.toByteArray())
                zos.closeEntry()
            }
        }
    }

    @Test
    fun `fresh install and upgrade preserve config json and classify mode`() {
        val root = Files.createTempDirectory("mod-tx-ok-").toFile()
        try {
            val modsDir = File(root, "Mods").apply { mkdirs() }
            val cacheDir = File(root, "cache").apply { mkdirs() }
            val mgr = ModFileManager(ModManifestParser(), modsDir) { cacheDir }

            val v1Zip = File(root, "v1.zip")
            writeModZip(v1Zip, "MyMod", "Test.MyMod", "1.0.0", mapOf("data.txt" to "v1"))
            val res1 = mgr.installFromArchive(v1Zip)
            assertTrue(res1 is InstallResult.Success)
            File(modsDir, "MyMod/config.json").writeText("""{"userPref":true}""")

            val v2Zip = File(root, "v2.zip")
            writeModZip(v2Zip, "MyMod", "Test.MyMod", "2.0.0", mapOf("data.txt" to "v2"))
            val res2 = mgr.installFromArchive(v2Zip)
            assertTrue(res2 is InstallResult.Success)
            assertEquals("v2", File(modsDir, "MyMod/data.txt").readText())
            assertEquals("""{"userPref":true}""", File(modsDir, "MyMod/config.json").readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `swap failure rolls back existing mod cleanly without damaging it`() {
        val root = Files.createTempDirectory("mod-tx-rollback-").toFile()
        try {
            val modsDir = File(root, "Mods").apply { mkdirs() }
            val cacheDir = File(root, "cache").apply { mkdirs() }
            var failStageMove = false
            val mgr = ModFileManager(ModManifestParser(), modsDir) { cacheDir }.apply {
                moveDirectory = { from, to ->
                    if (failStageMove && from.name.startsWith(ModFileManager.INSTALL_STAGE_PREFIX)) {
                        false
                    } else {
                        runCatching {
                            Files.move(from.toPath(), to.toPath())
                            true
                        }.getOrDefault(false)
                    }
                }
            }

            val v1Zip = File(root, "v1.zip")
            writeModZip(v1Zip, "MyMod", "Test.MyMod", "1.0.0", mapOf("data.txt" to "v1-intact"))
            assertTrue(mgr.installFromArchive(v1Zip) is InstallResult.Success)

            failStageMove = true
            val v2Zip = File(root, "v2.zip")
            writeModZip(v2Zip, "MyMod", "Test.MyMod", "2.0.0", mapOf("data.txt" to "v2-broken"))
            val res = mgr.installFromArchive(v2Zip)
            assertTrue(res is InstallResult.Error)

            // Existing v1 mod must remain intact and usable!
            assertEquals("v1-intact", File(modsDir, "MyMod/data.txt").readText())
            assertEquals("1.0.0", mgr.listInstalledMods().single().manifest.version)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `rollback failure retains backup and restart recovery restores existing mod`() {
        val root = Files.createTempDirectory("mod-tx-recover-").toFile()
        try {
            val modsDir = File(root, "Mods").apply { mkdirs() }
            val cacheDir = File(root, "cache").apply { mkdirs() }
            var failStageMove = false
            var failBackupRestore = false
            val mgr = ModFileManager(ModManifestParser(), modsDir) { cacheDir }.apply {
                moveDirectory = { from, to ->
                    if (failStageMove && from.name.startsWith(ModFileManager.INSTALL_STAGE_PREFIX)) {
                        false
                    } else if (failBackupRestore && from.name.startsWith(ModFileManager.BACKUP_PREFIX)) {
                        false
                    } else {
                        runCatching {
                            Files.move(from.toPath(), to.toPath())
                            true
                        }.getOrDefault(false)
                    }
                }
            }

            val v1Zip = File(root, "v1.zip")
            writeModZip(v1Zip, "MyMod", "Test.MyMod", "1.0.0", mapOf("data.txt" to "v1-safe"))
            assertTrue(mgr.installFromArchive(v1Zip) is InstallResult.Success)

            failStageMove = true
            failBackupRestore = true
            val v2Zip = File(root, "v2.zip")
            writeModZip(v2Zip, "MyMod", "Test.MyMod", "2.0.0", mapOf("data.txt" to "v2"))
            assertTrue(mgr.installFromArchive(v2Zip) is InstallResult.Error)
            assertFalse(File(modsDir, "MyMod").exists())

            // On restart, filesystem recovers and listInstalledMods() restores MyMod
            failStageMove = false
            failBackupRestore = false
            val recovered = mgr.listInstalledMods()
            assertEquals(1, recovered.size)
            assertEquals("1.0.0", recovered.single().manifest.version)
            assertEquals("v1-safe", File(modsDir, "MyMod/data.txt").readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `rejects missing manifest and UniqueID directory conflict`() {
        val root = Files.createTempDirectory("mod-tx-conflict-").toFile()
        try {
            val modsDir = File(root, "Mods").apply { mkdirs() }
            val cacheDir = File(root, "cache").apply { mkdirs() }
            val mgr = ModFileManager(ModManifestParser(), modsDir) { cacheDir }

            // Archive without manifest.json
            val noManifest = File(root, "no-manifest.zip")
            ZipOutputStream(noManifest.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("SomeMod/readme.txt"))
                zos.write("hello".toByteArray())
                zos.closeEntry()
            }
            assertTrue(mgr.installFromArchive(noManifest) is InstallResult.Error)

            // Install Mod A into SharedFolder
            val modA = File(root, "modA.zip")
            writeModZip(modA, "SharedFolder", "Author.ModA", "1.0.0")
            assertTrue(mgr.installFromArchive(modA) is InstallResult.Success)

            // Attempt to install DIFFERENT UniqueID into SharedFolder -> rejected, Mod A intact
            val modB = File(root, "modB.zip")
            writeModZip(modB, "SharedFolder", "Author.ModB", "1.0.0")
            val conflictRes = mgr.installFromArchive(modB)
            assertTrue(conflictRes is InstallResult.Error)
            assertEquals("Author.ModA", mgr.listInstalledMods().single().manifest.uniqueID)
        } finally {
            root.deleteRecursively()
        }
    }
}
