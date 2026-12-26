package com.sdvsync.security

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecureStorageTest {

    private class InMemoryBacking : KeyValueBacking {
        val map = mutableMapOf<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putString(key: String, value: String) {
            map[key] = value
        }
        override fun remove(key: String) {
            map.remove(key)
        }
        override fun clearPrefix(prefix: String) {
            map.keys.removeAll { it.startsWith(prefix) }
        }
    }

    /**
     * Deterministic authenticated XOR cipher for JVM testing: embeds AAD hash + payload
     * so wrong associated data or corrupted bytes fail decryption deterministically.
     */
    private class FakeAeadCipher : SecureCipher {
        private val keyByte: Byte = 0x5A

        override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
            val tag = associatedData.fold(0) { acc, b -> acc * 31 + b.toInt() }
            val out = ByteArray(4 + plaintext.size)
            out[0] = (tag ushr 24).toByte()
            out[1] = (tag ushr 16).toByte()
            out[2] = (tag ushr 8).toByte()
            out[3] = tag.toByte()
            for (i in plaintext.indices) {
                out[4 + i] = (plaintext[i].toInt() xor keyByte.toInt()).toByte()
            }
            return out
        }

        override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray {
            if (ciphertext.size < 4) error("Truncated ciphertext")
            val expectedTag = associatedData.fold(0) { acc, b -> acc * 31 + b.toInt() }
            val actualTag =
                ((ciphertext[0].toInt() and 0xFF) shl 24) or
                    ((ciphertext[1].toInt() and 0xFF) shl 16) or
                    ((ciphertext[2].toInt() and 0xFF) shl 8) or
                    (ciphertext[3].toInt() and 0xFF)
            if (actualTag != expectedTag) error("AEAD tag mismatch")
            val out = ByteArray(ciphertext.size - 4)
            for (i in out.indices) {
                out[i] = (ciphertext[4 + i].toInt() xor keyByte.toInt()).toByte()
            }
            return out
        }
    }

    @Test
    fun `string int and long values round trip encrypted and stay isolated by namespace`() {
        val backing = InMemoryBacking()
        val storage = SecureStorage(backing, FakeAeadCipher())

        storage.putString("steam_session", "refresh_token", "secret-token-123")
        storage.putLong("steam_session", "steam_id", 76561198000000001L)
        storage.putInt("steam_session", "cell_id", 42)
        storage.putString("nexus_auth", "nexus_api_key", "nexus-key-xyz")

        // Stored value must not be plaintext
        val rawStored = backing.map["steam_session:refresh_token"]
        assertTrue(rawStored != null && !rawStored.contains("secret-token-123"))

        assertEquals("secret-token-123", storage.getString("steam_session", "refresh_token"))
        assertEquals(76561198000000001L, storage.getLong("steam_session", "steam_id"))
        assertEquals(42, storage.getInt("steam_session", "cell_id"))
        assertEquals("nexus-key-xyz", storage.getString("nexus_auth", "nexus_api_key"))

        storage.clearNamespace("steam_session")
        assertNull(storage.getString("steam_session", "refresh_token"))
        assertEquals(0L, storage.getLong("steam_session", "steam_id"))
        // Other namespace remains intact
        assertEquals("nexus-key-xyz", storage.getString("nexus_auth", "nexus_api_key"))
    }

    @Test
    fun `corrupted ciphertext entry returns null and self-heals backing`() {
        val backing = InMemoryBacking()
        val storage = SecureStorage(backing, FakeAeadCipher())
        backing.map["steam_session:refresh_token"] = "not-valid-base64!!!"

        assertNull(storage.getString("steam_session", "refresh_token"))
        assertFalse(backing.map.containsKey("steam_session:refresh_token"))
    }

    @Test
    fun `encrypted file writes atomically and deletes file on corruption`() {
        val tempDir = Files.createTempDirectory("secure_file_test_").toFile()
        try {
            val storage = SecureStorage(InMemoryBacking(), FakeAeadCipher())
            val sentryFile = File(tempDir, "player.sentry")
            val payload = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)

            storage.writeEncryptedFile(sentryFile, payload, "sentry:player")
            assertTrue(sentryFile.exists())
            assertArrayEquals(payload, storage.readEncryptedFile(sentryFile, "sentry:player"))

            // Wrong associated data simulates key mismatch / tampering -> returns null and deletes file
            assertNull(storage.readEncryptedFile(sentryFile, "sentry:other_user"))
            assertFalse(sentryFile.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
