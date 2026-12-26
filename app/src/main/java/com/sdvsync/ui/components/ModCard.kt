package com.sdvsync.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sdvsync.R
import com.sdvsync.mods.ModDiagnostics
import com.sdvsync.mods.models.InstalledMod
import com.sdvsync.mods.models.ModUpdateInfo
import com.sdvsync.mods.models.SmapiCompatibilityStatus

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun ModCard(
    mod: InstalledMod,
    hasUpdate: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    updateInfo: ModUpdateInfo? = null,
    diagnostics: ModDiagnostics? = null,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    StardewCard(
        modifier = modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() }
                )
                Spacer(Modifier.width(8.dp))
            }

            // Mod info column
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mod.manifest.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${mod.manifest.author} \u2022 v${mod.manifest.version}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Type badge
                    val typeLabel = if (mod.manifest.contentPackFor != null) {
                        stringResource(R.string.mods_content_pack)
                    } else {
                        stringResource(R.string.mods_smapi_mod)
                    }
                    Text(
                        text = typeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    // Status with Stardew quality star for available updates
                    val statusText = when {
                        !mod.enabled -> stringResource(R.string.mods_disabled)
                        hasUpdate -> stringResource(R.string.mods_update_available)
                        else -> stringResource(R.string.mods_up_to_date)
                    }
                    val statusColor = when {
                        !mod.enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                        hasUpdate -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.secondary
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (mod.enabled && hasUpdate) {
                            PixelIcon(
                                pixelData = StardewPixelSprites.GoldStarSprite,
                                palette = StardewPixelSprites.GoldStarPalette,
                                size = 12.dp
                            )
                            Spacer(Modifier.width(3.dp))
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor
                        )
                    }

                    // SMAPI compatibility badge
                    when (updateInfo?.compatibilityStatus) {
                        SmapiCompatibilityStatus.BROKEN -> Text(
                            text = stringResource(R.string.mods_compat_broken),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        SmapiCompatibilityStatus.OBSOLETE -> Text(
                            text = stringResource(R.string.mods_compat_obsolete),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        SmapiCompatibilityStatus.UNOFFICIAL -> Text(
                            text = stringResource(R.string.mods_compat_unofficial),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        else -> Unit
                    }

                    // Dependency / duplicate diagnostic badges
                    if (diagnostics != null && diagnostics.hasIssues) {
                        if (diagnostics.missingRequiredDependencies.isNotEmpty()) {
                            Text(
                                text = stringResource(
                                    R.string.mods_diag_missing_deps,
                                    diagnostics.missingRequiredDependencies.size
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (diagnostics.disabledRequiredDependencies.isNotEmpty()) {
                            Text(
                                text = stringResource(
                                    R.string.mods_diag_disabled_deps,
                                    diagnostics.disabledRequiredDependencies.size
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        if (diagnostics.duplicateUniqueId) {
                            Text(
                                text = stringResource(R.string.mods_diag_duplicate_id),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            if (!selectionMode) {
                Spacer(Modifier.width(8.dp))

                // Stardew square wooden checkbox toggle
                StardewSwitch(
                    checked = mod.enabled,
                    onCheckedChange = onToggle
                )
            }
        }
    }
}
