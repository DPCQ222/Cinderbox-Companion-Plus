package com.sdvsync.saves

enum class DataIntegrity {
    VERIFIED,
    PARTIAL,
    UNKNOWN,
    ERROR
}

enum class FarmType(
    val nameEn: String,
    val nameZh: String,
    val isVanillaTemplate: Boolean,
    val mapWidth: Int = 80,
    val mapHeight: Int = 65
) {
    STANDARD("Standard Farm", "标准农场", true),
    RIVERLAND("Riverland Farm", "河边农场", true),
    FOREST("Forest Farm", "森林农场", true),
    HILL_TOP("Hill-top Farm", "山顶农场", true),
    WILDERNESS("Wilderness Farm", "荒野农场", true),
    FOUR_CORNERS("Four Corners Farm", "四角农场", true),
    BEACH("Beach Farm", "海滩农场", true),
    MEADOWLANDS("Meadowlands Farm", "草原农场", true),
    CUSTOM_OR_UNKNOWN("Custom / Unknown Farm", "自定义 / 未知农场", false)
}

enum class TomorrowWeather(val nameEn: String, val nameZh: String) {
    SUN("Sunny", "晴天"),
    RAIN("Rain", "雨天"),
    STORM("Storm", "雷雨"),
    WIND("Windy", "大风"),
    SNOW("Snow", "下雪"),
    FESTIVAL("Festival", "节日"),
    GREEN_RAIN("Green Rain", "绿雨"),
    UNKNOWN("Unknown", "未知")
}

enum class LocationKind(val nameEn: String, val nameZh: String) {
    FARM("Farm", "农场室外"),
    GREENHOUSE("Greenhouse", "温室"),
    CELLAR("Cellar", "农舍地窖"),
    SHED("Shed", "小屋/大棚"),
    BIG_SHED("Big Shed", "大屋/大棚"),
    COOP("Coop", "鸡舍"),
    BARN("Barn", "畜棚"),
    FISH_POND("Fish Pond", "鱼塘"),
    OTHER("Other", "其他位置")
}

enum class CropStatus {
    READY,
    GROWING_WATERED,
    GROWING_DRY,
    DEAD,
    UNKNOWN
}

data class CropTileSnapshot(
    val locationId: String,
    val x: Int,
    val y: Int,
    val cropId: String,
    val seedId: String,
    val status: CropStatus,
    val integrity: DataIntegrity = DataIntegrity.VERIFIED,
    val dataSource: String = "terrainFeatures/HoeDirt/crop"
)

data class FruitTreeSnapshot(
    val locationId: String,
    val x: Int,
    val y: Int,
    val treeId: String,
    val growthStage: Int,
    val fruitsOnTree: Int,
    val integrity: DataIntegrity = DataIntegrity.VERIFIED,
    val dataSource: String = "terrainFeatures/FruitTree"
)

data class MachineSnapshot(
    val locationId: String,
    val locationName: String,
    val x: Int,
    val y: Int,
    val machineName: String,
    val itemId: String,
    val outputItemId: String = "",
    val outputName: String = "",
    val readyForHarvest: Boolean? = null,
    val minutesUntilReady: Int? = null,
    val isRemainingTimeReliable: Boolean = false,
    val isStateUnknown: Boolean = false,
    val integrity: DataIntegrity = DataIntegrity.PARTIAL,
    val dataSource: String = "objects/Object"
)

data class AnimalPetSnapshot(
    val locationId: String,
    val buildingName: String,
    val name: String,
    val type: String,
    val hearts: Int,
    val happiness: Int,
    val wasPet: Boolean? = null,
    val wasAutoPet: Boolean? = null,
    val integrity: DataIntegrity = DataIntegrity.PARTIAL
)

data class FarmBuildingSnapshot(
    val id: String,
    val buildingType: String,
    val locationKind: LocationKind,
    val tileX: Int,
    val tileY: Int,
    val tilesWide: Int,
    val tilesHigh: Int,
    val interiorLocationId: String? = null,
    val fishTypeId: String? = null,
    val currentOccupants: Int? = null,
    val maxOccupants: Int? = null,
    val integrity: DataIntegrity = DataIntegrity.VERIFIED,
    val dataSource: String = "locations/Farm/buildings/Building"
) {
    val isAnimalBuilding: Boolean
        get() = locationKind == LocationKind.COOP || locationKind == LocationKind.BARN
}

data class LocationSnapshot(
    val id: String,
    val name: String,
    val kind: LocationKind,
    val parentBuildingId: String? = null,
    val crops: List<CropTileSnapshot> = emptyList(),
    val fruitTrees: List<FruitTreeSnapshot> = emptyList(),
    val machines: List<MachineSnapshot> = emptyList(),
    val animals: List<AnimalPetSnapshot> = emptyList(),
    val integrity: DataIntegrity = DataIntegrity.VERIFIED
)

data class FarmDailyBriefing(
    val farmReadyCrops: Int = 0,
    val greenhouseReadyCrops: Int = 0,
    val deadCrops: Int = 0,
    val unknownCrops: Int = 0,
    val readyFruitTrees: Int = 0,
    val readyMachines: Int = 0,
    val workingMachines: Int = 0,
    val unknownMachines: Int = 0,
    val totalAnimals: Int = 0,
    val unpettedAnimals: List<AnimalPetSnapshot> = emptyList(),
    val unknownPetAnimals: Int = 0,
    val tomorrowWeather: TomorrowWeather = TomorrowWeather.UNKNOWN
)

data class FarmSnapshot(
    val dataSource: String,
    val saveGameVersion: String = "",
    val season: Int = 0,
    val dayOfMonth: Int = 1,
    val year: Int = 1,
    val farmType: FarmType = FarmType.CUSTOM_OR_UNKNOWN,
    val rawFarmType: String = "",
    val tomorrowWeather: TomorrowWeather = TomorrowWeather.UNKNOWN,
    val dailyLuck: Double? = null,
    val parsedAtEpochMs: Long = System.currentTimeMillis(),
    val sourceSha256: String = "",
    val postParseSha256: String = "",
    val integrity: DataIntegrity = DataIntegrity.UNKNOWN,
    val errorMessage: String? = null,
    val buildings: List<FarmBuildingSnapshot> = emptyList(),
    val locations: List<LocationSnapshot> = emptyList(),
    val briefing: FarmDailyBriefing = FarmDailyBriefing()
) {
    val farmLocation: LocationSnapshot?
        get() = locations.firstOrNull { it.kind == LocationKind.FARM }

    val greenhouseLocation: LocationSnapshot?
        get() = locations.firstOrNull { it.kind == LocationKind.GREENHOUSE }

    val cellarLocation: LocationSnapshot?
        get() = locations.firstOrNull { it.kind == LocationKind.CELLAR }

    fun locationById(id: String?): LocationSnapshot? = if (id == null) null else locations.firstOrNull { it.id == id }
}
