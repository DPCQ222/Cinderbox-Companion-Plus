package com.sdvsync.saves

/**
 * Player character appearance extracted from Stardew Valley SaveGameInfo or main save XML.
 * Includes exact tile indices for 1:1 official XNB sprite compositing as well as fallback colors.
 */
data class FarmerAppearance(
    val isMale: Boolean = true,
    val skin: Int = 0,
    val hair: Int = 0,
    val hairColorArgb: Int = DEFAULT_HAIR_ARGB,
    val eyeColorArgb: Int = DEFAULT_EYE_ARGB,
    val shirtId: String = "",
    val shirtTileIndex: Int = -1,
    val shirtColorArgb: Int? = null,
    val shirtDyeable: Boolean = false,
    val pantsId: String = "",
    val pantsTileIndex: Int = -1,
    val pantsColorArgb: Int = DEFAULT_PANTS_ARGB,
    val pantsDyeable: Boolean = true,
    val hatName: String = "",
    val hatId: String = "",
    val hatIndex: Int = -1,
    val shoes: Int = 0,
    val accessory: Int = -1
) {
    companion object {
        const val DEFAULT_HAIR_ARGB: Int = 0xFF6B3B22.toInt()
        const val DEFAULT_EYE_ARGB: Int = 0xFF3A6BC4.toInt()
        const val DEFAULT_SHIRT_ARGB: Int = 0xFFD9534F.toInt()
        const val DEFAULT_PANTS_ARGB: Int = 0xFF3B669E.toInt()

        /**
         * Stardew Valley's 24 official skin tones (Characters/Farmer/skinColors.xnb midtone row).
         */
        val SKIN_PALETTE: IntArray = intArrayOf(
            0xFFFAD2AA.toInt(), // 0
            0xFFF2BE91.toInt(), // 1
            0xFFDCA174.toInt(), // 2
            0xFFB6764C.toInt(), // 3
            0xFF8C5233.toInt(), // 4
            0xFF613622.toInt(), // 5
            0xFFFFDFC4.toInt(), // 6
            0xFFFFCFA8.toInt(), // 7
            0xFFEAB388.toInt(), // 8
            0xFFD29668.toInt(), // 9
            0xFFA66C44.toInt(), // 10
            0xFF7D482B.toInt(), // 11
            0xFFEDE0C8.toInt(), // 12
            0xFFE2C9A4.toInt(), // 13
            0xFFC8A678.toInt(), // 14
            0xFF9E7B52.toInt(), // 15
            0xFF8FB886.toInt(), // 16
            0xFF84B8C4.toInt(), // 17
            0xFFA894C9.toInt(), // 18
            0xFFC7A8B8.toInt(), // 19
            0xFFC2C8CC.toInt(), // 20
            0xFF8A949E.toInt(), // 21
            0xFFE5A482.toInt(), // 22
            0xFF543022.toInt() // 23
        )

        private val HAT_NAME_TO_INDEX: Map<String, Int> = mapOf(
            "cowboy hat" to 0,
            "bowler hat" to 1,
            "top hat" to 2,
            "sombrero" to 3,
            "straw hat" to 4,
            "official cap" to 5,
            "blue bonnet" to 6,
            "plum chapeau" to 7,
            "skeleton mask" to 8,
            "goblin mask" to 9,
            "chicken mask" to 10,
            "earmuffs" to 11,
            "delicate bow" to 12,
            "tropiclip" to 13,
            "butterfly bow" to 14,
            "hunter's cap" to 15,
            "trucker hat" to 16,
            "sailor's cap" to 17,
            "good ol' cap" to 18,
            "fedora" to 19,
            "cool cap" to 20,
            "lucky bow" to 21,
            "polka bow" to 22,
            "gnome's cap" to 23,
            "eye patch" to 24,
            "santa hat" to 25,
            "tiara" to 26,
            "hard hat" to 27,
            "sou'wester" to 28,
            "daisy" to 29,
            "watermelon band" to 30,
            "mouse ears" to 31,
            "cat ears" to 32,
            "cowgal hat" to 33,
            "cowpoke hat" to 34,
            "archer's cap" to 35,
            "panda hat" to 36,
            "blue cowboy hat" to 37,
            "red cowboy hat" to 38,
            "cone hat" to 39,
            "living hat" to 40,
            "emily's magic hat" to 41,
            "mushroom cap" to 42,
            "dinosaur hat" to 43,
            "totem mask" to 44,
            "logo cap" to 45,
            "wearable dwarf helm" to 46,
            "fashion hat" to 47,
            "pumpkin mask" to 48,
            "hair bone" to 49,
            "knight's helmet" to 50,
            "squire's helmet" to 51,
            "spotted headscarf" to 52,
            "beanie" to 53,
            "floppy beanie" to 54,
            "fishing hat" to 55,
            "blobfish mask" to 56,
            "party hat" to 57,
            "arcane hat" to 60,
            "chef hat" to 61,
            "pirate hat" to 62,
            "flat topped hat" to 63,
            "elegant turban" to 64,
            "white turban" to 65,
            "garbage hat" to 66,
            "golden mask" to 67,
            "propeller hat" to 68,
            "bridal veil" to 69,
            "witch hat" to 70,
            "copper pan" to 71,
            "green turban" to 72,
            "magic cowboy hat" to 73,
            "magic turban" to 74,
            "golden helmet" to 75,
            "deluxe pirate hat" to 76,
            "pink bow" to 77,
            "frog hat" to 78,
            "small cap" to 79,
            "bluebird mask" to 80,
            "deluxe cowboy hat" to 81,
            "mr. qi's hat" to 82,
            "dark cowboy hat" to 83,
            "radioactive goggles" to 84,
            "swashbuckler hat" to 85,
            "qi mask" to 86,
            "star helmet" to 87,
            "sunglasses" to 88,
            "goggles" to 89,
            "forager's hat" to 90,
            "tiger hat" to 91,
            "warrior helmet" to 93,
            "abigail's bow" to 94,
            "tricorn hat" to 95,
            "joja cap" to 96,
            "laurel wreath crown" to 97,
            "gil's hat" to 98,
            "blue bow" to 99,
            "dark velvet bow" to 100,
            "mummy mask" to 101,
            "bucket hat" to 102,
            "squid hat" to 103,
            "sports cap" to 104,
            "red fez" to 105,
            "ribbons" to 106,
            "dark ballcap" to 107,
            "junimo hat" to 108,
            "paper hat" to 109,
            "pageboy cap" to 110,
            "jester hat" to 111,
            "blue ribbon" to 112,
            "governor's hat" to 113,
            "white bow" to 114,
            "space helmet" to 115,
            "infinity crown" to 116
        )

        fun skinColorForIndex(index: Int): Int = SKIN_PALETTE[index.coerceIn(0, SKIN_PALETTE.lastIndex)]

        fun composeArgb(r: Int, g: Int, b: Int, a: Int = 255): Int =
            ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
    }

    fun resolvedSkinArgb(): Int = skinColorForIndex(skin)

    fun resolvedShirtIndex(): Int {
        if (shirtTileIndex >= 0) return shirtTileIndex
        val raw = shirtId.removePrefix("(S)").trim().toIntOrNull() ?: return 0
        return if (raw >= 1000) raw - 1000 else raw.coerceAtLeast(0)
    }

    fun resolvedPantsIndex(): Int {
        if (pantsTileIndex >= 0) return pantsTileIndex
        val raw = pantsId.removePrefix("(P)").trim().toIntOrNull() ?: return 0
        return raw.coerceAtLeast(0)
    }

    fun resolvedHatIndex(): Int {
        if (hatIndex >= 0) return hatIndex
        val numericId = hatId.removePrefix("(H)").trim().toIntOrNull()
        if (numericId != null && numericId >= 0) return numericId
        val byName = HAT_NAME_TO_INDEX[hatName.trim().lowercase()]
        if (byName != null) return byName
        val normalizedId = hatId.removePrefix("(H)").trim().lowercase()
        if (normalizedId.isNotEmpty()) {
            HAT_NAME_TO_INDEX.entries.firstOrNull { (k, _) ->
                k.replace(" ", "").replace("'", "") == normalizedId
            }?.let { return it.value }
        }
        return -1
    }

    /**
     * Resolve fallback shirt color when official XNB sprite sheets are unavailable.
     */
    fun resolvedShirtArgb(): Int {
        val explicit = shirtColorArgb
        if (explicit != null && (explicit and 0x00FFFFFF) != 0x00FFFFFF && (explicit ushr 24) > 0) {
            return explicit
        }
        val cleanId = shirtId.removePrefix("(S)").trim()
        if (cleanId.isNotEmpty()) {
            val palette = intArrayOf(
                0xFFD9534F.toInt(),
                0xFF4A89C7.toInt(),
                0xFF569E4B.toInt(),
                0xFFE38B3D.toInt(),
                0xFF9B64B8.toInt(),
                0xFFE3688B.toInt(),
                0xFF3E949E.toInt(),
                0xFFD4A83B.toInt(),
                0xFF7D5A44.toInt(),
                0xFFE8DCC4.toInt()
            )
            val hash = cleanId.toIntOrNull() ?: cleanId.hashCode()
            val idx = ((hash % palette.size) + palette.size) % palette.size
            return palette[idx]
        }
        return if (isMale) DEFAULT_SHIRT_ARGB else 0xFFE3688B.toInt()
    }
}
