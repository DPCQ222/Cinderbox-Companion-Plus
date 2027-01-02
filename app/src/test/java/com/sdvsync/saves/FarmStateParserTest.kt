package com.sdvsync.saves

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FarmStateParserTest {

    @Test
    fun `parses Farm, Greenhouse, Cellar, Shed, Coop, FishPond cleanly without cross-location mixing`() {
        val xml = """
            <SaveGame xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
              <currentSeason>summer</currentSeason>
              <dayOfMonth>14</dayOfMonth>
              <year>2</year>
              <gameVersion>1.6.15</gameVersion>
              <whichFarm>MeadowlandsFarm</whichFarm>
              <dailyLuck>0.065</dailyLuck>
              <locationWeather>
                <item>
                  <key><string>Default</string></key>
                  <value><weatherForTomorrow>Rain</weatherForTomorrow></value>
                </item>
              </locationWeather>
              <locations>
                <GameLocation xsi:type="Farm">
                  <name>Farm</name>
                  <terrainFeatures>
                    <item>
                      <key><Vector2><X>20</X><Y>30</Y></Vector2></key>
                      <value>
                        <TerrainFeature xsi:type="HoeDirt">
                          <state>1</state>
                          <crop>
                            <indexOfHarvest>268</indexOfHarvest>
                            <currentPhase>5</currentPhase>
                            <dayOfCurrentPhase>0</dayOfCurrentPhase>
                            <phaseDays><int>2</int><int>3</int><int>2</int><int>3</int><int>3</int><int>99999</int></phaseDays>
                            <fullyGrown>true</fullyGrown>
                            <dead>false</dead>
                          </crop>
                        </TerrainFeature>
                      </value>
                    </item>
                    <item>
                      <key><Vector2><X>21</X><Y>30</Y></Vector2></key>
                      <value>
                        <TerrainFeature xsi:type="HoeDirt">
                          <crop>
                            <indexOfHarvest>254</indexOfHarvest>
                          </crop>
                        </TerrainFeature>
                      </value>
                    </item>
                  </terrainFeatures>
                  <buildings>
                    <Building>
                      <buildingType>Big Shed</buildingType>
                      <tileX>40</tileX><tileY>15</tileY><tilesWide>7</tilesWide><tilesHigh>3</tilesHigh>
                      <indoors xsi:type="Shed">
                        <objects>
                          <item>
                            <key><Vector2><X>3</X><Y>4</Y></Vector2></key>
                            <value>
                              <Object>
                                <name>Keg</name>
                                <ItemId>(BC)12</ItemId>
                                <readyForHarvest>true</readyForHarvest>
                                <minutesUntilReady>0</minutesUntilReady>
                                <heldObject><name>Starfruit Wine</name><ItemId>(O)348</ItemId></heldObject>
                              </Object>
                            </value>
                          </item>
                        </objects>
                      </indoors>
                    </Building>
                    <Building>
                      <buildingType>Deluxe Coop</buildingType>
                      <tileX>50</tileX><tileY>18</tileY><tilesWide>6</tilesWide><tilesHigh>3</tilesHigh>
                      <indoors xsi:type="AnimalHouse">
                        <animals>
                          <item>
                            <value>
                              <FarmAnimal>
                                <name>Clucky</name>
                                <type>White Chicken</type>
                                <happiness>240</happiness>
                                <friendshipTowardFarmer>800</friendshipTowardFarmer>
                                <wasPet>false</wasPet>
                                <wasAutoPet>false</wasAutoPet>
                              </FarmAnimal>
                            </value>
                          </item>
                          <item>
                            <value>
                              <FarmAnimal>
                                <name>Quackers</name>
                                <type>Duck</type>
                                <happiness>255</happiness>
                                <friendshipTowardFarmer>1000</friendshipTowardFarmer>
                                <wasPet>false</wasPet>
                                <wasAutoPet>true</wasAutoPet>
                              </FarmAnimal>
                            </value>
                          </item>
                        </animals>
                      </indoors>
                    </Building>
                    <Building>
                      <buildingType>Fish Pond</buildingType>
                      <tileX>60</tileX><tileY>20</tileY><tilesWide>5</tilesWide><tilesHigh>5</tilesHigh>
                      <fishType>(O)698</fishType>
                      <currentOccupants>7</currentOccupants>
                      <maxOccupants>10</maxOccupants>
                    </Building>
                  </buildings>
                </GameLocation>
                <GameLocation xsi:type="Greenhouse">
                  <name>Greenhouse</name>
                  <terrainFeatures>
                    <item>
                      <key><Vector2><X>5</X><Y>12</Y></Vector2></key>
                      <value>
                        <TerrainFeature xsi:type="HoeDirt">
                          <state>1</state>
                          <crop>
                            <indexOfHarvest>454</indexOfHarvest>
                            <currentPhase>5</currentPhase>
                            <dayOfCurrentPhase>0</dayOfCurrentPhase>
                            <phaseDays><int>2</int><int>7</int><int>7</int><int>7</int><int>5</int><int>99999</int></phaseDays>
                            <fullyGrown>true</fullyGrown>
                          </crop>
                        </TerrainFeature>
                      </value>
                    </item>
                  </terrainFeatures>
                </GameLocation>
                <GameLocation xsi:type="Cellar">
                  <name>Cellar</name>
                  <objects>
                    <item>
                      <key><Vector2><X>4</X><Y>8</Y></Vector2></key>
                      <value>
                        <Object>
                          <name>Cask</name>
                          <ItemId>(BC)163</ItemId>
                          <readyForHarvest>false</readyForHarvest>
                          <minutesUntilReady>4200</minutesUntilReady>
                          <heldObject><name>Ancient Fruit Wine</name><ItemId>(O)348</ItemId></heldObject>
                        </Object>
                      </value>
                    </item>
                  </objects>
                </GameLocation>
              </locations>
            </SaveGame>
        """.trimIndent()

        val tempFile = Files.createTempFile("sdv-farm-test-", ".xml").toFile()
        try {
            tempFile.writeText(xml)
            val snap = FarmStateParser.parseFileReadOnly(tempFile)

            assertEquals(DataIntegrity.VERIFIED, snap.integrity)
            assertEquals(snap.sourceSha256, snap.postParseSha256)
            assertEquals(FarmType.MEADOWLANDS, snap.farmType)
            assertEquals(TomorrowWeather.RAIN, snap.tomorrowWeather)
            assertEquals(3, snap.buildings.size)

            // Farm crops: 1 READY, 1 UNKNOWN (missing phaseDays & fullyGrown)
            val farmLoc = snap.farmLocation
            assertNotNull(farmLoc)
            assertEquals(1, snap.briefing.farmReadyCrops)
            assertEquals(1, snap.briefing.unknownCrops)

            // Greenhouse isolated
            val ghLoc = snap.greenhouseLocation
            assertNotNull(ghLoc)
            assertEquals(1, snap.briefing.greenhouseReadyCrops)

            // Cellar isolated (not mixed with Big Shed)
            val cellar = snap.cellarLocation
            assertNotNull(cellar)
            assertEquals(1, cellar!!.machines.size)
            assertEquals("Cask", cellar.machines[0].machineName)
            assertTrue(cellar.machines[0].isRemainingTimeReliable)
            assertEquals(4200, cellar.machines[0].minutesUntilReady)

            // Big Shed interior isolated
            val shedBuilding = snap.buildings.first { it.locationKind == LocationKind.BIG_SHED }
            val shedInterior = snap.locationById(shedBuilding.interiorLocationId)
            assertNotNull(shedInterior)
            assertEquals(1, shedInterior!!.machines.size)
            assertEquals(true, shedInterior.machines[0].readyForHarvest)

            // Coop animals preserve wasPet and wasAutoPet separately
            val coopBuilding = snap.buildings.first { it.locationKind == LocationKind.COOP }
            val coopInterior = snap.locationById(coopBuilding.interiorLocationId)!!
            assertEquals(2, coopInterior.animals.size)
            assertEquals(1, snap.briefing.unpettedAnimals.size) // Only Clucky; Quackers wasAutoPet=true
            assertEquals("Clucky", snap.briefing.unpettedAnimals[0].name)

            // Fish Pond
            val pond = snap.buildings.first { it.locationKind == LocationKind.FISH_POND }
            assertEquals("698", pond.fishTypeId)
            assertEquals(7, pond.currentOccupants)
            assertEquals(10, pond.maxOccupants)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `rejects XXE doctype safely and marks custom farm types as CUSTOM_OR_UNKNOWN`() {
        val xxeXml = """
            <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <SaveGame><whichFarm>&xxe;</whichFarm></SaveGame>
        """.trimIndent()
        val xxeSnap = FarmStateParser.parseBytesReadOnly(xxeXml.toByteArray())
        assertEquals(DataIntegrity.ERROR, xxeSnap.integrity)

        val customXml = """
            <SaveGame>
              <whichFarm>FlashShifter.StardewValleyExpandedCP_GrandpasFarm</whichFarm>
              <locations><GameLocation><name>Farm</name></GameLocation></locations>
            </SaveGame>
        """.trimIndent()
        val customSnap = FarmStateParser.parseBytesReadOnly(customXml.toByteArray())
        assertEquals(FarmType.CUSTOM_OR_UNKNOWN, customSnap.farmType)
        assertFalse(customSnap.farmType.isVanillaTemplate)
        assertEquals(DataIntegrity.PARTIAL, customSnap.integrity)
    }

    @Test
    fun `m1_5 real local Stardew saves verification when present on host`() {
        val appData = System.getenv("APPDATA") ?: return
        val savesDir = File(appData, "StardewValley/Saves")
        if (!savesDir.isDirectory) return
        val saveFolders = savesDir.listFiles()?.filter { it.isDirectory }.orEmpty()
        if (saveFolders.isEmpty()) return

        for (folder in saveFolders) {
            val mainFile = File(folder, folder.name)
            if (!mainFile.isFile) continue
            val snap = FarmStateParser.parseFileReadOnly(mainFile)
            val shedCount = snap.locations.filter {
                it.kind == LocationKind.SHED || it.kind == LocationKind.BIG_SHED
            }.sumOf { it.machines.size }
            val shaOk = snap.sourceSha256 == snap.postParseSha256
            println(
                "[M1.5] ${folder.name}: integrity=${snap.integrity}, shaMatch=$shaOk, " +
                    "v=${snap.saveGameVersion}, farmType=${snap.farmType}, weather=${snap.tomorrowWeather}, " +
                    "buildings=${snap.buildings.size}, locations=${snap.locations.size}, " +
                    "farmCrops=${snap.farmLocation?.crops?.size ?: 0}, " +
                    "ready=${snap.briefing.farmReadyCrops}, dead=${snap.briefing.deadCrops}, " +
                    "ghCrops=${snap.greenhouseLocation?.crops?.size ?: 0}, " +
                    "cellar=${snap.cellarLocation?.machines?.size ?: 0}, shed=$shedCount, " +
                    "animals=${snap.briefing.totalAnimals}(unpet=${snap.briefing.unpettedAnimals.size})"
            )
            assertEquals(snap.sourceSha256, snap.postParseSha256)
            assertTrue(snap.integrity == DataIntegrity.VERIFIED || snap.integrity == DataIntegrity.PARTIAL)
            assertNotNull(snap.farmLocation)
        }
    }
}
