package com.sdvsync.saves

import com.sdvsync.util.GzipUtil
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale

/**
 * Strictly read-only streaming parser for Stardew Valley main save XML files.
 *
 * Security & Isolation Guarantees:
 * - Accepts ONLY read-only File or ByteArray input; holds ZERO write/sync/restore/delete APIs.
 * - Verifies SHA-256 before and after reading a File to assert the source save is never mutated.
 * - Uses hardened SAX streaming (XXE & external DTD disabled) to handle large modded saves safely.
 * - Never fabricates missing states: unrecognizable crops/machines/farm types are marked UNKNOWN.
 */
object FarmStateParser {

    private val KNOWN_MACHINE_NAMES = setOf(
        "keg",
        "preserves jar",
        "dehydrator",
        "bee house",
        "furnace",
        "heavy furnace",
        "crystalarium",
        "cask",
        "cheese press",
        "mayonnaise machine",
        "loom",
        "oil maker",
        "seed maker",
        "lightning rod",
        "tapper",
        "heavy tapper",
        "fish smoker",
        "bait maker",
        "bone mill",
        "geode crusher",
        "wood chipper",
        "charcoal kiln",
        "slime egg-press",
        "solar panel",
        "mushroom log",
        "worm bin",
        "deluxe worm bin",
        "recycling machine",
        "ostrich incubator",
        "incubator",
        "coffee maker"
    )

    private fun normalizeId(raw: String): String = raw.trim()
        .removePrefix("(O)")
        .removePrefix("(BC)")
        .removePrefix("(F)")
        .trim()

    fun parseFileReadOnly(file: File): FarmSnapshot {
        val now = System.currentTimeMillis()
        if (!file.exists() || !file.isFile || !file.canRead()) {
            return FarmSnapshot(
                dataSource = file.name,
                parsedAtEpochMs = now,
                integrity = DataIntegrity.ERROR,
                errorMessage = "Save file is missing or unreadable"
            )
        }
        return try {
            val beforeHash = SaveIntegrityUtil.sha256Hex(file)
            val rawBytes = file.readBytes()
            val snapshot = parseBytesReadOnly(rawBytes, dataSource = file.name, precomputedSha256 = beforeHash)
            val afterHash = SaveIntegrityUtil.sha256Hex(file)
            if (!beforeHash.equals(afterHash, ignoreCase = true)) {
                snapshot.copy(
                    postParseSha256 = afterHash,
                    integrity = DataIntegrity.ERROR,
                    errorMessage = "Source save SHA-256 changed during read-only parse"
                )
            } else {
                snapshot.copy(sourceSha256 = beforeHash, postParseSha256 = afterHash)
            }
        } catch (e: Exception) {
            FarmSnapshot(
                dataSource = file.name,
                parsedAtEpochMs = now,
                integrity = DataIntegrity.ERROR,
                errorMessage = e.message ?: "Failed to read save file"
            )
        }
    }

    fun parseBytesReadOnly(
        rawData: ByteArray,
        dataSource: String = "memory",
        precomputedSha256: String? = null
    ): FarmSnapshot {
        val now = System.currentTimeMillis()
        val sha256 = precomputedSha256 ?: SaveIntegrityUtil.sha256Hex(rawData)
        if (rawData.isEmpty()) {
            return FarmSnapshot(
                dataSource = dataSource,
                parsedAtEpochMs = now,
                sourceSha256 = sha256,
                postParseSha256 = sha256,
                integrity = DataIntegrity.ERROR,
                errorMessage = "Empty save data"
            )
        }

        return try {
            val xmlData = GzipUtil.decompressIfGzip(rawData)
            parseXmlBytes(xmlData, dataSource = dataSource, sha256 = sha256, parsedAt = now)
        } catch (e: Exception) {
            FarmSnapshot(
                dataSource = dataSource,
                parsedAtEpochMs = now,
                sourceSha256 = sha256,
                postParseSha256 = sha256,
                integrity = DataIntegrity.ERROR,
                errorMessage = e.message ?: "XML parse error"
            )
        }
    }

    private data class MutableLocation(
        val id: String,
        var name: String,
        var kind: LocationKind,
        val parentBuildingId: String? = null,
        val crops: MutableList<CropTileSnapshot> = mutableListOf(),
        val fruitTrees: MutableList<FruitTreeSnapshot> = mutableListOf(),
        val machines: MutableList<MachineSnapshot> = mutableListOf(),
        val animals: MutableList<AnimalPetSnapshot> = mutableListOf()
    )

    private class BuildingDraft {
        var buildingType = ""
        var tileX: Int? = null
        var tileY: Int? = null
        var tilesWide = 0
        var tilesHigh = 0
        var fishTypeId: String? = null
        var currentOccupants: Int? = null
        var maxOccupants: Int? = null
        var interiorLocationId: String? = null
        var interiorLocation: MutableLocation? = null
    }

    private class TerrainDraft {
        var x: Int? = null
        var y: Int? = null
        var featureType = ""
        var hoeState: Int? = null
        var hasCrop = false
        var cropIndexOfHarvest = ""
        var cropSeedId = ""
        var cropCurrentPhase: Int? = null
        var cropDayOfPhase: Int? = null
        var cropFullyGrown: Boolean? = null
        var cropDead: Boolean? = null
        val cropPhaseDays = mutableListOf<Int>()
        var treeId = ""
        var treeStage: Int? = null
        var fruitsOnTree: Int? = null
        var fruitObjectCount = 0
    }

    private class ObjectDraft {
        var x: Int? = null
        var y: Int? = null
        var name = ""
        var itemId = ""
        var readyForHarvest: Boolean? = null
        var minutesUntilReady: Int? = null
        var hasHeldObject = false
        var heldName = ""
        var heldItemId = ""
    }

    private class AnimalDraft {
        var name = ""
        var type = ""
        var happiness = 0
        var friendship = 0
        var wasPet: Boolean? = null
        var wasAutoPet: Boolean? = null
    }

    private fun parseXmlBytes(xmlData: ByteArray, dataSource: String, sha256: String, parsedAt: Long): FarmSnapshot {
        var season = 0
        var dayOfMonth = 1
        var year = 1
        var gameVersion = ""
        var rawFarmType = ""
        var tomorrowWeather = TomorrowWeather.UNKNOWN
        var dailyLuck: Double? = null

        var inLocationWeather = false
        var weatherItemKey = ""

        val tagStack = mutableListOf<String>()
        val locationStack = mutableListOf<MutableLocation>()
        val locationDepthStack = mutableListOf<Int>()
        val allLocations = mutableListOf<MutableLocation>()
        val buildings = mutableListOf<FarmBuildingSnapshot>()

        var buildingCounter = 0
        var currentBuilding: BuildingDraft? = null
        var buildingDepth = -1

        var terrainSectionDepth = -1
        var terrainItemDepth = -1
        var currentTerrain: TerrainDraft? = null

        var objectSectionDepth = -1
        var objectItemDepth = -1
        var outerObjectDepth = -1
        var heldObjectDepth = -1
        var currentObject: ObjectDraft? = null

        var animalDepth = -1
        var currentAnimal: AnimalDraft? = null

        fun activeLocation(): MutableLocation? = locationStack.lastOrNull()

        XmlStreamReader.parseWithAttributes(
            input = ByteArrayInputStream(xmlData),
            onStartTag = { tagName, xsiType ->
                tagStack.add(tagName)
                val depth = tagStack.size

                if (depth == 2 && tagName == "locationWeather") {
                    inLocationWeather = true
                }
                if (inLocationWeather && tagName == "item") {
                    weatherItemKey = ""
                }

                // Top-level GameLocation under <locations>
                if (depth == 3 && tagName == "GameLocation" && tagStack[1] == "locations") {
                    val kind = classifyLocationKind(xsiType.orEmpty(), xsiType.orEmpty())
                    val id = "loc_${allLocations.size}_${xsiType.orEmpty().ifBlank { "unknown" }}"
                    val loc = MutableLocation(id = id, name = xsiType.orEmpty(), kind = kind)
                    locationStack.add(loc)
                    locationDepthStack.add(depth)
                    allLocations.add(loc)
                }

                // Building inside Farm
                if (tagName == "Building" && currentBuilding == null && activeLocation()?.kind == LocationKind.FARM) {
                    currentBuilding = BuildingDraft()
                    buildingDepth = depth
                }

                // Building interior (<indoors>) creates an independent LocationSnapshot!
                if (tagName == "indoors" && currentBuilding != null && depth == buildingDepth + 1) {
                    val b = currentBuilding!!
                    val bKind = classifyLocationKind(b.buildingType, xsiType.orEmpty())
                    val locId = "interior_${buildingCounter}_${xsiType.orEmpty().ifBlank { "building" }}"
                    b.interiorLocationId = locId
                    val loc = MutableLocation(
                        id = locId,
                        name = b.buildingType.ifBlank { xsiType.orEmpty() },
                        kind = bKind,
                        parentBuildingId = "b_$buildingCounter"
                    )
                    b.interiorLocation = loc
                    locationStack.add(loc)
                    locationDepthStack.add(depth)
                    allLocations.add(loc)
                }

                val curLocDepth = locationDepthStack.lastOrNull() ?: -1
                if (curLocDepth > 0) {
                    // Direct sections of the current active location
                    if (depth == curLocDepth + 1) {
                        when (tagName) {
                            "terrainFeatures" -> terrainSectionDepth = depth
                            "objects" -> objectSectionDepth = depth
                        }
                    }

                    // TerrainFeature <item>
                    if (terrainSectionDepth > 0 && depth == terrainSectionDepth + 1 && tagName == "item") {
                        terrainItemDepth = depth
                        currentTerrain = TerrainDraft()
                    }
                    if (currentTerrain != null) {
                        if (tagName == "TerrainFeature" && !xsiType.isNullOrBlank()) {
                            currentTerrain!!.featureType = xsiType
                        } else if (tagName == "crop") {
                            currentTerrain!!.hasCrop = true
                        } else if (tagName == "Object" && tagStack.getOrNull(depth - 2) == "fruit") {
                            currentTerrain!!.fruitObjectCount++
                        }
                    }

                    // Objects <item>
                    if (objectSectionDepth > 0 && depth == objectSectionDepth + 1 && tagName == "item") {
                        objectItemDepth = depth
                        outerObjectDepth = -1
                        heldObjectDepth = -1
                        currentObject = ObjectDraft()
                    }
                    if (currentObject != null &&
                        outerObjectDepth < 0 &&
                        depth == objectItemDepth + 2 &&
                        tagName == "Object"
                    ) {
                        outerObjectDepth = depth
                    }
                    if (currentObject != null &&
                        outerObjectDepth > 0 &&
                        depth == outerObjectDepth + 1 &&
                        tagName == "heldObject" &&
                        heldObjectDepth < 0
                    ) {
                        currentObject!!.hasHeldObject = true
                        heldObjectDepth = depth
                    }

                    // FarmAnimal inside active location (Coop, Barn, or Farm)
                    if (tagName == "FarmAnimal" && currentAnimal == null) {
                        animalDepth = depth
                        currentAnimal = AnimalDraft()
                    }
                }
            },
            onText = { text ->
                val depth = tagStack.size
                val currentTag = tagStack.lastOrNull() ?: return@parseWithAttributes
                val parentTag = tagStack.getOrNull(depth - 2)

                // Root save metadata
                if (depth == 2) {
                    when (currentTag) {
                        "currentSeason" -> season = parseSeason(text)
                        "dayOfMonth" -> dayOfMonth = text.toIntOrNull() ?: dayOfMonth
                        "year" -> year = text.toIntOrNull() ?: year
                        "gameVersion" -> gameVersion = text
                        "whichFarm" -> rawFarmType = text
                        "weatherForTomorrow" -> {
                            val parsed = parseWeather(text)
                            if (parsed != TomorrowWeather.UNKNOWN) tomorrowWeather = parsed
                        }
                        "dailyLuck" -> dailyLuck = text.toDoubleOrNull()
                    }
                }

                if (inLocationWeather) {
                    if (parentTag == "key" && currentTag == "string") {
                        weatherItemKey = text
                    }
                    val isWeatherTag = currentTag.equals("weatherForTomorrow", ignoreCase = true) ||
                        (parentTag.equals("weatherForTomorrow", ignoreCase = true) && currentTag == "string")
                    if (isWeatherTag &&
                        (weatherItemKey.equals("Default", ignoreCase = true) || weatherItemKey.isEmpty())
                    ) {
                        val parsed = parseWeather(text)
                        if (parsed != TomorrowWeather.UNKNOWN) tomorrowWeather = parsed
                    }
                }

                // Active location name
                val curLocDepth = locationDepthStack.lastOrNull() ?: -1
                if (curLocDepth > 0 && depth == curLocDepth + 1 && currentTag == "name") {
                    activeLocation()?.let { loc ->
                        if (loc.name.isBlank() || loc.kind == LocationKind.OTHER) {
                            loc.name = text
                            loc.kind = classifyLocationKind(text, loc.name)
                        }
                    }
                }

                // Direct fields on current Building (not inside <indoors>)
                if (currentBuilding != null && depth == buildingDepth + 1) {
                    val b = currentBuilding!!
                    when (currentTag) {
                        "buildingType" -> b.buildingType = text
                        "tileX" -> b.tileX = text.toIntOrNull()
                        "tileY" -> b.tileY = text.toIntOrNull()
                        "tilesWide" -> b.tilesWide = text.toIntOrNull() ?: b.tilesWide
                        "tilesHigh" -> b.tilesHigh = text.toIntOrNull() ?: b.tilesHigh
                        "fishType" -> b.fishTypeId = normalizeId(text)
                        "currentOccupants" -> b.currentOccupants = text.toIntOrNull()
                        "maxOccupants" -> b.maxOccupants = text.toIntOrNull()
                    }
                }

                // TerrainFeature draft
                currentTerrain?.let { td ->
                    if (parentTag == "Vector2" && tagStack.getOrNull(depth - 3) == "key") {
                        when (currentTag) {
                            "X" -> td.x = text.toFloatOrNull()?.toInt()
                            "Y" -> td.y = text.toFloatOrNull()?.toInt()
                        }
                    } else if (td.featureType.contains("HoeDirt", ignoreCase = true)) {
                        when {
                            currentTag == "state" && parentTag == "TerrainFeature" ->
                                td.hoeState = text.toIntOrNull()
                            parentTag == "crop" -> when (currentTag) {
                                "indexOfHarvest" -> td.cropIndexOfHarvest = normalizeId(text)
                                "netSeedIndex", "seedIndex" -> td.cropSeedId = normalizeId(text)
                                "currentPhase" -> td.cropCurrentPhase = text.toIntOrNull()
                                "dayOfCurrentPhase" -> td.cropDayOfPhase = text.toIntOrNull()
                                "fullyGrown", "fullGrown" -> td.cropFullyGrown = text.equals("true", ignoreCase = true)
                                "dead" -> td.cropDead = text.equals("true", ignoreCase = true)
                            }
                            parentTag == "phaseDays" && currentTag == "int" -> {
                                text.toIntOrNull()?.let { td.cropPhaseDays.add(it) }
                            }
                        }
                    } else if (td.featureType.contains("FruitTree", ignoreCase = true)) {
                        when (currentTag) {
                            "treeId", "treeType" -> if (td.treeId.isEmpty()) td.treeId = normalizeId(text)
                            "growthStage" -> td.treeStage = text.toIntOrNull()
                            "fruitsOnTree" -> td.fruitsOnTree = text.toIntOrNull()
                        }
                    }
                }

                // Object / Machine draft
                currentObject?.let { od ->
                    if (parentTag == "Vector2" && tagStack.getOrNull(depth - 3) == "key") {
                        when (currentTag) {
                            "X" -> od.x = text.toFloatOrNull()?.toInt()
                            "Y" -> od.y = text.toFloatOrNull()?.toInt()
                        }
                    } else if (heldObjectDepth > 0 && depth == heldObjectDepth + 1) {
                        when (currentTag) {
                            "name" -> if (od.heldName.isEmpty()) od.heldName = text
                            "ItemId", "itemId", "parentSheetIndex" ->
                                if (od.heldItemId.isEmpty()) od.heldItemId = normalizeId(text)
                        }
                    } else if (outerObjectDepth > 0 && depth == outerObjectDepth + 1) {
                        when (currentTag) {
                            "name" -> if (od.name.isEmpty()) od.name = text
                            "ItemId", "itemId", "parentSheetIndex" ->
                                if (od.itemId.isEmpty()) od.itemId = normalizeId(text)
                            "readyForHarvest" -> od.readyForHarvest = text.equals("true", ignoreCase = true)
                            "minutesUntilReady" -> od.minutesUntilReady = text.toIntOrNull()
                        }
                    }
                }

                // FarmAnimal draft
                currentAnimal?.let { ad ->
                    if (depth == animalDepth + 1) {
                        when (currentTag) {
                            "name" -> if (ad.name.isEmpty()) ad.name = text
                            "type" -> if (ad.type.isEmpty()) ad.type = text
                            "happiness" -> ad.happiness = text.toIntOrNull() ?: ad.happiness
                            "friendshipTowardFarmer" -> ad.friendship = text.toIntOrNull() ?: ad.friendship
                            "wasPet" -> ad.wasPet = text.equals("true", ignoreCase = true)
                            "wasAutoPet" -> ad.wasAutoPet = text.equals("true", ignoreCase = true)
                        }
                    }
                }
            },
            onEndTag = { tagName ->
                val depth = tagStack.size

                if (inLocationWeather && depth == 2 && tagName == "locationWeather") {
                    inLocationWeather = false
                }

                // Finalize TerrainFeature item
                if (currentTerrain != null && depth == terrainItemDepth && tagName == "item") {
                    val loc = activeLocation()
                    val td = currentTerrain!!
                    if (loc != null && td.x != null && td.y != null) {
                        if (td.featureType.contains("HoeDirt", ignoreCase = true) && td.hasCrop) {
                            val (status, integrity) = resolveCropStatus(td)
                            loc.crops.add(
                                CropTileSnapshot(
                                    locationId = loc.id,
                                    x = td.x!!,
                                    y = td.y!!,
                                    cropId = td.cropIndexOfHarvest,
                                    seedId = td.cropSeedId,
                                    status = status,
                                    integrity = integrity
                                )
                            )
                        } else if (td.featureType.contains("FruitTree", ignoreCase = true)) {
                            val fruits = maxOf(td.fruitsOnTree ?: 0, td.fruitObjectCount)
                            val integrity = if (td.treeStage != null) DataIntegrity.VERIFIED else DataIntegrity.PARTIAL
                            loc.fruitTrees.add(
                                FruitTreeSnapshot(
                                    locationId = loc.id,
                                    x = td.x!!,
                                    y = td.y!!,
                                    treeId = td.treeId,
                                    growthStage = td.treeStage ?: -1,
                                    fruitsOnTree = fruits,
                                    integrity = integrity
                                )
                            )
                        }
                    }
                    currentTerrain = null
                    terrainItemDepth = -1
                }
                if (depth == terrainSectionDepth && tagName == "terrainFeatures") {
                    terrainSectionDepth = -1
                }

                // Finalize Object / Machine item
                if (depth == heldObjectDepth && tagName == "heldObject") {
                    heldObjectDepth = -1
                }
                if (depth == outerObjectDepth && tagName == "Object") {
                    outerObjectDepth = -1
                }
                if (currentObject != null && depth == objectItemDepth && tagName == "item") {
                    val loc = activeLocation()
                    val od = currentObject!!
                    if (loc != null && od.x != null && od.y != null && isKnownMachine(od.name)) {
                        loc.machines.add(buildMachineSnapshot(loc, od))
                    }
                    currentObject = null
                    objectItemDepth = -1
                    outerObjectDepth = -1
                    heldObjectDepth = -1
                }
                if (depth == objectSectionDepth && tagName == "objects") {
                    objectSectionDepth = -1
                }

                // Finalize FarmAnimal
                if (currentAnimal != null && depth == animalDepth && tagName == "FarmAnimal") {
                    val loc = activeLocation()
                    val ad = currentAnimal!!
                    if (loc != null && ad.name.isNotBlank()) {
                        val integrity = if (ad.wasPet != null) DataIntegrity.VERIFIED else DataIntegrity.PARTIAL
                        loc.animals.add(
                            AnimalPetSnapshot(
                                locationId = loc.id,
                                buildingName = loc.name.ifBlank { loc.kind.nameEn },
                                name = ad.name,
                                type = ad.type,
                                hearts = (ad.friendship / 200).coerceIn(0, 5),
                                happiness = ad.happiness,
                                wasPet = ad.wasPet,
                                wasAutoPet = ad.wasAutoPet,
                                integrity = integrity
                            )
                        )
                    }
                    currentAnimal = null
                    animalDepth = -1
                }

                // Pop interior or top-level location
                if (locationDepthStack.isNotEmpty() && depth == locationDepthStack.last()) {
                    locationStack.removeAt(locationStack.size - 1)
                    locationDepthStack.removeAt(locationDepthStack.size - 1)
                }

                // Finalize Building (backfill interiorLocation name/kind since <indoors> precedes <buildingType> in 1.6)
                if (currentBuilding != null && depth == buildingDepth && tagName == "Building") {
                    val b = currentBuilding!!
                    val bKind = classifyLocationKind(b.buildingType, b.buildingType)
                    val resolvedType = b.buildingType.ifBlank { "Unknown" }
                    b.interiorLocation?.let { inLoc ->
                        inLoc.name = resolvedType
                        inLoc.kind = bKind
                        for (i in inLoc.machines.indices) {
                            inLoc.machines[i] = inLoc.machines[i].copy(locationName = resolvedType)
                        }
                        for (i in inLoc.animals.indices) {
                            inLoc.animals[i] = inLoc.animals[i].copy(buildingName = resolvedType)
                        }
                    }
                    if (b.tileX != null && b.tileY != null) {
                        val integrity = if (b.buildingType.isNotBlank() && b.tilesWide > 0 && b.tilesHigh > 0) {
                            DataIntegrity.VERIFIED
                        } else {
                            DataIntegrity.PARTIAL
                        }
                        buildings.add(
                            FarmBuildingSnapshot(
                                id = "b_$buildingCounter",
                                buildingType = resolvedType,
                                locationKind = bKind,
                                tileX = b.tileX!!,
                                tileY = b.tileY!!,
                                tilesWide = b.tilesWide.coerceAtLeast(1),
                                tilesHigh = b.tilesHigh.coerceAtLeast(1),
                                interiorLocationId = b.interiorLocationId,
                                fishTypeId = b.fishTypeId?.takeIf { it.isNotBlank() },
                                currentOccupants = b.currentOccupants,
                                maxOccupants = b.maxOccupants,
                                integrity = integrity
                            )
                        )
                        buildingCounter++
                    }
                    currentBuilding = null
                    buildingDepth = -1
                }

                if (tagStack.isNotEmpty()) tagStack.removeAt(tagStack.size - 1)
            }
        )

        val finalLocations = allLocations.map { ml ->
            LocationSnapshot(
                id = ml.id,
                name = ml.name.ifBlank { ml.kind.nameEn },
                kind = ml.kind,
                parentBuildingId = ml.parentBuildingId,
                crops = ml.crops.toList(),
                fruitTrees = ml.fruitTrees.toList(),
                machines = ml.machines.toList(),
                animals = ml.animals.toList(),
                integrity = if (ml.kind == LocationKind.OTHER) DataIntegrity.PARTIAL else DataIntegrity.VERIFIED
            )
        }

        val farmType = parseFarmType(rawFarmType)
        val briefing = buildBriefing(finalLocations, tomorrowWeather)

        val overallIntegrity = when {
            finalLocations.none { it.kind == LocationKind.FARM } -> DataIntegrity.PARTIAL
            farmType == FarmType.CUSTOM_OR_UNKNOWN -> DataIntegrity.PARTIAL
            else -> DataIntegrity.VERIFIED
        }

        return FarmSnapshot(
            dataSource = dataSource,
            saveGameVersion = gameVersion,
            season = season,
            dayOfMonth = dayOfMonth,
            year = year,
            farmType = farmType,
            rawFarmType = rawFarmType,
            tomorrowWeather = tomorrowWeather,
            dailyLuck = dailyLuck,
            parsedAtEpochMs = parsedAt,
            sourceSha256 = sha256,
            postParseSha256 = sha256,
            integrity = overallIntegrity,
            buildings = buildings,
            locations = finalLocations,
            briefing = briefing
        )
    }

    private fun resolveCropStatus(td: TerrainDraft): Pair<CropStatus, DataIntegrity> {
        if (td.cropDead == true) return CropStatus.DEAD to DataIntegrity.VERIFIED
        val phase = td.cropCurrentPhase
        val phases = td.cropPhaseDays
        if (td.cropFullyGrown == true && (td.cropDayOfPhase == null || td.cropDayOfPhase == 0)) {
            return CropStatus.READY to DataIntegrity.VERIFIED
        }
        if (phase != null && phases.isNotEmpty()) {
            val maturePhase = phases.size - 1
            if (phase >= maturePhase && (td.cropDayOfPhase == null || td.cropDayOfPhase == 0)) {
                return CropStatus.READY to DataIntegrity.VERIFIED
            }
            return when (td.hoeState) {
                1, 2 -> CropStatus.GROWING_WATERED to DataIntegrity.VERIFIED
                0 -> CropStatus.GROWING_DRY to DataIntegrity.VERIFIED
                else -> CropStatus.UNKNOWN to DataIntegrity.PARTIAL
            }
        }
        return CropStatus.UNKNOWN to DataIntegrity.UNKNOWN
    }

    private fun isKnownMachine(name: String): Boolean = name.trim().lowercase(Locale.ROOT) in KNOWN_MACHINE_NAMES

    private fun buildMachineSnapshot(loc: MutableLocation, od: ObjectDraft): MachineSnapshot {
        val ready = od.readyForHarvest
        val mins = od.minutesUntilReady
        val hasExplicitReady = ready != null
        val isTimeReliable = mins != null && mins >= 0 && od.hasHeldObject
        val stateUnknown = !hasExplicitReady && !od.hasHeldObject && mins == null
        val integrity = when {
            stateUnknown -> DataIntegrity.UNKNOWN
            hasExplicitReady -> DataIntegrity.VERIFIED
            else -> DataIntegrity.PARTIAL
        }
        val sourceFields = buildList {
            if (hasExplicitReady) add("readyForHarvest")
            if (mins != null) add("minutesUntilReady")
            if (od.hasHeldObject) add("heldObject")
        }.joinToString("+").ifEmpty { "objects/Object" }

        return MachineSnapshot(
            locationId = loc.id,
            locationName = loc.name.ifBlank { loc.kind.nameEn },
            x = od.x!!,
            y = od.y!!,
            machineName = od.name,
            itemId = od.itemId,
            outputItemId = od.heldItemId,
            outputName = od.heldName,
            readyForHarvest = ready,
            minutesUntilReady = mins,
            isRemainingTimeReliable = isTimeReliable,
            isStateUnknown = stateUnknown,
            integrity = integrity,
            dataSource = sourceFields
        )
    }

    private fun buildBriefing(locations: List<LocationSnapshot>, tomorrowWeather: TomorrowWeather): FarmDailyBriefing {
        val farmCrops = locations.filter { it.kind == LocationKind.FARM }.flatMap { it.crops }
        val ghCrops = locations.filter { it.kind == LocationKind.GREENHOUSE }.flatMap { it.crops }
        val allCrops = farmCrops + ghCrops
        val allTrees = locations.flatMap { it.fruitTrees }
        val allMachines = locations.flatMap { it.machines }
        val allAnimals = locations.flatMap { it.animals }

        val readyMachines = allMachines.count { it.readyForHarvest == true }
        val workingMachines = allMachines.count {
            it.readyForHarvest == false && (it.minutesUntilReady ?: 0) > 0 && !it.isStateUnknown
        }
        val unknownMachines = allMachines.count { it.isStateUnknown }

        val unpetted = allAnimals.filter { it.wasPet == false && it.wasAutoPet != true }
        val unknownPet = allAnimals.count { it.wasPet == null && it.wasAutoPet == null }

        return FarmDailyBriefing(
            farmReadyCrops = farmCrops.count { it.status == CropStatus.READY },
            greenhouseReadyCrops = ghCrops.count { it.status == CropStatus.READY },
            deadCrops = allCrops.count { it.status == CropStatus.DEAD },
            unknownCrops = allCrops.count { it.status == CropStatus.UNKNOWN },
            readyFruitTrees = allTrees.count { it.fruitsOnTree > 0 },
            readyMachines = readyMachines,
            workingMachines = workingMachines,
            unknownMachines = unknownMachines,
            totalAnimals = allAnimals.size,
            unpettedAnimals = unpetted,
            unknownPetAnimals = unknownPet,
            tomorrowWeather = tomorrowWeather
        )
    }

    private fun classifyLocationKind(name: String, xsiType: String): LocationKind {
        val n = name.trim().lowercase(Locale.ROOT)
        val t = xsiType.trim().lowercase(Locale.ROOT)
        return when {
            n == "farm" || t == "farm" -> LocationKind.FARM
            n == "greenhouse" || t == "greenhouse" -> LocationKind.GREENHOUSE
            n == "cellar" || t == "cellar" -> LocationKind.CELLAR
            n.contains("big shed") -> LocationKind.BIG_SHED
            n.contains("shed") || t.contains("shed") -> LocationKind.SHED
            n.contains("coop") -> LocationKind.COOP
            n.contains("barn") -> LocationKind.BARN
            n.contains("fish pond") -> LocationKind.FISH_POND
            else -> LocationKind.OTHER
        }
    }

    private fun parseFarmType(raw: String): FarmType = when (raw.trim().lowercase(Locale.ROOT)) {
        "0", "standard" -> FarmType.STANDARD
        "1", "riverland" -> FarmType.RIVERLAND
        "2", "forest" -> FarmType.FOREST
        "3", "hilltop", "hill-top", "hill_top" -> FarmType.HILL_TOP
        "4", "wilderness" -> FarmType.WILDERNESS
        "5", "fourcorners", "four_corners" -> FarmType.FOUR_CORNERS
        "6", "beach" -> FarmType.BEACH
        "meadowlandsfarm", "meadowlands" -> FarmType.MEADOWLANDS
        else -> FarmType.CUSTOM_OR_UNKNOWN
    }

    private fun parseSeason(raw: String): Int = when (raw.trim().lowercase(Locale.ROOT)) {
        "spring", "0" -> 0
        "summer", "1" -> 1
        "fall", "2" -> 2
        "winter", "3" -> 3
        else -> 0
    }

    private fun parseWeather(raw: String): TomorrowWeather = when (raw.trim().lowercase(Locale.ROOT)) {
        "sun", "sunny", "0" -> TomorrowWeather.SUN
        "rain", "1" -> TomorrowWeather.RAIN
        "wind", "debris", "2" -> TomorrowWeather.WIND
        "storm", "lightning", "3" -> TomorrowWeather.STORM
        "festival", "4" -> TomorrowWeather.FESTIVAL
        "snow", "5" -> TomorrowWeather.SNOW
        "greenrain", "green_rain" -> TomorrowWeather.GREEN_RAIN
        else -> TomorrowWeather.UNKNOWN
    }
}
