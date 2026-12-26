package com.sdvsync.saves

import com.sdvsync.logging.AppLogger
import com.sdvsync.util.GzipUtil
import java.io.ByteArrayInputStream
import java.io.File

data class SaveMetadata(
    val farmerName: String,
    val farmName: String,
    val dayOfMonth: Int,
    val season: Int,
    val year: Int,
    val gameVersion: String,
    val millisecondsPlayed: Long,
    val uniqueId: String,
    val appearance: FarmerAppearance = FarmerAppearance(),
    val money: Int = 0
) {
    val daysPlayed: Int get() = (year - 1) * 112 + season * 28 + dayOfMonth

    val seasonName: String
        get() = when (season) {
            0 -> "Spring"
            1 -> "Summer"
            2 -> "Fall"
            3 -> "Winter"
            else -> "Unknown"
        }

    val displayDate: String get() = "$seasonName $dayOfMonth, Year $year"
}

class SaveMetadataParser {

    companion object {
        private const val TAG = "MetadataParser"
    }

    /**
     * Parse SaveGameInfo XML from bytes.
     * SaveGameInfo is small (~2KB) and safe to fully parse.
     */
    fun parseFromBytes(data: ByteArray): SaveMetadata? = try {
        AppLogger.d(TAG, "parseFromBytes: input size=${data.size}, isGzip=${GzipUtil.isGzip(data)}")
        val xmlData = GzipUtil.decompressIfGzip(data)
        val result = parse(ByteArrayInputStream(xmlData))
        AppLogger.d(
            TAG,
            "parseFromBytes: parsed farmer='${result.farmerName}', farm='${result.farmName}', " +
                "day=${result.dayOfMonth}, season=${result.season}, year=${result.year}"
        )
        result
    } catch (e: Exception) {
        AppLogger.e(TAG, "Failed to parse SaveGameInfo from bytes (size=${data.size})", e)
        null
    }

    /**
     * Parse SaveGameInfo XML from a file.
     */
    fun parseFromFile(file: File): SaveMetadata? {
        if (!file.exists() || file.length() == 0L) {
            AppLogger.w(TAG, "parseFromFile: file does not exist or is empty: ${file.path}")
            return null
        }
        return try {
            val rawBytes = file.readBytes()
            val xmlData = GzipUtil.decompressIfGzip(rawBytes)
            parse(ByteArrayInputStream(xmlData))
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to parse SaveGameInfo from file: ${file.path}", e)
            null
        }
    }

    private fun parse(input: java.io.InputStream): SaveMetadata {
        var farmerName = ""
        var farmName = ""
        var dayOfMonth = 1
        var season = 0
        var year = 1
        var gameVersion = ""
        var millisecondsPlayed = 0L
        var uniqueId = ""
        var money = 0

        val appearanceAccumulator = FarmerAppearanceXmlAccumulator()
        val tagStack = mutableListOf<String>()

        XmlStreamReader.parse(
            input = input,
            onStartTag = { tagName ->
                tagStack.add(tagName)
            },
            onText = { text ->
                if (tagStack.isNotEmpty()) {
                    val currentTag = tagStack.last()
                    val depthFromRoot = tagStack.size - 1 // 1 = direct child of <Farmer>
                    if (depthFromRoot == 1) {
                        when (currentTag) {
                            "name" -> if (farmerName.isEmpty()) farmerName = text
                            "farmName" -> farmName = text
                            "dayOfMonthForSaveGame" -> dayOfMonth = text.toIntOrNull() ?: 1
                            "seasonForSaveGame" -> season = text.toIntOrNull() ?: 0
                            "yearForSaveGame" -> year = text.toIntOrNull() ?: 1
                            "gameVersion" -> gameVersion = text
                            "millisecondsPlayed" -> millisecondsPlayed = text.toLongOrNull() ?: 0L
                            "uniqueIDForThisGame" -> uniqueId = text
                            "money" -> money = text.toIntOrNull() ?: money
                        }
                    }
                    appearanceAccumulator.onText(tagStack, rootIndex = 0, text = text)
                }
            },
            onEndTag = {
                if (tagStack.isNotEmpty()) tagStack.removeAt(tagStack.size - 1)
            }
        )

        return SaveMetadata(
            farmerName = farmerName,
            farmName = farmName,
            dayOfMonth = dayOfMonth,
            season = season,
            year = year,
            gameVersion = gameVersion,
            millisecondsPlayed = millisecondsPlayed,
            uniqueId = uniqueId,
            appearance = appearanceAccumulator.build(),
            money = money
        )
    }

    /**
     * Extract the unique ID from a save folder name.
     * Format: "FarmerName_123456789" -> "123456789"
     */
    fun extractUniqueId(folderName: String): String? {
        val lastUnderscore = folderName.lastIndexOf('_')
        if (lastUnderscore < 0) return null
        val id = folderName.substring(lastUnderscore + 1)
        return if (id.all { it.isDigit() }) id else null
    }
}

/**
 * Shared stateful helper that reads Farmer appearance tags relative to a farmer root node
 * (depth 0 = `<Farmer>` in SaveGameInfo, or depth 1 = `<player>` in main save XML).
 */
internal class FarmerAppearanceXmlAccumulator {
    private var isMale: Boolean = true
    private var skin: Int = 0
    private var hair: Int = 0
    private var accessory: Int = -1
    private var shoes: Int = 0
    private var bootsColorIdx: Int = -1

    private var shirtId: String = ""
    private var shirtTileIndex: Int = -1
    private var shirtDyeable: Boolean = false

    private var pantsId: String = ""
    private var pantsTileIndex: Int = -1
    private var pantsDyeable: Boolean = true

    private var hatName: String = ""
    private var hatId: String = ""
    private var hatIndex: Int = -1

    private var hairR = -1
    private var hairG = -1
    private var hairB = -1
    private var eyeR = -1
    private var eyeG = -1
    private var eyeB = -1
    private var pantsR = -1
    private var pantsG = -1
    private var pantsB = -1
    private var pantsItemR = -1
    private var pantsItemG = -1
    private var pantsItemB = -1
    private var shirtR = -1
    private var shirtG = -1
    private var shirtB = -1

    fun onText(tagStack: List<String>, rootIndex: Int, text: String) {
        val relDepth = tagStack.size - 1 - rootIndex
        if (relDepth <= 0) return
        val current = tagStack.last()
        val child1 = tagStack.getOrNull(rootIndex + 1) ?: return
        val child2 = tagStack.getOrNull(rootIndex + 2)

        when (relDepth) {
            1 -> when (current) {
                "isMale" -> isMale = text.equals("true", ignoreCase = true)
                "gender" -> isMale = !text.equals("Female", ignoreCase = true)
                "skin" -> skin = text.toIntOrNull() ?: skin
                "hair" -> hair = text.toIntOrNull() ?: hair
                "accessory" -> accessory = text.toIntOrNull() ?: accessory
                "shoes" -> shoes = text.toIntOrNull() ?: shoes
                "shirt" -> if (shirtId.isEmpty()) shirtId = text
                "pants" -> if (pantsId.isEmpty()) pantsId = text
            }
            2 -> when (child1) {
                "hairstyleColor" -> when (current) {
                    "R" -> hairR = text.toIntOrNull() ?: hairR
                    "G" -> hairG = text.toIntOrNull() ?: hairG
                    "B" -> hairB = text.toIntOrNull() ?: hairB
                }
                "newEyeColor" -> when (current) {
                    "R" -> eyeR = text.toIntOrNull() ?: eyeR
                    "G" -> eyeG = text.toIntOrNull() ?: eyeG
                    "B" -> eyeB = text.toIntOrNull() ?: eyeB
                }
                "pantsColor" -> when (current) {
                    "R" -> pantsR = text.toIntOrNull() ?: pantsR
                    "G" -> pantsG = text.toIntOrNull() ?: pantsG
                    "B" -> pantsB = text.toIntOrNull() ?: pantsB
                }
                "shirtItem" -> when (current) {
                    "ItemId", "itemId" -> shirtId = text
                    "parentSheetIndex" -> if (shirtId.isEmpty()) shirtId = text
                    "indexInTileSheet", "indexInTileSheetMale" ->
                        text.toIntOrNull()?.let { if (it >= 0) shirtTileIndex = it }
                    "dyeable" -> shirtDyeable = text.equals("true", ignoreCase = true)
                }
                "pantsItem" -> when (current) {
                    "ItemId", "itemId" -> pantsId = text
                    "parentSheetIndex" -> if (pantsId.isEmpty()) pantsId = text
                    "indexInTileSheet", "indexInTileSheetMale" ->
                        text.toIntOrNull()?.let { if (it >= 0) pantsTileIndex = it }
                    "dyeable" -> pantsDyeable = text.equals("true", ignoreCase = true)
                }
                "hat" -> when (current) {
                    "name", "DisplayName" -> if (hatName.isEmpty()) hatName = text
                    "ItemId", "itemId" -> if (hatId.isEmpty()) hatId = text
                    "which" -> text.toIntOrNull()?.let { if (it >= 0) hatIndex = it }
                }
                "boots" -> when (current) {
                    "indexInColorSheet" -> text.toIntOrNull()?.let { if (it >= 0) bootsColorIdx = it }
                }
            }
            3 -> when {
                child1 == "shirtItem" && child2 == "clothesColor" -> when (current) {
                    "R" -> shirtR = text.toIntOrNull() ?: shirtR
                    "G" -> shirtG = text.toIntOrNull() ?: shirtG
                    "B" -> shirtB = text.toIntOrNull() ?: shirtB
                }
                child1 == "pantsItem" && child2 == "clothesColor" -> when (current) {
                    "R" -> pantsItemR = text.toIntOrNull() ?: pantsItemR
                    "G" -> pantsItemG = text.toIntOrNull() ?: pantsItemG
                    "B" -> pantsItemB = text.toIntOrNull() ?: pantsItemB
                }
            }
        }
    }

    fun build(): FarmerAppearance {
        val hairArgb = if (hairR >= 0 && hairG >= 0 && hairB >= 0) {
            FarmerAppearance.composeArgb(hairR, hairG, hairB)
        } else {
            FarmerAppearance.DEFAULT_HAIR_ARGB
        }
        val eyeArgb = if (eyeR >= 0 && eyeG >= 0 && eyeB >= 0) {
            FarmerAppearance.composeArgb(eyeR, eyeG, eyeB)
        } else {
            FarmerAppearance.DEFAULT_EYE_ARGB
        }
        val pantsArgb = when {
            pantsItemR >= 0 && pantsItemG >= 0 && pantsItemB >= 0 ->
                FarmerAppearance.composeArgb(pantsItemR, pantsItemG, pantsItemB)
            pantsR >= 0 && pantsG >= 0 && pantsB >= 0 ->
                FarmerAppearance.composeArgb(pantsR, pantsG, pantsB)
            else -> FarmerAppearance.DEFAULT_PANTS_ARGB
        }
        val shirtArgb = if (shirtR >= 0 && shirtG >= 0 && shirtB >= 0) {
            FarmerAppearance.composeArgb(shirtR, shirtG, shirtB)
        } else {
            null
        }
        val finalShoes = if (bootsColorIdx >= 0) bootsColorIdx else shoes
        return FarmerAppearance(
            isMale = isMale,
            skin = skin,
            hair = hair,
            hairColorArgb = hairArgb,
            eyeColorArgb = eyeArgb,
            shirtId = shirtId,
            shirtTileIndex = shirtTileIndex,
            shirtColorArgb = shirtArgb,
            shirtDyeable = shirtDyeable,
            pantsId = pantsId,
            pantsTileIndex = pantsTileIndex,
            pantsColorArgb = pantsArgb,
            pantsDyeable = pantsDyeable,
            hatName = hatName,
            hatId = hatId,
            hatIndex = hatIndex,
            shoes = finalShoes,
            accessory = accessory
        )
    }
}
