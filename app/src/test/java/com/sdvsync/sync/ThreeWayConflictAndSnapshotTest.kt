package com.sdvsync.sync

import com.sdvsync.saves.SaveMetadata
import com.sdvsync.saves.computeCombinedSaveHash
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ThreeWayConflictAndSnapshotTest {

    private fun meta(day: Int, version: String = "1.6.15", farmer: String = "Sakura") = SaveMetadata(
        farmerName = farmer,
        farmName = "Starlight",
        dayOfMonth = day,
        season = 1,
        year = 2,
        gameVersion = version,
        millisecondsPlayed = 5000L,
        uniqueId = "12345"
    )

    @Test
    fun `detects two-way divergence as CONFLICT even when cloud has more daysPlayed`() {
        val result = decideThreeWaySyncDirection(
            localHash = "hash-local-new",
            cloudHash = "hash-cloud-new",
            baselineHash = "hash-base",
            cloudMeta = meta(day = 10),
            localMeta = meta(day = 8)
        )
        assertEquals(SyncDirection.CONFLICT, result)
    }

    @Test
    fun `without baseline returns CONFLICT even when local or cloud has higher daysPlayed`() {
        // Local has more daysPlayed, no baseline -> must NOT auto-overwrite cloud
        assertEquals(
            SyncDirection.CONFLICT,
            decideThreeWaySyncDirection(
                localHash = "hash-local",
                cloudHash = "hash-cloud",
                baselineHash = null,
                cloudMeta = meta(day = 5),
                localMeta = meta(day = 12)
            )
        )
        // Cloud has more daysPlayed, no baseline -> must NOT auto-overwrite local
        assertEquals(
            SyncDirection.CONFLICT,
            decideThreeWaySyncDirection(
                localHash = "hash-local",
                cloudHash = "hash-cloud",
                baselineHash = null,
                cloudMeta = meta(day = 15),
                localMeta = meta(day = 5)
            )
        )
    }

    @Test
    fun `missing local or cloud metadata or unreadable hash returns CONFLICT when both sides exist`() {
        assertEquals(
            SyncDirection.CONFLICT,
            decideThreeWaySyncDirection(
                localHash = "hash-local",
                cloudHash = "hash-cloud",
                baselineHash = "hash-local",
                cloudMeta = null,
                localMeta = meta(day = 7)
            )
        )
        assertEquals(
            SyncDirection.CONFLICT,
            decideThreeWaySyncDirection(
                localHash = "hash-local",
                cloudHash = "hash-cloud",
                baselineHash = "hash-cloud",
                cloudMeta = meta(day = 7),
                localMeta = null
            )
        )
        assertEquals(
            SyncDirection.CONFLICT,
            decideThreeWaySyncDirection(
                localHash = null,
                cloudHash = "hash-cloud",
                baselineHash = "hash-base",
                cloudMeta = meta(day = 7),
                localMeta = meta(day = 7)
            )
        )
    }

    @Test
    fun `detects clean local-only and cloud-only changes against baseline`() {
        assertEquals(
            SyncDirection.PUSH,
            decideThreeWaySyncDirection(
                localHash = "hash-local-new",
                cloudHash = "hash-base",
                baselineHash = "hash-base",
                cloudMeta = meta(day = 7),
                localMeta = meta(day = 8)
            )
        )
        assertEquals(
            SyncDirection.PULL,
            decideThreeWaySyncDirection(
                localHash = "hash-base",
                cloudHash = "hash-cloud-new",
                baselineHash = "hash-base",
                cloudMeta = meta(day = 8),
                localMeta = meta(day = 7)
            )
        )
        assertEquals(
            SyncDirection.SKIP,
            decideThreeWaySyncDirection(
                localHash = "hash-same",
                cloudHash = "hash-same",
                baselineHash = "hash-old",
                cloudMeta = meta(day = 8),
                localMeta = meta(day = 8)
            )
        )
    }

    @Test
    fun `computeCombinedSaveHash reflects file set changes and is order-independent`() {
        val h1 = computeCombinedSaveHash(mapOf("SaveGameInfo" to "aaa", "Farm_123" to "bbb"))
        val h2 = computeCombinedSaveHash(mapOf("Farm_123" to "bbb", "SaveGameInfo" to "aaa"))
        val hExtra = computeCombinedSaveHash(
            mapOf("Farm_123" to "bbb", "SaveGameInfo" to "aaa", "Farm_123_old" to "ccc")
        )
        assertEquals(h1, h2)
        assertNotEquals(h1, hExtra)
    }
}
