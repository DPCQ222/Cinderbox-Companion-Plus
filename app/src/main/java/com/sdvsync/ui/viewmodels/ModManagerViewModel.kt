package com.sdvsync.ui.viewmodels

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sdvsync.R
import com.sdvsync.cinderbox.CinderboxLayoutEvents
import com.sdvsync.logging.AppLogger
import com.sdvsync.mods.ContentPatcherConflict
import com.sdvsync.mods.ContentPatcherConflictAnalyzer
import com.sdvsync.mods.ModDataStore
import com.sdvsync.mods.ModDiagnostics
import com.sdvsync.mods.ModDownloadManager
import com.sdvsync.mods.ModFileManager
import com.sdvsync.mods.ModProfileBundleManager
import com.sdvsync.mods.ProfileImportSummary
import com.sdvsync.mods.analyzeModDiagnostics
import com.sdvsync.mods.api.NexusApiException
import com.sdvsync.mods.api.NexusModSource
import com.sdvsync.mods.api.SmapiUpdateChecker
import com.sdvsync.mods.models.InstallResult
import com.sdvsync.mods.models.InstalledMod
import com.sdvsync.mods.models.ModProfile
import com.sdvsync.mods.models.ModUpdateInfo
import com.sdvsync.mods.models.SmapiCompatibilityStatus
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ModSortOrder { NAME, AUTHOR, STATUS }
enum class ModFilter { ALL, ENABLED, DISABLED, HAS_UPDATE, HAS_ISSUES }

data class ManualUpdateItem(val modName: String, val uniqueID: String, val targetVersion: String, val url: String)

data class ModManagerState(
    val installedMods: List<InstalledMod> = emptyList(),
    val updates: Map<String, ModUpdateInfo> = emptyMap(),
    val diagnostics: Map<String, ModDiagnostics> = emptyMap(),
    val textureConflicts: List<ContentPatcherConflict> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isCheckingUpdates: Boolean = false,
    val isUpdatingAll: Boolean = false,
    val error: String? = null,
    val importMessage: String? = null,
    val sortOrder: ModSortOrder = ModSortOrder.NAME,
    val filter: ModFilter = ModFilter.ALL,
    val searchQuery: String = "",
    val displayedMods: List<InstalledMod> = emptyList(),
    val profiles: List<ModProfile> = emptyList(),
    val activeProfileName: String? = null,
    val isApplyingProfile: Boolean = false,
    val profileMessage: String? = null,
    val isSelectionMode: Boolean = false,
    val selectedModFolders: Set<String> = emptySet(),
    val manualUpdateItems: List<ManualUpdateItem> = emptyList(),
    val profileImportSummary: ProfileImportSummary? = null
) {
    val availableUpdateCount: Int
        get() = updates.values.count { it.hasUpdate }

    val issueCount: Int
        get() = installedMods.count { mod ->
            val diag = diagnostics[mod.manifest.uniqueID]
            val compat = updates[mod.manifest.uniqueID]?.compatibilityStatus
            (diag?.hasIssues == true) ||
                compat == SmapiCompatibilityStatus.BROKEN ||
                compat == SmapiCompatibilityStatus.OBSOLETE ||
                compat == SmapiCompatibilityStatus.UNOFFICIAL
        }
}

internal fun extractNexusModId(source: String): String? {
    val trimmed = source.trim()
    if (!trimmed.startsWith("Nexus:", ignoreCase = true)) return null
    val rawId = trimmed.substringAfter(":").substringBefore("@").trim()
    return rawId.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
}

class ModManagerViewModel(
    private val context: Context,
    private val fileManager: ModFileManager,
    private val dataStore: ModDataStore,
    private val updateChecker: SmapiUpdateChecker,
    private val nexusSource: NexusModSource,
    private val downloadManager: ModDownloadManager
) : ViewModel() {

    companion object {
        private const val TAG = "ModManagerVM"
        private const val UPDATE_CHECK_INTERVAL_MS = 4 * 60 * 60 * 1000L // 4 hours
    }

    private val _state = MutableStateFlow(ModManagerState())
    val state: StateFlow<ModManagerState> = _state.asStateFlow()

    init {
        loadInstalledMods()
        viewModelScope.launch {
            CinderboxLayoutEvents.changed.collect { loadInstalledMods() }
        }
    }

    fun loadInstalledMods(
        showFullSpinner: Boolean = _state.value.installedMods.isEmpty(),
        isPullRefresh: Boolean = false
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _state.update {
                it.copy(
                    isLoading = showFullSpinner,
                    isRefreshing = isPullRefresh,
                    error = null
                )
            }
            try {
                val mods = fileManager.listInstalledMods()
                val updates = dataStore.getUpdateCache()
                val diagnostics = analyzeModDiagnostics(mods)
                val textureConflicts = ContentPatcherConflictAnalyzer.analyzeInstalledMods(mods)
                _state.update {
                    it.copy(
                        installedMods = mods,
                        updates = updates,
                        diagnostics = diagnostics,
                        textureConflicts = textureConflicts,
                        isLoading = false,
                        isRefreshing = false
                    )
                }
                updateDisplayedMods()
                loadProfiles()

                // Auto-check for updates if stale
                val lastCheck = dataStore.getLastUpdateCheck()
                if (mods.isNotEmpty() && System.currentTimeMillis() - lastCheck > UPDATE_CHECK_INTERVAL_MS) {
                    checkForUpdates()
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to load mods", e)
                _state.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = e.message ?: "Failed to load mods"
                    )
                }
            }
        }
    }

    fun checkForUpdates() {
        val mods = _state.value.installedMods
        if (mods.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isCheckingUpdates = true) }
            try {
                // Only check enabled mods
                val enabledMods = mods.filter { it.enabled }
                val updates = updateChecker.checkForUpdates(enabledMods)

                // Cache the results
                dataStore.setUpdateCache(updates)

                _state.update { it.copy(updates = updates, isCheckingUpdates = false) }
                updateDisplayedMods()
            } catch (e: Exception) {
                AppLogger.e(TAG, "Update check failed", e)
                _state.update { it.copy(isCheckingUpdates = false) }
            }
        }
    }

    fun updateAllMods() {
        val currentState = _state.value
        if (currentState.isUpdatingAll) return

        val updatable = currentState.installedMods.mapNotNull { mod ->
            val info = currentState.updates[mod.manifest.uniqueID]?.takeIf { it.hasUpdate } ?: return@mapNotNull null
            mod to info
        }
        if (updatable.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isUpdatingAll = true, manualUpdateItems = emptyList()) }
            var queuedCount = 0
            val manualItems = mutableListOf<ManualUpdateItem>()
            var hitFreeRestriction = false

            for ((mod, info) in updatable) {
                val nexusId = extractNexusModId(info.source)
                val fallbackUrl = info.updateUrl
                    ?: nexusId?.let { "https://www.nexusmods.com/stardewvalley/mods/$it?tab=files" }

                if (nexusId == null || hitFreeRestriction) {
                    if (fallbackUrl != null) {
                        manualItems.add(
                            ManualUpdateItem(
                                modName = mod.manifest.name,
                                uniqueID = mod.manifest.uniqueID,
                                targetVersion = info.latestVersion,
                                url = fallbackUrl
                            )
                        )
                    }
                    continue
                }

                try {
                    val files = nexusSource.getModFiles(nexusId)
                    val targetFile = files.firstOrNull { it.isPrimary }
                        ?: files.filter { it.categoryName.equals("MAIN", ignoreCase = true) }
                            .maxByOrNull { it.uploadedAt }
                        ?: files.maxByOrNull { it.uploadedAt }

                    if (targetFile == null) {
                        if (fallbackUrl != null) {
                            manualItems.add(
                                ManualUpdateItem(
                                    modName = mod.manifest.name,
                                    uniqueID = mod.manifest.uniqueID,
                                    targetVersion = info.latestVersion,
                                    url = fallbackUrl
                                )
                            )
                        }
                        continue
                    }

                    val downloadUrl = nexusSource.getDownloadUrl(nexusId, targetFile.fileId)
                    downloadManager.startDownload(downloadUrl, mod.manifest.name, nexusId, "nexus")
                    queuedCount++
                } catch (e: NexusApiException) {
                    if (e.statusCode == 403) {
                        hitFreeRestriction = true
                    }
                    AppLogger.w(TAG, "Direct update unavailable for ${mod.manifest.name}: ${e.message}")
                    if (fallbackUrl != null) {
                        manualItems.add(
                            ManualUpdateItem(
                                modName = mod.manifest.name,
                                uniqueID = mod.manifest.uniqueID,
                                targetVersion = info.latestVersion,
                                url = fallbackUrl
                            )
                        )
                    }
                } catch (e: Exception) {
                    AppLogger.e(TAG, "Failed to queue update for ${mod.manifest.name}", e)
                    if (fallbackUrl != null) {
                        manualItems.add(
                            ManualUpdateItem(
                                modName = mod.manifest.name,
                                uniqueID = mod.manifest.uniqueID,
                                targetVersion = info.latestVersion,
                                url = fallbackUrl
                            )
                        )
                    }
                }
            }

            val summaryMsg = when {
                queuedCount > 0 && manualItems.isEmpty() ->
                    context.getString(R.string.mods_update_all_queued, queuedCount)
                queuedCount > 0 && manualItems.isNotEmpty() ->
                    context.getString(R.string.mods_update_all_partial, queuedCount, manualItems.size)
                manualItems.isNotEmpty() ->
                    context.getString(R.string.mods_update_all_manual_needed, manualItems.size)
                else -> null
            }

            _state.update {
                it.copy(
                    isUpdatingAll = false,
                    manualUpdateItems = manualItems,
                    importMessage = summaryMsg
                )
            }
        }
    }

    fun dismissManualUpdates() {
        _state.update { it.copy(manualUpdateItems = emptyList()) }
    }

    // ── Multi-select batch actions ──────────────────────────────────────

    fun enterSelectionMode(folderName: String) {
        _state.update {
            it.copy(isSelectionMode = true, selectedModFolders = setOf(folderName))
        }
    }

    fun toggleSelection(folderName: String) {
        _state.update { state ->
            val next = if (folderName in state.selectedModFolders) {
                state.selectedModFolders - folderName
            } else {
                state.selectedModFolders + folderName
            }
            state.copy(
                isSelectionMode = next.isNotEmpty(),
                selectedModFolders = next
            )
        }
    }

    fun selectAllDisplayed() {
        _state.update { state ->
            val allFolders = state.displayedMods.map { it.folderName }.toSet()
            state.copy(isSelectionMode = allFolders.isNotEmpty(), selectedModFolders = allFolders)
        }
    }

    fun clearSelection() {
        _state.update { it.copy(isSelectionMode = false, selectedModFolders = emptySet()) }
    }

    fun batchSetEnabled(enable: Boolean) {
        val selected = _state.value.selectedModFolders
        if (selected.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            var changed = 0
            for (folderName in selected) {
                val ok = if (enable) fileManager.enableMod(folderName) else fileManager.disableMod(folderName)
                if (ok) changed++
            }
            val msg = if (enable) {
                context.getString(R.string.mods_batch_enabled, changed)
            } else {
                context.getString(R.string.mods_batch_disabled, changed)
            }
            _state.update {
                it.copy(isSelectionMode = false, selectedModFolders = emptySet(), importMessage = msg)
            }
            loadInstalledMods(showFullSpinner = false)
        }
    }

    fun batchRemoveSelected() {
        val selected = _state.value.selectedModFolders
        if (selected.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            var removed = 0
            val modsByFolder = _state.value.installedMods.associateBy { it.folderName }
            for (folderName in selected) {
                if (fileManager.removeMod(folderName)) {
                    modsByFolder[folderName]?.let { dataStore.removeModMetadata(it.manifest.uniqueID) }
                    removed++
                }
            }
            _state.update {
                it.copy(
                    isSelectionMode = false,
                    selectedModFolders = emptySet(),
                    importMessage = context.getString(R.string.mods_batch_removed, removed)
                )
            }
            loadInstalledMods(showFullSpinner = false)
        }
    }

    fun toggleMod(folderName: String, enable: Boolean) {
        // Optimistic immediate in-place UI update so toggling never flashes a full-page reload
        val optimisticList = _state.value.installedMods.map { mod ->
            if (mod.folderName == folderName) mod.copy(enabled = enable) else mod
        }
        val optimisticDiagnostics = analyzeModDiagnostics(optimisticList)
        _state.update {
            it.copy(installedMods = optimisticList, diagnostics = optimisticDiagnostics)
        }
        updateDisplayedMods()

        viewModelScope.launch(Dispatchers.IO) {
            val success = if (enable) {
                fileManager.enableMod(folderName)
            } else {
                fileManager.disableMod(folderName)
            }
            // Silently reconcile with disk (updates renamed folderName or reverts on error)
            loadInstalledMods(showFullSpinner = false)
            if (!success) {
                AppLogger.w(TAG, "Failed to toggle mod $folderName -> enabled=$enable")
            }
        }
    }

    fun removeMod(folderName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val mod = _state.value.installedMods.find { it.folderName == folderName }
            if (fileManager.removeMod(folderName)) {
                mod?.let { dataStore.removeModMetadata(it.manifest.uniqueID) }
                loadInstalledMods(showFullSpinner = false)
            }
        }
    }

    fun importFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(importMessage = null) }
            try {
                val tempFile = File(context.cacheDir, "import_${System.currentTimeMillis()}.archive")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tempFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } ?: throw IllegalStateException("Cannot read file")

                val result = fileManager.installFromArchive(tempFile)
                tempFile.delete()

                when (result) {
                    is InstallResult.Success -> {
                        val names = result.mods.joinToString { it.manifest.name }
                        _state.update { it.copy(importMessage = "Installed: $names") }
                        loadInstalledMods()
                    }
                    is InstallResult.Error -> {
                        _state.update { it.copy(importMessage = "Import failed: ${result.message}") }
                    }
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Import failed", e)
                _state.update { it.copy(importMessage = "Import failed: ${e.message}") }
            }
        }
    }

    fun clearImportMessage() {
        _state.update { it.copy(importMessage = null) }
    }

    fun setFilter(filter: ModFilter) {
        _state.update { it.copy(filter = filter) }
        updateDisplayedMods()
    }

    fun setSortOrder(order: ModSortOrder) {
        _state.update { it.copy(sortOrder = order) }
        updateDisplayedMods()
    }

    fun setSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
        updateDisplayedMods()
    }

    // ── Profiles ─────────────────────────────────────────────────────────

    private fun loadProfiles() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val profiles = dataStore.getProfiles()
                val activeName = detectActiveProfile(profiles)
                _state.update { it.copy(profiles = profiles, activeProfileName = activeName) }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to load profiles", e)
            }
        }
    }

    fun saveCurrentAsProfile(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val enabledIds = _state.value.installedMods
                .filter { it.enabled }
                .map { it.manifest.uniqueID }
                .toSet()

            val profile = ModProfile(name = name, enabledModIds = enabledIds)
            dataStore.saveProfile(profile)

            val profiles = dataStore.getProfiles()
            _state.update {
                it.copy(
                    profiles = profiles,
                    activeProfileName = name,
                    profileMessage = "Profile \"$name\" saved"
                )
            }
        }
    }

    fun applyProfile(profile: ModProfile) {
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isApplyingProfile = true) }
            try {
                val mods = _state.value.installedMods
                for (mod in mods) {
                    val shouldEnable = mod.manifest.uniqueID in profile.enabledModIds
                    if (mod.enabled != shouldEnable) {
                        if (shouldEnable) {
                            fileManager.enableMod(mod.folderName)
                        } else {
                            fileManager.disableMod(mod.folderName)
                        }
                    }
                }
                _state.update {
                    it.copy(
                        isApplyingProfile = false,
                        profileMessage = "Profile \"${profile.name}\" applied"
                    )
                }
                loadInstalledMods()
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to apply profile", e)
                _state.update {
                    it.copy(isApplyingProfile = false, profileMessage = "Failed to apply profile")
                }
            }
        }
    }

    fun deleteProfile(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dataStore.deleteProfile(name)
            loadProfiles()
        }
    }

    fun clearProfileMessage() {
        _state.update { it.copy(profileMessage = null) }
    }

    fun dismissProfileImportSummary() {
        _state.update { it.copy(profileImportSummary = null) }
    }

    fun exportCurrentProfileToFile(profileName: String, onExportReady: (java.io.File) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val installed = fileManager.listInstalledMods()
                val json = ModProfileBundleManager.exportCurrentSetup(profileName, installed)
                val outDir = java.io.File(context.cacheDir, "shared_profiles").apply { mkdirs() }
                outDir.listFiles()?.forEach { it.delete() }
                val safeName = profileName.replace(Regex("""[^a-zA-Z0-9._-]"""), "_").ifBlank { "profile" }
                val outFile = java.io.File(outDir, "$safeName.sdvmods.json")
                outFile.writeText(json)
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    onExportReady(outFile)
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to export profile bundle", e)
                _state.update { it.copy(profileMessage = e.message ?: "Export failed") }
            }
        }
    }

    fun importProfileBundleFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isApplyingProfile = true) }
            try {
                val rawJson = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalArgumentException("Could not read file")
                val bundle = ModProfileBundleManager.parseBundle(rawJson).getOrThrow()
                val summary = ModProfileBundleManager.applyBundle(bundle, fileManager)
                val savedProfile = ModProfile(
                    name = bundle.profileName,
                    enabledModIds = bundle.mods.mapTo(mutableSetOf()) { it.uniqueID }
                )
                dataStore.saveProfile(savedProfile)
                val refreshedMods = fileManager.listInstalledMods()
                val diagnostics = analyzeModDiagnostics(refreshedMods)
                val profiles = dataStore.getProfiles()
                _state.update {
                    it.copy(
                        installedMods = refreshedMods,
                        diagnostics = diagnostics,
                        profiles = profiles,
                        activeProfileName = bundle.profileName,
                        isApplyingProfile = false,
                        profileImportSummary = summary
                    )
                }
                updateDisplayedMods()
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to import profile bundle", e)
                _state.update {
                    it.copy(
                        isApplyingProfile = false,
                        profileMessage = e.message ?: "Import failed"
                    )
                }
            }
        }
    }

    private fun detectActiveProfile(profiles: List<ModProfile>): String? {
        val currentEnabled = _state.value.installedMods
            .filter { it.enabled }
            .map { it.manifest.uniqueID }
            .toSet()

        return profiles.find { it.enabledModIds == currentEnabled }?.name
    }

    private fun updateDisplayedMods() {
        _state.update { state ->
            var mods = state.installedMods

            // Filter
            mods = when (state.filter) {
                ModFilter.ALL -> mods
                ModFilter.ENABLED -> mods.filter { it.enabled }
                ModFilter.DISABLED -> mods.filter { !it.enabled }
                ModFilter.HAS_UPDATE -> mods.filter { state.updates[it.manifest.uniqueID]?.hasUpdate == true }
                ModFilter.HAS_ISSUES -> mods.filter { mod ->
                    val diag = state.diagnostics[mod.manifest.uniqueID]
                    val compat = state.updates[mod.manifest.uniqueID]?.compatibilityStatus
                    (diag?.hasIssues == true) ||
                        compat == SmapiCompatibilityStatus.BROKEN ||
                        compat == SmapiCompatibilityStatus.OBSOLETE ||
                        compat == SmapiCompatibilityStatus.UNOFFICIAL
                }
            }

            // Search
            if (state.searchQuery.isNotBlank()) {
                val query = state.searchQuery.lowercase()
                mods = mods.filter {
                    it.manifest.name.lowercase().contains(query) ||
                        it.manifest.author.lowercase().contains(query) ||
                        it.manifest.uniqueID.lowercase().contains(query)
                }
            }

            // Sort
            mods = when (state.sortOrder) {
                ModSortOrder.NAME -> mods.sortedBy { it.manifest.name.lowercase() }
                ModSortOrder.AUTHOR -> mods.sortedBy { it.manifest.author.lowercase() }
                ModSortOrder.STATUS -> mods.sortedWith(
                    compareByDescending<InstalledMod> { it.enabled }
                        .thenBy { it.manifest.name.lowercase() }
                )
            }

            state.copy(displayedMods = mods)
        }
    }
}
