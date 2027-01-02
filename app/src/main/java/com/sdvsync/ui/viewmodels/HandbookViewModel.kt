package com.sdvsync.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sdvsync.logging.AppLogger
import com.sdvsync.saves.PerfectionCalculator
import com.sdvsync.saves.PerfectionReport
import com.sdvsync.saves.SaveFileData
import com.sdvsync.saves.SaveFileManager
import com.sdvsync.saves.SaveFileParser
import com.sdvsync.saves.SaveMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HandbookSaveOption(val folderName: String, val metadata: SaveMetadata)

data class HandbookState(
    val isLoading: Boolean = false,
    val availableSaves: List<HandbookSaveOption> = emptyList(),
    val selectedFolderName: String? = null,
    val saveData: SaveFileData? = null,
    val perfectionReport: PerfectionReport? = null,
    val error: String? = null
)

class HandbookViewModel(private val saveFileManager: SaveFileManager, private val saveFileParser: SaveFileParser) :
    ViewModel() {

    companion object {
        private const val TAG = "HandbookVM"
    }

    private val _state = MutableStateFlow(HandbookState())
    val state: StateFlow<HandbookState> = _state.asStateFlow()

    private var hasLoadedOnce = false

    fun loadIfNeeded() {
        if (hasLoadedOnce && _state.value.saveData != null) return
        reload()
    }

    fun reload(preferredFolder: String? = _state.value.selectedFolderName) {
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                val localSaves = runCatching { saveFileManager.listLocalSaves() }.getOrDefault(emptyList())
                val options = localSaves.mapNotNull { local ->
                    local.metadata?.let { meta -> HandbookSaveOption(local.folderName, meta) }
                }.sortedByDescending { it.metadata.daysPlayed }

                if (options.isEmpty()) {
                    hasLoadedOnce = true
                    _state.update {
                        it.copy(
                            isLoading = false,
                            availableSaves = emptyList(),
                            selectedFolderName = null,
                            saveData = null,
                            perfectionReport = null
                        )
                    }
                    return@launch
                }

                val chosen = options.find { it.folderName == preferredFolder } ?: options.first()
                val files = saveFileManager.readLocalSave(chosen.folderName)
                val mainBytes = files[chosen.folderName]
                val parsed = mainBytes?.let { saveFileParser.parse(it) }
                val report = parsed?.let { PerfectionCalculator.calculate(it) }

                hasLoadedOnce = true
                _state.update {
                    it.copy(
                        isLoading = false,
                        availableSaves = options,
                        selectedFolderName = chosen.folderName,
                        saveData = parsed,
                        perfectionReport = report
                    )
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to load handbook save data", e)
                _state.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun selectSave(folderName: String) {
        if (folderName == _state.value.selectedFolderName && _state.value.saveData != null) return
        reload(preferredFolder = folderName)
    }
}
