package com.sdvsync.saves

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveDetailsAndAppearanceTest {

    @Test
    fun saveMetadataParserExtractsFarmerAppearanceWithoutNestedCollision() {
        val xml = """
            <Farmer>
              <name>Sakura</name>
              <farmName>Starlight</farmName>
              <dayOfMonthForSaveGame>7</dayOfMonthForSaveGame>
              <seasonForSaveGame>1</seasonForSaveGame>
              <yearForSaveGame>2</yearForSaveGame>
              <gameVersion>1.6.15</gameVersion>
              <millisecondsPlayed>202380000</millisecondsPlayed>
              <uniqueIDForThisGame>440934686</uniqueIDForThisGame>
              <isMale>false</isMale>
              <skin>2</skin>
              <hair>18</hair>
              <accessory>7</accessory>
              <hairstyleColor><R>92</R><G>52</G><B>34</B><A>255</A></hairstyleColor>
              <newEyeColor><R>58</R><G>107</G><B>196</B><A>255</A></newEyeColor>
              <pantsColor><R>59</R><G>92</G><B>140</B><A>255</A></pantsColor>
              <shirtItem>
                <ItemId>1042</ItemId>
                <clothesColor><R>232</R><G>100</G><B>140</B><A>255</A></clothesColor>
              </shirtItem>
              <hat>
                <name>Polka Bow</name>
                <ItemId>11</ItemId>
              </hat>
              <items>
                <Item><name>Parsnip</name></Item>
              </items>
            </Farmer>
        """.trimIndent()

        val meta = SaveMetadataParser().parseFromBytes(xml.toByteArray())
        assertNotNull(meta)
        meta!!
        assertEquals("Sakura", meta.farmerName)
        assertEquals("Starlight", meta.farmName)
        assertFalse(meta.appearance.isMale)
        assertEquals(2, meta.appearance.skin)
        assertEquals(18, meta.appearance.hair)
        assertEquals(7, meta.appearance.accessory)
        assertEquals(FarmerAppearance.composeArgb(92, 52, 34), meta.appearance.hairColorArgb)
        assertEquals(FarmerAppearance.composeArgb(58, 107, 196), meta.appearance.eyeColorArgb)
        assertEquals(FarmerAppearance.composeArgb(232, 100, 140), meta.appearance.shirtColorArgb)
        assertEquals("Polka Bow", meta.appearance.hatName)
        assertEquals("11", meta.appearance.hatId)
    }

    @Test
    fun saveFileParserExtractsDetailedBundlesMuseumAndMilestones() {
        val xml = """
            <SaveGame>
              <currentSeason>summer</currentSeason>
              <dayOfMonth>14</dayOfMonth>
              <year>2</year>
              <gameVersion>1.6.15</gameVersion>
              <goldenWalnuts>42</goldenWalnuts>
              <player>
                <name>Sakura</name>
                <farmName>Starlight</farmName>
                <spouse>Abigail</spouse>
                <money>12500</money>
                <totalMoneyEarned>88000</totalMoneyEarned>
                <farmingLevel>8</farmingLevel>
                <deepestMineLevel>120</deepestMineLevel>
                <maxHealth>145</maxHealth>
                <maxStamina>372</maxStamina>
                <isMale>false</isMale>
                <skin>1</skin>
                <hair>20</hair>
                <mailReceived>
                  <string>CF_Fair</string>
                  <string>CF_Mines</string>
                  <string>CF_Spouse</string>
                </mailReceived>
              </player>
              <bundleData>
                <item>
                  <key><string>Pantry/0</string></key>
                  <value><string>Spring Crops/O 465 20/24 1 0 188 1 0 190 1 0 192 1 0/0/4</string></value>
                </item>
                <item>
                  <key><string>Pantry/3</string></key>
                  <value><string>Quality Crops/BO 15 1/24 5 2 254 5 2 276 5 2 270 5 2/3/3</string></value>
                </item>
                <item>
                  <key><string>Vault/23</string></key>
                  <value><string>2,500/O 220 3/-1 2500 2500/4/1</string></value>
                </item>
              </bundleData>
              <locations>
                <GameLocation>
                  <bundles>
                    <item>
                      <key><int>0</int></key>
                      <value><ArrayOfBoolean><boolean>true</boolean><boolean>true</boolean><boolean>false</boolean><boolean>false</boolean></ArrayOfBoolean></value>
                    </item>
                    <item>
                      <key><int>3</int></key>
                      <value><ArrayOfBoolean><boolean>true</boolean><boolean>true</boolean><boolean>true</boolean><boolean>false</boolean></ArrayOfBoolean></value>
                    </item>
                    <item>
                      <key><int>23</int></key>
                      <value><ArrayOfBoolean><boolean>true</boolean></ArrayOfBoolean></value>
                    </item>
                  </bundles>
                  <museumPieces>
                    <item><key><Vector2><X>1</X><Y>1</Y></Vector2></key><value><string>(O)107</string></value></item>
                    <item><key><Vector2><X>2</X><Y>1</Y></Vector2></key><value><string>74</string></value></item>
                  </museumPieces>
                </GameLocation>
              </locations>
            </SaveGame>
        """.trimIndent()

        val parsed = SaveFileParser().parse(xml.toByteArray())
        assertNotNull(parsed)
        parsed!!

        assertEquals(1, parsed.season)
        assertEquals(14, parsed.dayOfMonth)
        assertEquals(2, parsed.year)
        assertEquals(42, parsed.goldenWalnuts)
        assertEquals(3, parsed.farmer.stardropsFound)
        assertEquals(120, parsed.farmer.deepestMineLevel)
        assertEquals("Abigail", parsed.farmer.spouse)

        // Bundles: 3 total, 2 completed (Quality Crops 3/3 + Vault 1/1; Spring Crops 2/4 incomplete)
        assertEquals(3, parsed.bundles.totalBundles)
        assertEquals(2, parsed.bundles.completedBundles)
        assertFalse(parsed.bundles.isJojaMember)
        assertEquals(2, parsed.bundles.rooms.size)

        val pantry = parsed.bundles.rooms.first { it.roomKey == "Pantry" }
        assertEquals(2, pantry.totalBundles)
        assertEquals(1, pantry.completedBundles)
        val springCrops = pantry.bundles.first { it.id == 0 }
        assertEquals(4, springCrops.items.size)
        assertTrue(springCrops.items[0].donated)
        assertEquals("24", springCrops.items[0].itemId)
        assertFalse(springCrops.items[2].donated)
        assertEquals(2, springCrops.remainingCount)

        val qualityCrops = pantry.bundles.first { it.id == 3 }
        assertTrue(qualityCrops.isComplete)
        assertEquals(5, qualityCrops.items[0].quantity)
        assertEquals(2, qualityCrops.items[0].minQuality)

        // Museum IDs normalized
        assertEquals(setOf("107", "74"), parsed.museumDonatedIds)
        assertEquals(2, parsed.museumDonated)
    }

    @Test
    fun museumCatalogAndDictionaryHaveExactCountsAndTranslations() {
        assertEquals(95, StardewMuseumCatalog.items.size)
        assertEquals(42, StardewMuseumCatalog.items.count { it.category == MuseumCategory.ARTIFACT })
        assertEquals(53, StardewMuseumCatalog.items.count { it.category == MuseumCategory.MINERAL })
        assertEquals(95, StardewMuseumCatalog.byId.size)

        assertEquals("茶水间", StardewDictionary.roomName("Pantry", isChinese = true))
        assertEquals("防风草", StardewDictionary.itemName("(O)24", isChinese = true))
        assertEquals("Parsnip", StardewDictionary.itemName("(O)24", isChinese = false))
        assertEquals("恐龙蛋", StardewDictionary.itemName("107", isChinese = true))
        assertEquals("阿比盖尔", StardewDictionary.npcName("Abigail", isChinese = true))
        assertEquals("CustomModFruit", StardewDictionary.itemName("CustomModFruit", isChinese = true))
    }
}
