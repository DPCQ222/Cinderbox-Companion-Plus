package com.sdvsync.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.sdvsync.R
import com.sdvsync.cinderbox.SmapiDiagnosticItem
import com.sdvsync.cinderbox.SmapiDiagnosticKind
import com.sdvsync.cinderbox.SmapiLogLevel
import com.sdvsync.ui.components.ArrowLeftData
import com.sdvsync.ui.components.EmptyState
import com.sdvsync.ui.components.PixelIconButton
import com.sdvsync.ui.components.PixelLoadingSpinner
import com.sdvsync.ui.components.RefreshData
import com.sdvsync.ui.components.StardewButton
import com.sdvsync.ui.components.StardewButtonVariant
import com.sdvsync.ui.components.StardewCard
import com.sdvsync.ui.components.StardewOutlinedButton
import com.sdvsync.ui.components.StardewTopAppBar
import com.sdvsync.ui.viewmodels.SmapiLogFilter
import com.sdvsync.ui.viewmodels.SmapiLogViewModel
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmapiLogScreen(
    onBack: () -> Unit,
    onOpenInstalledMod: (String) -> Unit = {},
    onOpenNexusMod: (String) -> Unit = {},
    viewModel: SmapiLogViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    Scaffold(
        topBar = {
            StardewTopAppBar(
                title = stringResource(R.string.smapi_log_title),
                navigationIcon = {
                    PixelIconButton(
                        pixelData = ArrowLeftData,
                        onClick = onBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                actions = {
                    PixelIconButton(
                        pixelData = RefreshData,
                        onClick = { viewModel.loadLog() },
                        contentDescription = stringResource(R.string.action_refresh)
                    )
                }
            )
        }
    ) { padding ->
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    PixelLoadingSpinner()
                }
            }

            state.logFilePath == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        title = stringResource(R.string.smapi_log_not_found_title),
                        subtitle = stringResource(R.string.smapi_log_not_found_desc)
                    )
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Actions row (Upload to smapi.io + Copy)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StardewButton(
                            onClick = { viewModel.uploadLog() },
                            enabled = !state.isUploading,
                            variant = StardewButtonVariant.Action,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                if (state.isUploading) {
                                    stringResource(R.string.smapi_log_uploading)
                                } else {
                                    stringResource(R.string.smapi_log_upload)
                                }
                            )
                        }
                        StardewOutlinedButton(
                            onClick = {
                                copyToClipboard(context, "SMAPI Log", state.rawText)
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.smapi_log_copied),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        ) {
                            Text(stringResource(R.string.smapi_log_copy))
                        }
                    }

                    // Uploaded URL banner
                    state.uploadedUrl?.let { url ->
                        StardewCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    stringResource(R.string.smapi_log_uploaded_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    url,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StardewOutlinedButton(
                                        onClick = {
                                            copyToClipboard(context, "SMAPI Log URL", url)
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.smapi_log_url_copied),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    ) {
                                        Text(stringResource(R.string.smapi_log_copy_url))
                                    }
                                    StardewOutlinedButton(onClick = { uriHandler.openUri(url) }) {
                                        Text(stringResource(R.string.smapi_log_open_url))
                                    }
                                }
                            }
                        }
                    }

                    state.uploadError?.let { err ->
                        Text(
                            err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    // Slow-startup mod timing ranking card
                    if (state.slowMods.isNotEmpty()) {
                        val isZh =
                            androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "zh"
                        var expandTimings by remember { mutableStateOf(false) }
                        StardewCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isZh) {
                                            "慢启动 Mod 耗时排行 (Top ${state.slowMods.size})"
                                        } else {
                                            "Slow-Startup Mod Ranking (Top ${state.slowMods.size})"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                    TextButton(onClick = { expandTimings = !expandTimings }) {
                                        Text(
                                            if (expandTimings) {
                                                if (isZh) "收起" else "Hide"
                                            } else {
                                                if (isZh) "展开" else "Show"
                                            }
                                        )
                                    }
                                }
                                if (expandTimings) {
                                    Spacer(Modifier.height(6.dp))
                                    state.slowMods.forEachIndexed { idx, item ->
                                        val secText = String.format(
                                            java.util.Locale.US,
                                            "%.1fs",
                                            item.durationMs / 1000.0
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${idx + 1}. ${item.modName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = secText,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Smart diagnostics summary card
                    if (state.diagnostics.isNotEmpty()) {
                        SmapiDiagnosticsCard(
                            items = state.diagnostics,
                            onOpenInstalledMod = onOpenInstalledMod,
                            onInstallDependency = { item ->
                                val knownId = item.suggestedNexusModId
                                if (knownId != null) {
                                    onOpenNexusMod(knownId)
                                } else {
                                    val depId = item.missingDependencyId ?: return@SmapiDiagnosticsCard
                                    viewModel.resolveDependencyNexusId(depId) { resolved ->
                                        if (resolved != null) {
                                            onOpenNexusMod(resolved)
                                        } else {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.mods_dep_nexus_not_found, depId),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            }
                        )
                    }

                    // Search + Filter chips
                    com.sdvsync.ui.components.StardewTextField(
                        value = state.searchQuery,
                        onValueChange = { viewModel.setSearchQuery(it) },
                        placeholder = stringResource(R.string.smapi_log_search_hint),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.sdvsync.ui.components.StardewChip(
                            selected = state.filter == SmapiLogFilter.ALL,
                            onClick = { viewModel.setFilter(SmapiLogFilter.ALL) },
                            label = stringResource(R.string.smapi_log_filter_all, state.allLines.size)
                        )
                        com.sdvsync.ui.components.StardewChip(
                            selected = state.filter == SmapiLogFilter.ERRORS,
                            onClick = { viewModel.setFilter(SmapiLogFilter.ERRORS) },
                            label = stringResource(R.string.smapi_log_filter_errors, state.errorCount)
                        )
                        com.sdvsync.ui.components.StardewChip(
                            selected = state.filter == SmapiLogFilter.WARNINGS,
                            onClick = { viewModel.setFilter(SmapiLogFilter.WARNINGS) },
                            label = stringResource(
                                R.string.smapi_log_filter_warnings,
                                state.errorCount + state.warnCount
                            )
                        )
                    }

                    // Log lines
                    StardewCard(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(state.filteredLines, key = { it.lineNumber }) { entry ->
                                val color = when (entry.level) {
                                    SmapiLogLevel.ERROR -> MaterialTheme.colorScheme.error
                                    SmapiLogLevel.WARN -> MaterialTheme.colorScheme.tertiary
                                    SmapiLogLevel.TRACE -> MaterialTheme.colorScheme.onSurfaceVariant
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                Text(
                                    text = entry.text,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = color
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
private fun SmapiDiagnosticsCard(
    items: List<SmapiDiagnosticItem>,
    onOpenInstalledMod: (String) -> Unit,
    onInstallDependency: (SmapiDiagnosticItem) -> Unit
) {
    var expanded by remember { mutableStateOf(true) }
    StardewCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.smapi_diag_title, items.size),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error
                )
                TextButton(onClick = { expanded = !expanded }) {
                    Text(
                        if (expanded) {
                            stringResource(R.string.smapi_diag_collapse)
                        } else {
                            stringResource(R.string.smapi_diag_expand)
                        }
                    )
                }
            }
            if (expanded) {
                items.take(8).forEach { item ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val causeLabel = when (item.kind) {
                            SmapiDiagnosticKind.MISSING_DEPENDENCY ->
                                stringResource(
                                    R.string.smapi_diag_missing_dep,
                                    item.missingDependencyId ?: "?"
                                )

                            SmapiDiagnosticKind.INCOMPATIBLE_VERSION ->
                                stringResource(R.string.smapi_diag_incompatible)

                            SmapiDiagnosticKind.DUPLICATE_MOD ->
                                stringResource(R.string.smapi_diag_duplicate)

                            SmapiDiagnosticKind.INVALID_MANIFEST ->
                                stringResource(R.string.smapi_diag_invalid_manifest)

                            SmapiDiagnosticKind.NOT_SMAPI_MOD ->
                                stringResource(R.string.smapi_diag_not_smapi)

                            SmapiDiagnosticKind.RUNTIME_ERROR ->
                                stringResource(R.string.smapi_diag_runtime_error, item.errorCount)

                            SmapiDiagnosticKind.WARNING ->
                                "警告 (x${item.errorCount})"

                            SmapiDiagnosticKind.UNKNOWN ->
                                stringResource(R.string.smapi_diag_unknown)
                        }
                        Text(
                            text = "${item.modName} — $causeLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (item.detail.isNotBlank()) {
                            Text(
                                text = item.detail.take(140),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item.matchedUniqueId?.let { uid ->
                                StardewOutlinedButton(onClick = { onOpenInstalledMod(uid) }) {
                                    Text(stringResource(R.string.smapi_diag_open_mod))
                                }
                            }
                            if (item.kind == SmapiDiagnosticKind.MISSING_DEPENDENCY &&
                                (item.suggestedNexusModId != null || item.missingDependencyId != null)
                            ) {
                                StardewOutlinedButton(onClick = { onInstallDependency(item) }) {
                                    Text(stringResource(R.string.smapi_diag_install_dep))
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}
