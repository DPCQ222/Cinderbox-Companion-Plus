package com.sdvsync.security

import android.content.Context
import android.content.SharedPreferences
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.sdvsync.logging.AppLogger
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Base64

/**
 * Minimal AEAD encryption contract so secure storage can be unit-tested on JVM
 * without requiring Android Keystore.
 */
interface SecureCipher {
    fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray
    fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray
}

/**
 * Simple key-value persistence backing for [SecureStorage].
 */
interface KeyValueBacking {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
    fun clearPrefix(prefix: String)
}

internal class SharedPrefsKeyValueBacking(private val prefs: SharedPreferences) : KeyValueBacking {
    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    override fun clearPrefix(prefix: String) {
        val keys = prefs.all.keys.filter { it.startsWith(prefix) }
        if (keys.isEmpty()) return
        prefs.edit().apply {
            keys.forEach { remove(it) }
            apply()
        }
    }
}

/**
 * Unified Tink-backed encrypted storage for credentials (Steam session, Nexus API key)
 * and encrypted binary files (Steam sentry).
 *
 * Uses local Google Tink (no Google Play Services required) with Android Keystore
 * master-key wrapping and automatic corruption recovery.
 */
class SecureStorage(private val backing: KeyValueBacking, private val cipher: SecureCipher) {

    companion object {
        private const val TAG = "SecureStorage"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"

        const val KEYSET_PREFS_NAME = "sdvsync_tink_keyset"
        const val KEYSET_NAME = "sdvsync_master_keyset"
        const val MASTER_KEY_ALIAS = "sdvsync_tink_master_key"
        const val SECURE_PREFS_NAME = "sdvsync_secure_prefs"

        @Volatile
        private var tinkRegistered = false

        private fun ensureTinkRegistered() {
            if (!tinkRegistered) {
                synchronized(this) {
                    if (!tinkRegistered) {
                        AeadConfig.register()
                        tinkRegistered = true
                    }
                }
            }
        }

        fun create(context: Context): SecureStorage {
            val appContext = context.applicationContext
            ensureTinkRegistered()
            val aead = createOrRecoverAead(appContext)
            val cipher = TinkAeadCipher(aead)
            val prefs = appContext.getSharedPreferences(SECURE_PREFS_NAME, Context.MODE_PRIVATE)
            return SecureStorage(SharedPrefsKeyValueBacking(prefs), cipher)
        }

        private fun createOrRecoverAead(context: Context): Aead = try {
            buildKeystoreAead(context)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Tink keyset/Keystore corrupted; resetting secure storage to recover", e)
            resetCorruptedKeystoreAndPrefs(context)
            try {
                buildKeystoreAead(context)
            } catch (retryError: Exception) {
                AppLogger.e(
                    TAG,
                    "AndroidKeyStore recovery failed; falling back to private software keyset",
                    retryError
                )
                buildSoftwareFallbackAead(context)
            }
        }

        private fun buildKeystoreAead(context: Context): Aead {
            val handle = AndroidKeysetManager.Builder()
                .withSharedPref(context, KEYSET_NAME, KEYSET_PREFS_NAME)
                .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                .withMasterKeyUri("android-keystore://$MASTER_KEY_ALIAS")
                .build()
                .keysetHandle
            return handle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        }

        private fun buildSoftwareFallbackAead(context: Context): Aead {
            val handle = AndroidKeysetManager.Builder()
                .withSharedPref(context, "${KEYSET_NAME}_fallback", "${KEYSET_PREFS_NAME}_fallback")
                .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                .build()
                .keysetHandle
            return handle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        }

        private fun resetCorruptedKeystoreAndPrefs(context: Context) {
            listOf(KEYSET_PREFS_NAME, SECURE_PREFS_NAME).forEach { name ->
                runCatching { context.deleteSharedPreferences(name) }
                runCatching {
                    val file = File(context.applicationInfo.dataDir, "shared_prefs/$name.xml")
                    if (file.exists()) file.delete()
                }
            }
            runCatching {
                val sentryDir = File(context.filesDir, "sentry")
                sentryDir.listFiles()?.forEach { it.delete() }
            }
            runCatching {
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
                keyStore.load(null)
                if (keyStore.containsAlias(MASTER_KEY_ALIAS)) {
                    keyStore.deleteEntry(MASTER_KEY_ALIAS)
                }
            }.onFailure { e ->
                AppLogger.w(TAG, "Failed to delete corrupted Keystore alias", e)
            }
        }
    }

    private fun scopedKey(namespace: String, key: String): String = "$namespace:$key"

    fun putString(namespace: String, key: String, value: String?) {
        val fullKey = scopedKey(namespace, key)
        if (value == null) {
            backing.remove(fullKey)
            return
        }
        val encrypted = cipher.encrypt(
            value.toByteArray(StandardCharsets.UTF_8),
            fullKey.toByteArray(StandardCharsets.UTF_8)
        )
        backing.putString(fullKey, Base64.getEncoder().encodeToString(encrypted))
    }

    fun getString(namespace: String, key: String): String? {
        val fullKey = scopedKey(namespace, key)
        val encoded = backing.getString(fullKey) ?: return null
        return try {
            val ciphertext = Base64.getDecoder().decode(encoded)
            val plaintext = cipher.decrypt(ciphertext, fullKey.toByteArray(StandardCharsets.UTF_8))
            String(plaintext, StandardCharsets.UTF_8)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Corrupted secure entry '$fullKey'; clearing entry", e)
            backing.remove(fullKey)
            null
        }
    }

    fun putLong(namespace: String, key: String, value: Long) {
        putString(namespace, key, value.toString())
    }

    fun getLong(namespace: String, key: String, defaultValue: Long = 0L): Long =
        getString(namespace, key)?.toLongOrNull() ?: defaultValue

    fun putInt(namespace: String, key: String, value: Int) {
        putString(namespace, key, value.toString())
    }

    fun getInt(namespace: String, key: String, defaultValue: Int = 0): Int =
        getString(namespace, key)?.toIntOrNull() ?: defaultValue

    fun remove(namespace: String, key: String) {
        backing.remove(scopedKey(namespace, key))
    }

    fun clearNamespace(namespace: String) {
        backing.clearPrefix("$namespace:")
    }

    fun writeEncryptedFile(file: File, data: ByteArray, associatedData: String) {
        file.parentFile?.mkdirs()
        val encrypted = cipher.encrypt(data, associatedData.toByteArray(StandardCharsets.UTF_8))
        val tempFile = File(file.parentFile, "${file.name}.tmp")
        tempFile.writeBytes(encrypted)
        if (file.exists() && !file.delete()) {
            // Fall back to direct overwrite if delete fails on some filesystems
            file.writeBytes(encrypted)
            tempFile.delete()
            return
        }
        if (!tempFile.renameTo(file)) {
            file.writeBytes(encrypted)
            tempFile.delete()
        }
    }

    fun readEncryptedFile(file: File, associatedData: String): ByteArray? {
        if (!file.exists()) return null
        return try {
            val encrypted = file.readBytes()
            cipher.decrypt(encrypted, associatedData.toByteArray(StandardCharsets.UTF_8))
        } catch (e: Exception) {
            AppLogger.w(TAG, "Corrupted encrypted file '${file.name}'; deleting", e)
            file.delete()
            null
        }
    }
}

private class TinkAeadCipher(private val aead: Aead) : SecureCipher {
    override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray =
        aead.encrypt(plaintext, associatedData)

    override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray =
        aead.decrypt(ciphertext, associatedData)
}
