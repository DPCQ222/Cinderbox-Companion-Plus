package com.sdvsync.ui.screens

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.sdvsync.BuildConfig
import com.sdvsync.R
import com.sdvsync.autosync.AutoSyncConfig
import com.sdvsync.autosync.AutoSyncTriggerMode
import com.sdvsync.logging.AppLogger
import com.sdvsync.saves.SaveBackupManager
import com.sdvsync.ui.AppLanguage
import com.sdvsync.ui.components.ArrowLeftData
import com.sdvsync.ui.components.CinderboxMigrationDialog
import com.sdvsync.ui.components.PixelDivider
import com.sdvsync.ui.components.PixelIconButton
import com.sdvsync.ui.components.StardewButton
import com.sdvsync.ui.components.StardewButtonVariant
import com.sdvsync.ui.components.StardewCard
import com.sdvsync.ui.components.StardewOutlinedButton
import com.sdvsync.ui.components.StardewTopAppBar
import com.sdvsync.ui.components.StoragePermissionDialog
import com.sdvsync.ui.viewmodels.CinderboxMigrationViewModel
import com.sdvsync.ui.viewmodels.SettingsViewModel
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
private fun strategyDisplayName(name: String): String = when (name.lowercase()) {
    "embedded smapi storage" -> "工坊内置存储（免权限）"
    "root" -> stringResource(R.string.settings_file_access_root)
    "shizuku" -> stringResource(R.string.settings_file_access_shizuku)
    "all files" -> stringResource(R.string.settings_file_access_all_files)
    "saf" -> stringResource(R.string.settings_file_access_saf)
    "saf (staging)" -> stringResource(R.string.settings_file_access_saf_staging)
    "manual" -> stringResource(R.string.settings_file_access_manual)
    else -> name
}

@Composable
private fun SectionHeader(text: String) {
    com.sdvsync.ui.components.StardewSectionPlaque(text)
}

@Composable
private fun SettingsSectionGap() {
    Spacer(Modifier.height(16.dp))
    PixelDivider()
    Spacer(Modifier.height(16.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onSmapiLogsClick: () -> Unit = {},
    viewModel: SettingsViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsState()
    val migrationViewModel: CinderboxMigrationViewModel = koinViewModel()
    val migrationState by migrationViewModel.state.collectAsState()

    val context = LocalContext.current

    val allFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.load()
    }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.onSafDirectorySelected(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    if (migrationState.showDialog) {
        CinderboxMigrationDialog(
            state = migrationState,
            onMove = migrationViewModel::migrate,
            onLater = migrationViewModel::remindLater,
            onDontAsk = migrationViewModel::dontAskAgain,
            onDismissResult = migrationViewModel::dismissResult
        )
    }

    val sliderColors = SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primary
    )
    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
        checkedTrackColor = MaterialTheme.colorScheme.primary
    )
    val filterChipColors = FilterChipDefaults.filterChipColors(
        containerColor = Color.Transparent,
        labelColor = MaterialTheme.colorScheme.onSurface,
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
    )

    if (state.showStoragePermissionPrompt) {
        StoragePermissionDialog(
            onPermissionResult = { viewModel.onStoragePermissionResult() },
            onDismiss = { viewModel.dismissStoragePermissionPrompt() }
        )
    }

    Scaffold(
        topBar = {
            StardewTopAppBar(
                title = stringResource(R.string.settings_title),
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
        com.sdvsync.ui.components.StardewResponsiveContainer(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = com.sdvsync.ui.components.stardewHorizontalPadding(), vertical = 16.dp)
            ) {
                // Sound Effects (in-game menu feel, no BGM)
                val sfxEnabled by com.sdvsync.ui.audio.StardewSoundManager.enabled.collectAsState()
                val isZh = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "zh"
                SectionHeader(if (isZh) "星露谷交互音效" else "Stardew UI Sound Effects")
                Spacer(Modifier.height(8.dp))
                StardewCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isZh) "木牌点击与同步音效" else "Wooden Click & Sync Chime",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (isZh) {
                                    "还原星露谷木牌点击、翻页与同步金币音效（跟随媒体音量，无背景音乐）"
                                } else {
                                    "Retro wooden clicks, tab flips & sync chime (media volume, no BGM)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        com.sdvsync.ui.components.StardewSwitch(
                            checked = sfxEnabled,
                            onCheckedChange = { com.sdvsync.ui.audio.StardewSoundManager.setEnabled(it) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                val particlesEnabled by com.sdvsync.ui.components.SeasonalParticlesManager.enabled.collectAsState()
                StardewCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isZh) "四季动态像素粒子" else "Seasonal Pixel Particles",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (isZh) {
                                    "春樱花 / 夏萤火虫 / 秋落叶 / 冬雪花（切后台自动暂停，关闭后零动画开销）"
                                } else {
                                    "Spring petals, summer fireflies, fall leaves & snow (auto-pauses in background)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        com.sdvsync.ui.components.StardewSwitch(
                            checked = particlesEnabled,
                            onCheckedChange = { com.sdvsync.ui.components.SeasonalParticlesManager.setEnabled(it) }
                        )
                    }
                }
                SettingsSectionGap()

                // Language
                SectionHeader(stringResource(R.string.settings_language_title))
                Spacer(Modifier.height(8.dp))
                StardewCard {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            stringResource(R.string.settings_language_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val options = listOf(
                                AppLanguage.SYSTEM to stringResource(R.string.settings_language_system),
                                AppLanguage.ZH_CN to stringResource(R.string.settings_language_zh_cn),
                                AppLanguage.EN to stringResource(R.string.settings_language_en)
                            )
                            options.forEach { (lang, label) ->
                                com.sdvsync.ui.components.StardewChip(
                                    selected = state.appLanguage == lang,
                                    onClick = {
                                        if (state.appLanguage != lang) {
                                            viewModel.setAppLanguage(lang)
                                            (context as? Activity)?.recreate()
                                        }
                                    },
                                    label = label
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(R.string.settings_theme_title),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val themeOptions = listOf(
                                com.sdvsync.ui.theme.AppThemeMode.SYSTEM to
                                    stringResource(R.string.settings_theme_system),
                                com.sdvsync.ui.theme.AppThemeMode.LIGHT to
                                    stringResource(R.string.settings_theme_light),
                                com.sdvsync.ui.theme.AppThemeMode.DARK to
                                    stringResource(R.string.settings_theme_dark)
                            )
                            themeOptions.forEach { (mode, label) ->
                                com.sdvsync.ui.components.StardewChip(
                                    selected = state.themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    label = label
                                )
                            }
                        }
                    }
                }

                SettingsSectionGap()

                val isEmbeddedHost = com.sdvsync.runtime.JunimoHostBridge.isEmbeddedSmapiHost
                val expertMode by com.sdvsync.ui.AppModePreferences.expertMode.collectAsState()
                val useExternalInEmbedded by
                    com.sdvsync.ui.AppModePreferences.useExternalStorageInEmbedded.collectAsState()
                var showMigrationPermissionDialog by remember { mutableStateOf(false) }
                var isImportingLegacy by remember { mutableStateOf(false) }
                val importScope = rememberCoroutineScope()

                // Standard vs Expert Mode switch
                SectionHeader("使用模式")
                Spacer(Modifier.height(8.dp))
                StardewCard {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("专家模式", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    if (expertMode) {
                                        "已开启：显示高级存储/中转模式、Shizuku、CP 冲突分析与原始引擎诊断页。"
                                    } else {
                                        "当前为标准模式：自动使用免权限内置存储，界面简洁易上手。"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            com.sdvsync.ui.components.StardewSwitch(
                                checked = expertMode,
                                onCheckedChange = {
                                    com.sdvsync.ui.AppModePreferences.setExpertMode(context, it)
                                    viewModel.load()
                                }
                            )
                        }
                        if (isEmbeddedHost) {
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "一键迁移旧 Cinderbox / 外部存档与模组",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "只读复制旧目录中的存档与模组到工坊内置目录，不会修改或删除原文件。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            StardewOutlinedButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                                        !com.sdvsync.fileaccess.AllFilesAccess.isPermissionGranted()
                                    ) {
                                        showMigrationPermissionDialog = true
                                    } else {
                                        isImportingLegacy = true
                                        importScope.launch {
                                            try {
                                                val importer = com.sdvsync.runtime.LegacyCinderboxImporter
                                                val summary = importer.importLegacySavesAndMods(context)
                                                val msg = "迁移完成：导入 ${summary.importedSaves} 存档、" +
                                                    "${summary.importedMods} 模组"
                                                Toast.makeText(
                                                    context,
                                                    msg,
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                com.sdvsync.cinderbox.CinderboxLayoutEvents.notifyChanged()
                                            } catch (e: Exception) {
                                                Toast.makeText(
                                                    context,
                                                    "迁移失败：${e.message ?: "未知错误"}",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            } finally {
                                                isImportingLegacy = false
                                            }
                                        }
                                    }
                                },
                                enabled = !isImportingLegacy,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (isImportingLegacy) "正在安全复制旧文件…" else "从旧 Cinderbox 目录一键导入")
                            }
                        }
                    }
                }

                if (showMigrationPermissionDialog) {
                    com.sdvsync.ui.components.StoragePermissionDialog(
                        onPermissionResult = {
                            showMigrationPermissionDialog = false
                            if (com.sdvsync.fileaccess.AllFilesAccess.isPermissionGranted()) {
                                Toast.makeText(context, "已授权存储权限，请再次点击一键导入", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onDismiss = { showMigrationPermissionDialog = false }
                    )
                }

                if (!isEmbeddedHost || expertMode) {
                    SettingsSectionGap()

                    if (isEmbeddedHost) {
                        SectionHeader("高级存储路径（专家）")
                        Spacer(Modifier.height(8.dp))
                        StardewCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("改用外部存储 / 中转模式", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        if (useExternalInEmbedded) {
                                            "已启用外部路径：下方 Cinderbox / SAF 中转 / Shizuku 策略将真实生效。"
                                        } else {
                                            "默认关闭：直接读写工坊内置目录（免权限）。开启后可切换外部存储或中转模式。"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                com.sdvsync.ui.components.StardewSwitch(
                                    checked = useExternalInEmbedded,
                                    onCheckedChange = {
                                        com.sdvsync.ui.AppModePreferences.setUseExternalStorageInEmbedded(context, it)
                                        viewModel.load()
                                    }
                                )
                            }
                        }
                        SettingsSectionGap()
                    }

                    // Game mode
                    SectionHeader(stringResource(R.string.settings_game_mode_title))
                    Spacer(Modifier.height(8.dp))
                    StardewCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.settings_cinderbox_mode),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    if (state.cinderboxMode) {
                                        stringResource(R.string.settings_cinderbox_mode_desc)
                                    } else {
                                        stringResource(R.string.settings_cinderbox_mode_off_desc)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            com.sdvsync.ui.components.StardewSwitch(
                                checked = state.cinderboxMode,
                                onCheckedChange = { viewModel.toggleCinderboxMode(it) }
                            )
                        }
                    }

                    if (state.cinderboxMode && state.hasLegacyCinderboxFiles) {
                        Spacer(Modifier.height(12.dp))
                        StardewCard {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    stringResource(R.string.cinderbox_migrate_settings_title),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    stringResource(R.string.cinderbox_migrate_settings_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(12.dp))
                                StardewButton(
                                    onClick = migrationViewModel::showPrompt,
                                    variant = StardewButtonVariant.Gold,
                                    enabled = !migrationState.isMigrating
                                ) {
                                    Text(
                                        if (migrationState.isMigrating) {
                                            stringResource(R.string.cinderbox_migrate_running)
                                        } else {
                                            stringResource(R.string.cinderbox_migrate_move)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    SettingsSectionGap()

                    // File access mode
                    SectionHeader(stringResource(R.string.settings_file_access))
                    Spacer(Modifier.height(8.dp))
                    StardewCard {
                        Column(modifier = Modifier.padding(12.dp)) {
                            val currentModeDisplay = strategyDisplayName(state.fileAccessMode)
                            val availableModesDisplay = state.availableModes.map { strategyDisplayName(it) }
                            Text(
                                stringResource(R.string.settings_file_access_current, currentModeDisplay),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                stringResource(
                                    R.string.settings_file_access_available,
                                    availableModesDisplay.joinToString(", ")
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(Modifier.height(12.dp))
                            Text(
                                stringResource(R.string.settings_file_access_choose),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                com.sdvsync.ui.components.StardewChip(
                                    selected = state.preferredStrategy == null,
                                    onClick = { viewModel.setFileAccessMode(null) },
                                    label = stringResource(R.string.settings_file_access_auto)
                                )
                                state.availableModes.forEach { mode ->
                                    com.sdvsync.ui.components.StardewChip(
                                        selected = state.preferredStrategy.equals(mode, ignoreCase = true),
                                        onClick = { viewModel.setFileAccessMode(mode) },
                                        label = strategyDisplayName(mode)
                                    )
                                }
                            }
                        }
                    }

                    // Shizuku status
                    if (!state.hasRoot) {
                        Spacer(Modifier.height(12.dp))
                        ShizukuStatusSection(
                            installed = state.shizukuInstalled,
                            running = state.shizukuRunning,
                            permissionGranted = state.shizukuPermissionGranted,
                            onRequestPermission = { viewModel.requestShizukuPermission() },
                            onBindService = { viewModel.bindShizukuService() }
                        )
                    }

                    // All Files Access
                    if (state.allFilesEligible && !state.hasRoot) {
                        Spacer(Modifier.height(12.dp))
                        AllFilesAccessSection(
                            permissionGranted = state.allFilesPermissionGranted,
                            accessWorking = state.allFilesAccessWorking,
                            onGrantPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                        "package:${context.packageName}".toUri()
                                    )
                                    allFilesLauncher.launch(intent)
                                }
                            }
                        )
                    }

                    // SAF
                    if (state.safEligible && !state.hasRoot) {
                        Spacer(Modifier.height(12.dp))
                        SAFAccessSection(
                            configured = state.safConfigured,
                            isStaging = state.safIsStaging,
                            onSelectDirectory = { safLauncher.launch(null) },
                            onRevoke = { viewModel.clearSafAccess() }
                        )
                    }
                }

                SettingsSectionGap()

                // Backups
                SectionHeader(stringResource(R.string.settings_backups_title))
                Spacer(Modifier.height(8.dp))
                StardewCard {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            stringResource(R.string.settings_backups_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))

                        var sliderValue by remember(state.maxBackups) {
                            mutableFloatStateOf(state.maxBackups.toFloat())
                        }
                        Text(
                            stringResource(R.string.settings_backups_count, sliderValue.roundToInt()),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        com.sdvsync.ui.components.StardewSlider(
                            value = sliderValue,
                            onValueChange = {
                                sliderValue = it
                                viewModel.setMaxBackups(it.roundToInt())
                            },
                            valueRange =
                            SaveBackupManager.MIN_MAX_BACKUPS.toFloat()..SaveBackupManager.MAX_MAX_BACKUPS.toFloat()
                        )
                    }
                }

                SettingsSectionGap()

                // Auto-sync (Manual vs Auto mode switch + extensible triggers)
                SectionHeader(stringResource(R.string.settings_auto_sync_title))
                Spacer(Modifier.height(8.dp))
                StardewCard {
                    Column(modifier = Modifier.padding(12.dp)) {
                        val autoConfig = state.autoSyncConfig
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.settings_auto_sync_mode_switch),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    if (autoConfig.isEnabled) {
                                        stringResource(R.string.settings_auto_sync_mode_auto_desc)
                                    } else {
                                        stringResource(R.string.settings_auto_sync_mode_manual_desc)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            com.sdvsync.ui.components.StardewSwitch(
                                checked = autoConfig.isEnabled,
                                onCheckedChange = { viewModel.toggleAutoSync(it) }
                            )
                        }

                        if (autoConfig.isEnabled) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                stringResource(R.string.settings_auto_sync_trigger_label),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Spacer(Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                com.sdvsync.ui.components.StardewChip(
                                    selected = autoConfig.triggerMode == AutoSyncTriggerMode.PERIODIC_BACKGROUND,
                                    onClick = {
                                        viewModel.setAutoSyncTriggerMode(AutoSyncTriggerMode.PERIODIC_BACKGROUND)
                                    },
                                    label = stringResource(R.string.settings_auto_sync_trigger_periodic)
                                )
                                if (state.hasRoot) {
                                    com.sdvsync.ui.components.StardewChip(
                                        selected = autoConfig.triggerMode == AutoSyncTriggerMode.ON_GAME_CLOSE_ROOT,
                                        onClick = {
                                            viewModel.setAutoSyncTriggerMode(AutoSyncTriggerMode.ON_GAME_CLOSE_ROOT)
                                        },
                                        label = stringResource(R.string.settings_auto_sync_trigger_root)
                                    )
                                } else if (state.shizukuPermissionGranted) {
                                    com.sdvsync.ui.components.StardewChip(
                                        selected = autoConfig.triggerMode == AutoSyncTriggerMode.ON_GAME_CLOSE_SHIZUKU,
                                        onClick = {
                                            viewModel.setAutoSyncTriggerMode(AutoSyncTriggerMode.ON_GAME_CLOSE_SHIZUKU)
                                        },
                                        label = stringResource(R.string.settings_auto_sync_trigger_shizuku)
                                    )
                                }
                            }

                            if (state.localSaveNames.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    stringResource(R.string.settings_auto_sync_whitelist_label),
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Spacer(Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    com.sdvsync.ui.components.StardewChip(
                                        selected = autoConfig.whitelistedSaves.isEmpty(),
                                        onClick = { viewModel.clearAutoSyncWhitelist() },
                                        label = stringResource(R.string.settings_auto_sync_whitelist_all)
                                    )
                                    state.localSaveNames.forEach { saveName ->
                                        com.sdvsync.ui.components.StardewChip(
                                            selected = saveName in autoConfig.whitelistedSaves,
                                            onClick = { viewModel.toggleAutoSyncSaveWhitelist(saveName) },
                                            label = saveName.substringBefore("_")
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.settings_auto_sync_cloud_newer_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (autoConfig.triggerMode == AutoSyncTriggerMode.PERIODIC_BACKGROUND) {
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    stringResource(R.string.settings_auto_sync_interval_label),
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Spacer(Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AutoSyncConfig.SUPPORTED_INTERVALS_MINUTES.forEach { mins ->
                                        com.sdvsync.ui.components.StardewChip(
                                            selected = autoConfig.intervalMinutes == mins,
                                            onClick = { viewModel.setAutoSyncIntervalMinutes(mins) },
                                            label = stringResource(R.string.settings_auto_sync_interval_min, mins)
                                        )
                                    }
                                }

                                Spacer(Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        stringResource(R.string.settings_auto_sync_wifi_only),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    com.sdvsync.ui.components.StardewSwitch(
                                        checked = autoConfig.wifiOnly,
                                        onCheckedChange = { viewModel.setAutoSyncWifiOnly(it) }
                                    )
                                }
                            }
                        }

                        if (com.sdvsync.cinderbox.CinderboxLauncher.isInstalled(context)) {
                            Spacer(Modifier.height(12.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        stringResource(R.string.settings_launch_after_sync_title),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        stringResource(R.string.settings_launch_after_sync_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                com.sdvsync.ui.components.StardewSwitch(
                                    checked = autoConfig.launchCinderboxAfterSync,
                                    onCheckedChange = { viewModel.setLaunchCinderboxAfterSync(it) }
                                )
                            }
                        }
                    }
                }

                SettingsSectionGap()

                // Mods - Nexus API Key
                NexusApiKeySection(
                    hasKey = state.hasNexusApiKey,
                    maskedKey = state.nexusApiKeyMasked,
                    isValidating = state.isValidatingApiKey,
                    errorRes = state.apiKeyErrorRes,
                    onSaveKey = { viewModel.validateAndSaveApiKey(it) },
                    onRemoveKey = { viewModel.removeNexusApiKey() },
                    onClearError = { viewModel.clearApiKeyError() }
                )

                SettingsSectionGap()

                // Account
                SectionHeader(stringResource(R.string.settings_steam_account))
                Spacer(Modifier.height(8.dp))
                val isLocalOnly by com.sdvsync.ui.AppModePreferences.localOnlyMode.collectAsState()
                if (isLocalOnly) {
                    StardewCard {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "当前为免 Steam 本地模式",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "所有本地存档、像素沙盘、图鉴与模组均可离线使用。如需与 PC 跨端云同步，可随时登录 Steam。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            StardewButton(
                                onClick = {
                                    com.sdvsync.ui.AppModePreferences.setLocalOnlyMode(context, false)
                                    onLogout()
                                },
                                variant = StardewButtonVariant.Gold,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("登录 Steam 开启云存档同步")
                            }
                        }
                    }
                } else {
                    StardewButton(
                        onClick = {
                            com.sdvsync.ui.AppModePreferences.setLocalOnlyMode(context, false)
                            viewModel.logout()
                            onLogout()
                        },
                        variant = StardewButtonVariant.Danger
                    ) {
                        Text(stringResource(R.string.settings_logout))
                    }
                }

                SettingsSectionGap()

                // About
                SectionHeader(stringResource(R.string.settings_about_title))
                Spacer(Modifier.height(8.dp))
                StardewCard {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            stringResource(R.string.settings_about, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            stringResource(R.string.settings_about_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Cinderbox version
                        val cinderboxVer = state.installedCinderboxVersion
                        if (cinderboxVer != null) {
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.settings_cinderbox_version, cinderboxVer),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val latestCinderbox = state.latestCinderboxVersion
                                if (state.cinderboxUpdateAvailable && latestCinderbox != null) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        stringResource(R.string.github_update_available_short, latestCinderbox),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        // SMAPI version
                        val smapiVer = state.installedSmapiVersion
                        if (smapiVer != null) {
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.settings_smapi_version, smapiVer),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val latestSmapi = state.latestSmapiVersion
                                if (state.smapiUpdateAvailable && latestSmapi != null) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        stringResource(R.string.github_update_available_short, latestSmapi),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.settings_update_check_title),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    stringResource(R.string.settings_update_check_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            com.sdvsync.ui.components.StardewSwitch(
                                checked = state.updateCheckEnabled,
                                onCheckedChange = { viewModel.toggleUpdateCheck(it) }
                            )
                        }
                    }
                }

                SettingsSectionGap()

                // Diagnostics
                SectionHeader(stringResource(R.string.settings_diagnostics_title))
                Spacer(Modifier.height(8.dp))
                StardewCard {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            stringResource(R.string.settings_share_logs_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StardewOutlinedButton(onClick = { AppLogger.shareLogs(context) }) {
                                Text(stringResource(R.string.settings_share_logs))
                            }
                            StardewOutlinedButton(onClick = onSmapiLogsClick) {
                                Text(stringResource(R.string.smapi_log_open_viewer))
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.settings_cache_title),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    if (state.cacheClearedNotice) {
                                        stringResource(R.string.settings_cache_cleared, state.cacheSizeFormatted)
                                    } else {
                                        stringResource(R.string.settings_cache_size, state.cacheSizeFormatted)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            StardewOutlinedButton(
                                onClick = { viewModel.clearCache() },
                                enabled = !state.isClearingCache
                            ) {
                                Text(stringResource(R.string.settings_clear_cache))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SAFAccessSection(
    configured: Boolean,
    isStaging: Boolean,
    onSelectDirectory: () -> Unit,
    onRevoke: () -> Unit
) {
    StardewCard {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.settings_saf_title),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))

            if (configured) {
                Text(
                    if (isStaging) {
                        stringResource(R.string.settings_saf_staging_configured)
                    } else {
                        stringResource(R.string.settings_saf_configured)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Spacer(Modifier.height(8.dp))
                StardewOutlinedButton(onClick = onRevoke) {
                    Text(stringResource(R.string.settings_saf_revoke))
                }
            } else {
                Text(
                    stringResource(R.string.settings_saf_instructions),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.settings_saf_staging_instructions),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                StardewOutlinedButton(onClick = onSelectDirectory) {
                    Text(stringResource(R.string.settings_saf_select))
                }
            }
        }
    }
}

@Composable
private fun ShizukuStatusSection(
    installed: Boolean,
    running: Boolean,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    onBindService: () -> Unit
) {
    StardewCard {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.settings_shizuku_title),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))

            when {
                !installed -> {
                    Text(
                        stringResource(R.string.settings_shizuku_not_installed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                !running -> {
                    Text(
                        stringResource(R.string.settings_shizuku_not_running),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                !permissionGranted -> {
                    Text(
                        stringResource(R.string.settings_shizuku_grant_prompt),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    StardewOutlinedButton(onClick = onRequestPermission) {
                        Text(stringResource(R.string.settings_shizuku_grant_permission))
                    }
                }
                else -> {
                    Text(
                        stringResource(R.string.settings_shizuku_ready),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.height(8.dp))
                    StardewOutlinedButton(onClick = onBindService) {
                        Text(stringResource(R.string.settings_shizuku_connect))
                    }
                }
            }
        }
    }
}

@Composable
private fun NexusApiKeySection(
    hasKey: Boolean,
    maskedKey: String?,
    isValidating: Boolean,
    errorRes: Int?,
    onSaveKey: (String) -> Unit,
    onRemoveKey: () -> Unit,
    onClearError: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    var showChangeDialog by remember { mutableStateOf(false) }
    var keyInput by remember { mutableStateOf("") }

    SectionHeader(stringResource(R.string.settings_mods_title))
    Spacer(Modifier.height(8.dp))
    StardewCard {
        Column(modifier = Modifier.padding(12.dp)) {
            if (hasKey) {
                Text(
                    stringResource(R.string.settings_nexus_key_configured),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (maskedKey != null) {
                    Text(
                        maskedKey,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isValidating) {
                    Spacer(Modifier.height(8.dp))
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                }
                errorRes?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StardewOutlinedButton(
                        onClick = {
                            keyInput = ""
                            onClearError()
                            showChangeDialog = true
                        },
                        enabled = !isValidating
                    ) {
                        Text(stringResource(R.string.settings_nexus_key_change))
                    }
                    StardewButton(
                        onClick = onRemoveKey,
                        variant = StardewButtonVariant.Danger,
                        enabled = !isValidating
                    ) {
                        Text(stringResource(R.string.settings_nexus_key_remove))
                    }
                }
            } else {
                Text(
                    stringResource(R.string.mods_api_key_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                com.sdvsync.ui.components.StardewTextField(
                    value = keyInput,
                    onValueChange = {
                        keyInput = it
                        onClearError()
                    },
                    label = stringResource(R.string.mods_api_key_hint),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    isError = errorRes != null,
                    supportingText = errorRes?.let { stringResource(it) }
                )
                Spacer(Modifier.height(8.dp))
                StardewButton(
                    onClick = { onSaveKey(keyInput) },
                    variant = StardewButtonVariant.Action,
                    enabled = keyInput.isNotBlank() && !isValidating
                ) {
                    if (isValidating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(stringResource(R.string.mods_api_key_save))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.mods_api_key_get),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable {
                        uriHandler.openUri("https://www.nexusmods.com/users/myaccount?tab=api+access")
                    }
                )
            }
        }
    }

    if (showChangeDialog) {
        com.sdvsync.ui.components.StardewModalDialog(
            onDismissRequest = { showChangeDialog = false },
            title = stringResource(R.string.settings_nexus_key_change_title),
            confirmButton = {
                StardewButton(
                    onClick = {
                        onSaveKey(keyInput)
                        showChangeDialog = false
                    },
                    variant = StardewButtonVariant.Action,
                    enabled = keyInput.isNotBlank() && !isValidating
                ) {
                    if (isValidating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(stringResource(R.string.mods_api_key_save))
                    }
                }
            },
            dismissButton = {
                StardewOutlinedButton(onClick = { showChangeDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        ) {
            com.sdvsync.ui.components.StardewTextField(
                value = keyInput,
                onValueChange = {
                    keyInput = it
                    onClearError()
                },
                label = stringResource(R.string.mods_api_key_hint),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                isError = errorRes != null,
                supportingText = errorRes?.let { stringResource(it) }
            )
        }
    }
}

@Composable
private fun AllFilesAccessSection(permissionGranted: Boolean, accessWorking: Boolean, onGrantPermission: () -> Unit) {
    StardewCard {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.settings_all_files_title),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))

            when {
                accessWorking -> {
                    Text(
                        stringResource(R.string.settings_all_files_granted),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                permissionGranted -> {
                    Text(
                        stringResource(R.string.settings_all_files_no_access),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                else -> {
                    Text(
                        stringResource(R.string.settings_all_files_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    StardewOutlinedButton(onClick = onGrantPermission) {
                        Text(stringResource(R.string.settings_all_files_grant))
                    }
                }
            }
        }
    }
}
