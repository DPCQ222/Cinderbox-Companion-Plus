package com.sdvsync.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.sdvsync.R
import com.sdvsync.cinderbox.CinderboxLauncher
import com.sdvsync.mods.ModNexusResolver
import com.sdvsync.mods.models.ModProfile
import com.sdvsync.ui.animation.StaggeredAnimatedItem
import com.sdvsync.ui.components.EmptyState
import com.sdvsync.ui.components.FolderData
import com.sdvsync.ui.components.ModCard
import com.sdvsync.ui.components.PixelIconButton
import com.sdvsync.ui.components.PlayData
import com.sdvsync.ui.components.RefreshData
import com.sdvsync.ui.components.SearchData
import com.sdvsync.ui.components.StardewButton
import com.sdvsync.ui.components.StardewButtonVariant
import com.sdvsync.ui.components.StardewCard
import com.sdvsync.ui.components.StardewDialog
import com.sdvsync.ui.components.StardewLoadingPlaque
import com.sdvsync.ui.components.StardewOutlinedButton
import com.sdvsync.ui.components.StardewTopAppBar
import com.sdvsync.ui.components.UpdateBanner
import com.sdvsync.ui.components.pixelBorder
import com.sdvsync.ui.viewmodels.ModFilter
import com.sdvsync.ui.viewmodels.ModManagerViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModManagerScreen(
    onBrowseClick: () -> Unit = {},
    onModClick: (String) -> Unit = {},
    onOpenNexusMod: (String) -> Unit = {},
    onGameDownloadClick: () -> Unit = {},
    onSmapiLogClick: () -> Unit = {},
    onOpenSmapiEngine: () -> Unit = {},
    hasDownloadUpdates: Boolean = false,
    viewModel: ModManagerViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nexusResolver: ModNexusResolver = koinInject()

    // File picker for zip import
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importFromUri(uri)
        }
    }

    // File picker for profile bundle import (.sdvmods.json)
    val importProfileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importProfileBundleFromUri(uri)
        }
    }

    // Show import result toast
    LaunchedEffect(state.importMessage) {
        state.importMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearImportMessage()
        }
    }

    // Show profile message toast
    LaunchedEffect(state.profileMessage) {
        state.profileMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearProfileMessage()
        }
    }

    // Profile & batch dialogs state
    var showSaveProfileDialog by remember { mutableStateOf(false) }
    var showApplyProfileConfirm by remember { mutableStateOf<ModProfile?>(null) }
    var showDeleteProfileConfirm by remember { mutableStateOf<String?>(null) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    val archiveMimeTypes = remember {
        arrayOf(
            "application/zip",
            "application/x-zip-compressed",
            "application/x-7z-compressed",
            "application/vnd.rar",
            "application/x-rar-compressed",
            "application/octet-stream"
        )
    }

    Scaffold(
        topBar = {
            StardewTopAppBar(
                title = stringResource(R.string.mods_title),
                actions = {
                    val canLaunchCinderbox = remember(context) {
                        CinderboxLauncher.isInstalled(context)
                    }
                    if (canLaunchCinderbox) {
                        PixelIconButton(
                            pixelData = PlayData,
                            onClick = {
                                if (com.sdvsync.runtime.JunimoHostBridge.isEmbeddedSmapiHost &&
                                    com.sdvsync.runtime.JunimoHostBridge.precheckLaunch() !is
                                        com.sdvsync.runtime.LaunchPrecheckResult.Ready
                                ) {
                                    onOpenSmapiEngine()
                                } else {
                                    CinderboxLauncher.launch(context)
                                }
                            },
                            contentDescription = stringResource(R.string.launch_cinderbox)
                        )
                    }
                    PixelIconButton(
                        pixelData = RefreshData,
                        onClick = { viewModel.checkForUpdates() },
                        contentDescription = stringResource(R.string.mods_check_update)
                    )
                    PixelIconButton(
                        pixelData = SearchData,
                        onClick = onBrowseClick,
                        contentDescription = stringResource(R.string.mods_browse_title)
                    )
                    PixelIconButton(
                        pixelData = FolderData,
                        onClick = { importLauncher.launch(archiveMimeTypes) },
                        contentDescription = stringResource(R.string.mods_import)
                    )
                }
            )
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.loadInstalledMods(showFullSpinner = false, isPullRefresh = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            com.sdvsync.ui.components.StardewResponsiveContainer(modifier = Modifier.fillMaxSize()) {
                when {
                    state.isLoading && state.installedMods.isEmpty() -> {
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
                                StardewButton(onClick = { viewModel.loadInstalledMods() }) {
                                    Text(stringResource(R.string.action_retry))
                                }
                            }
                        }
                    }

                    state.installedMods.isEmpty() -> {
                        val hostState by com.sdvsync.runtime.JunimoHostBridge.hostState.collectAsState()
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = "workshop_status_empty") {
                                ModWorkshopHeaderCard(
                                    smapiVersion = hostState.smapiVersion,
                                    smapiInstalled = hostState.smapiInstalled,
                                    totalMods = 0,
                                    enabledMods = 0,
                                    issueCount = 0,
                                    isEmbeddedHost = hostState.isEmbeddedHost,
                                    onOpenSmapiEngine = onOpenSmapiEngine,
                                    onOpenSmapiLog = onSmapiLogClick
                                )
                            }
                            item(key = "essential_mods_empty") {
                                EssentialAndroidModsCard(
                                    installedUniqueIds = emptySet(),
                                    onOpenNexusMod = onOpenNexusMod
                                )
                            }
                            item(key = "empty_mod_cta") {
                                StardewCard {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        EmptyState(
                                            title = stringResource(R.string.mods_empty_title),
                                            subtitle = stringResource(R.string.mods_empty_subtitle)
                                        )
                                        Spacer(Modifier.height(14.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            StardewButton(
                                                onClick = onBrowseClick,
                                                variant = StardewButtonVariant.Gold,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(stringResource(R.string.mods_browse_button), maxLines = 1)
                                            }
                                            StardewOutlinedButton(
                                                onClick = { importLauncher.launch(archiveMimeTypes) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(stringResource(R.string.mods_import_button), maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        val hostState by com.sdvsync.runtime.JunimoHostBridge.hostState.collectAsState()
                        val installedIds = remember(state.installedMods) {
                            state.installedMods.map { it.manifest.uniqueID.lowercase() }.toSet()
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = "workshop_status_populated") {
                                ModWorkshopHeaderCard(
                                    smapiVersion = hostState.smapiVersion,
                                    smapiInstalled = hostState.smapiInstalled,
                                    totalMods = state.installedMods.size,
                                    enabledMods = state.installedMods.count { it.enabled },
                                    issueCount = state.issueCount,
                                    isEmbeddedHost = hostState.isEmbeddedHost,
                                    onOpenSmapiEngine = onOpenSmapiEngine,
                                    onOpenSmapiLog = onSmapiLogClick
                                )
                            }
                            item(key = "essential_mods_populated") {
                                EssentialAndroidModsCard(
                                    installedUniqueIds = installedIds,
                                    onOpenNexusMod = onOpenNexusMod
                                )
                            }
                            // Toolbox quick-access strip: Game Download & SMAPI Log
                            item(key = "toolbox_quick_strip") {
                                val isZh =
                                    androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "zh"
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val isEmbeddedHost = com.sdvsync.runtime.JunimoHostBridge.isEmbeddedSmapiHost
                                    StardewOutlinedButton(
                                        onClick = {
                                            if (isEmbeddedHost) {
                                                onOpenSmapiEngine()
                                            } else {
                                                onGameDownloadClick()
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            when {
                                                isEmbeddedHost -> if (isZh) "SMAPI 引擎中心" else "SMAPI Engine"
                                                hasDownloadUpdates -> if (isZh) "游戏下载 • 有更新" else "Download • Update"
                                                else -> if (isZh) "游戏与组件下载" else "Game Downloads"
                                            },
                                            maxLines = 1
                                        )
                                    }
                                    StardewOutlinedButton(
                                        onClick = onSmapiLogClick,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            if (isZh) "SMAPI 日志诊断" else "SMAPI Log",
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            // Content Patcher texture override conflict card (collapsible)
                            if (state.textureConflicts.isNotEmpty()) {
                                item(key = "cp_conflicts") {
                                    val isZh =
                                        androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language ==
                                            "zh"
                                    var expandConflicts by remember { mutableStateOf(false) }
                                    StardewCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                val conflictCount = state.textureConflicts.size
                                                Text(
                                                    text = if (isZh) {
                                                        "检测到 $conflictCount 处贴图/资源覆盖冲突"
                                                    } else {
                                                        "$conflictCount Content Patcher conflicts"
                                                    },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.tertiary
                                                )
                                                TextButton(onClick = { expandConflicts = !expandConflicts }) {
                                                    Text(
                                                        if (expandConflicts) {
                                                            if (isZh) "收起" else "Hide"
                                                        } else {
                                                            if (isZh) "查看" else "Details"
                                                        }
                                                    )
                                                }
                                            }
                                            if (expandConflicts) {
                                                Spacer(Modifier.height(6.dp))
                                                state.textureConflicts.take(12).forEach { conflict ->
                                                    Text(
                                                        text = "• ${conflict.targetAsset}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = "  ${conflict.modNames.joinToString(" / ")}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Profiles section
                            if (state.profiles.isNotEmpty() || state.installedMods.isNotEmpty()) {
                                item {
                                    ProfileSection(
                                        profiles = state.profiles,
                                        activeProfileName = state.activeProfileName,
                                        isApplying = state.isApplyingProfile,
                                        onSaveCurrent = { showSaveProfileDialog = true },
                                        onExportBundle = {
                                            val exportName = state.activeProfileName ?: "MyModSetup"
                                            viewModel.exportCurrentProfileToFile(exportName) { file ->
                                                val uri = FileProvider.getUriForFile(
                                                    context,
                                                    "${context.packageName}.fileprovider",
                                                    file
                                                )
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "application/json"
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(
                                                    Intent.createChooser(
                                                        shareIntent,
                                                        context.getString(R.string.profiles_export_chooser_title)
                                                    )
                                                )
                                            }
                                        },
                                        onImportBundle = {
                                            importProfileLauncher.launch(
                                                arrayOf("application/json", "text/plain", "application/octet-stream")
                                            )
                                        },
                                        onApply = { showApplyProfileConfirm = it },
                                        onDelete = { showDeleteProfileConfirm = it }
                                    )
                                }
                            }

                            // Search bar
                            item {
                                com.sdvsync.ui.components.StardewTextField(
                                    value = state.searchQuery,
                                    onValueChange = { viewModel.setSearchQuery(it) },
                                    placeholder = stringResource(R.string.mods_search_installed_hint),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            // Filter chips
                            item {
                                @OptIn(ExperimentalLayoutApi::class)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    com.sdvsync.ui.components.StardewChip(
                                        selected = state.filter == ModFilter.ALL,
                                        onClick = { viewModel.setFilter(ModFilter.ALL) },
                                        label = stringResource(R.string.mods_filter_all)
                                    )
                                    com.sdvsync.ui.components.StardewChip(
                                        selected = state.filter == ModFilter.ENABLED,
                                        onClick = { viewModel.setFilter(ModFilter.ENABLED) },
                                        label = stringResource(R.string.mods_filter_enabled)
                                    )
                                    com.sdvsync.ui.components.StardewChip(
                                        selected = state.filter == ModFilter.DISABLED,
                                        onClick = { viewModel.setFilter(ModFilter.DISABLED) },
                                        label = stringResource(R.string.mods_filter_disabled)
                                    )
                                    if (state.availableUpdateCount > 0) {
                                        com.sdvsync.ui.components.StardewChip(
                                            selected = state.filter == ModFilter.HAS_UPDATE,
                                            onClick = { viewModel.setFilter(ModFilter.HAS_UPDATE) },
                                            label = stringResource(R.string.mods_filter_has_update)
                                        )
                                    }
                                    if (state.issueCount > 0) {
                                        com.sdvsync.ui.components.StardewChip(
                                            selected = state.filter == ModFilter.HAS_ISSUES,
                                            onClick = { viewModel.setFilter(ModFilter.HAS_ISSUES) },
                                            label = stringResource(
                                                R.string.mods_filter_has_issues,
                                                state.issueCount
                                            )
                                        )
                                    }
                                }
                            }

                            // Multi-select batch action bar
                            if (state.isSelectionMode) {
                                item {
                                    StardewCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    stringResource(
                                                        R.string.mods_batch_selected_count,
                                                        state.selectedModFolders.size
                                                    ),
                                                    style = MaterialTheme.typography.titleSmall
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    TextButton(onClick = { viewModel.selectAllDisplayed() }) {
                                                        Text(stringResource(R.string.mods_batch_select_all))
                                                    }
                                                    TextButton(onClick = { viewModel.clearSelection() }) {
                                                        Text(stringResource(R.string.action_cancel))
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                StardewOutlinedButton(
                                                    onClick = { viewModel.batchSetEnabled(true) },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text(stringResource(R.string.mods_enable))
                                                }
                                                StardewOutlinedButton(
                                                    onClick = { viewModel.batchSetEnabled(false) },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text(stringResource(R.string.mods_disable))
                                                }
                                                StardewButton(
                                                    onClick = { showBatchDeleteConfirm = true },
                                                    variant = StardewButtonVariant.Danger,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text(stringResource(R.string.mods_remove_confirm))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Update checking indicator
                            if (state.isCheckingUpdates) {
                                item {
                                    StardewCard {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            com.sdvsync.ui.components.PixelLoadingSpinner(
                                                size = 20.dp
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                stringResource(R.string.mods_checking_updates),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            // Update banner + Update All button
                            val updateCount = state.availableUpdateCount
                            if (updateCount > 0) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (state.filter != ModFilter.HAS_UPDATE) {
                                            UpdateBanner(
                                                updateCount = updateCount,
                                                onClick = { viewModel.setFilter(ModFilter.HAS_UPDATE) }
                                            )
                                        }
                                        StardewButton(
                                            onClick = { viewModel.updateAllMods() },
                                            enabled = !state.isUpdatingAll,
                                            variant = StardewButtonVariant.Action,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                if (state.isUpdatingAll) {
                                                    stringResource(R.string.mods_updating_all)
                                                } else {
                                                    stringResource(R.string.mods_update_all_button, updateCount)
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.displayedMods.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 32.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            stringResource(R.string.mods_no_matching),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            itemsIndexed(
                                state.displayedMods,
                                key = { _, mod -> "${mod.folderName}:${mod.manifest.uniqueID}" }
                            ) { index, mod ->
                                val updateInfo = state.updates[mod.manifest.uniqueID]
                                val diag = state.diagnostics[mod.manifest.uniqueID]
                                StaggeredAnimatedItem(index = index) {
                                    ModCard(
                                        mod = mod,
                                        hasUpdate = updateInfo?.hasUpdate == true,
                                        updateInfo = updateInfo,
                                        diagnostics = diag,
                                        selectionMode = state.isSelectionMode,
                                        selected = mod.folderName in state.selectedModFolders,
                                        onToggle = { enabled ->
                                            viewModel.toggleMod(
                                                mod.folderName,
                                                enabled
                                            )
                                        },
                                        onClick = {
                                            if (state.isSelectionMode) {
                                                viewModel.toggleSelection(mod.folderName)
                                            } else {
                                                onModClick(mod.manifest.uniqueID)
                                            }
                                        },
                                        onLongClick = {
                                            if (state.isSelectionMode) {
                                                viewModel.toggleSelection(mod.folderName)
                                            } else {
                                                viewModel.enterSelectionMode(mod.folderName)
                                            }
                                        }
                                    )
                                }
                            }

                            // Browse mods button at bottom
                            item {
                                Spacer(Modifier.height(8.dp))
                                StardewButton(
                                    onClick = onBrowseClick,
                                    variant = StardewButtonVariant.Gold,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.mods_browse_button))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Save profile dialog
    if (showSaveProfileDialog) {
        SaveProfileDialog(
            onDismiss = { showSaveProfileDialog = false },
            onSave = { name ->
                showSaveProfileDialog = false
                viewModel.saveCurrentAsProfile(name)
            }
        )
    }

    // Apply profile confirmation
    showApplyProfileConfirm?.let { profile ->
        StardewDialog(
            onDismissRequest = { showApplyProfileConfirm = null },
            title = stringResource(R.string.profiles_apply_confirm_title),
            text = stringResource(R.string.profiles_apply_confirm_message, profile.name),
            confirmButton = {
                StardewButton(onClick = {
                    showApplyProfileConfirm = null
                    viewModel.applyProfile(profile)
                }) {
                    Text(stringResource(R.string.sync_confirm_continue))
                }
            },
            dismissButton = {
                StardewOutlinedButton(onClick = { showApplyProfileConfirm = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Batch delete confirmation
    if (showBatchDeleteConfirm) {
        StardewDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = stringResource(R.string.mods_batch_delete_title),
            text = stringResource(R.string.mods_batch_delete_message, state.selectedModFolders.size),
            confirmButton = {
                StardewButton(
                    onClick = {
                        showBatchDeleteConfirm = false
                        viewModel.batchRemoveSelected()
                    },
                    variant = StardewButtonVariant.Danger
                ) {
                    Text(stringResource(R.string.mods_remove_confirm))
                }
            },
            dismissButton = {
                StardewOutlinedButton(onClick = { showBatchDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Manual update links dialog (Nexus Free 403 / non-Nexus updates)
    if (state.manualUpdateItems.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissManualUpdates() },
            title = { Text(stringResource(R.string.mods_manual_updates_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.mods_manual_updates_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    state.manualUpdateItems.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.modName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "v${item.targetVersion}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            TextButton(
                                onClick = {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                                }
                            ) {
                                Text(stringResource(R.string.mods_manual_updates_open))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                StardewButton(onClick = { viewModel.dismissManualUpdates() }) {
                    Text(stringResource(R.string.action_done))
                }
            },
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.pixelBorder()
        )
    }

    // Profile import summary dialog
    state.profileImportSummary?.let { summary ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissProfileImportSummary() },
            title = { Text(stringResource(R.string.profiles_import_result_title, summary.profileName)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            R.string.profiles_import_result_stats,
                            summary.enabledCount,
                            summary.disabledCount,
                            summary.configsRestored
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (summary.missingMods.isNotEmpty()) {
                        Text(
                            stringResource(R.string.profiles_import_missing_title, summary.missingMods.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        summary.missingMods.take(10).forEach { missing ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = missing.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        val directId = missing.nexusModId
                                        if (directId != null) {
                                            viewModel.dismissProfileImportSummary()
                                            onOpenNexusMod(directId)
                                        } else {
                                            scope.launch {
                                                val resolved = nexusResolver.resolveNexusId(missing.uniqueID)
                                                if (resolved != null) {
                                                    viewModel.dismissProfileImportSummary()
                                                    onOpenNexusMod(resolved)
                                                } else {
                                                    Toast.makeText(
                                                        context,
                                                        context.getString(
                                                            R.string.mods_dep_nexus_not_found,
                                                            missing.uniqueID
                                                        ),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        }
                                    }
                                ) {
                                    Text(stringResource(R.string.mods_dep_get_on_nexus))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                StardewButton(onClick = { viewModel.dismissProfileImportSummary() }) {
                    Text(stringResource(R.string.action_done))
                }
            },
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.pixelBorder()
        )
    }

    // Delete profile confirmation
    showDeleteProfileConfirm?.let { name ->
        StardewDialog(
            onDismissRequest = { showDeleteProfileConfirm = null },
            title = stringResource(R.string.profiles_delete_title),
            text = stringResource(R.string.profiles_delete_message, name),
            confirmButton = {
                StardewButton(
                    onClick = {
                        showDeleteProfileConfirm = null
                        viewModel.deleteProfile(name)
                    },
                    variant = StardewButtonVariant.Danger
                ) {
                    Text(stringResource(R.string.profiles_delete_button))
                }
            },
            dismissButton = {
                StardewOutlinedButton(onClick = { showDeleteProfileConfirm = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ProfileSection(
    profiles: List<ModProfile>,
    activeProfileName: String?,
    isApplying: Boolean,
    onSaveCurrent: () -> Unit,
    onExportBundle: () -> Unit,
    onImportBundle: () -> Unit,
    onApply: (ModProfile) -> Unit,
    onDelete: (String) -> Unit
) {
    StardewCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.profiles_title),
                    style = MaterialTheme.typography.titleSmall
                )
                StardewOutlinedButton(onClick = onSaveCurrent) {
                    Text(stringResource(R.string.profiles_save_current))
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StardewOutlinedButton(onClick = onExportBundle, enabled = !isApplying) {
                    Text(stringResource(R.string.profiles_export_bundle))
                }
                StardewOutlinedButton(onClick = onImportBundle, enabled = !isApplying) {
                    Text(stringResource(R.string.profiles_import_bundle))
                }
            }

            if (activeProfileName != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.profiles_active, activeProfileName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (profiles.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    profiles.forEach { profile ->
                        com.sdvsync.ui.components.StardewChip(
                            selected = profile.name == activeProfileName,
                            onClick = {
                                if (profile.name != activeProfileName) {
                                    onApply(profile)
                                }
                            },
                            label = profile.name,
                            enabled = !isApplying,
                            modifier = Modifier.combinedClickable(
                                onClick = {
                                    if (profile.name != activeProfileName) {
                                        onApply(profile)
                                    }
                                },
                                onLongClick = { onDelete(profile.name) }
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveProfileDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf("") }

    com.sdvsync.ui.components.StardewModalDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.profiles_save_title),
        confirmButton = {
            StardewButton(
                onClick = { onSave(name.trim()) },
                enabled = name.isNotBlank()
            ) {
                Text(stringResource(R.string.profiles_save_button))
            }
        },
        dismissButton = {
            StardewOutlinedButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    ) {
        Text(
            stringResource(R.string.profiles_save_message),
            style = MaterialTheme.typography.bodyMedium
        )
        com.sdvsync.ui.components.StardewTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = stringResource(R.string.profiles_save_hint),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
