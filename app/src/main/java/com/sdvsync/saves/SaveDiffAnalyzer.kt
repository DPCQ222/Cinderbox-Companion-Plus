package com.sdvsync.saves

enum class SaveDiffVerdict {
    IN_SYNC,
    CLOUD_AHEAD,
    LOCAL_AHEAD,
    CLOUD_ONLY,
    LOCAL_ONLY,
    CONFLICT,
    UNKNOWN
}

data class SaveSideSummary(
    val farmerName: String,
    val farmName: String,
    val year: Int,
    val season: Int,
    val dayOfMonth: Int,
    val daysPlayed: Int,
    val millisecondsPlayed: Long,
    val money: Int,
    val gameVersion: String
)

data class SaveDiffReport(
    val verdict: SaveDiffVerdict,
    val cloud: SaveSideSummary?,
    val local: SaveSideSummary?,
    val dayDelta: Int = 0,
    val playtimeDeltaMs: Long = 0L,
    val moneyDelta: Int = 0,
    val versionMismatch: Boolean = false
)

object SaveDiffAnalyzer {

    fun analyze(cloudMeta: SaveMetadata?, localMeta: SaveMetadata?): SaveDiffReport {
        val cloudSummary = cloudMeta?.toSummary()
        val localSummary = localMeta?.toSummary()

        if (cloudMeta == null && localMeta == null) {
            return SaveDiffReport(verdict = SaveDiffVerdict.UNKNOWN, cloud = null, local = null)
        }
        if (cloudMeta != null && localMeta == null) {
            return SaveDiffReport(verdict = SaveDiffVerdict.CLOUD_ONLY, cloud = cloudSummary, local = null)
        }
        if (cloudMeta == null && localMeta != null) {
            return SaveDiffReport(verdict = SaveDiffVerdict.LOCAL_ONLY, cloud = null, local = localSummary)
        }

        val cloud = cloudMeta!!
        val local = localMeta!!
        val dayDelta = local.daysPlayed - cloud.daysPlayed
        val playtimeDelta = local.millisecondsPlayed - cloud.millisecondsPlayed
        val moneyDelta = local.money - cloud.money
        val versionMismatch = cloud.gameVersion.isNotBlank() &&
            local.gameVersion.isNotBlank() &&
            cloud.gameVersion != local.gameVersion

        val verdict = when {
            cloud.daysPlayed > local.daysPlayed -> SaveDiffVerdict.CLOUD_AHEAD
            local.daysPlayed > cloud.daysPlayed -> SaveDiffVerdict.LOCAL_AHEAD
            cloud.millisecondsPlayed == local.millisecondsPlayed &&
                cloud.money == local.money &&
                cloud.gameVersion == local.gameVersion &&
                cloud.farmerName == local.farmerName -> SaveDiffVerdict.IN_SYNC
            cloud.millisecondsPlayed > local.millisecondsPlayed -> SaveDiffVerdict.CLOUD_AHEAD
            local.millisecondsPlayed > cloud.millisecondsPlayed -> SaveDiffVerdict.LOCAL_AHEAD
            else -> SaveDiffVerdict.CONFLICT
        }

        return SaveDiffReport(
            verdict = verdict,
            cloud = cloudSummary,
            local = localSummary,
            dayDelta = dayDelta,
            playtimeDeltaMs = playtimeDelta,
            moneyDelta = moneyDelta,
            versionMismatch = versionMismatch
        )
    }

    private fun SaveMetadata.toSummary(): SaveSideSummary = SaveSideSummary(
        farmerName = farmerName,
        farmName = farmName,
        year = year,
        season = season,
        dayOfMonth = dayOfMonth,
        daysPlayed = daysPlayed,
        millisecondsPlayed = millisecondsPlayed,
        money = money,
        gameVersion = gameVersion
    )
}

/**
 * Lightweight in-memory cache of the latest cloud/local SaveMetadata fetched by Dashboard,
 * so SyncDetailScreen can display an instant side-by-side diff without an extra network round-trip.
 */
object SaveDiffCache {
    private val map = java.util.concurrent.ConcurrentHashMap<String, Pair<SaveMetadata?, SaveMetadata?>>()

    fun put(folderName: String, cloudMeta: SaveMetadata?, localMeta: SaveMetadata?) {
        map[folderName] = cloudMeta to localMeta
    }

    fun get(folderName: String): Pair<SaveMetadata?, SaveMetadata?>? = map[folderName]
}
