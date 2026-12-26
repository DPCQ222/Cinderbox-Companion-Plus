package com.sdvsync.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sdvsync.R

/**
 * Authentic open-source Chinese + Latin 12px pixel font (Fusion Pixel 12px Proportional zh_hans,
 * SIL Open Font License), reproducing official Chinese Stardew Valley typography across all UI.
 */
val StardewPixelFamily = FontFamily(
    Font(R.font.fusion_pixel_zh, FontWeight.Normal),
    Font(R.font.fusion_pixel_zh, FontWeight.Medium),
    Font(R.font.fusion_pixel_zh, FontWeight.SemiBold),
    Font(R.font.fusion_pixel_zh, FontWeight.Bold)
)

// Keep legacy aliases pointing to StardewPixelFamily so any existing references use pixel font too
val NunitoFamily = StardewPixelFamily
val PixelFontFamily = StardewPixelFamily

val StardewTitleShadow = Shadow(
    color = Color(0x665B2B29),
    offset = Offset(2f, 2f),
    blurRadius = 0f
)

val StardewSubtleShadow = Shadow(
    color = Color(0x445B2B29),
    offset = Offset(1.5f, 1.5f),
    blurRadius = 0f
)

val Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.5.sp,
        shadow = StardewTitleShadow
    ),
    displayMedium = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.5.sp,
        shadow = StardewTitleShadow
    ),
    displaySmall = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp,
        shadow = StardewSubtleShadow
    ),
    headlineLarge = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.5.sp,
        shadow = StardewTitleShadow
    ),
    headlineMedium = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp,
        shadow = StardewSubtleShadow
    ),
    headlineSmall = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.5.sp,
        shadow = StardewSubtleShadow
    ),
    titleLarge = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        shadow = StardewSubtleShadow
    ),
    titleMedium = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelSmall = TextStyle(
        fontFamily = StardewPixelFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)
