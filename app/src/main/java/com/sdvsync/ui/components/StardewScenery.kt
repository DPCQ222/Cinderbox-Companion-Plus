package com.sdvsync.ui.components

import android.app.ActivityManager
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sdvsync.R
import com.sdvsync.ui.theme.SdvSyncThemeExtras
import com.sdvsync.ui.theme.SeasonThemeHolder
import com.sdvsync.ui.theme.StardewSeason
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object SeasonalParticlesManager {
    private const val PREF_NAME = "stardew_visual_prefs"
    private const val KEY_PARTICLES_ENABLED = "seasonal_particles_enabled"

    private var appContext: Context? = null
    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        val prefs = app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        _enabled.value = prefs.getBoolean(KEY_PARTICLES_ENABLED, true)
    }

    fun setEnabled(enabled: Boolean) {
        _enabled.value = enabled
        appContext?.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putBoolean(KEY_PARTICLES_ENABLED, enabled)
            ?.apply()
    }
}

private data class ParticleSeed(
    val xFrac: Float,
    val yPhase: Float,
    val speed: Float,
    val driftAmp: Float,
    val sizeDp: Float,
    val variant: Int
)

@Composable
private fun rememberPixelBitmap(@DrawableRes resId: Int): androidx.compose.ui.graphics.ImageBitmap? =
    rememberCachedDrawableBitmap(resId, useRgb565 = true)

/**
 * Tracks the currently visible bottom tab so [StardewValleyBackdrop] can smoothly
 * crossfade between authentic Stardew Valley scenes per tab without duplicating layers.
 */
object ActiveTabBackdropHolder {
    private val _activeTab = MutableStateFlow(BottomTab.SAVES)
    val activeTab: StateFlow<BottomTab> = _activeTab.asStateFlow()

    fun setTab(tab: BottomTab) {
        if (_activeTab.value != tab) {
            _activeTab.value = tab
        }
    }
}

/**
 * Full-screen authentic 16-bit Stardew Valley backdrop with per-tab scenery
 * (Farm Valley / Library Handbook / Robin's Workshop / Pelican Town Menu)
 * and automatic Day/Night switching. All bitmaps are pre-warmed asynchronously
 * into [DrawableBitmapCache] as RGB_565 to guarantee zero tab-switch jank.
 */
@Composable
fun StardewValleyBackdrop(modifier: Modifier = Modifier, scrimAlpha: Float = 0.14f) {
    val isDark = SdvSyncThemeExtras.colors.isDark
    val activeTab by ActiveTabBackdropHolder.activeTab.collectAsState()
    val context = LocalContext.current

    // Pre-warm all 4 tab scenes for the current Day/Night mode off the main thread
    LaunchedEffect(isDark) {
        val toWarm = if (isDark) {
            listOf(
                R.drawable.bg_stardew_night,
                R.drawable.bg_handbook_night,
                R.drawable.bg_toolbox_night,
                R.drawable.bg_menu_night
            )
        } else {
            listOf(
                R.drawable.bg_stardew_day,
                R.drawable.bg_handbook_day,
                R.drawable.bg_toolbox_day,
                R.drawable.bg_menu_day
            )
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            toWarm.forEach { resId ->
                DrawableBitmapCache.decodeBlocking(context.resources, resId, useRgb565 = true)
            }
        }
    }

    val targetResId = when (activeTab) {
        BottomTab.SAVES -> if (isDark) R.drawable.bg_stardew_night else R.drawable.bg_stardew_day
        BottomTab.HANDBOOK -> if (isDark) R.drawable.bg_handbook_night else R.drawable.bg_handbook_day
        BottomTab.MODS -> if (isDark) R.drawable.bg_toolbox_night else R.drawable.bg_toolbox_day
        BottomTab.SETTINGS -> if (isDark) R.drawable.bg_menu_night else R.drawable.bg_menu_day
    }

    Box(modifier = modifier.fillMaxSize()) {
        Crossfade(
            targetState = targetResId,
            animationSpec = tween(durationMillis = 220),
            label = "tabBackdropCrossfade"
        ) { resId ->
            val bitmap = rememberPixelBitmap(resId)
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
        if (scrimAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (isDark) {
                            Color(0xFF0A0D18).copy(alpha = scrimAlpha + 0.14f)
                        } else {
                            Color(0xFF1A3A5C).copy(alpha = scrimAlpha)
                        }
                    )
            )
        }
        SeasonalPixelParticlesOverlay()
    }
}

/**
 * 100% opaque full-screen Stardew Valley pixel launch splash overlay.
 * Covers the entire viewport from frame 0 (zero bleed-through of loading dashboards underneath),
 * displays the authentic day/night valley vista with floating golden pixel fireflies,
 * a dead-centered carved wooden plaque with subtle pop-in spring scale, and a bouncing Junimo
 * with a synced ground shadow. Dissolves smoothly after ~850ms (or instantly on tap).
 */
@Composable
fun JunimoPixelSplashOverlay(visible: Boolean, onFinished: () -> Unit) {
    val plaqueScale = remember { Animatable(0.92f) }
    LaunchedEffect(visible) {
        if (visible) {
            plaqueScale.snapTo(0.92f)
            plaqueScale.animateTo(1f, animationSpec = tween(260, easing = FastOutSlowInEasing))
            kotlinx.coroutines.delay(590L)
            onFinished()
        }
    }

    val isDark = SdvSyncThemeExtras.colors.isDark
    val context = LocalContext.current
    val bgRes = if (isDark) R.drawable.bg_stardew_night else R.drawable.bg_stardew_day
    // Ensure opaque bitmap is synchronously ready on frame 0 (fast RGB_565 decode + shared cache)
    val splashBitmap = remember(bgRes) {
        DrawableBitmapCache.getCached(bgRes)
            ?: DrawableBitmapCache.decodeBlocking(context.resources, bgRes, useRgb565 = true)
    }

    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = fadeOut(tween(280)),
        modifier = Modifier.zIndex(100f)
    ) {
        val infinite = rememberInfiniteTransition(label = "splashJunimo")
        val bounce by infinite.animateFloat(
            initialValue = 0f,
            targetValue = -10f,
            animationSpec = infiniteRepeatable(
                animation = tween(320, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "splashBounce"
        )
        val sparklePhase by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "splashSparkles"
        )
        val sparkleSeeds = remember {
            listOf(
                0.12f to 0.20f, 0.85f to 0.18f, 0.24f to 0.36f, 0.78f to 0.32f,
                0.15f to 0.64f, 0.86f to 0.60f, 0.32f to 0.74f, 0.68f to 0.72f,
                0.50f to 0.15f, 0.42f to 0.82f, 0.62f to 0.22f, 0.20f to 0.80f
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        if (isDark) {
                            listOf(Color(0xFF0D1326), Color(0xFF1A2546))
                        } else {
                            listOf(Color(0xFF4D94DF), Color(0xFF8CC5F2))
                        }
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onFinished
                ),
            contentAlignment = Alignment.Center
        ) {
            if (splashBitmap != null) {
                Image(
                    bitmap = splashBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // Subtle warm atmospheric tint so the wooden plaque pops crisply
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (isDark) Color(0x3D0A0E1C) else Color(0x1F183454)
                    )
            )
            // Pre-allocated subtle floating Stardew pixel sparkles
            Canvas(modifier = Modifier.fillMaxSize()) {
                val px = 4.dp.toPx()
                val baseColor = if (isDark) Color(0xFFFFE57F) else Color(0xFFFFF8D6)
                sparkleSeeds.forEachIndexed { idx, (sx, sy) ->
                    val drift = ((sparklePhase + idx * 0.13f) % 1f)
                    val alpha = (sin(drift * PI).toFloat().coerceIn(0f, 1f)) * if (isDark) 0.78f else 0.58f
                    val x = size.width * sx + sin((drift + idx) * PI * 2).toFloat() * px * 2f
                    val y = size.height * sy - drift * 26.dp.toPx()
                    drawRect(
                        color = baseColor.copy(alpha = alpha),
                        topLeft = Offset(x, y),
                        size = Size(px, px)
                    )
                }
            }
            // Dead-centered compact Stardew carved wooden title plaque
            StardewCard(
                modifier = Modifier
                    .padding(horizontal = 32.dp)
                    .widthIn(max = 310.dp)
                    .graphicsLayer {
                        scaleX = plaqueScale.value
                        scaleY = plaqueScale.value
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier.size(width = 68.dp, height = 74.dp),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        val shadowScale = (1f + bounce / 28f).coerceIn(0.62f, 1f)
                        Canvas(
                            modifier = Modifier
                                .size(width = 40.dp, height = 8.dp)
                                .align(Alignment.BottomCenter)
                        ) {
                            val sw = size.width * shadowScale
                            drawRect(
                                color = if (isDark) Color(0x66000000) else Color(0x3D5B2B29),
                                topLeft = Offset((size.width - sw) / 2f, size.height * 0.25f),
                                size = Size(sw, size.height * 0.55f)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 4.dp)
                                .offset(y = bounce.dp)
                        ) {
                            OfficialJunimoSprite(season = StardewSeason.SPRING, size = 60.dp)
                        }
                    }
                    Text(
                        text = "祝尼魔工坊",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Junimo Box · 星露谷物语掌上工坊",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Text(
                text = "轻触任意位置跳过",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.88f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
            )
        }
    }
}

/**
 * Lightweight seasonal pixel particle layer using a pre-allocated reusable pool.
 * Automatically stops animating when the lifecycle is not RESUMED or when disabled in Menu,
 * and scales down particle count on low-RAM devices.
 */
@Composable
fun SeasonalPixelParticlesOverlay(modifier: Modifier = Modifier) {
    val enabled by SeasonalParticlesManager.enabled.collectAsState()
    if (!enabled) return

    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    if (!isResumed) return

    val season by SeasonThemeHolder.season.collectAsState()
    val context = LocalContext.current
    val particleCount = remember(context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am?.isLowRamDevice == true) 8 else 18
    }

    val seeds = remember(particleCount) {
        Array(particleCount) { i ->
            ParticleSeed(
                xFrac = ((i * 37 + 13) % 100) / 100f,
                yPhase = ((i * 53 + 7) % 100) / 100f,
                speed = 0.65f + ((i * 19) % 7) * 0.08f,
                driftAmp = 0.025f + ((i * 11) % 5) * 0.008f,
                sizeDp = 3.5f + (i % 3) * 1.2f,
                variant = i % 3
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "seasonal_particles")
    val phaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particle_phase"
    )

    val palette = remember(season) {
        when (season) {
            StardewSeason.SPRING -> arrayOf(Color(0xCCFFB7D5), Color(0xCCFFE0EE), Color(0xBBF48FB1))
            StardewSeason.SUMMER -> arrayOf(Color(0xDDFFEE75), Color(0xBBFFD54F), Color(0xAAFFF59D))
            StardewSeason.FALL -> arrayOf(Color(0xCCE67E22), Color(0xCCD35400), Color(0xCCF39C12))
            StardewSeason.WINTER -> arrayOf(Color(0xDDFFFFFF), Color(0xBBE3F2FD), Color(0xCCCFD8DC))
        }
    }

    // Read phaseState ONLY in draw phase — zero per-frame Composable recompositions!
    Canvas(modifier = modifier.fillMaxSize()) {
        val phase = phaseState.value
        val w = size.width
        val h = size.height
        val isFirefly = season == StardewSeason.SUMMER
        for (i in seeds.indices) {
            val s = seeds[i]
            val t = (phase * s.speed + s.yPhase) % 1f
            val px =
                (
                    (
                        s.xFrac + sin(
                            t * 2.0 * PI + i
                        ).toFloat() * s.driftAmp + (if (isFirefly) 0f else t * 0.14f)
                        ) % 1f + 1f
                    ) %
                    1f *
                    w
            val py = if (isFirefly) {
                (0.25f + ((s.yPhase + sin(t * 2.0 * PI).toFloat() * 0.08f) % 0.65f)) * h
            } else {
                t * h
            }
            val sq = s.sizeDp.dp.toPx()
            val alphaScale = if (isFirefly) (0.35f + 0.65f * ((sin(t * 4.0 * PI + i) + 1.0) / 2.0).toFloat()) else 1f
            val baseColor = palette[s.variant]
            drawRect(
                color = baseColor.copy(alpha = baseColor.alpha * alphaScale),
                topLeft = Offset(px, py),
                size = Size(sq, sq)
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
