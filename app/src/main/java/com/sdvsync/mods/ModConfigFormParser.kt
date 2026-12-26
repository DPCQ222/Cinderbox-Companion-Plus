package com.sdvsync.mods

import org.json.JSONArray
import org.json.JSONObject

enum class ConfigFieldType {
    BOOLEAN,
    NUMBER,
    STRING,
    RAW_JSON
}

data class ConfigFormField(
    val path: List<String>,
    val label: String,
    val section: String?,
    val type: ConfigFieldType,
    val value: String
)

/**
 * Bidirectional form parser for SMAPI mod config.json files.
 * Supports top-level primitives and one-level nested objects, preserving all
 * untouched fields and falling back to raw JSON for complex arrays/nested structures.
 */
object ModConfigFormParser {

    fun parseToFormFields(rawJson: String): Result<List<ConfigFormField>> = runCatching {
        val trimmed = rawJson.removePrefix("\uFEFF").trim()
        require(trimmed.startsWith("{")) { "Form view requires a JSON object" }
        val root = JSONObject(trimmed)
        val fields = mutableListOf<ConfigFormField>()

        val keys = root.keys().asSequence().sorted().toList()
        for (key in keys) {
            val value = root.opt(key)
            if (value is JSONObject && value.length() > 0 && isFlatObject(value)) {
                val subKeys = value.keys().asSequence().sorted().toList()
                for (subKey in subKeys) {
                    val subVal = value.opt(subKey)
                    fields.add(buildField(path = listOf(key, subKey), label = subKey, section = key, rawValue = subVal))
                }
            } else {
                fields.add(buildField(path = listOf(key), label = key, section = null, rawValue = value))
            }
        }
        fields
    }

    fun applyFieldChange(rawJson: String, field: ConfigFormField, newValue: String): Result<String> = runCatching {
        val root = JSONObject(rawJson.removePrefix("\uFEFF").trim())
        val targetObj = when (field.path.size) {
            1 -> root
            2 -> root.getJSONObject(field.path[0])
            else -> throw IllegalArgumentException("Unsupported config path depth: ${field.path.size}")
        }
        val leafKey = field.path.last()

        val parsedValue: Any = when (field.type) {
            ConfigFieldType.BOOLEAN -> newValue.toBooleanStrict()
            ConfigFieldType.NUMBER -> parseNumberValue(newValue)
            ConfigFieldType.STRING -> newValue
            ConfigFieldType.RAW_JSON -> parseRawJsonValue(newValue)
        }

        targetObj.put(leafKey, parsedValue)
        root.toString(2)
    }

    private fun isFlatObject(obj: JSONObject): Boolean {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val v = obj.opt(keys.next())
            if (v is JSONObject) return false
        }
        return true
    }

    private fun buildField(path: List<String>, label: String, section: String?, rawValue: Any?): ConfigFormField =
        when (rawValue) {
            is Boolean -> ConfigFormField(path, label, section, ConfigFieldType.BOOLEAN, rawValue.toString())
            is Number -> ConfigFormField(path, label, section, ConfigFieldType.NUMBER, rawValue.toString())
            is String -> ConfigFormField(path, label, section, ConfigFieldType.STRING, rawValue)
            is JSONArray -> ConfigFormField(path, label, section, ConfigFieldType.RAW_JSON, rawValue.toString())
            is JSONObject -> ConfigFormField(path, label, section, ConfigFieldType.RAW_JSON, rawValue.toString())
            else -> ConfigFormField(path, label, section, ConfigFieldType.RAW_JSON, "null")
        }

    private fun parseNumberValue(raw: String): Number {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "Number cannot be empty" }
        trimmed.toLongOrNull()?.let { return it }
        return trimmed.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid number: $raw")
    }

    private fun parseRawJsonValue(raw: String): Any {
        val trimmed = raw.trim()
        return when {
            trimmed == "null" -> JSONObject.NULL
            trimmed.startsWith("{") -> JSONObject(trimmed)
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed == "true" -> true
            trimmed == "false" -> false
            trimmed.toLongOrNull() != null -> trimmed.toLong()
            trimmed.toDoubleOrNull() != null -> trimmed.toDouble()
            else -> trimmed
        }
    }
}
