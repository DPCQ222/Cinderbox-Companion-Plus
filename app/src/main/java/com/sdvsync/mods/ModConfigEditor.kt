package com.sdvsync.mods

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

object ModConfigEditor {
    const val CONFIG_FILENAME = "config.json"
    const val BACKUP_FILENAME = "config.json.bak"

    fun configFile(modDir: File): File = File(modDir, CONFIG_FILENAME)

    fun backupFile(modDir: File): File = File(modDir, BACKUP_FILENAME)

    fun hasConfig(modDir: File): Boolean = configFile(modDir).isFile

    fun hasBackup(modDir: File): Boolean = backupFile(modDir).isFile

    fun readConfig(modDir: File): String? {
        val file = configFile(modDir)
        if (!file.isFile) return null
        return file.readText().removePrefix("\uFEFF")
    }

    /** Returns null if [raw] is a valid JSON object or array, otherwise the parser error message. */
    fun validateJson(raw: String): String? = formatJson(raw).exceptionOrNull()?.message

    /** Validates and pretty-prints [raw] with 2-space indentation. */
    fun formatJson(raw: String): Result<String> = runCatching {
        val trimmed = raw.removePrefix("\uFEFF").trim()
        require(trimmed.isNotEmpty()) { "JSON content cannot be empty" }
        when {
            trimmed.startsWith("{") -> JSONObject(trimmed).toString(2)
            trimmed.startsWith("[") -> JSONArray(trimmed).toString(2)
            else -> throw IllegalArgumentException("JSON must start with '{' or '['")
        }
    }

    /**
     * Validates [content], backs up the existing config.json to config.json.bak,
     * and writes the new config atomically.
     */
    fun saveConfig(modDir: File, content: String): Result<Unit> = runCatching {
        val error = validateJson(content)
        require(error == null) { error ?: "Invalid JSON" }

        val target = configFile(modDir)
        val backup = backupFile(modDir)
        if (target.isFile) {
            target.copyTo(backup, overwrite = true)
        }

        val temp = File(modDir, "$CONFIG_FILENAME.tmp")
        temp.writeText(content)
        if (!temp.renameTo(target)) {
            target.writeText(content)
            temp.delete()
        }
    }

    fun restoreBackup(modDir: File): Result<String> = runCatching {
        val backup = backupFile(modDir)
        require(backup.isFile) { "No config backup found" }
        val text = backup.readText().removePrefix("\uFEFF")
        val target = configFile(modDir)
        target.writeText(text)
        text
    }
}
