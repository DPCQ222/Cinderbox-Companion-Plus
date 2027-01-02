package com.sdvsync.cinderbox

import com.sdvsync.mods.ModNexusResolver
import com.sdvsync.mods.models.InstalledMod
import java.util.Locale

enum class SmapiDiagnosticKind {
    MISSING_DEPENDENCY,
    INCOMPATIBLE_VERSION,
    DUPLICATE_MOD,
    INVALID_MANIFEST,
    NOT_SMAPI_MOD,
    RUNTIME_ERROR,
    WARNING,
    UNKNOWN
}

data class SmapiDiagnosticItem(
    val modName: String,
    val kind: SmapiDiagnosticKind,
    val detail: String,
    val errorCount: Int = 1,
    val missingDependencyId: String? = null,
    val matchedUniqueId: String? = null,
    val suggestedNexusModId: String? = null
)

data class SmapiModTiming(val modName: String, val durationMs: Long)

/**
 * Pure-Kotlin structured analyzer for SMAPI-latest.txt / SMAPI-crash.txt logs.
 * Extracts skipped mods with classified root causes, aggregates runtime ERRORs per mod,
 * and computes slow-startup mod timing rankings.
 */
object SmapiLogAnalyzer {

    private val TIMESTAMP_SOURCE_REGEX = Regex("""^\[(\d{2}):(\d{2}):(\d{2})\s+\w+\s+([^\]]+)\]\s*(.*)$""")
    private val EXPLICIT_TIMING_MS_REGEX = Regex("""took\s+(\d+)\s*ms""", RegexOption.IGNORE_CASE)
    private val EXPLICIT_TIMING_SEC_REGEX = Regex("""took\s+(\d+(?:\.\d+)?)\s*s\b""", RegexOption.IGNORE_CASE)

    fun analyzeStartupTimings(rawText: String, limit: Int = 10): List<SmapiModTiming> {
        if (rawText.isBlank()) return emptyList()
        val totalsMs = linkedMapOf<String, Long>()
        var prevSec: Int? = null
        var prevSource: String? = null

        for (line in rawText.lines()) {
            val match = TIMESTAMP_SOURCE_REGEX.find(line) ?: continue
            val h = match.groupValues[1].toIntOrNull() ?: continue
            val m = match.groupValues[2].toIntOrNull() ?: continue
            val s = match.groupValues[3].toIntOrNull() ?: continue
            val source = match.groupValues[4].trim()
            val message = match.groupValues[5]

            // Stop measuring startup once SMAPI reports game launch ready
            if (source.equals("SMAPI", ignoreCase = true) &&
                (
                    message.contains("Type 'help' for help", ignoreCase = true) ||
                        message.contains("Game launched", ignoreCase = true)
                    )
            ) {
                break
            }

            // Explicit timing message (e.g. "took 1450 ms" or "took 2.4s")
            val explicitMs = EXPLICIT_TIMING_MS_REGEX.find(message)?.groupValues?.getOrNull(1)?.toLongOrNull()
                ?: EXPLICIT_TIMING_SEC_REGEX.find(message)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                    ?.let { (it * 1000.0).toLong() }

            if (explicitMs != null && explicitMs > 0 && source.lowercase(Locale.ROOT) !in GENERIC_SOURCES) {
                totalsMs[source] = (totalsMs[source] ?: 0L) + explicitMs
            }

            val currentSec = h * 3600 + m * 60 + s
            if (prevSec != null && prevSource != null && prevSource.lowercase(Locale.ROOT) !in GENERIC_SOURCES) {
                var deltaSec = currentSec - prevSec
                if (deltaSec < 0) deltaSec += 86400
                if (deltaSec in 1..120) {
                    totalsMs[prevSource] = (totalsMs[prevSource] ?: 0L) + deltaSec * 1000L
                }
            }
            prevSec = currentSec
            prevSource = source
        }

        return totalsMs.entries
            .filter { it.value >= 200L }
            .sortedByDescending { it.value }
            .take(limit)
            .map { SmapiModTiming(modName = it.key, durationMs = it.value) }
    }

    private val SKIPPED_HEADER_REGEX = Regex("""Skipped mods""", RegexOption.IGNORE_CASE)
    private val SKIPPED_BULLET_REGEX = Regex("""^\s*-\s+(.+?)\s+because\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val MISSING_DEP_QUOTED_REGEX = Regex(
        """requires mods? which aren't installed \(([^)]+)\)""",
        RegexOption.IGNORE_CASE
    )
    private val MISSING_CONTENT_PACK_REGEX = Regex("""requires '([^']+)'""", RegexOption.IGNORE_CASE)
    private val RUNTIME_ERROR_REGEX = Regex("""^\[\d{2}:\d{2}:\d{2}\s+ERROR\s+([^\]]+)\]\s*(.*)$""")
    private val RUNTIME_WARN_REGEX = Regex("""^\[\d{2}:\d{2}:\d{2}\s+WARN\s+([^\]]+)\]\s*(.*)$""")
    private val GENERIC_SOURCES = setOf("smapi", "game")

    fun analyzeWarnings(rawText: String, limit: Int = 15): List<SmapiDiagnosticItem> {
        if (rawText.isBlank()) return emptyList()
        val counts = linkedMapOf<String, Int>()
        val firstDetail = mutableMapOf<String, String>()
        for (line in rawText.lines()) {
            val match = RUNTIME_WARN_REGEX.find(line) ?: continue
            val source = match.groupValues[1].trim()
            if (source.lowercase(Locale.ROOT) in GENERIC_SOURCES) continue
            val detail = match.groupValues[2].trim()
            counts[source] = (counts[source] ?: 0) + 1
            firstDetail.putIfAbsent(source, detail)
        }
        return counts.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { (source, count) ->
                SmapiDiagnosticItem(
                    modName = source,
                    kind = SmapiDiagnosticKind.WARNING,
                    detail = firstDetail[source].orEmpty(),
                    errorCount = count
                )
            }
    }

    fun buildDiagnosticReport(rawText: String, installedMods: List<InstalledMod> = emptyList()): String {
        val errors = analyze(rawText, installedMods)
        val warnings = analyzeWarnings(rawText)
        val timings = analyzeStartupTimings(rawText, limit = 8)
        return buildString {
            appendLine("# Junimo Box SMAPI 诊断报告")
            appendLine("- 严重错误 / 跳过模组: ${errors.size}")
            appendLine("- 警告分类: ${warnings.size}")
            appendLine()
            if (errors.isNotEmpty()) {
                appendLine("## 错误与加载失败")
                errors.forEach { item ->
                    appendLine("- [${item.kind}] ${item.modName} (x${item.errorCount}): ${item.detail}")
                }
                appendLine()
            }
            if (warnings.isNotEmpty()) {
                appendLine("## 警告汇总（非致命）")
                warnings.forEach { item ->
                    appendLine("- [WARN] ${item.modName} (x${item.errorCount}): ${item.detail}")
                }
                appendLine()
            }
            if (timings.isNotEmpty()) {
                appendLine("## 启动耗时排行")
                timings.forEach { t ->
                    appendLine("- ${t.modName}: ${t.durationMs} ms")
                }
            }
        }
    }

    fun analyze(rawText: String, installedMods: List<InstalledMod> = emptyList()): List<SmapiDiagnosticItem> {
        if (rawText.isBlank()) return emptyList()

        val results = mutableListOf<SmapiDiagnosticItem>()
        val lines = rawText.lines()

        // 1. Parse "Skipped mods" section
        var inSkippedSection = false
        for (line in lines) {
            if (SKIPPED_HEADER_REGEX.containsMatchIn(line)) {
                inSkippedSection = true
                continue
            }
            if (inSkippedSection) {
                val trimmed = line.trim()
                if (trimmed.isEmpty() ||
                    (trimmed.startsWith("[") && !trimmed.contains("SMAPI"))
                ) {
                    if (results.isNotEmpty() || trimmed.startsWith("[")) {
                        inSkippedSection = false
                    }
                    continue
                }
                // Strip leading SMAPI log prefix if present on bullet lines
                val content = trimmed.replace(Regex("""^\[\d{2}:\d{2}:\d{2}\s+\w+\s+SMAPI\]\s*"""), "")
                val match = SKIPPED_BULLET_REGEX.find(content) ?: continue
                val rawModName = cleanModName(match.groupValues[1])
                val reason = match.groupValues[2].trim()
                val kind = classifySkippedReason(reason)
                val missingDep = if (kind == SmapiDiagnosticKind.MISSING_DEPENDENCY) {
                    extractMissingDependency(reason)
                } else {
                    null
                }
                val matched = matchInstalledMod(rawModName, installedMods)
                val nexusId = missingDep?.let { ModNexusResolver.resolveKnownNexusId(it) }

                results.add(
                    SmapiDiagnosticItem(
                        modName = rawModName,
                        kind = kind,
                        detail = reason,
                        errorCount = 1,
                        missingDependencyId = missingDep,
                        matchedUniqueId = matched?.manifest?.uniqueID,
                        suggestedNexusModId = nexusId
                    )
                )
            }
        }

        // 2. Aggregate runtime ERROR lines per mod
        val errorCounts = linkedMapOf<String, Int>()
        val firstErrorDetail = mutableMapOf<String, String>()
        for (line in lines) {
            val match = RUNTIME_ERROR_REGEX.find(line) ?: continue
            val source = match.groupValues[1].trim()
            if (source.lowercase(Locale.ROOT) in GENERIC_SOURCES) continue
            val detail = match.groupValues[2].trim()
            errorCounts[source] = (errorCounts[source] ?: 0) + 1
            if (source !in firstErrorDetail && detail.isNotBlank()) {
                firstErrorDetail[source] = detail
            }
        }

        val alreadyListed = results.map { it.modName.lowercase(Locale.ROOT) }.toSet()
        for ((modName, count) in errorCounts.entries.sortedByDescending { it.value }) {
            if (modName.lowercase(Locale.ROOT) in alreadyListed) continue
            val matched = matchInstalledMod(modName, installedMods)
            results.add(
                SmapiDiagnosticItem(
                    modName = modName,
                    kind = SmapiDiagnosticKind.RUNTIME_ERROR,
                    detail = firstErrorDetail[modName].orEmpty(),
                    errorCount = count,
                    matchedUniqueId = matched?.manifest?.uniqueID
                )
            )
        }

        return results
    }

    private fun cleanModName(raw: String): String = raw.trim().replace(Regex("""\s+\d+(\.\d+)+.*$"""), "").trim()

    private fun classifySkippedReason(reason: String): SmapiDiagnosticKind {
        val lower = reason.lowercase(Locale.ROOT)
        return when {
            lower.contains("aren't installed") ||
                lower.contains("missing") ||
                lower.contains("requires '") ||
                lower.contains("content pack for") -> SmapiDiagnosticKind.MISSING_DEPENDENCY

            lower.contains("no longer compatible") ||
                lower.contains("needs smapi") ||
                lower.contains("newer version") ||
                lower.contains("incompatible") -> SmapiDiagnosticKind.INCOMPATIBLE_VERSION

            lower.contains("multiple copies") ||
                lower.contains("duplicate") -> SmapiDiagnosticKind.DUPLICATE_MOD

            lower.contains("manifest") ||
                lower.contains("json") -> SmapiDiagnosticKind.INVALID_MANIFEST

            lower.contains("not a smapi mod") ||
                lower.contains("empty folder") -> SmapiDiagnosticKind.NOT_SMAPI_MOD

            else -> SmapiDiagnosticKind.UNKNOWN
        }
    }

    private fun extractMissingDependency(reason: String): String? {
        MISSING_DEP_QUOTED_REGEX.find(reason)?.groupValues?.getOrNull(1)?.let { group ->
            return group.split(",").firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
        }
        MISSING_CONTENT_PACK_REGEX.find(reason)?.groupValues?.getOrNull(1)?.let { dep ->
            return dep.trim().takeIf { it.isNotBlank() }
        }
        return null
    }

    private fun matchInstalledMod(modName: String, installedMods: List<InstalledMod>): InstalledMod? {
        if (installedMods.isEmpty()) return null
        val target = modName.trim().lowercase(Locale.ROOT)
        return installedMods.firstOrNull { mod ->
            mod.manifest.name.equals(target, ignoreCase = true) ||
                mod.manifest.uniqueID.equals(target, ignoreCase = true) ||
                mod.folderName.substringAfterLast('/').removePrefix(".").equals(target, ignoreCase = true)
        }
    }
}
