package com.sdvsync.mods

import com.github.junrar.Archive
import com.github.junrar.exception.UnsupportedRarV5Exception
import java.io.File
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

internal object ModArchiveExtractor {
    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B)
    private val SEVEN_Z_MAGIC = byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C)
    private val RAR5_MAGIC = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
    private val RAR4_MAGIC = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00)

    fun detectFormat(file: File): ModArchiveFormat {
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

    fun extract(archiveFile: File, destDir: File) {
        when (detectFormat(archiveFile)) {
            ModArchiveFormat.ZIP -> extractZip(archiveFile, destDir)
            ModArchiveFormat.SEVEN_Z -> extractSevenZ(archiveFile, destDir)
            ModArchiveFormat.RAR4 -> extractRar(archiveFile, destDir)
            ModArchiveFormat.RAR5 -> throw IllegalArgumentException(
                "RAR5 archives are not supported. Please re-compress as .zip or .7z."
            )
            ModArchiveFormat.UNKNOWN -> extractZip(archiveFile, destDir)
        }
    }

    private fun extractZip(zipFile: File, destDir: File) {
        ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val target = resolveSafeTarget(destDir, entry.name)
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().buffered().use { out ->
                        zip.copyTo(out)
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    }

    private fun extractSevenZ(archiveFile: File, destDir: File) {
        try {
            SevenZFile.builder().setFile(archiveFile).get().use { sevenZ ->
                var entry = sevenZ.nextEntry
                val buffer = ByteArray(64 * 1024)
                while (entry != null) {
                    val target = resolveSafeTarget(destDir, entry.name)
                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        target.outputStream().buffered().use { out ->
                            var read: Int
                            while (sevenZ.read(buffer).also { read = it } != -1) {
                                out.write(buffer, 0, read)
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

    private fun extractRar(archiveFile: File, destDir: File) {
        try {
            Archive(archiveFile).use { archive ->
                if (archive.isEncrypted) {
                    throw IllegalArgumentException("Password-protected .rar archives are not supported.")
                }
                var header = archive.nextFileHeader()
                while (header != null) {
                    val entryName = header.fileName.replace('\\', '/')
                    val target = resolveSafeTarget(destDir, entryName)
                    if (header.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        target.outputStream().buffered().use { out ->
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

    private fun resolveSafeTarget(destDir: File, entryName: String): File {
        val file = File(destDir, entryName)
        val canonicalDest = destDir.canonicalPath + File.separator
        if (!file.canonicalPath.startsWith(canonicalDest)) {
            throw SecurityException("Archive entry outside target dir: $entryName")
        }
        return file
    }

    private fun matchesPrefix(data: ByteArray, prefix: ByteArray): Boolean {
        if (data.size < prefix.size) return false
        for (i in prefix.indices) {
            if (data[i] != prefix[i]) return false
        }
        return true
    }
}
