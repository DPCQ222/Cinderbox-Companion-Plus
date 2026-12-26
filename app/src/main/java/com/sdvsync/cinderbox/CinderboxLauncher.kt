package com.sdvsync.cinderbox

import android.content.Context
import android.content.Intent
import com.sdvsync.logging.AppLogger

object CinderboxLauncher {
    const val CINDERBOX_PACKAGE = "com.game.cinderbox"
    private const val TAG = "CinderboxLauncher"

    fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getLaunchIntentForPackage(CINDERBOX_PACKAGE) != null
    } catch (_: Exception) {
        false
    }

    fun launch(context: Context): Boolean = try {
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
