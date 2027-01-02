package com.sdvsync.saves

import kotlin.math.roundToInt

data class PerfectionCategory(
    val key: String,
    val titleEn: String,
    val titleZh: String,
    val current: Int,
    val target: Int,
    val weightPercent: Int,
    val iconItemId: String
) {
    val ratio: Float get() = if (target <= 0) 1f else (current.toFloat() / target).coerceIn(0f, 1f)
    val earnedPercent: Double get() = ratio.toDouble() * weightPercent
    val isComplete: Boolean get() = current >= target
}

data class PerfectionReport(val totalPercent: Int, val exactPercent: Double, val categories: List<PerfectionCategory>)

object PerfectionCalculator {

    private data class MonsterGoal(val names: Set<String>, val target: Int)

    private val OBELISK_TYPES = setOf(
        "Earth Obelisk",
        "Water Obelisk",
        "Desert Obelisk",
        "Island Obelisk"
    )

    private val MONSTER_GOALS: List<MonsterGoal> = listOf(
        MonsterGoal(setOf("Green Slime", "Frost Jelly", "Sludge", "Tiger Slime", "Prismatic Slime"), 1000),
        MonsterGoal(setOf("Void Spirit", "Shadow Brute", "Shadow Shaman", "Shadow Sniper"), 150),
        MonsterGoal(setOf("Skeleton", "Skeleton Mage"), 50),
        MonsterGoal(setOf("Bug", "Grub", "Fly", "Mutant Grub", "Mutant Fly"), 80),
        MonsterGoal(setOf("Bat", "Frost Bat", "Lava Bat", "Iridium Bat"), 200),
        MonsterGoal(setOf("Duggy", "Magma Duggy"), 30),
        MonsterGoal(setOf("Dust Spirit"), 500),
        MonsterGoal(setOf("Rock Crab", "Lava Crab", "Iridium Crab"), 60),
        MonsterGoal(setOf("Mummy"), 100),
        MonsterGoal(setOf("Pepper Rex"), 50),
        MonsterGoal(setOf("Serpent", "Royal Serpent"), 250),
        MonsterGoal(setOf("Magma Sprite", "Magma Sparker"), 150)
    )

    fun calculate(data: SaveFileData): PerfectionReport {
        val shippedCount = StardewShippingCatalog.ALL.count { it.itemId in data.basicShipped }
        val shippedTotal = StardewShippingCatalog.ALL.size

        val obeliskCount = OBELISK_TYPES.count { type ->
            data.farmBuildings.any { it.equals(type, ignoreCase = true) }
        }
        val hasGoldClock = data.farmBuildings.any { it.equals("Gold Clock", ignoreCase = true) }

        val monsterGoalsDone = MONSTER_GOALS.count { goal ->
            val kills = goal.names.sumOf { data.monstersKilled[it] ?: 0 }
            kills >= goal.target
        }

        val maxHeartFriends = StardewNpcCatalog.ALL.count { npc ->
            val rel = data.relationships.find { it.npcName.equals(npc.npcId, ignoreCase = true) }
            val requiredHearts = if (npc.marriageable) 8 else 10
            (rel?.hearts ?: 0) >= requiredHearts
        }
        val totalFriends = StardewNpcCatalog.ALL.size

        val skillSum = (
            data.farmer.farmingLevel.coerceIn(0, 10) +
                data.farmer.miningLevel.coerceIn(0, 10) +
                data.farmer.combatLevel.coerceIn(0, 10) +
                data.farmer.foragingLevel.coerceIn(0, 10) +
                data.farmer.fishingLevel.coerceIn(0, 10)
            )

        val stardrops = data.farmer.stardropsFound.coerceIn(0, 7)

        val cookedCount = data.cookingRecipes.count { it.timesCrafted > 0 }
        val cookedTotal = maxOf(data.cookingRecipes.size, 81)

        val craftedCount = data.craftingRecipes.count { it.timesCrafted > 0 }
        val craftedTotal = maxOf(data.craftingRecipes.size, 140)

        val fishCount = StardewFishCatalog.ALL.count { it.itemId in data.fishCaught }
        val fishTotal = StardewFishCatalog.ALL.size

        val walnuts = data.goldenWalnuts.coerceIn(0, 130)

        val categories = listOf(
            PerfectionCategory("shipped", "Produce & Forage Shipped", "农产品与采集出货", shippedCount, shippedTotal, 15, "24"),
            PerfectionCategory("obelisks", "Obelisks on Farm", "四座图腾尖塔", obeliskCount, 4, 4, "688"),
            PerfectionCategory("clock", "Golden Clock on Farm", "黄金时钟", if (hasGoldClock) 1 else 0, 1, 10, "336"),
            PerfectionCategory(
                "monsters",
                "Monster Eradication",
                "怪物根除目标",
                monsterGoalsDone,
                MONSTER_GOALS.size,
                10,
                "766"
            ),
            PerfectionCategory("friends", "Great Friends", "全村民满好感", maxHeartFriends, totalFriends, 11, "446"),
            PerfectionCategory("skills", "Farmer Level", "农夫全技能满级", skillSum, 50, 5, "434"),
            PerfectionCategory("stardrops", "Found All Stardrops", "收集全部星之果实", stardrops, 7, 10, "434"),
            PerfectionCategory("cooking", "Cooking Recipes Made", "全部烹饪料理", cookedCount, cookedTotal, 10, "194"),
            PerfectionCategory("crafting", "Crafting Recipes Made", "全部制作配方", craftedCount, craftedTotal, 10, "388"),
            PerfectionCategory("fish", "Caught Every Fish", "全鱼类图鉴", fishCount, fishTotal, 10, "163"),
            PerfectionCategory("walnuts", "Found All Golden Walnuts", "全部金色核桃", walnuts, 130, 5, "73")
        )

        val exact = categories.sumOf { it.earnedPercent }.coerceIn(0.0, 100.0)
        return PerfectionReport(
            totalPercent = exact.roundToInt().coerceIn(0, 100),
            exactPercent = exact,
            categories = categories
        )
    }
}
