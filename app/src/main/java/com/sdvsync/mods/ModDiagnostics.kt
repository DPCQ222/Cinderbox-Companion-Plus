package com.sdvsync.mods

import com.sdvsync.mods.models.InstalledMod

data class ModDiagnostics(
    val missingRequiredDependencies: List<String> = emptyList(),
    val disabledRequiredDependencies: List<String> = emptyList(),
    val outdatedDependencies: List<String> = emptyList(),
    val incompatibleApiVersion: String? = null,
    val circularDependencies: List<String> = emptyList(),
    val missingOptionalDependencies: List<String> = emptyList(),
    val duplicateUniqueId: Boolean = false
) {
    val hasIssues: Boolean
        get() = missingRequiredDependencies.isNotEmpty() ||
            disabledRequiredDependencies.isNotEmpty() ||
            outdatedDependencies.isNotEmpty() ||
            incompatibleApiVersion != null ||
            circularDependencies.isNotEmpty() ||
            duplicateUniqueId
}

internal fun compareModVersions(a: String?, b: String?): Int? {
    val pa = parseNumericVersion(a) ?: return null
    val pb = parseNumericVersion(b) ?: return null
    val maxLen = maxOf(pa.size, pb.size)
    for (i in 0 until maxLen) {
        val va = pa.getOrElse(i) { 0 }
        val vb = pb.getOrElse(i) { 0 }
        if (va != vb) return va.compareTo(vb)
    }
    return 0
}

private fun parseNumericVersion(raw: String?): List<Int>? {
    if (raw.isNullOrBlank()) return null
    val core = raw.trim().removePrefix("v").substringBefore('-')
    val parts = core.split('.')
    if (parts.isEmpty()) return null
    val nums = parts.mapNotNull { it.toIntOrNull() }
    return if (nums.size == parts.size) nums else null
}

/**
 * Analyzes installed mods for:
 * - missing / disabled required dependencies (including ContentPackFor)
 * - dependency minimumVersion mismatches
 * - minimumApiVersion incompatibility against installed SMAPI
 * - circular dependency chains among enabled mods
 * - duplicate UniqueID conflicts among enabled mods
 */
internal fun analyzeModDiagnostics(
    mods: List<InstalledMod>,
    installedSmapiVersion: String? = null
): Map<String, ModDiagnostics> {
    if (mods.isEmpty()) return emptyMap()

    val byLowerId = mods.groupBy { it.manifest.uniqueID.lowercase() }
    val enabledByLowerId = mods
        .filter { it.enabled }
        .associateBy { it.manifest.uniqueID.lowercase() }
    val duplicateEnabledIds = mods
        .filter { it.enabled }
        .groupingBy { it.manifest.uniqueID.lowercase() }
        .eachCount()
        .filterValues { it > 1 }
        .keys

    // Build directed dependency graph among enabled mods for cycle detection
    val graph = mutableMapOf<String, List<String>>()
    for ((lowerId, mod) in enabledByLowerId) {
        val deps = buildList {
            mod.manifest.contentPackFor?.uniqueID?.lowercase()?.let(::add)
            mod.manifest.dependencies
                .filter { it.isRequired }
                .mapTo(this) { it.uniqueID.lowercase() }
        }.filter { it in enabledByLowerId }.distinct()
        graph[lowerId] = deps
    }
    val cyclicIds = findCyclicNodes(graph)

    val result = mutableMapOf<String, ModDiagnostics>()

    for (mod in mods) {
        if (!mod.enabled) continue
        val lowerId = mod.manifest.uniqueID.lowercase()

        data class DepReq(val uniqueId: String, val minVersion: String?, val isRequired: Boolean)

        val allDeps = buildList {
            mod.manifest.contentPackFor?.let {
                add(DepReq(it.uniqueID, it.minimumVersion, isRequired = true))
            }
            for (d in mod.manifest.dependencies) {
                add(DepReq(d.uniqueID, d.minimumVersion, isRequired = d.isRequired))
            }
        }.distinctBy { it.uniqueId.lowercase() }

        val missing = mutableListOf<String>()
        val disabled = mutableListOf<String>()
        val outdated = mutableListOf<String>()
        val missingOptional = mutableListOf<String>()

        for (req in allDeps) {
            val reqLower = req.uniqueId.lowercase()
            val enabledDep = enabledByLowerId[reqLower]
            if (enabledDep != null) {
                if (!req.minVersion.isNullOrBlank()) {
                    val cmp = compareModVersions(enabledDep.manifest.version, req.minVersion)
                    if (cmp != null && cmp < 0) {
                        outdated.add(
                            "${req.uniqueId} (需 >= ${req.minVersion}, 当前 ${enabledDep.manifest.version})"
                        )
                    }
                }
            } else if (reqLower in byLowerId) {
                if (req.isRequired) disabled.add(req.uniqueId)
            } else {
                if (req.isRequired) missing.add(req.uniqueId) else missingOptional.add(req.uniqueId)
            }
        }

        val apiIncompatible = if (!installedSmapiVersion.isNullOrBlank() &&
            !mod.manifest.minimumApiVersion.isNullOrBlank()
        ) {
            val cmp = compareModVersions(installedSmapiVersion, mod.manifest.minimumApiVersion)
            if (cmp != null && cmp < 0) {
                "需要 SMAPI >= ${mod.manifest.minimumApiVersion}（当前 $installedSmapiVersion）"
            } else {
                null
            }
        } else {
            null
        }

        val cycles = if (lowerId in cyclicIds) {
            graph[lowerId].orEmpty().filter { it in cyclicIds }.mapNotNull { enabledByLowerId[it]?.manifest?.uniqueID }
        } else {
            emptyList()
        }

        val isDuplicate = lowerId in duplicateEnabledIds
        val diag = ModDiagnostics(
            missingRequiredDependencies = missing,
            disabledRequiredDependencies = disabled,
            outdatedDependencies = outdated,
            incompatibleApiVersion = apiIncompatible,
            circularDependencies = cycles,
            missingOptionalDependencies = missingOptional,
            duplicateUniqueId = isDuplicate
        )
        if (diag.hasIssues) {
            result[mod.manifest.uniqueID] = diag
        }
    }

    return result
}

private fun findCyclicNodes(graph: Map<String, List<String>>): Set<String> {
    val visited = mutableSetOf<String>()
    val inStack = mutableSetOf<String>()
    val cyclic = mutableSetOf<String>()

    fun dfs(node: String, path: MutableList<String>) {
        visited.add(node)
        inStack.add(node)
        path.add(node)
        for (next in graph[node].orEmpty()) {
            if (next in inStack) {
                val startIdx = path.indexOf(next)
                if (startIdx >= 0) {
                    for (i in startIdx until path.size) {
                        cyclic.add(path[i])
                    }
                }
            } else if (next !in visited) {
                dfs(next, path)
            }
        }
        path.removeAt(path.lastIndex)
        inStack.remove(node)
    }

    for (node in graph.keys) {
        if (node !in visited) {
            dfs(node, mutableListOf())
        }
    }
    return cyclic
}
