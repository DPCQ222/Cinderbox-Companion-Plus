package com.sdvsync.runtime

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.sdvsync.logging.AppLogger
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EmbeddedHostState(
    val isEmbeddedHost: Boolean = false,
    val smapiInstalled: Boolean = false,
    val smapiSupported: Boolean = false,
    val smapiVersion: String = "",
    val gameInstalled: Boolean = false,
    val gameSupported: Boolean = false,
    val gameVersion: String = "",
    val gameStoreName: String = "",
    val externalFilesDir: String? = null
) {
    val isReadyToLaunch: Boolean
        get() = isEmbeddedHost && gameInstalled && gameSupported && smapiInstalled && smapiSupported
}

data class EngineOperationResult(
    val success: Boolean,
    val message: String,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class GameProcessLifecycleState {
    STOPPED,
    PREPARING,
    STARTING,
    RUNNING,
    STOPPING,
    CRASHED,
    RECOVERING
}

data class GameLifecycleInfo(
    val state: GameProcessLifecycleState = GameProcessLifecycleState.STOPPED,
    val pid: Int = -1,
    val lastError: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

sealed class LaunchPrecheckResult {
    data object Ready : LaunchPrecheckResult()
    data object NotEmbeddedHost : LaunchPrecheckResult()
    data object GameMissing : LaunchPrecheckResult()
    data class GameVersionTooOld(val currentVersion: String, val minVersion: String = "1.6.15.2") :
        LaunchPrecheckResult()
    data object SmapiMissing : LaunchPrecheckResult()
    data class SmapiOutdated(val currentVersion: String) : LaunchPrecheckResult()
}

/**
 * Runtime bridge between the Kotlin Jetpack Compose UI (`Junimo Box / 祝尼魔工坊`)
 * and the embedded `.NET 9 Android` SMAPI host runtime inside the unified APK.
 */
object JunimoHostBridge {

    private const val TAG = "JunimoHostBridge"

    const val ACTION_LAUNCH_SMAPI_GAME = "com.sdvsync.plus.ACTION_LAUNCH_SMAPI_GAME"
    const val ACTION_OPEN_SMAPI_MANAGER = "com.sdvsync.plus.ACTION_OPEN_SMAPI_MANAGER"
    const val ACTION_INSTALL_SMAPI_ZIP = "com.sdvsync.plus.ACTION_INSTALL_SMAPI_ZIP"
    const val ACTION_UNINSTALL_SMAPI = "com.sdvsync.plus.ACTION_UNINSTALL_SMAPI"
    const val ACTION_REFRESH_HOST_STATE = "com.sdvsync.plus.ACTION_REFRESH_HOST_STATE"
    const val EXTRA_ZIP_PATH = "extra_zip_path"

    private val _hostState = MutableStateFlow(EmbeddedHostState())
    val hostState: StateFlow<EmbeddedHostState> = _hostState.asStateFlow()

    private val _lastOperationResult = MutableStateFlow<EngineOperationResult?>(null)
    val lastOperationResult: StateFlow<EngineOperationResult?> = _lastOperationResult.asStateFlow()

    private val _gameLifecycle = MutableStateFlow(GameLifecycleInfo())
    val gameLifecycle: StateFlow<GameLifecycleInfo> = _gameLifecycle.asStateFlow()

    val isEmbeddedSmapiHost: Boolean
        get() = _hostState.value.isEmbeddedHost

    val embeddedSmapiVersion: String
        get() = _hostState.value.smapiVersion

    val installedGameVersion: String
        get() = _hostState.value.gameVersion

    val hostExternalFilesDir: String?
        get() = _hostState.value.externalFilesDir

    @Volatile
    var isGameSessionActive: Boolean = false
        private set

    @JvmStatic
    fun configureEmbeddedHost(
        enabled: Boolean,
        smapiVersion: String?,
        gameVersion: String?,
        externalFilesDir: String?
    ) {
        val cleanSmapi = smapiVersion?.trim().orEmpty()
        val cleanGame = gameVersion?.trim().orEmpty()
        configureEmbeddedHostDetailed(
            enabled = enabled,
            smapiInstalled = cleanSmapi.isNotEmpty() && !cleanSmapi.startsWith("0.0.0"),
            smapiSupported = cleanSmapi.isNotEmpty() && !cleanSmapi.startsWith("0.0.0"),
            smapiVersion = cleanSmapi,
            gameInstalled = cleanGame.isNotEmpty() && !cleanGame.startsWith("0.0.0"),
            gameSupported = cleanGame.isNotEmpty() && !cleanGame.startsWith("0.0.0"),
            gameVersion = cleanGame,
            gameStoreName = "",
            externalFilesDir = externalFilesDir
        )
    }

    @JvmStatic
    fun configureEmbeddedHostDetailed(
        enabled: Boolean,
        smapiInstalled: Boolean,
        smapiSupported: Boolean,
        smapiVersion: String?,
        gameInstalled: Boolean,
        gameSupported: Boolean,
        gameVersion: String?,
        gameStoreName: String?,
        externalFilesDir: String?
    ) {
        val state = EmbeddedHostState(
            isEmbeddedHost = enabled,
            smapiInstalled = smapiInstalled,
            smapiSupported = smapiSupported,
            smapiVersion = smapiVersion?.trim().orEmpty(),
            gameInstalled = gameInstalled,
            gameSupported = gameSupported,
            gameVersion = gameVersion?.trim().orEmpty(),
            gameStoreName = gameStoreName?.trim().orEmpty(),
            externalFilesDir = externalFilesDir?.takeIf { it.isNotBlank() }
        )
        _hostState.value = state
        AppLogger.i(
            TAG,
            "Embedded SMAPI host configured: enabled=$enabled, smapi=${state.smapiVersion} " +
                "(installed=$smapiInstalled), game=${state.gameVersion} (installed=$gameInstalled, ok=$gameSupported)"
        )
    }

    @JvmStatic
    fun notifyEngineOperationResult(success: Boolean, message: String?) {
        _lastOperationResult.value = EngineOperationResult(
            success = success,
            message = message?.trim().orEmpty()
        )
    }

    fun consumeOperationResult() {
        _lastOperationResult.value = null
    }

    @JvmStatic
    fun setGameSessionActive(active: Boolean) {
        isGameSessionActive = active
    }

    @JvmStatic
    fun updateGameLifecycleState(stateName: String?, pid: Int, error: String?) {
        val parsed = runCatching {
            GameProcessLifecycleState.valueOf(stateName?.trim()?.uppercase() ?: "STOPPED")
        }.getOrDefault(GameProcessLifecycleState.STOPPED)
        _gameLifecycle.value = GameLifecycleInfo(
            state = parsed,
            pid = pid,
            lastError = error?.trim().orEmpty(),
            updatedAtMs = System.currentTimeMillis()
        )
        isGameSessionActive = parsed == GameProcessLifecycleState.PREPARING ||
            parsed == GameProcessLifecycleState.STARTING ||
            parsed == GameProcessLifecycleState.RUNNING ||
            parsed == GameProcessLifecycleState.STOPPING
        AppLogger.i(TAG, "Game lifecycle -> $parsed (pid=$pid, active=$isGameSessionActive)")
    }

    fun precheckLaunch(): LaunchPrecheckResult {
        val s = _hostState.value
        if (!s.isEmbeddedHost) return LaunchPrecheckResult.NotEmbeddedHost
        if (!s.gameInstalled) return LaunchPrecheckResult.GameMissing
        if (!s.gameSupported) return LaunchPrecheckResult.GameVersionTooOld(s.gameVersion)
        if (!s.smapiInstalled) return LaunchPrecheckResult.SmapiMissing
        if (!s.smapiSupported) return LaunchPrecheckResult.SmapiOutdated(s.smapiVersion)
        return LaunchPrecheckResult.Ready
    }

    fun resolveExternalFilesDir(context: Context): File? {
        hostExternalFilesDir?.let { path ->
            return File(path)
        }
        return context.getExternalFilesDir(null)
    }

    fun savesDir(context: Context): File? = resolveExternalFilesDir(context)?.let { File(it, "Saves") }

    fun modsDir(context: Context): File? = resolveExternalFilesDir(context)?.let { File(it, "Mods") }

    fun errorLogsDir(context: Context): File? = resolveExternalFilesDir(context)?.let { File(it, "ErrorLogs") }

    fun launchEmbeddedGame(context: Context): Boolean = startBridgeAction(context, ACTION_LAUNCH_SMAPI_GAME)

    fun openEmbeddedSmapiManager(context: Context): Boolean = startBridgeAction(context, ACTION_OPEN_SMAPI_MANAGER)

    fun refreshHostState(context: Context): Boolean = sendHostCommandBroadcast(context, ACTION_REFRESH_HOST_STATE)

    fun uninstallSmapi(context: Context): Boolean = sendHostCommandBroadcast(context, ACTION_UNINSTALL_SMAPI)

    fun installSmapiFromZip(context: Context, zipFile: File): Boolean {
        if (!isEmbeddedSmapiHost) return false
        return try {
            val intent = Intent(ACTION_INSTALL_SMAPI_ZIP).apply {
                setPackage(context.packageName)
                putExtra(EXTRA_ZIP_PATH, zipFile.absolutePath)
            }
            context.sendBroadcast(intent)
            true
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to broadcast SMAPI zip install", e)
            false
        }
    }

    /**
     * Open the official Play Store or Galaxy Store page for Stardew Valley updates.
     */
    fun openOfficialStoreUpdate(context: Context): Boolean {
        val isSamsung = _hostState.value.gameStoreName.contains("Galaxy", ignoreCase = true)
        val pkg = if (isSamsung) {
            "com.chucklefish.stardewvalleysamsung"
        } else {
            "com.chucklefish.stardewvalley"
        }
        val uris = if (isSamsung) {
            listOf(
                Uri.parse("samsungapps://ProductDetail/$pkg"),
                Uri.parse("https://galaxystore.samsung.com/detail/$pkg")
            )
        } else {
            listOf(
                Uri.parse("market://details?id=$pkg"),
                Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
            )
        }
        for (uri in uris) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return true
            } catch (_: Exception) {
                // Try next URI
            }
        }
        return false
    }

    private fun sendHostCommandBroadcast(context: Context, action: String): Boolean {
        if (!isEmbeddedSmapiHost) return false
        return try {
            val intent = Intent(action).apply {
                setPackage(context.packageName)
            }
            context.sendBroadcast(intent)
            true
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to send host command broadcast $action", e)
            false
        }
    }

    private fun startBridgeAction(context: Context, action: String): Boolean {
        if (!isEmbeddedSmapiHost) return false
        return try {
            val intent = Intent(action).apply {
                setPackage(context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to start bridge action $action", e)
            false
        }
    }
}
