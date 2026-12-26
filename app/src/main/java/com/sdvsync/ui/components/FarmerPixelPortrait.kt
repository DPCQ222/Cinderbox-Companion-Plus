package com.sdvsync.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sdvsync.R
import com.sdvsync.saves.FarmerAppearance
import com.sdvsync.ui.theme.StardewSeason
import kotlin.math.ceil

private enum class HairSilhouette {
    SHORT,
    SPIKY,
    BOB,
    LONG,
    PIGTAILS,
    CURLY,
    BALD
}

private enum class HatKind {
    NONE,
    STRAW,
    COWBOY,
    BOW,
    CROWN,
    BEANIE,
    WITCH,
    CAP
}

private fun resolveHairSilhouette(hair: Int, isMale: Boolean): HairSilhouette = when {
    hair == 52 || hair == 53 -> HairSilhouette.BALD
    hair in listOf(
        1, 2, 17, 18, 19, 20, 21, 22, 23, 27, 29, 30, 32,
        33, 35, 39, 43, 45, 48, 56, 58, 60, 62, 65, 68, 70
    ) -> HairSilhouette.LONG
    hair in listOf(24, 25, 26, 28, 34, 41, 49, 57, 63) -> HairSilhouette.PIGTAILS
    hair in listOf(16, 31, 36, 37, 38, 40, 42, 44, 46, 47, 59, 61, 64, 67, 71) -> HairSilhouette.BOB
    hair in listOf(4, 6, 8, 9, 10, 12, 14, 50, 54, 66, 69) -> HairSilhouette.SPIKY
    hair in listOf(5, 7, 13, 15, 51, 55, 72, 73) -> HairSilhouette.CURLY
    hair == 0 -> if (isMale) HairSilhouette.SHORT else HairSilhouette.LONG
    else -> if (isMale) HairSilhouette.SHORT else HairSilhouette.BOB
}

private fun resolveHatKind(hatName: String, hatId: String): HatKind {
    val lower = hatName.lowercase()
    val id = hatId.removePrefix("(H)").trim()
    if (lower.isEmpty() && id.isEmpty()) return HatKind.NONE
    return when {
        "straw" in lower || "sun" in lower || "sombrero" in lower || id == "28" -> HatKind.STRAW
        "cowboy" in lower || "sheriff" in lower || id in listOf("0", "60", "61") -> HatKind.COWBOY
        "bow" in lower ||
            "daisy" in lower ||
            "flower" in lower ||
            "hairpin" in lower ||
            id in listOf("1", "11", "12", "13", "35") -> HatKind.BOW
        "crown" in lower || "tiara" in lower || "laurel" in lower || id in listOf("27", "51", "71") -> HatKind.CROWN
        "witch" in lower ||
            "wizard" in lower ||
            "cone" in lower ||
            "party" in lower ||
            id in listOf(
                "40",
                "70"
            ) -> HatKind.WITCH
        "beanie" in lower ||
            "santa" in lower ||
            "knit" in lower ||
            "mushroom" in lower ||
            id in listOf("38", "42", "53") -> HatKind.BEANIE
        else -> HatKind.CAP
    }
}

private fun shadeColor(c: Color, factor: Float): Color = Color(
    red = (c.red * factor).coerceIn(0f, 1f),
    green = (c.green * factor).coerceIn(0f, 1f),
    blue = (c.blue * factor).coerceIn(0f, 1f),
    alpha = c.alpha
)

private fun mixColor(a: Color, b: Color, t: Float): Color = Color(
    red = a.red * (1f - t) + b.red * t,
    green = a.green * (1f - t) + b.green * t,
    blue = a.blue * (1f - t) + b.blue * t,
    alpha = 1f
)

/**
 * Authentic 16x20 Stardew Valley pixel-art bust of the player's own farmer,
 * dynamically rendered from SaveGameInfo / main save appearance fields.
 */
@Composable
fun FarmerPixelPortrait(appearance: FarmerAppearance, modifier: Modifier = Modifier) {
    val skin = remember(appearance.skin) { Color(appearance.resolvedSkinArgb()) }
    val skinS = remember(skin) { shadeColor(skin, 0.84f) }
    val skinH = remember(skin) { mixColor(skin, Color.White, 0.18f) }
    val skinO = remember(skin) { shadeColor(skin, 0.52f) }
    val blush = remember(skin) { mixColor(skin, Color(0xFFF26B7A), 0.34f) }

    val hair = remember(appearance.hairColorArgb) { Color(appearance.hairColorArgb) }
    val hairS = remember(hair) { shadeColor(hair, 0.72f) }
    val hairH = remember(hair) { mixColor(hair, Color.White, 0.24f) }
    val hairO = remember(hair) { shadeColor(hair, 0.44f) }

    val eye = remember(appearance.eyeColorArgb) { Color(appearance.eyeColorArgb) }
    val shirt = remember(appearance.shirtColorArgb, appearance.shirtId, appearance.isMale) {
        Color(appearance.resolvedShirtArgb())
    }
    val shirtS = remember(shirt) { shadeColor(shirt, 0.76f) }
    val shirtH = remember(shirt) { mixColor(shirt, Color.White, 0.20f) }
    val shirtO = remember(shirt) { shadeColor(shirt, 0.45f) }

    val pants = remember(appearance.pantsColorArgb) { Color(appearance.pantsColorArgb) }
    val hairStyle = remember(appearance.hair, appearance.isMale) {
        resolveHairSilhouette(appearance.hair, appearance.isMale)
    }
    val hatKind = remember(appearance.hatName, appearance.hatId) {
        resolveHatKind(appearance.hatName, appearance.hatId)
    }
    val hasBeard = appearance.accessory in 0..5
    val hasGlasses = appearance.accessory in 6..15
    val hasOveralls = appearance.isMale && (appearance.shirtId.isEmpty() || appearance.shirtId.hashCode() % 2 == 0)

    Canvas(modifier = modifier) {
        val cols = 16
        val rows = 20
        val cellW = size.width / cols
        val cellH = size.height / rows
        val px = minOf(cellW, cellH)
        val ox = (size.width - px * cols) / 2f
        val oy = size.height - px * rows

        fun px(x: Int, y: Int, color: Color) {
            if (x in 0 until cols && y in 0 until rows) {
                drawRect(
                    color = color,
                    topLeft = Offset(ox + x * px, oy + y * px),
                    size = Size(ceil(px) + 0.5f, ceil(px) + 0.5f)
                )
            }
        }

        // 1. Back hair layer
        when (hairStyle) {
            HairSilhouette.LONG -> {
                for (y in 6..16) {
                    px(2, y, hairO)
                    px(3, y, hairS)
                    px(4, y, hair)
                    px(11, y, hair)
                    px(12, y, hairS)
                    px(13, y, hairO)
                }
            }
            HairSilhouette.PIGTAILS -> {
                for (y in 7..14) {
                    px(1, y, hairO)
                    px(2, y, hair)
                    px(3, y, hairS)
                    px(12, y, hairS)
                    px(13, y, hair)
                    px(14, y, hairO)
                }
                px(2, 6, hairO)
                px(13, 6, hairO)
            }
            HairSilhouette.BOB, HairSilhouette.CURLY -> {
                for (y in 6..13) {
                    px(2, y, hairO)
                    px(3, y, hairS)
                    px(12, y, hairS)
                    px(13, y, hairO)
                }
            }
            else -> Unit
        }

        // 2. Torso / Shirt / Overalls / Arms (rows 14..19)
        for (y in 14..19) {
            for (x in 4..11) {
                val c = when {
                    x == 4 || x == 11 -> shirtS
                    x == 6 || x == 7 -> shirtH
                    else -> shirt
                }
                px(x, y, c)
            }
            if (y <= 16) {
                px(3, y, shirtO)
                px(4, y, shirtS)
                px(11, y, shirtS)
                px(12, y, shirtO)
            } else {
                px(3, y, skin)
                px(12, y, skin)
            }
        }
        if (hasOveralls) {
            for (y in 14..19) {
                px(5, y, pants)
                px(10, y, pants)
            }
            for (x in 5..10) {
                px(x, 18, pants)
                px(x, 19, pants)
            }
            px(5, 17, Color(0xFFF0C846))
            px(10, 17, Color(0xFFF0C846))
        } else {
            px(6, 14, skinS)
            px(7, 14, skin)
            px(8, 14, skin)
            px(9, 14, skinS)
            px(7, 15, skinS)
            px(8, 15, skinS)
            for (x in 5..10) px(x, 19, pants)
        }
        px(7, 13, skinS)
        px(8, 13, skinS)

        // 3. Head & Ears (rows 5..12)
        for (y in 5..12) {
            val xStart = if (y == 12) 5 else 4
            val xEnd = if (y == 12) 10 else 11
            for (x in xStart..xEnd) {
                val c = when {
                    y == 12 || x == 4 || x == 11 -> skinS
                    y == 6 -> skinH
                    else -> skin
                }
                px(x, y, c)
            }
        }
        px(4, 12, skinO)
        px(11, 12, skinO)
        for (x in 5..10) px(x, 13, skinO)
        px(7, 13, skinS)
        px(8, 13, skinS)
        px(3, 9, skinS)
        px(3, 10, skinO)
        px(12, 9, skinS)
        px(12, 10, skinO)

        // 4. Expressive Stardew Eyes & Blush
        px(5, 9, Color.White)
        px(6, 9, eye)
        px(5, 10, Color.White)
        px(6, 10, eye)
        px(9, 9, eye)
        px(10, 9, Color.White)
        px(9, 10, eye)
        px(10, 10, Color.White)
        px(4, 11, blush)
        px(11, 11, blush)

        // 5. Accessories (Glasses / Beard)
        if (hasGlasses) {
            val frame = Color(0xFF4A3628)
            px(4, 9, frame)
            px(7, 9, frame)
            px(8, 9, frame)
            px(11, 9, frame)
            px(5, 8, frame)
            px(6, 8, frame)
            px(9, 8, frame)
            px(10, 8, frame)
            px(5, 11, frame)
            px(6, 11, frame)
            px(9, 11, frame)
            px(10, 11, frame)
        }
        if (hasBeard) {
            for (x in 5..10) {
                px(x, 12, hairS)
                px(x, 13, hairO)
            }
            px(4, 11, hairS)
            px(11, 11, hairS)
            px(6, 11, hair)
            px(9, 11, hair)
        }

        // 6. Front Hair Layer
        if (hairStyle != HairSilhouette.BALD) {
            for (x in 4..11) px(x, 3, hairO)
            for (x in 3..12) {
                px(x, 4, if (x == 3 || x == 12) hairO else hairH)
                px(x, 5, if (x == 3 || x == 12) hairO else hair)
            }
            when (hairStyle) {
                HairSilhouette.LONG, HairSilhouette.PIGTAILS -> {
                    px(3, 6, hairO)
                    px(4, 6, hair)
                    px(5, 6, hair)
                    px(6, 6, hairH)
                    px(9, 6, hair)
                    px(10, 6, hair)
                    px(11, 6, hair)
                    px(12, 6, hairO)
                    px(3, 7, hair)
                    px(4, 7, hair)
                    px(11, 7, hair)
                    px(12, 7, hair)
                    px(3, 8, hairS)
                    px(12, 8, hairS)
                    px(4, 13, hair)
                    px(4, 14, hairS)
                    px(11, 13, hair)
                    px(11, 14, hairS)
                }
                HairSilhouette.SPIKY -> {
                    px(5, 2, hairO)
                    px(7, 2, hairO)
                    px(9, 2, hairO)
                    px(11, 2, hairO)
                    px(6, 3, hairH)
                    px(8, 3, hairH)
                    px(10, 3, hairH)
                    px(3, 6, hairS)
                    px(4, 6, hair)
                    px(6, 6, hair)
                    px(8, 6, hair)
                    px(11, 6, hair)
                    px(12, 6, hairS)
                    px(3, 7, hairS)
                    px(12, 7, hairS)
                }
                HairSilhouette.BOB -> {
                    for (x in 4..11) px(x, 6, hair)
                    px(5, 7, hair)
                    px(7, 7, hair)
                    px(10, 7, hair)
                    px(3, 6, hairO)
                    px(12, 6, hairO)
                    px(3, 7, hair)
                    px(12, 7, hair)
                    px(3, 8, hair)
                    px(12, 8, hair)
                }
                HairSilhouette.CURLY -> {
                    for (x in 4..11) px(x, 2, if (x % 2 == 0) hairO else hairH)
                    for (x in 3..12) px(x, 6, if (x % 2 == 0) hair else hairS)
                    px(3, 7, hair)
                    px(12, 7, hair)
                }
                else -> {
                    for (x in 4..11) px(x, 6, if (x % 2 == 0) hair else hairS)
                    px(3, 6, hairO)
                    px(12, 6, hairO)
                    px(3, 7, hairS)
                    px(12, 7, hairS)
                }
            }
        } else {
            for (x in 5..10) px(x, 4, skinH)
            for (x in 4..11) px(x, 5, skin)
            px(4, 4, skinO)
            px(11, 4, skinO)
        }

        // 7. Hat Layer
        when (hatKind) {
            HatKind.NONE -> Unit
            HatKind.STRAW -> {
                val h = Color(0xFFFCE28B)
                val m = Color(0xFFE6BA4E)
                val s = Color(0xFFB58328)
                val o = Color(0xFF6E4812)
                val rib = Color(0xFFC93B3B)
                for (x in 4..11) {
                    px(x, 1, o)
                    px(x, 2, h)
                    px(x, 3, m)
                    px(x, 4, rib)
                }
                for (x in 1..14) {
                    px(x, 5, m)
                    px(x, 6, s)
                }
                px(1, 5, o)
                px(14, 5, o)
                px(2, 6, o)
                px(13, 6, o)
            }
            HatKind.COWBOY -> {
                val h = Color(0xFFB86E3B)
                val m = Color(0xFF8C4A20)
                val s = Color(0xFF5E2E11)
                val b = Color(0xFFE8B93C)
                for (x in 4..11) {
                    px(x, 1, s)
                    px(x, 2, h)
                    px(x, 3, m)
                    px(x, 4, b)
                }
                px(7, 1, m)
                px(8, 1, m)
                for (x in 1..14) {
                    px(x, 5, m)
                    px(x, 6, s)
                }
                px(0, 4, s)
                px(1, 4, h)
                px(14, 4, h)
                px(15, 4, s)
            }
            HatKind.BOW -> {
                val h = Color(0xFFFF85A8)
                val m = Color(0xFFE0416E)
                val o = Color(0xFF8A1B3D)
                px(9, 2, o)
                px(10, 2, h)
                px(11, 2, m)
                px(12, 2, o)
                px(9, 3, m)
                px(10, 3, o)
                px(11, 3, h)
                px(12, 3, m)
                px(10, 4, o)
                px(11, 4, o)
            }
            HatKind.CROWN -> {
                val h = Color(0xFFFFF08A)
                val m = Color(0xFFF2C12E)
                val o = Color(0xFF8C5B0B)
                val gem = Color(0xFFE03C5A)
                px(4, 1, o)
                px(7, 1, o)
                px(8, 1, o)
                px(11, 1, o)
                px(4, 2, m)
                px(5, 2, o)
                px(7, 2, h)
                px(8, 2, m)
                px(10, 2, o)
                px(11, 2, m)
                for (x in 4..11) {
                    px(x, 3, m)
                    px(x, 4, o)
                }
                px(7, 3, gem)
                px(8, 3, gem)
            }
            HatKind.WITCH -> {
                val h = Color(0xFF6B429E)
                val m = Color(0xFF4A2A75)
                val o = Color(0xFF281542)
                val band = Color(0xFFE8B93C)
                px(7, 0, o)
                px(8, 0, o)
                px(6, 1, o)
                px(7, 1, h)
                px(8, 1, m)
                px(9, 1, o)
                for (x in 5..10) px(x, 2, if (x == 5 || x == 10) o else m)
                for (x in 4..11) {
                    px(x, 3, if (x == 4 || x == 11) o else m)
                    px(x, 4, band)
                }
                for (x in 1..14) px(x, 5, o)
            }
            HatKind.BEANIE -> {
                val h = Color(0xFFE65A5A)
                val m = Color(0xFFC23636)
                val o = Color(0xFF7A1C1C)
                val cuff = Color(0xFFF5EFE0)
                px(7, 1, cuff)
                px(8, 1, cuff)
                for (x in 4..11) {
                    px(x, 2, o)
                    px(x, 3, h)
                    px(x, 4, m)
                }
                for (x in 3..12) px(x, 5, cuff)
            }
            HatKind.CAP -> {
                val h = Color(0xFF5D9CE6)
                val m = Color(0xFF3A72B8)
                val o = Color(0xFF1F4270)
                for (x in 4..11) {
                    px(x, 2, o)
                    px(x, 3, h)
                    px(x, 4, m)
                }
                for (x in 3..13) px(x, 5, o)
            }
        }
    }
}

/**
 * Wooden Stardew portrait frame displaying the player's own pixel farmer
 * over the current season's 16-bit landscape art.
 */
@Composable
fun FarmerAvatarFrame(appearance: FarmerAppearance, season: Int, size: Dp = 58.dp, modifier: Modifier = Modifier) {
    val parsed = StardewSeason.fromSaveSeason(season.toString())
    val resId = when (parsed) {
        StardewSeason.SPRING -> R.drawable.season_spring
        StardewSeason.SUMMER -> R.drawable.season_summer
        StardewSeason.FALL -> R.drawable.season_fall
        StardewSeason.WINTER -> R.drawable.season_winter
    }
    val res = LocalContext.current.resources
    val bitmap = remember(resId) {
        BitmapFactory.decodeResource(res, resId)?.asImageBitmap()
    }

    Box(
        modifier = modifier
            .size(size)
            .pixelBorderThin()
            .padding(4.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.None,
                modifier = Modifier.fillMaxSize()
            )
        }
        FarmerPixelPortrait(
            appearance = appearance,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 3.dp, start = 2.dp, end = 2.dp)
        )
    }
}
