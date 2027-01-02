package com.sdvsync.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sdvsync.ui.theme.SdvSyncThemeExtras

/**
 * Draws Stardew Valley's iconic Cursors.xnb carved wooden menu box border using drawWithCache
 * so geometry stays cached across scroll frames.
 */
@Composable
fun Modifier.pixelBorder(pixelSize: Dp = 2.dp): Modifier {
    val colors = SdvSyncThemeExtras.colors
    val dark = colors.pixelBorderDark
    val plank = colors.pixelBorderPlank
    val mid = colors.pixelBorderMidPlank
    val highlight = colors.pixelBorderHighlight
    val shadow = colors.pixelBorderShadow
    val innerShadow = colors.parchmentInnerShadow
    val dropShadow = Color.Black.copy(alpha = if (colors.isDark) 0.50f else 0.28f)
    val px = with(LocalDensity.current) { pixelSize.toPx() }

    return this.drawWithCache {
        val w = size.width
        val h = size.height
        val px2 = 2 * px
        val px3 = 3 * px
        val px4 = 4 * px
        val px5 = 5 * px
        val pxSize = Size(px, px)

        onDrawBehind {
            fun pixel(x: Float, y: Float, color: Color) {
                drawRect(color, Offset(x, y), pxSize)
            }

            fun hLine(x1: Float, x2: Float, y: Float, color: Color) {
                if (x2 > x1) drawRect(color, Offset(x1, y), Size(x2 - x1, px))
            }

            fun vLine(x: Float, y1: Float, y2: Float, color: Color) {
                if (y2 > y1) drawRect(color, Offset(x, y1), Size(px, y2 - y1))
            }

            // Outer pixel drop shadow
            hLine(px2, w, h, dropShadow)
            hLine(px3, w + px, h + px, dropShadow)
            vLine(w, px2, h + px, dropShadow)
            vLine(w + px, px3, h + px2, dropShadow)

            // Layer 1: Outer dark outline (notched pixel corners)
            hLine(px2, w - px2, 0f, dark)
            hLine(px2, w - px2, h - px, dark)
            vLine(0f, px2, h - px2, dark)
            vLine(w - px, px2, h - px2, dark)
            pixel(px, px, dark)
            pixel(w - px2, px, dark)
            pixel(px, h - px2, dark)
            pixel(w - px2, h - px2, dark)

            // Layer 2: Warm chestnut-orange outer wood band
            hLine(px2, w - px2, px, mid)
            vLine(px, px2, h - px2, mid)
            hLine(px2, w - px2, h - px2, shadow)
            vLine(w - px2, px2, h - px2, shadow)

            // Layer 3: Bright top/left wooden highlight & rich bottom/right plank bevel
            hLine(px2, w - px2, px2, highlight)
            vLine(px2, px2, h - px2, highlight)
            hLine(px2, w - px2, h - px3, plank)
            vLine(w - px3, px2, h - px2, plank)

            // Layer 4: Inner dark wood rim separating frame from parchment
            hLine(px3, w - px3, px3, dark)
            hLine(px3, w - px3, h - px4, dark)
            vLine(px3, px3, h - px3, dark)
            vLine(w - px4, px3, h - px3, dark)

            // Inner parchment recessed shadow along top & left
            hLine(px4, w - px4, px4, innerShadow)
            vLine(px4, px4, h - px4, innerShadow)

            // Carved wooden corner scroll ornaments
            pixel(px2, px2, highlight)
            pixel(px4, px4, dark)
            pixel(px3, px2, mid)
            pixel(px2, px3, mid)
            pixel(w - px3, px2, mid)
            pixel(w - px5, px4, dark)
            pixel(px2, h - px3, mid)
            pixel(px4, h - px5, dark)
            pixel(w - px3, h - px3, shadow)
            pixel(w - px5, h - px5, dark)
        }
    }
}

/**
 * Draws a subtle parchment fiber texture inside cards using drawWithCache and a capped,
 * precomputed dot array so LazyColumn scrolling incurs minimal GPU draw overhead.
 */
@Composable
fun Modifier.parchmentGrain(): Modifier {
    val colors = SdvSyncThemeExtras.colors
    val darkDot = if (colors.isDark) Color(0x14000000) else Color(0x13853605)
    val lightDot = if (colors.isDark) Color(0x0CFFE8B8) else Color(0x22FFF9E6)

    return this.drawWithCache {
        val px = 2.dp.toPx()
        val dotSize = Size(px, px)
        val step = 36.dp.toPx()
        val darkOffsets = mutableListOf<Offset>()
        val lightOffsets = mutableListOf<Offset>()

        var row = 0
        var y = step * 0.45f
        while (y < size.height - px && darkOffsets.size + lightOffsets.size < 36) {
            var col = 0
            var x = if (row % 2 == 0) step * 0.35f else step * 0.80f
            while (x < size.width - px && darkOffsets.size + lightOffsets.size < 36) {
                val hash = (row * 31 + col * 17) and 7
                if (hash == 0 || hash == 3) {
                    darkOffsets.add(Offset(x, y))
                } else if (hash == 5) {
                    lightOffsets.add(Offset(x, y))
                }
                x += step
                col++
            }
            y += step
            row++
        }

        val darkArray = darkOffsets.toTypedArray()
        val lightArray = lightOffsets.toTypedArray()

        onDrawBehind {
            for (i in darkArray.indices) {
                drawRect(darkDot, darkArray[i], dotSize)
            }
            for (i in lightArray.indices) {
                drawRect(lightDot, lightArray[i], dotSize)
            }
        }
    }
}

/**
 * Thinner 2-layer pixel border for compact Stardew slots, chips, and inputs (cached via drawWithCache).
 */
@Composable
fun Modifier.pixelBorderThin(pixelSize: Dp = 2.dp): Modifier {
    val colors = SdvSyncThemeExtras.colors
    val dark = colors.pixelBorderDark
    val plank = colors.pixelBorderPlank
    val highlight = colors.pixelBorderHighlight
    val px = with(LocalDensity.current) { pixelSize.toPx() }

    return this.drawWithCache {
        val w = size.width
        val h = size.height
        val px2 = 2 * px

        onDrawBehind {
            fun hLine(x1: Float, x2: Float, y: Float, color: Color) {
                if (x2 > x1) drawRect(color, Offset(x1, y), Size(x2 - x1, px))
            }

            fun vLine(x: Float, y1: Float, y2: Float, color: Color) {
                if (y2 > y1) drawRect(color, Offset(x, y1), Size(px, y2 - y1))
            }

            hLine(px, w - px, 0f, dark)
            hLine(px, w - px, h - px, dark)
            vLine(0f, px, h - px, dark)
            vLine(w - px, px, h - px, dark)

            hLine(px, w - px, px, highlight)
            hLine(px, w - px, h - px2, plank)
            vLine(px, px2, h - px2, highlight)
            vLine(w - px2, px2, h - px2, plank)
        }
    }
}
