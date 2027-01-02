package com.sdvsync.fileaccess

import com.sdvsync.logging.AppLogger
import java.io.File

/**
 * Direct `java.io.File` access inside the app's own external files directory
 * (`/Android/data/com.sdvsync.plus/files/`) when running with the embedded SMAPI host.
 *
 * Requires zero storage permissions on Android 11–16 because Android always grants
 * an app full read/write access to its own `getExternalFilesDir(null)`.
 */
class EmbeddedAppStorageAccess : FileAccessStrategy {

    override val name = "Embedded SMAPI Storage"

    companion object {
        private const val TAG = "EmbeddedAppStorage"
    }

    override suspend fun exists(file: File): Boolean = file.exists()

    override suspend fun listDirectories(dir: File): List<String>? {
        if (!dir.exists()) return null
        return dir.listFiles()
            ?.filter { it.isDirectory }
            ?.map { it.name }
    }

    override suspend fun listFiles(dir: File): List<String>? {
        if (!dir.exists()) return null
        return dir.listFiles()
            ?.filter { it.isFile }
            ?.map { it.name }
    }

    override suspend fun readFile(file: File): ByteArray? = try {
        if (file.exists()) file.readBytes() else null
    } catch (e: Exception) {
        AppLogger.e(TAG, "readFile failed: ${file.absolutePath}", e)
        null
    }

    override suspend fun writeFile(file: File, data: ByteArray): Boolean = try {
        file.parentFile?.mkdirs()
        file.writeBytes(data)
        true
    } catch (e: Exception) {
        AppLogger.e(TAG, "writeFile failed: ${file.absolutePath}", e)
        false
    }

    override suspend fun deleteFile(file: File): Boolean = try {
        file.delete()
    } catch (e: Exception) {
        AppLogger.e(TAG, "deleteFile failed: ${file.absolutePath}", e)
        false
    }

    override suspend fun renameFile(from: File, to: File): Boolean = try {
        from.renameTo(to)
    } catch (e: Exception) {
        AppLogger.e(TAG, "renameFile failed: ${from.absolutePath}", e)
        false
    }

    override suspend fun mkdirs(dir: File): Boolean = try {
        dir.mkdirs()
    } catch (e: Exception) {
        AppLogger.e(TAG, "mkdirs failed: ${dir.absolutePath}", e)
        false
    }
}
