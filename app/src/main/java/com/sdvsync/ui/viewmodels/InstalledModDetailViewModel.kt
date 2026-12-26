package com.sdvsync.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sdvsync.logging.AppLogger
import com.sdvsync.mods.ConfigFormField
import com.sdvsync.mods.ModConfigEditor
import com.sdvsync.mods.ModConfigFormParser
import com.sdvsync.mods.ModDataStore
import com.sdvsync.mods.ModFileManager
import com.sdvsync.mods.ModMetadata
import com.sdvsync.mods.api.NexusModSource
import com.sdvsync.mods.api.SmapiUpdateChecker
import com.sdvsync.mods.models.InstalledMod
import com.sdvsync.mods.models.ModUpdateInfo
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class InstalledModDetailState(
    val mod: InstalledMod? = null,
    val isLoading: Boolean = true,
    val showRemoveDialog: Boolean = false,
    val removed: Boolean = false,
    val updateInfo: ModUpdateInfo? = null,
    val metadata: ModMetadata? = null,
    val isCheckingUpdate: Boolean = false,
    val hasConfigFile: Boolean = false,
    val hasConfigBackup: Boolean = false,
    val showConfigEditor: Boolean = false,
    val configFormMode: Boolean = true,
    val configFormFields: List<ConfigFormField> = emptyList(),
    val configText: String = "",
    val configError: String? = null,
    val configSavedMessage: String? = null
)

class InstalledModDetailViewModel(
    private val fileManager: ModFileManager,
    private val dataStore: ModDataStore,
    private val updateChecker: SmapiUpdateChecker,
    private val nexusSource: NexusModSource,
    private val uniqueId: String
) : ViewModel() {

    companion object {
        private const val TAG = "InstalledModDetailVM"
    }

    private val _state = MutableStateFlow(InstalledModDetailState())
    val state: StateFlow<InstalledModDetailState> = _state.asStateFlow()

    init {
        loadMod()
    }

    private fun loadMod() {
        viewModelScope.launch(Dispatchers.IO) {
            val mods = fileManager.listInstalledMods()
            val mod = mods.find { it.manifest.uniqueID.equals(uniqueId, ignoreCase = true) }
            val metadata = dataStore.getModMetadata(uniqueId)
            val updateCache = dataStore.getUpdateCache()
            val updateInfo = updateCache[uniqueId]
            val modDir = mod?.let { File(it.folderPath) }
            val hasConfig = modDir?.let { ModConfigEditor.hasConfig(it) } == true
            val hasBackup = modDir?.let { ModConfigEditor.hasBackup(it) } == true
            _state.update {
                it.copy(
                    mod = mod,
                    isLoading = false,
                    metadata = metadata,
                    updateInfo = updateInfo,
                    hasConfigFile = hasConfig,
                    hasConfigBackup = hasBackup
                )
            }
        }
    }

    fun toggleMod(enable: Boolean) {
        val mod = _state.value.mod ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val success = if (enable) {
                fileManager.enableMod(mod.folderName)
            } else {
                fileManager.disableMod(mod.folderName)
            }
            if (success) loadMod()
        }
    }

    fun showRemoveDialog() {
        _state.update { it.copy(showRemoveDialog = true) }
    }

    fun dismissRemoveDialog() {
        _state.update { it.copy(showRemoveDialog = false) }
    }

    fun confirmRemove() {
        val mod = _state.value.mod ?: return
        viewModelScope.launch(Dispatchers.IO) {
            if (fileManager.removeMod(mod.folderName)) {
                dataStore.removeModMetadata(mod.manifest.uniqueID)
                _state.update { it.copy(removed = true, showRemoveDialog = false) }
            }
        }
    }

    fun openConfigEditor() {
        val mod = _state.value.mod ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val modDir = File(mod.folderPath)
            val text = ModConfigEditor.readConfig(modDir).orEmpty()
            val fields = ModConfigFormParser.parseToFormFields(text).getOrDefault(emptyList())
            _state.update {
                it.copy(
                    showConfigEditor = true,
                    configFormMode = fields.isNotEmpty(),
                    configFormFields = fields,
                    configText = text,
                    configError = null,
                    hasConfigBackup = ModConfigEditor.hasBackup(modDir)
                )
            }
        }
    }

    fun dismissConfigEditor() {
        _state.update { it.copy(showConfigEditor = false, configError = null) }
    }

    fun setConfigFormMode(useForm: Boolean) {
        if (!useForm) {
            _state.update { it.copy(configFormMode = false, configError = null) }
            return
        }
        val parsed = ModConfigFormParser.parseToFormFields(_state.value.configText)
        parsed.fold(
            onSuccess = { fields ->
                _state.update {
                    it.copy(
                        configFormMode = true,
                        configFormFields = fields,
                        configError = null
                    )
                }
            },
            onFailure = { err ->
                _state.update {
                    it.copy(
                        configFormMode = false,
                        configError = err.message ?: "Invalid JSON"
                    )
                }
            }
        )
    }

    fun updateConfigFormField(field: ConfigFormField, newValue: String) {
        val updatedFields = _state.value.configFormFields.map {
            if (it.path == field.path) it.copy(value = newValue) else it
        }
        val updatedJson = ModConfigFormParser.applyFieldChange(_state.value.configText, field, newValue)
        updatedJson.fold(
            onSuccess = { json ->
                _state.update {
                    it.copy(
                        configFormFields = updatedFields,
                        configText = json,
                        configError = null
                    )
                }
            },
            onFailure = { err ->
                _state.update {
                    it.copy(
                        configFormFields = updatedFields,
                        configError = err.message ?: "Invalid value"
                    )
                }
            }
        )
    }

    fun updateConfigText(text: String) {
        _state.update { it.copy(configText = text, configError = null) }
    }

    fun formatConfigJson() {
        val result = ModConfigEditor.formatJson(_state.value.configText)
        result.fold(
            onSuccess = { formatted ->
                _state.update { it.copy(configText = formatted, configError = null) }
            },
            onFailure = { err ->
                _state.update { it.copy(configError = err.message ?: "Invalid JSON") }
            }
        )
    }

    fun saveConfig() {
        val mod = _state.value.mod ?: return
        val content = _state.value.configText
        viewModelScope.launch(Dispatchers.IO) {
            val modDir = File(mod.folderPath)
            val result = ModConfigEditor.saveConfig(modDir, content)
            result.fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            showConfigEditor = false,
                            configError = null,
                            hasConfigBackup = ModConfigEditor.hasBackup(modDir),
                            configSavedMessage = "config.json saved"
                        )
                    }
                },
                onFailure = { err ->
                    _state.update { it.copy(configError = err.message ?: "Failed to save config.json") }
                }
            )
        }
    }

    fun restoreConfigBackup() {
        val mod = _state.value.mod ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val modDir = File(mod.folderPath)
            val result = ModConfigEditor.restoreBackup(modDir)
            result.fold(
                onSuccess = { restored ->
                    val fields = ModConfigFormParser.parseToFormFields(restored).getOrDefault(emptyList())
                    _state.update {
                        it.copy(
                            configText = restored,
                            configFormFields = fields,
                            configError = null,
                            configSavedMessage = "config.json restored from backup"
                        )
                    }
                },
                onFailure = { err ->
                    _state.update { it.copy(configError = err.message ?: "Failed to restore backup") }
                }
            )
        }
    }

    fun clearConfigSavedMessage() {
        _state.update { it.copy(configSavedMessage = null) }
    }

    fun checkForUpdate() {
        val mod = _state.value.mod ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isCheckingUpdate = true) }
            try {
                val updates = updateChecker.checkForUpdates(listOf(mod))
                var info = updates[mod.manifest.uniqueID]

                // Fetch changelog from Nexus if source is a Nexus update key
                if (info != null && info.source.startsWith("Nexus:", ignoreCase = true)) {
                    val nexusModId = info.source.removePrefix("Nexus:").removePrefix("nexus:").trim()
                    try {
                        val files = nexusSource.getModFiles(nexusModId)
                        // Find file matching latest version, fall back to most recent primary file
                        val matchingFile = files.find {
                            it.modVersion == info!!.latestVersion || it.fileVersion == info!!.latestVersion
                        } ?: files.filter { it.isPrimary }.maxByOrNull { it.uploadedAt }
                        if (matchingFile?.changelogHtml != null) {
                            info = info.copy(changelogHtml = matchingFile.changelogHtml)
                        }
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "Failed to fetch Nexus changelog for mod $nexusModId", e)
                    }
                }

                _state.update { it.copy(updateInfo = info, isCheckingUpdate = false) }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Update check failed", e)
                _state.update { it.copy(isCheckingUpdate = false) }
            }
        }
    }
}
