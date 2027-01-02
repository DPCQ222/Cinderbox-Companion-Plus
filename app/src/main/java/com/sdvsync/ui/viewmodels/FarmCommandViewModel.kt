package com.sdvsync.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sdvsync.logging.AppLogger
import com.sdvsync.saves.DataIntegrity
import com.sdvsync.saves.FarmSnapshot
import com.sdvsync.saves.FarmStateParser
import com.sdvsync.saves.SaveFileManager
import com.sdvsync.saves.SaveIntegrityUtil
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FarmDataStatus {
    NO_SAVE,
    PARSING,
    UPDATED,
    CACHED,
    ERROR
}

data class FarmCommandState(
    val status: FarmDataStatus = FarmDataStatus.NO_SAVE,
    val saveFolderName: String? = null,
    val snapshot: FarmSnapshot? = null,
    val lastParsedAtMs: Long? = null,
    val errorMessage: String? = null
)

/**
 * Strictly read-only ViewModel managing asynchronous background farm parsing and SHA-256 keyed cache.
 * Never performs XML parsing on the main thread and never writes to save files.
 */
class FarmCommandViewModel(private val saveFileManager: SaveFileManager) : ViewModel() {

    companion object {
        private const val TAG = "FarmCommandVM"
        private val snapshotCache = ConcurrentHashMap<String, FarmSnapshot>()

        fun getCachedSnapshot(folderName: String): FarmSnapshot? = snapshotCache[folderName]
    }

    private val _state = MutableStateFlow(FarmCommandState())
    val state: StateFlow<FarmCommandState> = _state.asStateFlow()

    private val _statesBySave = MutableStateFlow<Map<String, FarmCommandState>>(emptyMap())
    val statesBySave: StateFlow<Map<String, FarmCommandState>> = _statesBySave.asStateFlow()

    fun loadForSaves(folderNames: List<String>, forceRefresh: Boolean = false) {
        folderNames.distinct().forEach { folderName ->
            loadForSaveInMap(folderName, forceRefresh = forceRefresh)
        }
    }

    fun loadForSaveInMap(folderName: String, forceRefresh: Boolean = false) {
        if (folderName.isBlank()) return
        val cached = snapshotCache[folderName]
        val existing = _statesBySave.value[folderName]
        if (!forceRefresh && cached != null && existing?.status == FarmDataStatus.UPDATED) {
            return
        }

        _statesBySave.update { map ->
            map + (
                folderName to FarmCommandState(
                    saveFolderName = folderName,
                    status = if (cached != null) FarmDataStatus.CACHED else FarmDataStatus.PARSING,
                    snapshot = cached ?: existing?.snapshot,
                    lastParsedAtMs = cached?.parsedAtEpochMs ?: existing?.lastParsedAtMs
                )
                )
        }

        viewModelScope.launch(Dispatchers.IO) {
            val resultState = parseSingleSaveReadOnly(folderName, cached, forceRefresh)
            _statesBySave.update { map -> map + (folderName to resultState) }
            if (_state.value.saveFolderName == folderName || _state.value.saveFolderName == null) {
                _state.value = resultState
            }
        }
    }

    private suspend fun parseSingleSaveReadOnly(
        folderName: String,
        cached: FarmSnapshot?,
        forceRefresh: Boolean
    ): FarmCommandState = try {
        val localSave = runCatching {
            saveFileManager.listLocalSaves().firstOrNull { it.folderName == folderName }
        }.getOrNull()

        val directMainFile = localSave?.directory?.let { File(it, folderName) }
        val snapshot: FarmSnapshot = if (directMainFile != null &&
            directMainFile.isFile &&
            directMainFile.canRead()
        ) {
            val currentSha = SaveIntegrityUtil.sha256Hex(directMainFile)
            if (!forceRefresh && cached != null && cached.sourceSha256 == currentSha) {
                return FarmCommandState(
                    saveFolderName = folderName,
                    status = FarmDataStatus.UPDATED,
                    snapshot = cached,
                    lastParsedAtMs = cached.parsedAtEpochMs
                )
            }
            FarmStateParser.parseFileReadOnly(directMainFile)
        } else {
            val files = saveFileManager.readLocalSave(folderName)
            val mainBytes = files[folderName]
            if (mainBytes == null) {
                return if (cached != null) {
                    FarmCommandState(
                        saveFolderName = folderName,
                        status = FarmDataStatus.CACHED,
                        snapshot = cached,
                        lastParsedAtMs = cached.parsedAtEpochMs,
                        errorMessage = "Save file not found locally; showing cached data"
                    )
                } else {
                    FarmCommandState(saveFolderName = folderName, status = FarmDataStatus.NO_SAVE)
                }
            }
            val currentSha = SaveIntegrityUtil.sha256Hex(mainBytes)
            if (!forceRefresh && cached != null && cached.sourceSha256 == currentSha) {
                return FarmCommandState(
                    saveFolderName = folderName,
                    status = FarmDataStatus.UPDATED,
                    snapshot = cached,
                    lastParsedAtMs = cached.parsedAtEpochMs
                )
            }
            FarmStateParser.parseBytesReadOnly(
                rawData = mainBytes,
                dataSource = folderName,
                precomputedSha256 = currentSha
            )
        }

        if (snapshot.integrity == DataIntegrity.ERROR) {
            AppLogger.w(TAG, "Farm parse failed for $folderName: ${snapshot.errorMessage}")
            if (cached != null) {
                FarmCommandState(
                    saveFolderName = folderName,
                    status = FarmDataStatus.CACHED,
                    snapshot = cached,
                    lastParsedAtMs = cached.parsedAtEpochMs,
                    errorMessage = snapshot.errorMessage
                )
            } else {
                FarmCommandState(
                    saveFolderName = folderName,
                    status = FarmDataStatus.ERROR,
                    errorMessage = snapshot.errorMessage ?: "Parse error"
                )
            }
        } else {
            snapshotCache[folderName] = snapshot
            FarmCommandState(
                saveFolderName = folderName,
                status = FarmDataStatus.UPDATED,
                snapshot = snapshot,
                lastParsedAtMs = snapshot.parsedAtEpochMs
            )
        }
    } catch (e: Exception) {
        AppLogger.e(TAG, "Unexpected farm command load failure for $folderName", e)
        if (cached != null) {
            FarmCommandState(
                saveFolderName = folderName,
                status = FarmDataStatus.CACHED,
                snapshot = cached,
                lastParsedAtMs = cached.parsedAtEpochMs,
                errorMessage = e.message
            )
        } else {
            FarmCommandState(
                saveFolderName = folderName,
                status = FarmDataStatus.ERROR,
                errorMessage = e.message ?: "Parse error"
            )
        }
    }

    fun loadForSave(folderName: String?, forceRefresh: Boolean = false) {
        if (folderName.isNullOrBlank()) {
            _state.value = FarmCommandState(status = FarmDataStatus.NO_SAVE)
            return
        }

        val cached = snapshotCache[folderName]
        if (!forceRefresh &&
            cached != null &&
            _state.value.saveFolderName == folderName &&
            _state.value.status == FarmDataStatus.UPDATED
        ) {
            return
        }

        // Immediately show cached snapshot if available while checking freshness in background
        _state.update {
            it.copy(
                saveFolderName = folderName,
                status = if (cached != null) FarmDataStatus.CACHED else FarmDataStatus.PARSING,
                snapshot = cached ?: it.snapshot.takeIf { s -> it.saveFolderName == folderName },
                lastParsedAtMs = cached?.parsedAtEpochMs ?: it.lastParsedAtMs,
                errorMessage = null
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                // Attempt direct read-only file lookup first (enables before/after file SHA-256 verification)
                val localSave = runCatching {
                    saveFileManager.listLocalSaves().firstOrNull { it.folderName == folderName }
                }.getOrNull()

                val directMainFile = localSave?.directory?.let { File(it, folderName) }
                val snapshot: FarmSnapshot = if (directMainFile != null &&
                    directMainFile.isFile &&
                    directMainFile.canRead()
                ) {
                    val currentSha = SaveIntegrityUtil.sha256Hex(directMainFile)
                    if (!forceRefresh && cached != null && cached.sourceSha256 == currentSha) {
                        _state.update {
                            it.copy(
                                status = FarmDataStatus.UPDATED,
                                snapshot = cached,
                                lastParsedAtMs = cached.parsedAtEpochMs,
                                errorMessage = null
                            )
                        }
                        return@launch
                    }
                    FarmStateParser.parseFileReadOnly(directMainFile)
                } else {
                    val files = saveFileManager.readLocalSave(folderName)
                    val mainBytes = files[folderName]
                    if (mainBytes == null) {
                        if (cached != null) {
                            _state.update {
                                it.copy(
                                    status = FarmDataStatus.CACHED,
                                    snapshot = cached,
                                    lastParsedAtMs = cached.parsedAtEpochMs,
                                    errorMessage = "Save file not found locally; showing cached data"
                                )
                            }
                        } else {
                            _state.update {
                                it.copy(
                                    status = FarmDataStatus.NO_SAVE,
                                    snapshot = null,
                                    errorMessage = null
                                )
                            }
                        }
                        return@launch
                    }
                    val currentSha = SaveIntegrityUtil.sha256Hex(mainBytes)
                    if (!forceRefresh && cached != null && cached.sourceSha256 == currentSha) {
                        _state.update {
                            it.copy(
                                status = FarmDataStatus.UPDATED,
                                snapshot = cached,
                                lastParsedAtMs = cached.parsedAtEpochMs,
                                errorMessage = null
                            )
                        }
                        return@launch
                    }
                    FarmStateParser.parseBytesReadOnly(
                        rawData = mainBytes,
                        dataSource = folderName,
                        precomputedSha256 = currentSha
                    )
                }

                if (snapshot.integrity == DataIntegrity.ERROR) {
                    AppLogger.w(TAG, "Farm parse failed for $folderName: ${snapshot.errorMessage}")
                    if (cached != null) {
                        _state.update {
                            it.copy(
                                status = FarmDataStatus.CACHED,
                                snapshot = cached,
                                lastParsedAtMs = cached.parsedAtEpochMs,
                                errorMessage = snapshot.errorMessage
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                status = FarmDataStatus.ERROR,
                                snapshot = null,
                                errorMessage = snapshot.errorMessage ?: "Parse error"
                            )
                        }
                    }
                } else {
                    snapshotCache[folderName] = snapshot
                    _state.update {
                        it.copy(
                            status = FarmDataStatus.UPDATED,
                            snapshot = snapshot,
                            lastParsedAtMs = snapshot.parsedAtEpochMs,
                            errorMessage = null
                        )
                    }
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Unexpected farm command load failure for $folderName", e)
                if (cached != null) {
                    _state.update {
                        it.copy(
                            status = FarmDataStatus.CACHED,
                            snapshot = cached,
                            lastParsedAtMs = cached.parsedAtEpochMs,
                            errorMessage = e.message
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            status = FarmDataStatus.ERROR,
                            snapshot = null,
                            errorMessage = e.message ?: "Parse error"
                        )
                    }
                }
            }
        }
    }
}
