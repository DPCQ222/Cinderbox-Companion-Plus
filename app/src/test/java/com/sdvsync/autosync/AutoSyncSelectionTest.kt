package com.sdvsync.autosync

import com.sdvsync.saves.LocalSave
import com.sdvsync.saves.SaveMetadata
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoSyncSelectionTest {
    @Test
    fun `pidof command monitors both Cinderbox and official Stardew Valley`() {
        val cmd = GameProcessMonitor.buildPidofCommand()
        assertTrue(cmd.contains("com.game.cinderbox"))
        assertTrue(cmd.contains("com.chucklefish.stardewvalley"))
    }

    private fun testMeta(name: String, year: Int, dayOfMonth: Int): SaveMetadata = SaveMetadata(
        farmerName = name,
        farmName = name,
        dayOfMonth = dayOfMonth,
        season = 0,
        year = year,
        gameVersion = "1.6.15",
        millisecondsPlayed = 1000L,
        uniqueId = name
    )

    @Test
    fun `selectMostRecentSave prefers most recently modified save over higher daysPlayed`() {
        val olderYear5 = LocalSave(
            folderName = "OldFarm_111",
            metadata = testMeta(name = "Old", year = 5, dayOfMonth = 15),
            directory = File("/tmp/OldFarm_111")
        )
        val newerYear1 = LocalSave(
            folderName = "NewFarm_222",
            metadata = testMeta(name = "New", year = 1, dayOfMonth = 12),
            directory = File("/tmp/NewFarm_222")
        )

        val selected = selectMostRecentSave(listOf(olderYear5, newerYear1)) { save ->
            if (save.folderName == "NewFarm_222") 2_000L else 1_000L
        }

        assertEquals(newerYear1, selected)
    }

    @Test
    fun `selectMostRecentSave falls back to daysPlayed when timestamps are unavailable`() {
        val saveA = LocalSave(
            folderName = "FarmA_1",
            metadata = testMeta(name = "A", year = 1, dayOfMonth = 20),
            directory = File("/tmp/FarmA_1")
        )
        val saveB = LocalSave(
            folderName = "FarmB_2",
            metadata = testMeta(name = "B", year = 2, dayOfMonth = 10),
            directory = File("/tmp/FarmB_2")
        )

        val selected = selectMostRecentSave(listOf(saveA, saveB)) { 0L }

        assertEquals(saveB, selected)
        assertNull(selectMostRecentSave(emptyList()))
    }
}
