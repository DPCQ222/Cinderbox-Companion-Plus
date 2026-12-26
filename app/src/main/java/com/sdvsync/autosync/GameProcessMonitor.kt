package com.sdvsync.autosync

import com.sdvsync.fileaccess.ShizukuFileAccess
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

enum class ProcessMonitorBackend {
    ROOT,
    SHIZUKU
}

/**
 * Monitors whether Stardew Valley or Cinderbox is running using either Root (`su`)
 * or Shizuku shell execution.
 */
class GameProcessMonitor {

    companion object {
        val MONITORED_PACKAGES = listOf(
            "com.game.cinderbox",
            "com.chucklefish.stardewvalley"
        )
        private const val POLL_INTERVAL_MS = 5000L

        internal fun buildPidofCommand(packages: List<String> = MONITORED_PACKAGES): String =
            packages.joinToString(" || ") { "pidof $it" }
    }

    private val _isGameRunning = MutableStateFlow(false)
    val isGameRunning: StateFlow<Boolean> = _isGameRunning.asStateFlow()

    private val monitorScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var monitorJob: Job? = null

    fun start(
        backend: ProcessMonitorBackend = ProcessMonitorBackend.ROOT,
        onGameStarted: () -> Unit = {},
        onGameStopped: () -> Unit = {}
    ) {
        if (monitorJob?.isActive == true) return

        monitorJob = monitorScope.launch {
            var wasRunning = false

            while (isActive) {
                val running = checkGameRunning(backend)
                _isGameRunning.value = running

                if (running && !wasRunning) {
                    onGameStarted()
                } else if (!running && wasRunning) {
                    // Wait briefly for save to finish writing
                    delay(3000)
                    onGameStopped()
                }

                wasRunning = running
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
        _isGameRunning.value = false
    }

    private fun checkGameRunning(backend: ProcessMonitorBackend): Boolean = when (backend) {
        ProcessMonitorBackend.ROOT -> checkViaRoot()
        ProcessMonitorBackend.SHIZUKU -> checkViaShizuku()
    }

    private fun checkViaRoot(): Boolean = try {
        val process = Runtime.getRuntime().exec(
            arrayOf("su", "-c", buildPidofCommand())
        )
        val output = process.inputStream.bufferedReader().readText().trim()
        process.waitFor()
        output.isNotEmpty()
    } catch (_: Exception) {
        false
    }

    private fun checkViaShizuku(): Boolean = try {
        if (!ShizukuFileAccess.isRunning() || !ShizukuFileAccess.isPermissionGranted()) {
            false
        } else {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply { isAccessible = true }
            val process = method.invoke(
                null,
                arrayOf("sh", "-c", buildPidofCommand()),
                null,
                null
            ) as Process
            val output = process.inputStream.bufferedReader().readText().trim()
            process.waitFor()
            output.isNotEmpty()
        }
    } catch (_: Exception) {
        false
    }
}
