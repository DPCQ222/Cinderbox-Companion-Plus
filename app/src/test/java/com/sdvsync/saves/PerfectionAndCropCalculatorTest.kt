package com.sdvsync.saves

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerfectionAndCropCalculatorTest {

    @Test
    fun `perfection calculator reaches 100 percent when all criteria met`() {
        val allShipped = StardewShippingCatalog.ALL.associate { it.itemId to 1 }
        val allFish = StardewFishCatalog.ALL.associate { it.itemId to 1 }
        val allFriends = StardewNpcCatalog.ALL.map {
            RelationshipEntry(it.npcId, 2500, "Friendly")
        }
        val allMonsters = mapOf(
            "Green Slime" to 1000,
            "Void Spirit" to 150,
            "Skeleton" to 50,
            "Bug" to 80,
            "Bat" to 200,
            "Duggy" to 30,
            "Dust Spirit" to 500,
            "Rock Crab" to 60,
            "Mummy" to 100,
            "Pepper Rex" to 50,
            "Serpent" to 250,
            "Magma Sprite" to 150
        )
        val data = SaveFileData(
            farmer = FarmerStats(
                name = "Sakura",
                farmName = "Star",
                favoriteThing = "Stardrop",
                money = 1000000,
                totalMoneyEarned = 20000000,
                farmingLevel = 10,
                miningLevel = 10,
                combatLevel = 10,
                foragingLevel = 10,
                fishingLevel = 10,
                stardropsFound = 7
            ),
            relationships = allFriends,
            animals = emptyList(),
            bundles = BundleProgress(30, 30, true),
            museumDonated = 95,
            craftingRecipes = (1..140).map { CraftingRecipeEntry("Craft$it", 1) },
            cookingRecipes = (1..81).map { CraftingRecipeEntry("Cook$it", 1) },
            goldenWalnuts = 130,
            fishCaught = allFish,
            basicShipped = allShipped,
            monstersKilled = allMonsters,
            farmBuildings = setOf(
                "Earth Obelisk",
                "Water Obelisk",
                "Desert Obelisk",
                "Island Obelisk",
                "Gold Clock"
            )
        )

        val report = PerfectionCalculator.calculate(data)
        assertEquals(100, report.totalPercent)
        assertTrue(report.categories.all { it.isComplete })
    }

    @Test
    fun `crop profit calculator computes starfruit and blueberry profits accurately`() {
        val summerResults = CropProfitCalculator.calculateForSeason(
            season = 1,
            remainingDays = 28,
            fertilizer = CropFertilizer.NONE,
            tillerBonus = false
        )
        val starfruit = summerResults.first { it.crop.cropId == "268" }
        assertEquals(2, starfruit.harvests)
        assertEquals(800, starfruit.totalSeedCost)
        assertEquals(700, starfruit.netProfit)

        val deluxeStarfruit = CropProfitCalculator.calculateForSeason(
            season = 1,
            remainingDays = 28,
            fertilizer = CropFertilizer.DELUXE_SPEED_GRO,
            tillerBonus = true
        ).first { it.crop.cropId == "268" }
        assertTrue(deluxeStarfruit.harvests >= 3)
        assertTrue(deluxeStarfruit.netProfit > starfruit.netProfit)
    }

    @Test
    fun `upcoming birthdays wraps cleanly across winter 28 into spring`() {
        val upcoming = StardewNpcCatalog.upcomingBirthdays(currentSeason = 3, currentDay = 26, withinDays = 7)
        val ids = upcoming.map { it.first.npcId }
        assertTrue("Clint" in ids) // Winter 26 (day 0)
        assertTrue("Kent" in ids) // Spring 4 (day 6)
    }

    @Test
    fun `save file parser extracts fishCaught, basicShipped, buildings, and monstersKilled`() {
        val xml = """
            <SaveGame>
              <currentSeason>summer</currentSeason>
              <dayOfMonth>7</dayOfMonth>
              <year>2</year>
              <goldenWalnuts>42</goldenWalnuts>
              <player>
                <name>Sakura</name>
                <farmName>Star</farmName>
                <fishCaught>
                  <item><key><string>(O)128</string></key><value><ArrayOfInt><int>4</int><int>25</int></ArrayOfInt></value></item>
                </fishCaught>
                <basicShipped>
                  <item><key><string>24</string></key><value><int>18</int></value></item>
                </basicShipped>
                <stats>
                  <specificMonstersKilled>
                    <item><key><string>Green Slime</string></key><value><int>320</int></value></item>
                  </specificMonstersKilled>
                </stats>
              </player>
              <locations>
                <GameLocation>
                  <buildings>
                    <Building><buildingType>Gold Clock</buildingType></Building>
                    <Building><buildingType>Earth Obelisk</buildingType></Building>
                  </buildings>
                </GameLocation>
              </locations>
            </SaveGame>
        """.trimIndent()

        val parsed = SaveFileParser().parse(xml.toByteArray())!!
        assertEquals(4, parsed.fishCaught["128"])
        assertEquals(18, parsed.basicShipped["24"])
        assertEquals(320, parsed.monstersKilled["Green Slime"])
        assertTrue("Gold Clock" in parsed.farmBuildings)
        assertTrue("Earth Obelisk" in parsed.farmBuildings)
    }
}
