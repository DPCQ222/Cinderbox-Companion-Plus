package com.sdvsync.mods

import com.sdvsync.cinderbox.SmapiLogAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentPatcherAndTimingTest {

    @Test
    fun `content patcher analyzer detects overlapping Load and EditImage targets with JSON5 comments`() {
        val modA = """
            {
              // Comment line
              "Format": "2.0.0",
              "Changes": [
                { "Action": "Load", "Target": "Portraits/Abigail, Portraits/Penny", "FromFile": "a.png", },
              ]
            }
        """.trimIndent()
        val modB = """
            {
              /* Block comment */
              "Format": "2.0.0",
              "Changes": [
                { "Action": "EditImage", "Target": "Portraits\\Abigail", "FromFile": "b.png" }
              ]
            }
        """.trimIndent()

        val conflicts = ContentPatcherConflictAnalyzer.analyzeContentJsonPairs(
            listOf("PortraitPackA" to modA, "PortraitPackB" to modB)
        )
        assertEquals(1, conflicts.size)
        assertEquals("portraits/abigail", conflicts[0].targetAsset)
        assertEquals(ConflictSeverity.HIGH, conflicts[0].severity)
        assertEquals(listOf("PortraitPackA", "PortraitPackB"), conflicts[0].modNames)
    }

    @Test
    fun `smapi log analyzer ranks slowest startup mods`() {
        val log = """
            [10:00:00 INFO  SMAPI] Starting SMAPI
            [10:00:01 DEBUG Stardew Valley Expanded] Loading maps...
            [10:00:06 DEBUG Ridgeside Village] Loading NPCs...
            [10:00:08 INFO  Content Patcher] Applied patches (took 1800 ms)
            [10:00:09 INFO  SMAPI] Type 'help' for help, or 'help <cmd>' for a command's usage
        """.trimIndent()

        val timings = SmapiLogAnalyzer.analyzeStartupTimings(log)
        assertTrue(timings.isNotEmpty())
        assertEquals("Stardew Valley Expanded", timings[0].modName)
        assertEquals(5000L, timings[0].durationMs)
    }
}
