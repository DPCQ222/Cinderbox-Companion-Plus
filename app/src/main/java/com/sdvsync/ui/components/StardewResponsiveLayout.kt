package com.sdvsync.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lightweight Stardew responsive breakpoint system for phones, foldables, tablets,
 * and desktop/PC Android windows without extra Material3 adaptive dependencies.
 */
enum class StardewWindowSizeClass {
    COMPACT, // < 600dp: standard phone portrait
    MEDIUM, // 600..839dp: landscape phone / foldable / small tablet
    EXPANDED // >= 840dp: tablet / desktop / PC emulator
}

@Composable
fun rememberStardewWindowSizeClass(): StardewWindowSizeClass {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return when {
        widthDp >= 840 -> StardewWindowSizeClass.EXPANDED
        widthDp >= 600 -> StardewWindowSizeClass.MEDIUM
        else -> StardewWindowSizeClass.COMPACT
    }
}

@Composable
fun stardewHorizontalPadding(): Dp = when (rememberStardewWindowSizeClass()) {
    StardewWindowSizeClass.COMPACT -> 14.dp
    StardewWindowSizeClass.MEDIUM -> 22.dp
    StardewWindowSizeClass.EXPANDED -> 28.dp
}

/**
 * Centers content within a comfortable max width on tablets & desktop/PC displays
 * while staying full-width on portrait phones.
 */
@Composable
fun StardewResponsiveContainer(
    modifier: Modifier = Modifier,
    maxWidthMedium: Dp = 760.dp,
    maxWidthExpanded: Dp = 1040.dp,
    content: @Composable () -> Unit
) {
    val sizeClass = rememberStardewWindowSizeClass()
    val maxWidth = when (sizeClass) {
        StardewWindowSizeClass.COMPACT -> Dp.Unspecified
        StardewWindowSizeClass.MEDIUM -> maxWidthMedium
        StardewWindowSizeClass.EXPANDED -> maxWidthExpanded
    }
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = if (maxWidth != Dp.Unspecified) {
                Modifier.widthIn(max = maxWidth).fillMaxWidth()
            } else {
                Modifier.fillMaxWidth()
            }
        ) {
            content()
        }
    }
}

/**
 * Displays two panels stacked vertically on portrait phones, and side-by-side
 * on landscape / tablet / desktop displays.
 */
@Composable
fun StardewAdaptiveTwoPane(
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    spacing: Dp = 12.dp,
    firstWeight: Float = 1f,
    secondWeight: Float = 1f
) {
    val sizeClass = rememberStardewWindowSizeClass()
    if (sizeClass == StardewWindowSizeClass.COMPACT) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing)
        ) {
            first()
            second()
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.Top
        ) {
            Box(modifier = Modifier.weight(firstWeight)) { first() }
            Box(modifier = Modifier.weight(secondWeight)) { second() }
        }
    }
}
