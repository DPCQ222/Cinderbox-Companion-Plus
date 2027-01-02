package com.sdvsync.cinderbox

import android.content.Context
import com.sdvsync.logging.AppLogger
import com.sdvsync.runtime.JunimoHostBridge
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

enum class SmapiLogLevel {
    ERROR,
    WARN,
    INFO,
    TRACE,
    OTHER
}

data class SmapiLogLine(val lineNumber: Int, val level: SmapiLogLevel, val text: String)

internal fun parseSmapiLogLines(rawText: String): List<SmapiLogLine> {
    if (rawText.isBlank()) return emptyList()
    val lines = rawText.lines()
    var lastLevel = SmapiLogLevel.OTHER
    return lines.mapIndexed { idx, line ->
        val detected = detectSmapiLogLevel(line)
        val level = if (detected != SmapiLogLevel.OTHER) {
            lastLevel = detected
            detected
        } else if (line.startsWith("   ") || line.startsWith("\t")) {
            lastLevel
        } else {
            SmapiLogLevel.OTHER
        }
        SmapiLogLine(lineNumber = idx + 1, level = level, text = line)
    }
}

internal fun detectSmapiLogLevel(line: String): SmapiLogLevel {
    val header = Regex("""^\[\d{2}:\d{2}:\d{2}\s+(ERROR|WARN|ALERT|INFO|TRACE|DEBUG)\b""")
        .find(line)
        ?.groupValues
        ?.getOrNull(1)
        ?: return SmapiLogLevel.OTHER

    return when (header) {
        "ERROR" -> SmapiLogLevel.ERROR
        "WARN", "ALERT" -> SmapiLogLevel.WARN
        "INFO" -> SmapiLogLevel.INFO
        "TRACE", "DEBUG" -> SmapiLogLevel.TRACE
        else -> SmapiLogLevel.OTHER
    }
}

class SmapiLogService(private val httpClient: OkHttpClient, private val context: Context? = null) {
    companion object {
        private const val TAG = "SmapiLogService"
        private const val SMAPI_LOG_PARSER_URL = "https://smapi.io/log"

        val CANDIDATE_LOG_PATHS = listOf(
            "${CinderboxPaths.ROOT_DIR}/ErrorLogs/SMAPI-latest.txt",
            "${CinderboxPaths.DESKTOP_DIR}/ErrorLogs/SMAPI-latest.txt",
            "${CinderboxPaths.ROOT_DIR}/ErrorLogs/SMAPI-crash.txt",
            "${CinderboxPaths.DESKTOP_DIR}/ErrorLogs/SMAPI-crash.txt"
        )
    }

    fun findLogFile(): File? {
        val embeddedCandidates = context?.let { ctx ->
            JunimoHostBridge.errorLogsDir(ctx)?.let { dir ->
                listOf(
                    File(dir, "SMAPI-latest.txt"),
                    File(dir, "SMAPI-crash.txt")
                )
            }
        }.orEmpty()
        return (embeddedCandidates + CANDIDATE_LOG_PATHS.map(::File))
            .firstOrNull { it.isFile && it.canRead() }
    }

    suspend fun readLatestLog(): Pair<File, String>? = withContext(Dispatchers.IO) {
        val file = findLogFile() ?: return@withContext null
        file to file.readText()
    }

    /**
     * Uploads [rawLog] to smapi.io/log and returns the shareable analysis URL.
     */
    suspend fun uploadToSmapiLogParser(rawLog: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(rawLog.isNotBlank()) { "SMAPI log is empty" }
            val formBody = FormBody.Builder()
                .add("input", rawLog)
                .build()
            val request = Request.Builder()
                .url(SMAPI_LOG_PARSER_URL)
                .post(formBody)
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Upload failed: HTTP ${response.code}")
                }
                val finalUrl = response.request.url.toString()
                if (!finalUrl.startsWith("$SMAPI_LOG_PARSER_URL/") || finalUrl == "$SMAPI_LOG_PARSER_URL/") {
                    throw IllegalStateException("SMAPI log parser did not return a log URL")
                }
                AppLogger.i(TAG, "Uploaded SMAPI log to $finalUrl")
                finalUrl
            }
        }
    }
}
