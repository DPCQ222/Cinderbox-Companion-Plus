package com.sdvsync.mods

import com.sdvsync.mods.models.ContentPackFor
import com.sdvsync.mods.models.InstalledMod
import com.sdvsync.mods.models.ModDependency
import com.sdvsync.mods.models.ModManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModDependencyAnalyzerTest {
    private fun mod(
        id: String,
        folder: String = id,
        enabled: Boolean = true,
        contentPackFor: String? = null,
        deps: List<ModDependency> = emptyList()
    ) = InstalledMod(
        manifest = ModManifest(
            name = id,
            author = "Author",
            version = "1.0.0",
            uniqueID = id,
            description = "",
            contentPackFor = contentPackFor?.let { ContentPackFor(it) },
            dependencies = deps
        ),
        folderName = folder,
        folderPath = "/Mods/$folder",
        enabled = enabled
    )

    @Test
    fun `detects missing, disabled, and duplicate required dependencies`() {
        val mods = listOf(
            mod(
                id = "Pack.A",
                contentPackFor = "Pathoschild.ContentPatcher",
                deps = listOf(
                    ModDependency("Missing.Lib", isRequired = true),
                    ModDependency("Optional.Lib", isRequired = false)
                )
            ),
            mod(id = "Pathoschild.ContentPatcher", folder = ".ContentPatcher", enabled = false),
            mod(id = "Dup.Mod", folder = "Dup1", enabled = true),
            mod(id = "dup.mod", folder = "Dup2", enabled = true)
        )

        val diagnostics = analyzeModDiagnostics(mods)

        val packDiag = requireNotNull(diagnostics["Pack.A"])
        assertEquals(listOf("Missing.Lib"), packDiag.missingRequiredDependencies)
        assertEquals(listOf("Pathoschild.ContentPatcher"), packDiag.disabledRequiredDependencies)
        assertFalse(packDiag.duplicateUniqueId)

        assertTrue(diagnostics["Dup.Mod"]?.duplicateUniqueId == true)
        assertTrue(diagnostics["dup.mod"]?.duplicateUniqueId == true)
        assertFalse(diagnostics.containsKey("Pathoschild.ContentPatcher"))
    }
}
