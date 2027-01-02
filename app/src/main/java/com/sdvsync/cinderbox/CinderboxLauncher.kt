package com.sdvsync.cinderbox

import android.content.Context
import android.content.Intent
import com.sdvsync.logging.AppLogger
import com.sdvsync.runtime.JunimoHostBridge

object CinderboxLauncher {
    const val CINDERBOX_PACKAGE = "com.game.cinderbox"
    private const val TAG = "CinderboxLauncher"

    fun isInstalled(context: Context): Boolean {
        if (JunimoHostBridge.isEmbeddedSmapiHost) return true
        return try {
            context.packageManager.getLaunchIntentForPackage(CINDERBOX_PACKAGE) != null
        } catch (_: Exception) {
            false
        }
    }

    fun launch(context: Context): Boolean {
        if (JunimoHostBridge.isEmbeddedSmapiHost) {
            runCatching { cleanupLegacyJunimoHudMod(context) }
            return JunimoHostBridge.launchEmbeddedGame(context)
        }
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(CINDERBOX_PACKAGE)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to launch Cinderbox", e)
            false
        }
    }

    /**
     * Removes any leftover JunimoMobileHUD mod folder from previous versions so the game
     * runs cleanly with vanilla Stardew Valley HUD & controls.
     */
    private fun cleanupLegacyJunimoHudMod(context: Context) {
        val dirs = listOfNotNull(
            JunimoHostBridge.modsDir(context),
            java.io.File(CinderboxPaths.MODS_DIR)
        ).distinctBy { it.absolutePath }
        dirs.forEach { modsDir ->
            listOf("JunimoMobileHUD", ".JunimoMobileHUD").forEach { name ->
                val target = java.io.File(modsDir, name)
                if (target.exists()) {
                    target.deleteRecursively()
                    AppLogger.i(TAG, "Removed legacy mod directory: ${target.absolutePath}")
                }
            }
        }
    }
}
