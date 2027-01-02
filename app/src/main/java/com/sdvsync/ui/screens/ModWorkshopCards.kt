package com.sdvsync.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sdvsync.ui.components.StardewButton
import com.sdvsync.ui.components.StardewButtonVariant
import com.sdvsync.ui.components.StardewCard
import com.sdvsync.ui.components.StardewChip
import com.sdvsync.ui.components.StardewOutlinedButton

private data class EssentialAndroidMod(
    val nameZh: String,
    val uniqueId: String,
    val nexusId: String,
    val roleZh: String
)

private val ESSENTIAL_ANDROID_MODS = listOf(
    EssentialAndroidMod("Content Patcher", "Pathoschild.ContentPatcher", "1915", "美化与扩展必备核心"),
    EssentialAndroidMod("SpaceCore", "spacechase0.SpaceCore", "1348", "大型模组框架前置"),
    EssentialAndroidMod("通用模组配置菜单", "spacechase0.GenericModConfigMenu", "5098", "游戏内可视化调参"),
    EssentialAndroidMod("Farm Type Manager", "Esca.FarmTypeManager", "3231", "SVE 等地图前置")
)

@Composable
internal fun ModWorkshopHeaderCard(
    smapiVersion: String,
    smapiInstalled: Boolean,
    totalMods: Int,
    enabledMods: Int,
    issueCount: Int,
    isEmbeddedHost: Boolean,
    onOpenSmapiEngine: () -> Unit,
    onOpenSmapiLog: () -> Unit
) {
    StardewCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "工坊引擎与模组状态板",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                val smapiText = when {
                    !isEmbeddedHost -> "独立模式"
                    smapiInstalled -> "SMAPI v$smapiVersion"
                    else -> "SMAPI 未安装"
                }
                Text(
                    text = smapiText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (smapiInstalled || !isEmbeddedHost) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = buildString {
                    append("已装 $totalMods 个模组 · 启用 $enabledMods 个")
                    if (issueCount > 0) append(" · 异常/缺前置 $issueCount 个")
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (issueCount > 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isEmbeddedHost) {
                    StardewButton(
                        onClick = onOpenSmapiEngine,
                        variant = StardewButtonVariant.Gold,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("SMAPI 引擎中心", maxLines = 1)
                    }
                }
                StardewOutlinedButton(
                    onClick = onOpenSmapiLog,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("SMAPI 运行日志", maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EssentialAndroidModsCard(installedUniqueIds: Set<String>, onOpenNexusMod: (String) -> Unit) {
    StardewCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "安卓必备基础前置模组",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "新手装模组前建议先装常用前置，点卡片直达详情页一键下载：",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ESSENTIAL_ANDROID_MODS.forEach { mod ->
                    val installed = mod.uniqueId.lowercase() in installedUniqueIds
                    StardewChip(
                        selected = installed,
                        onClick = { onOpenNexusMod(mod.nexusId) },
                        label = if (installed) "${mod.nameZh} ✓" else "${mod.nameZh} · 安装"
                    )
                }
            }
        }
    }
}
