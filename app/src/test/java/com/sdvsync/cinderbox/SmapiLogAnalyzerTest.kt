package com.sdvsync.cinderbox

import com.sdvsync.mods.models.InstalledMod
import com.sdvsync.mods.models.ModManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmapiLogAnalyzerTest {

    @Test
    fun `analyze extracts skipped mods with causes and aggregates runtime errors`() {
        val sampleLog = """
            [12:00:01 INFO  SMAPI] Loaded 10 mods:
            [12:00:02 ERROR SMAPI]    Skipped mods
            [12:00:02 ERROR SMAPI]    --------------------------------------------------
            [12:00:02 ERROR SMAPI]       - MyCoolMod 1.2.0 because it requires mods which aren't installed (Pathoschild.ContentPatcher, spacechase0.SpaceCore).
            [12:00:02 ERROR SMAPI]       - OldMod 0.9.0 because it's no longer compatible. Please check for a new version.
            [12:00:02 ERROR SMAPI]       - DupMod 1.0.0 because you have multiple copies of this mod installed.
            [12:00:05 INFO  SMAPI] Type 'help' for help.
            [12:01:10 ERROR Tractor Mod] NullReferenceException in OnUpdateTicked
            [12:01:11 ERROR Tractor Mod] NullReferenceException in OnUpdateTicked
            [12:01:12 ERROR SMAPI] Generic SMAPI error should not create mod entry
        """.trimIndent()

        val installed = listOf(
            InstalledMod(
                manifest = ModManifest(
                    name = "Tractor Mod",
                    author = "Pathoschild",
                    version = "4.20.0",
                    description = "Lets you buy a tractor.",
                    uniqueID = "Pathoschild.TractorMod"
                ),
                folderName = "TractorMod",
                folderPath = "/Mods/TractorMod",
                enabled = true
            )
        )

        val diagnostics = SmapiLogAnalyzer.analyze(sampleLog, installed)
        assertEquals(4, diagnostics.size)

        val missingDep = diagnostics[0]
        assertEquals("MyCoolMod", missingDep.modName)
        assertEquals(SmapiDiagnosticKind.MISSING_DEPENDENCY, missingDep.kind)
        assertEquals("Pathoschild.ContentPatcher", missingDep.missingDependencyId)
        assertEquals("1915", missingDep.suggestedNexusModId)

        assertEquals(SmapiDiagnosticKind.INCOMPATIBLE_VERSION, diagnostics[1].kind)
        assertEquals(SmapiDiagnosticKind.DUPLICATE_MOD, diagnostics[2].kind)

        val runtime = diagnostics[3]
        assertEquals("Tractor Mod", runtime.modName)
        assertEquals(SmapiDiagnosticKind.RUNTIME_ERROR, runtime.kind)
        assertEquals(2, runtime.errorCount)
        assertEquals("Pathoschild.TractorMod", runtime.matchedUniqueId)
        assertTrue(runtime.detail.contains("NullReferenceException"))
    }
}
