package com.sdvsync.mods

import com.sdvsync.mods.models.InstalledMod
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

data class ProfileBundleModEntry(
    val uniqueID: String,
    val name: String,
    val version: String,
    val nexusModId: String? = null,
    val configJson: String? = null
)

data class ModProfileBundle(
    val schemaVersion: Int = 1,
    val profileName: String,
    val exportedAt: Long = System.currentTimeMillis(),
    val mods: List<ProfileBundleModEntry>
)

data class ProfileImportSummary(
    val profileName: String,
    val enabledCount: Int,
    val disabledCount: Int,
    val configsRestored: Int,
    val missingMods: List<ProfileBundleModEntry>
)

/**
 * Lightweight shareable mod profile bundle (.sdvmods.json) containing enabled mod IDs,
 * Nexus IDs for one-tap missing-mod installs, and each enabled mod's config.json.
 */
object ModProfileBundleManager {

    const val SCHEMA_VERSION = 1

    fun exportCurrentSetup(
        profileName: String,
        installedMods: List<InstalledMod>,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val enabledMods = installedMods.filter { it.enabled }
        val entries = enabledMods.map { mod ->
            val modDir = File(mod.folderPath)
            val configText = ModConfigEditor.readConfig(modDir)
            val nexusId = extractNexusId(mod)
            ProfileBundleModEntry(
                uniqueID = mod.manifest.uniqueID,
                name = mod.manifest.name,
                version = mod.manifest.version,
                nexusModId = nexusId,
                configJson = configText
            )
        }
        return serializeBundle(
            ModProfileBundle(
                schemaVersion = SCHEMA_VERSION,
                profileName = profileName,
                exportedAt = nowMs,
                mods = entries
            )
        )
    }

    fun serializeBundle(bundle: ModProfileBundle): String {
        val modsArray = JSONArray()
        bundle.mods.forEach { entry ->
            modsArray.put(
                JSONObject().apply {
                    put("uniqueID", entry.uniqueID)
                    put("name", entry.name)
                    put("version", entry.version)
                    put("nexusModId", entry.nexusModId ?: JSONObject.NULL)
                    put("configJson", entry.configJson ?: JSONObject.NULL)
                }
            )
        }
        return JSONObject().apply {
            put("schemaVersion", bundle.schemaVersion)
            put("profileName", bundle.profileName)
            put("exportedAt", bundle.exportedAt)
            put("mods", modsArray)
        }.toString(2)
    }

    fun parseBundle(rawJson: String): Result<ModProfileBundle> = runCatching {
        val obj = JSONObject(rawJson.removePrefix("\uFEFF").trim())
        val profileName = obj.optString("profileName").trim()
        require(profileName.isNotEmpty()) { "Missing profileName in mod profile bundle" }
        val modsArray = obj.optJSONArray("mods")
            ?: throw IllegalArgumentException("Missing mods array in mod profile bundle")

        val mods = (0 until modsArray.length()).mapNotNull { i ->
            val item = modsArray.optJSONObject(i) ?: return@mapNotNull null
            val uid = item.optString("uniqueID").trim()
            if (uid.isEmpty()) return@mapNotNull null
            ProfileBundleModEntry(
                uniqueID = uid,
                name = item.optString("name", uid),
                version = item.optString("version", ""),
                nexusModId = item.optString("nexusModId").takeIf { it != "null" && it.isNotBlank() },
                configJson = item.optString("configJson").takeIf { it != "null" && it.isNotBlank() }
            )
        }
        ModProfileBundle(
            schemaVersion = obj.optInt("schemaVersion", SCHEMA_VERSION),
            profileName = profileName,
            exportedAt = obj.optLong("exportedAt", 0L),
            mods = mods
        )
    }

    fun applyBundle(bundle: ModProfileBundle, fileManager: ModFileManager): ProfileImportSummary {
        val installed = fileManager.listInstalledMods()
        val bundleByLowerId = bundle.mods.associateBy { it.uniqueID.lowercase() }
        val installedLowerIds = installed.map { it.manifest.uniqueID.lowercase() }.toSet()

        var enabledCount = 0
        var disabledCount = 0
        var configsRestored = 0

        for (mod in installed) {
            val lowerId = mod.manifest.uniqueID.lowercase()
            val entry = bundleByLowerId[lowerId]
            if (entry != null) {
                if (!mod.enabled && fileManager.enableMod(mod.folderName)) {
                    enabledCount++
                }
                if (!entry.configJson.isNullOrBlank()) {
                    // Re-resolve path after potential enable rename
                    val activeFolder = if (!mod.enabled) {
                        val f = File(mod.folderPath)
                        File(f.parentFile, f.name.removePrefix("."))
                    } else {
                        File(mod.folderPath)
                    }
                    val saved = activeFolder.isDirectory &&
                        ModConfigEditor.saveConfig(activeFolder, entry.configJson).isSuccess
                    if (saved) {
                        configsRestored++
                    }
                }
            } else if (mod.enabled) {
                if (fileManager.disableMod(mod.folderName)) {
                    disabledCount++
                }
            }
        }

        val missingMods = bundle.mods.filter { it.uniqueID.lowercase() !in installedLowerIds }
        return ProfileImportSummary(
            profileName = bundle.profileName,
            enabledCount = enabledCount,
            disabledCount = disabledCount,
            configsRestored = configsRestored,
            missingMods = missingMods
        )
    }

    private fun extractNexusId(mod: InstalledMod): String? {
        mod.manifest.updateKeys.forEach { key ->
            ModNexusResolver.parseNexusModIdFromUrl(key)?.let { return it }
        }
        return ModNexusResolver.resolveKnownNexusId(mod.manifest.uniqueID)
    }
}
