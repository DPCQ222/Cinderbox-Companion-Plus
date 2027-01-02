package com.sdvsync.sync

import android.content.Context
import com.sdvsync.R
import com.sdvsync.logging.AppLogger
import com.sdvsync.saves.SaveMetadata

enum class SyncDirection {
    PULL, // Cloud -> Local
    PUSH, // Local -> Cloud
    SKIP, // Already in sync
    CONFLICT // Need user decision
}

data class SyncComparison(
    val direction: SyncDirection,
    val cloudMeta: SaveMetadata?,
    val localMeta: SaveMetadata?,
    val message: String
)

internal fun decideSyncDirection(cloudMeta: SaveMetadata?, localMeta: SaveMetadata?): SyncDirection = when {
    cloudMeta != null && localMeta == null -> SyncDirection.PULL
    cloudMeta == null && localMeta != null -> SyncDirection.PUSH
    cloudMeta == null && localMeta == null -> SyncDirection.SKIP
    else -> {
        val cloud = cloudMeta!!
        val local = localMeta!!
        when {
            cloud.daysPlayed > local.daysPlayed -> SyncDirection.PULL
            local.daysPlayed > cloud.daysPlayed -> SyncDirection.PUSH
            cloud.gameVersion == local.gameVersion && cloud.farmerName == local.farmerName -> SyncDirection.SKIP
            else -> SyncDirection.CONFLICT
        }
    }
}

/**
 * Three-way conflict detector comparing local hash, cloud hash, and last synced baseline hash.
 * Detects true two-way divergence instead of relying solely on daysPlayed or timestamps.
 * Conservative policy: when both sides exist and hashes cannot be reliably compared, returns CONFLICT.
 */
internal fun decideThreeWaySyncDirection(
    localHash: String?,
    cloudHash: String?,
    baselineHash: String?,
    cloudMeta: SaveMetadata?,
    localMeta: SaveMetadata?
): SyncDirection {
    val hasLocal = !localHash.isNullOrBlank()
    val hasCloud = !cloudHash.isNullOrBlank()

    // Single-sided cases
    if (hasCloud && !hasLocal && localMeta == null) return SyncDirection.PULL
    if (hasLocal && !hasCloud && cloudMeta == null) return SyncDirection.PUSH
    if (!hasLocal && !hasCloud && localMeta == null && cloudMeta == null) return SyncDirection.SKIP

    // If both sides exist but either hash is missing/unreadable, never auto-overwrite
    if (!hasLocal || !hasCloud) {
        return SyncDirection.CONFLICT
    }

    if (localHash == cloudHash) {
        return SyncDirection.SKIP
    }

    if (!baselineHash.isNullOrBlank()) {
        val localChanged = localHash != baselineHash
        val cloudChanged = cloudHash != baselineHash
        return when {
            !localChanged && !cloudChanged -> SyncDirection.SKIP
            localChanged && !cloudChanged -> SyncDirection.PUSH
            !localChanged && cloudChanged -> SyncDirection.PULL
            else -> SyncDirection.CONFLICT
        }
    }

    // No baseline yet, and hashes differ: never treat as SKIP even if daysPlayed/farmerName match
    val metaDecision = decideSyncDirection(cloudMeta, localMeta)
    return if (metaDecision == SyncDirection.SKIP) SyncDirection.CONFLICT else metaDecision
}

internal fun isCloudVersionNewerMajorMinor(cloudVersion: String, localVersion: String?): Boolean {
    if (localVersion == null) return false
    val cloudParts = cloudVersion.split(".").mapNotNull { it.toIntOrNull() }
    val localParts = localVersion.split(".").mapNotNull { it.toIntOrNull() }
    if (cloudParts.size < 2 || localParts.size < 2) return false
    return cloudParts[0] > localParts[0] ||
        (cloudParts[0] == localParts[0] && cloudParts[1] > localParts[1])
}

class ConflictResolver(private val context: Context) {

    companion object {
        private const val TAG = "ConflictResolver"
    }

    /**
     * Compare cloud and local save metadata to determine sync direction.
     */
    fun compare(cloudMeta: SaveMetadata?, localMeta: SaveMetadata?): SyncComparison {
        // Cloud only
        if (cloudMeta != null && localMeta == null) {
            return SyncComparison(
                direction = SyncDirection.PULL,
                cloudMeta = cloudMeta,
                localMeta = null,
                message = context.getString(R.string.conflict_cloud_only)
            )
        }

        // Local only
        if (cloudMeta == null && localMeta != null) {
            return SyncComparison(
                direction = SyncDirection.PUSH,
                cloudMeta = null,
                localMeta = localMeta,
                message = context.getString(R.string.conflict_local_only)
            )
        }

        // Neither exists
        if (cloudMeta == null && localMeta == null) {
            return SyncComparison(
                direction = SyncDirection.SKIP,
                cloudMeta = null,
                localMeta = null,
                message = context.getString(R.string.conflict_no_data)
            )
        }

        // Both exist - compare progress
        val cloud = cloudMeta!!
        val local = localMeta!!

        val cloudDays = cloud.daysPlayed
        val localDays = local.daysPlayed

        val result = when (decideSyncDirection(cloud, local)) {
            SyncDirection.PULL -> SyncComparison(
                direction = SyncDirection.PULL,
                cloudMeta = cloud,
                localMeta = local,
                message = context.getString(R.string.conflict_cloud_ahead, cloudDays, localDays)
            )
            SyncDirection.PUSH -> SyncComparison(
                direction = SyncDirection.PUSH,
                cloudMeta = cloud,
                localMeta = local,
                message = context.getString(R.string.conflict_device_ahead, localDays, cloudDays)
            )
            SyncDirection.SKIP -> SyncComparison(
                direction = SyncDirection.SKIP,
                cloudMeta = cloud,
                localMeta = local,
                message = context.getString(R.string.conflict_in_sync, cloudDays)
            )
            SyncDirection.CONFLICT -> SyncComparison(
                direction = SyncDirection.CONFLICT,
                cloudMeta = cloud,
                localMeta = local,
                message = context.getString(R.string.conflict_same_progress_differ)
            )
        }
        AppLogger.d(TAG, "compare: ${result.direction} — ${result.message}")
        return result
    }

    /**
     * Check if a save version is compatible with the local game.
     * Returns a warning message if there might be issues, null if OK.
     */
    fun checkVersionCompatibility(cloudVersion: String, localVersion: String?): String? =
        if (isCloudVersionNewerMajorMinor(cloudVersion, localVersion)) {
            context.getString(R.string.conflict_version_warning, cloudVersion, localVersion)
        } else {
            null
        }
}
