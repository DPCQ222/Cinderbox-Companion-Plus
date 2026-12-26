package com.sdvsync.cinderbox

import org.junit.Assert.assertEquals
import org.junit.Test

class SmapiLogServiceTest {
    @Test
    fun `parseSmapiLogLines classifies levels and indented stack trace continuations`() {
        val sample = """
            [12:00:01 INFO  SMAPI] SMAPI 4.1.0 with Stardew Valley 1.6.15
            [12:00:02 WARN  Content Patcher] Deprecation notice
            [12:00:03 ERROR BrokenMod] Failed to load asset
               at BrokenMod.Entry()
            [12:00:04 TRACE SMAPI] Loaded 12 mods
        """.trimIndent()

        val parsed = parseSmapiLogLines(sample)
        assertEquals(5, parsed.size)
        assertEquals(SmapiLogLevel.INFO, parsed[0].level)
        assertEquals(SmapiLogLevel.WARN, parsed[1].level)
        assertEquals(SmapiLogLevel.ERROR, parsed[2].level)
        assertEquals(SmapiLogLevel.ERROR, parsed[3].level)
        assertEquals(SmapiLogLevel.TRACE, parsed[4].level)
    }
}
