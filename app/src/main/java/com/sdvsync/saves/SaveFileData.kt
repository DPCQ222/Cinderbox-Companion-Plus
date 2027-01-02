package com.sdvsync.saves

data class SaveFileData(
    val farmer: FarmerStats,
    val relationships: List<RelationshipEntry>,
    val animals: List<AnimalEntry>,
    val bundles: BundleProgress,
    val museumDonated: Int,
    val craftingRecipes: List<CraftingRecipeEntry>,
    val cookingRecipes: List<CraftingRecipeEntry>,
    val museumDonatedIds: Set<String> = emptySet(),
    val season: Int = 0,
    val dayOfMonth: Int = 1,
    val year: Int = 1,
    val gameVersion: String = "",
    val goldenWalnuts: Int = 0,
    val fishCaught: Map<String, Int> = emptyMap(),
    val basicShipped: Map<String, Int> = emptyMap(),
    val monstersKilled: Map<String, Int> = emptyMap(),
    val farmBuildings: Set<String> = emptySet()
)

data class FarmerStats(
    val name: String,
    val farmName: String,
    val favoriteThing: String,
    val money: Int,
    val totalMoneyEarned: Int,
    val farmingLevel: Int,
    val miningLevel: Int,
    val combatLevel: Int,
    val foragingLevel: Int,
    val fishingLevel: Int,
    val farmingExperience: Int = 0,
    val miningExperience: Int = 0,
    val combatExperience: Int = 0,
    val foragingExperience: Int = 0,
    val fishingExperience: Int = 0,
    val appearance: FarmerAppearance = FarmerAppearance(),
    val spouse: String = "",
    val millisecondsPlayed: Long = 0L,
    val deepestMineLevel: Int = 0,
    val maxHealth: Int = 100,
    val maxStamina: Int = 270,
    val stardropsFound: Int = 0
)

data class RelationshipEntry(val npcName: String, val friendshipPoints: Int, val status: String) {
    val hearts: Int get() = friendshipPoints / 250
}

data class AnimalEntry(
    val name: String,
    val type: String,
    val building: String,
    val happiness: Int,
    val friendshipPoints: Int
) {
    val hearts: Int get() = (friendshipPoints / 200).coerceIn(0, 5)
}

data class BundleItemEntry(val itemId: String, val quantity: Int, val minQuality: Int, val donated: Boolean)

data class BundleEntry(
    val id: Int,
    val roomKey: String,
    val name: String,
    val colorIndex: Int,
    val requiredCount: Int,
    val items: List<BundleItemEntry>,
    val donatedCount: Int
) {
    val isComplete: Boolean get() = donatedCount >= requiredCount
    val remainingCount: Int get() = (requiredCount - donatedCount).coerceAtLeast(0)
}

data class BundleRoomProgress(val roomKey: String, val bundles: List<BundleEntry>) {
    val completedBundles: Int get() = bundles.count { it.isComplete }
    val totalBundles: Int get() = bundles.size
    val isComplete: Boolean get() = totalBundles > 0 && completedBundles >= totalBundles
}

data class BundleProgress(
    val completedBundles: Int,
    val totalBundles: Int,
    val isCommunityCenter: Boolean,
    val isJojaMember: Boolean = false,
    val rooms: List<BundleRoomProgress> = emptyList(),
    val jojaProjectsCompleted: Set<String> = emptySet()
)

data class CraftingRecipeEntry(val name: String, val timesCrafted: Int)
