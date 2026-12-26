package com.sdvsync.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sdvsync.ui.theme.SdvSyncThemeExtras

/**
 * Draws Stardew Valley's iconic Cursors.xnb carved wooden menu box border:
 * - Outer deep reddish-brown outline (#5B2B29) with rounded pixel corner notches
 * - Sculpted mahogany/orange-chestnut wood bevel (#DC7B05 / #F7BA70 / #B14E05 / #853605)
 * - Carved wooden corner scroll curls at all 4 corners
 * - Classic Stardew inner parchment shadow (#E5A95E) along top & left edges
 * - Crisp pixel drop shadow so floating menu cards pop over the scenic valley backdrop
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

    return this.drawBehind {
        val w = size.width
        val h = size.height

        fun pixel(x: Float, y: Float, color: Color) {
            drawRect(color, Offset(x, y), Size(px, px))
        }

        fun hLine(x1: Float, x2: Float, y: Float, color: Color) {
            if (x2 > x1) drawRect(color, Offset(x1, y), Size(x2 - x1, px))
        }

        fun vLine(x: Float, y1: Float, y2: Float, color: Color) {
            if (y2 > y1) drawRect(color, Offset(x, y1), Size(px, y2 - y1))
        }

        // Outer pixel drop shadow (gives authentic floating dialogue-box depth over scenery)
        hLine(2 * px, w, h, dropShadow)
        hLine(3 * px, w + px, h + px, dropShadow)
        vLine(w, 2 * px, h + px, dropShadow)
        vLine(w + px, 3 * px, h + 2 * px, dropShadow)

        // Layer 1: Outer #5B2B29 dark outline (double-notched pixel corners)
        hLine(2 * px, w - 2 * px, 0f, dark)
        hLine(2 * px, w - 2 * px, h - px, dark)
        vLine(0f, 2 * px, h - 2 * px, dark)
        vLine(w - px, 2 * px, h - 2 * px, dark)
        // Corner bevel bridge pixels
        pixel(px, px, dark)
        pixel(w - 2 * px, px, dark)
        pixel(px, h - 2 * px, dark)
        pixel(w - 2 * px, h - 2 * px, dark)

        // Layer 2: Warm chestnut-orange outer wood band
        hLine(2 * px, w - 2 * px, px, mid)
        vLine(px, 2 * px, h - 2 * px, mid)
        hLine(2 * px, w - 2 * px, h - 2 * px, shadow)
        vLine(w - 2 * px, 2 * px, h - 2 * px, shadow)

        // Layer 3: Bright top/left wooden highlight & rich bottom/right plank bevel
        hLine(2 * px, w - 2 * px, 2 * px, highlight)
        vLine(2 * px, 2 * px, h - 2 * px, highlight)
        hLine(2 * px, w - 2 * px, h - 3 * px, plank)
        vLine(w - 3 * px, 2 * px, h - 2 * px, plank)

        // Layer 4: Inner dark wood rim separating frame from parchment
        hLine(3 * px, w - 3 * px, 3 * px, dark)
        hLine(3 * px, w - 3 * px, h - 4 * px, dark)
        vLine(3 * px, 3 * px, h - 3 * px, dark)
        vLine(w - 4 * px, 3 * px, h - 3 * px, dark)

        // Inner parchment recessed shadow along top & left (signature Stardew dialogue box depth!)
        hLine(4 * px, w - 4 * px, 4 * px, innerShadow)
        vLine(4 * px, 4 * px, h - 4 * px, innerShadow)

        // Carved wooden corner scroll ornaments (4 corners)
        // Top-left scroll
        pixel(2 * px, 2 * px, highlight)
        pixel(4 * px, 4 * px, dark)
        pixel(3 * px, 2 * px, mid)
        pixel(2 * px, 3 * px, mid)
        // Top-right scroll
        pixel(w - 3 * px, 2 * px, mid)
        pixel(w - 5 * px, 4 * px, dark)
        // Bottom-left scroll
        pixel(2 * px, h - 3 * px, mid)
        pixel(4 * px, h - 5 * px, dark)
        // Bottom-right scroll
        pixel(w - 3 * px, h - 3 * px, shadow)
        pixel(w - 5 * px, h - 5 * px, dark)
    }
}

/**
 * Draws a subtle parchment fiber texture inside cards.
 */
@Composable
fun Modifier.parchmentGrain(): Modifier {
    val colors = SdvSyncThemeExtras.colors
    val darkDot = if (colors.isDark) Color(0x16000000) else Color(0x14853605)
    val lightDot = if (colors.isDark) Color(0x0DFFE8B8) else Color(0x26FFF9E6)

    return this.drawBehind {
        val step = 16.dp.toPx()
        val px = 2.dp.toPx()
        var row = 0
        var y = step * 0.5f
        while (y < size.height - px) {
            var col = 0
            var x = if (row % 2 == 0) step * 0.35f else step * 0.85f
            while (x < size.width - px) {
                val hash = (row * 31 + col * 17) and 7
                if (hash == 0 || hash == 3) {
                    drawRect(darkDot, Offset(x, y), Size(px, px))
                } else if (hash == 5) {
                    drawRect(lightDot, Offset(x, y), Size(px, px))
                }
                x += step
                col++
            }
            y += step
            row++
        }
    }
}

/**
 * Thinner 2-layer pixel border for compact Stardew slots, chips, and inputs.
 */
@Composable
fun Modifier.pixelBorderThin(pixelSize: Dp = 2.dp): Modifier {
    val colors = SdvSyncThemeExtras.colors
    val dark = colors.pixelBorderDark
    val plank = colors.pixelBorderPlank
    val highlight = colors.pixelBorderHighlight
    val px = with(LocalDensity.current) { pixelSize.toPx() }

    return this.drawBehind {
        val w = size.width
        val h = size.height

        fun hLine(x1: Float, x2: Float, y: Float, color: Color) {
            if (x2 > x1) drawRect(color, Offset(x1, y), Size(x2 - x1, px))
        }

        fun vLine(x: Float, y1: Float, y2: Float, color: Color) {
            if (y2 > y1) drawRect(color, Offset(x, y1), Size(px, y2 - y1))
        }

        // Outer dark edge
        hLine(px, w - px, 0f, dark)
        hLine(px, w - px, h - px, dark)
        vLine(0f, px, h - px, dark)
        vLine(w - px, px, h - px, dark)

        // Inner wooden bevel
        hLine(px, w - px, px, highlight)
        hLine(px, w - px, h - 2 * px, plank)
        vLine(px, 2 * px, h - 2 * px, highlight)
        vLine(w - 2 * px, 2 * px, h - 2 * px, plank)
    }
}
