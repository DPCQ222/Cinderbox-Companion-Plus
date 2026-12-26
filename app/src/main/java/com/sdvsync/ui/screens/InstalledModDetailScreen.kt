package com.sdvsync.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.sdvsync.R
import com.sdvsync.mods.ConfigFieldType
import com.sdvsync.mods.ModNexusResolver
import com.sdvsync.ui.components.ArrowLeftData
import com.sdvsync.ui.components.HtmlText
import com.sdvsync.ui.components.PixelDivider
import com.sdvsync.ui.components.PixelIcon
import com.sdvsync.ui.components.PixelIconButton
import com.sdvsync.ui.components.StardewButton
import com.sdvsync.ui.components.StardewButtonVariant
import com.sdvsync.ui.components.StardewCard
import com.sdvsync.ui.components.StardewDialog
import com.sdvsync.ui.components.StardewOutlinedButton
import com.sdvsync.ui.components.StardewTopAppBar
import com.sdvsync.ui.components.toHtmlIfFormatted
import com.sdvsync.ui.formatBytes
import com.sdvsync.ui.viewmodels.InstalledModDetailViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun InstalledModDetailScreen(
    viewModel: InstalledModDetailViewModel,
    onBack: () -> Unit,
    onOpenNexusMod: (String) -> Unit = {}
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nexusResolver: ModNexusResolver = koinInject()
    val dateFormat = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

    LaunchedEffect(state.removed) {
        if (state.removed) onBack()
    }

    LaunchedEffect(state.configSavedMessage) {
        state.configSavedMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearConfigSavedMessage()
        }
    }

    val mod = state.mod

    Scaffold(
        topBar = {
            StardewTopAppBar(
                title = mod?.manifest?.name ?: stringResource(R.string.mods_title),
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
        if (mod == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator()
                } else {
                    Text("Mod not found")
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // Info card
            SectionHeader(stringResource(R.string.mods_info))
            Spacer(Modifier.height(8.dp))
            StardewCard {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        mod.manifest.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        stringResource(R.string.mods_author, mod.manifest.author),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))

                    if (mod.manifest.description.isNotBlank()) {
                        Text(
                            mod.manifest.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                    }

                    Text(
                        stringResource(R.string.mods_version, mod.manifest.version),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        stringResource(R.string.mods_unique_id, mod.manifest.uniqueID),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        stringResource(R.string.mods_folder_size, formatBytes(mod.fileSize)),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (mod.installedAt > 0) {
                        Text(
                            stringResource(R.string.mods_installed_on, dateFormat.format(Date(mod.installedAt))),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // Update card
            val updateInfo = state.updateInfo
            if (updateInfo != null) {
                Spacer(Modifier.height(16.dp))
                val uriHandler = LocalUriHandler.current
                StardewCard {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            stringResource(R.string.mods_update_available),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(
                                R.string.mods_update_available_version,
                                updateInfo.installedVersion,
                                updateInfo.latestVersion
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        updateInfo.updateUrl?.let { url ->
                            Spacer(Modifier.height(8.dp))
                            StardewButton(
                                onClick = { uriHandler.openUri(url) },
                                variant = StardewButtonVariant.Gold
                            ) {
                                Text(stringResource(R.string.mods_view_update))
                            }
                        }

                        // Changelog section
                        if (updateInfo.changelogHtml != null) {
                            Spacer(Modifier.height(12.dp))
                            PixelDivider()
                            Spacer(Modifier.height(8.dp))

                            var changelogExpanded by remember { mutableStateOf(false) }
                            val chevronRotation by animateFloatAsState(
                                targetValue = if (changelogExpanded) -90f else -180f,
                                label = "changelogChevron"
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { changelogExpanded = !changelogExpanded },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    stringResource(R.string.changelog_title),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                PixelIcon(
                                    pixelData = ArrowLeftData,
                                    palette = listOf(
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    size = 16.dp,
                                    modifier = Modifier.rotate(chevronRotation)
                                )
                            }

                            AnimatedVisibility(
                                visible = changelogExpanded,
                                enter = expandVertically(),
                                exit = shrinkVertically()
                            ) {
                                val processed = toHtmlIfFormatted(updateInfo.changelogHtml!!)
                                    ?: updateInfo.changelogHtml!!
                                HtmlText(
                                    html = processed,
                                    textColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb(),
                                    linkColor = MaterialTheme.colorScheme.primary.toArgb(),
                                    textSizeSp = MaterialTheme.typography.bodySmall.fontSize.value,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Nexus link
            val nexusModId = state.metadata?.installedFrom
                ?.takeIf { it.startsWith("nexus:") }
                ?.removePrefix("nexus:")
            if (nexusModId != null) {
                Spacer(Modifier.height(12.dp))
                val uriHandler = LocalUriHandler.current
                StardewOutlinedButton(
                    onClick = {
                        uriHandler.openUri("https://www.nexusmods.com/stardewvalley/mods/$nexusModId")
                    }
                ) {
                    Text(stringResource(R.string.mods_view_on_nexus))
                }
            }

            Spacer(Modifier.height(24.dp))
            PixelDivider()
            Spacer(Modifier.height(24.dp))

            // Actions card
            SectionHeader(stringResource(R.string.mods_actions))
            Spacer(Modifier.height(8.dp))
            StardewCard {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (mod.enabled) {
                                stringResource(
                                    R.string.mods_enabled
                                )
                            } else {
                                stringResource(R.string.mods_disabled)
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        com.sdvsync.ui.components.StardewSwitch(
                            checked = mod.enabled,
                            onCheckedChange = { viewModel.toggleMod(it) }
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    StardewOutlinedButton(
                        onClick = { viewModel.checkForUpdate() },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !state.isCheckingUpdate
                    ) {
                        if (state.isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.mods_checking_update))
                        } else {
                            Text(stringResource(R.string.mods_check_for_update))
                        }
                    }
                    if (state.hasConfigFile) {
                        Spacer(Modifier.height(12.dp))
                        StardewOutlinedButton(
                            onClick = { viewModel.openConfigEditor() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.mods_config_edit))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    StardewButton(
                        onClick = { viewModel.showRemoveDialog() },
                        variant = StardewButtonVariant.Danger,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.mods_remove))
                    }
                }
            }

            // Dependencies
            if (mod.manifest.dependencies.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                PixelDivider()
                Spacer(Modifier.height(24.dp))

                SectionHeader(stringResource(R.string.mods_dependencies))
                Spacer(Modifier.height(8.dp))
                StardewCard {
                    Column(modifier = Modifier.padding(12.dp)) {
                        mod.manifest.dependencies.forEach { dep ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        dep.uniqueID,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        if (dep.isRequired) {
                                            stringResource(R.string.mods_dependency_required)
                                        } else {
                                            stringResource(R.string.mods_dependency_optional)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (dep.isRequired) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            val resolved = nexusResolver.resolveNexusId(dep.uniqueID)
                                            if (resolved != null) {
                                                onOpenNexusMod(resolved)
                                            } else {
                                                Toast.makeText(
                                                    context,
                                                    context.getString(R.string.mods_dep_nexus_not_found, dep.uniqueID),
                                                    Toast.LENGTH_SHORT
                                                ).show()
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
            }

            // Technical details
            Spacer(Modifier.height(24.dp))
            PixelDivider()
            Spacer(Modifier.height(24.dp))

            SectionHeader(stringResource(R.string.mods_details))
            Spacer(Modifier.height(8.dp))
            StardewCard {
                Column(modifier = Modifier.padding(12.dp)) {
                    mod.manifest.entryDll?.let {
                        Text(
                            stringResource(R.string.mods_entry_dll, it),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    mod.manifest.contentPackFor?.let {
                        Text(
                            stringResource(R.string.mods_content_pack_for, it.uniqueID),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    mod.manifest.minimumApiVersion?.let {
                        Text(
                            stringResource(R.string.mods_min_api_version, it),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (mod.manifest.updateKeys.isNotEmpty()) {
                        Text(
                            stringResource(R.string.mods_update_keys, mod.manifest.updateKeys.joinToString()),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        stringResource(R.string.mods_folder_path, mod.folderPath),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // Config.json editor dialog (Visual Form + JSON Source mode)
        if (state.showConfigEditor) {
            com.sdvsync.ui.components.StardewModalDialog(
                onDismissRequest = { viewModel.dismissConfigEditor() },
                title = stringResource(R.string.mods_config_title),
                confirmButton = {
                    StardewButton(
                        onClick = { viewModel.saveConfig() },
                        variant = StardewButtonVariant.Action
                    ) {
                        Text(stringResource(R.string.mods_config_save))
                    }
                },
                dismissButton = {
                    StardewOutlinedButton(onClick = { viewModel.dismissConfigEditor() }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.sdvsync.ui.components.StardewChip(
                        selected = state.configFormMode,
                        onClick = { viewModel.setConfigFormMode(true) },
                        label = stringResource(R.string.mods_config_mode_form)
                    )
                    com.sdvsync.ui.components.StardewChip(
                        selected = !state.configFormMode,
                        onClick = { viewModel.setConfigFormMode(false) },
                        label = stringResource(R.string.mods_config_mode_json)
                    )
                }

                if (state.configFormMode && state.configFormFields.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        var lastSection: String? = null
                        state.configFormFields.forEach { field ->
                            if (field.section != null && field.section != lastSection) {
                                lastSection = field.section
                                Text(
                                    text = field.section,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            when (field.type) {
                                ConfigFieldType.BOOLEAN -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = field.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        com.sdvsync.ui.components.StardewSwitch(
                                            checked = field.value.equals("true", ignoreCase = true),
                                            onCheckedChange = { checked ->
                                                viewModel.updateConfigFormField(field, checked.toString())
                                            }
                                        )
                                    }
                                }

                                ConfigFieldType.NUMBER,
                                ConfigFieldType.STRING,
                                ConfigFieldType.RAW_JSON -> {
                                    com.sdvsync.ui.components.StardewTextField(
                                        value = field.value,
                                        onValueChange = { value ->
                                            viewModel.updateConfigFormField(field, value)
                                        },
                                        label = field.label,
                                        singleLine = field.type != ConfigFieldType.RAW_JSON,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                    state.configError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    com.sdvsync.ui.components.StardewTextField(
                        value = state.configText,
                        onValueChange = { viewModel.updateConfigText(it) },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        isError = state.configError != null,
                        supportingText = state.configError,
                        singleLine = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 320.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!state.configFormMode) {
                        StardewOutlinedButton(
                            onClick = { viewModel.formatConfigJson() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.mods_config_format))
                        }
                    }
                    if (state.hasConfigBackup) {
                        StardewOutlinedButton(
                            onClick = { viewModel.restoreConfigBackup() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.mods_config_restore_backup))
                        }
                    }
                }
            }
        }

        // Remove confirmation dialog
        if (state.showRemoveDialog) {
            StardewDialog(
                onDismissRequest = { viewModel.dismissRemoveDialog() },
                title = stringResource(R.string.mods_remove_confirm_title, mod.manifest.name),
                text = stringResource(R.string.mods_remove_confirm_message),
                confirmButton = {
                    StardewButton(
                        onClick = { viewModel.confirmRemove() },
                        variant = StardewButtonVariant.Danger
                    ) {
                        Text(stringResource(R.string.mods_remove_confirm))
                    }
                },
                dismissButton = {
                    StardewButton(onClick = { viewModel.dismissRemoveDialog() }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    com.sdvsync.ui.components.StardewSectionPlaque(text)
}
