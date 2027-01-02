package com.sdvsync.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sdvsync.cinderbox.SmapiDiagnosticItem
import com.sdvsync.cinderbox.SmapiLogAnalyzer
import com.sdvsync.cinderbox.SmapiLogLevel
import com.sdvsync.cinderbox.SmapiLogLine
import com.sdvsync.cinderbox.SmapiLogService
import com.sdvsync.cinderbox.SmapiModTiming
import com.sdvsync.cinderbox.parseSmapiLogLines
import com.sdvsync.logging.AppLogger
import com.sdvsync.mods.ModFileManager
import com.sdvsync.mods.ModNexusResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SmapiLogFilter { ALL, ERRORS, WARNINGS }

data class SmapiLogState(
    val isLoading: Boolean = true,
    val logFilePath: String? = null,
    val rawText: String = "",
    val allLines: List<SmapiLogLine> = emptyList(),
    val filteredLines: List<SmapiLogLine> = emptyList(),
    val diagnostics: List<SmapiDiagnosticItem> = emptyList(),
    val slowMods: List<SmapiModTiming> = emptyList(),
    val errorCount: Int = 0,
    val warnCount: Int = 0,
    val filter: SmapiLogFilter = SmapiLogFilter.ALL,
    val searchQuery: String = "",
    val isUploading: Boolean = false,
    val uploadedUrl: String? = null,
    val uploadError: String? = null
)

class SmapiLogViewModel(
    private val logService: SmapiLogService,
    private val modFileManager: ModFileManager,
    private val nexusResolver: ModNexusResolver
) : ViewModel() {

    companion object {
        private const val TAG = "SmapiLogVM"
    }

    private val _state = MutableStateFlow(SmapiLogState())
    val state: StateFlow<SmapiLogState> = _state.asStateFlow()

    init {
        loadLog()
    }

    fun loadLog() {
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isLoading = true, uploadError = null) }
            try {
                val result = logService.readLatestLog()
                if (result == null) {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            logFilePath = null,
                            rawText = "",
                            allLines = emptyList(),
                            filteredLines = emptyList(),
                            diagnostics = emptyList(),
                            errorCount = 0,
                            warnCount = 0
                        )
                    }
                    return@launch
                }

                val (file, text) = result
                val lines = parseSmapiLogLines(text)
                val errors = lines.count { it.level == SmapiLogLevel.ERROR }
                val warns = lines.count { it.level == SmapiLogLevel.WARN }
                val installedMods = runCatching { modFileManager.listInstalledMods() }.getOrDefault(emptyList())
                val diagnostics = SmapiLogAnalyzer.analyze(text, installedMods)
                val slowMods = SmapiLogAnalyzer.analyzeStartupTimings(text)

                _state.update {
                    it.copy(
                        isLoading = false,
                        logFilePath = file.absolutePath,
                        rawText = text,
                        allLines = lines,
                        diagnostics = diagnostics,
                        slowMods = slowMods,
                        errorCount = errors,
                        warnCount = warns
                    )
                }
                applyFilters()
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to read SMAPI log", e)
                _state.update { it.copy(isLoading = false, uploadError = e.message) }
            }
        }
    }

    fun setFilter(filter: SmapiLogFilter) {
        _state.update { it.copy(filter = filter) }
        applyFilters()
    }

    fun setSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
        applyFilters()
    }

    fun uploadLog() {
        val raw = _state.value.rawText
        if (raw.isBlank() || _state.value.isUploading) return

        viewModelScope.launch {
            _state.update { it.copy(isUploading = true, uploadError = null) }
            val result = logService.uploadToSmapiLogParser(raw)
            result.fold(
                onSuccess = { url ->
                    _state.update { it.copy(isUploading = false, uploadedUrl = url) }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(isUploading = false, uploadError = err.message ?: "Upload failed")
                    }
                }
            )
        }
    }

    fun resolveDependencyNexusId(uniqueId: String, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val resolved = nexusResolver.resolveNexusId(uniqueId)
            onResult(resolved)
        }
    }

    private fun applyFilters() {
        _state.update { state ->
            var lines = when (state.filter) {
                SmapiLogFilter.ALL -> state.allLines
                SmapiLogFilter.ERRORS -> state.allLines.filter { it.level == SmapiLogLevel.ERROR }
                SmapiLogFilter.WARNINGS -> state.allLines.filter {
                    it.level == SmapiLogLevel.ERROR || it.level == SmapiLogLevel.WARN
                }
            }
            if (state.searchQuery.isNotBlank()) {
                val query = state.searchQuery.lowercase()
                lines = lines.filter { it.text.lowercase().contains(query) }
            }
            state.copy(filteredLines = lines)
        }
    }
}
