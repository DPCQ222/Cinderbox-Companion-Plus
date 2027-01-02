package com.sdvsync.ui.viewmodels

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sdvsync.logging.AppLogger
import com.sdvsync.runtime.JunimoHostBridge
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class SmapiReleaseInfo(val version: String, val downloadUrl: String, val assetName: String, val sizeBytes: Long)

data class SmapiEngineUiState(
    val isCheckingUpdate: Boolean = false,
    val latestRelease: SmapiReleaseInfo? = null,
    val updateCheckError: String? = null,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class SmapiEngineViewModel(private val context: Context, private val httpClient: OkHttpClient) : ViewModel() {

    companion object {
        private const val TAG = "SmapiEngineViewModel"
        private const val SMAPI_ANDROID_RELEASES_API =
            "https://api.github.com/repos/NRTnarathip/SMAPI-Android/releases?per_page=8"
    }

    private val _uiState = MutableStateFlow(SmapiEngineUiState())
    val uiState: StateFlow<SmapiEngineUiState> = _uiState.asStateFlow()

    val hostState = JunimoHostBridge.hostState
    val lastOperationResult = JunimoHostBridge.lastOperationResult

    init {
        checkLatestSmapiRelease()
    }

    fun refreshHostState() {
        JunimoHostBridge.refreshHostState(context)
    }

    fun checkLatestSmapiRelease() {
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true, updateCheckError = null) }
            try {
                val release = withContext(Dispatchers.IO) { fetchLatestSmapiRelease() }
                _uiState.update {
                    it.copy(
                        isCheckingUpdate = false,
                        latestRelease = release,
                        updateCheckError = if (release == null) "未找到可用的 SMAPI Android 压缩包" else null
                    )
                }
            } catch (e: Exception) {
                AppLogger.w(TAG, "Failed to check latest SMAPI release", e)
                _uiState.update {
                    it.copy(
                        isCheckingUpdate = false,
                        updateCheckError = "检查更新失败，请检查网络连接"
                    )
                }
            }
        }
    }

    fun downloadAndInstallLatest() {
        val release = _uiState.value.latestRelease
        if (release == null) {
            checkLatestSmapiRelease()
            return
        }
        if (_uiState.value.isDownloading) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = 0f,
                    statusMessage = "正在下载 SMAPI ${release.version}…",
                    errorMessage = null
                )
            }
            try {
                val zipFile = withContext(Dispatchers.IO) {
                    downloadAssetToCache(release.downloadUrl, "smapi_android_latest.zip") { progress ->
                        _uiState.update { it.copy(downloadProgress = progress) }
                    }
                }
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = 1f,
                        statusMessage = "下载完成，正在校验并安装 SMAPI 核心…"
                    )
                }
                if (!JunimoHostBridge.installSmapiFromZip(context, zipFile)) {
                    _uiState.update {
                        it.copy(
                            statusMessage = null,
                            errorMessage = "无法调用内置 SMAPI 安装器"
                        )
                    }
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to download SMAPI zip", e)
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        statusMessage = null,
                        errorMessage = "下载失败：${e.message ?: "网络异常"}"
                    )
                }
            }
        }
    }

    fun installFromLocalZipUri(uri: Uri) {
        if (_uiState.value.isDownloading) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = 0f,
                    statusMessage = "正在读取本地 SMAPI 压缩包…",
                    errorMessage = null
                )
            }
            try {
                val target = withContext(Dispatchers.IO) {
                    val dest = File(context.cacheDir, "smapi_local_import.zip")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(dest).use { output ->
                            input.copyTo(output)
                        }
                    } ?: throw IllegalStateException("无法读取所选文件")
                    dest
                }
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        statusMessage = "正在校验并安装本地 SMAPI 核心…"
                    )
                }
                if (!JunimoHostBridge.installSmapiFromZip(context, target)) {
                    _uiState.update {
                        it.copy(statusMessage = null, errorMessage = "无法调用内置 SMAPI 安装器")
                    }
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to import local SMAPI zip", e)
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        statusMessage = null,
                        errorMessage = "读取失败：${e.message ?: "未知错误"}"
                    )
                }
            }
        }
    }

    fun uninstallSmapi() {
        _uiState.update { it.copy(statusMessage = "正在卸载 SMAPI 核心…", errorMessage = null) }
        JunimoHostBridge.uninstallSmapi(context)
    }

    fun clearBannerMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
        JunimoHostBridge.consumeOperationResult()
    }

    private fun fetchLatestSmapiRelease(): SmapiReleaseInfo? {
        val req = Request.Builder()
            .url(SMAPI_ANDROID_RELEASES_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "JunimoBox-Android")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("GitHub API HTTP ${resp.code}")
            }
            val body = resp.body?.string().orEmpty()
            val array = org.json.JSONArray(body)
            for (rIdx in 0 until array.length()) {
                val json = array.getJSONObject(rIdx)
                val tag = json.optString("tag_name", "").trim()
                val cleanVersion = Regex("""\d+(?:\.\d+)+""").find(tag)?.value ?: tag.removePrefix("v")
                val assets = json.optJSONArray("assets") ?: continue
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    val url = asset.optString("browser_download_url", "")
                    if (name.endsWith(".zip", ignoreCase = true) && url.isNotBlank()) {
                        return SmapiReleaseInfo(
                            version = cleanVersion,
                            downloadUrl = url,
                            assetName = name,
                            sizeBytes = asset.optLong("size", 0L)
                        )
                    }
                }
            }
            return null
        }
    }

    private fun downloadAssetToCache(url: String, fileName: String, onProgress: (Float) -> Unit): File {
        val dest = File(context.cacheDir, fileName)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "JunimoBox-Android")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            val body = resp.body ?: throw IllegalStateException("响应体为空")
            val total = body.contentLength()
            body.byteStream().use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var readTotal = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        readTotal += n
                        if (total > 0) {
                            onProgress((readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        }
        return dest
    }
}
