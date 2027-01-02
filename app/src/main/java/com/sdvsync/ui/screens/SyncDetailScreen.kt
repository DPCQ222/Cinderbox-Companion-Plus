package com.sdvsync.ui.screens

import android.content.Intent
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.sdvsync.R
import com.sdvsync.saves.SaveDiffCache
import com.sdvsync.sync.SyncDirection
import com.sdvsync.sync.SyncResult
import com.sdvsync.ui.AppModePreferences
import com.sdvsync.ui.components.ArrowLeftData
import com.sdvsync.ui.components.PixelIconButton
import com.sdvsync.ui.components.PixelLoadingSpinner
import com.sdvsync.ui.components.PixelSyncIcon
import com.sdvsync.ui.components.SaveCard
import com.sdvsync.ui.components.StardewAdaptiveTwoPane
import com.sdvsync.ui.components.StardewButton
import com.sdvsync.ui.components.StardewButtonVariant
import com.sdvsync.ui.components.StardewCard
import com.sdvsync.ui.components.StardewDialog
import com.sdvsync.ui.components.StardewOutlinedButton
import com.sdvsync.ui.components.StardewResponsiveContainer
import com.sdvsync.ui.components.StardewTopAppBar
import com.sdvsync.ui.components.StoragePermissionDialog
import com.sdvsync.ui.components.SyncErrorCard
import com.sdvsync.ui.components.stardewHorizontalPadding
import com.sdvsync.ui.viewmodels.FarmCommandState
import com.sdvsync.ui.viewmodels.FarmCommandViewModel
import com.sdvsync.ui.viewmodels.FarmDataStatus
import com.sdvsync.ui.viewmodels.SaveEntry
import com.sdvsync.ui.viewmodels.SyncDetailViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
fun SyncDetailScreen(
    saveFolderName: String,
    hasCloud: Boolean,
    hasLocal: Boolean,
    onBack: () -> Unit,
    onBackupsClick: () -> Unit = {},
    onViewSaveClick: () -> Unit = {},
    onOpenSandbox: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: SyncDetailViewModel = koinViewModel(),
    farmCommandViewModel: FarmCommandViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsState()
    val farmCmdStates by farmCommandViewModel.statesBySave.collectAsState()
    val localOnlyMode by AppModePreferences.localOnlyMode.collectAsState()
    val sessionStore: com.sdvsync.steam.SteamSessionStore = koinInject()
    val isSteamDisabled = localOnlyMode || !sessionStore.hasSession()
    val isZh = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "zh"

    var showPullConfirm by remember { mutableStateOf(false) }
    var showPushConfirm by remember { mutableStateOf(false) }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.onSafDirectorySelected(uri)
        }
    }

    if (state.showStoragePermissionPrompt) {
        StoragePermissionDialog(
            onPermissionResult = { viewModel.onStoragePermissionResult() },
            onDismiss = { viewModel.dismissStoragePermissionPrompt() }
        )
    }

    LaunchedEffect(saveFolderName, hasLocal) {
        viewModel.loadModAssociation(saveFolderName)
        viewModel.loadDiffReport(saveFolderName)
        if (hasLocal) {
            farmCommandViewModel.loadForSaveInMap(saveFolderName)
        }
    }

    val exportContext = LocalContext.current
    val autoSyncConfigStore: com.sdvsync.autosync.AutoSyncConfigStore = koinInject()
    LaunchedEffect(state.result) {
        if (state.result is SyncResult.Success) {
            com.sdvsync.ui.audio.StardewSoundManager.play(com.sdvsync.ui.audio.StardewSfx.COIN)
            if (autoSyncConfigStore.load().launchCinderboxAfterSync) {
                com.sdvsync.cinderbox.CinderboxLauncher.launch(exportContext)
            }
        }
    }
    LaunchedEffect(state.exportFile) {
        val file = state.exportFile ?: return@LaunchedEffect
        val uri = FileProvider.getUriForFile(
            exportContext,
            "${exportContext.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        exportContext.startActivity(Intent.createChooser(shareIntent, null))
        viewModel.clearExportFile()
    }

    val cachedPair = remember(saveFolderName, state.diffReport) { SaveDiffCache.get(saveFolderName) }
    val cloudMeta = cachedPair?.first
    val localMeta = cachedPair?.second
    val displayMeta = localMeta ?: cloudMeta
    val heroSyncDirection = when (state.diffReport?.verdict) {
        com.sdvsync.saves.SaveDiffVerdict.CLOUD_AHEAD,
        com.sdvsync.saves.SaveDiffVerdict.CLOUD_ONLY -> SyncDirection.PULL
        com.sdvsync.saves.SaveDiffVerdict.LOCAL_AHEAD,
        com.sdvsync.saves.SaveDiffVerdict.LOCAL_ONLY -> SyncDirection.PUSH
        com.sdvsync.saves.SaveDiffVerdict.CONFLICT -> SyncDirection.CONFLICT
        else -> if (!hasCloud && hasLocal) SyncDirection.PUSH else SyncDirection.SKIP
    }
    val heroEntry = remember(saveFolderName, cloudMeta, localMeta, heroSyncDirection, hasCloud, hasLocal) {
        SaveEntry(
            folderName = saveFolderName,
            cloudMeta = cloudMeta,
            localMeta = localMeta,
            syncDirection = heroSyncDirection,
            statusMessage = saveFolderName,
            hasCloud = hasCloud,
            hasLocal = hasLocal
        )
    }

    val farmCmdState = farmCmdStates[saveFolderName] ?: FarmCommandState(
        saveFolderName = saveFolderName,
        status = if (hasLocal) FarmDataStatus.PARSING else FarmDataStatus.NO_SAVE
    )

    val horizontalPad = stardewHorizontalPadding()

    Scaffold(
        topBar = {
            StardewTopAppBar(
                title = displayMeta?.farmerName?.takeIf { it.isNotBlank() }
                    ?: saveFolderName.substringBefore("_"),
                navigationIcon = {
                    PixelIconButton(
                        pixelData = ArrowLeftData,
                        onClick = onBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            StardewResponsiveContainer(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = horizontalPad, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Seasonal Hero Card (continuous with Dashboard card identity)
                    SaveCard(
                        save = heroEntry,
                        onClick = { if (hasLocal) onViewSaveClick() }
                    )

                    // 2. Main workspace: Adaptive 2-pane on Tablet/PC, sleek single stack on Phone
                    StardewAdaptiveTwoPane(
                        spacing = 12.dp,
                        first = {
                            // Pane A: Live Daily Farm Briefing + Seasonal Bulletin + Pixel Sandbox
                            StardewCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    if (displayMeta != null && hasLocal) {
                                        FarmBulletinFooter(
                                            meta = displayMeta,
                                            hasLocalSave = true,
                                            farmCmdState = farmCmdState,
                                            onRetryParse = {
                                                farmCommandViewModel.loadForSaveInMap(
                                                    saveFolderName,
                                                    forceRefresh = true
                                                )
                                            },
                                            onOpenSandbox = onOpenSandbox
                                        )
                                    } else {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = if (isZh) "今日农场指挥台与像素沙盘" else "Farm Briefing & Sandbox",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = if (isZh) {
                                                    "该存档目前仅存在于 Steam 云端。先拉取到本地后，即可只读解析今日作物、机器、动物日报并打开像素农场沙盘。"
                                                } else {
                                                    "This save currently exists on Steam Cloud only. Pull it locally to inspect daily briefings and the Pixel Farm Sandbox."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        second = {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Pane B1: Archive & Backup Tools Card
                                if (hasLocal) {
                                    StardewCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = if (isZh) "农场档案与备份工具" else "Archive & Backup Tools",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )

                                            StardewButton(
                                                onClick = onViewSaveClick,
                                                modifier = Modifier.fillMaxWidth(),
                                                variant = StardewButtonVariant.Gold,
                                                enabled = !state.isSyncing
                                            ) {
                                                Text(
                                                    if (isZh) {
                                                        "查看存档档案（收集包 / 博物馆 / 制作 / 好感）"
                                                    } else {
                                                        stringResource(R.string.save_viewer_button)
                                                    }
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                StardewOutlinedButton(
                                                    onClick = onBackupsClick,
                                                    modifier = Modifier.weight(1f),
                                                    enabled = !state.isSyncing
                                                ) {
                                                    Text(stringResource(R.string.backups_view))
                                                }

                                                StardewOutlinedButton(
                                                    onClick = { viewModel.exportSave(saveFolderName) },
                                                    modifier = Modifier.weight(1f),
                                                    enabled = !state.isSyncing && !state.isExporting
                                                ) {
                                                    if (state.isExporting) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(14.dp),
                                                            strokeWidth = 2.dp
                                                        )
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(stringResource(R.string.export_exporting))
                                                    } else {
                                                        Text(
                                                            if (isZh) "导出分享" else stringResource(R.string.export_button)
                                                        )
                                                    }
                                                }
                                            }

                                            if (state.exportError != null) {
                                                Text(
                                                    stringResource(R.string.export_error, state.exportError!!),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }

                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        stringResource(R.string.health_check_title),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = if (isZh) {
                                                            "只读校验 XML 完整性与关键节点"
                                                        } else {
                                                            "Read-only XML integrity check"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                StardewOutlinedButton(
                                                    onClick = { viewModel.checkSaveHealth(saveFolderName) },
                                                    enabled = !state.isCheckingHealth && !state.isSyncing
                                                ) {
                                                    Text(stringResource(R.string.health_check_run))
                                                }
                                            }

                                            if (state.isCheckingHealth) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(14.dp),
                                                        strokeWidth = 2.dp
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        stringResource(R.string.health_check_checking),
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                            }

                                            state.healthCheck?.let { check ->
                                                if (check.valid && check.warnings.isEmpty()) {
                                                    Text(
                                                        stringResource(R.string.health_check_healthy),
                                                        color = MaterialTheme.colorScheme.primary,
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                                if (check.warnings.isNotEmpty()) {
                                                    Text(
                                                        stringResource(R.string.health_check_warnings),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.tertiary
                                                    )
                                                    check.warnings.forEach { warning ->
                                                        Text(
                                                            "• $warning",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.tertiary
                                                        )
                                                    }
                                                }
                                                if (check.errors.isNotEmpty()) {
                                                    Text(
                                                        stringResource(R.string.health_check_errors),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                    check.errors.forEach { error ->
                                                        Text(
                                                            "• $error",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.error
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Mod mismatch warning card
                                val mismatch = state.modMismatch
                                if (mismatch != null && hasLocal) {
                                    StardewCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                stringResource(R.string.mod_mismatch_title),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.tertiary
                                            )
                                            if (mismatch.missingMods.isNotEmpty()) {
                                                Text(
                                                    stringResource(R.string.mod_mismatch_missing),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                                Text(
                                                    mismatch.missingMods.joinToString(", ") { it.name },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                            if (mismatch.extraMods.isNotEmpty()) {
                                                Text(
                                                    stringResource(R.string.mod_mismatch_extra),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.tertiary
                                                )
                                                Text(
                                                    mismatch.extraMods.joinToString(", "),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.tertiary
                                                )
                                            }
                                            Text(
                                                stringResource(
                                                    R.string.mod_mismatch_last_synced,
                                                    DateUtils.getRelativeTimeSpanString(
                                                        mismatch.lastSyncTime,
                                                        System.currentTimeMillis(),
                                                        DateUtils.MINUTE_IN_MILLIS
                                                    ).toString()
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            state.modAlignMessage?.let { alignMsg ->
                                                Text(
                                                    alignMsg,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                StardewButton(
                                                    onClick = { viewModel.alignModsToSave(saveFolderName) },
                                                    variant = StardewButtonVariant.Action,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text(stringResource(R.string.mod_mismatch_align))
                                                }
                                                StardewOutlinedButton(
                                                    onClick = { viewModel.updateModAssociation(saveFolderName) },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text(stringResource(R.string.mod_mismatch_update))
                                                }
                                            }
                                        }
                                    }
                                }

                                // Pane B2: Dedicated Steam Cloud Sync Panel (auto-collapsed in Local-Only mode)
                                if (isSteamDisabled) {
                                    StardewCard(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = if (isZh) "Steam 云同步（未开启）" else "Steam Cloud Sync (Off)",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = if (isZh) {
                                                        "当前为免 Steam 纯本地模式，可随时前往菜单绑定 Steam 开启跨端同步。"
                                                    } else {
                                                        "Local-only mode active. Bind Steam in Menu anytime to enable cloud sync."
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            StardewOutlinedButton(onClick = onNavigateToSettings) {
                                                Text(if (isZh) "绑定 Steam" else "Bind")
                                            }
                                        }
                                    }
                                } else {
                                    StardewCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = if (isZh) {
                                                    "Steam 云同步 · SHA-256 校验保护"
                                                } else {
                                                    "Steam Cloud Sync · SHA-256 Protected"
                                                },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )

                                            state.diffReport?.let { diff ->
                                                SaveDiffComparisonContent(diff = diff)
                                            }

                                            if (state.isStagingMode) {
                                                Text(
                                                    stringResource(R.string.staging_push_reminder),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.tertiary
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                StardewButton(
                                                    onClick = {
                                                        if (hasLocal) {
                                                            showPullConfirm = true
                                                        } else {
                                                            viewModel.pullSave(saveFolderName)
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                    variant = StardewButtonVariant.Primary,
                                                    enabled = !state.isSyncing
                                                ) {
                                                    PixelSyncIcon(direction = SyncDirection.PULL, size = 16.dp)
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(stringResource(R.string.action_pull))
                                                }

                                                StardewButton(
                                                    onClick = {
                                                        if (hasCloud) {
                                                            showPushConfirm = true
                                                        } else {
                                                            viewModel.pushSave(saveFolderName)
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                    variant = StardewButtonVariant.Action,
                                                    enabled = !state.isSyncing
                                                ) {
                                                    PixelSyncIcon(direction = SyncDirection.PUSH, size = 16.dp)
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(stringResource(R.string.action_push))
                                                }
                                            }

                                            if (state.isSyncing) {
                                                val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                                                val pulseAlpha by infiniteTransition.animateFloat(
                                                    initialValue = 0.5f,
                                                    targetValue = 1f,
                                                    animationSpec = infiniteRepeatable(
                                                        animation = tween(800),
                                                        repeatMode = RepeatMode.Reverse
                                                    ),
                                                    label = "pulseAlpha"
                                                )
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.Center,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    PixelLoadingSpinner(modifier = Modifier.alpha(pulseAlpha))
                                                    Spacer(Modifier.width(10.dp))
                                                    Text(
                                                        state.progressMessage,
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                            }

                                            state.result?.let { result ->
                                                when (result) {
                                                    is SyncResult.Success -> {
                                                        Text(
                                                            result.message,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        if (result.warning != null) {
                                                            Text(
                                                                result.warning,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.error
                                                            )
                                                        }
                                                        if (state.isStagingMode) {
                                                            Text(
                                                                stringResource(R.string.staging_pull_reminder),
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.tertiary
                                                            )
                                                        }
                                                    }
                                                    is SyncResult.Error -> {
                                                        SyncErrorCard(
                                                            category = result.category,
                                                            rawMessage = result.message,
                                                            onRetry = { viewModel.retrySync() },
                                                            onSwitchToCinderbox = { viewModel.switchToCinderbox() },
                                                            onSelectSafFolder = { safLauncher.launch(null) },
                                                            onNavigateToSettings = onNavigateToSettings,
                                                            onForceSync = { viewModel.forceSync() },
                                                            onRunHealthCheck = {
                                                                viewModel.checkSaveHealth(saveFolderName)
                                                            }
                                                        )
                                                    }
                                                    is SyncResult.NeedsConflictResolution -> {
                                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            Text(
                                                                stringResource(R.string.sync_conflict_title),
                                                                style = MaterialTheme.typography.titleMedium,
                                                                color = MaterialTheme.colorScheme.error,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                            Text(
                                                                result.comparison.message,
                                                                style = MaterialTheme.typography.bodySmall
                                                            )
                                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                                StardewOutlinedButton(
                                                                    onClick = {
                                                                        viewModel.clearResult()
                                                                        viewModel.pullSave(saveFolderName, force = true)
                                                                    },
                                                                    modifier = Modifier.weight(1f)
                                                                ) {
                                                                    Text(stringResource(R.string.sync_keep_cloud))
                                                                }
                                                                StardewButton(
                                                                    onClick = {
                                                                        viewModel.clearResult()
                                                                        viewModel.pushSave(saveFolderName, force = true)
                                                                    },
                                                                    variant = StardewButtonVariant.Action,
                                                                    modifier = Modifier.weight(1f)
                                                                ) {
                                                                    Text(stringResource(R.string.sync_keep_local))
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    )

                    Spacer(Modifier.height(16.dp))
                }
            }
            com.sdvsync.ui.components.SyncCelebrationOverlay(
                triggerKey = state.result as? SyncResult.Success
            )
        }
    }

    if (showPullConfirm) {
        StardewDialog(
            onDismissRequest = { showPullConfirm = false },
            title = stringResource(R.string.sync_confirm_pull_title),
            text = stringResource(R.string.sync_confirm_pull_message),
            confirmButton = {
                StardewButton(onClick = {
                    showPullConfirm = false
                    viewModel.pullSave(saveFolderName)
                }) {
                    Text(stringResource(R.string.sync_confirm_continue))
                }
            },
            dismissButton = {
                StardewOutlinedButton(onClick = { showPullConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showPushConfirm) {
        StardewDialog(
            onDismissRequest = { showPushConfirm = false },
            title = stringResource(R.string.sync_confirm_push_title),
            text = stringResource(R.string.sync_confirm_push_message),
            confirmButton = {
                StardewButton(onClick = {
                    showPushConfirm = false
                    viewModel.pushSave(saveFolderName)
                }) {
                    Text(stringResource(R.string.sync_confirm_continue))
                }
            },
            dismissButton = {
                StardewOutlinedButton(onClick = { showPushConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SaveDiffComparisonContent(diff: com.sdvsync.saves.SaveDiffReport) {
    if (diff.verdict == com.sdvsync.saves.SaveDiffVerdict.UNKNOWN) return
    val isZh = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "zh"
    val verdictColor = when (diff.verdict) {
        com.sdvsync.saves.SaveDiffVerdict.IN_SYNC -> MaterialTheme.colorScheme.primary
        com.sdvsync.saves.SaveDiffVerdict.CONFLICT -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.tertiary
    }
    val verdictText = when (diff.verdict) {
        com.sdvsync.saves.SaveDiffVerdict.IN_SYNC ->
            if (isZh) "云端与本地进度一致（安全）" else "Cloud & Local are in sync"
        com.sdvsync.saves.SaveDiffVerdict.CLOUD_AHEAD ->
            if (isZh) {
                "云端进度领先 ${kotlin.math.abs(diff.dayDelta)} 天，建议拉取"
            } else {
                "Cloud is ahead by ${kotlin.math.abs(diff.dayDelta)}d — Pull recommended"
            }
        com.sdvsync.saves.SaveDiffVerdict.LOCAL_AHEAD ->
            if (isZh) {
                "本地进度领先 ${kotlin.math.abs(diff.dayDelta)} 天，建议推送"
            } else {
                "Local is ahead by ${kotlin.math.abs(diff.dayDelta)}d — Push recommended"
            }
        com.sdvsync.saves.SaveDiffVerdict.CLOUD_ONLY ->
            if (isZh) "仅云端存在此存档，可直接拉取" else "Cloud only — ready to pull"
        com.sdvsync.saves.SaveDiffVerdict.LOCAL_ONLY ->
            if (isZh) "仅本地存在此存档，可推送备份到云端" else "Local only — ready to push"
        com.sdvsync.saves.SaveDiffVerdict.CONFLICT ->
            if (isZh) {
                "同日但数据存在差异，请仔细核对后再操作"
            } else {
                "Same day with differing data — review carefully"
            }
        com.sdvsync.saves.SaveDiffVerdict.UNKNOWN -> ""
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SaveSideColumn(
                label = if (isZh) "Steam 云端" else "Steam Cloud",
                summary = diff.cloud,
                isZh = isZh,
                modifier = Modifier.weight(1f)
            )
            SaveSideColumn(
                label = if (isZh) "本机存档" else "Local Device",
                summary = diff.local,
                isZh = isZh,
                modifier = Modifier.weight(1f)
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        Text(
            text = verdictText,
            style = MaterialTheme.typography.bodySmall,
            color = verdictColor
        )
        if (diff.versionMismatch) {
            Text(
                text = if (isZh) "注意：云端与本地游戏版本号不同" else "Note: Game version differs between cloud and local",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun SaveSideColumn(
    label: String,
    summary: com.sdvsync.saves.SaveSideSummary?,
    isZh: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        if (summary == null) {
            Text(
                text = if (isZh) "暂无" else "None",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            val seasonStr = when (summary.season) {
                0 -> if (isZh) "春" else "Spr"
                1 -> if (isZh) "夏" else "Sum"
                2 -> if (isZh) "秋" else "Fall"
                3 -> if (isZh) "冬" else "Win"
                else -> "?"
            }
            val dateLine = if (isZh) {
                "第${summary.year}年 ${seasonStr}${summary.dayOfMonth}日"
            } else {
                "$seasonStr ${summary.dayOfMonth}, Yr ${summary.year}"
            }
            val hours = summary.millisecondsPlayed / 3_600_000L
            val mins = (summary.millisecondsPlayed % 3_600_000L) / 60_000L
            Text(text = dateLine, style = MaterialTheme.typography.bodySmall)
            Text(
                text = "${String.format(
                    java.util.Locale.US,
                    "%d:%02d",
                    hours,
                    mins
                )} · ${java.text.NumberFormat.getIntegerInstance().format(summary.money)}g",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (summary.gameVersion.isNotBlank()) {
                Text(
                    text = "v${summary.gameVersion}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
