package com.sdvsync.saves

import java.io.File
import java.security.MessageDigest

data class IntegrityCheckResult(
    val valid: Boolean,
    val hasManifest: Boolean,
    val verifiedFiles: Int = 0,
    val mismatches: List<String> = emptyList()
)

object SaveIntegrityUtil {
    const val MANIFEST_FILENAME = "manifest.sha256"

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        val bytes = digest.digest()
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    fun writeManifest(backupDir: File, fileHashes: Map<String, String>) {
        if (fileHashes.isEmpty()) return
        val content = fileHashes.entries
            .sortedBy { it.key }
            .joinToString("\n") { (name, hash) -> "$hash  $name" } + "\n"
        File(backupDir, MANIFEST_FILENAME).writeText(content, Charsets.UTF_8)
    }

    fun parseManifest(text: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        for (line in text.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val sep = trimmed.indexOf("  ")
            if (sep > 0) {
                val hash = trimmed.substring(0, sep).trim().lowercase()
                val name = trimmed.substring(sep + 2).trim()
                if (hash.length == 64 && name.isNotEmpty()) {
                    result[name] = hash
                }
            }
        }
        return result
    }

    fun verifyBackupDirectory(backupDir: File): IntegrityCheckResult {
        if (!backupDir.exists() || !backupDir.isDirectory) {
            return IntegrityCheckResult(valid = false, hasManifest = false, mismatches = listOf("Directory missing"))
        }
        val manifestFile = File(backupDir, MANIFEST_FILENAME)
        if (!manifestFile.exists()) {
            val count = backupDir.listFiles()?.count { it.isFile && it.name != MANIFEST_FILENAME } ?: 0
            return IntegrityCheckResult(valid = count > 0, hasManifest = false, verifiedFiles = count)
        }

        val expected = parseManifest(manifestFile.readText(Charsets.UTF_8))
        if (expected.isEmpty()) {
            return IntegrityCheckResult(
                valid = false,
                hasManifest = true,
                mismatches = listOf("Empty or invalid $MANIFEST_FILENAME")
            )
        }

        val mismatches = mutableListOf<String>()
        var verified = 0
        for ((name, expectedHash) in expected) {
            val target = File(backupDir, name)
            if (!target.exists() || !target.isFile) {
                mismatches.add("Missing file: $name")
                continue
            }
            val actualHash = sha256Hex(target)
            if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                mismatches.add("Checksum mismatch: $name")
            } else {
                verified++
            }
        }
        return IntegrityCheckResult(
            valid = mismatches.isEmpty(),
            hasManifest = true,
            verifiedFiles = verified,
            mismatches = mismatches
        )
    }

    fun verifyInMemoryFiles(
        files: Map<String, ByteArray>,
        expectedChecksums: Map<String, String>
    ): IntegrityCheckResult {
        if (expectedChecksums.isEmpty()) {
            return IntegrityCheckResult(valid = true, hasManifest = false, verifiedFiles = files.size)
        }
        val mismatches = mutableListOf<String>()
        var verified = 0
        for ((name, expectedHash) in expectedChecksums) {
            val bytes = files[name]
            if (bytes == null) {
                mismatches.add("Missing file: $name")
                continue
            }
            val actual = sha256Hex(bytes)
            if (!actual.equals(expectedHash, ignoreCase = true)) {
                mismatches.add("Checksum mismatch: $name")
            } else {
                verified++
            }
        }
        return IntegrityCheckResult(
            valid = mismatches.isEmpty(),
            hasManifest = true,
            verifiedFiles = verified,
            mismatches = mismatches
        )
    }
}
