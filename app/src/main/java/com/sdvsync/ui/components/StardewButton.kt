package com.sdvsync.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sdvsync.ui.theme.SdvSyncThemeExtras

enum class StardewButtonVariant {
    Primary,
    Action,
    Gold,
    Danger
}

private val ButtonPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)

/**
 * Authentic Stardew Valley carved wooden parchment plaque button.
 * All variants share the classic 3-layer chestnut wooden border (#5B2B29 / #DC7B05 / #F7BA70)
 * over warm parchment, using harmonious inner accent trims and ink colors instead of flat Material blocks.
 */
@Composable
fun StardewButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: StardewButtonVariant = StardewButtonVariant.Primary,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val colors = SdvSyncThemeExtras.colors
    val isDark = colors.isDark

    val (plaqueBg, innerTrim, contentColor) = when (variant) {
        StardewButtonVariant.Primary -> Triple(
            if (isDark) Color(0xFF3A2A20) else Color(0xFFFFDE9A),
            colors.pixelBorderHighlight,
            if (isDark) Color(0xFFFFE8C2) else Color(0xFF56160C)
        )

        StardewButtonVariant.Action -> Triple(
            if (isDark) Color(0xFF2B3B22) else Color(0xFFFFEAB4),
            if (isDark) Color(0xFF6EC44E) else Color(0xFF47942E),
            if (isDark) Color(0xFFC4F2A4) else Color(0xFF215A12)
        )

        StardewButtonVariant.Gold -> Triple(
            if (isDark) Color(0xFF473318) else Color(0xFFFAD07A),
            if (isDark) Color(0xFFFFD95E) else Color(0xFFFFEE9C),
            if (isDark) Color(0xFFFFEAB0) else Color(0xFF56160C)
        )

        StardewButtonVariant.Danger -> Triple(
            if (isDark) Color(0xFF42211E) else Color(0xFFFFD8C4),
            if (isDark) Color(0xFFE05A52) else Color(0xFFC43632),
            if (isDark) Color(0xFFFFB4AB) else Color(0xFF961E1A)
        )
    }

    val pressOffset = if (isPressed && enabled) 2.dp else 0.dp
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .offset(y = pressOffset)
            .alpha(if (enabled) 1f else 0.52f)
            .drawBehind {
                val px = 2.dp.toPx()
                val w = size.width
                val h = size.height

                // Crisp pixel drop shadow when unpressed
                if (!isPressed) {
                    drawRect(Color.Black.copy(alpha = if (isDark) 0.45f else 0.25f), Offset(px, h), Size(w - px, px))
                    drawRect(Color.Black.copy(alpha = if (isDark) 0.45f else 0.25f), Offset(w, px), Size(px, h))
                }

                // Parchment plaque fill
                drawRect(plaqueBg, Offset(px, px), Size(w - 2 * px, h - 2 * px))

                // Layer 1: Outer dark chestnut outline (notched corners)
                drawRect(colors.pixelBorderDark, Offset(px, 0f), Size(w - 2 * px, px))
                drawRect(colors.pixelBorderDark, Offset(px, h - px), Size(w - 2 * px, px))
                drawRect(colors.pixelBorderDark, Offset(0f, px), Size(px, h - 2 * px))
                drawRect(colors.pixelBorderDark, Offset(w - px, px), Size(px, h - 2 * px))

                // Layer 2: Warm chestnut wood bevel
                drawRect(colors.pixelBorderMidPlank, Offset(px, px), Size(w - 2 * px, px))
                drawRect(colors.pixelBorderMidPlank, Offset(px, px), Size(px, h - 2 * px))
                drawRect(colors.pixelBorderShadow, Offset(px, h - 2 * px), Size(w - 2 * px, px))
                drawRect(colors.pixelBorderShadow, Offset(w - 2 * px, px), Size(px, h - 2 * px))

                // Layer 3: Inner semantic trim (top + left highlight)
                drawRect(innerTrim, Offset(2 * px, 2 * px), Size(w - 4 * px, px))
                drawRect(innerTrim, Offset(2 * px, 2 * px), Size(px, h - 4 * px))
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    com.sdvsync.ui.audio.StardewSoundManager.play(com.sdvsync.ui.audio.StardewSfx.CLICK)
                    onClick()
                }
            )
            .padding(ButtonPadding),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalTextStyle provides labelStyle
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

@Composable
fun StardewOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val colors = SdvSyncThemeExtras.colors
    val isDark = colors.isDark
    val surfaceFill = if (isDark) Color(0xFF2F231C) else Color(0xFFFFE5AF)
    val contentColor = if (isDark) Color(0xFFFFE8C2) else Color(0xFF56160C)
    val pressOffset = if (isPressed && enabled) 1.5.dp else 0.dp
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 42.dp)
            .offset(y = pressOffset)
            .alpha(if (enabled) 1f else 0.52f)
            .drawBehind {
                val px = 2.dp.toPx()
                val w = size.width
                val h = size.height

                if (!isPressed) {
                    drawRect(Color.Black.copy(alpha = if (isDark) 0.40f else 0.20f), Offset(px, h), Size(w - px, px))
                }

                // Warm parchment plaque background
                drawRect(surfaceFill, Offset(px, px), Size(w - 2 * px, h - 2 * px))

                // Outer dark chestnut outline
                drawRect(colors.pixelBorderDark, Offset(px, 0f), Size(w - 2 * px, px))
                drawRect(colors.pixelBorderDark, Offset(px, h - px), Size(w - 2 * px, px))
                drawRect(colors.pixelBorderDark, Offset(0f, px), Size(px, h - 2 * px))
                drawRect(colors.pixelBorderDark, Offset(w - px, px), Size(px, h - 2 * px))

                // Inner wooden bevel
                drawRect(colors.pixelBorderHighlight, Offset(px, px), Size(w - 2 * px, px))
                drawRect(colors.pixelBorderHighlight, Offset(px, 2 * px), Size(px, h - 4 * px))
                drawRect(colors.pixelBorderPlank, Offset(px, h - 2 * px), Size(w - 2 * px, px))
                drawRect(colors.pixelBorderPlank, Offset(w - 2 * px, 2 * px), Size(px, h - 4 * px))
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    com.sdvsync.ui.audio.StardewSoundManager.play(com.sdvsync.ui.audio.StardewSfx.CLICK)
                    onClick()
                }
            )
            .padding(ButtonPadding),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalTextStyle provides labelStyle
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}
