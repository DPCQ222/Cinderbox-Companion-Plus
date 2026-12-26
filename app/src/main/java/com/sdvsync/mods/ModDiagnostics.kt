package com.sdvsync.mods

import com.sdvsync.mods.models.InstalledMod

data class ModDiagnostics(
    val missingRequiredDependencies: List<String> = emptyList(),
    val disabledRequiredDependencies: List<String> = emptyList(),
    val duplicateUniqueId: Boolean = false
) {
    val hasIssues: Boolean
        get() = missingRequiredDependencies.isNotEmpty() ||
            disabledRequiredDependencies.isNotEmpty() ||
            duplicateUniqueId
}

/**
 * Analyzes installed mods for missing/disabled required dependencies (including ContentPackFor)
 * and duplicate UniqueID conflicts among enabled mods.
 */
internal fun analyzeModDiagnostics(mods: List<InstalledMod>): Map<String, ModDiagnostics> {
    if (mods.isEmpty()) return emptyMap()

    val byLowerId = mods.groupBy { it.manifest.uniqueID.lowercase() }
    val enabledIds = mods
        .filter { it.enabled }
        .map { it.manifest.uniqueID.lowercase() }
        .toSet()
    val duplicateEnabledIds = mods
        .filter { it.enabled }
        .groupingBy { it.manifest.uniqueID.lowercase() }
        .eachCount()
        .filterValues { it > 1 }
        .keys

    val result = mutableMapOf<String, ModDiagnostics>()

    for (mod in mods) {
        if (!mod.enabled) continue
        val lowerId = mod.manifest.uniqueID.lowercase()
        val requiredIds = buildList {
            mod.manifest.contentPackFor?.uniqueID?.let(::add)
            mod.manifest.dependencies
                .filter { it.isRequired }
                .mapTo(this) { it.uniqueID }
        }.distinctBy { it.lowercase() }

        val missing = mutableListOf<String>()
        val disabled = mutableListOf<String>()
        for (reqId in requiredIds) {
            val reqLower = reqId.lowercase()
            when {
                reqLower in enabledIds -> Unit
                reqLower in byLowerId -> disabled.add(reqId)
                else -> missing.add(reqId)
            }
        }

        val isDuplicate = lowerId in duplicateEnabledIds
        if (missing.isNotEmpty() || disabled.isNotEmpty() || isDuplicate) {
            result[mod.manifest.uniqueID] = ModDiagnostics(
                missingRequiredDependencies = missing,
                disabledRequiredDependencies = disabled,
                duplicateUniqueId = isDuplicate
            )
        }
    }

    return result
}
