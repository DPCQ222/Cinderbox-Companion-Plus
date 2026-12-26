package com.sdvsync.autosync

import com.sdvsync.saves.LocalSave
import com.sdvsync.saves.SaveMetadata
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoSyncConfigTest {
    @Test
    fun `default config is manual and enforces WorkManager 15-minute minimum`() {
        val defaultConfig = AutoSyncConfig()
        assertEquals(AutoSyncTriggerMode.MANUAL, defaultConfig.triggerMode)
        assertFalse(defaultConfig.isEnabled)
        assertTrue(defaultConfig.wifiOnly)
        assertFalse(defaultConfig.launchCinderboxAfterSync)

        val tooShort = AutoSyncConfig(
            triggerMode = AutoSyncTriggerMode.PERIODIC_BACKGROUND,
            intervalMinutes = 5L
        )
        assertTrue(tooShort.isEnabled)
        assertEquals(15L, tooShort.normalizedIntervalMinutes())
    }

    @Test
    fun `unknown persisted enum values safely fall back to defaults`() {
        assertEquals(AutoSyncTriggerMode.MANUAL, parseAutoSyncTriggerMode("FUTURE_UNKNOWN"))
        assertEquals(AutoSyncTriggerMode.MANUAL, parseAutoSyncTriggerMode(null))
        assertEquals(
            AutoSyncTriggerMode.PERIODIC_BACKGROUND,
            parseAutoSyncTriggerMode("PERIODIC_BACKGROUND")
        )
        assertEquals(
            AutoSyncTriggerMode.ON_GAME_CLOSE_SHIZUKU,
            parseAutoSyncTriggerMode("ON_GAME_CLOSE_SHIZUKU")
        )
        assertEquals(AutoSyncDirectionPolicy.PUSH_ONLY, parseAutoSyncDirectionPolicy("FUTURE_POLICY"))
    }

    @Test
    fun `filterWhitelistedSaves returns all when empty and filters when configured`() {
        val metaA = SaveMetadata(
            farmerName = "A",
            farmName = "FarmA",
            dayOfMonth = 1,
            season = 0,
            year = 1,
            gameVersion = "1.6.15",
            millisecondsPlayed = 1000L,
            uniqueId = "111"
        )
        val metaB = SaveMetadata(
            farmerName = "B",
            farmName = "FarmB",
            dayOfMonth = 2,
            season = 0,
            year = 1,
            gameVersion = "1.6.15",
            millisecondsPlayed = 2000L,
            uniqueId = "222"
        )
        val saveA = LocalSave("FarmA_111", metaA, File("/tmp/FarmA_111"))
        val saveB = LocalSave("FarmB_222", metaB, File("/tmp/FarmB_222"))
        val all = listOf(saveA, saveB)

        assertEquals(all, AutoSyncConfig().filterWhitelistedSaves(all))
        val filtered = AutoSyncConfig(whitelistedSaves = setOf("FarmB_222")).filterWhitelistedSaves(all)
        assertEquals(listOf(saveB), filtered)
    }
}
