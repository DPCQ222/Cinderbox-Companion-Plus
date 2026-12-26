package com.sdvsync.mods.api

import com.sdvsync.logging.AppLogger
import com.sdvsync.mods.models.InstalledMod
import com.sdvsync.mods.models.ModUpdateInfo
import com.sdvsync.mods.models.SmapiCompatibilityStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

internal fun parseSmapiCompatibilityStatus(raw: String?): SmapiCompatibilityStatus = when (raw?.trim()?.lowercase()) {
    "ok", "optional" -> SmapiCompatibilityStatus.OK
    "unofficial", "workaround" -> SmapiCompatibilityStatus.UNOFFICIAL
    "broken", "abandoned" -> SmapiCompatibilityStatus.BROKEN
    "obsolete" -> SmapiCompatibilityStatus.OBSOLETE
    else -> SmapiCompatibilityStatus.UNKNOWN
}

internal fun isNewerVersion(candidate: String, installed: String): Boolean = compareSemVer(candidate, installed) > 0

internal fun compareSemVer(a: String, b: String): Int {
    val parsedA = parseSemVer(a)
    val parsedB = parseSemVer(b)
    if (parsedA == null || parsedB == null) {
        return a.trim().compareTo(b.trim(), ignoreCase = true)
    }

    val maxCore = maxOf(parsedA.core.size, parsedB.core.size)
    for (i in 0 until maxCore) {
        val partA = parsedA.core.getOrElse(i) { 0 }
        val partB = parsedB.core.getOrElse(i) { 0 }
        if (partA != partB) return partA.compareTo(partB)
    }

    val preA = parsedA.prerelease
    val preB = parsedB.prerelease
    if (preA.isEmpty() && preB.isEmpty()) return 0
    if (preA.isEmpty()) return 1
    if (preB.isEmpty()) return -1

    val maxPre = maxOf(preA.size, preB.size)
    for (i in 0 until maxPre) {
        if (i >= preA.size) return -1
        if (i >= preB.size) return 1
        val segA = preA[i]
        val segB = preB[i]
        val numA = segA.toIntOrNull()
        val numB = segB.toIntOrNull()
        val cmp = when {
            numA != null && numB != null -> numA.compareTo(numB)
            numA != null -> -1
            numB != null -> 1
            else -> segA.compareTo(segB, ignoreCase = true)
        }
        if (cmp != 0) return cmp
    }
    return 0
}

private data class ParsedSemVer(val core: List<Int>, val prerelease: List<String>)

private fun parseSemVer(raw: String): ParsedSemVer? {
    val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('+')
    if (cleaned.isEmpty()) return null
    val dashIndex = cleaned.indexOf('-')
    val corePart = if (dashIndex >= 0) cleaned.substring(0, dashIndex) else cleaned
    val prePart = if (dashIndex >= 0) cleaned.substring(dashIndex + 1) else ""
    val coreNumbers = corePart.split('.').map { it.toIntOrNull() ?: return null }
    val preSegments = if (prePart.isBlank()) emptyList() else prePart.split('.')
    return ParsedSemVer(coreNumbers, preSegments)
}

/**
 * Checks for mod updates and SMAPI compatibility via the SMAPI web API.
 * No authentication required.
 */
class SmapiUpdateChecker(private val httpClient: OkHttpClient) {
    companion object {
        private const val TAG = "SmapiUpdateChecker"
        private const val API_URL = "https://smapi.io/api/v4.0.0/mods"
    }

    /**
     * Check all installed mods for updates in a single batch request.
     * Returns a map of uniqueID -> ModUpdateInfo for mods with available updates.
     */
    suspend fun checkForUpdates(mods: List<InstalledMod>): Map<String, ModUpdateInfo> = withContext(Dispatchers.IO) {
        if (mods.isEmpty()) return@withContext emptyMap()

        try {
            val modsArray = JSONArray()
            for (mod in mods) {
                val modObj = JSONObject().apply {
                    put("id", mod.manifest.uniqueID)
                    put("installedVersion", mod.manifest.version)
                    if (mod.manifest.updateKeys.isNotEmpty()) {
                        put("updateKeys", JSONArray(mod.manifest.updateKeys))
                    }
                }
                modsArray.put(modObj)
            }

            val body = JSONObject().apply {
                put("mods", modsArray)
                put("includeExtendedMetadata", true)
            }

            val request = Request.Builder()
                .url(API_URL)
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()

            val response = httpClient.newCall(request).execute()
            val responseBody = response.use { it.body?.string() } ?: return@withContext emptyMap()
            val results = JSONArray(responseBody)

            val updates = mutableMapOf<String, ModUpdateInfo>()

            for (i in 0 until results.length()) {
                val result = results.optJSONObject(i) ?: continue
                val id = result.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                val installed = mods.find { it.manifest.uniqueID.equals(id, ignoreCase = true) }
                    ?: continue

                val metadata = result.optJSONObject("metadata")
                val compatStatus = parseSmapiCompatibilityStatus(
                    metadata?.optString("compatibilityStatus", "")
                )
                val compatSummary = metadata?.optString("compatibilitySummary", "")
                    ?.takeIf { it.isNotBlank() && it != "null" }

                val suggestedUpdate = result.optJSONObject("suggestedUpdate")
                val latestVersion = suggestedUpdate?.optString("version", "")
                    ?.takeIf { it.isNotBlank() }
                val updateUrl = suggestedUpdate?.optString("url", "")
                    ?.takeIf { it.isNotBlank() }

                val hasUpdate = latestVersion != null && isNewerVersion(latestVersion, installed.manifest.version)
                val hasCompatAlert = compatStatus == SmapiCompatibilityStatus.BROKEN ||
                    compatStatus == SmapiCompatibilityStatus.OBSOLETE ||
                    compatStatus == SmapiCompatibilityStatus.UNOFFICIAL

                if (hasUpdate || hasCompatAlert) {
                    updates[installed.manifest.uniqueID] = ModUpdateInfo(
                        uniqueID = installed.manifest.uniqueID,
                        installedVersion = installed.manifest.version,
                        latestVersion = latestVersion ?: installed.manifest.version,
                        updateUrl = updateUrl,
                        source = buildSourceString(installed),
                        compatibilityStatus = compatStatus,
                        compatibilitySummary = compatSummary,
                        hasUpdate = hasUpdate
                    )
                }
            }

            AppLogger.d(TAG, "Update check: ${mods.size} mods checked, ${updates.size} updates found")
            updates
        } catch (e: Exception) {
            AppLogger.e(TAG, "Update check failed", e)
            emptyMap()
        }
    }

    private fun buildSourceString(mod: InstalledMod): String {
        val nexusKey = mod.manifest.updateKeys.find { it.startsWith("Nexus:", ignoreCase = true) }
        return nexusKey ?: mod.manifest.updateKeys.firstOrNull() ?: ""
    }
}
