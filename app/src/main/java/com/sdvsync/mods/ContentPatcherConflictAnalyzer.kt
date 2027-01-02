package com.sdvsync.mods

import com.sdvsync.mods.models.InstalledMod
import java.io.File
import java.util.Locale
import org.json.JSONObject

enum class ConflictSeverity { HIGH, MEDIUM, LOW }

data class ContentPatcherConflict(
    val targetAsset: String,
    val severity: ConflictSeverity,
    val modNames: List<String>,
    val actions: List<String>
)

/**
 * Pure-Kotlin static analyzer for Content Patcher `content.json` files.
 * Detects when 2+ enabled mods both `Load` or `EditImage` the same game asset
 * (e.g. Portraits/Abigail, Maps/springobjects, LooseSprites/Cursors).
 */
object ContentPatcherConflictAnalyzer {

    private val WATCHED_ACTIONS = setOf("load", "editimage", "editdata", "editmap")

    fun analyzeInstalledMods(mods: List<InstalledMod>): List<ContentPatcherConflict> {
        val enabledMods = mods.filter { it.enabled }
        val entries = enabledMods.mapNotNull { mod ->
            val contentFile = File(mod.folderPath, "content.json")
            if (!contentFile.isFile || contentFile.length() > 2 * 1024 * 1024L) return@mapNotNull null
            val raw = runCatching { contentFile.readText(Charsets.UTF_8) }.getOrNull() ?: return@mapNotNull null
            mod.manifest.name to raw
        }
        return analyzeContentJsonPairs(entries)
    }

    fun analyzeContentJsonPairs(modNameToContentJson: List<Pair<String, String>>): List<ContentPatcherConflict> {
        // normalizedTarget -> list of (modName, action)
        val targetMap = linkedMapOf<String, MutableList<Pair<String, String>>>()

        for ((modName, rawJson) in modNameToContentJson) {
            val cleaned = stripJsonCommentsAndTrailingCommas(rawJson)
            val root = runCatching { JSONObject(cleaned) }.getOrNull() ?: continue
            val changes = root.optJSONArray("Changes") ?: continue
            val seenTargetsForMod = mutableSetOf<String>()

            for (i in 0 until changes.length()) {
                val change = changes.optJSONObject(i) ?: continue
                val actionRaw = change.optString("Action", "").trim()
                val actionLower = actionRaw.lowercase(Locale.ROOT)
                if (actionLower !in WATCHED_ACTIONS) continue

                val targetRaw = change.optString("Target", "").trim()
                if (targetRaw.isBlank()) continue

                for (part in targetRaw.split(",")) {
                    val normalized = part.trim()
                        .replace('\\', '/')
                        .removePrefix("/")
                    if (normalized.isBlank()) continue
                    val key = normalized.lowercase(Locale.ROOT)
                    if (seenTargetsForMod.add("$key|$actionLower")) {
                        targetMap.getOrPut(key) { mutableListOf() }.add(modName to actionRaw)
                    }
                }
            }
        }

        return targetMap.entries.mapNotNull { (targetKey, entries) ->
            val distinctMods = entries.map { it.first }.distinct()
            if (distinctMods.size < 2) return@mapNotNull null
            val hasLoad = entries.any { it.second.equals("Load", ignoreCase = true) }
            val hasImageOrMap = entries.any {
                it.second.equals("EditImage", ignoreCase = true) ||
                    it.second.equals("EditMap", ignoreCase = true)
            }
            val severity = when {
                hasLoad -> ConflictSeverity.HIGH
                hasImageOrMap -> ConflictSeverity.MEDIUM
                else -> ConflictSeverity.LOW
            }
            ContentPatcherConflict(
                targetAsset = targetKey,
                severity = severity,
                modNames = distinctMods,
                actions = entries.map { it.second }.distinct()
            )
        }.sortedWith(
            compareBy<ContentPatcherConflict> { it.severity.ordinal }
                .thenByDescending { it.modNames.size }
                .thenBy { it.targetAsset }
        )
    }

    internal fun stripJsonCommentsAndTrailingCommas(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        var inString = false
        var escape = false
        while (i < raw.length) {
            val c = raw[i]
            if (inString) {
                sb.append(c)
                if (escape) {
                    escape = false
                } else if (c == '\\') {
                    escape = true
                } else if (c == '"') {
                    inString = false
                }
                i++
                continue
            }
            if (c == '"') {
                inString = true
                sb.append(c)
                i++
            } else if (c == '/' && i + 1 < raw.length && raw[i + 1] == '/') {
                i += 2
                while (i < raw.length && raw[i] != '\n') i++
            } else if (c == '/' && i + 1 < raw.length && raw[i + 1] == '*') {
                i += 2
                while (i + 1 < raw.length && !(raw[i] == '*' && raw[i + 1] == '/')) i++
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString().replace(Regex(""",(\s*[}\]])"""), "$1")
    }
}
