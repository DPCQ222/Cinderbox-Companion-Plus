package com.sdvsync.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sdvsync.R
import com.sdvsync.cinderbox.CinderboxLauncher
import com.sdvsync.saves.SaveMetadata
import com.sdvsync.saves.StardewNpcCatalog
import com.sdvsync.ui.animation.StaggeredAnimatedItem
import com.sdvsync.ui.components.ClockData
import com.sdvsync.ui.components.EmptyState
import com.sdvsync.ui.components.ImportData
import com.sdvsync.ui.components.OfficialItemSprite
import com.sdvsync.ui.components.OfficialNpcPortrait
import com.sdvsync.ui.components.PixelIconButton
import com.sdvsync.ui.components.PlayData
import com.sdvsync.ui.components.RefreshData
import com.sdvsync.ui.components.SaveCard
import com.sdvsync.ui.components.StardewButton
import com.sdvsync.ui.components.StardewButtonVariant
import com.sdvsync.ui.components.StardewCard
import com.sdvsync.ui.components.StardewDialog
import com.sdvsync.ui.components.StardewLoadingPlaque
import com.sdvsync.ui.components.StardewOutlinedButton
import com.sdvsync.ui.components.StardewResponsiveContainer
import com.sdvsync.ui.components.StardewTopAppBar
import com.sdvsync.ui.components.StardewWindowSizeClass
import com.sdvsync.ui.components.pixelBorderThin
import com.sdvsync.ui.components.rememberStardewWindowSizeClass
import com.sdvsync.ui.components.stardewHorizontalPadding
import com.sdvsync.ui.viewmodels.DashboardViewModel
import com.sdvsync.ui.viewmodels.FarmCommandState
import com.sdvsync.ui.viewmodels.FarmCommandViewModel
import com.sdvsync.ui.viewmodels.FarmDataStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onSaveClick: (String, Boolean, Boolean) -> Unit,
    onSyncLogClick: () -> Unit = {},
    onOpenSandbox: (String) -> Unit = {},
    onOpenSmapiEngine: () -> Unit = {},
    onOpenSmapiLog: () -> Unit = {},
    viewModel: DashboardViewModel = koinViewModel(),
    farmCommandViewModel: FarmCommandViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsState()
    val toastContext = LocalContext.current

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.previewImport(uri)
        }
    }

    // Show import result as toast
    LaunchedEffect(state.importResult) {
        val result = state.importResult ?: return@LaunchedEffect
        Toast.makeText(toastContext, result, Toast.LENGTH_LONG).show()
        viewModel.clearImportResult()
    }

    // Handle pending .sdvsync import from intent
    LaunchedEffect(Unit) {
        val activity = toastContext as? com.sdvsync.MainActivity
        val pendingUri = activity?.consumePendingImportUri()
        if (pendingUri != null) {
            viewModel.previewImport(pendingUri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refresh()
    }

    LaunchedEffect(state.saves) {
        val primaryEntry = state.saves.firstOrNull()
        val primaryMeta = primaryEntry?.let { it.localMeta ?: it.cloudMeta }
        if (primaryMeta != null) {
            com.sdvsync.ui.theme.SeasonThemeHolder.updateFromSaveSeason(primaryMeta.season.toString())
        }
    }

    // Import preview dialog
    state.importPreview?.let { manifest ->
        val seasonName = when (manifest.save.season) {
            0 -> stringResource(R.string.save_season_spring)
            1 -> stringResource(R.string.save_season_summer)
            2 -> stringResource(R.string.save_season_fall)
            3 -> stringResource(R.string.save_season_winter)
            else -> stringResource(R.string.save_season_unknown)
        }
        StardewDialog(
            onDismissRequest = { viewModel.dismissImportPreview() },
            title = stringResource(R.string.import_preview_title),
            text = buildString {
                appendLine(stringResource(R.string.import_preview_farmer, manifest.save.farmerName))
                appendLine(stringResource(R.string.import_preview_farm, manifest.save.farmName))
                appendLine(
                    stringResource(
                        R.string.import_preview_date,
                        seasonName,
                        manifest.save.dayOfMonth,
                        manifest.save.year
                    )
                )
                if (manifest.mods.isNotEmpty()) {
                    appendLine()
                    appendLine(stringResource(R.string.import_preview_mods, manifest.mods.size))
                }
            },
            confirmButton = {
                StardewButton(
                    onClick = { viewModel.confirmImport() },
                    variant = StardewButtonVariant.Action
                ) {
                    Text(stringResource(R.string.import_confirm))
                }
            },
            dismissButton = {
                StardewOutlinedButton(onClick = { viewModel.dismissImportPreview() }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    val isZh = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "zh"
    val hostState by com.sdvsync.runtime.JunimoHostBridge.hostState.collectAsState()
    var launchPrecheckMessage by remember { mutableStateOf<String?>(null) }
    var crashLogAlertCount by remember { mutableStateOf(0) }
    var dismissedCrashStamp by remember { mutableStateOf(0L) }
    val smapiLogService: com.sdvsync.cinderbox.SmapiLogService = org.koin.compose.koinInject()

    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (hostState.isEmbeddedHost) {
            com.sdvsync.runtime.JunimoHostBridge.refreshHostState(toastContext)
        }
        onPauseOrDispose {}
    }

    LaunchedEffect(state.saves.size, hostState.smapiInstalled) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val logFile = smapiLogService.findLogFile()
            if (logFile != null && logFile.lastModified() > dismissedCrashStamp) {
                val isCrash = logFile.name.contains("crash", ignoreCase = true)
                val errCount = try {
                    logFile.useLines { seq ->
                        seq.count { it.contains(" ERROR ") }
                    }
                } catch (_: Exception) {
                    0
                }
                if (isCrash || errCount > 0) {
                    crashLogAlertCount = errCount.coerceAtLeast(1)
                }
            }
        }
    }

    launchPrecheckMessage?.let { msg ->
        StardewDialog(
            onDismissRequest = { launchPrecheckMessage = null },
            title = "启动前检查",
            text = msg,
            confirmButton = {
                StardewButton(
                    onClick = {
                        launchPrecheckMessage = null
                        onOpenSmapiEngine()
                    },
                    variant = StardewButtonVariant.Gold
                ) {
                    Text("前往 SMAPI 引擎中心")
                }
            },
            dismissButton = {
                StardewOutlinedButton(onClick = { launchPrecheckMessage = null }) {
                    Text("稍后再说")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            StardewTopAppBar(
                title = if (isZh) "我的农场" else "My Farm",
                actions = {
                    val canLaunchCinderbox = remember(toastContext, hostState.isEmbeddedHost) {
                        CinderboxLauncher.isInstalled(toastContext)
                    }
                    if (canLaunchCinderbox) {
                        PixelIconButton(
                            pixelData = PlayData,
                            onClick = {
                                if (hostState.isEmbeddedHost) {
                                    when (val check = com.sdvsync.runtime.JunimoHostBridge.precheckLaunch()) {
                                        is com.sdvsync.runtime.LaunchPrecheckResult.Ready ->
                                            CinderboxLauncher.launch(toastContext)
                                        is com.sdvsync.runtime.LaunchPrecheckResult.GameMissing ->
                                            launchPrecheckMessage = "未检测到正版《星露谷物语》，请先在引擎中心安装游戏本体。"
                                        is com.sdvsync.runtime.LaunchPrecheckResult.GameVersionTooOld ->
                                            launchPrecheckMessage =
                                                "当前游戏版本 v${check.currentVersion} 过低（需 ${check.minVersion}+），请前往引擎中心更新。"
                                        is com.sdvsync.runtime.LaunchPrecheckResult.SmapiMissing ->
                                            launchPrecheckMessage = "尚未安装 SMAPI 核心引擎，前往引擎中心可一键在线下载并安装。"
                                        is com.sdvsync.runtime.LaunchPrecheckResult.SmapiOutdated ->
                                            launchPrecheckMessage =
                                                "当前 SMAPI 版本（v${check.currentVersion}）过旧，前往引擎中心可一键升级。"
                                        else -> CinderboxLauncher.launch(toastContext)
                                    }
                                } else {
                                    CinderboxLauncher.launch(toastContext)
                                }
                            },
                            contentDescription = stringResource(R.string.launch_cinderbox)
                        )
                    }
                    PixelIconButton(
                        pixelData = ImportData,
                        onClick = {
                            importLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                        },
                        contentDescription = stringResource(R.string.import_button)
                    )
                    PixelIconButton(
                        pixelData = RefreshData,
                        onClick = { viewModel.refresh(isUserRefresh = true) },
                        contentDescription = stringResource(R.string.action_refresh)
                    )
                    PixelIconButton(
                        pixelData = ClockData,
                        onClick = onSyncLogClick,
                        contentDescription = stringResource(R.string.sync_log_title)
                    )
                }
            )
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refresh(isUserRefresh = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                state.isLoading && state.saves.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        StardewLoadingPlaque(
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
                state.error != null -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                state.error!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(Modifier.height(16.dp))
                            StardewButton(onClick = { viewModel.refresh() }) {
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                    }
                }
                state.saves.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        EmptyState(
                            title = stringResource(R.string.dashboard_no_saves),
                            subtitle = "Pull to refresh or check your save files",
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                        )
                    }
                }
                else -> {
                    val windowSizeClass = rememberStardewWindowSizeClass()
                    val horizontalPad = stardewHorizontalPadding()
                    val useTwoColumns = windowSizeClass != StardewWindowSizeClass.COMPACT
                    StardewResponsiveContainer(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (hostState.isEmbeddedHost && !hostState.isReadyToLaunch) {
                                item(key = "onboarding_readiness") {
                                    StardewCard {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "快速上手 · 启动准备",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            val step1 = if (hostState.gameInstalled && hostState.gameSupported) {
                                                "✓ ① 正版星露谷已就绪（v${hostState.gameVersion}）"
                                            } else {
                                                "○ ① 需要安装/更新正版《星露谷物语》（1.6.15.2+）"
                                            }
                                            val step2 = if (hostState.smapiInstalled && hostState.smapiSupported) {
                                                "✓ ② SMAPI 核心已就绪（v${hostState.smapiVersion}）"
                                            } else {
                                                "○ ② 一键在线安装 SMAPI 核心引擎"
                                            }
                                            Text(step1, style = MaterialTheme.typography.bodySmall)
                                            Text(step2, style = MaterialTheme.typography.bodySmall)
                                            Spacer(Modifier.height(8.dp))
                                            StardewButton(
                                                onClick = onOpenSmapiEngine,
                                                variant = StardewButtonVariant.Gold,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text("打开 SMAPI 引擎中心一键配置")
                                            }
                                        }
                                    }
                                }
                            }
                            if (crashLogAlertCount > 0) {
                                item(key = "smapi_crash_alert") {
                                    StardewCard {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "检测到上次游戏日志存在 $crashLogAlertCount 处报错",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "可一键查看报错模组并快速禁用排查闪退。",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                StardewButton(
                                                    onClick = {
                                                        dismissedCrashStamp = System.currentTimeMillis()
                                                        crashLogAlertCount = 0
                                                        onOpenSmapiLog()
                                                    },
                                                    variant = StardewButtonVariant.Gold,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("查看报错模组")
                                                }
                                                StardewOutlinedButton(
                                                    onClick = {
                                                        dismissedCrashStamp = System.currentTimeMillis()
                                                        crashLogAlertCount = 0
                                                    }
                                                ) {
                                                    Text("忽略")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (state.isStagingMode) {
                                item {
                                    StardewCard {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                stringResource(R.string.staging_mode_title),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.tertiary
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                stringResource(R.string.staging_mode_description),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                            if (useTwoColumns) {
                                val rows = state.saves.chunked(2)
                                itemsIndexed(
                                    rows,
                                    key = { _, pair -> pair.joinToString("|") { it.folderName } }
                                ) { rowIdx, pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        pair.forEachIndexed { colIdx, save ->
                                            Box(modifier = Modifier.weight(1f)) {
                                                StaggeredAnimatedItem(index = rowIdx * 2 + colIdx) {
                                                    SaveCard(
                                                        save = save,
                                                        onClick = {
                                                            onSaveClick(save.folderName, save.hasCloud, save.hasLocal)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        if (pair.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            } else {
                                itemsIndexed(state.saves, key = { _, s -> s.folderName }) { index, save ->
                                    StaggeredAnimatedItem(index = index) {
                                        SaveCard(
                                            save = save,
                                            onClick = {
                                                onSaveClick(save.folderName, save.hasCloud, save.hasLocal)
                                            }
                                        )
                                    }
                                }
                            }
                            item(key = "save_card_tip") {
                                Text(
                                    text = if (isZh) {
                                        "轻点任意存档卡片，即可查看今日农场日报、当季公告、像素沙盘与云同步"
                                    } else {
                                        "Tap any save card to view its daily briefing, seasonal bulletin, sandbox & sync"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FarmBulletinFooter(
    meta: SaveMetadata,
    hasLocalSave: Boolean,
    farmCmdState: FarmCommandState,
    onRetryParse: () -> Unit,
    onOpenSandbox: () -> Unit
) {
    val isZh = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "zh"
    var expanded by remember { mutableStateOf(false) }

    val timeLabel = remember(farmCmdState.lastParsedAtMs) {
        farmCmdState.lastParsedAtMs?.let {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it))
        }
    }
    val statusText = when {
        !hasLocalSave || farmCmdState.status == FarmDataStatus.NO_SAVE ->
            if (isZh) "尚未导入本地存档" else "No local save imported"
        farmCmdState.status == FarmDataStatus.PARSING ->
            if (isZh) "正在只读解析农场…" else "Parsing farm read-only…"
        farmCmdState.status == FarmDataStatus.UPDATED ->
            if (isZh) "已更新 ${timeLabel.orEmpty()}" else "Updated ${timeLabel.orEmpty()}"
        farmCmdState.status == FarmDataStatus.CACHED ->
            if (isZh) "使用缓存 ${timeLabel.orEmpty()}" else "Using cache ${timeLabel.orEmpty()}"
        farmCmdState.status == FarmDataStatus.ERROR ->
            if (isZh) "解析失败" else "Parse failed"
        else -> ""
    }

    val upcoming = remember(meta.season, meta.dayOfMonth) {
        StardewNpcCatalog.upcomingBirthdays(meta.season, meta.dayOfMonth, withinDays = 7)
    }
    val remainingDays = (29 - meta.dayOfMonth).coerceIn(1, 28)
    val seasonName = when (meta.season) {
        0 -> if (isZh) "春季" else "Spring"
        1 -> if (isZh) "夏季" else "Summer"
        2 -> if (isZh) "秋季" else "Fall"
        3 -> if (isZh) "冬季" else "Winter"
        else -> ""
    }

    val firstEntry = upcoming.firstOrNull()
    val summaryText = if (firstEntry != null) {
        val (firstNpc, daysUntil) = firstEntry
        val npcLabel = if (isZh) firstNpc.nameZh else firstNpc.npcId
        val whenLabel = when (daysUntil) {
            0 -> if (isZh) "今天" else "Today"
            1 -> if (isZh) "明天" else "Tomorrow"
            else -> if (isZh) "${daysUntil}天后" else "In ${daysUntil}d"
        }
        if (isZh) {
            "$whenLabel $npcLabel 生日 · $seasonName 剩 $remainingDays 天"
        } else {
            "$npcLabel's birthday $whenLabel · ${remainingDays}d left"
        }
    } else {
        if (isZh) {
            "未来 7 天无生日 · $seasonName 剩 $remainingDays 天"
        } else {
            "No birthdays in 7d · ${remainingDays}d left in $seasonName"
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        com.sdvsync.ui.components.PixelDivider()

        // Live Daily Farm Briefing section
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isZh) "今日农场日报" else "Daily Farm Briefing",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (farmCmdState.status) {
                            FarmDataStatus.ERROR -> MaterialTheme.colorScheme.error
                            FarmDataStatus.CACHED -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    if (farmCmdState.status == FarmDataStatus.ERROR || farmCmdState.status == FarmDataStatus.CACHED) {
                        Text(
                            text = if (isZh) "重试" else "Retry",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(onClick = onRetryParse)
                        )
                    }
                }
            }

            farmCmdState.snapshot?.let { snap ->
                val b = snap.briefing
                val totalReadyCrops = b.farmReadyCrops + b.greenhouseReadyCrops
                val cropSummary = buildString {
                    if (isZh) {
                        append("成熟 $totalReadyCrops")
                        if (b.deadCrops > 0) append(" · 枯萎 ${b.deadCrops}")
                        if (b.unknownCrops > 0) append(" · 未知 ${b.unknownCrops}")
                    } else {
                        append("Ready $totalReadyCrops")
                        if (b.deadCrops > 0) append(" · Dead ${b.deadCrops}")
                        if (b.unknownCrops > 0) append(" · Unk ${b.unknownCrops}")
                    }
                }
                val machineSummary = if (isZh) {
                    "就绪 ${b.readyMachines} · 制作 ${b.workingMachines}"
                } else {
                    "Ready ${b.readyMachines} · Active ${b.workingMachines}"
                }
                val animalSummary = if (isZh) {
                    if (b.totalAnimals == 0) "暂无动物" else "未摸 ${b.unpettedAnimals.size}/${b.totalAnimals}"
                } else {
                    if (b.totalAnimals == 0) "No animals" else "Unpet ${b.unpettedAnimals.size}/${b.totalAnimals}"
                }
                val weatherSummary = if (isZh) {
                    "明日 ${b.tomorrowWeather.nameZh}"
                } else {
                    "Tmrw: ${b.tomorrowWeather.nameEn}"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BriefingMiniStat(
                        label = if (isZh) "作物" else "Crops",
                        value = cropSummary,
                        modifier = Modifier.weight(1f)
                    )
                    BriefingMiniStat(
                        label = if (isZh) "机器" else "Machines",
                        value = machineSummary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BriefingMiniStat(
                        label = if (isZh) "动物" else "Animals",
                        value = animalSummary,
                        modifier = Modifier.weight(1f)
                    )
                    BriefingMiniStat(
                        label = if (isZh) "天气" else "Weather",
                        value = weatherSummary,
                        modifier = Modifier.weight(1f)
                    )
                }

                StardewButton(
                    onClick = onOpenSandbox,
                    variant = StardewButtonVariant.Gold,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isZh) "打开像素农场沙盘" else "Open Pixel Farm Sandbox")
                }
            }

            if (farmCmdState.status == FarmDataStatus.ERROR && farmCmdState.errorMessage != null) {
                Text(
                    text = farmCmdState.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        com.sdvsync.ui.components.PixelDivider()

        // Collapsible Seasonal Birthday Bulletin
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    com.sdvsync.ui.audio.StardewSoundManager.play(com.sdvsync.ui.audio.StardewSfx.TAB)
                    expanded = !expanded
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (firstEntry != null) {
                    OfficialNpcPortrait(npcName = firstEntry.first.npcId, size = 34.dp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isZh) "当季公告栏" else "Seasonal Bulletin",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (firstEntry != null && !expanded) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        firstEntry.first.lovedGiftIds.take(3).forEach { giftId ->
                            OfficialItemSprite(itemId = giftId, size = 20.dp)
                        }
                    }
                }
                Text(
                    text = if (expanded) "▲" else "▼",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    if (upcoming.isEmpty()) {
                        Text(
                            text = if (isZh) {
                                "接下来一周没有村民过生日，可以专注种田、下矿或钓鱼！"
                            } else {
                                "No villager birthdays this week — great time for farming, mining, or fishing!"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = if (isZh) "未来 7 天生日与最爱礼物" else "Birthdays & Loved Gifts (Next 7 Days)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        upcoming.forEach { (npc, daysUntil) ->
                            val dayTag = when (daysUntil) {
                                0 -> if (isZh) "今天!" else "Today!"
                                1 -> if (isZh) "明天" else "Tomorrow"
                                else -> if (isZh) "${daysUntil}天后" else "In ${daysUntil}d"
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OfficialNpcPortrait(npcName = npc.npcId, size = 34.dp)
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isZh) "${npc.nameZh} · $dayTag" else "${npc.npcId} · $dayTag",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    npc.lovedGiftIds.take(4).forEach { giftId ->
                                        OfficialItemSprite(itemId = giftId, size = 22.dp)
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

@Composable
private fun BriefingMiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .pixelBorderThin()
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}
