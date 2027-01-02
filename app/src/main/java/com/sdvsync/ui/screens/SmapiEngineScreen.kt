package com.sdvsync.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.sdvsync.runtime.JunimoHostBridge
import com.sdvsync.ui.AppModePreferences
import com.sdvsync.ui.components.ArrowLeftData
import com.sdvsync.ui.components.PixelIconButton
import com.sdvsync.ui.components.RefreshData
import com.sdvsync.ui.components.StardewButton
import com.sdvsync.ui.components.StardewButtonVariant
import com.sdvsync.ui.components.StardewCard
import com.sdvsync.ui.components.StardewOutlinedButton
import com.sdvsync.ui.components.StardewTopAppBar
import com.sdvsync.ui.viewmodels.SmapiEngineViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
fun SmapiEngineScreen(
    onBack: () -> Unit,
    onOpenSmapiLog: () -> Unit,
    viewModel: SmapiEngineViewModel = koinViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val hostState by viewModel.hostState.collectAsState()
    val opResult by viewModel.lastOperationResult.collectAsState()
    val expertMode by AppModePreferences.expertMode.collectAsState()
    var showUninstallConfirm by remember { mutableStateOf(false) }

    val localSmapiZipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.installFromLocalZipUri(uri)
        }
    }

    val localApkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(installIntent)
            } catch (_: Exception) {
                Toast.makeText(context, "无法调起系统安装器，请确认选择的是 .apk 文件", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshHostState()
        onPauseOrDispose {}
    }

    LaunchedEffect(opResult) {
        val result = opResult ?: return@LaunchedEffect
        Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
        viewModel.clearBannerMessages()
    }

    Scaffold(
        topBar = {
            StardewTopAppBar(
                title = "SMAPI 引擎中心",
                navigationIcon = {
                    PixelIconButton(
                        pixelData = ArrowLeftData,
                        onClick = onBack,
                        contentDescription = "返回"
                    )
                },
                actions = {
                    PixelIconButton(
                        pixelData = RefreshData,
                        onClick = {
                            viewModel.refreshHostState()
                            viewModel.checkLatestSmapiRelease()
                        },
                        contentDescription = "刷新状态"
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card 1: Official Stardew Valley APK Status
            StardewCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "① 正版《星露谷物语》本体",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                !hostState.gameInstalled -> "未安装"
                                hostState.gameSupported -> "已就绪"
                                else -> "版本过低"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (hostState.gameInstalled && hostState.gameSupported) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (hostState.gameInstalled) {
                            "当前版本：v${hostState.gameVersion}" +
                                if (hostState.gameStoreName.isNotBlank()) "（${hostState.gameStoreName}）" else ""
                        } else {
                            "尚未在手机上检测到正版安卓《星露谷物语》（需 1.6.15.2 或更高版本）。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (hostState.gameInstalled && hostState.gameVersion == "1.6.15.2") {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "提示：已放宽兼容 1.6.15.2 可直接启动；若有条件建议从官方商店更新至 1.6.15.3+ 获取最佳稳定性。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StardewOutlinedButton(
                            onClick = {
                                if (!JunimoHostBridge.openOfficialStoreUpdate(context)) {
                                    Toast.makeText(context, "未找到应用商店，请手动打开商店更新", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("前往商店更新", maxLines = 1)
                        }
                        StardewOutlinedButton(
                            onClick = {
                                localApkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("本地 APK 安装", maxLines = 1)
                        }
                    }
                }
            }

            // Card 2: Embedded SMAPI Core Engine
            StardewCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "② SMAPI 核心引擎",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                !hostState.smapiInstalled -> "未安装"
                                hostState.smapiSupported -> "已安装"
                                else -> "需升级"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (hostState.smapiInstalled && hostState.smapiSupported) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val installedDisplay = if (hostState.smapiInstalled) {
                        "v${hostState.smapiVersion}"
                    } else {
                        "尚未安装"
                    }
                    val latestDisplay = when {
                        uiState.isCheckingUpdate -> "正在检查最新版…"
                        uiState.latestRelease != null -> "v${uiState.latestRelease!!.version}"
                        uiState.updateCheckError != null -> uiState.updateCheckError!!
                        else -> "未知"
                    }
                    Text(
                        text = "当前核心：$installedDisplay   |   官方最新：$latestDisplay",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (uiState.isDownloading) {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { uiState.downloadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    uiState.statusMessage?.let { msg ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    uiState.errorMessage?.let { err ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    val hasUpdate = uiState.latestRelease != null &&
                        (
                            !hostState.smapiInstalled ||
                                !hostState.smapiVersion.startsWith(uiState.latestRelease!!.version)
                            )
                    StardewButton(
                        onClick = { viewModel.downloadAndInstallLatest() },
                        enabled = !uiState.isDownloading,
                        variant = StardewButtonVariant.Gold,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            when {
                                uiState.isDownloading -> "正在下载并安装…"
                                !hostState.smapiInstalled -> "一键在线下载并安装 SMAPI"
                                hasUpdate -> "一键升级至 SMAPI v${uiState.latestRelease?.version}"
                                else -> "重新下载并覆盖安装 SMAPI"
                            }
                        )
                    }

                    if (hostState.smapiInstalled) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StardewOutlinedButton(
                                onClick = onOpenSmapiLog,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("查看 SMAPI 日志", maxLines = 1)
                            }
                            StardewOutlinedButton(
                                onClick = { showUninstallConfirm = true },
                                enabled = !uiState.isDownloading,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("卸载 SMAPI 核心", maxLines = 1)
                            }
                        }
                    }

                    if (expertMode) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StardewOutlinedButton(
                                onClick = {
                                    localSmapiZipPicker.launch(
                                        arrayOf("application/zip", "application/octet-stream", "*/*")
                                    )
                                },
                                enabled = !uiState.isDownloading,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("导入本地 SMAPI 包", maxLines = 1)
                            }
                            StardewOutlinedButton(
                                onClick = { JunimoHostBridge.openEmbeddedSmapiManager(context) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("原始引擎诊断页", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Card 3: One-tap Launch
            StardewButton(
                onClick = {
                    if (hostState.isReadyToLaunch) {
                        JunimoHostBridge.launchEmbeddedGame(context)
                    } else {
                        Toast.makeText(context, "请先完成上方游戏本体与 SMAPI 核心安装", Toast.LENGTH_SHORT).show()
                    }
                },
                enabled = hostState.isReadyToLaunch && !uiState.isDownloading,
                variant = StardewButtonVariant.Action,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("▶ 启动星露谷物语（SMAPI）")
            }
        }
    }

    if (showUninstallConfirm) {
        AlertDialog(
            onDismissRequest = { showUninstallConfirm = false },
            title = { Text("卸载 SMAPI 核心？") },
            text = { Text("这只会移除 SMAPI 核心引擎，不会删除你的存档和已安装的模组。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUninstallConfirm = false
                        viewModel.uninstallSmapi()
                    }
                ) {
                    Text("确认卸载")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUninstallConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}
