package com.sdvsync.saves

import com.sdvsync.logging.AppLogger
import com.sdvsync.util.GzipUtil
import java.io.ByteArrayInputStream

class SaveFileParser {

    companion object {
        private const val TAG = "SaveFileParser"

        private val STARDROP_MAIL_FLAGS = setOf(
            "CF_Fair",
            "CF_Fish",
            "CF_Mines",
            "CF_Sewer",
            "CF_Spouse",
            "CF_Statue",
            "museumComplete"
        )

        private val JOJA_PROJECT_MAIL_FLAGS = setOf(
            "jojaBoilerRoom",
            "jojaCraftsRoom",
            "jojaFishTank",
            "jojaPantry",
            "jojaVault",
            "ccMovieTheaterJoja"
        )

        private val ROOM_ORDER = listOf(
            "Crafts Room",
            "Pantry",
            "Fish Tank",
            "Boiler Room",
            "Bulletin Board",
            "Vault",
            "Abandoned Joja Mart"
        )

        private fun normalizeItemId(raw: String): String =
            raw.trim().removePrefix("(O)").removePrefix("(BC)").removePrefix("(F)").trim()

        private fun parseSeasonName(raw: String): Int = when (raw.lowercase()) {
            "spring", "0" -> 0
            "summer", "1" -> 1
            "fall", "2" -> 2
            "winter", "3" -> 3
            else -> 0
        }
    }

    private data class RawBundleDef(
        val id: Int,
        val roomKey: String,
        val name: String,
        val colorIndex: Int,
        val requiredCount: Int,
        val rawItems: List<Triple<String, Int, Int>>
    )

    fun parse(rawData: ByteArray): SaveFileData? = try {
        val xmlData = GzipUtil.decompressIfGzip(rawData)
        AppLogger.d(TAG, "Parsing save data: ${xmlData.size} bytes")

        val relationships = mutableListOf<RelationshipEntry>()
        val animals = mutableListOf<AnimalEntry>()
        val craftingRecipes = mutableListOf<CraftingRecipeEntry>()
        val cookingRecipes = mutableListOf<CraftingRecipeEntry>()
        val bundleDefs = linkedMapOf<Int, RawBundleDef>()
        val bundleSlotBooleans = mutableMapOf<Int, List<Boolean>>()
        val museumDonatedIds = linkedSetOf<String>()
        val mailReceived = mutableSetOf<String>()
        val fishCaught = linkedMapOf<String, Int>()
        val basicShipped = linkedMapOf<String, Int>()
        val monstersKilled = linkedMapOf<String, Int>()
        val farmBuildings = linkedSetOf<String>()
        var museumDonatedCount = 0

        var currentSeason = 0
        var dayOfMonth = 1
        var year = 1
        var gameVersion = ""
        var goldenWalnuts = 0

        val tagStack = mutableListOf<String>()
        var currentTag = ""

        var name = ""
        var farmName = ""
        var favoriteThing = ""
        var spouse = ""
        var money = 0
        var totalEarned = 0
        var farmingLevel = 0
        var miningLevel = 0
        var combatLevel = 0
        var foragingLevel = 0
        var fishingLevel = 0
        var millisecondsPlayed = 0L
        var deepestMineLevel = 0
        var maxHealth = 100
        var maxStamina = 270
        val experiencePoints = mutableListOf<Int>()
        val appearanceAccumulator = FarmerAppearanceXmlAccumulator()

        var inFriendshipData = false
        var currentNpcKey = ""
        var currentFriendshipPoints = 0
        var currentRelStatus = ""

        var inFarmAnimal = false
        var animalName = ""
        var animalType = ""
        var animalBuilding = ""
        var animalHappiness = 0
        var animalFriendship = 0

        var inCraftingRecipes = false
        var inCookingRecipes = false
        var recipeKey = ""
        var recipeValue = 0

        var inMailReceived = false

        var inFishCaught = false
        var fishKey = ""
        var fishCount = 0
        var fishFirstIntRead = false

        var inBasicShipped = false
        var shippedKey = ""
        var shippedCount = 0

        var inMonstersKilled = false
        var monsterKey = ""
        var monsterCount = 0

        var inBuilding = false

        var inBundleData = false
        var inBundles = false
        var bundleKey = ""
        val currentBundleBools = mutableListOf<Boolean>()

        var inMuseumPieces = false
        var currentMuseumPieceId = ""

        var playerDepth = -1

        XmlStreamReader.parse(
            input = ByteArrayInputStream(xmlData),
            onStartTag = { tagName ->
                tagStack.add(tagName)
                currentTag = tagName

                if (tagStack.size == 2 && tagName == "player") {
                    playerDepth = tagStack.size
                }

                if (playerDepth > 0 && tagStack.size == playerDepth + 1) {
                    when (tagName) {
                        "friendshipData" -> inFriendshipData = true
                        "craftingRecipes" -> inCraftingRecipes = true
                        "cookingRecipes" -> inCookingRecipes = true
                        "mailReceived" -> inMailReceived = true
                        "fishCaught" -> inFishCaught = true
                        "basicShipped" -> inBasicShipped = true
                    }
                }
                if (playerDepth > 0 && tagName == "specificMonstersKilled") {
                    inMonstersKilled = true
                }
                if (inFishCaught && tagName == "item") {
                    fishKey = ""
                    fishCount = 0
                    fishFirstIntRead = false
                }
                if (inBasicShipped && tagName == "item") {
                    shippedKey = ""
                    shippedCount = 0
                }
                if (inMonstersKilled && tagName == "item") {
                    monsterKey = ""
                    monsterCount = 0
                }
                if (tagName == "Building") {
                    inBuilding = true
                }

                if (tagName == "FarmAnimal") {
                    inFarmAnimal = true
                    animalName = ""
                    animalType = ""
                    animalBuilding = ""
                    animalHappiness = 0
                    animalFriendship = 0
                }

                if (tagStack.size == 2 && tagName == "bundleData") {
                    inBundleData = true
                }
                if (tagStack.size == 4 && tagName == "bundles" && tagStack[1] == "locations") {
                    inBundles = true
                }
                if (tagStack.size == 4 && tagName == "museumPieces" && tagStack[1] == "locations") {
                    inMuseumPieces = true
                }
                if (inBundles && tagName == "item") {
                    bundleKey = ""
                    currentBundleBools.clear()
                }
                if (inMuseumPieces && tagName == "item") {
                    currentMuseumPieceId = ""
                }
            },
            onText = { text ->
                val parentTag = tagStack.getOrNull(tagStack.size - 2)

                if (tagStack.size == 2) {
                    when (currentTag) {
                        "currentSeason" -> currentSeason = parseSeasonName(text)
                        "dayOfMonth" -> dayOfMonth = text.toIntOrNull() ?: dayOfMonth
                        "year" -> year = text.toIntOrNull() ?: year
                        "gameVersion" -> gameVersion = text
                        "goldenWalnuts" -> goldenWalnuts = text.toIntOrNull() ?: goldenWalnuts
                    }
                }

                if (playerDepth > 0 && tagStack.size >= playerDepth) {
                    appearanceAccumulator.onText(tagStack, rootIndex = playerDepth - 1, text = text)

                    when {
                        tagStack.size == playerDepth + 1 -> when (currentTag) {
                            "name" -> if (name.isEmpty()) name = text
                            "farmName" -> farmName = text
                            "favoriteThing" -> favoriteThing = text
                            "spouse" -> spouse = text
                            "money" -> money = text.toIntOrNull() ?: 0
                            "totalMoneyEarned" -> totalEarned = text.toIntOrNull() ?: 0
                            "farmingLevel" -> farmingLevel = text.toIntOrNull() ?: 0
                            "miningLevel" -> miningLevel = text.toIntOrNull() ?: 0
                            "combatLevel" -> combatLevel = text.toIntOrNull() ?: 0
                            "foragingLevel" -> foragingLevel = text.toIntOrNull() ?: 0
                            "fishingLevel" -> fishingLevel = text.toIntOrNull() ?: 0
                            "millisecondsPlayed" -> millisecondsPlayed = text.toLongOrNull() ?: millisecondsPlayed
                            "deepestMineLevel" -> deepestMineLevel = text.toIntOrNull() ?: deepestMineLevel
                            "maxHealth" -> maxHealth = text.toIntOrNull() ?: maxHealth
                            "maxStamina" -> maxStamina = text.toIntOrNull() ?: maxStamina
                        }

                        parentTag == "experiencePoints" && currentTag == "int" -> {
                            text.toIntOrNull()?.let { experiencePoints.add(it) }
                        }

                        inMailReceived && currentTag == "string" -> {
                            mailReceived.add(text)
                        }

                        inFriendshipData -> {
                            if (currentTag == "string" && parentTag == "key") {
                                currentNpcKey = text
                            }
                            if (parentTag == "value" || tagStack.any { it == "value" }) {
                                when (currentTag) {
                                    "Points" -> currentFriendshipPoints = text.toIntOrNull() ?: 0
                                    "Status" -> currentRelStatus = text
                                }
                            }
                        }

                        (inCraftingRecipes || inCookingRecipes) -> {
                            if (currentTag == "string" && parentTag == "key") {
                                recipeKey = text
                            }
                            if (currentTag == "int" && parentTag == "value") {
                                recipeValue = text.toIntOrNull() ?: 0
                            }
                        }

                        inFishCaught -> {
                            if (currentTag == "string" && parentTag == "key") {
                                fishKey = normalizeItemId(text)
                            }
                            if (currentTag == "int" && parentTag == "ArrayOfInt" && !fishFirstIntRead) {
                                fishCount = text.toIntOrNull() ?: 1
                                fishFirstIntRead = true
                            }
                        }

                        inBasicShipped -> {
                            if (currentTag == "string" && parentTag == "key") {
                                shippedKey = normalizeItemId(text)
                            }
                            if (currentTag == "int" && parentTag == "value") {
                                shippedCount = text.toIntOrNull() ?: 0
                            }
                        }

                        inMonstersKilled -> {
                            if (currentTag == "string" && parentTag == "key") {
                                monsterKey = text
                            }
                            if (currentTag == "int" && parentTag == "value") {
                                monsterCount = text.toIntOrNull() ?: 0
                            }
                        }
                    }
                }

                if (inBuilding && currentTag == "buildingType" && text.isNotBlank()) {
                    farmBuildings.add(text.trim())
                }

                if (inFarmAnimal) {
                    when (currentTag) {
                        "name" -> if (animalName.isEmpty()) animalName = text
                        "type" -> if (animalType.isEmpty()) animalType = text
                        "buildingTypeILiveIn" -> animalBuilding = text
                        "happiness" -> animalHappiness = text.toIntOrNull() ?: 0
                        "friendshipTowardFarmer" -> animalFriendship = text.toIntOrNull() ?: 0
                    }
                }

                if ((inBundleData || inBundles) && parentTag == "key") {
                    bundleKey = text
                }
                if (inBundleData && parentTag == "value" && currentTag == "string") {
                    parseRawBundleDef(bundleKey, text)?.let { def ->
                        bundleDefs[def.id] = def
                    }
                }
                if (inBundles && currentTag == "boolean") {
                    currentBundleBools.add(text.equals("true", ignoreCase = true))
                }

                if (inMuseumPieces && parentTag == "value" && currentTag == "string") {
                    currentMuseumPieceId = normalizeItemId(text)
                }
            },
            onEndTag = { tagName ->
                if (inFriendshipData && tagName == "item" && currentNpcKey.isNotEmpty()) {
                    relationships.add(
                        RelationshipEntry(currentNpcKey, currentFriendshipPoints, currentRelStatus)
                    )
                    currentNpcKey = ""
                    currentFriendshipPoints = 0
                    currentRelStatus = ""
                }

                if (inFarmAnimal && tagName == "FarmAnimal") {
                    if (animalName.isNotEmpty()) {
                        animals.add(
                            AnimalEntry(animalName, animalType, animalBuilding, animalHappiness, animalFriendship)
                        )
                    }
                    inFarmAnimal = false
                }

                if ((inCraftingRecipes || inCookingRecipes) && tagName == "item" && recipeKey.isNotEmpty()) {
                    val entry = CraftingRecipeEntry(recipeKey, recipeValue)
                    if (inCraftingRecipes) craftingRecipes.add(entry) else cookingRecipes.add(entry)
                    recipeKey = ""
                    recipeValue = 0
                }

                if (inFishCaught && tagName == "item" && fishKey.isNotEmpty()) {
                    fishCaught[fishKey] = (fishCaught[fishKey] ?: 0) + fishCount.coerceAtLeast(1)
                    fishKey = ""
                    fishCount = 0
                    fishFirstIntRead = false
                }

                if (inBasicShipped && tagName == "item" && shippedKey.isNotEmpty()) {
                    if (shippedCount > 0) {
                        basicShipped[shippedKey] = (basicShipped[shippedKey] ?: 0) + shippedCount
                    }
                    shippedKey = ""
                    shippedCount = 0
                }

                if (inMonstersKilled && tagName == "item" && monsterKey.isNotEmpty()) {
                    if (monsterCount > 0) {
                        monstersKilled[monsterKey] = (monstersKilled[monsterKey] ?: 0) + monsterCount
                    }
                    monsterKey = ""
                    monsterCount = 0
                }

                if (inBuilding && tagName == "Building") {
                    inBuilding = false
                }

                if (inBundles && tagName == "item") {
                    bundleKey.toIntOrNull()?.let { id ->
                        bundleSlotBooleans[id] = currentBundleBools.toList()
                    }
                    bundleKey = ""
                    currentBundleBools.clear()
                }

                if (inMuseumPieces && tagName == "item") {
                    museumDonatedCount++
                    if (currentMuseumPieceId.isNotEmpty()) {
                        museumDonatedIds.add(currentMuseumPieceId)
                    }
                    currentMuseumPieceId = ""
                }

                if (inFriendshipData && tagName == "friendshipData") inFriendshipData = false
                if (inCraftingRecipes && tagName == "craftingRecipes") inCraftingRecipes = false
                if (inCookingRecipes && tagName == "cookingRecipes") inCookingRecipes = false
                if (inMailReceived && tagName == "mailReceived") inMailReceived = false
                if (inFishCaught && tagName == "fishCaught") inFishCaught = false
                if (inBasicShipped && tagName == "basicShipped") inBasicShipped = false
                if (inMonstersKilled && tagName == "specificMonstersKilled") inMonstersKilled = false
                if (tagName == "museumPieces") inMuseumPieces = false
                if (tagName == "bundles") inBundles = false
                if (inBundleData && tagName == "bundleData") inBundleData = false

                if (playerDepth > 0 && tagStack.size == playerDepth && tagName == "player") {
                    playerDepth = -1
                }

                if (tagStack.isNotEmpty()) tagStack.removeAt(tagStack.size - 1)
                currentTag = tagStack.lastOrNull() ?: ""
            }
        )

        val isJojaMember = "JojaMember" in mailReceived || "ccJoja" in mailReceived
        val jojaProjects = mailReceived.intersect(JOJA_PROJECT_MAIL_FLAGS)
        val stardropsFound = mailReceived.count { it in STARDROP_MAIL_FLAGS }

        val bundleEntries = bundleDefs.values.map { def ->
            val bools = bundleSlotBooleans[def.id].orEmpty()
            val donatedCount = bools.count { it }
            val items = def.rawItems.mapIndexed { idx, (itemId, qty, quality) ->
                BundleItemEntry(
                    itemId = itemId,
                    quantity = qty,
                    minQuality = quality,
                    donated = bools.getOrElse(idx) { false }
                )
            }
            BundleEntry(
                id = def.id,
                roomKey = def.roomKey,
                name = def.name,
                colorIndex = def.colorIndex,
                requiredCount = def.requiredCount,
                items = items,
                donatedCount = donatedCount
            )
        }

        val rooms = bundleEntries
            .groupBy { it.roomKey }
            .entries
            .sortedBy { (room, _) ->
                val idx = ROOM_ORDER.indexOf(room)
                if (idx >= 0) idx else Int.MAX_VALUE
            }
            .map { (room, list) -> BundleRoomProgress(roomKey = room, bundles = list.sortedBy { it.id }) }

        val completedBundles = bundleEntries.count { it.isComplete }

        val farmer = FarmerStats(
            name = name,
            farmName = farmName,
            favoriteThing = favoriteThing,
            money = money,
            totalMoneyEarned = totalEarned,
            farmingLevel = farmingLevel,
            miningLevel = miningLevel,
            combatLevel = combatLevel,
            foragingLevel = foragingLevel,
            fishingLevel = fishingLevel,
            farmingExperience = experiencePoints.getOrElse(0) { 0 },
            fishingExperience = experiencePoints.getOrElse(1) { 0 },
            foragingExperience = experiencePoints.getOrElse(2) { 0 },
            miningExperience = experiencePoints.getOrElse(3) { 0 },
            combatExperience = experiencePoints.getOrElse(4) { 0 },
            appearance = appearanceAccumulator.build(),
            spouse = spouse,
            millisecondsPlayed = millisecondsPlayed,
            deepestMineLevel = deepestMineLevel,
            maxHealth = maxHealth,
            maxStamina = maxStamina,
            stardropsFound = stardropsFound
        )

        SaveFileData(
            farmer = farmer,
            relationships = relationships.sortedByDescending { it.friendshipPoints },
            animals = animals,
            bundles = BundleProgress(
                completedBundles = completedBundles,
                totalBundles = bundleEntries.size,
                isCommunityCenter = !isJojaMember,
                isJojaMember = isJojaMember,
                rooms = rooms,
                jojaProjectsCompleted = jojaProjects
            ),
            museumDonated = maxOf(museumDonatedCount, museumDonatedIds.size),
            craftingRecipes = craftingRecipes.sortedBy { it.name },
            cookingRecipes = cookingRecipes.sortedBy { it.name },
            museumDonatedIds = museumDonatedIds,
            season = currentSeason,
            dayOfMonth = dayOfMonth,
            year = year,
            gameVersion = gameVersion,
            goldenWalnuts = goldenWalnuts,
            fishCaught = fishCaught,
            basicShipped = basicShipped,
            monstersKilled = monstersKilled,
            farmBuildings = farmBuildings
        )
    } catch (e: Exception) {
        AppLogger.e(TAG, "Failed to parse save file", e)
        null
    }

    private fun parseRawBundleDef(bundleKey: String, value: String): RawBundleDef? {
        val id = bundleKey.substringAfterLast('/').toIntOrNull() ?: return null
        val roomKey = bundleKey.substringBeforeLast('/', "Community Center").ifBlank { "Community Center" }
        val fields = value.split('/')
        val baseName = fields.getOrNull(0)?.trim().orEmpty()
        val displayName = fields.getOrNull(6)?.trim()?.takeIf { it.isNotEmpty() } ?: baseName
        val tokens = fields.getOrNull(2)?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }.orEmpty()
        val items = mutableListOf<Triple<String, Int, Int>>()
        var i = 0
        while (i + 2 < tokens.size) {
            val rawId = normalizeItemId(tokens[i])
            val qty = tokens[i + 1].toIntOrNull() ?: 1
            val quality = tokens[i + 2].toIntOrNull() ?: 0
            items.add(Triple(rawId, qty, quality))
            i += 3
        }
        val colorIndex = fields.getOrNull(3)?.toIntOrNull() ?: 0
        val explicitReq = fields.getOrNull(4)?.trim()?.toIntOrNull()
        val required = when {
            explicitReq != null && explicitReq > 0 -> explicitReq
            items.isNotEmpty() -> items.size
            else -> return null
        }
        return RawBundleDef(
            id = id,
            roomKey = roomKey,
            name = displayName.ifEmpty { "Bundle #$id" },
            colorIndex = colorIndex,
            requiredCount = required,
            rawItems = items
        )
    }
}
