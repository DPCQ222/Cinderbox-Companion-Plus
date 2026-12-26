package com.sdvsync.mods

import com.sdvsync.logging.AppLogger
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Resolves SMAPI mod UniqueIDs and Nexus URLs to numeric Nexus Mods IDs for Stardew Valley,
 * enabling one-tap in-app navigation to missing dependencies and pasted Nexus links.
 */
class ModNexusResolver(private val httpClient: OkHttpClient) {

    companion object {
        private const val TAG = "ModNexusResolver"
        private const val SMAPI_API_URL = "https://smapi.io/api/v3.0/mods"

        private val NEXUS_URL_REGEX =
            Regex("""nexusmods\.com/stardewvalley/mods/(\d+)""", RegexOption.IGNORE_CASE)
        private val NEXUS_UPDATE_KEY_REGEX =
            Regex("""^nexus\s*:\s*(\d+)$""", RegexOption.IGNORE_CASE)

        /**
         * Fast offline lookup table for the most common Stardew Valley frameworks and core mods.
         */
        private val KNOWN_FRAMEWORK_IDS: Map<String, String> = mapOf(
            "pathoschild.smapi" to "2400",
            "pathoschild.contentpatcher" to "1915",
            "spacechase0.spacecore" to "1348",
            "esca.farmtypemanager" to "3231",
            "spacechase0.genericmodconfigmenu" to "5098",
            "spacechase0.jsonassets" to "1720",
            "peacefulend.alternativetextures" to "9246",
            "peacefulend.fashionsense" to "9969",
            "platonymous.custommusic" to "3043",
            "bcmpinc.stardewhack" to "3213",
            "cherry.shoptileframework" to "5005",
            "digus.mailframeworkmod" to "1536",
            "digus.producerframeworkmod" to "4970",
            "esca.customnpcexclusions" to "7089",
            "pathoschild.automate" to "1063",
            "pathoschild.lookupanything" to "541",
            "pathoschild.tractormod" to "1401",
            "pathoschild.chestsanywhere" to "518",
            "flashshifter.stardewvalleyexpandedcp" to "3753",
            "flashshifter.stardewvalleyexpandedcode" to "3753",
            "rafseazz.ridgesidevillage" to "7286",
            "lemurkat.eastscarpe.cp" to "5787",
            "aedenthorn.extramaplayers" to "9633",
            "mistyspring.itemextensions" to "20357",
            "selph.extramachineconfig" to "24056",
            "shockah.calcifer" to "21112",
            "spacechase0.customnpcfixes" to "3849",
            "spacechase0.expandablemenu" to "4580",
            "spacechase0.dynamicgameassets" to "9365",
            "kdt.contentpatcher" to "1915"
        )

        fun parseNexusModIdFromUrl(input: String): String? {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return null
            NEXUS_URL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
            NEXUS_UPDATE_KEY_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
            return null
        }

        fun resolveKnownNexusId(uniqueId: String): String? {
            val normalized = uniqueId.trim().lowercase(Locale.ROOT)
            if (normalized.isEmpty()) return null
            KNOWN_FRAMEWORK_IDS[normalized]?.let { return it }
            // Also allow matching by friendly framework name (e.g. "Content Patcher")
            val compact = normalized.replace(" ", "")
            return KNOWN_FRAMEWORK_IDS.entries.firstOrNull { (k, _) ->
                k.substringAfter('.').equals(compact, ignoreCase = true)
            }?.value
        }
    }

    /**
     * Resolves [uniqueId] to a Nexus Mod ID, checking the offline framework table first
     * and falling back to smapi.io v3 metadata lookup.
     */
    suspend fun resolveNexusId(uniqueId: String): String? {
        resolveKnownNexusId(uniqueId)?.let { return it }
        val trimmed = uniqueId.trim()
        if (trimmed.isEmpty()) return null

        return withContext(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put(
                        "mods",
                        JSONArray().put(
                            JSONObject().apply {
                                put("id", trimmed)
                            }
                        )
                    )
                    put("includeExtendedMetadata", false)
                }
                val request = Request.Builder()
                    .url(SMAPI_API_URL)
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val body = response.body?.string().orEmpty()
                    val array = JSONArray(body)
                    if (array.length() == 0) return@withContext null
                    val modObj = array.optJSONObject(0) ?: return@withContext null
                    val metadata = modObj.optJSONObject("metadata")
                    val suggestedUrl = modObj.optJSONObject("suggestedUpdate")?.optString("url")
                    val mainUrl = metadata?.optJSONObject("main")?.optString("url")
                    listOfNotNull(suggestedUrl, mainUrl).firstNotNullOfOrNull { parseNexusModIdFromUrl(it) }
                }
            } catch (e: Exception) {
                AppLogger.w(TAG, "Failed to resolve Nexus ID for $trimmed via smapi.io", e)
                null
            }
        }
    }
}
