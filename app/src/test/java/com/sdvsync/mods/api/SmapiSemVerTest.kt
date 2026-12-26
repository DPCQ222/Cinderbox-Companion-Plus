package com.sdvsync.mods.api

import com.sdvsync.mods.models.SmapiCompatibilityStatus
import com.sdvsync.ui.viewmodels.extractNexusModId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmapiSemVerTest {
    @Test
    fun `isNewerVersion compares semantic versions accurately`() {
        assertTrue(isNewerVersion("1.2.1", "1.2.0"))
        assertTrue(isNewerVersion("v2.0.0", "1.9.9"))
        assertTrue(isNewerVersion("1.2.0", "1.2.0-beta.2"))
        assertTrue(isNewerVersion("1.2.0-beta.10", "1.2.0-beta.2"))
        assertFalse(isNewerVersion("1.2.0", "1.2.0"))
        assertFalse(isNewerVersion("1.2.0-alpha.1", "1.2.0"))
        assertFalse(isNewerVersion("1.1.9", "1.2.0"))
        assertFalse(isNewerVersion("1.2", "1.2.0"))
    }

    @Test
    fun `parseSmapiCompatibilityStatus maps API statuses`() {
        assertEquals(SmapiCompatibilityStatus.OK, parseSmapiCompatibilityStatus("Ok"))
        assertEquals(SmapiCompatibilityStatus.UNOFFICIAL, parseSmapiCompatibilityStatus("Unofficial"))
        assertEquals(SmapiCompatibilityStatus.BROKEN, parseSmapiCompatibilityStatus("Broken"))
        assertEquals(SmapiCompatibilityStatus.BROKEN, parseSmapiCompatibilityStatus("Abandoned"))
        assertEquals(SmapiCompatibilityStatus.OBSOLETE, parseSmapiCompatibilityStatus("Obsolete"))
        assertEquals(SmapiCompatibilityStatus.UNKNOWN, parseSmapiCompatibilityStatus(null))
    }

    @Test
    fun `extractNexusModId parses standard and suffixed Nexus keys`() {
        assertEquals("1915", extractNexusModId("Nexus:1915"))
        assertEquals("1915", extractNexusModId("nexus:1915@Main"))
        assertNull(extractNexusModId("GitHub:Pathoschild/SMAPI"))
        assertNull(extractNexusModId("Nexus:invalid"))
    }
}
