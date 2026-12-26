package com.sdvsync.ui.components

import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sdvsync.R
import com.sdvsync.ui.theme.SdvSyncThemeExtras
import com.sdvsync.ui.theme.StardewSeason
import kotlin.math.sin
import kotlinx.coroutines.delay

@Composable
private fun rememberPixelBitmap(@DrawableRes resId: Int): androidx.compose.ui.graphics.ImageBitmap? {
    val res = LocalContext.current.resources
    return remember(resId) {
        BitmapFactory.decodeResource(res, resId)?.asImageBitmap()
    }
}

/**
 * Full-screen authentic 16-bit Stardew Valley landscape backdrop (Load Game / Title Screen feel).
 * Automatically switches between Daytime sunlit valley and Nighttime starry valley.
 */
@Composable
fun StardewValleyBackdrop(modifier: Modifier = Modifier, scrimAlpha: Float = 0.14f) {
    val isDark = SdvSyncThemeExtras.colors.isDark
    val resId = if (isDark) R.drawable.bg_stardew_night else R.drawable.bg_stardew_day
    val bitmap = rememberPixelBitmap(resId)

    Box(modifier = modifier.fillMaxSize()) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.None,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (scrimAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (isDark) {
                            Color(0xFF0A0D18).copy(alpha = scrimAlpha + 0.12f)
                        } else {
                            Color(0xFF1A3A5C).copy(alpha = scrimAlpha)
                        }
                    )
            )
        }
    }
}

/**
 * Alias for LoginScreen — uses the crisp full-bleed 16-bit Stardew Valley landscape with zero haze.
 */
@Composable
fun StardewTitleParallaxBackdrop(modifier: Modifier = Modifier) {
    StardewValleyBackdrop(modifier = modifier, scrimAlpha = 0.04f)
}

/**
 * Authentic 16-bit Seasonal Farm Banner shown at the top of the Dashboard.
 * Displays the bespoke pixel-art artwork for Spring/Summer/Fall/Winter inside a carved wooden frame.
 */
@Composable
fun SeasonalFarmBanner(
    season: StardewSeason,
    farmerName: String?,
    showLaunchCinderbox: Boolean,
    onLaunchCinderbox: () -> Unit,
    modifier: Modifier = Modifier
) {
    val seasonRes = when (season) {
        StardewSeason.SPRING -> R.drawable.season_spring
        StardewSeason.SUMMER -> R.drawable.season_summer
        StardewSeason.FALL -> R.drawable.season_fall
        StardewSeason.WINTER -> R.drawable.season_winter
    }
    val seasonLabel = when (season) {
        StardewSeason.SPRING -> stringResource(R.string.season_banner_subtitle_spring)
        StardewSeason.SUMMER -> stringResource(R.string.season_banner_subtitle_summer)
        StardewSeason.FALL -> stringResource(R.string.season_banner_subtitle_fall)
        StardewSeason.WINTER -> stringResource(R.string.season_banner_subtitle_winter)
    }
    val bitmap = rememberPixelBitmap(seasonRes)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .pixelBorder()
            .padding(8.dp)
            .height(94.dp)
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0x882B1408), Color(0x282B1408), Color.Transparent)
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OfficialJunimoSprite(
                season = season,
                size = 38.dp
            )
            Spacer(Modifier.width(10.dp))
            Column {
                val bannerShadow = Shadow(Color(0xEE2A1006), Offset(2f, 2f), 0f)
                Text(
                    text = farmerName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        shadow = bannerShadow
                    ),
                    color = Color(0xFFFFF7E0)
                )
                Text(
                    text = seasonLabel,
                    style = MaterialTheme.typography.labelMedium.copy(shadow = bannerShadow),
                    color = Color(0xFFFFE4A0)
                )
            }
        }
    }
}

/**
 * Compact 48x48dp Stardew wooden-framed 16-bit seasonal pixel-art diorama for SaveCard.
 */
@Composable
fun SeasonMiniFrame(season: Int, modifier: Modifier = Modifier) {
    val parsed = StardewSeason.fromSaveSeason(season.toString())
    val resId = when (parsed) {
        StardewSeason.SPRING -> R.drawable.season_spring
        StardewSeason.SUMMER -> R.drawable.season_summer
        StardewSeason.FALL -> R.drawable.season_fall
        StardewSeason.WINTER -> R.drawable.season_winter
    }
    val bitmap = rememberPixelBitmap(resId)

    Box(
        modifier = modifier
            .size(50.dp)
            .pixelBorderThin()
            .padding(4.dp)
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
    }
}

/**
 * Brief celebratory pixel star & coin burst overlay triggered on successful save sync.
 */
@Composable
fun SyncCelebrationOverlay(triggerKey: Any?, modifier: Modifier = Modifier) {
    var active by remember { mutableStateOf(false) }
    LaunchedEffect(triggerKey) {
        if (triggerKey != null) {
            active = true
            delay(1800)
            active = false
        }
    }
    if (!active) return

    val transition = rememberInfiniteTransition(label = "syncCelebrate")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "syncCelebrateProgress"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val px = 4.dp.toPx()
        val palette = listOf(Color(0xFFFFE042), Color(0xFFFFA838), Color(0xFF78D858), Color(0xFFFFA8CC))
        for (i in 0 until 18) {
            val xFrac = ((i * 0.061f + 0.04f) % 0.92f) + 0.04f
            val delayOffset = (i % 5) * 0.08f
            val t = ((progress - delayOffset).coerceAtLeast(0f) * 1.25f).coerceIn(0f, 1f)
            val x = size.width * xFrac + sin((t * 8f + i).toDouble()).toFloat() * 10.dp.toPx()
            val y = size.height * (0.12f + t * 0.65f)
            val alpha = (1f - t).coerceIn(0f, 1f)
            drawRect(palette[i % palette.size].copy(alpha = alpha), Offset(x, y), Size(px, px))
            drawRect(
                Color.White.copy(alpha = alpha * 0.8f),
                Offset(x + px * 0.3f, y - px * 0.5f),
                Size(px * 0.5f, px * 0.5f)
            )
        }
    }
}
