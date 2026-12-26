package com.sdvsync.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sdvsync.ui.theme.ForestGreen
import com.sdvsync.ui.theme.GoldAmber
import com.sdvsync.ui.theme.GoldBright
import com.sdvsync.ui.theme.SdvSyncThemeExtras

/**
 * Stardew Energy / XP bar styled progress bar with wooden trough,
 * emerald-to-gold gradient fill, top glossy pixel highlight, and bright tip glint.
 */
@Composable
fun PixelProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val borderColors = SdvSyncThemeExtras.colors
    val plank = borderColors.pixelBorderPlank
    val dark = borderColors.pixelBorderDark

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .pixelBorderThin()
            .padding(4.dp)
            .height(14.dp)
    ) {
        val px = 2.dp.toPx()
        val clamped = progress.coerceIn(0f, 1f)
        val fillWidth = size.width * clamped

        // Trough background
        drawRect(
            color = dark.copy(alpha = 0.25f),
            topLeft = Offset.Zero,
            size = size
        )

        if (fillWidth > 0f) {
            val steps = (fillWidth / px).toInt().coerceAtLeast(1)
            for (i in 0 until steps) {
                val x = i * px
                val blockW = minOf(px, fillWidth - x)
                val t = if (size.width > 0f) (x / size.width).coerceIn(0f, 1f) else 0f
                val baseColor = when {
                    t < 0.55f -> ForestGreen
                    t < 0.85f -> GoldAmber
                    else -> GoldBright
                }
                drawRect(baseColor, Offset(x, 0f), Size(blockW, size.height))
                // Top glossy pixel strip
                drawRect(Color.White.copy(alpha = 0.35f), Offset(x, 0f), Size(blockW, px))
                // Bottom inner shadow strip
                drawRect(Color.Black.copy(alpha = 0.20f), Offset(x, size.height - px), Size(blockW, px))
            }
            // Bright leading-edge sparkle pixel
            if (fillWidth > px * 2) {
                drawRect(
                    color = Color(0xFFFFFCE0),
                    topLeft = Offset((fillWidth - px).coerceAtLeast(0f), px),
                    size = Size(px, size.height - 2 * px)
                )
            }
        }

        // Subtle pixel notch dividers every 25%
        for (q in 1..3) {
            val nx = size.width * (q * 0.25f)
            drawRect(plank.copy(alpha = 0.35f), Offset(nx, 0f), Size(px * 0.5f, size.height))
        }
    }
}
