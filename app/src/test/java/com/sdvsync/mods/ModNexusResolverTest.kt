package com.sdvsync.mods

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModNexusResolverTest {

    @Test
    fun `parseNexusModIdFromUrl extracts numeric id from urls and update keys`() {
        assertEquals(
            "1915",
            ModNexusResolver.parseNexusModIdFromUrl("https://www.nexusmods.com/stardewvalley/mods/1915?tab=files")
        )
        assertEquals(
            "3753",
            ModNexusResolver.parseNexusModIdFromUrl("nexusmods.com/stardewvalley/mods/3753")
        )
        assertEquals("5098", ModNexusResolver.parseNexusModIdFromUrl("Nexus:5098"))
        assertNull(ModNexusResolver.parseNexusModIdFromUrl("Content Patcher"))
    }

    @Test
    fun `resolveKnownNexusId matches core frameworks by unique id or name`() {
        assertEquals("1915", ModNexusResolver.resolveKnownNexusId("Pathoschild.ContentPatcher"))
        assertEquals("1348", ModNexusResolver.resolveKnownNexusId("spacechase0.spacecore"))
        assertEquals("3231", ModNexusResolver.resolveKnownNexusId("Farm Type Manager"))
        assertNull(ModNexusResolver.resolveKnownNexusId("Unknown.NonExistentMod"))
    }
}
