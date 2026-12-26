package com.sdvsync.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sdvsync.ui.theme.SdvSyncThemeExtras
import com.sdvsync.ui.theme.StardewSeason
import kotlin.math.sin

/**
 * Stardew wooden plank TopAppBar with subtle seasonal drifting pixel particles
 * (Spring cherry petals, Summer fireflies, Fall maple leaves, Winter snowflakes).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StardewTopAppBar(title: String, navigationIcon: @Composable () -> Unit = {}, actions: @Composable () -> Unit = {}) {
    val borderColors = SdvSyncThemeExtras.colors
    val season = SdvSyncThemeExtras.season
    val infiniteTransition = rememberInfiniteTransition(label = "topBarSeasonParticles")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "seasonParticlePhase"
    )

    val particleColor = when (season) {
        StardewSeason.SPRING -> Color(0xFFFFB7D5)
        StardewSeason.SUMMER -> Color(0xFFFFF275)
        StardewSeason.FALL -> Color(0xFFE86A24)
        StardewSeason.WINTER -> Color(0xFFEAF7FF)
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        TopAppBar(
            title = {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            },
            navigationIcon = navigationIcon,
            actions = { actions() },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                navigationIconContentColor = MaterialTheme.colorScheme.primary,
                actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = Modifier.drawBehind {
                val px = 2.dp.toPx()
                // Subtle horizontal wood-plank grain lines
                val grainColor = borderColors.pixelBorderPlank.copy(alpha = 0.08f)
                drawRect(grainColor, Offset(0f, size.height * 0.35f), Size(size.width, px))
                drawRect(grainColor, Offset(0f, size.height * 0.68f), Size(size.width, px))

                // Bottom 3-layer wooden beam
                drawRect(borderColors.pixelBorderHighlight, Offset(0f, size.height - 3 * px), Size(size.width, px))
                drawRect(borderColors.pixelBorderPlank, Offset(0f, size.height - 2 * px), Size(size.width, px))
                drawRect(borderColors.pixelBorderDark, Offset(0f, size.height - px), Size(size.width, px))
            }
        )

        // Subtle drifting seasonal pixel particles across the header
        Canvas(modifier = Modifier.matchParentSize()) {
            val px = 2.5.dp.toPx()
            val count = 10
            for (i in 0 until count) {
                val seed = (i * 0.137f + 0.05f) % 1f
                val progress = (phase + seed) % 1f
                val baseX = ((i * 0.11f + progress * 0.18f) % 1f) * size.width
                val sway = sin((progress * 6.283f + i).toDouble()).toFloat() * 6.dp.toPx()
                val x = baseX + sway
                val y = if (season == StardewSeason.SUMMER) {
                    // Fireflies float gently mid-band
                    size.height * (0.28f + 0.45f * ((sin((progress * 6.283f + i * 2).toDouble()).toFloat() + 1f) / 2f))
                } else {
                    progress * (size.height - 6.dp.toPx())
                }
                val alpha = if (season == StardewSeason.SUMMER) {
                    0.25f + 0.45f * ((sin((progress * 12.566f + i).toDouble()).toFloat() + 1f) / 2f)
                } else {
                    0.48f
                }
                drawRect(
                    color = particleColor.copy(alpha = alpha),
                    topLeft = Offset(x, y),
                    size = Size(px, px)
                )
                if (season == StardewSeason.FALL || season == StardewSeason.SPRING) {
                    drawRect(
                        color = particleColor.copy(alpha = alpha * 0.7f),
                        topLeft = Offset(x + px, y + px),
                        size = Size(px * 0.8f, px * 0.8f)
                    )
                }
            }
        }
    }
}
