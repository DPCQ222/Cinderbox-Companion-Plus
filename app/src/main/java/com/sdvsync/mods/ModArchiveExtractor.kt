package com.sdvsync.mods

import com.github.junrar.Archive
import com.github.junrar.exception.UnsupportedRarV5Exception
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.util.zip.ZipInputStream
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.sevenz.SevenZFile

internal enum class ModArchiveFormat {
    ZIP,
    SEVEN_Z,
    RAR4,
    RAR5,
    UNKNOWN
}

internal data class ArchiveExtractLimits(
    val maxTotalBytes: Long = 1024L * 1024L * 1024L, // 1 GiB
    val maxEntryBytes: Long = 256L * 1024L * 1024L, // 256 MiB
    val maxEntries: Int = 10_000
)

internal object ModArchiveExtractor {
    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B)
    private val SEVEN_Z_MAGIC = byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C)
    private val RAR5_MAGIC = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
    private val RAR4_MAGIC = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00)

    private const val UNIX_SYMLINK_TYPE_MASK = 0xF000
    private const val UNIX_SYMLINK_TYPE = 0xA000

    fun detectFormat(file: File): ModArchiveFormat {
        if (!file.isFile || file.length() <= 0L) return ModArchiveFormat.UNKNOWN
        val header = ByteArray(8)
        val read = file.inputStream().use { it.read(header) }
        return detectFormatFromHeader(header, read)
    }

    internal fun detectFormatFromHeader(header: ByteArray, length: Int = header.size): ModArchiveFormat = when {
        length >= 8 && matchesPrefix(header, RAR5_MAGIC) -> ModArchiveFormat.RAR5
        length >= 7 && matchesPrefix(header, RAR4_MAGIC) -> ModArchiveFormat.RAR4
        length >= 6 && matchesPrefix(header, SEVEN_Z_MAGIC) -> ModArchiveFormat.SEVEN_Z
        length >= 2 && matchesPrefix(header, ZIP_MAGIC) -> ModArchiveFormat.ZIP
        else -> ModArchiveFormat.UNKNOWN
    }

    fun extract(archiveFile: File, destDir: File, limits: ArchiveExtractLimits = ArchiveExtractLimits()) {
        require(archiveFile.isFile && archiveFile.length() > 0L) {
            "Archive file is missing or empty: ${archiveFile.name}"
        }
        if (!destDir.exists()) {
            destDir.mkdirs()
        }
        require(destDir.isDirectory) {
            "Extraction destination is not a directory: ${destDir.absolutePath}"
        }

        when (detectFormat(archiveFile)) {
            ModArchiveFormat.ZIP -> extractZip(archiveFile, destDir, limits)
            ModArchiveFormat.SEVEN_Z -> extractSevenZ(archiveFile, destDir, limits)
            ModArchiveFormat.RAR4 -> extractRar(archiveFile, destDir, limits)
            ModArchiveFormat.RAR5 -> throw IllegalArgumentException(
                "RAR5 archives are not supported. Please re-compress as .zip or .7z."
            )
            ModArchiveFormat.UNKNOWN -> throw IllegalArgumentException(
                "Unsupported or corrupted archive format: ${archiveFile.name}. Supported formats: .zip, .7z, .rar (RAR4)."
            )
        }
    }

    private class ExtractionQuota(private val limits: ArchiveExtractLimits) {
        var entryCount: Int = 0
            private set
        var totalBytes: Long = 0L
            private set

        fun recordEntry(entryName: String) {
            entryCount++
            if (entryCount > limits.maxEntries) {
                throw SecurityException(
                    "Archive exceeds maximum allowed entry count (${limits.maxEntries}) at $entryName"
                )
            }
        }

        fun copyBounded(input: InputStream, output: OutputStream, entryName: String) {
            val buffer = ByteArray(64 * 1024)
            var entryBytes = 0L
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                entryBytes += read
                totalBytes += read
                if (entryBytes > limits.maxEntryBytes) {
                    throw SecurityException(
                        "Archive entry exceeds maximum size (${limits.maxEntryBytes} bytes): $entryName"
                    )
                }
                if (totalBytes > limits.maxTotalBytes) {
                    throw SecurityException(
                        "Archive exceeds maximum total extracted size (${limits.maxTotalBytes} bytes)"
                    )
                }
                output.write(buffer, 0, read)
            }
        }
    }

    private fun extractZip(zipFile: File, destDir: File, limits: ArchiveExtractLimits) {
        val quota = ExtractionQuota(limits)
        ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val entryName = entry.name.replace('\\', '/')
                quota.recordEntry(entryName)
                val target = resolveSafeTarget(destDir, entryName)
                if (entry.isDirectory) {
                    ensureSafeDirectory(destDir, target)
                } else {
                    target.parentFile?.let { ensureSafeDirectory(destDir, it) }
                    rejectIfSymlink(target, entryName)
                    target.outputStream().buffered().use { out ->
                        quota.copyBounded(zip, out, entryName)
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    }

    private fun extractSevenZ(archiveFile: File, destDir: File, limits: ArchiveExtractLimits) {
        val quota = ExtractionQuota(limits)
        try {
            SevenZFile.builder().setFile(archiveFile).get().use { sevenZ ->
                var entry = sevenZ.nextEntry
                val buffer = ByteArray(64 * 1024)
                while (entry != null) {
                    val entryName = entry.name.replace('\\', '/')
                    quota.recordEntry(entryName)
                    if (entry.hasWindowsAttributes && (entry.windowsAttributes and 0x0400) != 0) {
                        throw SecurityException(
                            "Symbolic links / reparse points are not allowed in archives: $entryName"
                        )
                    }
                    val target = resolveSafeTarget(destDir, entryName)
                    if (entry.isDirectory) {
                        ensureSafeDirectory(destDir, target)
                    } else {
                        target.parentFile?.let { ensureSafeDirectory(destDir, it) }
                        rejectIfSymlink(target, entryName)
                        var entryBytes = 0L
                        target.outputStream().buffered().use { out ->
                            while (true) {
                                val read = sevenZ.read(buffer)
                                if (read == -1) break
                                entryBytes += read
                                if (entryBytes > limits.maxEntryBytes) {
                                    throw SecurityException(
                                        "Archive entry exceeds maximum size (${limits.maxEntryBytes} bytes): $entryName"
                                    )
                                }
                                // Account against total quota via bounded write
                                val chunk = java.io.ByteArrayInputStream(buffer, 0, read)
                                quota.copyBounded(chunk, out, entryName)
                            }
                        }
                    }
                    entry = sevenZ.nextEntry
                }
            }
        } catch (e: PasswordRequiredException) {
            throw IllegalArgumentException("Password-protected .7z archives are not supported.", e)
        }
    }

    private fun extractRar(archiveFile: File, destDir: File, limits: ArchiveExtractLimits) {
        val quota = ExtractionQuota(limits)
        try {
            Archive(archiveFile).use { archive ->
                if (archive.isEncrypted) {
                    throw IllegalArgumentException("Password-protected .rar archives are not supported.")
                }
                var header = archive.nextFileHeader()
                while (header != null) {
                    val entryName = header.fileName.replace('\\', '/')
                    quota.recordEntry(entryName)
                    val isUnixSymlink =
                        (header.fileAttr and UNIX_SYMLINK_TYPE_MASK) == UNIX_SYMLINK_TYPE
                    if (isUnixSymlink) {
                        throw SecurityException("Symbolic links are not allowed in RAR archives: $entryName")
                    }
                    val target = resolveSafeTarget(destDir, entryName)
                    if (header.isDirectory) {
                        ensureSafeDirectory(destDir, target)
                    } else {
                        target.parentFile?.let { ensureSafeDirectory(destDir, it) }
                        rejectIfSymlink(target, entryName)
                        val boundedOut = BoundedOutputStream(
                            delegate = target.outputStream().buffered(),
                            limits = limits,
                            entryName = entryName,
                            onBytesWritten = { delta ->
                                // Check cumulative limit through quota check
                                if (quota.totalBytes + delta > limits.maxTotalBytes) {
                                    throw SecurityException(
                                        "Archive exceeds maximum total extracted size (${limits.maxTotalBytes} bytes)"
                                    )
                                }
                            }
                        )
                        boundedOut.use { out ->
                            archive.extractFile(header, out)
                        }
                    }
                    header = archive.nextFileHeader()
                }
            }
        } catch (e: UnsupportedRarV5Exception) {
            throw IllegalArgumentException(
                "RAR5 archives are not supported. Please re-compress as .zip or .7z.",
                e
            )
        }
    }

    private class BoundedOutputStream(
        private val delegate: OutputStream,
        private val limits: ArchiveExtractLimits,
        private val entryName: String,
        private val onBytesWritten: (Long) -> Unit
    ) : OutputStream() {
        private var written = 0L

        override fun write(b: Int) {
            account(1)
            delegate.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            account(len.toLong())
            delegate.write(b, off, len)
        }

        private fun account(delta: Long) {
            written += delta
            if (written > limits.maxEntryBytes) {
                throw SecurityException(
                    "Archive entry exceeds maximum size (${limits.maxEntryBytes} bytes): $entryName"
                )
            }
            onBytesWritten(written)
        }

        override fun flush() = delegate.flush()
        override fun close() = delegate.close()
    }

    private fun resolveSafeTarget(destDir: File, entryName: String): File {
        val normalized = entryName.replace('\\', '/')
        if (normalized.isBlank() || normalized.startsWith("/") || normalized.contains('\u0000')) {
            throw SecurityException("Invalid archive entry path: $entryName")
        }
        val segments = normalized.split('/')
        if (segments.any { it == ".." }) {
            throw SecurityException("Path traversal detected in archive entry: $entryName")
        }
        val file = File(destDir, normalized)
        val canonicalDest = destDir.canonicalPath.trimEnd(File.separatorChar) + File.separator
        val canonicalTarget = file.canonicalPath
        if (canonicalTarget != destDir.canonicalPath && !canonicalTarget.startsWith(canonicalDest)) {
            throw SecurityException("Archive entry outside target dir: $entryName")
        }
        return file
    }

    private fun ensureSafeDirectory(destDir: File, dir: File) {
        val canonicalDest = destDir.canonicalPath.trimEnd(File.separatorChar)
        var cursor: File? = dir
        val chain = mutableListOf<File>()
        while (cursor != null && cursor.canonicalPath != canonicalDest) {
            chain.add(cursor)
            cursor = cursor.parentFile
        }
        for (node in chain.asReversed()) {
            if (node.exists() && Files.isSymbolicLink(node.toPath())) {
                throw SecurityException("Symlink directory traversal blocked: ${node.name}")
            }
        }
        dir.mkdirs()
    }

    private fun rejectIfSymlink(target: File, entryName: String) {
        if (target.exists() && Files.isSymbolicLink(target.toPath())) {
            throw SecurityException("Refusing to write through symbolic link: $entryName")
        }
    }

    private fun matchesPrefix(data: ByteArray, prefix: ByteArray): Boolean {
        if (data.size < prefix.size) return false
        for (i in prefix.indices) {
            if (data[i] != prefix[i]) return false
        }
        return true
    }
}
