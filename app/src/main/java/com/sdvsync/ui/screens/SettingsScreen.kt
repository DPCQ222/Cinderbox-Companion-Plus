package com.sdvsync.ui.screens

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings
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
import org.koin.androidx.compose.koinViewModel

@Composable
private fun strategyDisplayName(name: String): String = when (name.lowercase()) {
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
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
                    Slider(
                        value = sliderValue,
                        onValueChange = { sliderValue = it },
                        onValueChangeFinished = {
                            viewModel.setMaxBackups(sliderValue.roundToInt())
                        },
                        valueRange =
                        SaveBackupManager.MIN_MAX_BACKUPS.toFloat()..SaveBackupManager.MAX_MAX_BACKUPS.toFloat(),
                        steps = SaveBackupManager.MAX_MAX_BACKUPS - SaveBackupManager.MIN_MAX_BACKUPS - 1,
                        colors = sliderColors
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
            StardewButton(
                onClick = {
                    viewModel.logout()
                    onLogout()
                },
                variant = StardewButtonVariant.Danger
            ) {
                Text(stringResource(R.string.settings_logout))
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
