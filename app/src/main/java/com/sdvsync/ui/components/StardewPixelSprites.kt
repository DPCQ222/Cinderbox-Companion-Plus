package com.sdvsync.ui.components

import androidx.compose.ui.graphics.Color
import com.sdvsync.ui.theme.StardewSeason

/**
 * Rich multi-color 16x16 Stardew Valley pixel sprites with dark chestnut outlines.
 * Index 0 is always Color.Transparent.
 */
object StardewPixelSprites {

    // Palette indices for Junimo:
    // 1 = dark outline (#3D1A08), 2 = main body, 3 = bright highlight, 4 = shaded belly, 5 = leaf/stem, 6 = eyes
    val junimoGreenPalette = listOf(
        Color.Transparent,
        Color(0xFF3D1A08),
        Color(0xFF6CC44A),
        Color(0xFFA8E878),
        Color(0xFF458C2B),
        Color(0xFF2E6B1A),
        Color(0xFF221108)
    )

    val junimoGoldPalette = listOf(
        Color.Transparent,
        Color(0xFF3D1A08),
        Color(0xFFFFC838),
        Color(0xFFFFEE88),
        Color(0xFFD98B1C),
        Color(0xFF4D9430),
        Color(0xFF221108)
    )

    val junimoPinkPalette = listOf(
        Color.Transparent,
        Color(0xFF3D1A08),
        Color(0xFFF588B4),
        Color(0xFFFFC4DC),
        Color(0xFFC85482),
        Color(0xFF4D9430),
        Color(0xFF221108)
    )

    val junimoBluePalette = listOf(
        Color.Transparent,
        Color(0xFF3D1A08),
        Color(0xFF5CB8E8),
        Color(0xFFA8E4FF),
        Color(0xFF347EB0),
        Color(0xFF4D9430),
        Color(0xFF221108)
    )

    fun junimoPaletteForSeason(season: StardewSeason): List<Color> = when (season) {
        StardewSeason.SPRING -> junimoGreenPalette
        StardewSeason.SUMMER -> junimoGoldPalette
        StardewSeason.FALL -> junimoPinkPalette
        StardewSeason.WINTER -> junimoBluePalette
    }

    // 16x16 authentic soft-edged Stardew Junimo idle frame (4=soft dark edge, 2=body, 3=highlight, 6=thin ink limbs/eyes/stem)
    val JunimoFrame1 = arrayOf(
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 6, 6, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 6, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 4, 4, 0, 4, 4, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 4, 3, 3, 2, 2, 2, 4, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 4, 3, 3, 2, 2, 2, 2, 2, 4, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 4, 3, 2, 2, 2, 2, 2, 2, 4, 0, 0, 0, 0),
        intArrayOf(0, 0, 6, 4, 3, 6, 2, 2, 6, 2, 2, 4, 6, 0, 0, 0),
        intArrayOf(0, 6, 0, 4, 2, 6, 2, 2, 6, 2, 2, 4, 0, 6, 0, 0),
        intArrayOf(0, 0, 0, 4, 2, 2, 2, 2, 2, 2, 4, 4, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 4, 2, 2, 2, 2, 2, 4, 4, 4, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 4, 4, 4, 4, 4, 4, 4, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 4, 4, 4, 4, 4, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 6, 0, 0, 0, 6, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 6, 0, 0, 0, 6, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    )

    // 16x16 authentic soft-edged Stardew Junimo cheerful hop frame (arms raised)
    val JunimoFrame2 = arrayOf(
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 6, 6, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 6, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 4, 4, 0, 4, 4, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 6, 0, 0, 4, 3, 3, 2, 2, 2, 4, 0, 0, 6, 0, 0),
        intArrayOf(0, 0, 6, 4, 3, 3, 2, 2, 2, 2, 2, 4, 6, 0, 0, 0),
        intArrayOf(0, 0, 0, 4, 3, 2, 2, 2, 2, 2, 2, 4, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 4, 3, 6, 2, 2, 6, 2, 2, 4, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 4, 2, 6, 2, 2, 6, 2, 2, 4, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 4, 2, 2, 2, 2, 2, 2, 4, 4, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 4, 2, 2, 2, 2, 2, 4, 4, 4, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 4, 4, 4, 4, 4, 4, 4, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 4, 4, 4, 4, 4, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 6, 0, 0, 0, 0, 0, 6, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    )

    // 16x16 Golden Parsnip / Farm Save icon (1=outline, 2=cream root, 3=tan shade, 4=leaf green, 5=leaf bright)
    val FarmSavePalette = listOf(
        Color.Transparent,
        Color(0xFF3D1A08),
        Color(0xFFFFF0C4),
        Color(0xFFE0B46A),
        Color(0xFF4D9430),
        Color(0xFF88D456)
    )

    val FarmSaveSprite = arrayOf(
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 0, 1, 1, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1, 5, 4, 1, 5, 4, 1, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1, 4, 4, 4, 4, 1, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 1, 1, 4, 5, 4, 1, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 1, 2, 2, 1, 4, 1, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 1, 2, 2, 2, 2, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 2, 2, 2, 3, 2, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 1, 2, 2, 2, 3, 3, 1, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 1, 2, 2, 3, 3, 1, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 2, 2, 3, 3, 1, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 2, 3, 3, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 1, 2, 3, 3, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 1, 3, 3, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 1, 3, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    )

    // 16x16 Treasure Chest / Download icon (1=outline, 2=wood, 3=wood light, 4=gold trim, 5=gold bright)
    val ChestDownloadPalette = listOf(
        Color.Transparent,
        Color(0xFF3D1A08),
        Color(0xFFB15818),
        Color(0xFFE08C38),
        Color(0xFFD9981E),
        Color(0xFFFFE04A)
    )

    val ChestDownloadSprite = arrayOf(
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0),
        intArrayOf(0, 1, 4, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 4, 1, 0),
        intArrayOf(0, 1, 5, 3, 2, 2, 2, 2, 2, 2, 2, 2, 3, 5, 1, 0),
        intArrayOf(0, 1, 4, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 4, 1, 0),
        intArrayOf(0, 1, 4, 4, 4, 4, 4, 5, 5, 4, 4, 4, 4, 4, 1, 0),
        intArrayOf(0, 1, 1, 1, 1, 1, 1, 5, 5, 1, 1, 1, 1, 1, 1, 0),
        intArrayOf(0, 1, 4, 2, 2, 2, 1, 4, 4, 1, 2, 2, 2, 4, 1, 0),
        intArrayOf(0, 1, 4, 2, 3, 2, 2, 1, 1, 2, 2, 3, 2, 4, 1, 0),
        intArrayOf(0, 1, 4, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 4, 1, 0),
        intArrayOf(0, 1, 4, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 4, 1, 0),
        intArrayOf(0, 1, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 1, 0),
        intArrayOf(0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    )

    // 16x16 Leather Handbook / Collections icon (1=outline, 2=leather red-brown, 3=leather highlight, 4=parchment pages, 5=gold clasp)
    val HandbookPalette = listOf(
        Color.Transparent,
        Color(0xFF3D1A08),
        Color(0xFF9C3D28),
        Color(0xFFC96042),
        Color(0xFFFFF0C4),
        Color(0xFFFFD84A)
    )

    val HandbookSprite = arrayOf(
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0),
        intArrayOf(0, 0, 1, 3, 3, 2, 2, 2, 2, 2, 2, 2, 2, 1, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 5, 5, 5, 5, 2, 2, 2, 1, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 5, 4, 4, 5, 2, 2, 2, 1, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 5, 5, 5, 5, 2, 2, 2, 1, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 2, 2, 2, 2, 2, 2, 2, 1, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 2, 2, 2, 2, 2, 2, 5, 1, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 2, 2, 2, 2, 2, 2, 5, 1, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 2, 2, 2, 2, 2, 2, 2, 1, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 2, 2, 2, 2, 2, 2, 2, 1, 0, 0),
        intArrayOf(0, 0, 1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 1, 0, 0),
        intArrayOf(0, 0, 1, 1, 4, 4, 4, 4, 4, 4, 4, 4, 4, 1, 0, 0),
        intArrayOf(0, 0, 0, 1, 4, 4, 4, 4, 4, 4, 4, 4, 1, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    )

    // 16x16 Copper Gear / Settings icon (1=outline, 2=copper, 3=copper highlight, 4=copper shade)
    val CopperGearPalette = listOf(
        Color.Transparent,
        Color(0xFF3D1A08),
        Color(0xFFD67E38),
        Color(0xFFFFBC6E),
        Color(0xFF944818)
    )

    val CopperGearSprite = arrayOf(
        intArrayOf(0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 1, 3, 2, 1, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 1, 0, 1, 1, 3, 2, 1, 1, 0, 1, 1, 0, 0),
        intArrayOf(0, 1, 3, 2, 1, 3, 3, 2, 2, 2, 2, 1, 2, 4, 1, 0),
        intArrayOf(0, 1, 2, 2, 3, 2, 2, 1, 1, 2, 2, 2, 2, 4, 1, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 1, 0, 0, 1, 2, 2, 4, 1, 0, 0),
        intArrayOf(1, 1, 1, 3, 2, 1, 0, 0, 0, 0, 1, 2, 4, 1, 1, 1),
        intArrayOf(1, 3, 3, 2, 1, 0, 0, 0, 0, 0, 0, 1, 2, 2, 4, 1),
        intArrayOf(1, 2, 2, 2, 1, 0, 0, 0, 0, 0, 0, 1, 2, 4, 4, 1),
        intArrayOf(1, 1, 1, 2, 2, 1, 0, 0, 0, 0, 1, 4, 4, 1, 1, 1),
        intArrayOf(0, 0, 1, 2, 2, 2, 1, 0, 0, 1, 4, 4, 4, 1, 0, 0),
        intArrayOf(0, 1, 2, 2, 2, 2, 2, 1, 1, 4, 4, 4, 4, 4, 1, 0),
        intArrayOf(0, 1, 2, 4, 1, 2, 4, 4, 4, 4, 4, 1, 4, 4, 1, 0),
        intArrayOf(0, 0, 1, 1, 0, 1, 1, 4, 4, 1, 1, 0, 1, 1, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 1, 4, 4, 1, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0)
    )

    // 12x12 Gold Quality Star (for Mod updates & highlights)
    val GoldStarPalette = listOf(
        Color.Transparent,
        Color(0xFF4A1F0A),
        Color(0xFFFFDC38),
        Color(0xFFFFF8B0),
        Color(0xFFD98A18)
    )

    val GoldStarSprite = arrayOf(
        intArrayOf(0, 0, 0, 0, 0, 1, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 3, 2, 1, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 3, 2, 1, 0, 0, 0, 0),
        intArrayOf(1, 1, 1, 1, 3, 3, 2, 2, 1, 1, 1, 1),
        intArrayOf(0, 1, 3, 3, 2, 2, 2, 2, 2, 4, 1, 0),
        intArrayOf(0, 0, 1, 2, 2, 2, 2, 2, 4, 1, 0, 0),
        intArrayOf(0, 0, 0, 1, 2, 2, 2, 4, 1, 0, 0, 0),
        intArrayOf(0, 0, 1, 2, 2, 4, 4, 2, 4, 1, 0, 0),
        intArrayOf(0, 0, 1, 2, 4, 1, 1, 4, 4, 1, 0, 0),
        intArrayOf(0, 1, 4, 1, 1, 0, 0, 1, 1, 4, 1, 0),
        intArrayOf(0, 1, 1, 0, 0, 0, 0, 0, 0, 1, 1, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    )

    // 10x10 Gold Coin sprite (for farmer money / save cards)
    val GoldCoinPalette = listOf(
        Color.Transparent,
        Color(0xFF4A1F0A),
        Color(0xFFFFD028),
        Color(0xFFFFF49E),
        Color(0xFFC87E14)
    )

    val GoldCoinSprite = arrayOf(
        intArrayOf(0, 0, 1, 1, 1, 1, 1, 1, 0, 0),
        intArrayOf(0, 1, 3, 3, 2, 2, 2, 4, 1, 0),
        intArrayOf(1, 3, 3, 2, 2, 2, 2, 2, 4, 1),
        intArrayOf(1, 3, 2, 4, 2, 2, 4, 2, 4, 1),
        intArrayOf(1, 2, 2, 4, 2, 2, 4, 2, 4, 1),
        intArrayOf(1, 2, 2, 4, 2, 2, 4, 2, 4, 1),
        intArrayOf(1, 2, 2, 2, 4, 4, 2, 2, 4, 1),
        intArrayOf(1, 4, 2, 2, 2, 2, 2, 4, 4, 1),
        intArrayOf(0, 1, 4, 4, 4, 4, 4, 4, 1, 0),
        intArrayOf(0, 0, 1, 1, 1, 1, 1, 1, 0, 0)
    )

    // ── Toolbar Multi-Color Dark-Outlined 14x14 Pixel Sprites ──────────
    val ToolbarPlayPalette = listOf(
        Color.Transparent,
        Color(0xFF5B2B29),
        Color(0xFF4EB838),
        Color(0xFF9CF078),
        Color(0xFF2B7A1E)
    )

    val ToolbarPlaySprite = arrayOf(
        intArrayOf(0, 0, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 3, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 3, 3, 2, 1, 1, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 2, 2, 1, 1, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 2, 2, 2, 2, 1, 1, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 2, 2, 2, 2, 2, 2, 1, 0),
        intArrayOf(0, 0, 1, 2, 2, 2, 2, 2, 2, 2, 2, 4, 1, 0),
        intArrayOf(0, 0, 1, 2, 2, 2, 2, 2, 2, 4, 1, 1, 0, 0),
        intArrayOf(0, 0, 1, 2, 2, 2, 2, 4, 1, 1, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 2, 4, 4, 1, 1, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 4, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    )

    val ToolbarBackPalette = listOf(
        Color.Transparent,
        Color(0xFF5B2B29),
        Color(0xFFE08C32),
        Color(0xFFFFD478),
        Color(0xFFA85212)
    )

    val ToolbarBackSprite = arrayOf(
        intArrayOf(0, 0, 0, 0, 0, 0, 1, 1, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 1, 3, 1, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 3, 2, 1, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 1, 3, 2, 2, 1, 1, 1, 1, 1, 1, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 2, 3, 3, 3, 3, 3, 1, 0),
        intArrayOf(0, 1, 3, 2, 2, 2, 2, 2, 2, 2, 2, 2, 1, 0),
        intArrayOf(0, 1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 4, 1, 0),
        intArrayOf(0, 0, 1, 4, 2, 2, 2, 4, 4, 4, 4, 4, 1, 0),
        intArrayOf(0, 0, 0, 1, 4, 2, 4, 1, 1, 1, 1, 1, 1, 0),
        intArrayOf(0, 0, 0, 0, 1, 4, 4, 1, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 1, 4, 1, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 1, 1, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    )

    val ToolbarRefreshPalette = listOf(
        Color.Transparent,
        Color(0xFF5B2B29),
        Color(0xFF3E98E8),
        Color(0xFFA0E4FF),
        Color(0xFF2264A8)
    )

    val ToolbarRefreshSprite = arrayOf(
        intArrayOf(0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 1, 0, 0),
        intArrayOf(0, 0, 0, 1, 3, 3, 2, 2, 2, 1, 1, 3, 1, 0),
        intArrayOf(0, 0, 1, 3, 2, 1, 1, 1, 2, 2, 2, 2, 1, 0),
        intArrayOf(0, 1, 3, 2, 1, 0, 0, 0, 1, 2, 2, 4, 1, 0),
        intArrayOf(0, 1, 2, 4, 1, 0, 0, 0, 0, 1, 1, 1, 1, 0),
        intArrayOf(0, 1, 4, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1, 1, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 3, 2, 1, 0),
        intArrayOf(0, 1, 1, 1, 1, 0, 0, 0, 0, 1, 2, 4, 1, 0),
        intArrayOf(0, 1, 3, 2, 2, 1, 0, 0, 1, 2, 4, 1, 0, 0),
        intArrayOf(0, 1, 2, 2, 2, 2, 1, 1, 2, 4, 1, 0, 0, 0),
        intArrayOf(0, 1, 4, 1, 1, 2, 4, 4, 4, 1, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 0, 0, 1, 1, 1, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    )

    val ToolbarClockPalette = listOf(
        Color.Transparent,
        Color(0xFF5B2B29),
        Color(0xFFD68428),
        Color(0xFFFFF5D4),
        Color(0xFFFFDE78),
        Color(0xFF56160C)
    )

    val ToolbarClockSprite = arrayOf(
        intArrayOf(0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 1, 4, 4, 2, 2, 2, 2, 1, 1, 0, 0),
        intArrayOf(0, 1, 4, 2, 1, 1, 1, 1, 1, 1, 2, 2, 1, 0),
        intArrayOf(0, 1, 2, 1, 3, 3, 3, 3, 3, 3, 1, 2, 1, 0),
        intArrayOf(1, 4, 1, 3, 3, 3, 5, 3, 3, 3, 3, 1, 2, 1),
        intArrayOf(1, 2, 1, 3, 3, 3, 5, 3, 3, 3, 3, 1, 2, 1),
        intArrayOf(1, 2, 1, 3, 3, 3, 5, 5, 5, 3, 3, 1, 2, 1),
        intArrayOf(1, 2, 1, 3, 3, 3, 3, 3, 3, 3, 3, 1, 2, 1),
        intArrayOf(1, 2, 1, 3, 3, 3, 3, 3, 3, 3, 3, 1, 2, 1),
        intArrayOf(0, 1, 2, 1, 3, 3, 3, 3, 3, 3, 1, 2, 1, 0),
        intArrayOf(0, 1, 2, 2, 1, 1, 1, 1, 1, 1, 2, 2, 1, 0),
        intArrayOf(0, 0, 1, 1, 2, 2, 2, 2, 2, 2, 1, 1, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    )

    val ToolbarImportPalette = listOf(
        Color.Transparent,
        Color(0xFF5B2B29),
        Color(0xFFE8A438),
        Color(0xFFFFDE88),
        Color(0xFFB46C18),
        Color(0xFF3A8CE0)
    )

    val ToolbarImportSprite = arrayOf(
        intArrayOf(0, 0, 0, 0, 0, 1, 5, 5, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 1, 5, 5, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 1, 1, 1, 1, 1, 5, 5, 1, 1, 0, 0, 0, 0),
        intArrayOf(1, 3, 3, 3, 1, 5, 5, 5, 5, 1, 1, 1, 0, 0),
        intArrayOf(1, 3, 2, 2, 2, 1, 5, 5, 1, 3, 3, 2, 1, 0),
        intArrayOf(1, 2, 2, 2, 2, 2, 1, 1, 2, 2, 2, 2, 1, 0),
        intArrayOf(1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 4, 1, 0),
        intArrayOf(1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 4, 1, 0),
        intArrayOf(1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 4, 4, 1, 0),
        intArrayOf(1, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 1, 0),
        intArrayOf(0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    )

    // ── High-Contrast Dark-Outlined Sync Action Icons (14x14) ──────────
    val SyncPullPalette = listOf(
        Color.Transparent,
        Color(0xFF5B2B29),
        Color(0xFF2E8AE0),
        Color(0xFF9EE4FF),
        Color(0xFF1A589C)
    )

    val SyncPullSprite = arrayOf(
        intArrayOf(0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 3, 2, 2, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 3, 2, 2, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 3, 2, 2, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 3, 2, 2, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 1, 1, 1, 1, 3, 2, 2, 1, 1, 1, 1, 0, 0),
        intArrayOf(0, 1, 3, 3, 2, 2, 2, 2, 2, 2, 4, 1, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 2, 2, 2, 4, 1, 0, 0, 0),
        intArrayOf(0, 0, 0, 1, 2, 2, 2, 2, 4, 1, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 2, 2, 4, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 1, 4, 1, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0),
        intArrayOf(0, 1, 3, 2, 2, 2, 2, 2, 2, 2, 4, 1, 0, 0),
        intArrayOf(0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0)
    )

    val SyncPushPalette = listOf(
        Color.Transparent,
        Color(0xFF5B2B29),
        Color(0xFF47A832),
        Color(0xFFA8F27A),
        Color(0xFF256B18)
    )

    val SyncPushSprite = arrayOf(
        intArrayOf(0, 0, 0, 0, 0, 1, 1, 1, 0, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 3, 2, 4, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 1, 3, 2, 2, 2, 4, 1, 0, 0, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 2, 2, 2, 2, 4, 1, 0, 0, 0),
        intArrayOf(0, 1, 3, 3, 2, 2, 2, 2, 2, 2, 4, 1, 0, 0),
        intArrayOf(0, 1, 1, 1, 1, 3, 2, 2, 1, 1, 1, 1, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 3, 2, 2, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 3, 2, 2, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 3, 2, 2, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 3, 2, 4, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0),
        intArrayOf(0, 1, 3, 2, 2, 2, 2, 2, 2, 2, 4, 1, 0, 0),
        intArrayOf(0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0)
    )

    val SyncOkPalette = listOf(
        Color.Transparent,
        Color(0xFF5B2B29),
        Color(0xFF47A832),
        Color(0xFFFFFBF0),
        Color(0xFF256B18)
    )

    val SyncOkSprite = arrayOf(
        intArrayOf(0, 0, 0, 1, 1, 1, 1, 1, 1, 0, 0, 0),
        intArrayOf(0, 0, 1, 2, 2, 2, 2, 2, 2, 1, 0, 0),
        intArrayOf(0, 1, 2, 2, 2, 2, 2, 2, 2, 2, 1, 0),
        intArrayOf(1, 2, 2, 2, 2, 2, 2, 2, 3, 2, 2, 1),
        intArrayOf(1, 2, 2, 2, 2, 2, 2, 3, 3, 2, 4, 1),
        intArrayOf(1, 2, 2, 3, 2, 2, 3, 3, 2, 2, 4, 1),
        intArrayOf(1, 2, 2, 3, 3, 3, 3, 2, 2, 4, 4, 1),
        intArrayOf(1, 2, 2, 2, 3, 3, 2, 2, 2, 4, 4, 1),
        intArrayOf(0, 1, 2, 2, 2, 2, 2, 2, 4, 4, 1, 0),
        intArrayOf(0, 0, 1, 4, 4, 4, 4, 4, 4, 1, 0, 0),
        intArrayOf(0, 0, 0, 1, 1, 1, 1, 1, 1, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    )

    val SyncConflictPalette = listOf(
        Color.Transparent,
        Color(0xFF5B2B29),
        Color(0xFFFFC838),
        Color(0xFFFFF09A),
        Color(0xFFB82420)
    )

    val SyncConflictSprite = arrayOf(
        intArrayOf(0, 0, 0, 0, 0, 1, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 3, 2, 1, 0, 0, 0, 0),
        intArrayOf(0, 0, 0, 1, 3, 2, 2, 2, 1, 0, 0, 0),
        intArrayOf(0, 0, 0, 1, 3, 4, 4, 2, 1, 0, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 4, 4, 2, 2, 1, 0, 0),
        intArrayOf(0, 0, 1, 3, 2, 4, 4, 2, 2, 1, 0, 0),
        intArrayOf(0, 1, 3, 2, 2, 2, 2, 2, 2, 2, 1, 0),
        intArrayOf(0, 1, 2, 2, 2, 4, 4, 2, 2, 2, 1, 0),
        intArrayOf(1, 2, 2, 2, 2, 4, 4, 2, 2, 2, 2, 1),
        intArrayOf(1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 1),
        intArrayOf(1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    )

    val SummerSunOutlinedPalette = listOf(
        Color.Transparent,
        Color(0xFF5B2B29),
        Color(0xFFFFC828),
        Color(0xFFFFF490),
        Color(0xFFE07814)
    )

    val SummerSunOutlinedSprite = arrayOf(
        intArrayOf(0, 0, 0, 0, 0, 1, 1, 0, 0, 0, 0, 0),
        intArrayOf(0, 1, 0, 0, 0, 2, 2, 0, 0, 0, 1, 0),
        intArrayOf(0, 0, 1, 0, 1, 1, 1, 1, 0, 1, 0, 0),
        intArrayOf(0, 0, 0, 1, 3, 3, 2, 2, 1, 0, 0, 0),
        intArrayOf(0, 0, 1, 3, 3, 2, 2, 2, 4, 1, 0, 0),
        intArrayOf(1, 2, 1, 3, 2, 2, 2, 2, 4, 1, 2, 1),
        intArrayOf(1, 2, 1, 2, 2, 2, 2, 4, 4, 1, 2, 1),
        intArrayOf(0, 0, 1, 2, 2, 2, 4, 4, 4, 1, 0, 0),
        intArrayOf(0, 0, 0, 1, 4, 4, 4, 4, 1, 0, 0, 0),
        intArrayOf(0, 0, 1, 0, 1, 1, 1, 1, 0, 1, 0, 0),
        intArrayOf(0, 1, 0, 0, 0, 2, 2, 0, 0, 0, 1, 0),
        intArrayOf(0, 0, 0, 0, 0, 1, 1, 0, 0, 0, 0, 0)
    )
}
