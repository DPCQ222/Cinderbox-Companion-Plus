package com.sdvsync.mods

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModConfigFormParserTest {

    @Test
    fun `parses primitives and nested objects and applies typed edits cleanly`() {
        val raw = """
            {
              "EnableSpeedBoost": true,
              "Multiplier": 1.5,
              "Hotkey": "F5",
              "Controls": {
                "HoldToRun": false,
                "Radius": 3
              },
              "ExcludedIds": ["A", "B"]
            }
        """.trimIndent()

        val fields = ModConfigFormParser.parseToFormFields(raw).getOrThrow()
        assertEquals(6, fields.size)
        val byPath = fields.associateBy { it.path.joinToString(".") }
        assertEquals(ConfigFieldType.BOOLEAN, byPath.getValue("EnableSpeedBoost").type)
        assertEquals(ConfigFieldType.NUMBER, byPath.getValue("Multiplier").type)
        assertEquals(ConfigFieldType.STRING, byPath.getValue("Hotkey").type)
        assertEquals("Controls", byPath.getValue("Controls.HoldToRun").section)
        assertEquals(ConfigFieldType.BOOLEAN, byPath.getValue("Controls.HoldToRun").type)
        assertEquals(ConfigFieldType.RAW_JSON, byPath.getValue("ExcludedIds").type)

        val updated1 = ModConfigFormParser.applyFieldChange(
            raw,
            byPath.getValue("EnableSpeedBoost"),
            "false"
        ).getOrThrow()
        val updated2 = ModConfigFormParser.applyFieldChange(
            updated1,
            byPath.getValue("Controls.Radius"),
            "7"
        ).getOrThrow()

        val parsed = JSONObject(updated2)
        assertEquals(false, parsed.getBoolean("EnableSpeedBoost"))
        assertEquals(7, parsed.getJSONObject("Controls").getInt("Radius"))
        assertEquals("F5", parsed.getString("Hotkey"))
        assertEquals(2, parsed.getJSONArray("ExcludedIds").length())
    }

    @Test
    fun `rejects non-numeric value for number field`() {
        val raw = """{"Speed": 2}"""
        val field = ModConfigFormParser.parseToFormFields(raw).getOrThrow().first()
        assertTrue(ModConfigFormParser.applyFieldChange(raw, field, "abc").isFailure)
    }
}
