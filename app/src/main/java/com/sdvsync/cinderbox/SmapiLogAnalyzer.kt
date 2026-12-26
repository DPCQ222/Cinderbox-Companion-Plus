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

/**
 * Pure-Kotlin structured analyzer for SMAPI-latest.txt / SMAPI-crash.txt logs.
 * Extracts skipped mods with classified root causes and aggregates runtime ERRORs per mod.
 */
object SmapiLogAnalyzer {

    private val SKIPPED_HEADER_REGEX = Regex("""Skipped mods""", RegexOption.IGNORE_CASE)
    private val SKIPPED_BULLET_REGEX = Regex("""^\s*-\s+(.+?)\s+because\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val MISSING_DEP_QUOTED_REGEX = Regex(
        """requires mods? which aren't installed \(([^)]+)\)""",
        RegexOption.IGNORE_CASE
    )
    private val MISSING_CONTENT_PACK_REGEX = Regex("""requires '([^']+)'""", RegexOption.IGNORE_CASE)
    private val RUNTIME_ERROR_REGEX = Regex("""^\[\d{2}:\d{2}:\d{2}\s+ERROR\s+([^\]]+)\]\s*(.*)$""")
    private val GENERIC_SOURCES = setOf("smapi", "game")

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
