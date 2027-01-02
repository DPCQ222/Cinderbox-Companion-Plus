package com.sdvsync.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sdvsync.R
import com.sdvsync.saves.SaveMetadata
import com.sdvsync.sync.SyncDirection
import com.sdvsync.ui.animation.PulseOnChange
import com.sdvsync.ui.theme.GoldAmber
import com.sdvsync.ui.theme.SdvSyncThemeExtras
import com.sdvsync.ui.theme.StardewSeason
import com.sdvsync.ui.viewmodels.SaveEntry

/**
 * Refined B1 Stardew Load-Game SaveCard:
 * - Left: Pure warm Stardew parchment with 1:1 official full-body farmer standing naturally
 *   with a soft pixel ground shadow + crisp Farmer Name, Farm Name, Date, Gold Coin & Clock.
 * - Right: Seamless horizontal gradient into the full-height unobstructed 16-bit seasonal
 *   landscape artwork, with the Sync Status badge anchored in the upper-right corner.
 */
@Composable
fun SaveCard(save: SaveEntry, onClick: () -> Unit, footerContent: (@Composable ColumnScope.() -> Unit)? = null) {
    val meta = save.localMeta ?: save.cloudMeta
    val extras = SdvSyncThemeExtras.colors
    val parchmentColor = MaterialTheme.colorScheme.surfaceContainerHigh

    val seasonResId = remember(meta?.season, extras.isDark) {
        val season = StardewSeason.fromSaveSeason((meta?.season ?: 0).toString())
        if (extras.isDark) {
            when (season) {
                StardewSeason.SPRING -> R.drawable.season_spring_night
                StardewSeason.SUMMER -> R.drawable.season_summer_night
                StardewSeason.FALL -> R.drawable.season_fall_night
                StardewSeason.WINTER -> R.drawable.season_winter_night
            }
        } else {
            when (season) {
                StardewSeason.SPRING -> R.drawable.season_spring
                StardewSeason.SUMMER -> R.drawable.season_summer
                StardewSeason.FALL -> R.drawable.season_fall
                StardewSeason.WINTER -> R.drawable.season_winter
            }
        }
    }
    val seasonBitmap = rememberCachedDrawableBitmap(seasonResId, useRgb565 = true)

    StardewCard(onClick = onClick) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 128.dp)
        ) {
            // Right-side natural 3:2 seasonal vista with smooth parchment fade (never stretched)
            if (meta != null && seasonBitmap != null) {
                Box(
                    modifier = Modifier.matchParentSize()
                ) {
                    Image(
                        bitmap = seasonBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.Center,
                        filterQuality = FilterQuality.None,
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(0.68f)
                            .align(Alignment.CenterEnd)
                    )
                    // Smooth horizontal fade from opaque parchment on the left into transparent scenery on the right
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to parchmentColor,
                                    0.38f to parchmentColor,
                                    0.62f to parchmentColor.copy(alpha = 0.58f),
                                    0.86f to parchmentColor.copy(alpha = 0.06f),
                                    1.0f to Color.Transparent
                                )
                            )
                    )
                }
            }

            // Top-right floating Sync Status Pill over the scenic sky
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp)
            ) {
                PulseOnChange(key = save.syncDirection) {
                    SyncStatusBadge(save, onScenicRibbon = meta != null)
                }
            }

            // Left-aligned Load-Game foreground content
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (meta != null) {
                        Box(
                            modifier = Modifier.size(width = 52.dp, height = 76.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            // Soft pixel ground shadow beneath farmer's boots
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .align(Alignment.BottomCenter)
                            ) {
                                val shadowColor = if (extras.isDark) {
                                    Color(0x55000000)
                                } else {
                                    Color(0x385B2B29)
                                }
                                drawRect(
                                    color = shadowColor,
                                    topLeft = Offset(size.width * 0.20f, size.height * 0.35f),
                                    size = Size(size.width * 0.60f, size.height * 0.45f)
                                )
                            }
                            OfficialFarmerSprite(
                                appearance = meta.appearance,
                                width = 50.dp,
                                height = 74.dp
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 80.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = meta?.farmerName?.ifBlank { null } ?: save.folderName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (meta != null) {
                            val farmLine = buildString {
                                if (meta.farmName.isNotEmpty()) {
                                    append(stringResource(R.string.save_farm_name, meta.farmName))
                                }
                                if (meta.gameVersion.isNotEmpty()) {
                                    if (isNotEmpty()) append(" · ")
                                    append(stringResource(R.string.save_version, meta.gameVersion))
                                }
                            }
                            if (farmLine.isNotEmpty()) {
                                Text(
                                    text = farmLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Text(
                                text = formatDisplayDate(meta),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )

                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (meta.money > 0) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        OfficialGoldCoinIcon(size = 15.dp)
                                        Text(
                                            text = "%,dg".format(meta.money),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (extras.isDark) GoldAmber else Color(0xFF7A4704),
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (meta.millisecondsPlayed > 0) {
                                    val hours = meta.millisecondsPlayed / 3_600_000
                                    val mins = (meta.millisecondsPlayed % 3_600_000) / 60_000
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        OfficialClockIcon(size = 15.dp)
                                        Text(
                                            text = "%d:%02d".format(hours, mins),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (save.statusMessage.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = save.statusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (footerContent != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(parchmentColor),
                content = footerContent
            )
        }
    }
}

@Composable
fun SyncStatusBadge(save: SaveEntry, onScenicRibbon: Boolean = false) {
    val extras = SdvSyncThemeExtras.colors
    val (direction, color, label) = when (save.syncDirection) {
        SyncDirection.PULL -> Triple(
            save.syncDirection,
            extras.pullBlue,
            if (!save.hasLocal) {
                stringResource(R.string.save_status_cloud)
            } else {
                stringResource(R.string.save_status_cloud_newer)
            }
        )
        SyncDirection.PUSH -> Triple(
            save.syncDirection,
            extras.pushGreen,
            if (!save.hasCloud) {
                stringResource(R.string.save_status_local)
            } else {
                stringResource(R.string.save_status_local_newer)
            }
        )
        SyncDirection.SKIP -> Triple(
            save.syncDirection,
            extras.synced,
            stringResource(R.string.save_status_synced)
        )
        SyncDirection.CONFLICT -> Triple(
            save.syncDirection,
            extras.conflict,
            stringResource(R.string.save_status_conflict)
        )
    }

    val containerBg = if (onScenicRibbon) {
        if (extras.isDark) Color(0xEC281C16) else Color(0xF5FFE8B2)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }

    Box(
        modifier = Modifier
            .pixelBorderThin()
            .padding(3.dp)
            .background(containerBg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PixelSyncIcon(
                direction = direction,
                size = 13.dp
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
fun seasonName(season: Int): String = when (season) {
    0 -> stringResource(R.string.save_season_spring)
    1 -> stringResource(R.string.save_season_summer)
    2 -> stringResource(R.string.save_season_fall)
    3 -> stringResource(R.string.save_season_winter)
    else -> stringResource(R.string.save_season_unknown)
}

@Composable
private fun formatDisplayDate(meta: SaveMetadata): String {
    val name = seasonName(meta.season)
    return stringResource(R.string.save_display_date, name, meta.dayOfMonth, meta.year)
}
