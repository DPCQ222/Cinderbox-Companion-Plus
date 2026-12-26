package com.sdvsync.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.time.LocalDate

enum class StardewSeason(val key: String) {
    SPRING("spring"),
    SUMMER("summer"),
    FALL("fall"),
    WINTER("winter");

    companion object {
        fun fromSaveSeason(raw: String?): StardewSeason = when (raw?.trim()?.lowercase()) {
            "spring", "0" -> SPRING
            "summer", "1" -> SUMMER
            "fall", "autumn", "2" -> FALL
            "winter", "3" -> WINTER
            else -> fromCurrentCalendar()
        }

        fun fromCurrentCalendar(): StardewSeason = when (LocalDate.now().monthValue) {
            3, 4, 5 -> SPRING
            6, 7, 8 -> SUMMER
            9, 10, 11 -> FALL
            else -> WINTER
        }
    }
}

private val LightColorScheme = lightColorScheme(
    primary = BrownLight,
    onPrimary = Color(0xFFFFF8E8),
    primaryContainer = BrownContainerLight,
    onPrimaryContainer = OnBrownContainerLight,
    secondary = ForestGreenLight,
    onSecondary = Color(0xFFFFFBF0),
    secondaryContainer = GreenContainerLight,
    onSecondaryContainer = OnGreenContainerLight,
    tertiary = GoldAmber,
    onTertiary = Color(0xFF56160C),
    tertiaryContainer = GoldContainerLight,
    onTertiaryContainer = OnGoldContainerLight,
    background = Color.Transparent,
    onBackground = OnWarmWhite,
    surface = ParchmentLight,
    onSurface = OnWarmWhite,
    surfaceVariant = SurfaceContainerLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    surfaceContainerLowest = Color(0xFFFFF0C8),
    surfaceContainerLow = Color(0xFFFFE2A8),
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = Color(0xFFE5A95E),
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = ErrorLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    inverseSurface = Color(0xFF3D1E10),
    inverseOnSurface = Color(0xFFFFE8B8),
    inversePrimary = BrownDark,
    scrim = Color.Black
)

private val DarkColorScheme = darkColorScheme(
    primary = BrownDark,
    onPrimary = Color(0xFF381608),
    primaryContainer = BrownContainerDark,
    onPrimaryContainer = OnBrownContainerDark,
    secondary = ForestGreenDark,
    onSecondary = Color(0xFF142E08),
    secondaryContainer = GreenContainerDark,
    onSecondaryContainer = OnGreenContainerDark,
    tertiary = GoldBright,
    onTertiary = Color(0xFF382300),
    tertiaryContainer = GoldContainerDark,
    onTertiaryContainer = OnGoldContainerDark,
    background = Color.Transparent,
    onBackground = OnWarmBlack,
    surface = ParchmentDark,
    onSurface = OnWarmBlack,
    surfaceVariant = SurfaceContainerDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceContainerLowest = Color(0xFF1B1310),
    surfaceContainerLow = Color(0xFF261C17),
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = Color(0xFF423026),
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = ErrorDark,
    onError = Color(0xFF5C110E),
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    inverseSurface = Color(0xFFFFE8C2),
    inverseOnSurface = Color(0xFF2B201A),
    inversePrimary = BrownLight,
    scrim = Color.Black
)

@Immutable
data class StardewColors(
    val isDark: Boolean,
    val pullBlue: Color,
    val pushGreen: Color,
    val synced: Color,
    val conflict: Color,
    val syncError: Color,
    val seasonSpring: Color,
    val seasonSummer: Color,
    val seasonFall: Color,
    val seasonWinter: Color,
    val pixelBorderDark: Color,
    val pixelBorderPlank: Color,
    val pixelBorderMidPlank: Color,
    val pixelBorderHighlight: Color,
    val pixelBorderShadow: Color,
    val parchmentInnerShadow: Color,
    val parchmentInnerGlow: Color,
    val woodRivet: Color,
    val woodRivetHighlight: Color,
    val textShadow: Color
) {
    fun seasonAccent(season: StardewSeason): Color = when (season) {
        StardewSeason.SPRING -> seasonSpring
        StardewSeason.SUMMER -> seasonSummer
        StardewSeason.FALL -> seasonFall
        StardewSeason.WINTER -> seasonWinter
    }
}

val LocalStardewColors = staticCompositionLocalOf { LightStardewColors }
val LocalStardewSeason = staticCompositionLocalOf { StardewSeason.fromCurrentCalendar() }

private val LightStardewColors = StardewColors(
    isDark = false,
    pullBlue = SyncPullBlue,
    pushGreen = SyncPushGreen,
    synced = SyncSynced,
    conflict = SyncConflict,
    syncError = SyncError,
    seasonSpring = SeasonSpring,
    seasonSummer = SeasonSummer,
    seasonFall = SeasonFall,
    seasonWinter = SeasonWinter,
    pixelBorderDark = PixelBorderDark,
    pixelBorderPlank = PixelBorderPlank,
    pixelBorderMidPlank = PixelBorderMidPlank,
    pixelBorderHighlight = PixelBorderHighlight,
    pixelBorderShadow = PixelBorderShadow,
    parchmentInnerShadow = ParchmentInnerShadowLight,
    parchmentInnerGlow = ParchmentInnerGlowLight,
    woodRivet = WoodRivetLight,
    woodRivetHighlight = WoodRivetHighlightLight,
    textShadow = TextShadowLight
)

private val DarkStardewColors = StardewColors(
    isDark = true,
    pullBlue = SyncPullBlue,
    pushGreen = SyncPushGreen,
    synced = SyncSynced,
    conflict = SyncConflict,
    syncError = SyncError,
    seasonSpring = SeasonSpring,
    seasonSummer = SeasonSummer,
    seasonFall = SeasonFall,
    seasonWinter = SeasonWinter,
    pixelBorderDark = PixelBorderDarkDk,
    pixelBorderPlank = PixelBorderPlankDk,
    pixelBorderMidPlank = PixelBorderMidPlankDk,
    pixelBorderHighlight = PixelBorderHighlightDk,
    pixelBorderShadow = PixelBorderShadowDk,
    parchmentInnerShadow = ParchmentInnerShadowDark,
    parchmentInnerGlow = ParchmentInnerGlowDark,
    woodRivet = WoodRivetDark,
    woodRivetHighlight = WoodRivetHighlightDk,
    textShadow = TextShadowDark
)

val StardewShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp)
)

object SdvSyncThemeExtras {
    val colors: StardewColors
        @Composable
        get() = LocalStardewColors.current

    val season: StardewSeason
        @Composable
        get() = LocalStardewSeason.current
}

@Composable
fun SdvSyncTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    season: StardewSeason = StardewSeason.fromCurrentCalendar(),
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val stardewColors = if (darkTheme) DarkStardewColors else LightStardewColors

    CompositionLocalProvider(
        LocalStardewColors provides stardewColors,
        LocalStardewSeason provides season
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = StardewShapes,
            content = content
        )
    }
}
