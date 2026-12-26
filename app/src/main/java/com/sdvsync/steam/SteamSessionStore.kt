package com.sdvsync.steam

import android.content.Context
import com.sdvsync.security.SecureStorage
import java.io.File

class SteamSessionStore(private val context: Context, private val secureStorage: SecureStorage) {

    companion object {
        private const val NAMESPACE = "steam_session"
        private const val KEY_USERNAME = "username"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_STEAM_ID = "steam_id"
        private const val KEY_CELL_ID = "cell_id"
        private const val KEY_MACHINE_NAME = "machine_name"
    }

    var username: String?
        get() = secureStorage.getString(NAMESPACE, KEY_USERNAME)
        set(value) = secureStorage.putString(NAMESPACE, KEY_USERNAME, value)

    var accessToken: String?
        get() = secureStorage.getString(NAMESPACE, KEY_ACCESS_TOKEN)
        set(value) = secureStorage.putString(NAMESPACE, KEY_ACCESS_TOKEN, value)

    var refreshToken: String?
        get() = secureStorage.getString(NAMESPACE, KEY_REFRESH_TOKEN)
        set(value) = secureStorage.putString(NAMESPACE, KEY_REFRESH_TOKEN, value)

    var steamId: Long
        get() = secureStorage.getLong(NAMESPACE, KEY_STEAM_ID, 0L)
        set(value) = secureStorage.putLong(NAMESPACE, KEY_STEAM_ID, value)

    var cellId: Int
        get() = secureStorage.getInt(NAMESPACE, KEY_CELL_ID, 0)
        set(value) = secureStorage.putInt(NAMESPACE, KEY_CELL_ID, value)

    var machineName: String
        get() = secureStorage.getString(NAMESPACE, KEY_MACHINE_NAME) ?: "SDV-Sync-Android"
        set(value) = secureStorage.putString(NAMESPACE, KEY_MACHINE_NAME, value)

    val sentryDir: File
        get() = File(context.filesDir, "sentry").also { it.mkdirs() }

    fun getSentryFile(username: String): File = File(sentryDir, "$username.sentry")

    fun saveSentryData(username: String, data: ByteArray) {
        val file = getSentryFile(username)
        secureStorage.writeEncryptedFile(file, data, "sentry:$username")
    }

    fun loadSentryData(username: String): ByteArray? {
        val file = getSentryFile(username)
        return secureStorage.readEncryptedFile(file, "sentry:$username")
    }

    fun hasSession(): Boolean = !username.isNullOrEmpty() && !refreshToken.isNullOrEmpty()

    fun clear() {
        secureStorage.clearNamespace(NAMESPACE)
        sentryDir.listFiles()?.forEach { it.delete() }
    }
}
