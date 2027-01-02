package com.sdvsync.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sdvsync.R
import com.sdvsync.ui.theme.SdvSyncThemeExtras
import com.sdvsync.ui.theme.StardewSeason

enum class BottomTab(val route: String, val labelRes: Int) {
    SAVES("saves", R.string.tab_saves),
    HANDBOOK("handbook", R.string.tab_handbook),
    MODS("mods", R.string.tab_mods),
    SETTINGS("settings", R.string.tab_settings)
}

/**
 * Stardew inventory-tab styled bottom navigation bar with multi-color 16x16 pixel sprites,
 * raised active wooden tab slot, and tactile haptic feedback.
 */
@Composable
fun StardewBottomBar(
    selectedTab: BottomTab,
    onTabSelected: (BottomTab) -> Unit,
    modifier: Modifier = Modifier,
    badgedTabs: Set<BottomTab> = emptySet()
) {
    val borderColors = SdvSyncThemeExtras.colors

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val px = 2.dp.toPx()
                drawRect(borderColors.pixelBorderDark, Offset(0f, 0f), Size(size.width, px))
                drawRect(borderColors.pixelBorderPlank, Offset(0f, px), Size(size.width, px))
                drawRect(borderColors.pixelBorderHighlight, Offset(0f, 2 * px), Size(size.width, px))
            },
        shape = RectangleShape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, start = 6.dp, end = 6.dp)
                .navigationBarsPadding(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BottomTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                BottomTabItem(
                    tab = tab,
                    selected = selected,
                    showBadge = tab in badgedTabs,
                    onClick = { onTabSelected(tab) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BottomTabItem(
    tab: BottomTab,
    selected: Boolean,
    showBadge: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val borderColors = SdvSyncThemeExtras.colors
    val activeBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val labelColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val (sprite, palette) = when (tab) {
        BottomTab.SAVES -> StardewPixelSprites.FarmSaveSprite to StardewPixelSprites.FarmSavePalette
        BottomTab.HANDBOOK -> StardewPixelSprites.HandbookSprite to StardewPixelSprites.HandbookPalette
        BottomTab.MODS -> StardewPixelSprites.JunimoFrame1 to StardewPixelSprites.junimoGreenPalette
        BottomTab.SETTINGS -> StardewPixelSprites.CopperGearSprite to StardewPixelSprites.CopperGearPalette
    }

    Column(
        modifier = modifier
            .offset(y = if (selected) (-3).dp else 0.dp)
            .then(
                if (selected) {
                    Modifier.drawBehind {
                        val px = 2.dp.toPx()
                        drawRect(activeBg, Offset(px, px), Size(size.width - 2 * px, size.height))
                        // Top + left + right chestnut tab rim
                        drawRect(borderColors.pixelBorderDark, Offset(px, 0f), Size(size.width - 2 * px, px))
                        drawRect(borderColors.pixelBorderDark, Offset(0f, px), Size(px, size.height))
                        drawRect(borderColors.pixelBorderDark, Offset(size.width - px, px), Size(px, size.height))
                        drawRect(
                            borderColors.pixelBorderHighlight,
                            Offset(px, px),
                            Size(size.width - 2 * px, px)
                        )
                    }
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    com.sdvsync.ui.audio.StardewSoundManager.play(com.sdvsync.ui.audio.StardewSfx.TAB)
                    onClick()
                }
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            if (tab == BottomTab.MODS) {
                OfficialJunimoSprite(
                    season = StardewSeason.SPRING,
                    size = 22.dp,
                    modifier = Modifier.alpha(if (selected) 1f else 0.72f)
                )
            } else {
                PixelIcon(
                    pixelData = sprite,
                    palette = palette,
                    size = 22.dp,
                    modifier = Modifier.alpha(if (selected) 1f else 0.72f)
                )
            }
            if (showBadge) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = 3.dp, y = (-2).dp)
                        .background(MaterialTheme.colorScheme.error, CircleShape)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(tab.labelRes),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = labelColor
        )
    }
}
