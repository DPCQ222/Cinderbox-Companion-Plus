package com.sdvsync.saves

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

enum class CropFertilizer(
    val nameEn: String,
    val nameZh: String,
    val speedReduction: Double,
    val qualityMultiplier: Double
) {
    NONE("None", "无肥料", 0.0, 1.0),
    SPEED_GRO("Speed-Gro", "生长激素 (-10%)", 0.10, 1.0),
    DELUXE_SPEED_GRO("Deluxe Speed-Gro", "高级生长激素 (-25%)", 0.25, 1.0),
    HYPER_SPEED_GRO("Hyper Speed-Gro", "顶级生长激素 (-33%)", 0.33, 1.0),
    BASIC_FERTILIZER("Basic Fertilizer", "初级肥料", 0.0, 1.12),
    QUALITY_FERTILIZER("Quality Fertilizer", "高级肥料", 0.0, 1.24),
    DELUXE_FERTILIZER("Deluxe Fertilizer", "顶级肥料", 0.0, 1.45)
}

data class CropCatalogEntry(
    val cropId: String,
    val nameEn: String,
    val nameZh: String,
    val seasons: Set<Int>,
    val seedCost: Int,
    val growDays: Int,
    val regrowDays: Int = 0,
    val sellPrice: Int,
    val avgYield: Double = 1.0
)

data class CropProfitResult(
    val crop: CropCatalogEntry,
    val harvests: Int,
    val totalRevenue: Int,
    val totalSeedCost: Int,
    val netProfit: Int,
    val goldPerDay: Double
)

object StardewCropCatalog {
    val ALL: List<CropCatalogEntry> = listOf(
        // Spring
        CropCatalogEntry("24", "Parsnip", "防风草", setOf(0), 20, 4, 0, 35),
        CropCatalogEntry("188", "Green Bean", "青豆", setOf(0), 60, 10, 3, 40),
        CropCatalogEntry("190", "Cauliflower", "花椰菜", setOf(0), 80, 12, 0, 175),
        CropCatalogEntry("192", "Potato", "土豆", setOf(0), 50, 6, 0, 80, avgYield = 1.25),
        CropCatalogEntry("250", "Kale", "甘蓝菜", setOf(0), 70, 6, 0, 110),
        CropCatalogEntry("252", "Rhubarb", "大黄", setOf(0), 100, 13, 0, 220),
        CropCatalogEntry("400", "Strawberry", "草莓", setOf(0), 100, 8, 4, 120),
        CropCatalogEntry("248", "Garlic", "蒜", setOf(0), 40, 4, 0, 60),
        CropCatalogEntry("591", "Tulip", "郁金香", setOf(0), 20, 6, 0, 30),
        CropCatalogEntry("597", "Blue Jazz", "蓝爵", setOf(0), 30, 7, 0, 50),
        // Summer
        CropCatalogEntry("254", "Melon", "甜瓜", setOf(1), 80, 12, 0, 250),
        CropCatalogEntry("256", "Tomato", "西红柿", setOf(1), 50, 11, 4, 60, avgYield = 1.05),
        CropCatalogEntry("258", "Blueberry", "蓝莓", setOf(1), 80, 13, 4, 50, avgYield = 3.02),
        CropCatalogEntry("260", "Hot Pepper", "辣椒", setOf(1), 40, 5, 3, 40, avgYield = 1.03),
        CropCatalogEntry("262", "Wheat", "小麦", setOf(1, 2), 10, 4, 0, 25),
        CropCatalogEntry("264", "Radish", "萝卜", setOf(1), 40, 6, 0, 90),
        CropCatalogEntry("266", "Red Cabbage", "红叶卷心菜", setOf(1), 100, 9, 0, 260),
        CropCatalogEntry("268", "Starfruit", "杨桃", setOf(1), 400, 13, 0, 750),
        CropCatalogEntry("270", "Corn", "玉米", setOf(1, 2), 150, 14, 4, 50),
        CropCatalogEntry("304", "Hops", "啤酒花", setOf(1), 60, 11, 1, 25),
        CropCatalogEntry("376", "Poppy", "虞美人花", setOf(1), 100, 7, 0, 140),
        CropCatalogEntry("593", "Summer Spangle", "夏季亮片", setOf(1), 50, 8, 0, 90),
        CropCatalogEntry("832", "Pineapple", "菠萝", setOf(1), 0, 14, 7, 300),
        // Fall
        CropCatalogEntry("272", "Eggplant", "茄子", setOf(2), 20, 5, 5, 60, avgYield = 1.002),
        CropCatalogEntry("274", "Artichoke", "洋蓟", setOf(2), 30, 8, 0, 160),
        CropCatalogEntry("276", "Pumpkin", "南瓜", setOf(2), 100, 13, 0, 320),
        CropCatalogEntry("278", "Bok Choy", "小白菜", setOf(2), 50, 4, 0, 80),
        CropCatalogEntry("280", "Yam", "山药", setOf(2), 60, 10, 0, 160),
        CropCatalogEntry("282", "Cranberries", "蔓越莓", setOf(2), 240, 7, 5, 75, avgYield = 2.11),
        CropCatalogEntry("284", "Beet", "甜菜", setOf(2), 20, 6, 0, 100),
        CropCatalogEntry("300", "Amaranth", "苋菜", setOf(2), 70, 7, 0, 150),
        CropCatalogEntry("398", "Grape", "葡萄", setOf(2), 60, 10, 3, 80),
        CropCatalogEntry("595", "Fairy Rose", "玫瑰仙子", setOf(2), 200, 12, 0, 290),
        CropCatalogEntry("417", "Sweet Gem Berry", "宝石甜莓", setOf(2), 1000, 24, 0, 3000),
        // Multi-season / Greenhouse staples
        CropCatalogEntry("454", "Ancient Fruit", "上古水果", setOf(0, 1, 2), 0, 28, 7, 550),
        CropCatalogEntry("421", "Sunflower", "向日葵", setOf(1, 2), 200, 8, 0, 80),
        CropCatalogEntry("433", "Coffee Bean", "咖啡豆", setOf(0, 1), 2500, 10, 2, 15, avgYield = 4.0)
    )
}

object CropProfitCalculator {

    fun calculateForSeason(
        season: Int,
        remainingDays: Int,
        fertilizer: CropFertilizer = CropFertilizer.NONE,
        tillerBonus: Boolean = false
    ): List<CropProfitResult> {
        val days = remainingDays.coerceAtLeast(1)
        val candidates = if (season in 0..2) {
            StardewCropCatalog.ALL.filter { season in it.seasons }
        } else {
            StardewCropCatalog.ALL
        }

        val tillerMult = if (tillerBonus) 1.10 else 1.0

        return candidates.mapNotNull { crop ->
            val effectiveGrowDays = (crop.growDays - ceil(crop.growDays * fertilizer.speedReduction).toInt())
                .coerceAtLeast(1)
            if (effectiveGrowDays > days) return@mapNotNull null

            val harvests: Int
            val totalSeedCost: Int
            if (crop.regrowDays > 0) {
                harvests = 1 + floor((days - effectiveGrowDays).toDouble() / crop.regrowDays).toInt()
                totalSeedCost = crop.seedCost
            } else {
                harvests = days / effectiveGrowDays
                totalSeedCost = crop.seedCost * harvests
            }
            if (harvests <= 0) return@mapNotNull null

            val unitValue = crop.sellPrice * crop.avgYield * fertilizer.qualityMultiplier * tillerMult
            val totalRevenue = (unitValue * harvests).roundToInt()
            val netProfit = totalRevenue - totalSeedCost
            val goldPerDay = netProfit.toDouble() / days

            CropProfitResult(
                crop = crop,
                harvests = harvests,
                totalRevenue = totalRevenue,
                totalSeedCost = totalSeedCost,
                netProfit = netProfit,
                goldPerDay = goldPerDay
            )
        }.sortedByDescending { it.goldPerDay }
    }
}
