package com.sdvsync.saves

import com.sdvsync.ui.components.FarmMapLayerFlags
import com.sdvsync.ui.components.FarmPixelMapRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StardewDictionaryAndMapTest {

    @Test
    fun `dictionary localizes machines, locations, buildings, and formats in-game minutes`() {
        assertEquals("小桶", StardewDictionary.machineName("Keg", isChinese = true))
        assertEquals("树液采集器", StardewDictionary.machineName("Tapper", isChinese = true))
        assertEquals("熔炉", StardewDictionary.machineName("Furnace", isChinese = true))
        assertEquals("压酪机", StardewDictionary.machineName("Cheese Press", isChinese = true))
        assertEquals("木桶", StardewDictionary.machineName("Cask", isChinese = true))

        assertEquals("煤矿森林", StardewDictionary.locationDisplayName("Forest", LocationKind.OTHER, isChinese = true))
        assertEquals("农场室外", StardewDictionary.locationDisplayName("Farm", LocationKind.FARM, isChinese = true))
        assertEquals("大棚#2", StardewDictionary.buildingShortLabel("Shed", 2, isChinese = true))

        assertEquals("约 3天 (4800m)", StardewDictionary.formatInGameMinutes(4800, isChinese = true))
        assertEquals("约 1天4小时 (1840m)", StardewDictionary.formatInGameMinutes(1840, isChinese = true))
        assertEquals("~3d (4800m)", StardewDictionary.formatInGameMinutes(4800, isChinese = false))
    }

    @Test
    fun `pixel map renderer produces valid buffers for vanilla and custom farms and respects layers`() {
        val buildings = listOf(
            FarmBuildingSnapshot("b0", "Farmhouse", LocationKind.OTHER, 59, 12, 9, 5),
            FarmBuildingSnapshot("b1", "Greenhouse", LocationKind.GREENHOUSE, 25, 10, 7, 6),
            FarmBuildingSnapshot("b2", "Shed", LocationKind.SHED, 43, 11, 7, 3),
            FarmBuildingSnapshot("b3", "Coop", LocationKind.COOP, 10, 11, 6, 3),
            FarmBuildingSnapshot("b4", "Fish Pond", LocationKind.FISH_POND, 55, 25, 5, 5)
        )
        val farmLoc = LocationSnapshot(
            id = "loc_farm",
            name = "Farm",
            kind = LocationKind.FARM,
            crops = listOf(
                CropTileSnapshot("loc_farm", 20, 30, "268", "486", CropStatus.READY),
                CropTileSnapshot("loc_farm", 21, 30, "254", "479", CropStatus.GROWING_WATERED),
                CropTileSnapshot("loc_farm", 22, 30, "254", "479", CropStatus.GROWING_DRY),
                CropTileSnapshot("loc_farm", 23, 30, "254", "479", CropStatus.UNKNOWN)
            ),
            fruitTrees = listOf(FruitTreeSnapshot("loc_farm", 30, 30, "634", 4, 2)),
            machines = listOf(
                MachineSnapshot("loc_farm", "Farm", 15, 20, "Tapper", "105", readyForHarvest = true)
            )
        )
        val vanillaSnap = FarmSnapshot(
            dataSource = "test",
            season = 1,
            farmType = FarmType.STANDARD,
            buildings = buildings,
            locations = listOf(farmLoc)
        )

        val fullLayers = FarmMapLayerFlags()
        val noCropsLayers = FarmMapLayerFlags(showCrops = false)
        assertNotEquals(fullLayers.mask, noCropsLayers.mask)

        val bufFull = FarmPixelMapRenderer.renderPixelBuffer(vanillaSnap, fullLayers)
        val bufNoCrops = FarmPixelMapRenderer.renderPixelBuffer(vanillaSnap, noCropsLayers)
        assertEquals(80 * FarmPixelMapRenderer.TILE_PX, bufFull.widthPx)
        assertEquals(65 * FarmPixelMapRenderer.TILE_PX, bufFull.heightPx)
        assertTrue(bufFull.pixels.size == bufFull.widthPx * bufFull.heightPx)
        assertTrue(!bufFull.pixels.contentEquals(bufNoCrops.pixels))

        // Custom farm renders cleanly into generic coordinate grid
        val customSnap = vanillaSnap.copy(farmType = FarmType.CUSTOM_OR_UNKNOWN)
        val bufCustom = FarmPixelMapRenderer.renderPixelBuffer(customSnap, fullLayers)
        assertTrue(!bufFull.pixels.contentEquals(bufCustom.pixels))
    }
}
