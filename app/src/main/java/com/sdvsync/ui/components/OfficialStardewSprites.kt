package com.sdvsync.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sdvsync.saves.FarmerAppearance
import com.sdvsync.saves.assets.OfficialGameAssets
import com.sdvsync.ui.theme.StardewSeason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Renders the exact 1:1 official Stardew Valley full-body standing farmer sprite
 * composited at runtime from the user's installed Cinderbox `GameFiles/Content/Characters/Farmer/` XNB sheets.
 * Cleanly falls back to [FarmerPixelPortrait] when game files have not been downloaded yet.
 */
@Composable
fun OfficialFarmerSprite(
    appearance: FarmerAppearance,
    modifier: Modifier = Modifier,
    width: Dp = 48.dp,
    height: Dp = 72.dp
) {
    val cached = OfficialGameAssets.getCachedFarmerSprite(appearance)
    val officialBitmap = cached ?: produceState<ImageBitmap?>(initialValue = null, key1 = appearance) {
        value = withContext(Dispatchers.IO) {
            OfficialGameAssets.loadFarmerSprite(appearance)
        }
    }.value

    Box(
        modifier = modifier.size(width = width, height = height),
        contentAlignment = Alignment.BottomCenter
    ) {
        if (officialBitmap != null) {
            Image(
                bitmap = officialBitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            FarmerPixelPortrait(
                appearance = appearance,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Renders the official `Characters/Junimo.xnb` sprite tinted for the active season,
 * falling back to the built-in pixel sprite if game files are absent.
 */
@Composable
fun OfficialJunimoSprite(season: StardewSeason, size: Dp = 36.dp, modifier: Modifier = Modifier, frameIndex: Int = 0) {
    val tintColor = when (season) {
        StardewSeason.SPRING -> Color(0xFF6CD645)
        StardewSeason.SUMMER -> Color(0xFFFFD845)
        StardewSeason.FALL -> Color(0xFFF08438)
        StardewSeason.WINTER -> Color(0xFF66C6F5)
    }
    val tintArgb = tintColor.toArgb()
    val cached = OfficialGameAssets.getCachedJunimoSprite(tintArgb, frameIndex)
        ?: OfficialGameAssets.getCachedJunimoSprite(tintArgb, 0)
    val officialBitmap = produceState<ImageBitmap?>(initialValue = cached, key1 = tintArgb, key2 = frameIndex) {
        if (value == null || OfficialGameAssets.getCachedJunimoSprite(tintArgb, frameIndex) == null) {
            value = withContext(Dispatchers.IO) {
                OfficialGameAssets.loadJunimoSprite(tintArgb, frameIndex)
            }
        }
    }.value

    if (officialBitmap != null) {
        Image(
            bitmap = officialBitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.None,
            modifier = modifier.size(size)
        )
    } else {
        PixelIcon(
            pixelData = if (frameIndex % 2 == 0) {
                StardewPixelSprites.JunimoFrame1
            } else {
                StardewPixelSprites.JunimoFrame2
            },
            palette = StardewPixelSprites.junimoPaletteForSeason(season),
            size = size,
            modifier = modifier
        )
    }
}

/**
 * Official Stardew LoadGameMenu gold coin icon (`Cursors.xnb`), with crisp pixel fallback.
 */
@Composable
fun OfficialGoldCoinIcon(size: Dp = 15.dp, modifier: Modifier = Modifier) {
    val cached = OfficialGameAssets.getCachedGoldCoin()
    val bitmap = cached ?: produceState<ImageBitmap?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { OfficialGameAssets.loadGoldCoinIcon() }
    }.value

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.None,
            modifier = modifier.size(size)
        )
    } else {
        Canvas(modifier = modifier.size(size)) {
            val u = this.size.width / 7f
            val o = Color(0xFF5B2B29)
            val y = Color(0xFFFFD43B)
            val h = Color(0xFFFFF7A8)
            val d = Color(0xFFD98A14)
            val rows = arrayOf(
                "..OOO..",
                ".OHYYO.",
                "OHYYDYO",
                "OYYDDYO",
                "OYYDDYO",
                ".OYYDO.",
                "..OOO.."
            )
            for (ry in rows.indices) {
                for (rx in rows[ry].indices) {
                    val c = when (rows[ry][rx]) {
                        'O' -> o
                        'Y' -> y
                        'H' -> h
                        'D' -> d
                        else -> continue
                    }
                    drawRect(c, Offset(rx * u, ry * u), Size(u + 0.5f, u + 0.5f))
                }
            }
        }
    }
}

/**
 * Official Stardew LoadGameMenu stopwatch clock icon (`Cursors.xnb`), with crisp pixel fallback.
 */
@Composable
fun OfficialClockIcon(size: Dp = 15.dp, modifier: Modifier = Modifier) {
    val cached = OfficialGameAssets.getCachedClock()
    val bitmap = cached ?: produceState<ImageBitmap?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { OfficialGameAssets.loadClockIcon() }
    }.value

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.None,
            modifier = modifier.size(size)
        )
    } else {
        PixelIcon(
            pixelData = StardewPixelSprites.ToolbarClockSprite,
            palette = StardewPixelSprites.ToolbarClockPalette,
            size = size,
            modifier = modifier
        )
    }
}

/**
 * Renders an official 16x16 Stardew Valley object icon from `Maps/springobjects.xnb`.
 * Supports optional dark silhouette mode (authentic Stardew Collections missing-item look).
 */
@Composable
fun OfficialItemSprite(
    itemId: String,
    size: Dp = 22.dp,
    dimmed: Boolean = false,
    silhouette: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cached = OfficialGameAssets.getCachedItemSprite(itemId)
    val bitmap = (
        cached ?: produceState<ImageBitmap?>(initialValue = null, key1 = itemId) {
            value = withContext(Dispatchers.IO) { OfficialGameAssets.loadItemSprite(itemId) }
        }.value
        ) ?: return

    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.None,
        colorFilter = if (silhouette) ColorFilter.tint(Color(0xBB2E1A10)) else null,
        modifier = modifier
            .size(size)
            .alpha(if (dimmed && !silhouette) 0.42f else 1f)
    )
}

/**
 * Renders an official Stardew Valley crafting or cooking recipe icon
 * from either `Maps/springobjects.xnb` or `TileSheets/Craftables.xnb`.
 */
@Composable
fun OfficialRecipeSprite(recipeName: String, size: Dp = 26.dp, dimmed: Boolean = false, modifier: Modifier = Modifier) {
    val spec = com.sdvsync.saves.StardewRecipeCatalog.iconFor(recipeName) ?: return
    val cached = if (spec.isCraftable) {
        OfficialGameAssets.getCachedCraftableSprite(spec.spriteIndex)
    } else {
        OfficialGameAssets.getCachedItemSprite(spec.spriteIndex.toString())
    }
    val bitmap = (
        cached ?: produceState<ImageBitmap?>(initialValue = null, key1 = spec) {
            value = withContext(Dispatchers.IO) {
                if (spec.isCraftable) {
                    OfficialGameAssets.loadCraftableSprite(spec.spriteIndex)
                } else {
                    OfficialGameAssets.loadItemSprite(spec.spriteIndex.toString())
                }
            }
        }.value
        ) ?: return

    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.None,
        modifier = modifier
            .size(size)
            .alpha(if (dimmed) 0.48f else 1f)
    )
}

/**
 * Renders an official Stardew Valley farm animal sprite from `Animals/<AnimalType>.xnb`.
 */
@Composable
fun OfficialAnimalSprite(animalType: String, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val cached = OfficialGameAssets.getCachedAnimalSprite(animalType)
    val bitmap = (
        cached ?: produceState<ImageBitmap?>(initialValue = null, key1 = animalType) {
            value = withContext(Dispatchers.IO) { OfficialGameAssets.loadAnimalSprite(animalType) }
        }.value
        ) ?: return

    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.None,
        modifier = modifier.size(size)
    )
}

/**
 * Renders an official 64x64 Stardew Valley NPC portrait from `Portraits/<NpcName>.xnb`
 * inside a carved Stardew wooden portrait frame.
 */
@Composable
fun OfficialNpcPortrait(npcName: String, size: Dp = 46.dp, modifier: Modifier = Modifier) {
    val cached = OfficialGameAssets.getCachedNpcPortrait(npcName)
    val bitmap = (
        cached ?: produceState<ImageBitmap?>(initialValue = null, key1 = npcName) {
            value = withContext(Dispatchers.IO) { OfficialGameAssets.loadNpcPortrait(npcName) }
        }.value
        ) ?: return

    Box(
        modifier = modifier
            .size(size)
            .pixelBorderThin()
            .padding(3.dp)
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.None,
            modifier = Modifier.fillMaxSize()
        )
    }
}
