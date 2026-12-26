package com.sdvsync.ui.components

import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sdvsync.ui.theme.SdvSyncThemeExtras

/**
 * Animated Stardew pixel Junimo loading spinner — smooth springy hop with
 * subtle squash-and-stretch and a dynamic pixel ground shadow underneath.
 */
@Composable
fun PixelLoadingSpinner(modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val season = SdvSyncThemeExtras.season
    val infiniteTransition = rememberInfiniteTransition(label = "junimoSpinner")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 460, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "junimoHop"
    )
    val hopPx = with(LocalDensity.current) { (-7.dp * phase).toPx() }
    val scaleX = 1.06f - 0.10f * phase
    val scaleY = 0.94f + 0.10f * phase
    val frameIdx = if (phase > 0.52f) 1 else 0

    Box(
        modifier = modifier.size(width = size + 8.dp, height = size + 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Dynamic pixel shadow that shrinks as the Junimo hops upward
        Canvas(
            modifier = Modifier
                .size(width = size * 0.72f, height = 6.dp)
                .align(Alignment.BottomCenter)
        ) {
            val factor = 1f - 0.30f * phase
            val w = this.size.width * factor
            val h = this.size.height * factor
            drawRect(
                color = Color(0x4A2B1408),
                topLeft = Offset((this.size.width - w) / 2f, (this.size.height - h) / 2f),
                size = Size(w, h)
            )
        }

        OfficialJunimoSprite(
            season = season,
            size = size,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer {
                    translationY = hopPx - 3f
                    this.scaleX = scaleX
                    this.scaleY = scaleY
                },
            frameIndex = frameIdx
        )
    }
}

/**
 * Frameless, lightweight Stardew loading indicator featuring the hopping official Junimo
 * and a softly pulsing label with readable pixel drop-shadow over the scenic backdrop.
 */
@Composable
fun StardewLoadingPlaque(modifier: Modifier = Modifier, label: String? = null) {
    val infiniteTransition = rememberInfiniteTransition(label = "loadingTextPulse")
    val textAlpha by infiniteTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "loadingTextAlpha"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PixelLoadingSpinner(size = 44.dp)
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Bold,
                    shadow = Shadow(Color(0xDD2A1006), Offset(2f, 2f), 0f)
                ),
                color = Color(0xFFFFF7E0).copy(alpha = textAlpha)
            )
        }
    }
}
