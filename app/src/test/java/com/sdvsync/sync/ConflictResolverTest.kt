package com.sdvsync.sync

import com.sdvsync.saves.SaveMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConflictResolverTest {
    private fun meta(
        farmer: String = "Farmer",
        year: Int = 1,
        season: Int = 0,
        day: Int = 10,
        version: String = "1.6.15"
    ) = SaveMetadata(
        farmerName = farmer,
        farmName = "Test",
        dayOfMonth = day,
        season = season,
        year = year,
        gameVersion = version,
        millisecondsPlayed = 5000L,
        uniqueId = "123"
    )

    @Test
    fun `decideSyncDirection handles single-sided and empty saves`() {
        val sample = meta()
        assertEquals(SyncDirection.PULL, decideSyncDirection(sample, null))
        assertEquals(SyncDirection.PUSH, decideSyncDirection(null, sample))
        assertEquals(SyncDirection.SKIP, decideSyncDirection(null, null))
    }

    @Test
    fun `decideSyncDirection compares progress and detects same-day conflicts`() {
        val day10 = meta(day = 10)
        val day15 = meta(day = 15)
        val day10OtherFarmer = meta(farmer = "Other", day = 10)
        val day10OtherVersion = meta(day = 10, version = "1.5.6")

        assertEquals(SyncDirection.PULL, decideSyncDirection(day15, day10))
        assertEquals(SyncDirection.PUSH, decideSyncDirection(day10, day15))
        assertEquals(SyncDirection.SKIP, decideSyncDirection(day10, day10))
        assertEquals(SyncDirection.CONFLICT, decideSyncDirection(day10, day10OtherFarmer))
        assertEquals(SyncDirection.CONFLICT, decideSyncDirection(day10, day10OtherVersion))
    }

    @Test
    fun `isCloudVersionNewerMajorMinor flags only newer major or minor versions`() {
        assertTrue(isCloudVersionNewerMajorMinor("1.6.15", "1.5.6"))
        assertTrue(isCloudVersionNewerMajorMinor("2.0.0", "1.6.15"))
        assertFalse(isCloudVersionNewerMajorMinor("1.6.15", "1.6.14"))
        assertFalse(isCloudVersionNewerMajorMinor("1.5.6", "1.6.15"))
        assertFalse(isCloudVersionNewerMajorMinor("1.6.15", null))
        assertFalse(isCloudVersionNewerMajorMinor("invalid", "1.6.15"))
    }
}
